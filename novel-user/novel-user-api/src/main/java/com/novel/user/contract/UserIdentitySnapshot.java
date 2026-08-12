package com.novel.user.contract;

public record UserIdentitySnapshot(
        Long userId,
        Integer userStatus,
        Long authorId,
        String authorPenName,
        Integer authorStatus,
        Long version) {
}
