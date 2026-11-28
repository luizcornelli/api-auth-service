package com.api.auth.service.auth;

/** Corpo opcional do logout: o refresh token a ser revogado junto com o access token. */
public record LogoutRequest(String refreshToken) {
}
