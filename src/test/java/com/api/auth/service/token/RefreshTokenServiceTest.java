package com.api.auth.service.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.api.auth.service.support.TestJwtProperties;
import com.api.auth.service.support.TestUsers;
import com.api.auth.service.user.Role;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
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

    @Test
    void deveRotacionarRefreshTokenValidoMantendoAFamilia() {
        var user = TestUsers.user("a@exemplo.com", Role.USER);
        var familia = UUID.randomUUID();
        var atual = new RefreshToken(user, familia, TokenHasher.sha256("token-atual"), AGORA.minusSeconds(60),
                AGORA.plus(Duration.ofDays(1)));
        given(repository.findForUpdateByTokenHash(TokenHasher.sha256("token-atual"))).willReturn(Optional.of(atual));
        given(repository.save(any(RefreshToken.class))).willAnswer(inv -> inv.getArgument(0));

        var rotation = service.rotate("token-atual");

        assertThat(atual.getUsedAt()).isEqualTo(AGORA);
        assertThat(rotation.user()).isSameAs(user);
        assertThat(rotation.refreshToken().value()).isNotEqualTo("token-atual");
        var captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getFamilyId()).isEqualTo(familia);
        assertThat(captor.getValue().getTokenHash()).isEqualTo(TokenHasher.sha256(rotation.refreshToken().value()));
        assertThat(captor.getValue().getExpiresAt()).isEqualTo(AGORA.plus(Duration.ofDays(7)));
    }

    @Test
    void deveRevogarAFamiliaInteiraQuandoTokenJaUsadoForReutilizado() {
        var user = TestUsers.user("a@exemplo.com", Role.USER);
        var familia = UUID.randomUUID();
        var usado = new RefreshToken(user, familia, TokenHasher.sha256("token-usado"), AGORA.minusSeconds(60),
                AGORA.plus(Duration.ofDays(1)));
        usado.markUsed(AGORA.minusSeconds(30));
        given(repository.findForUpdateByTokenHash(TokenHasher.sha256("token-usado"))).willReturn(Optional.of(usado));

        assertThatThrownBy(() -> service.rotate("token-usado")).isInstanceOf(InvalidRefreshTokenException.class);

        verify(repository).revokeFamily(familia, AGORA);
        verify(repository, never()).save(any());
    }

    @Test
    void deveRejeitarRefreshTokenRevogado() {
        var user = TestUsers.user("a@exemplo.com", Role.USER);
        var revogado = new RefreshToken(user, UUID.randomUUID(), TokenHasher.sha256("token-revogado"),
                AGORA.minusSeconds(60), AGORA.plus(Duration.ofDays(1)));
        revogado.revoke(AGORA.minusSeconds(10));
        given(repository.findForUpdateByTokenHash(TokenHasher.sha256("token-revogado"))).willReturn(Optional.of(revogado));

        assertThatThrownBy(() -> service.rotate("token-revogado")).isInstanceOf(InvalidRefreshTokenException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void deveRejeitarRefreshTokenExpirado() {
        var user = TestUsers.user("a@exemplo.com", Role.USER);
        var expirado = new RefreshToken(user, UUID.randomUUID(), TokenHasher.sha256("token-expirado"),
                AGORA.minus(Duration.ofDays(8)), AGORA);
        given(repository.findForUpdateByTokenHash(TokenHasher.sha256("token-expirado"))).willReturn(Optional.of(expirado));

        assertThatThrownBy(() -> service.rotate("token-expirado")).isInstanceOf(InvalidRefreshTokenException.class);

        verify(repository, never()).save(any());
    }

    @Test
    void deveRejeitarRefreshTokenDesconhecido() {
        given(repository.findForUpdateByTokenHash(TokenHasher.sha256("inexistente"))).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.rotate("inexistente")).isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void deveRevogarAFamiliaDoRefreshTokenNoLogout() {
        var user = TestUsers.user("a@exemplo.com", Role.USER);
        var familia = UUID.randomUUID();
        var token = new RefreshToken(user, familia, TokenHasher.sha256("token"), AGORA, AGORA.plus(Duration.ofDays(7)));
        given(repository.findByTokenHash(TokenHasher.sha256("token"))).willReturn(Optional.of(token));

        service.revoke("token", user.getId());

        verify(repository).revokeFamily(familia, AGORA);
    }

    @Test
    void deveIgnorarLogoutComRefreshTokenDeOutroUsuario() {
        var dono = TestUsers.user("dono@exemplo.com", Role.USER);
        var token = new RefreshToken(dono, UUID.randomUUID(), TokenHasher.sha256("token"), AGORA,
                AGORA.plus(Duration.ofDays(7)));
        given(repository.findByTokenHash(TokenHasher.sha256("token"))).willReturn(Optional.of(token));

        service.revoke("token", UUID.randomUUID());

        verify(repository, never()).revokeFamily(any(), any());
    }
}
