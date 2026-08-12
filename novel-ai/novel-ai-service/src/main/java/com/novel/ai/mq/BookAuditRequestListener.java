package com.novel.ai.mq;

import com.novel.ai.audit.dto.BookAuditReqDto;
import com.novel.ai.audit.dto.BookAuditRespDto;
import com.novel.ai.service.TextService;
import com.novel.ai.contract.event.ContentAuditCompletedV1;
import com.novel.common.constant.AmqpConsts;
import com.novel.common.event.EventEnvelope;
import com.novel.common.resp.RestResp;
import com.novel.config.event.InboxService;
import com.novel.config.event.OutboxService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * 书籍审核请求MQ消费者（AI服务）
 * 接收业务服务发送的审核请求，处理后发送审核结果MQ
 */
@Slf4j
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(
    topic = AmqpConsts.BookAuditRequestMq.TOPIC,
    selectorExpression = AmqpConsts.BookAuditRequestMq.TAG_AUDIT_BOOK_REQUEST,
    consumerGroup = AmqpConsts.BookAuditRequestMq.CONSUMER_GROUP_AUDIT_BOOK_REQUEST
)
public class BookAuditRequestListener implements RocketMQListener<String> {

    private final TextService textService;
    private final InboxService inboxService;
    private final OutboxService outboxService;
    private final ObjectMapper objectMapper;

    @Override
    public void onMessage(String message) {
        try {
            EventEnvelope<com.novel.ai.contract.event.ContentAuditRequestedV1> envelope = objectMapper.readValue(message,
                    new TypeReference<EventEnvelope<com.novel.ai.contract.event.ContentAuditRequestedV1>>() {});
            inboxService.consumeOnce(AmqpConsts.BookAuditRequestMq.CONSUMER_GROUP_AUDIT_BOOK_REQUEST,
                    envelope.eventId().toString(), envelope.eventType(), () -> process(envelope.payload()));
        } catch (Exception e) {
            throw new IllegalStateException("book audit request envelope failed", e);
        }
    }

    private void process(com.novel.ai.contract.event.ContentAuditRequestedV1 requestDto) {
        log.info("收到书籍审核请求，taskId: {}, bookId: {}", 
                requestDto.requestId(), requestDto.contentId());
        int nn = requestDto.title() != null ? requestDto.title().length() : -1;
        int dn = requestDto.content() != null ? requestDto.content().length() : -1;
        log.warn("SENSITIVE_WORD_FILTER MQ consumer book audit taskId={} bookId={} nameChars={} descChars={}",
                requestDto.requestId(), requestDto.contentId(), nn, dn);

        try {
            // 1. 构建审核请求DTO
            BookAuditReqDto auditReq = BookAuditReqDto.builder()
                    .id(requestDto.contentId())
                    .bookName(requestDto.title())
                    .bookDesc(requestDto.content())
                    .categoryId(requestDto.categoryId())
                    .categoryName(requestDto.categoryName())
                    .authorId(requestDto.authorId())
                    .build();

            // 2. 调用AI审核服务
            RestResp<BookAuditRespDto> auditResp = textService.auditBook(auditReq);

            // 3. 构建审核结果MQ消息
            ContentAuditCompletedV1 resultDto;
            if (auditResp.isOk() && auditResp.getData() != null) {
                BookAuditRespDto auditResult = auditResp.getData();
                resultDto = new ContentAuditCompletedV1(requestDto.requestId(), "BOOK", requestDto.contentId(),
                        requestDto.bookId(), requestDto.authorId(), auditResult.getAuditStatus(),
                        auditResult.getAiConfidence() == null ? null : auditResult.getAiConfidence().doubleValue(),
                        auditResult.getAuditReason(), java.util.List.of(), auditResult.getSensitiveWordHits(),
                        true, null, requestDto.contentVersion(), java.time.Instant.now());
                log.info("书籍审核完成，taskId: {}, bookId: {}, auditStatus: {}, confidence: {}", 
                        requestDto.requestId(), requestDto.contentId(),
                        auditResult.getAuditStatus(), auditResult.getAiConfidence());
            } else {
                // AI审核失败，构建失败结果
                resultDto = new ContentAuditCompletedV1(requestDto.requestId(), "BOOK", requestDto.contentId(),
                        requestDto.bookId(), requestDto.authorId(), 0, 0.0,
                        auditResp.getMessage(), java.util.List.of(), java.util.List.of(), false,
                        auditResp.getMessage(), requestDto.contentVersion(), java.time.Instant.now());
                log.error("书籍审核失败，taskId: {}, bookId: {}, error: {}", 
                        requestDto.requestId(), requestDto.contentId(), auditResp.getMessage());
            }

            // 4. 发送审核结果MQ
            String destination = AmqpConsts.BookAuditResultMq.TOPIC + ":" 
                    + AmqpConsts.BookAuditResultMq.TAG_AUDIT_BOOK_RESULT;
            outboxService.append(destination, EventEnvelope.create(ContentAuditCompletedV1.TYPE,
                    "novel-ai-service", "Book", String.valueOf(requestDto.contentId()),
                    requestDto.contentVersion(), null, resultDto));
            log.debug("书籍审核结果已发送到MQ，taskId: {}, bookId: {}", 
                    requestDto.requestId(), requestDto.contentId());

        } catch (Exception e) {
            log.error("处理书籍审核请求异常，taskId: {}, bookId: {}", 
                    requestDto.requestId(), requestDto.contentId(), e);
            
            throw new IllegalStateException("book audit request failed", e);
        }
    }
}
