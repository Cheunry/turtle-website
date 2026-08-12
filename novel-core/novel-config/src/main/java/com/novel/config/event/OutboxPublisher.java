package com.novel.config.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

import java.util.List;

@Slf4j
@Component
@ConditionalOnProperty(
        name = {"novel.eventing.enabled", "novel.eventing.outbox.enabled"},
        havingValue = "true",
        matchIfMissing = true
)
@RequiredArgsConstructor
public class OutboxPublisher {

    private static final int MAX_RETRIES = 12;
    private final JdbcTemplate jdbcTemplate;
    private final RocketMQTemplate rocketMQTemplate;

    @Value("${spring.application.name:unknown-service}")
    private String producer;

    @Scheduled(fixedDelayString = "${novel.eventing.outbox-poll-ms:1000}")
    public void publishPending() {
        List<OutboxRow> rows = jdbcTemplate.query("""
                SELECT event_id, destination, payload, retry_count
                FROM domain_event_outbox
                WHERE producer = ? AND status IN ('PENDING','RETRY') AND next_retry_time <= NOW()
                ORDER BY create_time LIMIT 100
                """, (rs, rowNum) -> new OutboxRow(rs.getString(1), rs.getString(2),
                rs.getString(3), rs.getInt(4)), producer);
        rows.forEach(this::publishOne);
    }

    private void publishOne(OutboxRow row) {
        try {
            rocketMQTemplate.convertAndSend(row.destination(), row.payload());
            jdbcTemplate.update("UPDATE domain_event_outbox SET status='PUBLISHED', published_time=NOW() "
                    + "WHERE event_id=? AND status<>'PUBLISHED'", row.eventId());
        } catch (Exception e) {
            int retries = row.retryCount() + 1;
            String status = retries >= MAX_RETRIES ? "FAILED" : "RETRY";
            long delaySeconds = Math.min(300L, 1L << Math.min(retries, 8));
            jdbcTemplate.update("UPDATE domain_event_outbox SET status=?, retry_count=?, "
                            + "next_retry_time=DATE_ADD(NOW(), INTERVAL ? SECOND), last_error=? WHERE event_id=?",
                    status, retries, delaySeconds, abbreviate(e.getMessage()), row.eventId());
            log.error("Outbox publish failed eventId={} retries={} status={}", row.eventId(), retries, status, e);
        }
    }

    private String abbreviate(String value) {
        if (value == null) return null;
        return value.length() <= 500 ? value : value.substring(0, 500);
    }

    private record OutboxRow(String eventId, String destination, String payload, int retryCount) {}
}
