package com.api.auth.service.common;

import static org.assertj.core.api.Assertions.assertThat;

import com.api.auth.service.auth.AuthController;
import com.api.auth.service.security.JwksController;
import com.api.auth.service.user.AdminUserController;
import com.api.auth.service.user.UserController;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMapping;

/** Garante que o Swagger descreva todo endpoint, para quem consome a API não depender do código. */
class DocumentacaoOpenApiTest {

    private static final List<Class<?>> CONTROLLERS =
            List.of(AuthController.class, UserController.class, AdminUserController.class, JwksController.class);

    static Stream<Method> endpoints() {
        return CONTROLLERS.stream()
                .flatMap(controller -> Arrays.stream(controller.getDeclaredMethods()))
                .filter(method -> AnnotatedElementUtils.hasAnnotation(method, RequestMapping.class));
    }

    @Test
    void deveAgruparCadaControllerEmUmaTagComDescricao() {
        assertThat(CONTROLLERS).allSatisfy(controller -> {
            var tag = controller.getAnnotation(Tag.class);
            assertThat(tag).as(controller.getSimpleName()).isNotNull();
            assertThat(tag.name()).isNotBlank();
            assertThat(tag.description()).isNotBlank();
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("endpoints")
    void deveDescreverCadaEndpointComResumoDescricaoERespostas(Method endpoint) {
        var operation = endpoint.getAnnotation(Operation.class);

        assertThat(operation).as(endpoint.getName()).isNotNull();
        assertThat(operation.summary()).isNotBlank();
        assertThat(operation.description()).isNotBlank();
        assertThat(endpoint.getAnnotationsByType(ApiResponse.class)).as(endpoint.getName()).isNotEmpty();
    }

    @Test
    void deveExigirBearerNoSwaggerParaLogout() throws Exception {
        var logout = Arrays.stream(AuthController.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("logout")).findFirst().orElseThrow();

        assertThat(logout.getAnnotationsByType(SecurityRequirement.class))
                .extracting(SecurityRequirement::name).containsExactly(OpenApiConfig.BEARER);
    }
}
