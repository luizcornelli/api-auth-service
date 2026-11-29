package com.api.auth.service.security;

import com.api.auth.service.token.RsaKeys;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Publica a chave pública (JWK Set) para que outras APIs validem os JWTs deste serviço sem segredo
 * compartilhado. Endpoint público, no caminho padrão usado por provedores OAuth2/OIDC.
 */
@Tag(name = "Chaves", description = "Chave pública para validar os JWTs emitidos por este serviço")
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
    @Operation(summary = "Obter chaves públicas (JWKS)",
            description = "JWK Set com as chaves RSA públicas. Outras APIs fazem cache e escolhem a chave pelo kid do token.")
    @ApiResponse(responseCode = "200", description = "JWK Set")
    @GetMapping("/.well-known/jwks.json")
    public Map<String, Object> jwks() {
        return rsaKeys.publicJwkSet().toJSONObject();
    }
}
