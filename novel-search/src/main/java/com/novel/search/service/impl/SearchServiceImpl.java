package com.novel.search.service.impl;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.SortOptions;
import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.RangeQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.TermQuery;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.elasticsearch.core.search.TotalHits;
import co.elastic.clients.json.JsonData;
import com.baomidou.mybatisplus.core.toolkit.CollectionUtils;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.novel.search.dto.req.BookSearchReqDto;
import com.novel.search.dto.resp.SearchBookDocument;
import com.novel.search.dto.resp.SearchBookRespDto;
import com.novel.common.resp.PageRespDto;
import com.novel.common.resp.RestResp;
import com.novel.common.constant.EsConsts;
import com.novel.search.config.SearchHybridExecutorConfiguration;
import com.novel.search.config.SearchHybridProperties;
import com.novel.search.service.SearchService;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@Service
@Slf4j
public class SearchServiceImpl implements SearchService {

    private final ElasticsearchClient esClient;
    private final EmbeddingModel embeddingModel;
    private final Executor searchHybridExecutor;
    private final SearchHybridProperties searchHybridProperties;

    public SearchServiceImpl(ElasticsearchClient esClient,
                             EmbeddingModel embeddingModel,
                             @Qualifier(SearchHybridExecutorConfiguration.SEARCH_HYBRID_EXECUTOR)
                             Executor searchHybridExecutor,
                             SearchHybridProperties searchHybridProperties) {
        this.esClient = esClient;
        this.embeddingModel = embeddingModel;
        this.searchHybridExecutor = searchHybridExecutor;
        this.searchHybridProperties = searchHybridProperties;
    }

    @SneakyThrows
    @Override
    public RestResp<PageRespDto<SearchBookRespDto>> searchBooks(BookSearchReqDto condition) {


        // 1. 构建结构化过滤条件。KNN 只使用 filterQuery，避免被关键词 BM25 条件限制语义召回。
        BoolQuery filterQuery = buildFilterCondition(condition);

        if (StringUtils.isBlank(condition.getKeyword())) {
            return executeTextOnlySearch(condition, filterQuery);
        }

        // 2. 搜索模式：0-智能检索/混合检索，1-精确检索/BM25，2-情节检索/纯向量
        int mode = condition.getSearchMode() == null ? 0 : condition.getSearchMode();
        return switch (mode) {
            case 0 -> {
                BoolQuery bm25Query = buildBm25Condition(condition, false);
                try {
                    yield executeHybridSearch(condition, filterQuery, bm25Query);
                } catch (Exception e) {
                    log.error("向量生成或混合检索失败，降级为普通文本搜索", e);
                    yield executeTextOnlySearch(condition, bm25Query);
                }
            }
            case 1 -> executeTextOnlySearch(condition, buildBm25Condition(condition, true));
            case 2 -> {
                try {
                    yield executeVectorOnlySearch(condition, filterQuery);
                } catch (Exception e) {
                    log.error("纯向量检索失败，降级为精确文本搜索", e);
                    yield executeTextOnlySearch(condition, buildBm25Condition(condition, true));
                }
            }
            default -> executeTextOnlySearch(condition, buildBm25Condition(condition, false));
        };
    }

    /**
     * 执行情节检索：只走 KNN，filter 中不包含关键词文本条件。
     */
    private RestResp<PageRespDto<SearchBookRespDto>> executeVectorOnlySearch(
            BookSearchReqDto condition, BoolQuery filterQuery) {

        long startTime = System.currentTimeMillis();
        int from = (condition.getPageNum() - 1) * condition.getPageSize();
        int recallSize = Math.max(from + condition.getPageSize(), 100);
        SearchResponse<SearchBookDocument> knnResponse = executeKnnRecallSearch(condition, filterQuery, recallSize);
        List<Hit<SearchBookDocument>> hits = knnResponse.hits().hits();

        int to = Math.min(from + condition.getPageSize(), hits.size());
        List<Hit<SearchBookDocument>> pagedHits = from >= hits.size()
                ? Collections.emptyList()
                : hits.subList(from, to);

        List<SearchBookRespDto> list = pagedHits.stream()
                .map(Hit::source)
                .filter(Objects::nonNull)
                .map(this::toSearchBookRespDto)
                .collect(Collectors.toList());

        log.info("SEARCH_METRIC|mode=vector|keywordLength={}|pageNum={}|pageSize={}|recallSize={}|knnHits={}|resultCount={}|totalLatencyMs={}",
                safeKeywordLength(condition), condition.getPageNum(), condition.getPageSize(), recallSize,
                hits.size(), list.size(), System.currentTimeMillis() - startTime);

        return RestResp.ok(PageRespDto.of(
                condition.getPageNum(), condition.getPageSize(), hits.size(), list));
    }

    /**
     * 并行执行 KNN 和 BM25 召回，并使用 RRF 融合结果。
     */
    private RestResp<PageRespDto<SearchBookRespDto>> executeHybridSearch(
            BookSearchReqDto condition, BoolQuery filterQuery, BoolQuery bm25Query) {

        long hybridStartTime = System.currentTimeMillis();
        int recallSize = Math.max(condition.getPageSize() * 3, 100);
        CompletableFuture<RecallOutcome<SearchBookDocument>> bm25Future;
        CompletableFuture<RecallOutcome<SearchBookDocument>> knnFuture;

        try {
            bm25Future = CompletableFuture.supplyAsync(
                            () -> executeRecall("BM25",
                                    () -> executeBm25RecallSearch(condition, bm25Query, recallSize)),
                            searchHybridExecutor)
                    .completeOnTimeout(
                            RecallOutcome.timeout("BM25", searchHybridProperties.getBm25TimeoutMillis()),
                            searchHybridProperties.getBm25TimeoutMillis(),
                            TimeUnit.MILLISECONDS);
            knnFuture = CompletableFuture.supplyAsync(
                            () -> executeRecall("KNN",
                                    () -> executeKnnRecallSearch(condition, filterQuery, recallSize)),
                            searchHybridExecutor)
                    .completeOnTimeout(
                            RecallOutcome.timeout("KNN", searchHybridProperties.getKnnTimeoutMillis()),
                            searchHybridProperties.getKnnTimeoutMillis(),
                            TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException e) {
            log.warn("混合检索线程池已满，降级为普通文本搜索", e);
            log.info("SEARCH_METRIC|mode=hybrid|keywordLength={}|pageNum={}|pageSize={}|recallSize={}|fallback=executor_rejected|totalLatencyMs={}",
                    safeKeywordLength(condition), condition.getPageNum(), condition.getPageSize(), recallSize,
                    System.currentTimeMillis() - hybridStartTime);
            return executeTextOnlySearch(condition, bm25Query);
        }

        RecallOutcome<SearchBookDocument> bm25Outcome = bm25Future.join();
        RecallOutcome<SearchBookDocument> knnOutcome = knnFuture.join();
        SearchResponse<SearchBookDocument> bm25Response = bm25Outcome.response();
        SearchResponse<SearchBookDocument> knnResponse = knnOutcome.response();

        if (bm25Response == null && knnResponse == null) {
            log.warn("混合检索两路召回均失败，降级为普通文本搜索");
            log.info("SEARCH_METRIC|mode=hybrid|keywordLength={}|pageNum={}|pageSize={}|recallSize={}|bm25LatencyMs={}|knnLatencyMs={}|bm25Timeout={}|knnTimeout={}|bm25Success=false|knnSuccess=false|fallback=both_failed|totalLatencyMs={}",
                    safeKeywordLength(condition), condition.getPageNum(), condition.getPageSize(), recallSize,
                    bm25Outcome.latencyMs(), knnOutcome.latencyMs(), bm25Outcome.timeout(), knnOutcome.timeout(),
                    System.currentTimeMillis() - hybridStartTime);
            return executeTextOnlySearch(condition, bm25Query);
        }

        HybridMergeResult mergeResult = mergeByRrf(condition, knnResponse, bm25Response);
        log.info("SEARCH_METRIC|mode=hybrid|keywordLength={}|pageNum={}|pageSize={}|recallSize={}|bm25LatencyMs={}|knnLatencyMs={}|bm25Timeout={}|knnTimeout={}|bm25Success={}|knnSuccess={}|bm25Hits={}|knnHits={}|bothCount={}|bm25OnlyCount={}|knnOnlyCount={}|resultCount={}|totalHits={}|rrfRankConstant={}|textWeight={}|vectorWeight={}|fallback=none|totalLatencyMs={}",
                safeKeywordLength(condition), condition.getPageNum(), condition.getPageSize(), recallSize,
                bm25Outcome.latencyMs(), knnOutcome.latencyMs(), bm25Outcome.timeout(), knnOutcome.timeout(),
                bm25Outcome.success(), knnOutcome.success(), mergeResult.bm25Hits(), mergeResult.knnHits(),
                mergeResult.bothCount(), mergeResult.bm25OnlyCount(), mergeResult.knnOnlyCount(),
                mergeResult.resultCount(), mergeResult.totalHits(), searchHybridProperties.getRrfRankConstant(),
                searchHybridProperties.getTextWeight(), searchHybridProperties.getVectorWeight(),
                System.currentTimeMillis() - hybridStartTime);
        return mergeResult.response();
    }

    @SneakyThrows
    private SearchResponse<SearchBookDocument> executeKnnRecallSearch(
            BookSearchReqDto condition, BoolQuery filterQuery, int recallSize) {
        List<Float> queryVector = embedKeyword(condition.getKeyword());
        return esClient.search(s -> s
                .index(EsConsts.BookIndex.INDEX_NAME)
                .knn(knn -> knn
                        .field("embedding")
                        .k(recallSize)
                        .numCandidates(Math.max(recallSize * 2, 200))
                        .queryVector(queryVector)
                        .filter(f -> f.bool(filterQuery))
                )
                .size(recallSize)
                .source(src -> src.filter(f -> f.includes("*")))
        , SearchBookDocument.class);
    }

    @SneakyThrows
    private SearchResponse<SearchBookDocument> executeBm25RecallSearch(
            BookSearchReqDto condition, BoolQuery bm25Query, int recallSize) {
        return esClient.search(s -> {
            SearchRequest.Builder builder = s.index(EsConsts.BookIndex.INDEX_NAME)
                    .query(q -> q.bool(bm25Query))
                    .size(recallSize)
                    .highlight(h -> h.fields(EsConsts.BookIndex.FIELD_BOOK_NAME,
                                    t -> t.preTags("<em style='color:red'>").postTags("</em>"))
                            .fields(EsConsts.BookIndex.FIELD_AUTHOR_NAME,
                                    t -> t.preTags("<em style='color:red'>").postTags("</em>")));
            applySort(condition, builder);
            return builder;
        }, SearchBookDocument.class);
    }

    private RecallOutcome<SearchBookDocument> executeRecall(
            String recallType, Supplier<SearchResponse<SearchBookDocument>> supplier) {
        long startTime = System.currentTimeMillis();
        try {
            SearchResponse<SearchBookDocument> response = supplier.get();
            return RecallOutcome.success(recallType, response, System.currentTimeMillis() - startTime);
        } catch (Exception e) {
            log.warn("{} 召回失败，混合检索将保留另一路结果", recallType, e);
            return RecallOutcome.failure(recallType, System.currentTimeMillis() - startTime, e.getClass().getSimpleName());
        }
    }

    private List<Float> embedKeyword(String keyword) {
        float[] queryVectorArray = embeddingModel.embed(keyword);
        List<Float> queryVector = new ArrayList<>(queryVectorArray.length);
        for (float v : queryVectorArray) {
            queryVector.add(v);
        }
        return queryVector;
    }

    private HybridMergeResult mergeByRrf(
            BookSearchReqDto condition,
            SearchResponse<SearchBookDocument> knnResponse,
            SearchResponse<SearchBookDocument> bm25Response) {

        Map<Long, CombinedResult> combinedMap = new HashMap<>();
        int rankConstant = searchHybridProperties.getRrfRankConstant();
        double vectorWeight = searchHybridProperties.getVectorWeight();
        double textWeight = searchHybridProperties.getTextWeight();
        int knnHitsCount = 0;
        int bm25HitsCount = 0;

        if (knnResponse != null) {
            List<Hit<SearchBookDocument>> knnHits = knnResponse.hits().hits();
            knnHitsCount = knnHits.size();
            for (int i = 0; i < knnHits.size(); i++) {
                Hit<SearchBookDocument> hit = knnHits.get(i);
                SearchBookDocument book = hit.source();
                if (book == null) continue;

                int rank = i + 1;
                CombinedResult result = combinedMap.computeIfAbsent(book.getId(),
                        k -> new CombinedResult(book));
                result.knnScore = vectorWeight / (rankConstant + rank);
                result.combinedScore += result.knnScore;
            }
        }

        if (bm25Response != null) {
            List<Hit<SearchBookDocument>> bm25Hits = bm25Response.hits().hits();
            bm25HitsCount = bm25Hits.size();
            for (int i = 0; i < bm25Hits.size(); i++) {
                Hit<SearchBookDocument> hit = bm25Hits.get(i);
                SearchBookDocument book = hit.source();
                if (book == null) continue;

                int rank = i + 1;
                CombinedResult result = combinedMap.computeIfAbsent(book.getId(),
                        k -> new CombinedResult(book));
                result.bm25Score = textWeight / (rankConstant + rank);
                result.combinedScore += result.bm25Score;

                applyHighlight(hit, result.book);
            }
        }

        List<CombinedResult> sortedResults = combinedMap.values().stream()
                .sorted((a, b) -> Double.compare(b.combinedScore, a.combinedScore))
                .toList();

        int from = (condition.getPageNum() - 1) * condition.getPageSize();
        int to = Math.min(from + condition.getPageSize(), sortedResults.size());
        List<CombinedResult> pagedResults = from >= sortedResults.size()
                ? Collections.emptyList()
                : sortedResults.subList(from, to);

        List<SearchBookRespDto> list = pagedResults.stream()
                .map(r -> toSearchBookRespDto(r.book))
                .collect(Collectors.toList());

        long bothCount = combinedMap.values().stream()
                .filter(r -> r.bm25Score > 0 && r.knnScore > 0)
                .count();
        long bm25OnlyCount = combinedMap.values().stream()
                .filter(r -> r.bm25Score > 0 && r.knnScore == 0)
                .count();
        long knnOnlyCount = combinedMap.values().stream()
                .filter(r -> r.knnScore > 0 && r.bm25Score == 0)
                .count();

        RestResp<PageRespDto<SearchBookRespDto>> response = RestResp.ok(PageRespDto.of(
                condition.getPageNum(), condition.getPageSize(), combinedMap.size(), list));
        return new HybridMergeResult(response, knnHitsCount, bm25HitsCount, bothCount,
                bm25OnlyCount, knnOnlyCount, list.size(), combinedMap.size());
    }

    /**
     * 执行纯文本搜索（无向量）
     */
    @SneakyThrows
    private RestResp<PageRespDto<SearchBookRespDto>> executeTextOnlySearch(
            BookSearchReqDto condition, BoolQuery bm25Query) {

        long startTime = System.currentTimeMillis();
        SearchResponse<SearchBookDocument> response = esClient.search(s -> {
            SearchRequest.Builder builder = s.index(EsConsts.BookIndex.INDEX_NAME)
                .query(q -> q.bool(bm25Query))
                .from((condition.getPageNum() - 1) * condition.getPageSize())
                .size(condition.getPageSize())
                .highlight(h -> h.fields(EsConsts.BookIndex.FIELD_BOOK_NAME,
                                t -> t.preTags("<em style='color:red'>").postTags("</em>"))
                        .fields(EsConsts.BookIndex.FIELD_AUTHOR_NAME,
                                t -> t.preTags("<em style='color:red'>").postTags("</em>")));
            applySort(condition, builder);
            return builder;
        }, SearchBookDocument.class);

        TotalHits total = response.hits().total();
        List<SearchBookRespDto> list = new ArrayList<>();
        
        for (Hit<SearchBookDocument> hit : response.hits().hits()) {
            SearchBookDocument book = hit.source();
            if (book == null) continue;

            // 处理高亮
            applyHighlight(hit, book);
            
            list.add(toSearchBookRespDto(book));
        }

        long totalValue = total != null ? total.value() : 0;

        log.info("SEARCH_METRIC|mode=text|keywordLength={}|pageNum={}|pageSize={}|resultCount={}|totalHits={}|totalLatencyMs={}",
                safeKeywordLength(condition), condition.getPageNum(), condition.getPageSize(), list.size(),
                totalValue, System.currentTimeMillis() - startTime);
        
        return RestResp.ok(
                PageRespDto.of(condition.getPageNum(), condition.getPageSize(), totalValue, list));
    }

    private int safeKeywordLength(BookSearchReqDto condition) {
        return condition.getKeyword() == null ? 0 : condition.getKeyword().length();
    }

    private void applyHighlight(Hit<SearchBookDocument> hit, SearchBookDocument book) {
        if (hit.highlight() == null) {
            return;
        }
        if (!CollectionUtils.isEmpty(hit.highlight().get(EsConsts.BookIndex.FIELD_BOOK_NAME))) {
            book.setBookName(hit.highlight().get(EsConsts.BookIndex.FIELD_BOOK_NAME).getFirst());
        }
        if (!CollectionUtils.isEmpty(hit.highlight().get(EsConsts.BookIndex.FIELD_AUTHOR_NAME))) {
            book.setAuthorName(hit.highlight().get(EsConsts.BookIndex.FIELD_AUTHOR_NAME).getFirst());
        }
    }

    private SearchBookRespDto toSearchBookRespDto(SearchBookDocument book) {
        return SearchBookRespDto.builder()
                .id(book.getId())
                .bookName(book.getBookName())
                .categoryName(book.getCategoryName())
                .authorName(book.getAuthorName())
                .wordCount(book.getWordCount())
                .lastChapterName(book.getLastChapterName())
                .bookStatus(book.getBookStatus())
                .picUrl(book.getPicUrl())
                .build();
    }

    /**
     * 内部类：用于合并 KNN 和 BM25 的结果

     */
    private record RecallOutcome<T>(
            String recallType,
            SearchResponse<T> response,
            long latencyMs,
            boolean timeout,
            boolean success,
            String errorMessage) {

        static <T> RecallOutcome<T> success(String recallType, SearchResponse<T> response, long latencyMs) {
            return new RecallOutcome<>(recallType, response, latencyMs, false, true, null);
        }

        static <T> RecallOutcome<T> failure(String recallType, long latencyMs, String errorMessage) {
            return new RecallOutcome<>(recallType, null, latencyMs, false, false, errorMessage);
        }

        static <T> RecallOutcome<T> timeout(String recallType, long timeoutMillis) {
            return new RecallOutcome<>(recallType, null, timeoutMillis, true, false, "timeout");
        }
    }

    private record HybridMergeResult(
            RestResp<PageRespDto<SearchBookRespDto>> response,
            int knnHits,
            int bm25Hits,
            long bothCount,
            long bm25OnlyCount,
            long knnOnlyCount,
            int resultCount,
            int totalHits) {
    }

    private static class CombinedResult {
        SearchBookDocument book;
        double knnScore = 0.0;
        double bm25Score = 0.0;
        double combinedScore = 0.0;

        CombinedResult(SearchBookDocument book) {
            this.book = book;
        }
    }

    /**
     * 应用排序规则
     */
    private void applySort(BookSearchReqDto condition, SearchRequest.Builder searchBuilder) {
        if (!StringUtils.isBlank(condition.getSort())) {
            searchBuilder.sort(o -> o.field(f -> f
                    .field(StringUtils.underlineToCamel(condition.getSort().split(" ")[0]))
                    .order(SortOrder.Desc))
            );
        }
    }

    /**
     * 构建结构化过滤条件，不包含 keyword 文本查询。
     */
    private BoolQuery buildFilterCondition(BookSearchReqDto condition) {
        BoolQuery.Builder b = new BoolQuery.Builder();

        // 只查有字数的小说
        b.must(RangeQuery.of(m -> m
                .field(EsConsts.BookIndex.FIELD_WORD_COUNT)
                .gt(JsonData.of(0))
        )._toQuery());

        // 精确查询
        if (Objects.nonNull(condition.getWorkDirection())) {
            b.must(TermQuery.of(m -> m
                    .field(EsConsts.BookIndex.FIELD_WORK_DIRECTION)
                    .value(condition.getWorkDirection())
            )._toQuery());
        }

        if (Objects.nonNull(condition.getCategoryId())) {
            b.must(TermQuery.of(m -> m
                    .field(EsConsts.BookIndex.FIELD_CATEGORY_ID)
                    .value(condition.getCategoryId())
            )._toQuery());
        }

        // 状态查询 (连载中/已完结)
        if (Objects.nonNull(condition.getBookStatus())) {
            b.must(TermQuery.of(m -> m
                    .field(EsConsts.BookIndex.FIELD_BOOK_STATUS)
                    .value(condition.getBookStatus())
            )._toQuery());
        }

        if (Objects.nonNull(condition.getIsVip())) {
            b.must(TermQuery.of(m -> m
                    .field(EsConsts.BookIndex.FIELD_IS_VIP)
                    .value(condition.getIsVip())
            )._toQuery());
        }

        // 范围查询
        if (Objects.nonNull(condition.getWordCountMin())) {
            b.must(RangeQuery.of(m -> m
                    .field(EsConsts.BookIndex.FIELD_WORD_COUNT)
                    .gte(JsonData.of(condition.getWordCountMin()))
            )._toQuery());
        }

        if (Objects.nonNull(condition.getWordCountMax())) {
            b.must(RangeQuery.of(m -> m
                    .field(EsConsts.BookIndex.FIELD_WORD_COUNT)
                    .lt(JsonData.of(condition.getWordCountMax()))
            )._toQuery());
        }

        if (Objects.nonNull(condition.getUpdateTimeMin())) {
            b.must(RangeQuery.of(m -> m
                    .field(EsConsts.BookIndex.FIELD_LAST_CHAPTER_UPDATE_TIME)
                    .gte(JsonData.of(condition.getUpdateTimeMin().getTime()))
            )._toQuery());
        }

        return b.build();
    }

    /**
     * 构建 BM25 文本查询条件：结构化 filter + keyword 文本条件。
     */
    private BoolQuery buildBm25Condition(BookSearchReqDto condition, boolean exactMode) {
        BoolQuery.Builder b = new BoolQuery.Builder();
        buildFilterCondition(condition).must().forEach(b::must);

        if (StringUtils.isBlank(condition.getKeyword())) {
            return b.build();
        }

        if (exactMode) {
            buildExactTextCondition(condition, b);
        } else {
            buildMultiFieldTextCondition(condition, b);
        }
        return b.build();
    }

    /**
     * 精确检索：书名/作者优先，兼容分词 AND 和 keyword 通配符。
     */
    private void buildExactTextCondition(BookSearchReqDto condition, BoolQuery.Builder b) {
        String keyword = condition.getKeyword();
        b.must(m -> m.bool(bool -> bool
                .should(s -> s.match(t -> t
                        .field(EsConsts.BookIndex.FIELD_BOOK_NAME)
                        .query(keyword)
                        .operator(co.elastic.clients.elasticsearch._types.query_dsl.Operator.And)
                ))
                .should(s -> s.match(t -> t
                        .field(EsConsts.BookIndex.FIELD_AUTHOR_NAME)
                        .query(keyword)
                        .operator(co.elastic.clients.elasticsearch._types.query_dsl.Operator.And)
                ))
                .should(s -> s.wildcard(w -> w
                        .field(EsConsts.BookIndex.FIELD_BOOK_NAME + ".keyword")
                        .value("*" + keyword + "*")
                ))
                .should(s -> s.wildcard(w -> w
                        .field(EsConsts.BookIndex.FIELD_AUTHOR_NAME + ".keyword")
                        .value("*" + keyword + "*")
                ))
                .minimumShouldMatch("1")
        ));
    }

    /**
     * 智能检索中的 BM25 路：书名、作者、简介多字段召回。
     */
    private void buildMultiFieldTextCondition(BookSearchReqDto condition, BoolQuery.Builder b) {
        b.must(q -> q.multiMatch(t -> t
                .fields(EsConsts.BookIndex.FIELD_BOOK_NAME + "^2",
                        EsConsts.BookIndex.FIELD_AUTHOR_NAME + "^1.8",
                        EsConsts.BookIndex.FIELD_BOOK_DESC + "^0.1")
                .query(condition.getKeyword())
        ));
    }
}
