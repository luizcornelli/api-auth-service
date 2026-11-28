package com.api.auth.service.auth;

import com.api.auth.service.common.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidCredentialsException extends ApiException {

    public InvalidCredentialsException() {
        super(HttpStatus.UNAUTHORIZED, "invalid-credentials", "Credenciais inválidas", "E-mail ou senha inválidos");
    }
}
