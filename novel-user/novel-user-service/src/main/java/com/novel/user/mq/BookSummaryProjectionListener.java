package com.novel.user.mq;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.novel.book.contract.BookSummarySnapshot;
import com.novel.book.contract.event.BookshelfBookSummaryChangedV1;
import com.novel.common.constant.AmqpConsts;
import com.novel.common.event.EventEnvelope;
import com.novel.config.event.InboxService;
import lombok.RequiredArgsConstructor;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;

@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = AmqpConsts.BookChangeMq.TOPIC,
        selectorExpression = AmqpConsts.BookChangeMq.TAG_BOOKSHELF_SUMMARY_V1,
        consumerGroup = AmqpConsts.BookChangeMq.CONSUMER_GROUP_BOOKSHELF_PROJECTION)
public class BookSummaryProjectionListener implements RocketMQListener<String> {

    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbcTemplate;
    private final InboxService inboxService;

    @Override
    public void onMessage(String message) {
        try {
            EventEnvelope<BookshelfBookSummaryChangedV1> envelope = objectMapper.readValue(message,
                    new TypeReference<EventEnvelope<BookshelfBookSummaryChangedV1>>() {});
            inboxService.consumeOnce(AmqpConsts.BookChangeMq.CONSUMER_GROUP_BOOKSHELF_PROJECTION,
                    envelope.eventId().toString(), envelope.eventType(), () -> upsert(envelope.payload().summary()));
        } catch (Exception e) {
            throw new IllegalStateException("bookshelf projection failed", e);
        }
    }

    private void upsert(BookSummarySnapshot book) {
        jdbcTemplate.update("""
                INSERT INTO user_book_summary_projection
                (book_id,book_name,pic_url,author_id,author_name,book_status,audit_status,first_chapter_num,
                 last_chapter_num,last_chapter_name,last_chapter_update_time,deleted,aggregate_version,update_time)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,NOW())
                ON DUPLICATE KEY UPDATE
                book_name=IF(VALUES(aggregate_version)>=aggregate_version,VALUES(book_name),book_name),
                pic_url=IF(VALUES(aggregate_version)>=aggregate_version,VALUES(pic_url),pic_url),
                author_id=IF(VALUES(aggregate_version)>=aggregate_version,VALUES(author_id),author_id),
                author_name=IF(VALUES(aggregate_version)>=aggregate_version,VALUES(author_name),author_name),
                book_status=IF(VALUES(aggregate_version)>=aggregate_version,VALUES(book_status),book_status),
                audit_status=IF(VALUES(aggregate_version)>=aggregate_version,VALUES(audit_status),audit_status),
                first_chapter_num=IF(VALUES(aggregate_version)>=aggregate_version,VALUES(first_chapter_num),first_chapter_num),
                last_chapter_num=IF(VALUES(aggregate_version)>=aggregate_version,VALUES(last_chapter_num),last_chapter_num),
                last_chapter_name=IF(VALUES(aggregate_version)>=aggregate_version,VALUES(last_chapter_name),last_chapter_name),
                last_chapter_update_time=IF(VALUES(aggregate_version)>=aggregate_version,VALUES(last_chapter_update_time),last_chapter_update_time),
                deleted=IF(VALUES(aggregate_version)>=aggregate_version,VALUES(deleted),deleted),
                update_time=IF(VALUES(aggregate_version)>=aggregate_version,NOW(),update_time),
                aggregate_version=GREATEST(aggregate_version,VALUES(aggregate_version))
                """, book.bookId(), book.bookName(), book.picUrl(), book.authorId(), book.authorName(),
                book.bookStatus(), book.auditStatus(), book.firstChapterNum(), book.lastChapterNum(),
                book.lastChapterName(), book.lastChapterUpdateTime() == null ? null : Timestamp.from(book.lastChapterUpdateTime()),
                book.deleted() ? 1 : 0, book.version());
    }
}
