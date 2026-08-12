package com.novel.user.mq;

import com.novel.common.constant.AmqpConsts;
import com.novel.common.event.EventEnvelope;
import com.novel.config.event.OutboxService;
import com.novel.user.contract.event.AuthorIdentityChangedV1;
import com.novel.user.contract.event.UserProfileChangedV1;
import com.novel.user.dao.entity.AuthorInfo;
import com.novel.user.dao.entity.UserInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.ZoneId;

@Component
@RequiredArgsConstructor
public class UserProjectionEventPublisher {
    private final OutboxService outboxService;

    public void userProfileChanged(UserInfo user) {
        long version = epoch(user.getUpdateTime());
        UserProfileChangedV1 payload = new UserProfileChangedV1(user.getId(), user.getNickName(),
                user.getUserPhoto(), user.getStatus(), version, Instant.now());
        outboxService.append(AmqpConsts.UserDomainMq.TOPIC + ":" + AmqpConsts.UserDomainMq.TAG_PROFILE_CHANGED_V1,
                EventEnvelope.create(UserProfileChangedV1.TYPE, "novel-user-service", "USER",
                        String.valueOf(user.getId()), version, null, payload));
    }

    public void authorIdentityChanged(AuthorInfo author) {
        long version = epoch(author.getUpdateTime());
        AuthorIdentityChangedV1 payload = new AuthorIdentityChangedV1(author.getUserId(), author.getId(),
                author.getPenName(), author.getStatus(), version, Instant.now());
        outboxService.append(AmqpConsts.UserDomainMq.TOPIC + ":"
                        + AmqpConsts.UserDomainMq.TAG_AUTHOR_IDENTITY_CHANGED_V1,
                EventEnvelope.create(AuthorIdentityChangedV1.TYPE, "novel-user-service", "AUTHOR",
                        String.valueOf(author.getId()), version, null, payload));
    }

    private long epoch(java.time.LocalDateTime value) {
        return value == null ? 0L : value.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
}
