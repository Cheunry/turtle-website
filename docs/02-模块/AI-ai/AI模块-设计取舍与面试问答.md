# AI 模块 · 设计取舍与面试问答

> 本文只讲 **「为什么这么做」与面试表述**，不再重复架构与流程细节。
> - 架构 / 包结构 / 技术栈：见 [AI模块概览-当前实现.md](./AI模块概览-当前实现.md)
> - 审核流水线各 Step / 类别·学习资料策略 / 版本幂等：见 [审核智能体-当前实现与改动.md](./审核智能体-当前实现与改动.md)
> - 书籍审核链路：见 [书籍审核链路执行流程.md](./书籍审核链路执行流程.md)
> - Tool / MCP：见 [Tool与MCP.md](./Tool与MCP.md)
> - 限流 / Token 预算：见 [../../03-技术选型/限流降级熔断-详版.md](../../03-技术选型/限流降级熔断-详版.md)
>
> 本文已对照 `novel-ai-service` 当前代码核对（`TextServiceImpl`、`AiConfig`、`ImageServiceImpl`、
> `InnerAiController`/`FrontAiController`、`AuditTools` 等）。

---

## 1. 对外能力与接口（当前真实端点）

`ApiRouterConsts` 前缀：前台 `/api/front/ai`、内部 `/api/inner/ai`。

### 1.1 前台 `FrontAiController`（作者侧，经网关）
| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/front/ai/polish` | 文本润色（同步） |
| POST | `/api/front/ai/cover-prompt` | 生成封面"二次提示词" |
| POST | `/api/front/ai/generate-image` | 提交生图任务，**返回 `jobId`**（异步，不直接返回图片） |
| GET  | `/api/front/ai/generate-image/jobs/{jobId}` | 轮询生图任务状态/结果 |

### 1.2 内部 `InnerAiController`（Feign / MQ 消费者回调）
| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/inner/ai/audit/book` | 书籍审核 |
| POST | `/api/inner/ai/audit/chapter` | 章节审核 |
| POST | `/api/inner/ai/polish` | 文本润色 |
| POST | `/api/inner/ai/polish/stream` | 文本润色（**SSE 流式**：`delta`/`done`/`error`） |
| POST | `/api/inner/ai/generate/image/prompt` | 封面提示词 |
| POST | `/api/inner/ai/generate/image` | 提交生图任务（返回 `jobId`） |
| POST | `/api/inner/ai/generate/image/async` | 异步提交生图（请求体 `CoverImageAsyncSubmitReqDto`） |
| GET  | `/api/inner/ai/generate/image/jobs/{jobId}` | 查询生图任务 |
| POST | `/api/inner/ai/audit/extractRule` | 审核经验规则抽取 |
| POST | `/api/inner/ai/audit-experience/upsert` | 判例写入向量库（单条/批量，支持 `dryRun`） |

> ⚠️ 纠错：旧文档说"`generate-image` 直接返回图片 URL、审核在 `TextServiceImpl` 内拼 Prompt 解析"已不成立。
> 生图是**异步任务（提交 + 轮询）**；审核已**下沉到 `AuditPipeline`**（`TextServiceImpl.auditBook/auditChapter`
> 仅构造 `BookAuditContext`/`ChapterAuditContext` 并执行流水线）。

---

## 2. 关键设计取舍（面试可直接讲）

### 2.1 双 `ChatClient`：带工具 vs 不带工具
`AiConfig` 装配两个 `ChatClient`：
- `chatClient`（`@Primary`）：`defaultTools(auditTools)` + 全局 Advisor 链，供**审核** LLM 步骤使用（模型可发起 ReAct 工具调用）。
- `textChatClient`：**不挂工具**，供润色 / 封面 / 规则抽取使用。

**取舍**：润色等场景用不到 6 个审核工具，挂上去会把工具 JSON Schema 塞进每次 DashScope 请求，**白白多花输入 Token、增大延迟**，所以拆成两个客户端。

### 2.2 全局 Advisor 链（两者共用）
顺序：`RetryTransientAiAdvisor` → `AiTokenRateLimitAdvisor` → `StructuredOutputLogAdvisor` → `SimpleLoggerAdvisor`。
- **重试**只对 `TransientAiException`（限流 / 超时 / 5xx）指数退避；内容安全等 `NonTransientAiException` 不重试（不浪费钱、不放大封禁）。
- **Token 预算限流**放在 Advisor 层而非 Controller，因为一次业务请求背后可能多次真实模型调用（章节分段、结构化输出修复重试），详见限流专项文档。
- **结构化输出解析失败**由 `StructuredOutputInvoker` 处理，与传输层 Advisor 职责分离。

### 2.3 审核为什么用责任链 Pipeline 而不是一个大 Service
书籍 5 步（校验→敏感词→组装 Prompt→LLM→组装响应）、章节多一步分段+逐段审核。好处：
- **单一职责**、可单测、可调顺序（工厂集中装配）；
- **成本敏感**：敏感词命中可直接 `SHORT_CIRCUIT` 短路，跳过 RAG/LLM；
- **观测细化**：Step 级耗时落 Micrometer，定位"哪一步最慢"。

### 2.4 审核异常的回落策略
由 `AuditErrorClassifier` + `*AuditExceptionMapper` 统一翻译：
- 内容安全类（DashScope `DataInspectionFailed`）→ **直接判不通过**（`auditStatus=2`）；
- 其他模型异常 → **回落待人工审核**（`auditStatus=0`），不直接拒稿；
- 章节段级异常：内容安全则整章不通过，其余该段记待审核并继续。

**为什么不直接失败**：AI 是"辅助"不是"替代"，模型抖动不应让作者内容被误拒，回落人审队列更稳健。

### 2.5 置信度阈值 0.8（应用在 `novel-book` 落库侧）
```
auditStatus=1 && confidence >= 0.8  → 通过
auditStatus=1 && confidence <  0.8  → 转人工复核
auditStatus=2                       → 不通过
```
低置信度说明模型自己"没把握"，强制通过的风险 > 让人工看一眼的成本。（阈值判定在书籍服务 `BookAuditServiceImpl`，AI 侧只产出 `auditStatus + aiConfidence + auditReason`。）

### 2.6 章节分段审核与合并
长章节按 `novel.ai.chapter.max-content-length`（默认 5000 字）切段，逐段调用 LLM；合并遵循"最严格段决定整体"：任一段不通过→整章不通过；无不通过但有待审核→整章待审核；全通过→通过；置信度取各段平均。

### 2.7 生图为什么改成异步任务 + 小重试
- **异步任务**：`generate-image` 提交后返回 `jobId`，前端轮询 `generate-image/jobs/{jobId}`（状态见 `ImageGenJobStatus`，存 `ImageJobRedisStore`）。避免单个 HTTP 请求长时间挂起。
- **同步重试收敛**：`ImageServiceImpl.generateImage` 用
  `@Retryable(retryFor = ImageGenerationTransientException.class, maxAttempts = 3, backoff = @Backoff(delay=3000, multiplier=1.5, maxDelay=10000))`，
  **只对瞬时异常重试，最多 3 次**（不是旧文档写的 15 次/约 2 分钟）。参数错误 / 鉴权 / 配额 / 内容安全等不重试，避免不可恢复错误长时间占用生图线程池。
- **COS 解耦**：生图成功后转存 COS；转存失败只告警并回退 DashScope 临时 URL（图片已生成，不应让接口失败）。

### 2.8 RAG 局部挂载 + 自管向量库
- 仅在书籍 `LlmInvoke` / 章节 `SegmentAudit` 步骤 `advisors(ragAdvisor)`，润色/封面/规则抽取不挂，避免噪声与多余 Token。
- 判例向量存在本模块独立 ES 索引（`novel_ai_audit_experiences`），**不反向 Feign 依赖 `novel-search`**；`novel.ai.rag.enabled=false` 可整体退化为纯 Prompt。

### 2.9 提示词工程（要点）
- 全部外置为 `resources/prompts/*.st`（StringTemplate），成对 system/user：书籍/章节审核、各自学习资料版、润色、流式润色、封面、规则抽取。可版本管理、便于调规则不改代码。
- 结构化输出用 `BeanOutputConverter` 生成 JSON Schema 拼进 system，再由 `StructuredOutputInvoker` 调模型并按配置做修复型重试——比正则抠 JSON 稳定得多。

---

## 3. 模型选型

| 用途 | 模型 | 理由 |
|------|------|------|
| 文本（审核/润色/封面词/规则抽取） | DashScope **qwen3-max** | 中文小说理解强、国内节点延迟低、数据不出境、与百炼一栈管理 |
| 文生图（封面） | DashScope **qwen-image-plus** | 支持 3:4（1140×1472）竖版封面、内置内容安全审核 |
| 向量（RAG 判例） | DashScope text-embedding（维度与 ES `dense_vector` 对齐，cosine） | 与文本/图同一账号统一治理 |

---

## 4. 面试高频问答

**Q：审核失败为什么回落待审核而不是直接失败？**
AI 是辅助而非替代；直接拒会误伤作者、还逼业务侧写复杂重试。回落人审队列：内容不丢、对作者是"等待"而非"拒绝"、AI 故障只让流程变慢不阻断上架。**例外**：明确命中内容安全（`DataInspectionFailed`）必须直接拒。

**Q：长章节为什么分段审核，怎么合并？**
模型有 token 上限，长章节整篇送审易失败，按 5000 字分段。合并按"最严格段决定整体"，置信度取均值；分段 Prompt 会注明"第 N/M 段"以减少缺上下文误判。

**Q：生图为什么要重试，参数怎么定的？**
DashScope 文生图是异步任务，Spring AI 同步封装下可能返回 null（任务未完成）。只对瞬时异常 `@Retryable` 最多 3 次、指数退避（3s→×1.5→≤10s）；不可恢复错误不重试。更长等待交给"异步任务 + 前端轮询"承接，而不是把单请求重试拉到 2 分钟。

**Q：COS 转存失败为什么不让接口失败？**
核心能力是"生图成功返回 URL"，COS 只是"持久化增强"。转存失败回退临时 URL（24h 有效），多数场景够用；让接口失败反而误导用户以为没生成。

**Q：怎么防模型返回格式漂移？**
三层：① Prompt 强约束 JSON + 注入 JSON Schema；② `StructuredOutputInvoker` 解析失败做修复型重试；③ 字段级默认值兜底（缺失回落 `auditStatus=0`）。

**Q：Tool Calling 和 MCP 是真做了还是讲故事？**
真做了。`AuditTools` 6 个 `@Tool`（政策查询、相似判例检索、按书判例、敏感词扫描、人审工单、判例入库）挂在 `chatClient.defaultTools`；同一实例经 `McpToolRegistrationConfig` 注册为 MCP `ToolCallbackProvider`，对外 SSE 暴露，Cursor/Claude Desktop 可连。详见 Tool与MCP 文档。

---

## 5. 仍未实现 / 演进方向（避免面试夸大）

以下当前**未**落地，简历不要写成已完成：ChatMemory 跨章上下文、模型分级路由（成本分档）、离线评测集（Evaluator）、Prompt 的 Nacos 热更新、主链路自动沉淀判例（目前靠 `recordAuditExperience` 工具被动触发）、章节"会话续写+摘要交接"（见同目录预案文档，仅设计未实现）。
