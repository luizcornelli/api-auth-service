package com.api.auth.service.user;

import com.api.auth.service.common.ApiException;
import org.springframework.http.HttpStatus;

public class EmailAlreadyRegisteredException extends ApiException {

    public EmailAlreadyRegisteredException() {
        super(HttpStatus.CONFLICT, "email-already-registered", "E-mail já cadastrado",
                "Já existe uma conta com este e-mail");
    }
}
