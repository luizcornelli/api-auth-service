package com.api.auth.service.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

class LoginRateLimiterTest {

    private final Map<String, Bucket> buckets = new HashMap<>();
    private LoginRateLimiter rateLimiter;

    @BeforeEach
    void setUp() {
        var properties = new RateLimitProperties(new RateLimitProperties.Login(
                new RateLimitProperties.Limit(10, Duration.ofMinutes(1)),
                new RateLimitProperties.Limit(5, Duration.ofMinutes(1))));
        rateLimiter = new LoginRateLimiter(this::bucketEmMemoria, properties);
    }

    @Test
    void devePermitirAteDezTentativasPorIp() {
        for (int i = 0; i < 10; i++) {
            var email = "user" + i + "@exemplo.com";
            assertThatCode(() -> rateLimiter.check("10.0.0.1", email)).doesNotThrowAnyException();
        }

        assertThatThrownBy(() -> rateLimiter.check("10.0.0.1", "outro@exemplo.com"))
                .isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void devePermitirAteCincoTentativasPorEmailMesmoVindoDeIpsDiferentes() {
        for (int i = 0; i < 5; i++) {
            var ip = "10.0.0." + i;
            assertThatCode(() -> rateLimiter.check(ip, "alvo@exemplo.com")).doesNotThrowAnyException();
        }

        assertThatThrownBy(() -> rateLimiter.check("10.0.0.99", "alvo@exemplo.com"))
                .isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void deveTratarEmailsComCaixaDiferenteComoOMesmoBucket() {
        for (int i = 0; i < 5; i++) {
            rateLimiter.check("10.0.0." + i, i % 2 == 0 ? "Alvo@Exemplo.com" : "alvo@exemplo.com");
        }

        assertThatThrownBy(() -> rateLimiter.check("10.0.0.99", "ALVO@exemplo.com"))
                .isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void deveIsolarIpsDiferentes() {
        for (int i = 0; i < 10; i++) {
            rateLimiter.check("10.0.0.1", "user" + i + "@exemplo.com");
        }

        assertThatCode(() -> rateLimiter.check("10.0.0.2", "novo@exemplo.com")).doesNotThrowAnyException();
    }

    @Test
    void deveInformarRetryAfterEmSegundos() {
        for (int i = 0; i < 5; i++) {
            rateLimiter.check("10.0.0." + i, "alvo@exemplo.com");
        }

        assertThatThrownBy(() -> rateLimiter.check("10.0.0.99", "alvo@exemplo.com"))
                .isInstanceOfSatisfying(RateLimitExceededException.class, e -> {
                    assertThat(e.getStatusCode().value()).isEqualTo(429);
                    var retryAfter = Long.parseLong(e.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
                    assertThat(retryAfter).isBetween(1L, 60L);
                });
    }

    private Bucket bucketEmMemoria(String key, BucketConfiguration configuration) {
        return buckets.computeIfAbsent(key, k -> {
            var builder = Bucket.builder();
            for (var bandwidth : configuration.getBandwidths()) {
                builder.addLimit(bandwidth);
            }
            return builder.build();
        });
    }
}
