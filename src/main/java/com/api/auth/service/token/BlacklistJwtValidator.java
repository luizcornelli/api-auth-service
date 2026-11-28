package com.api.auth.service.token;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/** Rejeita access tokens cujo jti foi colocado na blacklist (logout). */
public class BlacklistJwtValidator implements OAuth2TokenValidator<Jwt> {

    private final TokenBlacklist blacklist;

    public BlacklistJwtValidator(TokenBlacklist blacklist) {
        this.blacklist = blacklist;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        var jti = jwt.getId();
        if (jti == null || jti.isBlank()) {
            return failure("Token sem jti");
        }
        if (blacklist.isRevoked(jti)) {
            return failure("Token revogado");
        }
        return OAuth2TokenValidatorResult.success();
    }

    private static OAuth2TokenValidatorResult failure(String description) {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN, description, null));
    }
}
