package com.novel.user.contract.event;

import java.time.Instant;

public record AuthorIdentityChangedV1(
        Long userId,
        Long authorId,
        String penName,
        Integer status,
        Long identityVersion,
        Instant changedAt) {
    public static final String TYPE = "author.identity.changed.v1";
}
