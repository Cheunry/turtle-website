package com.novel.config.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Duration;

@Component
@RequiredArgsConstructor
public class InternalRequestAuthInterceptor implements HandlerInterceptor {
    private final InternalAuthProperties properties;
    private final StringRedisTemplate redisTemplate;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!properties.isEnabled()) {
            return true;
        }
        String timestamp = request.getHeader("X-Internal-Timestamp");
        String nonce = request.getHeader("X-Internal-Nonce");
        String signature = request.getHeader("X-Internal-Signature");
        if (!isFresh(timestamp) || nonce == null || nonce.length() < 16) {
            return reject(response);
        }
        String expected = InternalRequestSignature.sign(properties.getSecret(), request.getMethod(),
                request.getRequestURI(), timestamp, nonce);
        if (!InternalRequestSignature.matches(expected, signature)) {
            return reject(response);
        }
        String key = "internal-auth:nonce:" + nonce;
        Boolean firstUse = redisTemplate.opsForValue().setIfAbsent(key, "1", properties.getReplayWindow());
        return Boolean.TRUE.equals(firstUse) || reject(response);
    }

    private boolean isFresh(String timestamp) {
        try {
            long requestTime = Long.parseLong(timestamp);
            Duration skew = Duration.ofMillis(Math.abs(System.currentTimeMillis() - requestTime));
            return skew.compareTo(properties.getReplayWindow()) <= 0;
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean reject(HttpServletResponse response) {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        return false;
    }
}
