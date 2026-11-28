package com.api.auth.service.ratelimit;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(Login login) {

    public record Login(Limit perIp, Limit perEmail) {
    }

    public record Limit(long capacity, Duration period) {
    }
}
