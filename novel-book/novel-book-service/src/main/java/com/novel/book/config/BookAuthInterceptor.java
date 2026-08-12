package com.novel.book.config;

import com.novel.common.auth.JwtService;
import com.novel.common.auth.UserHolder;
import com.novel.common.constant.ErrorCodeEnum;
import com.novel.common.constant.SystemConfigConsts;
import com.novel.common.resp.RestResp;
import com.novel.config.exception.BusinessException;
import com.novel.user.contract.UserIdentitySnapshot;
import com.novel.user.feign.UserIdentityClient;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;

@Component
@RequiredArgsConstructor
public class BookAuthInterceptor implements HandlerInterceptor {

    private final JwtService jwtService;
    private final ObjectProvider<UserIdentityClient> identityClientProvider;
    private final JdbcTemplate jdbcTemplate;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String token = request.getHeader(SystemConfigConsts.HTTP_AUTH_HEADER_NAME);
        if (!StringUtils.hasText(token)) {
            throw new BusinessException(ErrorCodeEnum.AUTH_TOKEN_MISSING);
        }
        Long userId = jwtService.parseToken(token, SystemConfigConsts.NOVEL_FRONT_KEY);
        if (userId == null) {
            throw new BusinessException(ErrorCodeEnum.AUTH_TOKEN_INVALID);
        }
        UserIdentitySnapshot identity = findProjection(userId);
        if (identity == null) {
            RestResp<UserIdentitySnapshot> identityResp = identityClientProvider.getObject().getIdentity(userId);
            identity = identityResp == null ? null : identityResp.getData();
            if (identity != null) repairProjection(identity);
        }
        if (identity == null || identity.userStatus() == null || identity.userStatus() != 0) {
            throw new BusinessException(ErrorCodeEnum.USER_UN_AUTH);
        }
        UserHolder.setUserId(userId);
        if (identity.authorId() != null && identity.authorStatus() != null && identity.authorStatus() == 0) {
            UserHolder.setAuthorId(identity.authorId());
            UserHolder.setAuthorPenName(identity.authorPenName());
        }
        return true;
    }

    private UserIdentitySnapshot findProjection(Long userId) {
        List<UserIdentitySnapshot> rows = jdbcTemplate.query("""
                SELECT p.user_id,p.status,a.author_id,a.pen_name,a.status,
                       GREATEST(p.aggregate_version,COALESCE(a.aggregate_version,0))
                FROM book_user_profile_projection p
                LEFT JOIN book_author_identity_projection a ON a.user_id=p.user_id
                WHERE p.user_id=?
                """, (rs, rowNum) -> new UserIdentitySnapshot(rs.getLong(1), rs.getInt(2),
                rs.getObject(3, Long.class), rs.getString(4), rs.getObject(5, Integer.class), rs.getLong(6)), userId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private void repairProjection(UserIdentitySnapshot identity) {
        jdbcTemplate.update("""
                INSERT INTO book_user_profile_projection(user_id,nickname,photo,status,aggregate_version,update_time)
                VALUES (?,NULL,NULL,?,?,NOW())
                ON DUPLICATE KEY UPDATE status=VALUES(status),aggregate_version=GREATEST(aggregate_version,VALUES(aggregate_version)),update_time=NOW()
                """, identity.userId(), identity.userStatus(), identity.version());
        if (identity.authorId() != null) {
            jdbcTemplate.update("""
                    INSERT INTO book_author_identity_projection(user_id,author_id,pen_name,status,aggregate_version,update_time)
                    VALUES (?,?,?,?,?,NOW())
                    ON DUPLICATE KEY UPDATE author_id=VALUES(author_id),pen_name=VALUES(pen_name),status=VALUES(status),
                    aggregate_version=GREATEST(aggregate_version,VALUES(aggregate_version)),update_time=NOW()
                    """, identity.userId(), identity.authorId(), identity.authorPenName(),
                    identity.authorStatus(), identity.version());
        }
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserHolder.clear();
    }
}
