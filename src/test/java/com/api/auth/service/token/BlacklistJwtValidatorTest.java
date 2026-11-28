package com.api.auth.service.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;

@ExtendWith(MockitoExtension.class)
class BlacklistJwtValidatorTest {

    @Mock
    private TokenBlacklist blacklist;

    private BlacklistJwtValidator validator;

    @BeforeEach
    void setUp() {
        validator = new BlacklistJwtValidator(blacklist);
    }

    @Test
    void deveAceitarTokenForaDaBlacklist() {
        given(blacklist.isRevoked("jti-1")).willReturn(false);

        assertThat(validator.validate(jwt("jti-1")).hasErrors()).isFalse();
    }

    @Test
    void deveRejeitarTokenNaBlacklist() {
        given(blacklist.isRevoked("jti-1")).willReturn(true);

        var result = validator.validate(jwt("jti-1"));

        assertThat(result.hasErrors()).isTrue();
        assertThat(result.getErrors()).extracting("errorCode").containsExactly("invalid_token");
    }

    @Test
    void deveRejeitarTokenSemJti() {
        assertThat(validator.validate(jwt(null)).hasErrors()).isTrue();
    }

    private static Jwt jwt(String jti) {
        var builder = Jwt.withTokenValue("token").header("alg", "RS256").subject("user")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60));
        if (jti != null) {
            builder.jti(jti);
        }
        return builder.build();
    }
}
