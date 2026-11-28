package com.api.auth.service.security;

import com.api.auth.service.token.RsaKeys;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Publica a chave pública para que outros serviços validem os JWTs sem segredo compartilhado. */
@RestController
public class JwksController {

    private final RsaKeys rsaKeys;

    public JwksController(RsaKeys rsaKeys) {
        this.rsaKeys = rsaKeys;
    }

    @GetMapping("/.well-known/jwks.json")
    public Map<String, Object> jwks() {
        return rsaKeys.publicJwkSet().toJSONObject();
    }
}
