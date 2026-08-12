package com.novel.user.mq;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.novel.book.contract.event.ChapterPublishedV1;
import com.novel.common.constant.AmqpConsts;
import com.novel.common.event.EventEnvelope;
import com.novel.config.event.InboxService;
import com.novel.common.constant.DatabaseConsts;
import com.novel.user.dao.entity.MessageContent;
import com.novel.user.dao.entity.MessageReceive;
import com.novel.user.dao.entity.UserBookshelf;
import com.novel.user.dao.mapper.MessageContentMapper;
import com.novel.user.dao.mapper.MessageReceiveMapper;
import com.novel.user.dao.mapper.UserBookshelfMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 书籍更新消息消费者
 */
@Slf4j
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = AmqpConsts.BookChangeMq.TOPIC,
        consumerGroup = AmqpConsts.BookChangeMq.CONSUMER_GROUP_CHAPTER_NOTIFICATION,
        selectorExpression = AmqpConsts.BookChangeMq.TAG_CHAPTER_PUBLISHED_V1)
public class BookChangeMqListener implements RocketMQListener<String> {

    private final UserBookshelfMapper userBookshelfMapper;
    private final MessageContentMapper messageContentMapper;
    private final MessageReceiveMapper messageReceiveMapper;
    private final ObjectMapper objectMapper;
    private final InboxService inboxService;

    @Override
    public void onMessage(String message) {
        try {
            EventEnvelope<ChapterPublishedV1> envelope = objectMapper.readValue(message,
                    new TypeReference<EventEnvelope<ChapterPublishedV1>>() {});
            inboxService.consumeOnce(AmqpConsts.BookChangeMq.CONSUMER_GROUP_CHAPTER_NOTIFICATION,
                    envelope.eventId().toString(), envelope.eventType(), () -> notifySubscribers(envelope.payload()));
        } catch (Exception e) {
            throw new IllegalStateException("chapter notification failed", e);
        }
    }

    private void notifySubscribers(ChapterPublishedV1 dto) {
        log.info("收到章节发布事件: {}", dto);

        // 1. 查询订阅了该书的所有用户
        LambdaQueryWrapper<UserBookshelf> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(UserBookshelf::getBookId, dto.bookId())
                    .select(UserBookshelf::getUserId);
        
        List<UserBookshelf> subscriptions = userBookshelfMapper.selectList(queryWrapper);
        if (subscriptions == null || subscriptions.isEmpty()) {
            return;
        }

        // 2. 创建消息内容
        MessageContent content = new MessageContent();
        content.setTitle("书籍更新提醒");
        content.setContent(String.format("您订阅的小说《%s》更新了新章节：%s，快去看看吧！", dto.bookName(), dto.chapterName()));
        content.setType(DatabaseConsts.MessageContentTable.MESSAGE_TYPE_SUBSCRIBE_UPDATE); // 订阅更新/作品更新
        // 前端路由地址
        content.setLink("/book/" + dto.bookId() + "/" + dto.chapterNum());
        content.setBusId(dto.bookId());
        content.setBusType("book");
        content.setSenderType(DatabaseConsts.MessageContentTable.SENDER_TYPE_SYSTEM); // 系统发送
        content.setCreateTime(LocalDateTime.now());
        content.setUpdateTime(LocalDateTime.now());
        
        messageContentMapper.insert(content);

        List<MessageReceive> receives = new ArrayList<>(subscriptions.size());
        for (UserBookshelf sub : subscriptions) {
            MessageReceive receive = new MessageReceive();
            receive.setMessageId(content.getId());
            receive.setReceiverId(sub.getUserId());
            receive.setReceiverType(DatabaseConsts.MessageReceiveTable.RECEIVER_TYPE_USER);
            receive.setIsRead(0);
            receive.setIsDeleted(0);
            receives.add(receive);
        }
        messageReceiveMapper.insertBatch(receives);
        
        log.info("书籍更新通知发送完成，涉及用户数: {}", subscriptions.size());
    }
}
