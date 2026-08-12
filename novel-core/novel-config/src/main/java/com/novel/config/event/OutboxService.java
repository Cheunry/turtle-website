package com.novel.config.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.novel.common.event.EventEnvelope;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

@Component
@ConditionalOnProperty(name = "novel.eventing.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class OutboxService {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    @Value("${spring.application.name:unknown-service}")
    private String producer;

    /** Must be called inside the same transaction as the aggregate mutation. */
    public void append(String destination, EventEnvelope<?> event) {
        try {
            jdbcTemplate.update("""
                    INSERT INTO domain_event_outbox
                    (event_id, producer, destination, aggregate_type, aggregate_id, aggregate_version,
                     event_type, schema_version, payload, status, retry_count, next_retry_time, create_time)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', 0, NOW(), NOW())
                    """, event.eventId().toString(), producer, destination, event.aggregateType(),
                    event.aggregateId(), event.aggregateVersion(), event.eventType(), event.schemaVersion(),
                    objectMapper.writeValueAsString(event));
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("integration event cannot be serialized", e);
        }
    }
}
