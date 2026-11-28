package com.api.auth.service.token;

import java.io.IOException;
import java.io.InputStream;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

@Configuration(proxyBeanMethods = false)
class JwtConfig {

    private static final Logger log = LoggerFactory.getLogger(JwtConfig.class);

    @Bean
    RsaKeys rsaKeys(JwtProperties properties) throws IOException {
        return new RsaKeys(loadOrGenerate(properties), properties.keyId());
    }

    @Bean
    JwtEncoder jwtEncoder(RsaKeys rsaKeys) {
        return rsaKeys.jwtEncoder();
    }

    /** Valida assinatura, expiração, emissor e a blacklist do Redis. */
    @Bean
    JwtDecoder jwtDecoder(RsaKeys rsaKeys, JwtProperties properties, TokenBlacklist blacklist) {
        var decoder = NimbusJwtDecoder.withPublicKey(rsaKeys.publicKey()).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.issuer()),
                new BlacklistJwtValidator(blacklist)));
        return decoder;
    }

    private static KeyPair loadOrGenerate(JwtProperties properties) throws IOException {
        if (isPresent(properties.privateKeyLocation()) && isPresent(properties.publicKeyLocation())) {
            try (InputStream priv = properties.privateKeyLocation().getInputStream();
                    InputStream pub = properties.publicKeyLocation().getInputStream()) {
                return new KeyPair(RsaKeyConverters.x509().convert(pub), RsaKeyConverters.pkcs8().convert(priv));
            }
        }
        log.warn("Chaves RSA não configuradas (app.jwt.*-key-location); gerando par efêmero. "
                + "Tokens serão invalidados a cada restart. Não use em produção.");
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean isPresent(Resource resource) {
        return resource != null && resource.exists();
    }
}
