package com.novel.user.contract;

public record UserProfileSnapshot(
        Long userId,
        String nickname,
        String photo,
        Integer status,
        Long version) {
}
