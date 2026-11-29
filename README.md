# Auth Service

Serviço de autenticação e autorização em Java 25 e Spring Boot 4.2: login com JWT RS256, refresh
token com rotação, roles com `@PreAuthorize`, blacklist de logout e rate limiting no Valkey, e
migrations com Liquibase. Toda a stack é open source (licenças aprovadas pela OSI).

![Visão geral: cliente, auth-service, PostgreSQL, Valkey e outras APIs](docs/diagramas/hld-visao-geral.svg)

## Documentação

- **[ARQUITETURA_HLD.md](ARQUITETURA_HLD.md):** desenho arquitetural de alto nível, com o
  contexto do sistema, a ordem de uso dos endpoints e a sequência de eventos. A versão completa
  está em [docs/ARQUITETURA_HLD_COMPLETO.md](docs/ARQUITETURA_HLD_COMPLETO.md).
- **[DEPLOY_PLANNING.md](DEPLOY_PLANNING.md):** stack com versões e licenças, decisões de
  arquitetura, endpoints, configuração, tutorial para rodar localmente, planejamento de deploy
  em produção e a comparação Liquibase × Flyway.
- **[DESENVOLVIMENTO_COM_IA.md](DESENVOLVIMENTO_COM_IA.md):** fluxo de trabalho, controles e
  problemas reais encontrados ao desenvolver o projeto com IA.

## Início rápido

Pré-requisitos: Java 25 e Docker. O passo a passo completo está em
[DEPLOY_PLANNING.md](DEPLOY_PLANNING.md#5-mini-tutorial-rodando-localmente).

```bash
docker compose up -d
ADMIN_EMAIL=admin@exemplo.test ADMIN_PASSWORD=troque-esta-senha ./mvnw spring-boot:run
```

Com o serviço no ar:
- Swagger UI: <http://localhost:8080/swagger-ui.html>
- Chave pública (JWKS): <http://localhost:8080/.well-known/jwks.json>

## Testes

Testes unitários com TDD (JUnit 5, Mockito e AssertJ), nomes iniciados por `deve`. Não precisam
de Docker.

```bash
./mvnw test
```
