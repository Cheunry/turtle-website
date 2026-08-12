package com.novel.search.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 智能检索混合召回参数配置。
 */
@ConfigurationProperties(prefix = "novel.search.hybrid")
public class SearchHybridProperties {

    /**
     * RRF 排名平滑常量。
     */
    private int rrfRankConstant = 60;

    /**
     * RRF 向量召回权重。
     */
    private double vectorWeight = 1.0;

    /**
     * RRF 文本召回权重。
     */
    private double textWeight = 1.0;

    /**
     * BM25 召回超时时间。
     */
    private long bm25TimeoutMillis = 2000;

    /**
     * KNN 召回超时时间，包含 embedding 生成耗时。
     */
    private long knnTimeoutMillis = 5000;

    public int getRrfRankConstant() {
        return rrfRankConstant;
    }

    public void setRrfRankConstant(int rrfRankConstant) {
        this.rrfRankConstant = rrfRankConstant;
    }

    public double getVectorWeight() {
        return vectorWeight;
    }

    public void setVectorWeight(double vectorWeight) {
        this.vectorWeight = vectorWeight;
    }

    public double getTextWeight() {
        return textWeight;
    }

    public void setTextWeight(double textWeight) {
        this.textWeight = textWeight;
    }

    public long getBm25TimeoutMillis() {
        return bm25TimeoutMillis;
    }

    public void setBm25TimeoutMillis(long bm25TimeoutMillis) {
        this.bm25TimeoutMillis = bm25TimeoutMillis;
    }

    public long getKnnTimeoutMillis() {
        return knnTimeoutMillis;
    }

    public void setKnnTimeoutMillis(long knnTimeoutMillis) {
        this.knnTimeoutMillis = knnTimeoutMillis;
    }
}
