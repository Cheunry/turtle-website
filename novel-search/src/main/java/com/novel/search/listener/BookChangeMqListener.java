package com.novel.search.listener;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.novel.book.contract.event.BookSearchDocumentChangedV1;
import com.novel.common.constant.AmqpConsts;
import com.novel.common.constant.EsConsts;
import com.novel.common.event.EventEnvelope;
import com.novel.search.dto.resp.SearchBookDocument;
import com.novel.config.event.InboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Incremental indexing consumes a complete snapshot and never calls Book on the hot path. */
@Slf4j
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(
        topic = AmqpConsts.BookChangeMq.TOPIC,
        selectorExpression = AmqpConsts.BookChangeMq.TAG_SEARCH_DOCUMENT_V1,
        consumerGroup = AmqpConsts.BookChangeMq.CONSUMER_GROUP_ES)
public class BookChangeMqListener implements RocketMQListener<String> {

    private final ElasticsearchClient elasticsearchClient;
    private final ObjectMapper objectMapper;
    private final EmbeddingModel embeddingModel;
    private final InboxService inboxService;

    @Override
    public void onMessage(String message) {
        try {
            EventEnvelope<BookSearchDocumentChangedV1> envelope = objectMapper.readValue(message,
                    new TypeReference<EventEnvelope<BookSearchDocumentChangedV1>>() {});
            inboxService.consumeOnce(AmqpConsts.BookChangeMq.CONSUMER_GROUP_ES,
                    envelope.eventId().toString(), envelope.eventType(), () -> apply(envelope));
        } catch (Exception e) {
            log.error("书籍搜索投影消费失败，消息将由 RocketMQ 重试", e);
            throw new IllegalStateException("book search projection failed", e);
        }
    }

    private void apply(EventEnvelope<BookSearchDocumentChangedV1> envelope) {
        try {
            BookSearchDocumentChangedV1 event = envelope.payload();
            if (event == null || event.bookId() == null) {
                throw new IllegalArgumentException("book search event misses bookId");
            }
            if ("DELETE".equals(event.operation())) {
                delete(event.bookId());
                return;
            }

            SearchBookDocument document = toDocument(event);
            if (document.getEmbedding() == null || document.getEmbedding().isEmpty()) {
                document.setEmbedding(embed(document));
            }
            elasticsearchClient.index(index -> index.index(EsConsts.BookIndex.INDEX_NAME)
                    .id(document.getId().toString()).document(document));
            log.info("书籍搜索投影更新成功 eventId={} bookId={} version={}",
                    envelope.eventId(), document.getId(), envelope.aggregateVersion());
        } catch (Exception e) {
            throw new IllegalStateException("book search projection failed", e);
        }
    }

    private SearchBookDocument toDocument(BookSearchDocumentChangedV1 event) {
        return SearchBookDocument.builder()
                .id(event.bookId()).workDirection(event.workDirection()).categoryId(event.categoryId())
                .categoryName(event.categoryName()).picUrl(event.picUrl()).bookName(event.bookName())
                .authorId(event.authorId()).authorName(event.authorName()).bookDesc(event.bookDesc())
                .score(event.score()).bookStatus(event.bookStatus()).visitCount(event.visitCount())
                .wordCount(event.wordCount()).commentCount(event.commentCount())
                .lastChapterName(event.lastChapterName()).lastChapterUpdateTime(event.lastChapterUpdateTime())
                .isVip(event.isVip()).embedding(event.embedding()).version(event.version()).build();
    }

    private List<Float> embed(SearchBookDocument book) {
        String text = "书名:" + safe(book.getBookName()) + "; 作者:" + safe(book.getAuthorName())
                + "; 简介:" + safe(book.getBookDesc());
        if (text.length() > 2000) text = text.substring(0, 2000);
        float[] vector = embeddingModel.embed(text);
        List<Float> result = new ArrayList<>(vector.length);
        for (float value : vector) result.add(value);
        return result;
    }

    private void delete(Long bookId) throws Exception {
        try {
            elasticsearchClient.delete(request -> request.index(EsConsts.BookIndex.INDEX_NAME)
                    .id(bookId.toString()));
        } catch (ElasticsearchException e) {
            if (e.status() != 404) throw e;
        }
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
