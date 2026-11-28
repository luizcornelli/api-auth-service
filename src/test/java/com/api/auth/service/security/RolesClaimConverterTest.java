package com.api.auth.service.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class RolesClaimConverterTest {

    private final SecurityConfig config = new SecurityConfig();

    @Test
    void deveConverterClaimRolesEmAuthoritiesComPrefixoRole() {
        var jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject("user-id")
                .claim("roles", List.of("USER", "ADMIN")).build();

        var authentication = config.jwtAuthenticationConverter().convert(jwt);

        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .filteredOn(authority -> authority.startsWith("ROLE_"))
                .containsExactlyInAnyOrder("ROLE_USER", "ROLE_ADMIN");
        assertThat(authentication.getName()).isEqualTo("user-id");
    }

    @Test
    void deveRetornarSemRolesQuandoNaoHaClaimRoles() {
        var jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject("user-id").build();

        // o Spring Security 7 sempre adiciona a authority de fator FACTOR_BEARER
        assertThat(config.jwtAuthenticationConverter().convert(jwt).getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .noneMatch(authority -> authority.startsWith("ROLE_"));
    }

    @Test
    void deveUsarBcryptComoEncoderPadrao() {
        var encoder = config.passwordEncoder();

        var hash = encoder.encode("senha-forte");

        assertThat(hash).startsWith("{bcrypt}");
        assertThat(encoder.matches("senha-forte", hash)).isTrue();
    }
}
