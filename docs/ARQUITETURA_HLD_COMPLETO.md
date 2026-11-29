# Auth Service: desenho arquitetural completo (HLD)

Visão de alto nível do sistema: quem usa o serviço, de que partes ele é feito, como as partes se
relacionam, como os dados fluem e onde cada parte roda. O resumo está em
[ARQUITETURA_HLD.md](../ARQUITETURA_HLD.md). Stack, configuração e tutorial estão em
[DEPLOY_PLANNING.md](../DEPLOY_PLANNING.md).

## 1. Contexto

![Visão geral: cliente, auth-service, PostgreSQL, Valkey e outras APIs](diagramas/hld-visao-geral.svg)

| Ator ou sistema | Papel |
|---|---|
| Cliente (front-end, app, Postman) | Cadastra, faz login, renova e encerra a sessão. Envia o access token às outras APIs |
| Outras APIs | Validam o JWT localmente com a chave pública do JWKS |
| PostgreSQL 18 | Usuários, roles, tentativas de login e refresh tokens |
| Valkey 8 (fork open source do Redis, BSD-3-Clause) | Blacklist de access tokens e buckets do rate limit |

O serviço não chama nenhum sistema externo além do PostgreSQL e do Valkey: não envia e-mail e não
usa fila.

## 2. Ordem de uso

```mermaid
flowchart LR
    cadastro["1. Cadastro<br/>POST /auth/register"]
    login["2. Login<br/>POST /auth/login"]
    uso["3. Usar o token<br/>GET /users/me<br/>ou outra API"]
    refresh["4. Renovar<br/>POST /auth/refresh"]
    logout["5. Logout<br/>POST /auth/logout"]

    cadastro --> login --> uso
    uso --> refresh --> uso
    uso --> logout
```

A administração (`GET /admin/users`, `PUT /admin/users/{id}/roles`) exige a role `ADMIN`. O
primeiro ADMIN é criado no startup a partir de `ADMIN_EMAIL` e `ADMIN_PASSWORD`.

## 3. Containers (o que roda)

```mermaid
flowchart TB
    subgraph app["auth-service (processo Java 25, virtual threads)"]
        tomcat["Tomcat embutido<br/>Spring Web MVC"]
        security["Spring Security 7<br/>OAuth2 Resource Server"]
        modulos["Módulos<br/>auth · user · token · ratelimit"]
        jpa["Spring Data JPA + Hibernate<br/>pool Hikari"]
        lettuce["Spring Data Redis + Lettuce<br/>Bucket4j"]
        liquibase["Liquibase<br/>(roda ao subir)"]
        tomcat --> security --> modulos
        modulos --> jpa
        modulos --> lettuce
    end
    db[("PostgreSQL 18")]
    redis[("Valkey 8")]
    jpa -- "leitura e escrita" --> db
    liquibase -- "DDL dos changesets" --> db
    lettuce -- "blacklist e buckets" --> redis
```

| Container | Responsabilidade |
|---|---|
| auth-service (Spring Boot 4.2) | Recebe HTTP, autentica, emite e valida tokens, aplica regras e devolve JSON ou `ProblemDetail` |
| Liquibase | Versiona o schema. O Hibernate só valida (`ddl-auto=validate`) |
| PostgreSQL | Guarda os dados e garante unicidade de e-mail e de hash de refresh token |
| Valkey | Estado efêmero com TTL: nada nele precisa sobreviver além da validade dos tokens |

## 4. Módulos (package by feature)

> **Legenda:** as setas mostram dependência ("quem usa quem"), não ordem de uso.

```mermaid
flowchart LR
    auth["auth<br/>login, refresh, logout, cadastro, lockout"]
    user["user<br/>User, roles, /users/me, /admin/users"]
    token["token<br/>JWT, chaves RSA, refresh, blacklist"]
    ratelimit["ratelimit<br/>Bucket4j + Valkey"]
    security["security<br/>filtros, roles, JWKS"]
    common["common<br/>ProblemDetail, paginação, Clock"]

    auth --> user
    auth --> token
    auth --> ratelimit
    token --> user
    security --> token
    auth & user & token & ratelimit & security --> common
```

- **Sem ciclos:** `auth` orquestra; `token` e `ratelimit` não conhecem `auth`.
- **Ponto de troca isolado:** o rate limiter depende da interface `BucketResolver`. Trocar o Valkey
  por outro backend do Bucket4j (ou por buckets locais nos testes) não muda a regra.
- **Tempo injetado:** todos os módulos usam `java.time.Clock`, o que deixa expiração, bloqueio e
  TTL determinísticos nos testes.

## 5. Sequência de eventos

![Diagrama de sequência: login, uso em outra API, refresh, logout e token antigo após logout](diagramas/sequencia-eventos.svg)

## 6. Fluxos críticos

### Login

![Fluxo de login: rate limit no Valkey, senha e bloqueio no PostgreSQL, emissão dos tokens](diagramas/fluxo-login.svg)

- **Ordem das verificações:** rate limit (Valkey, barato) → conta bloqueada → senha (BCrypt, caro).
- **Falha gravada mesmo com erro:** `@Transactional(noRollbackFor = InvalidCredentialsException.class)`
  garante que a tentativa errada seja contada, apesar de a requisição terminar em 401.
- **Sem enumeração de e-mails:** e-mail desconhecido e senha errada geram a mesma resposta. Para
  e-mail desconhecido, a senha ainda é comparada com um hash fictício, para igualar o tempo.

### Refresh com rotação e detecção de reuso

```mermaid
sequenceDiagram
    autonumber
    participant C as Cliente
    participant A as auth-service
    participant DB as PostgreSQL

    C->>A: POST /auth/refresh {refreshToken}
    A->>DB: SELECT ... WHERE token_hash = sha256(token) FOR UPDATE
    alt não existe, expirado ou revogado
        A-->>C: 401
    else já foi usado (reuso: possível roubo)
        A->>DB: UPDATE refresh_tokens SET revoked_at = now() WHERE family_id = ?
        A-->>C: 401 (a família inteira fica inválida)
    else válido
        A->>DB: UPDATE used_at = now()
        A->>DB: INSERT novo token, mesma família
        A-->>C: 200 novo access token + novo refresh token
    end
```

O `FOR UPDATE` impede que duas renovações simultâneas com o mesmo token passem ambas.

## 7. Modelo de dados

```mermaid
erDiagram
    USERS ||--o{ USER_ROLES : tem
    USERS ||--o{ REFRESH_TOKENS : possui

    USERS {
        uuid id PK
        varchar email UK "normalizado em minúsculas"
        varchar password_hash "BCrypt com prefixo {bcrypt}"
        int failed_login_attempts
        timestamptz locked_until "nulo se desbloqueado"
        timestamptz created_at
    }
    USER_ROLES {
        uuid user_id PK, FK
        varchar role PK "USER ou ADMIN"
    }
    REFRESH_TOKENS {
        uuid id PK
        uuid user_id FK
        uuid family_id "cadeia de rotação"
        varchar token_hash UK "SHA-256, nunca o valor"
        timestamptz created_at
        timestamptz expires_at
        timestamptz used_at "nulo até ser rotacionado"
        timestamptz revoked_at "nulo se ativo"
    }
```

**No Valkey** (somente chaves com TTL):

| Chave | Valor | TTL |
|---|---|---|
| `auth:blacklist:<jti>` | `revoked` | tempo restante até o `exp` do access token |
| `auth:rate-limit:login:ip:<ip>` | estado do bucket (Bucket4j) | até o bucket encher de novo |
| `auth:rate-limit:login:email:<email>` | estado do bucket (Bucket4j) | até o bucket encher de novo |

## 8. Ambientes

```mermaid
flowchart LR
    subgraph dev["dev (máquina local)"]
        mvnw["./mvnw spring-boot:run"] --> pgdev[("PostgreSQL<br/>compose.yaml")]
        mvnw --> rdev[("Valkey<br/>compose.yaml")]
        keys["Chave RSA efêmera<br/>(gerada no startup)"] -.-> mvnw
    end
    subgraph test["test (./mvnw test)"]
        junit["JUnit 5 + Mockito + AssertJ<br/>somente unitários"]
    end
    subgraph prod["prod (planejado)"]
        proxy["Proxy reverso / TLS"] --> jar["java -jar<br/>N instâncias"]
        jar --> pgprod[("PostgreSQL gerenciado")]
        jar --> rprod[("Valkey gerenciado")]
        cofre["Cofre de segredos<br/>chaves RSA, senhas"] -.-> jar
    end
```

| Ambiente | Banco e Valkey | Chave RSA | Swagger |
|---|---|---|---|
| dev | containers do `compose.yaml` | gerada a cada startup | ligado |
| test | nenhum (testes unitários) | gerada no teste | — |
| prod | serviços gerenciados | PEM fixo vindo do cofre, igual em todas as instâncias | deveria ser desligado (hoje não há profile para isso) |

## 9. Atributos de qualidade

| Atributo | Como é atendido |
|---|---|
| **Segurança** | RS256 com JWKS, refresh opaco guardado como hash, rotação com detecção de reuso, blacklist no logout, rate limit, bloqueio de conta, sem enumeração de e-mails, senhas BCrypt |
| **Escalabilidade horizontal** | Estado compartilhado fica no Postgres e no Valkey; o serviço não guarda sessão em memória |
| **Desempenho** | Outras APIs validam tokens sem chamar o serviço; blacklist e rate limit em memória (Valkey); virtual threads |
| **Consistência** | `SELECT ... FOR UPDATE` na rotação; constraints únicas no banco |
| **Padrões abertos** | OAuth2 Bearer, JWT/JWS, JWKS, RFC 9457 |
| **Testabilidade** | Relógio injetado, `BucketResolver` substituível, JWT testado com assinatura real |

**Lacunas conhecidas (alto nível):**
- testes de integração (Postgres, Valkey e filtros de segurança só foram verificados manualmente);
- profiles por ambiente (Swagger e geração de chave efêmera continuam ativos em qualquer ambiente);
- rotação de chaves RSA com mais de um `kid` publicado;
- outras APIs não enxergam a blacklist de logout;
- imagem de container, métricas de negócio (logins, falhas, 429) e testes de carga.
