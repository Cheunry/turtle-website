package com.novel.book.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "novel.book.visit-sync")
public class BookVisitSyncProperties {

    private boolean enabled = true;
    private Duration lockTtl = Duration.ofMinutes(5);
    private int maxPendingBatchesPerRun = 20;
    private int databaseBatchSize = 500;
    private boolean failOnLegacyKeys = true;
}
