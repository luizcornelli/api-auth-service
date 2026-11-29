package com.api.auth.service.user;

import com.api.auth.service.common.OpenApiConfig;
import com.api.auth.service.common.PageResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Administração de usuários. Todos os endpoints exigem a role {@code ADMIN} (403 caso contrário).
 */
@RestController
@RequestMapping("/admin/users")
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class AdminUserController {

    private final UserService userService;

    public AdminUserController(UserService userService) {
        this.userService = userService;
    }

    /**
     * Lista os usuários paginados, dos mais recentes para os mais antigos. Aceita {@code page},
     * {@code size} (padrão 20) e {@code sort}.
     */
    @GetMapping
    public PageResponse<UserResponse> list(@PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.from(userService.list(pageable));
    }

    /**
     * Substitui todas as roles do usuário pelas informadas (não acrescenta). Pelo menos uma role é
     * obrigatória.
     *
     * <p>A mudança só aparece nos tokens emitidos depois dela: um access token já emitido mantém
     * as roles antigas até expirar ou ser renovado. 404 se o usuário não existir.
     */
    @PutMapping("/{id}/roles")
    public UserResponse updateRoles(@PathVariable UUID id, @Valid @RequestBody UpdateRolesRequest request) {
        return userService.updateRoles(id, request.roles());
    }
}
