package com.api.auth.service.user;

import com.api.auth.service.common.OpenApiConfig;
import com.api.auth.service.common.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Administração", description = "Gestão de usuários e roles. Exige a role ADMIN")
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
    @Operation(summary = "Listar usuários",
            description = "Lista paginada, dos mais recentes para os mais antigos. Parâmetros page, size (padrão 20) e sort.")
    @ApiResponse(responseCode = "200", description = "Página de usuários")
    @ApiResponse(responseCode = "401", description = "Não autenticado")
    @ApiResponse(responseCode = "403", description = "Sem a role ADMIN")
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
    @Operation(summary = "Substituir roles",
            description = "Troca todas as roles do usuário pelas informadas. Tokens já emitidos mantêm "
                    + "as roles antigas até expirar ou ser renovados.")
    @ApiResponse(responseCode = "200", description = "Roles atualizadas")
    @ApiResponse(responseCode = "400", description = "Lista de roles vazia ou inválida")
    @ApiResponse(responseCode = "401", description = "Não autenticado")
    @ApiResponse(responseCode = "403", description = "Sem a role ADMIN")
    @ApiResponse(responseCode = "404", description = "Usuário não encontrado")
    @PutMapping("/{id}/roles")
    public UserResponse updateRoles(@PathVariable UUID id, @Valid @RequestBody UpdateRolesRequest request) {
        return userService.updateRoles(id, request.roles());
    }
}
