package com.novel.ai.contract.event;

import java.time.Instant;

public record AiJobFailedV1(
        String jobId,
        String billingTransactionId,
        Long authorId,
        String failureCode,
        String failureMessage,
        Instant failedAt) {
    public static final String TYPE = "ai.job.failed.v1";
}
