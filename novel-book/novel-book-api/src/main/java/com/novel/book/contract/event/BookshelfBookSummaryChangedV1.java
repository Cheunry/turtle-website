package com.novel.book.contract.event;

import com.novel.book.contract.BookSummarySnapshot;

public record BookshelfBookSummaryChangedV1(BookSummarySnapshot summary) {
    public static final String TYPE = "book.bookshelf-summary.changed.v1";
}
