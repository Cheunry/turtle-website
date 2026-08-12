package com.novel.ai.contract.event;

public record ContentAuditRequestedV1(
        String requestId,
        String contentType,
        Long contentId,
        Long bookId,
        Long authorId,
        String title,
        String content,
        Long categoryId,
        String categoryName,
        Integer chapterNum,
        Long contentVersion) {
    public static final String TYPE = "ai.content-audit.requested.v1";
}
