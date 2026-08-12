package com.novel.config.security;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class InternalFeignRequestInterceptor implements RequestInterceptor {
    private final InternalAuthProperties properties;

    @Override
    public void apply(RequestTemplate template) {
        if (!properties.isEnabled() || !template.path().startsWith("/api/inner/")) {
            return;
        }
        String timestamp = String.valueOf(System.currentTimeMillis());
        String nonce = UUID.randomUUID().toString();
        String signature = InternalRequestSignature.sign(properties.getSecret(), template.method(),
                template.path(), timestamp, nonce);
        template.header("X-Internal-Timestamp", timestamp);
        template.header("X-Internal-Nonce", nonce);
        template.header("X-Internal-Signature", signature);
    }
}
