package com.api.auth.service.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Test
    void deveCriarAdminQuandoConfiguradoENaoExistente() throws Exception {
        given(userRepository.existsByEmail("admin@exemplo.com")).willReturn(false);
        given(passwordEncoder.encode("senha-admin")).willReturn("{bcrypt}admin");

        bootstrap("Admin@Exemplo.com", "senha-admin").run(new DefaultApplicationArguments());

        var captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getEmail()).isEqualTo("admin@exemplo.com");
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("{bcrypt}admin");
        assertThat(captor.getValue().getRoles()).containsExactlyInAnyOrder(Role.ADMIN, Role.USER);
    }

    @Test
    void deveIgnorarQuandoAdminJaExiste() throws Exception {
        given(userRepository.existsByEmail("admin@exemplo.com")).willReturn(true);

        bootstrap("admin@exemplo.com", "senha-admin").run(new DefaultApplicationArguments());

        verify(userRepository, never()).save(any());
    }

    @Test
    void deveIgnorarQuandoCredenciaisNaoConfiguradas() throws Exception {
        bootstrap("", "").run(new DefaultApplicationArguments());

        verifyNoInteractions(userRepository, passwordEncoder);
    }

    private AdminBootstrap bootstrap(String email, String password) {
        return new AdminBootstrap(new AdminProperties(email, password), userRepository, passwordEncoder);
    }
}
