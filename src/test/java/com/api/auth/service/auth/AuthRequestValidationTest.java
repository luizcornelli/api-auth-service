package com.api.auth.service.auth;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AuthRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUp() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void deveAceitarCadastroValido() {
        assertThat(validator.validate(new RegisterRequest("a@exemplo.com", "senha-forte"))).isEmpty();
    }

    @Test
    void deveRejeitarCadastroComEmailInvalido() {
        assertThat(validator.validate(new RegisterRequest("invalido", "senha-forte")))
                .extracting(v -> v.getPropertyPath().toString()).containsExactly("email");
    }

    @Test
    void deveRejeitarCadastroComSenhaCurta() {
        assertThat(validator.validate(new RegisterRequest("a@exemplo.com", "curta")))
                .extracting(v -> v.getPropertyPath().toString()).containsExactly("password");
    }

    @Test
    void deveRejeitarCadastroComSenhaMaiorQue72Bytes() {
        // BCrypt ignora tudo além de 72 bytes
        assertThat(validator.validate(new RegisterRequest("a@exemplo.com", "x".repeat(73))))
                .extracting(v -> v.getPropertyPath().toString()).containsExactly("password");
    }

    @Test
    void deveRejeitarLoginSemCampos() {
        assertThat(validator.validate(new LoginRequest("", "")))
                .extracting(v -> v.getPropertyPath().toString()).containsExactlyInAnyOrder("email", "password");
    }
}
