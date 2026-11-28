package com.api.auth.service.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.servlet.HandlerExceptionResolver;

@ExtendWith(MockitoExtension.class)
class ProblemDetailSecurityHandlerTest {

    @Mock
    private HandlerExceptionResolver resolver;

    @Test
    void deveDelegarFalhaDeAutenticacaoAoTratadorDoMvcComCabecalhoBearer() {
        var handler = new ProblemDetailSecurityHandler(resolver);
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        var exception = new BadCredentialsException("token inválido");

        handler.commence(request, response, exception);

        assertThat(response.getHeader("WWW-Authenticate")).isEqualTo("Bearer");
        verify(resolver).resolveException(request, response, null, exception);
    }

    @Test
    void deveDelegarAcessoNegadoAoTratadorDoMvc() {
        var handler = new ProblemDetailSecurityHandler(resolver);
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        var exception = new AccessDeniedException("negado");

        handler.handle(request, response, exception);

        verify(resolver).resolveException(request, response, null, exception);
    }
}
