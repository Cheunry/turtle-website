package com.novel.ai.contract.event;

import java.time.Instant;
import java.util.List;

public record ContentAuditCompletedV1(
        String requestId,
        String contentType,
        Long contentId,
        Long bookId,
        Long authorId,
        Integer auditStatus,
        Double confidence,
        String reason,
        List<String> labels,
        List<String> sensitiveWordHits,
        boolean success,
        String failureMessage,
        Long contentVersion,
        Instant completedAt) {
    public static final String TYPE = "ai.content-audit.completed.v1";
}
