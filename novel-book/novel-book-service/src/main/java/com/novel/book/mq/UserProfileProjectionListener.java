package com.novel.book.mq;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.novel.common.constant.AmqpConsts;
import com.novel.common.event.EventEnvelope;
import com.novel.config.event.InboxService;
import com.novel.user.contract.event.UserProfileChangedV1;
import lombok.RequiredArgsConstructor;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = AmqpConsts.UserDomainMq.TOPIC,
        selectorExpression = AmqpConsts.UserDomainMq.TAG_PROFILE_CHANGED_V1,
        consumerGroup = AmqpConsts.UserDomainMq.CONSUMER_GROUP_BOOK_PROFILE)
public class UserProfileProjectionListener implements RocketMQListener<String> {
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbcTemplate;
    private final InboxService inboxService;

    @Override public void onMessage(String message) {
        try {
            EventEnvelope<UserProfileChangedV1> event = objectMapper.readValue(message,
                    new TypeReference<EventEnvelope<UserProfileChangedV1>>() {});
            inboxService.consumeOnce(AmqpConsts.UserDomainMq.CONSUMER_GROUP_BOOK_PROFILE,
                    event.eventId().toString(), event.eventType(), () -> upsert(event.payload()));
        } catch (Exception e) {
            throw new IllegalStateException("user profile projection failed", e);
        }
    }

    private void upsert(UserProfileChangedV1 user) {
        jdbcTemplate.update("""
                INSERT INTO book_user_profile_projection(user_id,nickname,photo,status,aggregate_version,update_time)
                VALUES (?,?,?,?,?,NOW())
                ON DUPLICATE KEY UPDATE
                nickname=IF(VALUES(aggregate_version)>=aggregate_version,VALUES(nickname),nickname),
                photo=IF(VALUES(aggregate_version)>=aggregate_version,VALUES(photo),photo),
                status=IF(VALUES(aggregate_version)>=aggregate_version,VALUES(status),status),
                update_time=IF(VALUES(aggregate_version)>=aggregate_version,NOW(),update_time),
                aggregate_version=GREATEST(aggregate_version,VALUES(aggregate_version))
                """, user.userId(), user.nickname(), user.photo(), user.status(), user.profileVersion());
    }
}
