package com.novel.config.event;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.atomic.AtomicBoolean;

@Component
@ConditionalOnProperty(name = "novel.eventing.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class InboxService {

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    /** Runs the side effect and inbox insert atomically. Returns false for an already consumed event. */
    public boolean consumeOnce(String consumerGroup, String eventId, String eventType, Runnable sideEffect) {
        AtomicBoolean consumed = new AtomicBoolean(false);
        transactionTemplate.executeWithoutResult(status -> {
            try {
                jdbcTemplate.update("INSERT INTO consumed_event(consumer_group,event_id,event_type,consumed_time) "
                        + "VALUES (?,?,?,NOW())", consumerGroup, eventId, eventType);
            } catch (DuplicateKeyException duplicate) {
                return;
            }
            sideEffect.run();
            consumed.set(true);
        });
        return consumed.get();
    }
}
