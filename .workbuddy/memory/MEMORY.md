# Turtle-Website 项目长期笔记

## 项目定位
基于 Spring Cloud 的微服务小说平台后端工程（前后端分离）。文档双重目标：自维护/迭代 + 面试架构讲解。groupId `com.novel`，artifactId `turtle-website`，version `1.0.0-SNAPSHOT`。

## 技术栈版本（pom.xml）
- Java 21、Spring Boot 3.4.3、Spring Cloud 2024.0.0、Spring Cloud Alibaba 2023.0.1.2
- Spring AI 1.0.0 + Spring AI Alibaba 1.0.0.2 + DashScope SDK 2.22.3
- MyBatis-Plus 3.5.8、Redisson 3.39.0、RocketMQ(starter) 2.3.1 / client 5.3.3
- Elasticsearch 8.10.4、JJWT 0.12.6、XXL-JOB 2.3.1、SkyWalking apm-toolkit 9.2.0
- 支付宝 SDK 4.38.170、Aho-Corasick(敏感词) 1.2.2、腾讯 COS 5.6.227

## 6 个模块
| 模块 | 职责 |
|------|------|
| novel-core | 公共常量/工具/配置，贯穿所有服务 |
| novel-gateway | 统一入口、路由、CORS、Sentinel 按 routeId QPS 限流（已实现，超限 429+42901） |
| novel-user | 用户/作者/鉴权/积分/支付 |
| novel-book | 书籍/章节/审核状态/缓存 |
| novel-search | ES 混合检索（BM25 + dense_vector KNN，RRF 融合，模式 0混合/1纯BM25/2纯向量）+ 索引同步 |
| novel-ai | AI 审核/润色/封面生图/RAG（文本 qwen3-max，生图 qwen-image-plus） |

## 关键设计决策（已与代码核对）
- 作者积分：MySQL 强一致（author_points_tx + idempotent_key + select for update），非 Redis 先扣。
- 删除书籍/章节：RocketMQ 事务消息（半消息 + 本地事务 BookRocketMqTxPublisher/Listener，删库失败 ROLLBACK）。
- 审核/变更通知：afterCommit 后投事务消息（checkLocalTransaction 回查兜底）；轻量通知才用普通 afterCommit 普通消息。
- Token 黑名单：登出存 MD5(token)，TTL 固定 7 天（与 JWT 默认 7 天一致，密钥可配），密码 BCrypt。
- 缓存：Cache-Aside（先写 DB、事务提交后删/刷缓存）+ TTL 兜底；访问量 Write-Behind（Redis 缓冲 + 每 2 分钟批量回写）。
- MQ 常量：AmqpConsts = 6 Topic / 10 Tag；另有 AiMqConsts.HumanReviewTaskMq。
- 未引入 Seata；未启用 ShardingSphere（pom 中注释保留，book_chapter 分表为预留方案）。

## 端口约定
- 网关：本地 dev 8080、生产容器内 8888（Nacos prod 覆盖），docker-compose.prod.yml 映射 8080:8888 对外仍 8080。
- AI 服务：9070（dev/prod Nacos 实测）。

## 文档体系（docs/，按编号子目录组织，非平铺）
- 01-项目概览/：架构设计、快速开始、部署指南、常见问题与排障、API说明、性能优化总结、压测与资源调优、部署资产/
- 02-模块/：网关-gateway、用户-user、书籍-book、搜索-search、AI-ai
- 03-技术选型/：技术选型总览、缓存-Redis-Caffeine、数据库-MySQL-ShardingSphere、事务与连接池优化、消息队列-RocketMQ、搜索-Elasticsearch原理、限流降级熔断-详版、注册与配置中心-Nacos/、可观测-SkyWalking/
- 04-面试问答/：网关选型、Nacos选型与gRPC警告、服务间通信、分布式事务一致性、统一鉴权与JWT、限流熔断降级、高可用保障体系-详版
- 05-数据库与脚本/：sql/(turtle_website.sql/nacos.sql/xxl_job.sql)、migration/、test/、seed_bulk_books_chapters.py
- 99-杂项/

注：README.md 第 5 节"文档导航"里的旧平铺路径（docs/architecture.md 等）已失效，实际按上述编号子目录组织。docs/README.md 是权威索引。

## 部署
deploy.sh（--backend / --frontend 可选），docker-compose.prod.yml 编排，依赖外部 Nacos（120.53.89.103:52582，gRPC=主端口+1000）。

## 注意
- 根目录含 turtle-images.tar、各 Dockerfile.*、王晴晴简历.md 等，非代码资产。
- 旧 doc/ 目录为历史沉淀（README 提及但实际文件已在 docs/ 重新归类）。
