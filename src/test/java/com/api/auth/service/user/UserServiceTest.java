package com.api.auth.service.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.api.auth.service.support.TestUsers;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository, passwordEncoder);
    }

    @Test
    void deveCadastrarUsuarioComRoleUserESenhaCriptografada() {
        given(userRepository.existsByEmail("novo@exemplo.com")).willReturn(false);
        given(passwordEncoder.encode("senha-forte")).willReturn("{bcrypt}xyz");
        given(userRepository.save(any(User.class))).willAnswer(inv -> inv.getArgument(0));

        var response = userService.register("Novo@Exemplo.com", "senha-forte");

        var captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        var salvo = captor.getValue();
        assertThat(salvo.getEmail()).isEqualTo("novo@exemplo.com");
        assertThat(salvo.getPasswordHash()).isEqualTo("{bcrypt}xyz");
        assertThat(salvo.getRoles()).containsExactly(Role.USER);
        assertThat(response.email()).isEqualTo("novo@exemplo.com");
        assertThat(response.roles()).containsExactly(Role.USER);
    }

    @Test
    void deveRejeitarCadastroComEmailJaExistente() {
        given(userRepository.existsByEmail("existe@exemplo.com")).willReturn(true);

        assertThatThrownBy(() -> userService.register("EXISTE@exemplo.com", "senha-forte"))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void deveBuscarUsuarioPorId() {
        var user = TestUsers.user("a@exemplo.com", Role.USER);
        given(userRepository.findById(user.getId())).willReturn(Optional.of(user));

        var response = userService.findById(user.getId());

        assertThat(response.id()).isEqualTo(user.getId());
        assertThat(response.email()).isEqualTo("a@exemplo.com");
    }

    @Test
    void deveLancarExcecaoQuandoUsuarioNaoExiste() {
        var id = UUID.randomUUID();
        given(userRepository.findById(id)).willReturn(Optional.empty());

        assertThatThrownBy(() -> userService.findById(id)).isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void deveListarUsuariosPaginados() {
        var pageable = PageRequest.of(0, 20);
        var user = TestUsers.user("a@exemplo.com", Role.USER);
        given(userRepository.findAll(pageable)).willReturn(new PageImpl<>(List.of(user), pageable, 1));

        var page = userService.list(pageable);

        assertThat(page.getContent()).extracting(UserResponse::email).containsExactly("a@exemplo.com");
    }

    @Test
    void deveAtualizarRolesDoUsuario() {
        var user = TestUsers.user("a@exemplo.com", Role.USER);
        given(userRepository.findById(user.getId())).willReturn(Optional.of(user));

        var response = userService.updateRoles(user.getId(), Set.of(Role.ADMIN));

        assertThat(response.roles()).containsExactly(Role.ADMIN);
        assertThat(user.getRoles()).containsExactly(Role.ADMIN);
    }

    @Test
    void deveLancarExcecaoAoAtualizarRolesDeUsuarioInexistente() {
        var id = UUID.randomUUID();
        given(userRepository.findById(id)).willReturn(Optional.empty());

        assertThatThrownBy(() -> userService.updateRoles(id, Set.of(Role.ADMIN)))
                .isInstanceOf(UserNotFoundException.class);
    }
}
