package com.api.auth.service.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
class TokenBlacklistTest {

    private static final Instant AGORA = Instant.parse("2026-01-01T10:00:00Z");

    @Mock
    private StringRedisTemplate redis;

    @Mock
    private ValueOperations<String, String> values;

    private TokenBlacklist blacklist;

    @BeforeEach
    void setUp() {
        blacklist = new TokenBlacklist(redis, Clock.fixed(AGORA, ZoneOffset.UTC));
    }

    @Test
    void deveAdicionarJtiNaBlacklistComTtlIgualAoTempoRestanteDoToken() {
        given(redis.opsForValue()).willReturn(values);

        blacklist.revoke("jti-1", AGORA.plusSeconds(600));

        verify(values).set("auth:blacklist:jti-1", "revoked", Duration.ofSeconds(600));
    }

    @Test
    void deveIgnorarTokenJaExpirado() {
        blacklist.revoke("jti-1", AGORA.minusSeconds(1));

        verifyNoInteractions(redis);
    }

    @Test
    void deveInformarQueJtiEstaRevogado() {
        given(redis.hasKey("auth:blacklist:jti-1")).willReturn(true);

        assertThat(blacklist.isRevoked("jti-1")).isTrue();
    }

    @Test
    void deveInformarQueJtiNaoEstaRevogado() {
        given(redis.hasKey("auth:blacklist:jti-2")).willReturn(false);

        assertThat(blacklist.isRevoked("jti-2")).isFalse();
    }
}
