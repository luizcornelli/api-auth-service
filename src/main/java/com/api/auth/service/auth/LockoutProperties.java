package com.api.auth.service.auth;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.security.lockout")
public record LockoutProperties(int maxAttempts, Duration duration) {
}
