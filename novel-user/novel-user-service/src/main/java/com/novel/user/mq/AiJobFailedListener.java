package com.novel.user.mq;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.novel.ai.contract.event.AiJobFailedV1;
import com.novel.common.constant.AmqpConsts;
import com.novel.common.event.EventEnvelope;
import com.novel.common.resp.RestResp;
import com.novel.config.event.InboxService;
import com.novel.user.dto.req.AuthorPointsConsumeReqDto;
import com.novel.user.service.AuthorService;
import lombok.RequiredArgsConstructor;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = AmqpConsts.AiDomainMq.TOPIC,
        selectorExpression = AmqpConsts.AiDomainMq.TAG_JOB_FAILED_V1,
        consumerGroup = AmqpConsts.AiDomainMq.CONSUMER_GROUP_USER_JOB_FAILED)
public class AiJobFailedListener implements RocketMQListener<String> {

    private final ObjectMapper objectMapper;
    private final InboxService inboxService;
    private final AuthorService authorService;

    @Override
    public void onMessage(String message) {
        try {
            EventEnvelope<AiJobFailedV1> envelope = objectMapper.readValue(message,
                    new TypeReference<EventEnvelope<AiJobFailedV1>>() {});
            AiJobFailedV1 event = envelope.payload();
            inboxService.consumeOnce(AmqpConsts.AiDomainMq.CONSUMER_GROUP_USER_JOB_FAILED,
                    envelope.eventId().toString(), envelope.eventType(), () -> rollback(event));
        } catch (Exception e) {
            throw new IllegalStateException("AI job failure compensation failed", e);
        }
    }

    private void rollback(AiJobFailedV1 event) {
        if (event.authorId() == null || event.billingTransactionId() == null
                || event.billingTransactionId().isBlank()) {
            throw new IllegalArgumentException("AI job failure event misses billing identity");
        }
        RestResp<Void> result = authorService.rollbackPoints(AuthorPointsConsumeReqDto.builder()
                .authorId(event.authorId())
                .requestId(event.billingTransactionId())
                .consumeType(2)
                .consumePoints(0)
                .build());
        if (!result.isOk()) {
            throw new IllegalStateException("points rollback rejected: " + result.getMessage());
        }
    }
}
