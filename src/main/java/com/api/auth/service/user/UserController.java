package com.api.auth.service.user;

import com.api.auth.service.common.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Dados do próprio usuário autenticado. Exige access token. */
@Tag(name = "Usuário", description = "Dados do usuário autenticado")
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
    @Operation(summary = "Consultar meu usuário",
            description = "Retorna id, e-mail, roles e data de criação do dono do access token.")
    @ApiResponse(responseCode = "200", description = "Usuário autenticado")
    @ApiResponse(responseCode = "401", description = "Access token ausente, inválido, expirado ou revogado")
    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return userService.findById(UUID.fromString(jwt.getSubject()));
    }
}
