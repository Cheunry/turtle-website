package com.novel.ai.contract.event;

import java.time.Instant;

public record AuditExperienceUpsertRequestedV1(
        Long auditId,
        Integer auditStatus,
        String contentText,
        String auditReason,
        String violationLabel,
        String keySnippet,
        String auditRule,
        Double confidence,
        String sourceType,
        Long sourceId,
        Long version,
        Instant createdAt) {
    public static final String TYPE = "ai.audit-experience.upsert-requested.v1";
}
