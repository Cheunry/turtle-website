package com.novel.book.service;

import com.novel.book.config.BookVisitSyncProperties;
import com.novel.book.dao.entity.BookInfo;
import com.novel.book.dao.entity.BookVisitSyncBatch;
import com.novel.book.dao.mapper.BookInfoMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BookVisitSyncLedgerService {

    private static final String STATUS_COMMITTED = "COMMITTED";

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final BookInfoMapper bookInfoMapper;
    private final BookVisitSyncProperties properties;

    public CommitResult commit(BookVisitSyncBatch batch, List<BookInfo> increments) {
        return transactionTemplate.execute(status -> {
            int inserted = jdbcTemplate.update("""
                            INSERT IGNORE INTO book_visit_sync_batch
                            (batch_id, item_count, total_delta, payload_checksum, status, created_time, committed_time)
                            VALUES (?, ?, ?, ?, ?, ?, ?)
                            """,
                    batch.batchId(), batch.itemCount(), batch.totalDelta(), batch.payloadChecksum(),
                    STATUS_COMMITTED, batch.createdTime(), LocalDateTime.now());

            if (inserted == 0) {
                BookVisitSyncBatch existing = findRequired(batch.batchId());
                return metadataMatches(existing, batch)
                        ? CommitResult.ALREADY_COMMITTED
                        : CommitResult.METADATA_CONFLICT;
            }

            int batchSize = positive(properties.getDatabaseBatchSize(), "database-batch-size");
            for (int from = 0; from < increments.size(); from += batchSize) {
                int to = Math.min(from + batchSize, increments.size());
                bookInfoMapper.batchUpdateVisitCount(increments.subList(from, to));
            }
            return CommitResult.COMMITTED;
        });
    }

    public boolean isCommitted(String batchId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM book_visit_sync_batch WHERE batch_id=? AND status=?",
                Integer.class, batchId, STATUS_COMMITTED);
        return count != null && count > 0;
    }

    private BookVisitSyncBatch findRequired(String batchId) {
        return jdbcTemplate.queryForObject("""
                        SELECT batch_id, item_count, total_delta, payload_checksum, status, created_time, committed_time
                        FROM book_visit_sync_batch WHERE batch_id=?
                        """,
                (rs, rowNum) -> new BookVisitSyncBatch(
                        rs.getString("batch_id"),
                        rs.getInt("item_count"),
                        rs.getLong("total_delta"),
                        rs.getString("payload_checksum"),
                        rs.getString("status"),
                        rs.getTimestamp("created_time").toLocalDateTime(),
                        rs.getTimestamp("committed_time").toLocalDateTime()),
                batchId);
    }

    private boolean metadataMatches(BookVisitSyncBatch existing, BookVisitSyncBatch incoming) {
        return STATUS_COMMITTED.equals(existing.status())
                && existing.itemCount() == incoming.itemCount()
                && existing.totalDelta() == incoming.totalDelta()
                && existing.payloadChecksum().equals(incoming.payloadChecksum());
    }

    private int positive(int value, String propertyName) {
        if (value <= 0) {
            throw new IllegalStateException("novel.book.visit-sync." + propertyName + " must be positive");
        }
        return value;
    }

    public enum CommitResult {
        COMMITTED,
        ALREADY_COMMITTED,
        METADATA_CONFLICT
    }
}
