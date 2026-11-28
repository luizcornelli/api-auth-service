package com.api.auth.service.token;

import java.time.Instant;

/** Valor bruto do refresh token (entregue ao cliente uma única vez) e sua expiração. */
public record IssuedRefreshToken(String value, Instant expiresAt) {
}
