package com.novel.config.event;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.novel.common.event.EventEnvelope;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EventEnvelopeSerializationTest {

    @Test
    void versionedEnvelopeRoundTripsAsJson() throws Exception {
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        EventEnvelope<TestPayload> source = EventEnvelope.create("test.changed.v1", "producer",
                "Book", "9", 12L, "trace-1", new TestPayload("value"));

        String json = mapper.writeValueAsString(source);
        EventEnvelope<TestPayload> restored = mapper.readValue(json,
                new TypeReference<EventEnvelope<TestPayload>>() {});

        assertEquals(1, restored.schemaVersion());
        assertEquals(12L, restored.aggregateVersion());
        assertEquals("trace-1", restored.traceId());
        assertEquals(source.eventId(), restored.eventId());
        assertEquals("value", restored.payload().value());
    }

    private record TestPayload(String value) {}
}
