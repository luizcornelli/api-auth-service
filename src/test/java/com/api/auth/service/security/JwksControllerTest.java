package com.api.auth.service.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.api.auth.service.support.TestKeys;
import com.api.auth.service.token.RsaKeys;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JwksControllerTest {

    @Test
    @SuppressWarnings("unchecked")
    void devePublicarApenasAChavePublica() {
        var controller = new JwksController(new RsaKeys(TestKeys.rsa(), "test-key"));

        var jwks = controller.jwks();

        var keys = (List<Map<String, Object>>) jwks.get("keys");
        assertThat(keys).hasSize(1);
        assertThat(keys.getFirst())
                .containsEntry("kid", "test-key")
                .containsEntry("kty", "RSA")
                .containsEntry("alg", "RS256")
                .containsKeys("n", "e")
                .doesNotContainKeys("d", "p", "q");
    }
}
