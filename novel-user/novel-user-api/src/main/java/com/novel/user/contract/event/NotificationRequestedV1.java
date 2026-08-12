package com.novel.user.contract.event;

import java.time.Instant;

public record NotificationRequestedV1(
        Long recipientUserId,
        Long recipientAuthorId,
        String notificationType,
        String title,
        String content,
        String link,
        String businessType,
        String businessId,
        Instant requestedAt) {
    public static final String TYPE = "user.notification.requested.v1";
}
