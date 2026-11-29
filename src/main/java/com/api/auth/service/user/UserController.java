package com.api.auth.service.user;

import com.api.auth.service.common.OpenApiConfig;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Dados do próprio usuário autenticado. Exige access token. */
@RestController
@RequestMapping("/users")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /**
     * Retorna o usuário dono do access token (identificado pelo claim {@code sub}): id, e-mail,
     * roles e data de criação. 401 sem token ou com token inválido, expirado ou revogado.
     */
    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return userService.findById(UUID.fromString(jwt.getSubject()));
    }
}
