package com.novel.config.security;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Component
@ConfigurationProperties(prefix = "novel.internal-auth")
public class InternalAuthProperties {
    /** Opt-in locally; production must explicitly enable it together with a strong secret. */
    private boolean enabled = false;
    private String secret;
    private Duration replayWindow = Duration.ofSeconds(60);

    @PostConstruct
    void validate() {
        if (enabled && (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32)) {
            throw new IllegalStateException("novel.internal-auth.secret must contain at least 32 bytes");
        }
    }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getSecret() { return secret; }
    public void setSecret(String secret) { this.secret = secret; }
    public Duration getReplayWindow() { return replayWindow; }
    public void setReplayWindow(Duration replayWindow) { this.replayWindow = replayWindow; }
}
