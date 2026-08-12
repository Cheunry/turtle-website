package com.novel.ai.mq;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.novel.ai.contract.event.AuditExperienceUpsertRequestedV1;
import com.novel.ai.dto.req.AuditExperienceUpsertReqDto;
import com.novel.ai.dto.req.AuditRuleReqDto;
import com.novel.ai.dto.resp.AuditRuleRespDto;
import com.novel.ai.rag.AuditExperienceIndexer;
import com.novel.ai.service.TextService;
import com.novel.common.constant.AmqpConsts;
import com.novel.common.event.EventEnvelope;
import com.novel.common.resp.RestResp;
import com.novel.config.event.InboxService;
import lombok.RequiredArgsConstructor;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = AmqpConsts.AiDomainMq.TOPIC,
        selectorExpression = AmqpConsts.AiDomainMq.TAG_AUDIT_EXPERIENCE_UPSERT_V1,
        consumerGroup = AmqpConsts.AiDomainMq.CONSUMER_GROUP_AI_AUDIT_EXPERIENCE)
public class AuditExperienceUpsertListener implements RocketMQListener<String> {

    private final ObjectMapper objectMapper;
    private final InboxService inboxService;
    private final TextService textService;
    private final AuditExperienceIndexer indexer;

    @Override
    public void onMessage(String message) {
        try {
            EventEnvelope<AuditExperienceUpsertRequestedV1> envelope = objectMapper.readValue(message,
                    new TypeReference<EventEnvelope<AuditExperienceUpsertRequestedV1>>() {});
            inboxService.consumeOnce(AmqpConsts.AiDomainMq.CONSUMER_GROUP_AI_AUDIT_EXPERIENCE,
                    envelope.eventId().toString(), envelope.eventType(), () -> upsert(envelope.payload()));
        } catch (Exception e) {
            throw new IllegalStateException("audit experience event failed", e);
        }
    }

    private void upsert(AuditExperienceUpsertRequestedV1 event) {
        String label = event.violationLabel();
        String snippet = event.keySnippet();
        String rule = event.auditRule();
        if ((label == null || label.isBlank()) && event.contentText() != null) {
            RestResp<AuditRuleRespDto> extracted = textService.extractAuditRule(AuditRuleReqDto.builder()
                    .contentText(event.contentText())
                    .auditStatus(event.auditStatus())
                    .auditReason(event.auditReason())
                    .build());
            if (!extracted.isOk() || extracted.getData() == null) {
                throw new IllegalStateException("audit rule extraction rejected: " + extracted.getMessage());
            }
            label = extracted.getData().getViolationLabel();
            snippet = extracted.getData().getKeySnippet();
            rule = extracted.getData().getAuditRule();
        }

        AuditExperienceUpsertReqDto request = new AuditExperienceUpsertReqDto();
        request.setAuditId(event.auditId());
        request.setAuditStatus(event.auditStatus());
        request.setSourceType(event.sourceType());
        request.setSourceId(event.sourceId());
        request.setViolationLabel(label);
        request.setKeySnippet(snippet);
        request.setAuditRule(rule);
        request.setConfidence(event.confidence() == null ? null : BigDecimal.valueOf(event.confidence()));
        request.setCreatedAtMs(event.createdAt() == null ? null : event.createdAt().toEpochMilli());
        AuditExperienceIndexer.IndexResult result = indexer.upsert(List.of(request), false);
        if (result.getFailed() > 0 || result.getAccepted() == 0) {
            throw new IllegalStateException("audit experience was not indexed");
        }
    }
}
