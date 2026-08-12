package com.novel.book.contract;

import java.time.Instant;

public record BookSummarySnapshot(
        Long bookId,
        String bookName,
        String picUrl,
        Long authorId,
        String authorName,
        Integer bookStatus,
        Integer auditStatus,
        Integer firstChapterNum,
        Integer lastChapterNum,
        String lastChapterName,
        Instant lastChapterUpdateTime,
        Long version,
        boolean deleted) {
}
