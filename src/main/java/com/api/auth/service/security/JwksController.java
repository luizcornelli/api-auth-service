package com.api.auth.service.security;

import com.api.auth.service.token.RsaKeys;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Publica a chave pública (JWK Set) para que outras APIs validem os JWTs deste serviço sem segredo
 * compartilhado. Endpoint público, no caminho padrão usado por provedores OAuth2/OIDC.
 */
@RestController
public class JwksController {

    private final RsaKeys rsaKeys;

    public JwksController(RsaKeys rsaKeys) {
        this.rsaKeys = rsaKeys;
    }

    /**
     * Retorna as chaves públicas RSA ({@code kty}, {@code kid}, {@code n}, {@code e}). Nunca expõe
     * a parte privada. Os clientes devem fazer cache e escolher a chave pelo {@code kid} do token.
     */
    @GetMapping("/.well-known/jwks.json")
    public Map<String, Object> jwks() {
        return rsaKeys.publicJwkSet().toJSONObject();
    }
}
