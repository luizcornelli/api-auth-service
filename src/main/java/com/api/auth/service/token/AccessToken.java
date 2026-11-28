package com.api.auth.service.token;

import java.time.Instant;

/** Access token emitido: valor serializado, jti e expiração. */
public record AccessToken(String value, String id, Instant expiresAt) {
}
