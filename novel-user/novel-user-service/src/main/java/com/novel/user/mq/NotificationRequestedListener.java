package com.novel.user.mq;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.novel.common.constant.AmqpConsts;
import com.novel.common.constant.DatabaseConsts;
import com.novel.common.event.EventEnvelope;
import com.novel.config.event.InboxService;
import com.novel.user.contract.event.NotificationRequestedV1;
import com.novel.user.dto.req.MessageSendReqDto;
import com.novel.user.service.MessageService;
import com.novel.user.service.SseNotificationService;
import lombok.RequiredArgsConstructor;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = AmqpConsts.UserDomainMq.TOPIC,
        selectorExpression = AmqpConsts.UserDomainMq.TAG_NOTIFICATION_REQUESTED_V1,
        consumerGroup = AmqpConsts.UserDomainMq.CONSUMER_GROUP_USER_NOTIFICATION)
public class NotificationRequestedListener implements RocketMQListener<String> {

    private final ObjectMapper objectMapper;
    private final InboxService inboxService;
    private final MessageService messageService;
    private final SseNotificationService sseNotificationService;

    @Override
    public void onMessage(String message) {
        try {
            EventEnvelope<NotificationRequestedV1> envelope = objectMapper.readValue(message,
                    new TypeReference<EventEnvelope<NotificationRequestedV1>>() {});
            inboxService.consumeOnce(AmqpConsts.UserDomainMq.CONSUMER_GROUP_USER_NOTIFICATION,
                    envelope.eventId().toString(), envelope.eventType(), () -> deliver(envelope.payload()));
        } catch (Exception e) {
            throw new IllegalStateException("notification delivery failed", e);
        }
    }

    private void deliver(NotificationRequestedV1 event) {
        Long receiverId = event.recipientAuthorId() != null
                ? event.recipientAuthorId() : event.recipientUserId();
        if (receiverId == null) {
            throw new IllegalArgumentException("notification recipient is missing");
        }
        Long businessId = parseLong(event.businessId());
        messageService.sendMessage(MessageSendReqDto.builder()
                .receiverId(receiverId)
                .receiverType(event.recipientAuthorId() != null
                        ? DatabaseConsts.MessageReceiveTable.RECEIVER_TYPE_AUTHOR
                        : DatabaseConsts.MessageReceiveTable.RECEIVER_TYPE_USER)
                .title(event.title())
                .content(event.content())
                .type(2)
                .link(event.link())
                .busId(businessId)
                .busType(event.businessType())
                .build());

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", event.title());
        payload.put("content", event.content());
        payload.put("link", event.link());
        payload.put("busId", businessId);
        payload.put("busType", event.businessType());
        payload.put("timestamp", System.currentTimeMillis());
        try {
            String data = objectMapper.writeValueAsString(payload);
            if (event.recipientAuthorId() != null) {
                sseNotificationService.sendToAuthor(receiverId, event.notificationType(), data);
            } else {
                sseNotificationService.sendToUser(receiverId, event.notificationType(), data);
            }
        } catch (Exception ignored) {
            // 站内信已在同一 Inbox 事务落库；在线 SSE 是尽力而为的瞬时投递。
        }
    }

    private static Long parseLong(String value) {
        try {
            return value == null ? null : Long.valueOf(value);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
