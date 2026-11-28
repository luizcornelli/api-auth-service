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

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        var user = userService.register(request.email(), request.password());
        return ResponseEntity.created(URI.create("/users/" + user.id())).body(user);
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        // getRemoteAddr só considera X-Forwarded-For se server.forward-headers-strategy estiver configurado
        rateLimiter.check(httpRequest.getRemoteAddr(), request.email());
        return authService.login(request.email(), request.password());
    }

    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request.refreshToken());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal Jwt jwt,
            @RequestBody(required = false) LogoutRequest request) {
        authService.logout(jwt, request == null ? null : request.refreshToken());
        return ResponseEntity.noContent().build();
    }
}
