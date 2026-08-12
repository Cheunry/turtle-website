package com.novel.common.constant;

/**
 * AMQP/MQ 相关常量
 */
public class AmqpConsts {

    public static class AiDomainMq {
        public static final String TOPIC = "topic-ai-domain";
        public static final String TAG_JOB_FAILED_V1 = "job_failed_v1";
        public static final String TAG_AUDIT_EXPERIENCE_UPSERT_V1 = "audit_experience_upsert_v1";
        public static final String CONSUMER_GROUP_USER_JOB_FAILED = "group-user-ai-job-failed";
        public static final String CONSUMER_GROUP_AI_AUDIT_EXPERIENCE = "group-ai-audit-experience-upsert";
    }

    public static class UserDomainMq {
        public static final String TOPIC = "topic-user-domain";
        public static final String TAG_PROFILE_CHANGED_V1 = "profile_changed_v1";
        public static final String TAG_AUTHOR_IDENTITY_CHANGED_V1 = "author_identity_changed_v1";
        public static final String CONSUMER_GROUP_BOOK_PROFILE = "group-book-user-profile-projection";
        public static final String CONSUMER_GROUP_BOOK_AUTHOR = "group-book-author-identity-projection";
        public static final String TAG_NOTIFICATION_REQUESTED_V1 = "notification_requested_v1";
        public static final String CONSUMER_GROUP_USER_NOTIFICATION = "group-user-notification-requested";
    }

    /**
     * 小说信息改变 MQ
     */
    public static class BookChangeMq {

        /**
         * 小说信息改变 Topic
         */
        public static final String TOPIC = "topic-book-change";
        
        /**
         * 消息 Tag: 用于区分是哪种类型的改变（例如只是点击量更新，还是内容更新）
         * 目前可以统一处理，也可以分 Tag
         */
        public static final String TAG_UPDATE = "update";

        /** Versioned event carrying a complete search document snapshot. */
        public static final String TAG_SEARCH_DOCUMENT_V1 = "search_document_v1";

        public static final String TAG_BOOKSHELF_SUMMARY_V1 = "bookshelf_summary_v1";

        /**
         * 消息 Tag: 章节更新（用于推送通知）
         */
        public static final String TAG_CHAPTER_UPDATE = "chapter_update";

        public static final String TAG_CHAPTER_PUBLISHED_V1 = "chapter_published_v1";

        /**
         * 消费者组 - ES 同步
         */
        public static final String CONSUMER_GROUP_ES = "group-book-es-sync";

        public static final String CONSUMER_GROUP_BOOKSHELF_PROJECTION = "group-user-bookshelf-projection";
        public static final String CONSUMER_GROUP_CHAPTER_NOTIFICATION = "group-user-chapter-notification-v1";

    }

    /**
     * 小说审核请求 MQ（业务服务 -> AI服务）
     */
    public static class BookAuditRequestMq {

        /**
         * 审核请求 Topic
         */
        public static final String TOPIC = "topic-book-audit-request";

        /**
         * 审核书籍请求 Tag
         */
        public static final String TAG_AUDIT_BOOK_REQUEST = "audit_book_request";

        /**
         * 审核章节请求 Tag
         */
        public static final String TAG_AUDIT_CHAPTER_REQUEST = "audit_chapter_request";

        /**
         * 消费者组 - AI服务处理书籍审核请求
         */
        public static final String CONSUMER_GROUP_AUDIT_BOOK_REQUEST = "group-ai-audit-book-request";

        /**
         * 消费者组 - AI服务处理章节审核请求
         */
        public static final String CONSUMER_GROUP_AUDIT_CHAPTER_REQUEST = "group-ai-audit-chapter-request";

    }

    /**
     * 小说审核结果 MQ（AI服务 -> 业务服务）
     */
    public static class BookAuditResultMq {

        /**
         * 审核结果 Topic
         */
        public static final String TOPIC = "topic-book-audit-result";

        /**
         * 书籍审核结果 Tag
         */
        public static final String TAG_AUDIT_BOOK_RESULT = "audit_book_result";

        /**
         * 章节审核结果 Tag
         */
        public static final String TAG_AUDIT_CHAPTER_RESULT = "audit_chapter_result";

        /**
         * 消费者组 - 业务服务处理书籍审核结果
         */
        public static final String CONSUMER_GROUP_AUDIT_BOOK_RESULT = "group-book-audit-book-result";

        /**
         * 消费者组 - 业务服务处理章节审核结果
         */
        public static final String CONSUMER_GROUP_AUDIT_CHAPTER_RESULT = "group-book-audit-chapter-result";

    }

    /**
     * 章节提交 MQ（网关 -> 业务服务，用于完全异步化章节更新）
     */
    public static class ChapterSubmitMq {

        /**
         * 章节提交 Topic
         */
        public static final String TOPIC = "topic-chapter-submit";

        /**
         * 章节提交 Tag
         */
        public static final String TAG_SUBMIT = "submit";

        /**
         * 消费者组 - 处理章节提交
         */
        public static final String CONSUMER_GROUP_SUBMIT = "group-chapter-submit";

    }

    /**
     * 书籍提交 MQ（网关 -> 业务服务，用于完全异步化书籍新增/更新）
     */
    public static class BookSubmitMq {

        /**
         * 书籍提交 Topic
         */
        public static final String TOPIC = "topic-book-submit";

        /**
         * 书籍提交 Tag
         */
        public static final String TAG_SUBMIT = "submit";

        /**
         * 消费者组 - 处理书籍提交
         */
        public static final String CONSUMER_GROUP_SUBMIT = "group-book-submit";

    }

    /**
     * 作者积分消费 MQ
     */
    public static class AuthorPointsConsumeMq {

        /**
         * 作者积分消费 Topic
         */
        public static final String TOPIC = "topic-author-points-consume";

        /**
         * 扣除积分 Tag
         */
        public static final String TAG_DEDUCT = "deduct";

        /**
         * 回滚积分 Tag
         */
        public static final String TAG_ROLLBACK = "rollback";

        /**
         * 消费者组 - 持久化积分消费记录
         */
        public static final String CONSUMER_GROUP_PERSIST = "group-author-points-persist";

        /**
         * 消费者组 - 持久化积分回滚记录
         */
        public static final String CONSUMER_GROUP_ROLLBACK = "group-author-points-rollback";

    }

    /**
     * novel-book-service 事务消息生产者组，须与该服务 {@code rocketmq.producer.group} 配置一致。
     */
    public static final String NOVEL_BOOK_TX_PRODUCER_GROUP = "novel-book-tx-producer";
}
