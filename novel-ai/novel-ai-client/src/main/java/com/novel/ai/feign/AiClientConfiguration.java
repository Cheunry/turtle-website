package com.novel.ai.feign;

import feign.Request;
import feign.Retryer;
import org.springframework.context.annotation.Bean;

import java.util.concurrent.TimeUnit;

public class AiClientConfiguration {

    @Bean
    Retryer aiRetryer() {
        return Retryer.NEVER_RETRY;
    }

    @Bean
    Request.Options aiRequestOptions() {
        return new Request.Options(2, TimeUnit.SECONDS, 90, TimeUnit.SECONDS, true);
    }
}
