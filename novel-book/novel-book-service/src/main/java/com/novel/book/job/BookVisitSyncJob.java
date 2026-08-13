package com.novel.book.job;

import com.novel.book.config.BookVisitSyncProperties;
import com.novel.book.dao.entity.BookInfo;
import com.novel.book.dao.entity.BookVisitSyncBatch;
import com.novel.book.service.BookVisitSyncLedgerService;
import com.novel.book.service.BookVisitSyncLedgerService.CommitResult;
import com.novel.common.constant.CacheConsts;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

@Component
@RequiredArgsConstructor
@Slf4j
public class BookVisitSyncJob {

    private static final String ALERT_PREFIX = "[MONITOR_ALERT][BOOK_VISIT_SYNC]";
    private static final DefaultRedisScript<Long> ROTATE_BATCH_SCRIPT = script(
            "lua/rotateVisitCountBatch.lua", Long.class);
    @SuppressWarnings("rawtypes")
    private static final DefaultRedisScript<List> CLEANUP_BATCH_SCRIPT = script(
            "lua/cleanupVisitCountBatch.lua", List.class);
    private static final DefaultRedisScript<Long> RELEASE_LOCK_SCRIPT = script(
            "lua/releaseVisitSyncLock.lua", Long.class);

    private final StringRedisTemplate stringRedisTemplate;
    private final BookVisitSyncLedgerService ledgerService;
    private final BookVisitSyncProperties properties;
    private final BookVisitSyncLegacyKeyGuard legacyKeyGuard;
    private final MeterRegistry meterRegistry;

    private final AtomicLong pendingBatchGauge = new AtomicLong();
    private final AtomicLong oldestPendingAgeSecondsGauge = new AtomicLong();

    @PostConstruct
    void registerMetrics() {
        Gauge.builder("novel.book.visit.sync.pending", pendingBatchGauge, AtomicLong::get)
                .description("Number of visit-count batches waiting for MySQL commit or Redis cleanup")
                .register(meterRegistry);
        Gauge.builder("novel.book.visit.sync.oldest.age.seconds", oldestPendingAgeSecondsGauge, AtomicLong::get)
                .description("Age in seconds of the oldest pending visit-count batch")
                .register(meterRegistry);
    }

    @Scheduled(cron = "${novel.book.visit-sync.cron:0 0/2 * * * ?}")
    public void syncVisitCount() {
        if (!properties.isEnabled()) {
            return;
        }
        validateProperties();
        legacyKeyGuard.assertNoLegacyKeys();

        String lockToken = UUID.randomUUID().toString();
        Boolean acquired = stringRedisTemplate.opsForValue().setIfAbsent(
                CacheConsts.BOOK_VISIT_SYNC_LOCK_KEY,
                lockToken,
                properties.getLockTtl().toMillis(),
                TimeUnit.MILLISECONDS);
        if (!Boolean.TRUE.equals(acquired)) {
            meterRegistry.counter("novel.book.visit.sync.lock.skipped").increment();
            refreshPendingMetrics();
            log.debug("访问量同步锁已由其他实例持有，本轮跳过");
            return;
        }

        try {
            if (!processPendingBatches()) {
                return;
            }
            rotateAndProcessCurrentBuffer();
        } catch (Exception e) {
            meterRegistry.counter("novel.book.visit.sync.failures", "stage", "job").increment();
            log.error("{} 访问量同步任务失败，Redis 批次将保留", ALERT_PREFIX, e);
        } finally {
            refreshPendingMetrics();
            releaseLock(lockToken);
        }
    }

    private boolean processPendingBatches() {
        int limit = positive(properties.getMaxPendingBatchesPerRun(), "max-pending-batches-per-run");
        Set<ZSetOperations.TypedTuple<String>> tuples = stringRedisTemplate.opsForZSet()
                .rangeWithScores(CacheConsts.BOOK_VISIT_SYNC_PENDING_ZSET, 0, limit - 1L);
        if (tuples == null || tuples.isEmpty()) {
            return true;
        }

        for (ZSetOperations.TypedTuple<String> tuple : tuples) {
            String batchId = tuple.getValue();
            if (batchId == null || batchId.isBlank() || tuple.getScore() == null) {
                log.error("{} pending ZSet 包含非法批次记录，停止同步", ALERT_PREFIX);
                meterRegistry.counter("novel.book.visit.sync.failures", "stage", "pending_metadata").increment();
                return false;
            }
            if (!processBatch(batchId, tuple.getScore().longValue())) {
                return false;
            }
        }

        Long remaining = stringRedisTemplate.opsForZSet().zCard(CacheConsts.BOOK_VISIT_SYNC_PENDING_ZSET);
        if (remaining != null && remaining > 0) {
            log.warn("访问量待处理批次仍有 {} 个，本轮不轮换新缓冲", remaining);
            return false;
        }
        return true;
    }

    private void rotateAndProcessCurrentBuffer() {
        String batchId = UUID.randomUUID().toString();
        long createdAtMillis = System.currentTimeMillis();
        String batchKey = batchKey(batchId);
        Long itemCount = stringRedisTemplate.execute(
                ROTATE_BATCH_SCRIPT,
                List.of(CacheConsts.BOOK_VISIT_COUNT_HASH, batchKey, CacheConsts.BOOK_VISIT_SYNC_PENDING_ZSET),
                batchId,
                String.valueOf(createdAtMillis));
        if (itemCount == null) {
            throw new IllegalStateException("访问量缓冲轮换脚本未返回结果");
        }
        if (itemCount < 0) {
            throw new IllegalStateException("访问量批次 Key 冲突: " + batchId);
        }
        if (itemCount == 0) {
            return;
        }
        processBatch(batchId, createdAtMillis);
    }

    private boolean processBatch(String batchId, long createdAtMillis) {
        String batchKey = batchKey(batchId);
        Map<Object, Object> rawBatch = stringRedisTemplate.opsForHash().entries(batchKey);
        if (rawBatch.isEmpty()) {
            if (ledgerService.isCommitted(batchId)) {
                cleanupBatch(batchId, batchKey);
                meterRegistry.counter("novel.book.visit.sync.idempotent.hits", "reason", "missing_redis_batch")
                        .increment();
                log.warn("批次 {} 已提交但 Redis Hash 不存在，已清理 pending 记录", batchId);
                return true;
            }
            meterRegistry.counter("novel.book.visit.sync.failures", "stage", "missing_batch").increment();
            log.error("{} pending 批次 {} 对应的 Redis Hash 不存在且无提交账本，停止同步",
                    ALERT_PREFIX, batchId);
            return false;
        }

        ParsedBatch parsed;
        try {
            parsed = parseBatch(rawBatch);
        } catch (RuntimeException e) {
            meterRegistry.counter("novel.book.visit.sync.failures", "stage", "invalid_payload").increment();
            log.error("{} 批次 {} 内容非法，保留批次并停止同步", ALERT_PREFIX, batchId, e);
            return false;
        }

        BookVisitSyncBatch ledgerBatch = new BookVisitSyncBatch(
                batchId,
                parsed.increments().size(),
                parsed.totalDelta(),
                parsed.checksum(),
                "COMMITTED",
                LocalDateTime.ofInstant(Instant.ofEpochMilli(createdAtMillis), ZoneId.systemDefault()),
                LocalDateTime.now());
        CommitResult result;
        try {
            result = Objects.requireNonNull(
                    ledgerService.commit(ledgerBatch, parsed.increments()), "访问量账本事务未返回结果");
        } catch (Exception e) {
            meterRegistry.counter("novel.book.visit.sync.failures", "stage", "database").increment();
            log.error("{} 批次 {} 数据库事务失败，保留 Redis 批次等待重试", ALERT_PREFIX, batchId, e);
            return false;
        }
        if (result == CommitResult.METADATA_CONFLICT) {
            meterRegistry.counter("novel.book.visit.sync.checksum.conflicts").increment();
            log.error("{} 批次 {} 与 MySQL 账本元数据不一致，保留 Redis 批次并停止同步",
                    ALERT_PREFIX, batchId);
            return false;
        }
        if (result == CommitResult.ALREADY_COMMITTED) {
            meterRegistry.counter("novel.book.visit.sync.idempotent.hits", "reason", "ledger_exists")
                    .increment();
        } else {
            meterRegistry.counter("novel.book.visit.sync.committed").increment();
        }
        try {
            cleanupBatch(batchId, batchKey);
        } catch (Exception e) {
            meterRegistry.counter("novel.book.visit.sync.failures", "stage", "redis_cleanup").increment();
            log.error("{} 批次 {} 已提交 MySQL，但 Redis 清理失败；下轮将通过账本幂等清理",
                    ALERT_PREFIX, batchId, e);
            return false;
        }
        log.info("访问量批次同步完成，batchId={}，itemCount={}，totalDelta={}，result={}",
                batchId, parsed.increments().size(), parsed.totalDelta(), result);
        return true;
    }

    private ParsedBatch parseBatch(Map<Object, Object> rawBatch) {
        List<BookInfo> increments = new ArrayList<>(rawBatch.size());
        for (Map.Entry<Object, Object> entry : rawBatch.entrySet()) {
            long bookId = parsePositiveLong(entry.getKey(), "bookId");
            long delta = parsePositiveLong(entry.getValue(), "delta");
            BookInfo book = new BookInfo();
            book.setId(bookId);
            book.setVisitCount(delta);
            increments.add(book);
        }
        increments.sort(Comparator.comparing(BookInfo::getId));

        long totalDelta = 0L;
        StringBuilder canonicalPayload = new StringBuilder(increments.size() * 24);
        for (BookInfo increment : increments) {
            totalDelta = Math.addExact(totalDelta, increment.getVisitCount());
            canonicalPayload.append(increment.getId()).append(':')
                    .append(increment.getVisitCount()).append('\n');
        }
        return new ParsedBatch(increments, totalDelta, sha256(canonicalPayload.toString()));
    }

    private long parsePositiveLong(Object raw, String field) {
        if (raw == null) {
            throw new IllegalArgumentException(field + " 不能为空");
        }
        long value;
        try {
            value = Long.parseLong(raw.toString());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(field + " 不是合法整数: " + raw, e);
        }
        if (value <= 0) {
            throw new IllegalArgumentException(field + " 必须为正数: " + value);
        }
        return value;
    }

    private String sha256(String payload) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JVM 不支持 SHA-256", e);
        }
    }

    private void cleanupBatch(String batchId, String batchKey) {
        List<?> result = stringRedisTemplate.execute(
                CLEANUP_BATCH_SCRIPT,
                List.of(batchKey, CacheConsts.BOOK_VISIT_SYNC_PENDING_ZSET),
                batchId);
        if (result == null || result.size() < 2) {
            throw new IllegalStateException("批次清理脚本未返回完整结果: " + batchId);
        }
    }

    private void refreshPendingMetrics() {
        try {
            Long count = stringRedisTemplate.opsForZSet().zCard(CacheConsts.BOOK_VISIT_SYNC_PENDING_ZSET);
            pendingBatchGauge.set(count == null ? 0 : count);
            Set<ZSetOperations.TypedTuple<String>> oldest = stringRedisTemplate.opsForZSet()
                    .rangeWithScores(CacheConsts.BOOK_VISIT_SYNC_PENDING_ZSET, 0, 0);
            long ageSeconds = 0L;
            if (oldest != null && !oldest.isEmpty()) {
                Double score = oldest.iterator().next().getScore();
                if (score != null) {
                    ageSeconds = Math.max(0L, (System.currentTimeMillis() - score.longValue()) / 1000L);
                }
            }
            oldestPendingAgeSecondsGauge.set(ageSeconds);
        } catch (Exception e) {
            log.warn("刷新访问量 pending 指标失败", e);
        }
    }

    private void releaseLock(String lockToken) {
        try {
            stringRedisTemplate.execute(
                    RELEASE_LOCK_SCRIPT,
                    List.of(CacheConsts.BOOK_VISIT_SYNC_LOCK_KEY),
                    lockToken);
        } catch (Exception e) {
            log.warn("释放访问量同步锁失败，等待租约自动过期，token={}", lockToken, e);
        }
    }

    private String batchKey(String batchId) {
        return CacheConsts.BOOK_VISIT_SYNC_BATCH_HASH_PREFIX + batchId;
    }

    private void validateProperties() {
        positive(properties.getMaxPendingBatchesPerRun(), "max-pending-batches-per-run");
        positive(properties.getDatabaseBatchSize(), "database-batch-size");
        if (properties.getLockTtl() == null || properties.getLockTtl().isZero()
                || properties.getLockTtl().isNegative()) {
            throw new IllegalStateException("novel.book.visit-sync.lock-ttl must be positive");
        }
    }

    private int positive(int value, String propertyName) {
        if (value <= 0) {
            throw new IllegalStateException("novel.book.visit-sync." + propertyName + " must be positive");
        }
        return value;
    }

    private static <T> DefaultRedisScript<T> script(String classpath, Class<T> resultType) {
        DefaultRedisScript<T> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource(classpath));
        script.setResultType(resultType);
        return script;
    }

    private record ParsedBatch(List<BookInfo> increments, long totalDelta, String checksum) {
    }
}
