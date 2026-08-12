package com.novel.ai.feign;

import com.novel.ai.dto.req.CoverImageAsyncSubmitReqDto;
import com.novel.ai.dto.resp.ImageGenJobStatusRespDto;
import com.novel.ai.dto.resp.ImageGenJobSubmitRespDto;
import com.novel.ai.dto.req.TextPolishReqDto;
import com.novel.ai.dto.resp.TextPolishRespDto;
import com.novel.ai.audit.dto.BookAuditReqDto;
import com.novel.ai.dto.req.BookCoverReqDto;
import com.novel.ai.audit.dto.ChapterAuditReqDto;
import com.novel.ai.audit.dto.BookAuditRespDto;
import com.novel.ai.audit.dto.ChapterAuditRespDto;
import com.novel.common.constant.ApiRouterConsts;
import com.novel.common.constant.ErrorCodeEnum;
import com.novel.common.resp.RestResp;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;


@Component
@FeignClient(value = "novel-ai-service", contextId = "aiInteractiveClient",
        configuration = AiClientConfiguration.class, fallback = AiInteractiveClient.Fallback.class)
public interface AiInteractiveClient {

    /**
     * 审核书籍内容
     */
    @PostMapping(ApiRouterConsts.API_INNER_AI_URL_PREFIX + "/audit/book")
    RestResp<BookAuditRespDto> auditBook(@RequestBody BookAuditReqDto req);

    /**
     * 审核章节内容
     */
    @PostMapping(ApiRouterConsts.API_INNER_AI_URL_PREFIX + "/audit/chapter")
    RestResp<ChapterAuditRespDto> auditChapter(@RequestBody ChapterAuditReqDto req);

    /**
     * 获取小说封面提示词
     */
    @PostMapping(ApiRouterConsts.API_INNER_AI_URL_PREFIX + "/generate/image/prompt")
    RestResp<String> getBookCoverPrompt(@RequestBody BookCoverReqDto req);

    /**
     * 文本润色
     */
    @PostMapping(ApiRouterConsts.API_INNER_AI_URL_PREFIX + "/polish")
    RestResp<TextPolishRespDto> polishText(@RequestBody TextPolishReqDto req);

    /**
     * 异步生图：立即返回 jobId，进度见 {@link #getImageGenJob(String)}。
     */
    @PostMapping(ApiRouterConsts.API_INNER_AI_URL_PREFIX + "/generate/image/async")
    RestResp<ImageGenJobSubmitRespDto> submitImageGenerationAsync(@RequestBody CoverImageAsyncSubmitReqDto req);

    /**
     * 查询异步生图任务状态（内部）。
     */
    @GetMapping(ApiRouterConsts.API_INNER_AI_URL_PREFIX + "/generate/image/jobs/{jobId}")
    RestResp<ImageGenJobStatusRespDto> getImageGenJob(@PathVariable("jobId") String jobId);


    @Component
    class Fallback implements AiInteractiveClient {

        @Override
        public RestResp<BookAuditRespDto> auditBook(BookAuditReqDto req) {
            // 降级处理：返回失败响应
            return RestResp.fail(ErrorCodeEnum.AI_AUDIT_SERVICE_ERROR);
        }

        @Override
        public RestResp<ChapterAuditRespDto> auditChapter(ChapterAuditReqDto req) {
            // 降级处理：返回失败响应
            return RestResp.fail(ErrorCodeEnum.AI_AUDIT_SERVICE_ERROR);
        }

        @Override
        public RestResp<String> getBookCoverPrompt(BookCoverReqDto req) {
            // 降级处理：返回失败响应
            return RestResp.fail(ErrorCodeEnum.AI_COVER_TEXT_SERVICE_ERROR);
        }

        @Override
        public RestResp<TextPolishRespDto> polishText(TextPolishReqDto req) {
            // 降级处理：返回失败响应
            return RestResp.fail(ErrorCodeEnum.SYSTEM_ERROR);
        }

        @Override
        public RestResp<ImageGenJobSubmitRespDto> submitImageGenerationAsync(CoverImageAsyncSubmitReqDto req) {
            return RestResp.fail(ErrorCodeEnum.SYSTEM_ERROR);
        }

        @Override
        public RestResp<ImageGenJobStatusRespDto> getImageGenJob(String jobId) {
            return RestResp.fail(ErrorCodeEnum.SYSTEM_ERROR);
        }

    }
}
