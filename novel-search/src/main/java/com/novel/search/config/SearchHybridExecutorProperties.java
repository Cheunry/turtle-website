package com.novel.search.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 智能检索混合召回专用线程池配置。
 */
@ConfigurationProperties(prefix = "novel.search.hybrid.executor")
public class SearchHybridExecutorProperties {

    /**
     * 核心线程数。
     */
    private int corePoolSize = 8;

    /**
     * 最大线程数。
     */
    private int maxPoolSize = 8;

    /**
     * 等待执行的任务队列长度；队列满且线程全忙时直接拒绝。
     */
    private int queueCapacity = 100;

    /**
     * 非核心线程空闲存活秒数。
     */
    private int keepAliveSeconds = 60;

    public int getCorePoolSize() {
        return corePoolSize;
    }

    public void setCorePoolSize(int corePoolSize) {
        this.corePoolSize = corePoolSize;
    }

    public int getMaxPoolSize() {
        return maxPoolSize;
    }

    public void setMaxPoolSize(int maxPoolSize) {
        this.maxPoolSize = maxPoolSize;
    }

    public int getQueueCapacity() {
        return queueCapacity;
    }

    public void setQueueCapacity(int queueCapacity) {
        this.queueCapacity = queueCapacity;
    }

    public int getKeepAliveSeconds() {
        return keepAliveSeconds;
    }

    public void setKeepAliveSeconds(int keepAliveSeconds) {
        this.keepAliveSeconds = keepAliveSeconds;
    }
}
