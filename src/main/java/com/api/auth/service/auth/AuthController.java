package com.api.auth.service.auth;

import com.api.auth.service.common.OpenApiConfig;
import com.api.auth.service.ratelimit.LoginRateLimiter;
import com.api.auth.service.user.UserResponse;
import com.api.auth.service.user.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Autenticação", description = "Cadastro, login, renovação de tokens e logout")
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
    @Operation(summary = "Cadastrar usuário",
            description = "Cria uma conta com a role USER. O e-mail é normalizado para minúsculas.")
    @ApiResponse(responseCode = "201", description = "Usuário criado")
    @ApiResponse(responseCode = "400", description = "E-mail inválido ou senha fora de 8 a 72 caracteres")
    @ApiResponse(responseCode = "409", description = "E-mail já cadastrado")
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
    @Operation(summary = "Fazer login",
            description = "Autentica por e-mail e senha e devolve um access token JWT (15 min) e um "
                    + "refresh token opaco (7 dias). Cinco senhas erradas seguidas bloqueiam a conta por 15 min.")
    @ApiResponse(responseCode = "200", description = "Tokens emitidos")
    @ApiResponse(responseCode = "400", description = "E-mail ou senha em branco")
    @ApiResponse(responseCode = "401", description = "E-mail ou senha inválidos")
    @ApiResponse(responseCode = "423", description = "Conta bloqueada temporariamente")
    @ApiResponse(responseCode = "429", description = "Limite de tentativas por IP ou por e-mail excedido (ver Retry-After)")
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
    @Operation(summary = "Renovar tokens",
            description = "Troca um refresh token válido por um novo par (rotação). Reapresentar um "
                    + "refresh já usado revoga toda a família de tokens da sessão.")
    @ApiResponse(responseCode = "200", description = "Novo par de tokens")
    @ApiResponse(responseCode = "400", description = "Refresh token em branco")
    @ApiResponse(responseCode = "401", description = "Refresh token desconhecido, expirado, revogado ou reutilizado")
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
    @Operation(summary = "Fazer logout",
            description = "Coloca o access token atual na blacklist até ele expirar e, se informado, "
                    + "revoga a família do refresh token.")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    @ApiResponse(responseCode = "204", description = "Sessão encerrada")
    @ApiResponse(responseCode = "401", description = "Access token ausente, inválido, expirado ou revogado")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal Jwt jwt,
            @RequestBody(required = false) LogoutRequest request) {
        authService.logout(jwt, request == null ? null : request.refreshToken());
        return ResponseEntity.noContent().build();
    }
}
