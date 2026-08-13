package com.novel.book.job;

import com.novel.book.config.BookVisitSyncProperties;
import com.novel.common.constant.CacheConsts;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class BookVisitSyncLegacyKeyGuard implements ApplicationRunner {

    private final StringRedisTemplate stringRedisTemplate;
    private final BookVisitSyncProperties properties;

    @Override
    public void run(ApplicationArguments args) {
        if (properties.isEnabled()) {
            assertNoLegacyKeys();
        }
    }

    public void assertNoLegacyKeys() {
        if (!properties.isFailOnLegacyKeys()) {
            return;
        }
        List<String> legacyKeys = new ArrayList<>(2);
        addIfExists(legacyKeys, CacheConsts.BOOK_VISIT_COUNT_HASH + ":temp");
        addIfExists(legacyKeys, CacheConsts.BOOK_VISIT_COUNT_HASH + ":retry");
        if (!legacyKeys.isEmpty()) {
            String message = "检测到旧版访问量同步批次 " + legacyKeys
                    + "。无法可靠判断 :temp 是否已经入账；请先按上线手册核对并排空，禁止自动合并。";
            log.error("[MONITOR_ALERT][BOOK_VISIT_SYNC_LEGACY_KEYS] {}", message);
            throw new IllegalStateException(message);
        }
    }

    private void addIfExists(List<String> legacyKeys, String key) {
        if (Boolean.TRUE.equals(stringRedisTemplate.hasKey(key))) {
            legacyKeys.add(key);
        }
    }
}
