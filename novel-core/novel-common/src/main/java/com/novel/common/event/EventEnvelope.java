package com.novel.common.event;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Versioned integration-event envelope shared by all services.
 */
public record EventEnvelope<T>(
        UUID eventId,
        String eventType,
        int schemaVersion,
        String producer,
        String aggregateType,
        String aggregateId,
        long aggregateVersion,
        Instant occurredAt,
        String traceId,
        T payload) {

    public EventEnvelope {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(producer, "producer");
        Objects.requireNonNull(aggregateType, "aggregateType");
        Objects.requireNonNull(aggregateId, "aggregateId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        Objects.requireNonNull(payload, "payload");
        if (schemaVersion < 1) {
            throw new IllegalArgumentException("schemaVersion must be positive");
        }
        if (aggregateVersion < 0) {
            throw new IllegalArgumentException("aggregateVersion must not be negative");
        }
    }

    public static <T> EventEnvelope<T> create(
            String eventType,
            String producer,
            String aggregateType,
            String aggregateId,
            long aggregateVersion,
            String traceId,
            T payload) {
        return new EventEnvelope<>(UUID.randomUUID(), eventType, 1, producer, aggregateType,
                aggregateId, aggregateVersion, Instant.now(), traceId, payload);
    }
}
