package com.api.auth.service.token;

import com.api.auth.service.common.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidRefreshTokenException extends ApiException {

    public InvalidRefreshTokenException() {
        super(HttpStatus.UNAUTHORIZED, "invalid-refresh-token", "Refresh token inválido",
                "Refresh token inválido, expirado ou revogado");
    }
}
