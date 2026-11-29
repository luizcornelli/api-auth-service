package com.api.auth.service.common;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import java.util.Map;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.stereotype.Component;

/**
 * Ajusta a especificação OpenAPI ao contrato real da API: erros (4xx e 5xx) são ProblemDetail
 * (RFC 9457) em {@code application/problem+json}, e respostas de sucesso são {@code application/json}.
 *
 * <p>Sem isso, o springdoc associa o tipo de retorno do método (ex.: {@code TokenResponse}) a todas
 * as respostas, inclusive às de erro.
 */
@Component
public class ProblemDetailResponsesCustomizer implements OpenApiCustomizer {

    static final String PROBLEM_JSON = "application/problem+json";
    static final String PROBLEM_DETAIL = "ProblemDetail";

    @Override
    public void customise(OpenAPI openApi) {
        openApi.getComponents().addSchemas(PROBLEM_DETAIL, problemDetailSchema());
        openApi.getPaths().values().forEach(path -> path.readOperations()
                .forEach(operation -> operation.getResponses().forEach(this::adjust)));
    }

    private void adjust(String code, ApiResponse response) {
        if (code.startsWith("4") || code.startsWith("5")) {
            var schema = new Schema<>().$ref("#/components/schemas/" + PROBLEM_DETAIL);
            response.setContent(new Content().addMediaType(PROBLEM_JSON, new MediaType().schema(schema)));
            return;
        }
        var content = response.getContent();
        if (content != null && content.containsKey("*/*")) {
            response.setContent(new Content().addMediaType("application/json", content.get("*/*")));
        }
    }

    /** Campos da RFC 9457. Campos extras (ex.: {@code errors}, {@code lockedUntil}) são permitidos. */
    private static Schema<?> problemDetailSchema() {
        var schema = new ObjectSchema();
        schema.setDescription("Erro no formato RFC 9457. Pode trazer campos extras, como errors, "
                + "lockedUntil ou retryAfterSeconds.");
        schema.setProperties(Map.of(
                "type", new StringSchema().format("uri").example("urn:problem-type:invalid-credentials"),
                "title", new StringSchema().example("Credenciais inválidas"),
                "status", new IntegerSchema().example(401),
                "detail", new StringSchema().example("E-mail ou senha inválidos"),
                "instance", new StringSchema().format("uri").example("/auth/login")));
        schema.setAdditionalProperties(true);
        return schema;
    }
}
