package com.novel.book.mq;

import com.novel.book.contract.event.BookSearchDocumentChangedV1;
import com.novel.book.contract.BookSummarySnapshot;
import com.novel.book.contract.event.BookshelfBookSummaryChangedV1;
import com.novel.book.dao.entity.BookInfo;
import com.novel.book.dao.mapper.BookInfoMapper;
import com.novel.common.constant.AmqpConsts;
import com.novel.common.event.EventEnvelope;
import com.novel.config.event.OutboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.ZoneId;

@Component
@RequiredArgsConstructor
public class BookSearchDocumentEventPublisher {

    private final BookInfoMapper bookInfoMapper;
    private final OutboxService outboxService;

    public void publishUpsertAfterCommit(Long bookId) {
        EventEnvelope<BookSearchDocumentChangedV1> event = buildUpsert(bookId);
        if (event != null) {
            send(event);
            BookInfo book = bookInfoMapper.selectById(bookId);
            if (book != null) sendBookshelfSummary(book);
        }
    }

    public EventEnvelope<BookSearchDocumentChangedV1> buildUpsert(Long bookId) {
        BookInfo book = bookInfoMapper.selectById(bookId);
        if (book == null || !Integer.valueOf(1).equals(book.getAuditStatus())) {
            return buildDelete(bookId, book == null || book.getVersion() == null ? 0L : book.getVersion().longValue());
        }
        long version = book.getVersion() == null ? 0L : book.getVersion().longValue();
        long chapterUpdatedAt = book.getLastChapterUpdateTime() == null ? 0L
                : book.getLastChapterUpdateTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        BookSearchDocumentChangedV1 payload = new BookSearchDocumentChangedV1(
                "UPSERT", book.getId(), book.getWorkDirection(), book.getCategoryId(), book.getCategoryName(),
                book.getPicUrl(), book.getBookName(), book.getAuthorId(), book.getAuthorName(), book.getBookDesc(),
                book.getScore(), book.getBookStatus(), book.getVisitCount(), book.getWordCount(),
                book.getCommentCount(), book.getLastChapterName(), chapterUpdatedAt, book.getIsVip(), null, version);
        return EventEnvelope.create(BookSearchDocumentChangedV1.TYPE, "novel-book-service",
                "BOOK", String.valueOf(bookId), version, null, payload);
    }

    public EventEnvelope<BookSearchDocumentChangedV1> buildDelete(Long bookId, long version) {
        BookSearchDocumentChangedV1 payload = new BookSearchDocumentChangedV1(
                "DELETE", bookId, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, version);
        return EventEnvelope.create(BookSearchDocumentChangedV1.TYPE, "novel-book-service",
                "BOOK", String.valueOf(bookId), version, null, payload);
    }

    public void send(EventEnvelope<BookSearchDocumentChangedV1> event) {
        outboxService.append(AmqpConsts.BookChangeMq.TOPIC + ":"
                + AmqpConsts.BookChangeMq.TAG_SEARCH_DOCUMENT_V1, event);
    }

    private void sendBookshelfSummary(BookInfo book) {
        long version = book.getVersion() == null ? 0L : book.getVersion().longValue();
        BookSummarySnapshot summary = new BookSummarySnapshot(book.getId(), book.getBookName(), book.getPicUrl(),
                book.getAuthorId(), book.getAuthorName(), book.getBookStatus(), book.getAuditStatus(), 1,
                book.getLastChapterNum(), book.getLastChapterName(),
                book.getLastChapterUpdateTime() == null ? null
                        : book.getLastChapterUpdateTime().atZone(ZoneId.systemDefault()).toInstant(),
                version, false);
        EventEnvelope<BookshelfBookSummaryChangedV1> event = EventEnvelope.create(
                BookshelfBookSummaryChangedV1.TYPE, "novel-book-service", "BOOK",
                String.valueOf(book.getId()), version, null, new BookshelfBookSummaryChangedV1(summary));
        outboxService.append(AmqpConsts.BookChangeMq.TOPIC + ":"
                + AmqpConsts.BookChangeMq.TAG_BOOKSHELF_SUMMARY_V1, event);
    }
}
