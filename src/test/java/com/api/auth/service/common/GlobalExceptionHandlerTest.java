package com.api.auth.service.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.context.request.WebRequest;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ProblemDetail;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.ServletWebRequest;

class GlobalExceptionHandlerTest {

    /** Expõe o método protegido herdado de ResponseEntityExceptionHandler para o teste. */
    private static final class TestableHandler extends GlobalExceptionHandler {
        ResponseEntity<Object> validation(MethodArgumentNotValidException e, WebRequest request) {
            return handleMethodArgumentNotValid(e, new HttpHeaders(), HttpStatus.BAD_REQUEST, request);
        }
    }

    private final TestableHandler handler = new TestableHandler();

    @Test
    void deveRetornar401ProblemDetailParaFalhaDeAutenticacao() {
        var problem = handler.handleAuthentication(new InsufficientAuthenticationException("sem token"));

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
        assertThat(problem.getTitle()).isEqualTo("Não autenticado");
        assertThat(problem.getType()).hasToString("urn:problem-type:unauthorized");
    }

    @Test
    void deveRetornar403ProblemDetailParaAcessoNegado() {
        var problem = handler.handleAccessDenied(new AccessDeniedException("negado"));

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.FORBIDDEN.value());
        assertThat(problem.getTitle()).isEqualTo("Acesso negado");
    }

    @Test
    void deveRetornar400ParaArgumentoInvalido() {
        var problem = handler.handleIllegalArgument(new IllegalArgumentException("O usuário precisa ter pelo menos uma role"));

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(problem.getDetail()).isEqualTo("O usuário precisa ter pelo menos uma role");
    }

    @Test
    void deveListarOsCamposInvalidosNoProblemDetailDeValidacao() throws Exception {
        var bindingResult = new BeanPropertyBindingResult(new Object(), "registerRequest");
        bindingResult.addError(new FieldError("registerRequest", "email", "deve ser um endereço de e-mail bem formado"));
        bindingResult.addError(new FieldError("registerRequest", "password", "o tamanho deve ser entre 8 e 72"));
        var parameter = new MethodParameter(Object.class.getMethod("equals", Object.class), 0);
        var exception = new MethodArgumentNotValidException(parameter, bindingResult);

        var response = handler.validation(exception, new ServletWebRequest(new MockHttpServletRequest()));

        var problem = (ProblemDetail) response.getBody();
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(problem.getTitle()).isEqualTo("Dados inválidos");
        assertThat(problem.getProperties()).containsEntry("errors", Map.of(
                "email", "deve ser um endereço de e-mail bem formado",
                "password", "o tamanho deve ser entre 8 e 72"));
    }
}
