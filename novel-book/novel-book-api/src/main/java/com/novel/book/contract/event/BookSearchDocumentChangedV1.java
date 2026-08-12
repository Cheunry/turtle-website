package com.novel.book.contract.event;

import java.util.List;

public record BookSearchDocumentChangedV1(
        String operation,
        Long bookId,
        Integer workDirection,
        Long categoryId,
        String categoryName,
        String picUrl,
        String bookName,
        Long authorId,
        String authorName,
        String bookDesc,
        Integer score,
        Integer bookStatus,
        Long visitCount,
        Integer wordCount,
        Integer commentCount,
        String lastChapterName,
        Long lastChapterUpdateTime,
        Integer isVip,
        List<Float> embedding,
        Long version) {
    public static final String TYPE = "book.search-document.changed.v1";
}
