package com.api.auth.service.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@ExtendWith(MockitoExtension.class)
class AdminUserControllerTest {

    @Mock
    private UserService userService;

    private AdminUserController controller;

    @BeforeEach
    void setUp() {
        controller = new AdminUserController(userService);
    }

    @Test
    void deveExigirRoleAdminEmTodoOController() {
        var preAuthorize = AdminUserController.class.getAnnotation(PreAuthorize.class);

        assertThat(preAuthorize).isNotNull();
        assertThat(preAuthorize.value()).isEqualTo("hasRole('ADMIN')");
    }

    @Test
    void deveListarUsuarios() {
        var pageable = PageRequest.of(0, 20);
        var user = new UserResponse(UUID.randomUUID(), "a@exemplo.com", Set.of(Role.USER), Instant.now());
        given(userService.list(pageable)).willReturn(new PageImpl<>(List.of(user), pageable, 1));

        var page = controller.list(pageable);

        assertThat(page.content()).containsExactly(user);
        assertThat(page.page().totalElements()).isEqualTo(1);
    }

    @Test
    void deveAtualizarRoles() {
        var id = UUID.randomUUID();
        var user = new UserResponse(id, "a@exemplo.com", Set.of(Role.ADMIN), Instant.now());
        given(userService.updateRoles(id, Set.of(Role.ADMIN))).willReturn(user);

        assertThat(controller.updateRoles(id, new UpdateRolesRequest(Set.of(Role.ADMIN)))).isEqualTo(user);
    }

    @Test
    void deveMapearAtualizacaoDeRolesEmAdminUsersIdRoles() throws Exception {
        var metodo = AdminUserController.class.getMethod("updateRoles", UUID.class, UpdateRolesRequest.class);

        assertThat(AdminUserController.class.getAnnotation(RequestMapping.class).value()).containsExactly("/admin/users");
        assertThat(metodo.getAnnotation(PutMapping.class).value()).containsExactly("/{id}/roles");
    }
}
