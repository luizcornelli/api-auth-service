package com.api.auth.service.user;

import com.api.auth.service.common.ApiException;
import java.util.UUID;
import org.springframework.http.HttpStatus;

public class UserNotFoundException extends ApiException {

    public UserNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "user-not-found", "Usuário não encontrado",
                "Usuário " + id + " não encontrado");
    }
}
