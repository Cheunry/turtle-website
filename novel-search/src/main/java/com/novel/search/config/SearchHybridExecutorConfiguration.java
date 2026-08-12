package com.novel.search.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 智能检索混合召回专用执行器。
 */
@Configuration
@EnableConfigurationProperties({SearchHybridExecutorProperties.class, SearchHybridProperties.class})
public class SearchHybridExecutorConfiguration {

    public static final String SEARCH_HYBRID_EXECUTOR = "searchHybridExecutor";

    @Bean(name = SEARCH_HYBRID_EXECUTOR)
    public ThreadPoolTaskExecutor searchHybridExecutor(SearchHybridExecutorProperties properties) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(properties.getCorePoolSize());
        executor.setMaxPoolSize(properties.getMaxPoolSize());
        executor.setQueueCapacity(properties.getQueueCapacity());
        executor.setKeepAliveSeconds(properties.getKeepAliveSeconds());
        executor.setThreadNamePrefix("search-hybrid-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }
}
