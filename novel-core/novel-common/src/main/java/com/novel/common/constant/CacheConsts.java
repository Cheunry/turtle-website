package com.novel.common.constant;

/**
 * 缓存相关常量
 */
public class CacheConsts {

    /**
     * 本项目 Redis 缓存前缀
     */
    public static final String REDIS_CACHE_PREFIX = "Cache::Novel::";


    /** Redis 缓存管理器 Bean 名称 */
    public static final String REDIS_CACHE_MANAGER = "redisCacheManager";



    /**
     * 首页小说推荐缓存
     */
    public static final String HOME_BOOK_CACHE_NAME = "homeBookCache";

    /**
     * 小说分类列表缓存
     */
    public static final String BOOK_CATEGORY_LIST_CACHE_NAME = "bookCategoryListCache";

    /**
     * 小说章节缓存
     */
    public static final String BOOK_CHAPTER_CACHE_NAME = "bookChapterCache";

    /**
     * 小说内容缓存
     */
    public static final String BOOK_CONTENT_CACHE_NAME = "bookContentCache";

    /**
     * 小说相关推荐缓存
     */
    public static final String BOOK_REC_CACHE_NAME = "bookRecCache";

    /**
     * 图片验证码缓存 KEY
     */
    public static final String IMG_VERIFY_CODE_CACHE_KEY =
        REDIS_CACHE_PREFIX + "imgVerifyCodeCache::";

    /**
     * 用户登录次数限制配置
     */
    // 用户登录失败次数 key: login_fail_count:{username}
    public static final String LOGIN_FAIL_COUNT = "login_fail_count:%s";

    // 用户锁定状态 key: user_lock:{username}
    public static final String USER_LOCK_STATUS = "user_lock:%s";

    // 过期时间：30分钟
    public static final long LOCK_EXPIRE_TIME = 30 * 60;

    /**
     * 用户信息缓存
     */
    public static final String USER_INFO_CACHE_NAME = "userInfoCache";

    /**
     * 作家信息缓存
     */
    public static final String AUTHOR_INFO_CACHE_NAME = "authorInfoCache";

    /**
     * 作者积分 Redis Key 前缀
     */
    public static final String AUTHOR_POINTS_PREFIX = REDIS_CACHE_PREFIX + "author:points:";

    /**
     * 作者免费积分 Redis Key 模板: Cache::Novel::author:points:free:{authorId}
     */
    public static final String AUTHOR_FREE_POINTS_KEY = AUTHOR_POINTS_PREFIX + "free:%s";

    /**
     * 作者付费积分 Redis Key 模板: Cache::Novel::author:points:paid:{authorId}
     */
    public static final String AUTHOR_PAID_POINTS_KEY = AUTHOR_POINTS_PREFIX + "paid:%s";

    /**
     * 作者免费积分重置标记 Redis Key 模板: Cache::Novel::author:points:reset:{authorId}:{date}
     */
    public static final String AUTHOR_FREE_POINTS_RESET_KEY = AUTHOR_POINTS_PREFIX + "reset:%s:%s";

    /**
     * 作者积分消费幂等性控制 Redis Key 模板: Cache::Novel::author:points:deduct:idempotent:{authorId}:{consumeType}:{relatedId}:{timestamp}
     */
    public static final String AUTHOR_POINTS_DEDUCT_IDEMPOTENT_KEY = AUTHOR_POINTS_PREFIX + "deduct:idempotent:%s:%s:%s:%s";

    /**
     * 小说点击榜 ZSet 缓存 Key
     */
    public static final String BOOK_VISIT_RANK_ZSET = REDIS_CACHE_PREFIX + "visit_rank";
    /**
     * 小说点击榜构建中 ZSet Key 前缀（用于全量校准）
     */
    public static final String BOOK_VISIT_RANK_BUILD_ZSET_PREFIX = REDIS_CACHE_PREFIX + "visit_rank:build:";
    /**
     * 小说点击榜全量扫描任务锁 Key
     */
    public static final String BOOK_VISIT_RANK_SCAN_LOCK_KEY = REDIS_CACHE_PREFIX + "visit_rank:scan:lock";
    /**
     * 小说点击榜全量扫描游标（最近扫描到的 bookId）
     */
    public static final String BOOK_VISIT_RANK_SCAN_LAST_ID_KEY = REDIS_CACHE_PREFIX + "visit_rank:scan:last_id";
    /**
     * 小说点击榜全量扫描轮次标识
     */
    public static final String BOOK_VISIT_RANK_SCAN_ROUND_ID_KEY = REDIS_CACHE_PREFIX + "visit_rank:scan:round_id";
    /**
     * 点击榜全量扫描锁过期时间（秒）
     */
    public static final long BOOK_VISIT_RANK_SCAN_LOCK_TTL_SECONDS = 10 * 60;
    /**
     * 点击榜全量扫描锁看门狗续约间隔（秒）
     */
    public static final long BOOK_VISIT_RANK_SCAN_LOCK_WATCHDOG_INTERVAL_SECONDS = 30;
    /**
     * 点击榜全量扫描锁看门狗连续续约失败阈值
     */
    public static final int BOOK_VISIT_RANK_SCAN_LOCK_WATCHDOG_MAX_FAIL_COUNT = 3;
    /**
     * 点击榜候选池容量（前台展示Top30，这里保留更大缓冲）
     */
    public static final int BOOK_VISIT_RANK_CANDIDATE_SIZE = 200;
    /**
     * 点击榜全量扫描单批次大小
     */
    public static final int BOOK_VISIT_RANK_SCAN_BATCH_SIZE = 50;

    /**
     * 小说信息 Hash 缓存 Key 前缀
     */
    public static final String BOOK_INFO_HASH_PREFIX = REDIS_CACHE_PREFIX + "book_info:";
    /**
     * 书籍不存在空值缓存 Key 前缀
     */
    public static final String BOOK_INFO_NULL_CACHE_PREFIX = REDIS_CACHE_PREFIX + "book_info_null:";
    /**
     * 书籍不存在空值缓存 TTL 秒数（短TTL，防止长时间误伤新增书籍）
     */
    public static final long BOOK_INFO_NULL_CACHE_TTL_SECONDS = 120;

    /**
     * 小说点击量缓冲 Hash Key (用于批量更新 DB)
     */
    public static final String BOOK_VISIT_COUNT_HASH = REDIS_CACHE_PREFIX + "book_visit_buffer";
    /**
     * 访问量同步任务的实例间租约锁。
     */
    public static final String BOOK_VISIT_SYNC_LOCK_KEY = REDIS_CACHE_PREFIX + "book_visit_sync:lock";
    /**
     * 等待落库的访问量批次，member 为 batchId，score 为批次创建时间戳。
     */
    public static final String BOOK_VISIT_SYNC_PENDING_ZSET = REDIS_CACHE_PREFIX + "book_visit_sync:pending";
    /**
     * 访问量批次 Hash Key 前缀，完整 Key 以 batchId 结尾。
     */
    public static final String BOOK_VISIT_SYNC_BATCH_HASH_PREFIX = REDIS_CACHE_PREFIX + "book_visit_sync:batch:";
    /**
     * 书籍存在性布隆过滤器 Key（线上生效）
     */
    public static final String BOOK_EXIST_BLOOM_KEY = REDIS_CACHE_PREFIX + "book_exist_bloom";
    /**
     * 书籍存在性布隆过滤器构建 Key（临时）
     */
    public static final String BOOK_EXIST_BLOOM_BUILD_KEY = REDIS_CACHE_PREFIX + "book_exist_bloom:build";
    /**
     * 布隆过滤器位图大小（bit），约 16MB 内存
     */
    public static final long BOOK_EXIST_BLOOM_BITMAP_SIZE = 1L << 27;
    /**
     * 布隆过滤器哈希函数数量
     */
    public static final int BOOK_EXIST_BLOOM_HASH_NUM = 3;
    /**
     * 小说访问 UV 去重集合 Key 前缀
     */
    public static final String BOOK_VISIT_UV_SET_PREFIX = REDIS_CACHE_PREFIX + "book_visit_uv:";
    /**
     * 小说访问 UV 去重窗口秒数（按窗口去重）
     */
    public static final long BOOK_VISIT_UV_WINDOW_SECONDS = 120;
    /**
     * 小说访问 UV 去重集合 TTL 秒数（略大于窗口，避免边界丢计数）
     */
    public static final long BOOK_VISIT_UV_SET_TTL_SECONDS = 300;
    /**
     * UV 去重集合总 key 数告警阈值
     */
    public static final long BOOK_VISIT_UV_KEY_COUNT_ALERT_THRESHOLD = 200000L;
    /**
     * UV 去重集合热点基数（SCARD）告警阈值
     */
    public static final long BOOK_VISIT_UV_SCARD_HOT_ALERT_THRESHOLD = 10000L;
    /**
     * UV 热点监控采样书籍数（按实时榜单TopN）
     */
    public static final long BOOK_VISIT_UV_MONITOR_SAMPLE_SIZE = 30L;

    /**
     * Token 黑名单 Redis Key 前缀
     */
    public static final String TOKEN_BLACKLIST_PREFIX = REDIS_CACHE_PREFIX + "token:blacklist:";

    /**
     * 缓存配置常量
     */
    public enum RedisCacheEnum {

        BOOK_CATEGORY_LIST_CACHE(BOOK_CATEGORY_LIST_CACHE_NAME, 60 * 30),

        USER_INFO_CACHE(USER_INFO_CACHE_NAME, 60 * 60 * 24),

        AUTHOR_INFO_CACHE(AUTHOR_INFO_CACHE_NAME, 60 * 60 * 48);

        private final String name;
        /** 失效时间（秒），0 表示不设置过期时间 */
        private final int ttl;

        RedisCacheEnum(String name, int ttl) {
            this.name = name;
            this.ttl = ttl;
        }

        public String getName() {
            return name;
        }

        public int getTtl() {
            return ttl;
        }

    }

}
