package com.api.auth.service.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.api.auth.service.support.TestJwtProperties;
import com.api.auth.service.support.TestUsers;
import com.api.auth.service.user.Role;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    private static final Instant AGORA = Instant.parse("2026-01-01T10:00:00Z");

    @Mock
    private RefreshTokenRepository repository;

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(repository, TestJwtProperties.padrao(), Clock.fixed(AGORA, ZoneOffset.UTC));
    }

    @Test
    void deveEmitirRefreshTokenOpacoPersistindoApenasOHash() {
        var user = TestUsers.user("a@exemplo.com", Role.USER);
        given(repository.save(any(RefreshToken.class))).willAnswer(inv -> inv.getArgument(0));

        var issued = service.issue(user);

        var captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(captor.capture());
        var salvo = captor.getValue();
        assertThat(salvo.getTokenHash()).isEqualTo(TokenHasher.sha256(issued.value())).isNotEqualTo(issued.value());
        assertThat(salvo.getUser()).isSameAs(user);
        assertThat(salvo.getFamilyId()).isNotNull();
        assertThat(salvo.getExpiresAt()).isEqualTo(AGORA.plus(Duration.ofDays(7)));
        assertThat(issued.expiresAt()).isEqualTo(salvo.getExpiresAt());
    }
}
