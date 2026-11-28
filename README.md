# Auth Service

Serviço de autenticação e autorização com **Java 25 LTS** e **Spring Boot 4.2**.

- Login com **JWT RS256** (access token de 15 min) e **refresh token opaco** (7 dias), com rotação e detecção de reuso
- Roles `USER` / `ADMIN` e autorização com `@PreAuthorize`
- **Redis**: blacklist de access tokens no logout e rate limiting do login (Bucket4j)
- **Liquibase** com changelogs em SQL formatado
- Bloqueio temporário da conta após tentativas de login inválidas
- Erros no formato **ProblemDetail (RFC 9457)**
- Virtual threads, Actuator e OpenAPI (Swagger UI)

## Stack

| Camada | Tecnologia |
|---|---|
| Linguagem | Java 25 LTS |
| Framework | Spring Boot 4.2 (Spring Framework 7, Spring Security 7) |
| Banco | PostgreSQL 18 + Spring Data JPA (Hibernate 7) |
| Migrações | Liquibase (SQL formatado) |
| Cache / estado efêmero | Redis 8 (Lettuce) |
| Rate limiting | Bucket4j 8 (`bucket4j_jdk17-lettuce`) |
| Documentação | springdoc-openapi 3 |
| Testes | JUnit 5, AssertJ, Mockito (apenas testes unitários) |
| Build | Maven Wrapper |

## Como rodar

Pré-requisitos: JDK 25 e Docker.

```bash
docker compose up -d
```

```bash
ADMIN_EMAIL=admin@local.dev ADMIN_PASSWORD=troque-esta-senha ./mvnw spring-boot:run
```

Com `spring-boot:run`, o módulo `spring-boot-docker-compose` também sobe o `compose.yaml` sozinho. Ao executar o jar (`java -jar target/*.jar`), suba os containers antes com `docker compose up -d`.

- Swagger UI: http://localhost:8080/swagger-ui.html
- JWKS: http://localhost:8080/.well-known/jwks.json
- Health: http://localhost:8080/actuator/health

### Testes

```bash
./mvnw test
```

### Variáveis de ambiente

| Variável | Padrão | Descrição |
|---|---|---|
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | `jdbc:postgresql://localhost:5432/auth` / `auth` / `auth` | Conexão com o Postgres |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Conexão com o Redis |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | vazio | Cria o primeiro ADMIN no startup, se ainda não existir |
| `JWT_ISSUER` | `http://localhost:8080` | Claim `iss` dos tokens |
| `JWT_KEY_ID` | `auth-service-key` | `kid` da chave publicada no JWKS |
| `JWT_PRIVATE_KEY_LOCATION` / `JWT_PUBLIC_KEY_LOCATION` | vazio | Chaves PEM (PKCS#8 / X.509). Sem elas, um par efêmero é gerado a cada startup (**apenas dev**) |

Gerar um par de chaves para produção:

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out private.pem && openssl rsa -in private.pem -pubout -out public.pem
```

Depois aponte `JWT_PRIVATE_KEY_LOCATION=file:/caminho/private.pem` e `JWT_PUBLIC_KEY_LOCATION=file:/caminho/public.pem`.

Limites de rate limiting e de bloqueio ficam em `app.rate-limit.*` e `app.security.lockout.*` no `application.yaml`.

## Endpoints

| Método | Rota | Acesso | Descrição |
|---|---|---|---|
| POST | `/auth/register` | público | Cria usuário com role `USER` (201 + `Location`) |
| POST | `/auth/login` | público, com rate limit | Retorna access e refresh token |
| POST | `/auth/refresh` | público | Troca o refresh token por um novo par (rotação) |
| POST | `/auth/logout` | autenticado | Coloca o access token na blacklist e revoga o refresh token enviado no corpo (opcional) |
| GET | `/users/me` | autenticado | Dados do usuário do token |
| GET | `/admin/users` | `ADMIN` | Lista paginada de usuários |
| PUT | `/admin/users/{id}/roles` | `ADMIN` | Substitui as roles do usuário |
| GET | `/.well-known/jwks.json` | público | Chave pública para validar os JWTs |

Exemplo de fluxo:

```bash
curl -s -H 'Content-Type: application/json' localhost:8080/auth/register -d '{"email":"ana@exemplo.com","password":"senha-forte-1"}'
```

```bash
curl -s -H 'Content-Type: application/json' localhost:8080/auth/login -d '{"email":"ana@exemplo.com","password":"senha-forte-1"}'
```

```json
{ "accessToken": "eyJ...", "tokenType": "Bearer", "expiresIn": 900, "refreshToken": "q3v...", "refreshExpiresIn": 604800 }
```

## Decisões de projeto

### Tokens

- **Access token**: JWT assinado com RS256. Claims: `sub` (id do usuário), `email`, `roles`, `jti`, `iss`, `iat`, `exp`. O próprio serviço valida os tokens como OAuth2 Resource Server; outros serviços podem validar pela chave pública do JWKS, sem segredo compartilhado.
- **Refresh token**: valor aleatório de 256 bits, entregue ao cliente uma única vez. No Postgres fica **apenas o hash SHA-256**.
- **Rotação**: cada `/auth/refresh` marca o token como usado e emite outro da mesma **família**. A linha é lida com `SELECT ... FOR UPDATE`, então duas renovações simultâneas com o mesmo token não passam ambas.
- **Detecção de reuso**: se um refresh token já usado for apresentado de novo (sinal de roubo), **toda a família é revogada**, inclusive o token mais recente.

### Redis

- **Blacklist**: no logout, a chave `auth:blacklist:<jti>` é gravada com TTL igual ao tempo que resta para o token expirar. Assim a blacklist só guarda tokens ainda válidos. A verificação é um `OAuth2TokenValidator` no `JwtDecoder`.
- **Rate limiting**: token bucket do Bucket4j, distribuído no Redis por compare-and-swap. Padrão: **10/min por IP** e **5/min por e-mail**. Ao exceder, a resposta é `429` com `Retry-After`.
  - O IP vem de `request.getRemoteAddr()`. Atrás de um proxy ou load balancer, configure `server.forward-headers-strategy=native` (ou `framework`) para considerar o `X-Forwarded-For` **somente** de proxies confiáveis.

### Bloqueio da conta

5 senhas erradas seguidas bloqueiam a conta por 15 minutos, com resposta `423 Locked` e `Retry-After`. É uma proteção complementar ao rate limit: o rate limit freia a velocidade dos ataques, o bloqueio protege uma conta específica por mais tempo. A falha é gravada mesmo quando a requisição termina em erro (`@Transactional(noRollbackFor = ...)`).

Para não revelar quais e-mails existem, e-mail desconhecido e senha errada geram a mesma resposta. No caso do e-mail desconhecido, a senha ainda é comparada com um hash fictício para igualar o tempo de resposta.

### Erros

Todas as respostas de erro seguem a RFC 9457, inclusive `401` e `403` gerados nos filtros do Spring Security. Os filtros delegam ao `HandlerExceptionResolver`, que monta o mesmo ProblemDetail do resto da API. Erros de validação trazem o campo `errors` com a mensagem de cada campo.

```json
{ "type": "urn:problem-type:validation-error", "title": "Dados inválidos", "status": 400,
  "detail": "Um ou mais campos são inválidos",
  "errors": { "email": "deve ser um endereço de e-mail bem formado" } }
```

### Organização (package by feature)

```
com.api.auth.service
├── auth        login, refresh, logout, cadastro (controller + serviço + DTOs) e bloqueio
├── user        entidade User, roles, /users/me, /admin/users, admin inicial
├── token       JWT (emissão, chaves RSA, decoder), refresh token, blacklist Redis
├── ratelimit   Bucket4j + Redis
├── security    SecurityFilterChain, conversão de roles, JWKS, handlers de erro
└── common      ProblemDetail, paginação, Clock, OpenAPI
```

## Testes (TDD)

O projeto foi construído com TDD: em cada funcionalidade, os testes foram escritos primeiro (red), depois veio a implementação mínima (green) e por fim o refactor. Há um commit por funcionalidade.

- Apenas **testes unitários**, sem subir contexto Spring, banco ou Redis.
- Nomes dos testes seguem a convenção `deve...` (ex.: `deveRevogarAFamiliaInteiraQuandoTokenJaUsadoForReutilizado`).
- O tempo é injetado via `java.time.Clock`, o que deixa expiração, bloqueio e TTL determinísticos.
- O rate limiter depende da interface `BucketResolver`. Em produção ela usa o Redis; nos testes, buckets locais reais do Bucket4j.
- O JWT é testado com assinatura RSA real (`NimbusJwtEncoder`/`NimbusJwtDecoder`).

Como não há testes de integração, a fiação real (Liquibase no Postgres, Lettuce/Bucket4j no Redis, filtros do Spring Security) não é coberta por testes automatizados. Ela foi validada manualmente com `docker compose` e `curl`.

## Liquibase × Flyway

O Liquibase foi usado aqui no lugar do Flyway para comparar os dois. Os changelogs estão em `src/main/resources/db/changelog`: um master em YAML inclui arquivos `.sql` no formato *formatted SQL*.

```sql
--liquibase formatted sql

--changeset luizcornelli:001-create-users
CREATE TABLE users (...);
--rollback DROP TABLE users;
```

| Aspecto | Liquibase | Flyway |
|---|---|---|
| Unidade de migração | *changeset* (`autor:id`); um arquivo pode ter vários | Arquivo versionado (`V1__descricao.sql`); um arquivo = uma migração |
| Ordem | Definida pelo changelog master (`include` / `includeAll`) | Definida pelo número da versão no nome do arquivo |
| Formatos | SQL formatado, YAML, XML e JSON (os três últimos são independentes de banco) | SQL e migrações em Java |
| Rollback | Nativo: `--rollback` no SQL, ou automático para muitas mudanças em YAML/XML | Apenas *undo migrations* (`U1__...`), na edição paga (Teams) |
| Controle | Tabelas `DATABASECHANGELOG` e `DATABASECHANGELOGLOCK` (checksum por changeset) | Tabela `flyway_schema_history` (checksum por arquivo) |
| Execução condicional | `contexts`, `labels` e `preconditions` (ex.: rodar só se a tabela não existir) | Limitada (placeholders, callbacks) |
| Diff e geração de changelog | `diff` e `generate-changelog` a partir de um banco existente | Não tem na edição Community |
| Curva de aprendizado | Maior: mais conceitos e mais configuração | Menor: "uma pasta de arquivos SQL numerados" |

**Na prática, neste projeto**:

- O formato SQL deixa o Liquibase quase tão simples quanto o Flyway. A diferença visível são os comentários `--changeset` e `--rollback`, e o master que define a ordem.
- Agrupar mudanças relacionadas no mesmo arquivo, como `users` e `user_roles` em `001`, é natural no Liquibase. No Flyway seriam duas migrações ou uma só, sem rollback granular.
- O rollback declarado permite `liquibase rollback-count 1` em dev. No Flyway Community, voltar atrás exige uma nova migração "para frente".
- Se o projeto precisasse rodar em mais de um banco, trocar o SQL por YAML deixaria o Liquibase gerar o DDL específico de cada um. O Flyway exigiria um SQL por banco.
- Para um serviço com um só banco e equipe pequena, o Flyway ganha em simplicidade. O Liquibase compensa quando rollback, `contexts` (ex.: seed só em `dev`), *preconditions* ou suporte a vários bancos importam.
