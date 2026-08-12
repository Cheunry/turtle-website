package com.novel.user.feign;

import com.novel.common.resp.RestResp;
import com.novel.user.contract.UserIdentitySnapshot;
import com.novel.user.contract.UserProfileSnapshot;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/** Narrow, read-only repair client for identity projections. */
@FeignClient(value = "novel-user-service", contextId = "userIdentityClient")
public interface UserIdentityClient {

    @GetMapping("/api/inner/user/identities/{userId}")
    RestResp<UserIdentitySnapshot> getIdentity(@PathVariable("userId") Long userId);

    @PostMapping("/api/inner/user/profiles:batchGet")
    RestResp<List<UserProfileSnapshot>> batchGetProfiles(@RequestBody List<Long> userIds);
}
