package com.api.auth.service.token;

import static org.assertj.core.api.Assertions.assertThat;

import com.api.auth.service.support.TestJwtProperties;
import com.api.auth.service.support.TestKeys;
import com.api.auth.service.support.TestUsers;
import com.api.auth.service.user.Role;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

class AccessTokenServiceTest {

    private static final Instant AGORA = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);

    private AccessTokenService service;
    private NimbusJwtDecoder decoder;

    @BeforeEach
    void setUp() {
        var keys = new RsaKeys(TestKeys.rsa(), "test-key");
        service = new AccessTokenService(keys.jwtEncoder(), TestJwtProperties.padrao(), Clock.fixed(AGORA, ZoneOffset.UTC));
        decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) TestKeys.rsa().getPublic()).build();
    }

    @Test
    void deveEmitirJwtAssinadoComRs256EClaimsDoUsuario() {
        var user = TestUsers.user("a@exemplo.com", Role.USER, Role.ADMIN);

        var token = service.issue(user);
        var jwt = decoder.decode(token.value());

        assertThat(jwt.getHeaders()).containsEntry("alg", "RS256").containsEntry("kid", "test-key");
        assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("http://auth.test");
        assertThat(jwt.getClaimAsString("email")).isEqualTo("a@exemplo.com");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactlyInAnyOrder("USER", "ADMIN");
    }

    @Test
    void deveExpirarEmQuinzeMinutos() {
        var token = service.issue(TestUsers.user("a@exemplo.com", Role.USER));
        var jwt = decoder.decode(token.value());

        assertThat(jwt.getIssuedAt()).isEqualTo(AGORA);
        assertThat(jwt.getExpiresAt()).isEqualTo(AGORA.plusSeconds(15 * 60));
        assertThat(token.expiresAt()).isEqualTo(jwt.getExpiresAt());
    }

    @Test
    void deveGerarJtiUnicoPorToken() {
        var user = TestUsers.user("a@exemplo.com", Role.USER);

        var primeiro = service.issue(user);
        var segundo = service.issue(user);

        assertThat(decoder.decode(primeiro.value()).getId()).isEqualTo(primeiro.id()).isNotBlank();
        assertThat(primeiro.id()).isNotEqualTo(segundo.id());
    }
}
