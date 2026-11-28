package com.api.auth.service.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;

@ExtendWith(MockitoExtension.class)
class UserControllerTest {

    @Mock
    private UserService userService;

    @Test
    void deveRetornarOUsuarioAutenticadoAPartirDoSubjectDoToken() {
        var id = UUID.randomUUID();
        var user = new UserResponse(id, "a@exemplo.com", Set.of(Role.USER), Instant.now());
        given(userService.findById(id)).willReturn(user);
        var jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject(id.toString()).build();

        assertThat(new UserController(userService).me(jwt)).isEqualTo(user);
    }
}
