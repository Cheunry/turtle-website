package com.novel.book.mq;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.novel.common.constant.AmqpConsts;
import com.novel.common.event.EventEnvelope;
import com.novel.config.event.InboxService;
import com.novel.user.contract.event.AuthorIdentityChangedV1;
import lombok.RequiredArgsConstructor;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = AmqpConsts.UserDomainMq.TOPIC,
        selectorExpression = AmqpConsts.UserDomainMq.TAG_AUTHOR_IDENTITY_CHANGED_V1,
        consumerGroup = AmqpConsts.UserDomainMq.CONSUMER_GROUP_BOOK_AUTHOR)
public class AuthorIdentityProjectionListener implements RocketMQListener<String> {
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbcTemplate;
    private final InboxService inboxService;

    @Override public void onMessage(String message) {
        try {
            EventEnvelope<AuthorIdentityChangedV1> event = objectMapper.readValue(message,
                    new TypeReference<EventEnvelope<AuthorIdentityChangedV1>>() {});
            inboxService.consumeOnce(AmqpConsts.UserDomainMq.CONSUMER_GROUP_BOOK_AUTHOR,
                    event.eventId().toString(), event.eventType(), () -> upsert(event.payload()));
        } catch (Exception e) {
            throw new IllegalStateException("author identity projection failed", e);
        }
    }

    private void upsert(AuthorIdentityChangedV1 author) {
        jdbcTemplate.update("""
                INSERT INTO book_author_identity_projection(user_id,author_id,pen_name,status,aggregate_version,update_time)
                VALUES (?,?,?,?,?,NOW())
                ON DUPLICATE KEY UPDATE
                author_id=IF(VALUES(aggregate_version)>=aggregate_version,VALUES(author_id),author_id),
                pen_name=IF(VALUES(aggregate_version)>=aggregate_version,VALUES(pen_name),pen_name),
                status=IF(VALUES(aggregate_version)>=aggregate_version,VALUES(status),status),
                update_time=IF(VALUES(aggregate_version)>=aggregate_version,NOW(),update_time),
                aggregate_version=GREATEST(aggregate_version,VALUES(aggregate_version))
                """, author.userId(), author.authorId(), author.penName(), author.status(), author.identityVersion());
    }
}
