package com.novel.book.dao.entity;

import java.time.LocalDateTime;

public record BookVisitSyncBatch(
        String batchId,
        int itemCount,
        long totalDelta,
        String payloadChecksum,
        String status,
        LocalDateTime createdTime,
        LocalDateTime committedTime
) {
}
