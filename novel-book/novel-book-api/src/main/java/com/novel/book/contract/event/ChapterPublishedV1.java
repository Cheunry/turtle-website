package com.novel.book.contract.event;

import java.time.Instant;

public record ChapterPublishedV1(
        Long bookId,
        String bookName,
        Long chapterId,
        Integer chapterNum,
        String chapterName,
        Long authorId,
        Instant publishedAt,
        Long version) {
    public static final String TYPE = "book.chapter.published.v1";
}
