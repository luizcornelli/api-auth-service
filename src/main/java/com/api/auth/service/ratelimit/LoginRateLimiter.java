package com.api.auth.service.ratelimit;

import com.api.auth.service.user.User;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.BucketConfiguration;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/**
 * Rate limiting do login com token bucket: um limite por IP (protege contra varredura de
 * contas) e outro por e-mail (protege uma conta contra ataques distribuídos).
 */
@Component
public class LoginRateLimiter {

    private static final String KEY_PREFIX = "auth:rate-limit:login:";

    private final BucketResolver buckets;
    private final BucketConfiguration perIp;
    private final BucketConfiguration perEmail;

    public LoginRateLimiter(BucketResolver buckets, RateLimitProperties properties) {
        this.buckets = buckets;
        this.perIp = configuration(properties.login().perIp());
        this.perEmail = configuration(properties.login().perEmail());
    }

    public void check(String clientIp, String email) {
        consume(KEY_PREFIX + "ip:" + clientIp, perIp);
        consume(KEY_PREFIX + "email:" + User.normalizeEmail(email), perEmail);
    }

    private void consume(String key, BucketConfiguration configuration) {
        var probe = buckets.resolve(key, configuration).tryConsumeAndReturnRemaining(1);
        if (!probe.isConsumed()) {
            var seconds = TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill());
            throw new RateLimitExceededException(Math.max(1, seconds));
        }
    }

    private static BucketConfiguration configuration(RateLimitProperties.Limit limit) {
        var bandwidth = Bandwidth.builder()
                .capacity(limit.capacity())
                .refillGreedy(limit.capacity(), limit.period())
                .build();
        return BucketConfiguration.builder().addLimit(bandwidth).build();
    }
}
