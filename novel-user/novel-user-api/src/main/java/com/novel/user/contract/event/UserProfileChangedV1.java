package com.novel.user.contract.event;

import java.time.Instant;

public record UserProfileChangedV1(
        Long userId,
        String nickname,
        String photo,
        Integer status,
        Long profileVersion,
        Instant changedAt) {
    public static final String TYPE = "user.profile.changed.v1";
}
