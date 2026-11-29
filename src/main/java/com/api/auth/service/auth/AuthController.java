package com.api.auth.service.auth;

import com.api.auth.service.ratelimit.LoginRateLimiter;
import com.api.auth.service.user.UserResponse;
import com.api.auth.service.user.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ciclo de vida da sessão: cadastro, login, renovação e logout.
 *
 * <p>Só {@code /logout} exige access token. Os demais são públicos e respondem erros no formato
 * ProblemDetail (RFC 9457).
 */
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;
    private final UserService userService;
    private final LoginRateLimiter rateLimiter;

    public AuthController(AuthService authService, UserService userService, LoginRateLimiter rateLimiter) {
        this.authService = authService;
        this.userService = userService;
        this.rateLimiter = rateLimiter;
    }

    /**
     * Cria uma conta com a role {@code USER}. O e-mail é normalizado (minúsculas, sem espaços).
     *
     * <p>201 com o usuário criado; 409 se o e-mail já existe; 400 se e-mail ou senha forem
     * inválidos (senha de 8 a 72 caracteres).
     */
    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        var user = userService.register(request.email(), request.password());
        return ResponseEntity.created(URI.create("/users/" + user.id())).body(user);
    }

    /**
     * Autentica por e-mail e senha e devolve um access token JWT (15 min) e um refresh token
     * opaco (7 dias).
     *
     * <p>Ordem das verificações: rate limit por IP e por e-mail (429), conta bloqueada (423) e
     * senha (401). Cinco senhas erradas seguidas bloqueiam a conta por 15 minutos.
     */
    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        // getRemoteAddr só considera X-Forwarded-For se server.forward-headers-strategy estiver configurado
        rateLimiter.check(httpRequest.getRemoteAddr(), request.email());
        return authService.login(request.email(), request.password());
    }

    /**
     * Troca um refresh token válido por um novo par de tokens (rotação). O refresh usado deixa de
     * valer.
     *
     * <p>401 se o token for desconhecido, expirado ou revogado. Reapresentar um refresh já usado
     * indica possível roubo e revoga toda a família de tokens daquela sessão.
     */
    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request.refreshToken());
    }

    /**
     * Encerra a sessão: coloca o access token atual na blacklist (Valkey) até ele expirar e, se o
     * corpo trouxer o refresh token, revoga a família dele. Responde 204.
     *
     * <p>Outras APIs que validam o token só pelo JWKS não enxergam a blacklist e continuam
     * aceitando o access token até ele expirar.
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal Jwt jwt,
            @RequestBody(required = false) LogoutRequest request) {
        authService.logout(jwt, request == null ? null : request.refreshToken());
        return ResponseEntity.noContent().build();
    }
}
