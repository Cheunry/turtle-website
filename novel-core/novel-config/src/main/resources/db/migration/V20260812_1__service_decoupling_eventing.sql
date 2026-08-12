CREATE TABLE IF NOT EXISTS domain_event_outbox (
    event_id CHAR(36) NOT NULL,
    producer VARCHAR(100) NOT NULL,
    destination VARCHAR(255) NOT NULL,
    aggregate_type VARCHAR(100) NOT NULL,
    aggregate_id VARCHAR(100) NOT NULL,
    aggregate_version BIGINT NOT NULL,
    event_type VARCHAR(150) NOT NULL,
    schema_version INT NOT NULL,
    payload JSON NOT NULL,
    status VARCHAR(20) NOT NULL,
    retry_count INT NOT NULL DEFAULT 0,
    next_retry_time DATETIME NOT NULL,
    last_error VARCHAR(500) NULL,
    create_time DATETIME NOT NULL,
    published_time DATETIME NULL,
    PRIMARY KEY (event_id),
    KEY idx_outbox_publish (producer, status, next_retry_time, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS consumed_event (
    consumer_group VARCHAR(150) NOT NULL,
    event_id CHAR(36) NOT NULL,
    event_type VARCHAR(150) NOT NULL,
    consumed_time DATETIME NOT NULL,
    PRIMARY KEY (consumer_group, event_id),
    KEY idx_consumed_time (consumed_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS book_user_profile_projection (
    user_id BIGINT NOT NULL,
    nickname VARCHAR(100) NULL,
    photo VARCHAR(500) NULL,
    status TINYINT NOT NULL,
    aggregate_version BIGINT NOT NULL,
    update_time DATETIME NOT NULL,
    PRIMARY KEY (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS book_author_identity_projection (
    user_id BIGINT NOT NULL,
    author_id BIGINT NULL,
    pen_name VARCHAR(100) NULL,
    status TINYINT NULL,
    aggregate_version BIGINT NOT NULL,
    update_time DATETIME NOT NULL,
    PRIMARY KEY (user_id),
    UNIQUE KEY uk_author_projection_author (author_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS user_book_summary_projection (
    book_id BIGINT NOT NULL,
    book_name VARCHAR(255) NULL,
    pic_url VARCHAR(500) NULL,
    author_id BIGINT NULL,
    author_name VARCHAR(100) NULL,
    book_status TINYINT NULL,
    audit_status TINYINT NULL,
    first_chapter_num INT NULL,
    last_chapter_num INT NULL,
    last_chapter_name VARCHAR(255) NULL,
    last_chapter_update_time DATETIME NULL,
    deleted TINYINT NOT NULL DEFAULT 0,
    aggregate_version BIGINT NOT NULL,
    update_time DATETIME NOT NULL,
    PRIMARY KEY (book_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
