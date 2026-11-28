package com.api.auth.service.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;

class UserTest {

    private static final Instant AGORA = Instant.parse("2026-01-01T10:00:00Z");
    private static final Duration BLOQUEIO = Duration.ofMinutes(15);

    @Test
    void deveNormalizarEmailParaMinusculoESemEspacos() {
        var user = new User("  Fulano@Exemplo.COM ", "hash", Set.of(Role.USER));

        assertThat(user.getEmail()).isEqualTo("fulano@exemplo.com");
    }

    @Test
    void deveExigirPeloMenosUmaRole() {
        assertThatThrownBy(() -> new User("a@b.com", "hash", Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deveIniciarDesbloqueadoESemFalhas() {
        var user = novoUsuario();

        assertThat(user.getFailedLoginAttempts()).isZero();
        assertThat(user.isLocked(AGORA)).isFalse();
    }

    @Test
    void deveContarFalhasSemBloquearAntesDoLimite() {
        var user = novoUsuario();

        for (int i = 0; i < 4; i++) {
            user.registerFailedLogin(5, BLOQUEIO, AGORA);
        }

        assertThat(user.getFailedLoginAttempts()).isEqualTo(4);
        assertThat(user.isLocked(AGORA)).isFalse();
    }

    @Test
    void deveBloquearAoAtingirOLimiteDeFalhas() {
        var user = novoUsuario();

        for (int i = 0; i < 5; i++) {
            user.registerFailedLogin(5, BLOQUEIO, AGORA);
        }

        assertThat(user.isLocked(AGORA)).isTrue();
        assertThat(user.getLockedUntil()).isEqualTo(AGORA.plus(BLOQUEIO));
    }

    @Test
    void deveDesbloquearAposOPeriodoDeBloqueio() {
        var user = novoUsuario();
        for (int i = 0; i < 5; i++) {
            user.registerFailedLogin(5, BLOQUEIO, AGORA);
        }

        assertThat(user.isLocked(AGORA.plus(BLOQUEIO))).isFalse();
    }

    @Test
    void deveZerarContagemDeFalhasNovamenteAposOBloqueioExpirar() {
        var user = novoUsuario();
        for (int i = 0; i < 5; i++) {
            user.registerFailedLogin(5, BLOQUEIO, AGORA);
        }

        user.registerFailedLogin(5, BLOQUEIO, AGORA.plus(BLOQUEIO).plusSeconds(1));

        assertThat(user.getFailedLoginAttempts()).isEqualTo(1);
        assertThat(user.isLocked(AGORA.plus(BLOQUEIO).plusSeconds(1))).isFalse();
    }

    @Test
    void deveLimparFalhasEBloqueioAposLoginComSucesso() {
        var user = novoUsuario();
        for (int i = 0; i < 5; i++) {
            user.registerFailedLogin(5, BLOQUEIO, AGORA);
        }

        user.registerSuccessfulLogin();

        assertThat(user.getFailedLoginAttempts()).isZero();
        assertThat(user.getLockedUntil()).isNull();
    }

    @Test
    void deveSubstituirAsRoles() {
        var user = novoUsuario();

        user.replaceRoles(Set.of(Role.ADMIN, Role.USER));

        assertThat(user.getRoles()).containsExactlyInAnyOrder(Role.ADMIN, Role.USER);
    }

    @Test
    void deveRejeitarSubstituicaoPorRolesVazias() {
        var user = novoUsuario();

        assertThatThrownBy(() -> user.replaceRoles(Set.of())).isInstanceOf(IllegalArgumentException.class);
    }

    private static User novoUsuario() {
        return new User("user@exemplo.com", "hash", Set.of(Role.USER));
    }
}
