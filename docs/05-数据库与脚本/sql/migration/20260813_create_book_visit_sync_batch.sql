CREATE TABLE IF NOT EXISTS book_visit_sync_batch (
    batch_id CHAR(36) NOT NULL,
    item_count INT UNSIGNED NOT NULL,
    total_delta BIGINT UNSIGNED NOT NULL,
    payload_checksum CHAR(64) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_time DATETIME NOT NULL,
    committed_time DATETIME NOT NULL,
    PRIMARY KEY (batch_id),
    KEY idx_visit_sync_committed_time (committed_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='书籍访问量同步幂等批次账本';
