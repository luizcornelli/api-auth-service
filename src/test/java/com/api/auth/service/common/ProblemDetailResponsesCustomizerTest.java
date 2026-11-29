package com.api.auth.service.common;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProblemDetailResponsesCustomizerTest {

    private OpenAPI openApi;
    private ApiResponses responses;

    @BeforeEach
    void setUp() {
        responses = new ApiResponses()
                .addApiResponse("200", resposta("Tokens emitidos"))
                .addApiResponse("401", resposta("E-mail ou senha inválidos"))
                .addApiResponse("429", resposta("Muitas tentativas"));
        openApi = new OpenAPI()
                .components(new Components())
                .paths(new Paths().addPathItem("/auth/login",
                        new PathItem().post(new Operation().responses(responses))));

        new ProblemDetailResponsesCustomizer().customise(openApi);
    }

    @Test
    void deveDescreverRespostasDeErroComoProblemDetail() {
        for (var code : new String[] {"401", "429"}) {
            var content = responses.get(code).getContent();
            assertThat(content).as(code).containsOnlyKeys("application/problem+json");
            assertThat(content.get("application/problem+json").getSchema().get$ref())
                    .isEqualTo("#/components/schemas/ProblemDetail");
        }
    }

    @Test
    void deveManterADescricaoDasRespostasDeErro() {
        assertThat(responses.get("401").getDescription()).isEqualTo("E-mail ou senha inválidos");
    }

    @Test
    void deveDescreverRespostasDeSucessoComoJson() {
        var content = responses.get("200").getContent();

        assertThat(content).containsOnlyKeys("application/json");
        assertThat(content.get("application/json").getSchema().get$ref())
                .isEqualTo("#/components/schemas/TokenResponse");
    }

    @Test
    void deveRegistrarOSchemaProblemDetailNosComponentes() {
        assertThat(openApi.getComponents().getSchemas()).containsKey("ProblemDetail");
        assertThat(openApi.getComponents().getSchemas().get("ProblemDetail").getProperties())
                .containsKeys("type", "title", "status", "detail");
    }

    private static ApiResponse resposta(String descricao) {
        var schema = new Schema<>().$ref("#/components/schemas/TokenResponse");
        return new ApiResponse().description(descricao)
                .content(new Content().addMediaType("*/*", new MediaType().schema(schema)));
    }
}
