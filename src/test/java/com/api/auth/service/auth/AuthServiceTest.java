package com.api.auth.service.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.api.auth.service.support.TestUsers;
import com.api.auth.service.token.AccessToken;
import com.api.auth.service.token.AccessTokenService;
import com.api.auth.service.token.IssuedRefreshToken;
import com.api.auth.service.token.RefreshTokenRotation;
import com.api.auth.service.token.RefreshTokenService;
import com.api.auth.service.token.TokenBlacklist;
import com.api.auth.service.user.Role;
import com.api.auth.service.user.User;
import com.api.auth.service.user.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final Instant AGORA = Instant.parse("2026-01-01T10:00:00Z");

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AccessTokenService accessTokenService;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private TokenBlacklist tokenBlacklist;

    private AuthService authService;
    private User user;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, passwordEncoder, accessTokenService, refreshTokenService, tokenBlacklist,
                new LockoutProperties(5, Duration.ofMinutes(15)), Clock.fixed(AGORA, ZoneOffset.UTC));
        user = TestUsers.user("a@exemplo.com", Role.USER);
    }

    @Test
    void deveRetornarTokensQuandoCredenciaisValidas() {
        given(userRepository.findByEmail("a@exemplo.com")).willReturn(Optional.of(user));
        given(passwordEncoder.matches("senha-correta", user.getPasswordHash())).willReturn(true);
        given(accessTokenService.issue(user)).willReturn(new AccessToken("access.jwt", "jti-1", AGORA.plusSeconds(900)));
        given(refreshTokenService.issue(user)).willReturn(new IssuedRefreshToken("refresh-opaco", AGORA.plus(Duration.ofDays(7))));

        var response = authService.login(" A@Exemplo.com ", "senha-correta");

        assertThat(response.accessToken()).isEqualTo("access.jwt");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(900);
        assertThat(response.refreshToken()).isEqualTo("refresh-opaco");
        assertThat(response.refreshExpiresIn()).isEqualTo(Duration.ofDays(7).toSeconds());
    }

    @Test
    void deveZerarFalhasAnterioresAposLoginComSucesso() {
        user.registerFailedLogin(5, Duration.ofMinutes(15), AGORA);
        given(userRepository.findByEmail("a@exemplo.com")).willReturn(Optional.of(user));
        given(passwordEncoder.matches("senha-correta", user.getPasswordHash())).willReturn(true);
        given(accessTokenService.issue(user)).willReturn(new AccessToken("access.jwt", "jti-1", AGORA.plusSeconds(900)));
        given(refreshTokenService.issue(user)).willReturn(new IssuedRefreshToken("r", AGORA.plus(Duration.ofDays(7))));

        authService.login("a@exemplo.com", "senha-correta");

        assertThat(user.getFailedLoginAttempts()).isZero();
    }

    @Test
    void deveRejeitarSenhaIncorretaERegistrarFalha() {
        given(userRepository.findByEmail("a@exemplo.com")).willReturn(Optional.of(user));
        given(passwordEncoder.matches("errada", user.getPasswordHash())).willReturn(false);

        assertThatThrownBy(() -> authService.login("a@exemplo.com", "errada"))
                .isInstanceOf(InvalidCredentialsException.class);

        assertThat(user.getFailedLoginAttempts()).isEqualTo(1);
        verify(userRepository).save(user);
        verify(accessTokenService, never()).issue(any());
    }

    @Test
    void deveRejeitarEmailDesconhecidoComAMesmaMensagemEVerificarSenhaFicticia() {
        given(userRepository.findByEmail("ninguem@exemplo.com")).willReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login("ninguem@exemplo.com", "qualquer"))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("E-mail ou senha inválidos");

        // compara contra um hash fictício para não revelar, pelo tempo de resposta, que o e-mail não existe
        verify(passwordEncoder).matches(eq("qualquer"), any());
    }

    @Test
    void deveBloquearContaNaQuintaFalhaConsecutiva() {
        given(userRepository.findByEmail("a@exemplo.com")).willReturn(Optional.of(user));
        given(passwordEncoder.matches(eq("errada"), anyString())).willReturn(false);

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> authService.login("a@exemplo.com", "errada"))
                    .isInstanceOf(InvalidCredentialsException.class);
        }

        assertThat(user.isLocked(AGORA)).isTrue();
        assertThat(user.getLockedUntil()).isEqualTo(AGORA.plus(Duration.ofMinutes(15)));
    }

    @Test
    void deveRejeitarLoginDeContaBloqueadaMesmoComSenhaCorreta() {
        for (int i = 0; i < 5; i++) {
            user.registerFailedLogin(5, Duration.ofMinutes(15), AGORA);
        }
        given(userRepository.findByEmail("a@exemplo.com")).willReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login("a@exemplo.com", "senha-correta"))
                .isInstanceOf(AccountLockedException.class)
                .satisfies(e -> assertThat(((AccountLockedException) e).getBody().getProperties())
                        .containsEntry("lockedUntil", AGORA.plus(Duration.ofMinutes(15))));

        verify(passwordEncoder, never()).matches("senha-correta", user.getPasswordHash());
        verify(accessTokenService, never()).issue(any());
    }

    @Test
    void deveRenovarTokensComRefreshTokenRotacionado() {
        var novoRefresh = new IssuedRefreshToken("novo-refresh", AGORA.plus(Duration.ofDays(7)));
        given(refreshTokenService.rotate("refresh-atual")).willReturn(new RefreshTokenRotation(user, novoRefresh));
        given(accessTokenService.issue(user)).willReturn(new AccessToken("novo.access", "jti-2", AGORA.plusSeconds(900)));

        var response = authService.refresh("refresh-atual");

        assertThat(response.accessToken()).isEqualTo("novo.access");
        assertThat(response.refreshToken()).isEqualTo("novo-refresh");
        assertThat(response.expiresIn()).isEqualTo(900);
    }

    @Test
    void deveColocarAccessTokenNaBlacklistERevogarRefreshNoLogout() {
        var jwt = accessJwt(user);

        authService.logout(jwt, "refresh-atual");

        verify(tokenBlacklist).revoke("jti-1", AGORA.plusSeconds(900));
        verify(refreshTokenService).revoke("refresh-atual", user.getId());
    }

    @Test
    void deveFazerLogoutSemRefreshToken() {
        authService.logout(accessJwt(user), null);

        verify(tokenBlacklist).revoke("jti-1", AGORA.plusSeconds(900));
        verify(refreshTokenService, never()).revoke(any(), any());
    }

    private static Jwt accessJwt(User user) {
        return Jwt.withTokenValue("access.jwt").header("alg", "RS256").subject(user.getId().toString())
                .jti("jti-1").issuedAt(AGORA).expiresAt(AGORA.plusSeconds(900)).build();
    }
}
