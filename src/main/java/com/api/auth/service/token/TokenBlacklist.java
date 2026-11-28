package com.api.auth.service.token;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Blacklist de access tokens (por jti) no Redis. A chave expira junto com o token, então a
 * blacklist nunca cresce além dos tokens ainda válidos.
 */
@Component
public class TokenBlacklist {

    private static final String KEY_PREFIX = "auth:blacklist:";

    private final StringRedisTemplate redis;
    private final Clock clock;

    public TokenBlacklist(StringRedisTemplate redis, Clock clock) {
        this.redis = redis;
        this.clock = clock;
    }

    public void revoke(String jti, Instant expiresAt) {
        var ttl = Duration.between(clock.instant(), expiresAt);
        if (ttl.isNegative() || ttl.isZero()) {
            return;
        }
        redis.opsForValue().set(KEY_PREFIX + jti, "revoked", ttl);
    }

    public boolean isRevoked(String jti) {
        return Boolean.TRUE.equals(redis.hasKey(KEY_PREFIX + jti));
    }
}
