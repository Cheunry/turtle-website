package com.novel.user.controller.inner;

import com.novel.common.constant.ApiRouterConsts;
import com.novel.common.resp.RestResp;
import com.novel.user.dto.req.MessageSendReqDto;
import com.novel.user.service.MessageService;
import com.novel.user.dto.resp.UserInfoRespDto;
import com.novel.user.service.UserService;
import com.novel.user.contract.UserIdentitySnapshot;
import com.novel.user.contract.UserProfileSnapshot;
import com.novel.user.dao.entity.AuthorInfo;
import com.novel.user.dao.entity.UserInfo;
import com.novel.user.service.CacheService;
import com.novel.common.constant.ErrorCodeEnum;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

@Tag(name = "InnerBookController", description = "内部调用-用户模块")
@RestController
@RequestMapping(ApiRouterConsts.API_INNER_USER_URL_PREFIX)
@RequiredArgsConstructor
public class InnerUserController {

    private final UserService userService;
    private final MessageService messageService;
    private final CacheService cacheService;

    @Operation(summary = "查询用户及作者身份快照")
    @GetMapping("identities/{userId}")
    RestResp<UserIdentitySnapshot> getIdentity(@PathVariable Long userId) {
        UserInfo user = cacheService.getUserInfo(userId);
        if (user == null) {
            return RestResp.fail(ErrorCodeEnum.USER_ACCOUNT_NOT_EXIST);
        }
        AuthorInfo author = cacheService.getAuthorInfoByUserIdFromCache(userId);
        long userVersion = user.getUpdateTime() == null
                ? 0L : user.getUpdateTime().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        long authorVersion = author == null || author.getUpdateTime() == null
                ? 0L : author.getUpdateTime().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        return RestResp.ok(new UserIdentitySnapshot(userId, user.getStatus(),
                author == null ? null : author.getId(), author == null ? null : author.getPenName(),
                author == null ? null : author.getStatus(), Math.max(userVersion, authorVersion)));
    }

    @Operation(summary = "批量查询用户公开资料快照")
    @PostMapping("profiles:batchGet")
    RestResp<List<UserProfileSnapshot>> batchGetProfiles(@RequestBody List<Long> userIds) {
        if (userIds == null || userIds.size() > 200) {
            return RestResp.fail(ErrorCodeEnum.USER_REQUEST_PARAM_ERROR);
        }
        List<UserProfileSnapshot> profiles = userIds.stream().distinct().map(cacheService::getUserInfo)
                .filter(java.util.Objects::nonNull)
                .map(user -> new UserProfileSnapshot(user.getId(), user.getNickName(), user.getUserPhoto(),
                        user.getStatus(), user.getUpdateTime() == null ? 0L
                        : user.getUpdateTime().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()))
                .toList();
        return RestResp.ok(profiles);
    }

    /**
     * 批量查询用户信息
     */
    @Operation(summary = "批量查询用户信息")
    @PostMapping("listUserInfoByIds")
    RestResp<List<UserInfoRespDto>> listUserInfoByIds(@RequestBody List<Long> userIds) {
        return userService.listUserInfoByIds(userIds);
    }

    /**
     * 发送消息
     */
    @Operation(summary = "发送消息")
    @PostMapping("sendMessage")
    RestResp<Void> sendMessage(@RequestBody MessageSendReqDto dto) {
        messageService.sendMessage(dto);
        return RestResp.ok();
    }
}
