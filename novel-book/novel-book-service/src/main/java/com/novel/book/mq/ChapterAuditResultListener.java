package com.novel.book.mq;

import com.novel.ai.audit.event.ChapterAuditResultMqDto;
import com.novel.ai.contract.event.ContentAuditCompletedV1;
import com.novel.book.service.BookAuditService;
import com.novel.common.constant.AmqpConsts;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.novel.common.event.EventEnvelope;
import com.novel.config.event.InboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

/**
 * 章节审核结果MQ消费者（业务服务）
 * 接收AI服务发送的审核结果，更新数据库
 */
@Slf4j
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(
    topic = AmqpConsts.BookAuditResultMq.TOPIC,
    selectorExpression = AmqpConsts.BookAuditResultMq.TAG_AUDIT_CHAPTER_RESULT,
    consumerGroup = AmqpConsts.BookAuditResultMq.CONSUMER_GROUP_AUDIT_CHAPTER_RESULT
)
public class ChapterAuditResultListener implements RocketMQListener<String> {

    private final BookAuditService bookAuditService;
    private final ObjectMapper objectMapper;
    private final InboxService inboxService;

    @Override
    public void onMessage(String message) {
        try {
            EventEnvelope<ContentAuditCompletedV1> envelope = objectMapper.readValue(message,
                    new TypeReference<EventEnvelope<ContentAuditCompletedV1>>() {});
            inboxService.consumeOnce(AmqpConsts.BookAuditResultMq.CONSUMER_GROUP_AUDIT_CHAPTER_RESULT,
                    envelope.eventId().toString(), envelope.eventType(),
                    () -> bookAuditService.processChapterAuditResult(toLegacy(envelope.payload())));
        } catch (Exception e) {
            throw new IllegalStateException("chapter audit result failed", e);
        }
    }

    private static ChapterAuditResultMqDto toLegacy(ContentAuditCompletedV1 event) {
        return ChapterAuditResultMqDto.builder().taskId(event.requestId()).chapterId(event.contentId())
                .bookId(event.bookId())
                .version(event.contentVersion() == null ? null : event.contentVersion().intValue())
                .auditStatus(event.auditStatus())
                .aiConfidence(event.confidence() == null ? null : java.math.BigDecimal.valueOf(event.confidence()))
                .auditReason(event.reason()).sensitiveWordHits(event.sensitiveWordHits())
                .success(event.success()).errorMessage(event.failureMessage()).build();
    }
}
