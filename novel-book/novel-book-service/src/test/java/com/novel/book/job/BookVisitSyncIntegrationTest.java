package com.novel.book.job;

import com.novel.book.config.BookVisitSyncProperties;
import com.novel.book.dao.entity.BookInfo;
import com.novel.book.dao.entity.BookVisitSyncBatch;
import com.novel.book.dao.mapper.BookInfoMapper;
import com.novel.book.service.BookVisitSyncLedgerService;
import com.novel.book.service.BookVisitSyncLedgerService.CommitResult;
import com.novel.common.constant.CacheConsts;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;

@Testcontainers(disabledWithoutDocker = true)
class BookVisitSyncIntegrationTest {

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("novel_book_test")
            .withUsername("novel")
            .withPassword("novel");

    @Container
    private static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine"))
            .withExposedPorts(6379);

    private static LettuceConnectionFactory redisConnectionFactory;
    private static StringRedisTemplate redisTemplate;
    private static JdbcTemplate jdbcTemplate;
    private static TransactionTemplate transactionTemplate;

    private BookVisitSyncProperties properties;
    private BookInfoMapper bookInfoMapper;
    private BookVisitSyncLedgerService ledgerService;

    @BeforeAll
    static void initializeInfrastructure() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        dataSource.setDriverClassName(MYSQL.getDriverClassName());
        jdbcTemplate = new JdbcTemplate(dataSource);
        transactionTemplate = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        jdbcTemplate.execute("CREATE TABLE book_info (id BIGINT NOT NULL PRIMARY KEY, "
                + "visit_count BIGINT NOT NULL DEFAULT 0) ENGINE=InnoDB");
        jdbcTemplate.execute("""
                CREATE TABLE book_visit_sync_batch (
                    batch_id CHAR(36) NOT NULL PRIMARY KEY,
                    item_count INT UNSIGNED NOT NULL,
                    total_delta BIGINT UNSIGNED NOT NULL,
                    payload_checksum CHAR(64) NOT NULL,
                    status VARCHAR(20) NOT NULL,
                    created_time DATETIME NOT NULL,
                    committed_time DATETIME NOT NULL,
                    KEY idx_visit_sync_committed_time (committed_time)
                ) ENGINE=InnoDB
                """);

        redisConnectionFactory = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        redisConnectionFactory.afterPropertiesSet();
        redisTemplate = new StringRedisTemplate(redisConnectionFactory);
        redisTemplate.afterPropertiesSet();
    }

    @AfterAll
    static void closeRedis() {
        if (redisConnectionFactory != null) {
            redisConnectionFactory.destroy();
        }
    }

    @BeforeEach
    void resetState() {
        redisTemplate.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushDb();
            return null;
        });
        jdbcTemplate.update("DELETE FROM book_visit_sync_batch");
        jdbcTemplate.update("DELETE FROM book_info");
        jdbcTemplate.update("INSERT INTO book_info(id, visit_count) VALUES (1,0),(2,0),(3,0)");

        properties = new BookVisitSyncProperties();
        properties.setLockTtl(Duration.ofSeconds(5));
        properties.setMaxPendingBatchesPerRun(20);
        properties.setDatabaseBatchSize(2);
        properties.setFailOnLegacyKeys(true);
        bookInfoMapper = jdbcBackedMapper();
        ledgerService = new BookVisitSyncLedgerService(
                jdbcTemplate, transactionTemplate, bookInfoMapper, properties);
    }

    @Test
    void rotatesBufferAndCommitsExactlyOnce() {
        redisTemplate.opsForHash().put(CacheConsts.BOOK_VISIT_COUNT_HASH, "1", "3");
        redisTemplate.opsForHash().put(CacheConsts.BOOK_VISIT_COUNT_HASH, "2", "5");

        newJob().syncVisitCount();

        assertThat(visitCount(1)).isEqualTo(3);
        assertThat(visitCount(2)).isEqualTo(5);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM book_visit_sync_batch", Integer.class))
                .isEqualTo(1);
        assertThat(redisTemplate.hasKey(CacheConsts.BOOK_VISIT_COUNT_HASH)).isFalse();
        assertThat(redisTemplate.opsForZSet().zCard(CacheConsts.BOOK_VISIT_SYNC_PENDING_ZSET)).isZero();
    }

    @Test
    void recoversAfterCommitBeforeRedisCleanupWithoutDoubleCounting() {
        String batchId = UUID.randomUUID().toString();
        long createdAt = System.currentTimeMillis();
        String batchKey = CacheConsts.BOOK_VISIT_SYNC_BATCH_HASH_PREFIX + batchId;
        redisTemplate.opsForHash().put(batchKey, "1", "7");
        redisTemplate.opsForZSet().add(CacheConsts.BOOK_VISIT_SYNC_PENDING_ZSET, batchId, createdAt);

        List<BookInfo> increments = increments(1, 7);
        assertThat(ledgerService.commit(batch(batchId, increments), increments)).isEqualTo(CommitResult.COMMITTED);
        newJob().syncVisitCount();

        assertThat(visitCount(1)).isEqualTo(7);
        assertThat(redisTemplate.hasKey(batchKey)).isFalse();
        assertThat(redisTemplate.opsForZSet().zCard(CacheConsts.BOOK_VISIT_SYNC_PENDING_ZSET)).isZero();
    }

    @Test
    void concurrentCommitOfSameBatchAppliesIncrementOnce() throws Exception {
        String batchId = UUID.randomUUID().toString();
        List<BookInfo> increments = increments(1, 11);
        BookVisitSyncBatch batch = batch(batchId, increments);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            List<Future<CommitResult>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                results.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return ledgerService.commit(batch, increments);
                }));
            }
            ready.await();
            start.countDown();
            assertThat(List.of(results.get(0).get(), results.get(1).get()))
                    .containsExactlyInAnyOrder(CommitResult.COMMITTED, CommitResult.ALREADY_COMMITTED);
        }
        assertThat(visitCount(1)).isEqualTo(11);
    }

    @Test
    void twoJobInstancesDoNotDoubleCountTheSameBuffer() throws Exception {
        redisTemplate.opsForHash().put(CacheConsts.BOOK_VISIT_COUNT_HASH, "1", "13");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    newJob().syncVisitCount();
                    return null;
                }));
            }
            ready.await();
            start.countDown();
            for (Future<?> future : futures) {
                future.get();
            }
        }

        assertThat(visitCount(1)).isEqualTo(13);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM book_visit_sync_batch", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void visitsArrivingAfterRotationStayInNewSourceBuffer() {
        redisTemplate.opsForHash().put(CacheConsts.BOOK_VISIT_COUNT_HASH, "1", "3");
        doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            List<BookInfo> values = invocation.getArgument(0);
            applyIncrements(values);
            redisTemplate.opsForHash().increment(CacheConsts.BOOK_VISIT_COUNT_HASH, "1", 4);
            return null;
        }).when(bookInfoMapper).batchUpdateVisitCount(anyList());

        newJob().syncVisitCount();

        assertThat(visitCount(1)).isEqualTo(3);
        assertThat(redisTemplate.opsForHash().get(CacheConsts.BOOK_VISIT_COUNT_HASH, "1"))
                .isEqualTo("4");
    }

    @Test
    void mapperFailureRollsBackLedgerAndAllUpdates() {
        AtomicInteger calls = new AtomicInteger();
        doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            List<BookInfo> values = invocation.getArgument(0);
            applyIncrements(values);
            if (calls.incrementAndGet() == 2) {
                throw new IllegalStateException("injected failure");
            }
            return null;
        }).when(bookInfoMapper).batchUpdateVisitCount(anyList());

        List<BookInfo> increments = List.of(book(1, 2), book(2, 3), book(3, 4));
        BookVisitSyncBatch batch = batch(UUID.randomUUID().toString(), increments);

        assertThatThrownBy(() -> ledgerService.commit(batch, increments))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("injected failure");
        assertThat(visitCount(1)).isZero();
        assertThat(visitCount(2)).isZero();
        assertThat(visitCount(3)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM book_visit_sync_batch", Integer.class))
                .isZero();
    }

    @Test
    void metadataConflictKeepsRedisBatchPending() {
        String batchId = UUID.randomUUID().toString();
        long createdAt = System.currentTimeMillis();
        List<BookInfo> committed = increments(1, 2);
        assertThat(ledgerService.commit(batch(batchId, committed), committed)).isEqualTo(CommitResult.COMMITTED);

        String batchKey = CacheConsts.BOOK_VISIT_SYNC_BATCH_HASH_PREFIX + batchId;
        redisTemplate.opsForHash().put(batchKey, "1", "9");
        redisTemplate.opsForZSet().add(CacheConsts.BOOK_VISIT_SYNC_PENDING_ZSET, batchId, createdAt);
        newJob().syncVisitCount();

        assertThat(visitCount(1)).isEqualTo(2);
        assertThat(redisTemplate.hasKey(batchKey)).isTrue();
        assertThat(redisTemplate.opsForZSet().score(CacheConsts.BOOK_VISIT_SYNC_PENDING_ZSET, batchId))
                .isNotNull();
    }

    @Test
    void missingPendingBatchStopsNewBufferRotation() {
        String missingBatchId = UUID.randomUUID().toString();
        redisTemplate.opsForZSet().add(
                CacheConsts.BOOK_VISIT_SYNC_PENDING_ZSET, missingBatchId, System.currentTimeMillis());
        redisTemplate.opsForHash().put(CacheConsts.BOOK_VISIT_COUNT_HASH, "1", "5");

        newJob().syncVisitCount();

        assertThat(visitCount(1)).isZero();
        assertThat(redisTemplate.opsForHash().get(CacheConsts.BOOK_VISIT_COUNT_HASH, "1"))
                .isEqualTo("5");
        assertThat(redisTemplate.opsForZSet().score(CacheConsts.BOOK_VISIT_SYNC_PENDING_ZSET, missingBatchId))
                .isNotNull();
    }

    @Test
    void legacyKeysFailStartupGuard() {
        redisTemplate.opsForHash().put(CacheConsts.BOOK_VISIT_COUNT_HASH + ":temp", "1", "1");
        BookVisitSyncLegacyKeyGuard guard = new BookVisitSyncLegacyKeyGuard(redisTemplate, properties);

        assertThatThrownBy(guard::assertNoLegacyKeys)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("旧版访问量同步批次");
    }

    private BookVisitSyncJob newJob() {
        BookVisitSyncLegacyKeyGuard guard = new BookVisitSyncLegacyKeyGuard(redisTemplate, properties);
        return new BookVisitSyncJob(redisTemplate, ledgerService, properties, guard, new SimpleMeterRegistry());
    }

    private BookInfoMapper jdbcBackedMapper() {
        BookInfoMapper mapper = Mockito.mock(BookInfoMapper.class);
        doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            List<BookInfo> values = invocation.getArgument(0);
            applyIncrements(values);
            return null;
        }).when(mapper).batchUpdateVisitCount(anyList());
        return mapper;
    }

    private void applyIncrements(List<BookInfo> increments) {
        for (BookInfo increment : increments) {
            jdbcTemplate.update("UPDATE book_info SET visit_count=visit_count+? WHERE id=?",
                    increment.getVisitCount(), increment.getId());
        }
    }

    private long visitCount(long bookId) {
        return jdbcTemplate.queryForObject("SELECT visit_count FROM book_info WHERE id=?", Long.class, bookId);
    }

    private List<BookInfo> increments(long bookId, long delta) {
        return List.of(book(bookId, delta));
    }

    private BookInfo book(long bookId, long delta) {
        BookInfo book = new BookInfo();
        book.setId(bookId);
        book.setVisitCount(delta);
        return book;
    }

    private BookVisitSyncBatch batch(String batchId, List<BookInfo> increments) {
        long total = increments.stream().mapToLong(BookInfo::getVisitCount).sum();
        StringBuilder canonical = new StringBuilder();
        increments.stream().sorted((a, b) -> Long.compare(a.getId(), b.getId()))
                .forEach(v -> canonical.append(v.getId()).append(':').append(v.getVisitCount()).append('\n'));
        return new BookVisitSyncBatch(batchId, increments.size(), total, sha256(canonical.toString()),
                "COMMITTED", LocalDateTime.now(), LocalDateTime.now());
    }

    private String sha256(String payload) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
