package com.novel.user.controller.front;

import com.novel.user.dto.AuthorInfoDto;
import com.novel.user.dto.req.AuthorPointsConsumeReqDto;
import com.novel.user.dto.req.AuthorRegisterReqDto;
import com.novel.user.dto.req.MessagePageReqDto;
import com.novel.user.dto.resp.MessageRespDto;
import com.novel.user.ratelimit.AuthorAiRateLimitScene;
import com.novel.user.ratelimit.annotation.AuthorAiRateLimit;
import com.novel.user.service.AuthorService;
import com.novel.ai.dto.req.BookCoverReqDto;
import com.novel.common.auth.UserHolder;
import com.novel.common.constant.ApiRouterConsts;
import com.novel.common.constant.ErrorCodeEnum;
import com.novel.common.constant.SystemConfigConsts;
import com.novel.common.resp.PageRespDto;
import com.novel.common.resp.RestResp;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;

@Tag(name = "AuthorController", description = "作者模块")
@SecurityRequirement(name = SystemConfigConsts.HTTP_AUTH_HEADER_NAME)
@RestController
@RequiredArgsConstructor
@Slf4j
@RefreshScope
@RequestMapping(ApiRouterConsts.API_AUTHOR_URL_PREFIX)
public class AuthorController {

    private final AuthorService authorService;

    /**
     * 校验用户是否是作家
     * 如果返回 null，则表示不是作家，前端会跳转到注册页面
     */
    @Operation(summary = "查询作家的状态")
    @GetMapping("status")
    public RestResp<AuthorInfoDto> getStatus() {

        return authorService.getStatus(UserHolder.getUserId());
    }

    /**
     * 作家注册接口
     */
    @Operation(summary = "作家注册接口")
    @PostMapping("register")
    public RestResp<Void> register(@Valid @RequestBody AuthorRegisterReqDto dto) {

        dto.setUserId(UserHolder.getUserId());
        return authorService.authorRegister(dto);
    }

    /* ************************作家消息相关接口************************* */

    @Operation(summary = "获取作家消息列表")
    @PostMapping("message/list")
    public RestResp<PageRespDto<MessageRespDto>> listAuthorMessages(
        @Parameter(description = "分页参数") @RequestBody MessagePageReqDto pageReqDto
        ) {
        return authorService.listAuthorMessages(pageReqDto);
    }

    @Operation(summary = "获取作家未读消息数量")
    @GetMapping("message/unread_count")
    public RestResp<Long> getAuthorUnReadCount() {
        return authorService.getAuthorUnReadCount();
    }

    @Operation(summary = "标记作家消息为已读")
    @PutMapping("message/read/{id}")
    public RestResp<Void> readAuthorMessage(@Parameter(description = "消息ID") @PathVariable Long id) {
        return authorService.readAuthorMessage(id);
    }

    @Operation(summary = "删除作家消息")
    @DeleteMapping("message/{id}")
    public RestResp<Void> deleteAuthorMessage(@Parameter(description = "消息ID") @PathVariable Long id) {
        return authorService.deleteAuthorMessage(id);
    }

    @Operation(summary = "批量标记作家消息为已读")
    @PutMapping("message/batch_read")
    public RestResp<Void> batchReadAuthorMessages(@RequestBody java.util.List<Long> ids) {
        return authorService.batchReadAuthorMessages(ids);
    }

    @Operation(summary = "批量删除作家消息")
    @PostMapping("message/batch_delete")
    public RestResp<Void> batchDeleteAuthorMessages(@RequestBody java.util.List<Long> ids) {
        return authorService.batchDeleteAuthorMessages(ids);
    }

    @Operation(summary = "全部标记作家消息为已读")
    @PutMapping("message/all_read")
    public RestResp<Void> allReadAuthorMessages() {
        return authorService.allReadAuthorMessages();
    }

    @Operation(summary = "全部删除作家消息")
    @PostMapping("message/all_delete")
    public RestResp<Void> allDeleteAuthorMessages() {
        return authorService.allDeleteAuthorMessages();
    }

    /* ************************ AI 积分消耗相关接口 ************************* */

    /**
     * AI审核（先扣分后服务，服务失败自动回滚积分）
     * 消耗：1点/次
     */
    @Operation(summary = "AI审核（先扣分后服务）")
    @PostMapping("ai/audit")
    @AuthorAiRateLimit(AuthorAiRateLimitScene.AUDIT)
    public RestResp<Object> audit(@RequestBody AuthorPointsConsumeReqDto dto) {
        Long authorId = UserHolder.getAuthorId();
        if (authorId == null) {
            return RestResp.fail(ErrorCodeEnum.USER_UN_AUTH);
        }
        
        return authorService.audit(authorId, dto);
    }

    /**
     * AI润色（先扣分后服务，服务失败自动回滚积分）
     * 消耗：10点/次
     */
    @Operation(summary = "AI润色（先扣分后服务）")
    @PostMapping("ai/polish")
    @AuthorAiRateLimit(AuthorAiRateLimitScene.POLISH)
    public RestResp<Object> polish(@RequestBody AuthorPointsConsumeReqDto dto) {
        Long authorId = UserHolder.getAuthorId();
        if (authorId == null) {
            return RestResp.fail(ErrorCodeEnum.USER_UN_AUTH);
        }
        
        return authorService.polish(authorId, dto);
    }

    /**
     * AI润色（SSE 真流式，先扣分；事件：delta 增量正文、done 结束、error 错误）
     */
    @Operation(summary = "AI润色（SSE流式，先扣分）")
    @PostMapping(value = "ai/polish/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @AuthorAiRateLimit(AuthorAiRateLimitScene.POLISH)
    public SseEmitter polishStream(@RequestBody AuthorPointsConsumeReqDto dto) {
        Long authorId = UserHolder.getAuthorId();
        if (authorId == null) {
            SseEmitter e = new SseEmitter(5_000L);
            try {
                e.send(
                        SseEmitter.event()
                                .name("error")
                                .data(
                                        "{\"code\":\""
                                                + ErrorCodeEnum.USER_UN_AUTH.getCode()
                                                + "\",\"message\":\"未登录\"}"));
            } catch (IOException ex) {
                log.debug("polishStream 未登录 SSE 发送失败", ex);
            }
            e.complete();
            return e;
        }
        return authorService.polishStream(authorId, dto);
    }

    /**
     * AI封面提示词生成（不扣积分，仅生成提示词）
     */
    @Operation(summary = "AI封面提示词生成（不扣积分）")
    @PostMapping("ai/cover-prompt")
    public RestResp<String> generateCoverPrompt(@RequestBody BookCoverReqDto reqDto) {
        Long authorId = UserHolder.getAuthorId();
        if (authorId == null) {
            return RestResp.fail(ErrorCodeEnum.USER_UN_AUTH);
        }
        
        return authorService.generateCoverPrompt(authorId, reqDto);
    }

    /**
     * AI封面生成（先扣分后服务，服务失败自动回滚积分）
     * 消耗：100点/次
     */
    @Operation(summary = "AI封面生成（先扣分后服务）")
    @PostMapping("ai/cover")
    @AuthorAiRateLimit(AuthorAiRateLimitScene.COVER_IMAGE)
    public RestResp<Object> generateCover(@RequestBody AuthorPointsConsumeReqDto dto) {
        Long authorId = UserHolder.getAuthorId();
        if (authorId == null) {
            return RestResp.fail(ErrorCodeEnum.USER_UN_AUTH);
        }
        
        return authorService.generateCover(authorId, dto);
    }

    @Operation(summary = "查询异步封面生图任务状态")
    @GetMapping("ai/cover/jobs/{jobId}")
    public RestResp<Object> getCoverJobStatus(@PathVariable("jobId") String jobId) {
        Long authorId = UserHolder.getAuthorId();
        if (authorId == null) {
            return RestResp.fail(ErrorCodeEnum.USER_UN_AUTH);
        }
        return authorService.getCoverJobStatus(authorId, jobId);
    }

}
