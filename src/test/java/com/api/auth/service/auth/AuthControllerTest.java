package com.api.auth.service.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.api.auth.service.ratelimit.LoginRateLimiter;
import com.api.auth.service.ratelimit.RateLimitExceededException;
import com.api.auth.service.user.Role;
import com.api.auth.service.user.UserResponse;
import com.api.auth.service.user.UserService;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.jwt.Jwt;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthService authService;

    @Mock
    private UserService userService;

    @Mock
    private LoginRateLimiter rateLimiter;

    private AuthController controller;

    @BeforeEach
    void setUp() {
        controller = new AuthController(authService, userService, rateLimiter);
    }

    @Test
    void deveCadastrarUsuarioERetornar201ComLocation() {
        var id = UUID.randomUUID();
        var user = new UserResponse(id, "a@exemplo.com", Set.of(Role.USER), Instant.now());
        given(userService.register("a@exemplo.com", "senha-forte")).willReturn(user);

        var response = controller.register(new RegisterRequest("a@exemplo.com", "senha-forte"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getHeaders().getLocation()).hasToString("/users/" + id);
        assertThat(response.getBody()).isEqualTo(user);
    }

    @Test
    void deveAutenticarERetornarTokens() {
        var tokens = new TokenResponse("access", "Bearer", 900, "refresh", 604800);
        given(authService.login("a@exemplo.com", "senha-forte")).willReturn(tokens);

        var response = controller.login(new LoginRequest("a@exemplo.com", "senha-forte"), requisicaoDoIp("10.0.0.1"));

        assertThat(response).isEqualTo(tokens);
        verify(rateLimiter).check("10.0.0.1", "a@exemplo.com");
    }

    @Test
    void deveAplicarRateLimitAntesDeAutenticar() {
        willThrow(new RateLimitExceededException(30)).given(rateLimiter).check("10.0.0.1", "a@exemplo.com");

        assertThatThrownBy(() -> controller.login(new LoginRequest("a@exemplo.com", "x"), requisicaoDoIp("10.0.0.1")))
                .isInstanceOf(RateLimitExceededException.class);

        verify(authService, never()).login(any(), any());
    }

    private static MockHttpServletRequest requisicaoDoIp(String ip) {
        var request = new MockHttpServletRequest();
        request.setRemoteAddr(ip);
        return request;
    }

    @Test
    void deveRenovarTokens() {
        var tokens = new TokenResponse("access", "Bearer", 900, "novo-refresh", 604800);
        given(authService.refresh("refresh-atual")).willReturn(tokens);

        assertThat(controller.refresh(new RefreshRequest("refresh-atual"))).isEqualTo(tokens);
    }

    @Test
    void deveFazerLogoutERetornar204() {
        var jwt = Jwt.withTokenValue("access").header("alg", "RS256").subject("u").jti("jti").build();

        var response = controller.logout(jwt, new LogoutRequest("refresh"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(authService).logout(jwt, "refresh");
    }

    @Test
    void deveFazerLogoutSemCorpo() {
        var jwt = Jwt.withTokenValue("access").header("alg", "RS256").subject("u").jti("jti").build();

        controller.logout(jwt, null);

        verify(authService).logout(jwt, null);
    }
}
