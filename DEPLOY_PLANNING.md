# Auth Service: stack e planejamento de deploy

Serviço de autenticação e autorização com JWT, refresh token, roles, Valkey e Liquibase. Este
documento descreve a stack, mostra como rodar o projeto localmente e lista o que precisa existir
antes de um deploy em produção.

## 1. Stack

| Camada | Tecnologia | Versão | Licença |
|---|---|---|---|
| Linguagem | Java (OpenJDK) | 25 LTS | GPLv2 + Classpath Exception |
| Framework | Spring Boot | 4.2.0 | Apache-2.0 |
| ↳ Web | Spring Framework (Web MVC) e Tomcat embutido | 7.1.0 / 11.0.27 | Apache-2.0 |
| ↳ JSON | Jackson | 3.1.8 | Apache-2.0 |
| Segurança | Spring Security (OAuth2 Resource Server) | 7.2.0 | Apache-2.0 |
| ↳ JWT | Nimbus JOSE + JWT | 10.9.1 | Apache-2.0 |
| Persistência | Spring Data JPA + Hibernate ORM | 4.2.0 / 7.4.15 | Apache-2.0 |
| Validação | Jakarta Bean Validation + Hibernate Validator | 9.1.6 | Apache-2.0 |
| Banco de dados | PostgreSQL | 18 (imagem Docker) | PostgreSQL License |
| Driver | PostgreSQL JDBC | 42.7.14 | BSD-2-Clause |
| Migrations | Liquibase | 4.33.0 (fixada) | Apache-2.0 |
| Cache / estado efêmero | Valkey (compatível com o protocolo do Redis) | 8.1 (imagem Docker) | BSD-3-Clause |
| ↳ Cliente | Spring Data Redis + Lettuce | 4.2.0 / 7.8.0 | Apache-2.0 / MIT |
| Rate limiting | Bucket4j (`bucket4j_jdk17-lettuce`) | 8.23.0 | Apache-2.0 |
| Documentação | springdoc-openapi (Swagger UI) | 3.2.1 | Apache-2.0 |
| Build | Maven via Maven Wrapper (`./mvnw`) | Maven 3.10.2 | Apache-2.0 |
| Testes | JUnit Jupiter / Mockito / AssertJ | 6.1.3 / 5.24.0 / 3.27.7 | EPL-2.0 / MIT / Apache-2.0 |
| Ambiente local | Docker + Docker Compose | — | — |

As versões gerenciadas pelo Spring Boot vêm do BOM `spring-boot-dependencies:4.2.0`, exceto o
Liquibase, fixado no `pom.xml`. Em 2026-11-29, nenhuma das bibliotecas acima tinha CVE conhecida
na base do OSV.

### Política: somente open source

Toda a stack usa licenças aprovadas pela OSI. Duas trocas foram feitas para isso:

- **Liquibase 5 → 4.33.0.** A partir da 5.0, o Liquibase usa a Functional Source License
  (FSL-1.1-ALv2), que não é open source no sentido OSI. O Spring Boot 4.2 traz a 5.0.4 por
  padrão, então a versão é fixada no `pom.xml` (`liquibase.version`). O teste
  `DependenciasOpenSourceTest` falha se alguém voltar para a 5.x.
  - **Custo:** a 4.33.0 (julho de 2025) é a última versão Apache-2.0 e não recebe mais correções.
    Se aparecer uma CVE nela, a saída é migrar para o Flyway (Apache-2.0, gerenciado pelo Boot).
- **Redis → Valkey 8.** O Redis 8 é distribuído sob AGPLv3, RSALv2 ou SSPLv1. A AGPLv3 é open
  source, mas copyleft. O Valkey é o fork do Redis mantido pela Linux Foundation, sob
  BSD-3-Clause, e usa o mesmo protocolo.
  - **Custo nenhum no código:** a aplicação continua usando Spring Data Redis, Lettuce e Bucket4j,
    e as propriedades seguem `spring.data.redis.*` e `REDIS_HOST` / `REDIS_PORT`. Só a imagem do
    `compose.yaml` mudou.
  - Todos os fluxos (blacklist, rate limit, Docker Compose no `spring-boot:run`) foram
    verificados manualmente com o Valkey 8.1.

Ao adicionar qualquer dependência nova, confira a licença no POM ou no repositório oficial antes.

## 2. Arquitetura

Monólito com um pacote por funcionalidade (`auth`, `user`, `token`, `ratelimit`, `security`) e um
pacote `common`. O desenho está em [ARQUITETURA_HLD.md](ARQUITETURA_HLD.md) e o detalhamento em
[docs/ARQUITETURA_HLD_COMPLETO.md](docs/ARQUITETURA_HLD_COMPLETO.md).

Decisões que importam para a operação:

- **Tokens:**
  - O access token é um JWT RS256 de 15 minutos, com `sub`, `email`, `roles`, `jti`, `iss`,
    `iat` e `exp`.
  - O refresh token é um valor aleatório de 256 bits, válido por 7 dias. No banco fica só o hash
    SHA-256.
- **Rotação do refresh:** cada uso gera um novo token da mesma família. Reapresentar um token já
  usado revoga a família inteira. A linha é travada com `SELECT ... FOR UPDATE`.
- **Logout:** o `jti` do access token vai para o Valkey com TTL igual ao tempo que resta para ele
  expirar. A validação de todo token consulta essa blacklist.
- **Rate limit:** 10 tentativas de login por minuto por IP e 5 por e-mail (Bucket4j no Valkey).
  Ao exceder, a resposta é 429 com `Retry-After`.
- **Bloqueio de conta:** 5 senhas erradas seguidas bloqueiam a conta por 15 minutos (423).
  - Com os limites padrão, o rate limit por e-mail barra a 6ª tentativa antes que o 423 apareça.
    O bloqueio continua valendo no banco.
- **Erros:** todos seguem o formato `ProblemDetail` (RFC 9457), inclusive 401 e 403 gerados nos
  filtros de segurança. Os erros de validação trazem o campo `errors`, com mensagens em pt-BR.
- **Proteção de dados:** e-mail desconhecido e senha errada geram a mesma resposta. Senhas e
  refresh tokens nunca são guardados em claro.

## 3. Endpoints

| Recurso | Endpoint | Acesso |
|---|---|---|
| Cadastro | `POST /auth/register` | público |
| Login | `POST /auth/login` | público, com rate limit |
| Renovação | `POST /auth/refresh` | público (exige refresh token) |
| Logout | `POST /auth/logout` (corpo opcional `{"refreshToken": "..."}`) | autenticado |
| Usuário atual | `GET /users/me` | autenticado |
| Administração | `GET /admin/users`, `PUT /admin/users/{id}/roles` | role `ADMIN` |
| Chave pública | `GET /.well-known/jwks.json` | público |
| Saúde | `GET /actuator/health` | público |

- **Paginação:** `GET /admin/users` aceita `page` (começa em 0) e `size` (padrão 20).
- **Documentação interativa:** `/swagger-ui.html` e especificação em `/v3/api-docs`. Cada
  endpoint traz resumo, descrição e as respostas possíveis. Erros são descritos como `ProblemDetail`
  em `application/problem+json`.

## 4. Configuração

O projeto tem uma única configuração (`application.yaml`), parametrizada por variáveis de
ambiente. Não há profiles por ambiente (ver seção 6, "Lacunas").

| Variável | Obrigatória | Padrão | Descrição |
|---|---|---|---|
| `DB_URL` | em prod | `jdbc:postgresql://localhost:5432/auth` | URL JDBC |
| `DB_USERNAME` / `DB_PASSWORD` | em prod | `auth` / `auth` | Credenciais do banco |
| `REDIS_HOST` / `REDIS_PORT` | em prod | `localhost` / `6379` | Endereço do Valkey |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | não | vazio | Cria o primeiro ADMIN no startup, se não existir |
| `JWT_ISSUER` | em prod | `http://localhost:8080` | Claim `iss`, validado em todo token |
| `JWT_KEY_ID` | não | `auth-service-key` | `kid` publicado no JWKS |
| `JWT_PRIVATE_KEY_LOCATION` / `JWT_PUBLIC_KEY_LOCATION` | em prod | vazio | Chaves PEM (PKCS#8 e X.509), ex.: `file:/run/secrets/private.pem` |

Os limites de rate limit (`app.rate-limit.*`), de bloqueio (`app.security.lockout.*`) e os TTLs
dos tokens (`app.jwt.*-ttl`) ficam no `application.yaml`.

Nenhum segredo fica versionado. Arquivos `*.pem` estão no `.gitignore`.

## 5. Mini tutorial: rodando localmente

### Pré-requisitos
- Java 25 (`java -version`).
- Docker com o Compose. No WSL, seu usuário precisa conseguir rodar `docker ps` sem `sudo`.
- Não é preciso instalar Maven: o projeto usa o Maven Wrapper (`./mvnw`).

### Passo a passo
Rode todos os comandos na raiz do projeto.

1. Suba o PostgreSQL e o Valkey:

   ```bash
   docker compose up -d
   ```

2. Suba o serviço, que vai aplicar os changesets do Liquibase sozinho e criar o admin inicial:

   ```bash
   ADMIN_EMAIL=admin@exemplo.test ADMIN_PASSWORD=troque-esta-senha ./mvnw spring-boot:run
   ```

   O log deve mostrar `Run: 3` no resumo do Liquibase e `Admin inicial admin@exemplo.test criado`.
   O aviso `Chaves RSA não configuradas` é esperado em dev.

3. Abra o Swagger UI em <http://localhost:8080/swagger-ui.html>.

### Testando o fluxo completo
Os dados abaixo são fictícios.

```bash
curl -s -X POST localhost:8080/auth/register -H 'Content-Type: application/json' -d '{"email":"ana@exemplo.test","password":"senha-forte-1"}'
```

```bash
curl -s -X POST localhost:8080/auth/login -H 'Content-Type: application/json' -d '{"email":"ana@exemplo.test","password":"senha-forte-1"}'
```

Copie o `accessToken` e o `refreshToken` da resposta e use-os nos próximos comandos:

```bash
curl -s localhost:8080/users/me -H 'Authorization: Bearer <accessToken>'
```

```bash
curl -s -X POST localhost:8080/auth/refresh -H 'Content-Type: application/json' -d '{"refreshToken":"<refreshToken>"}'
```

```bash
curl -s -i -X POST localhost:8080/auth/logout -H 'Authorization: Bearer <accessToken>'
```

Resultados esperados:
- O cadastro volta com 201 e header `Location`. O login volta com `expiresIn: 900`.
- O `/users/me` volta com 200 antes do logout e com 401 depois.
- Repetir o refresh com o **mesmo** refresh token volta 401, e o refresh token novo também deixa
  de funcionar (a família foi revogada).

### Rodando os testes
Os testes são unitários e não precisam de Docker.

```bash
./mvnw test
```

### Parando tudo
Para parar o serviço, use `Ctrl+C`. Para parar os containers, mantendo os dados:

```bash
docker compose down
```

Para apagar também os dados locais:

```bash
docker compose down -v
```

### Problemas comuns

| Sintoma | Causa provável | Solução |
|---|---|---|
| `Connection to localhost:5432 refused` ao rodar `java -jar` | O suporte a Docker Compose do Spring Boot não vai para o jar | Rode `docker compose up -d` antes |
| `Bind for 0.0.0.0:5432 failed: port is already allocated` | Outro PostgreSQL na porta 5432 (ou Redis/Valkey na 6379) | Pare o outro serviço ou mude a porta no `compose.yaml` e em `DB_URL` / `REDIS_PORT` |
| Tokens antigos dão 401 depois de reiniciar o serviço | Sem chaves configuradas, um par RSA novo é gerado a cada startup | Esperado em dev. Configure `JWT_*_KEY_LOCATION` para manter as chaves |
| 429 ao testar o login | Rate limit: 5 tentativas por minuto por e-mail | Espere o tempo do `Retry-After` |
| 423 com a senha certa | Conta bloqueada por 5 falhas seguidas | Espere 15 minutos ou zere `failed_login_attempts` e `locked_until` no banco local |
| `permission denied ... docker.sock` | Usuário fora do grupo `docker` | Rode `sudo usermod -aG docker $USER` e reinicie o WSL (`wsl.exe --shutdown`) |

## 6. Planejamento de deploy em produção

### Build
O artefato é um jar executável.

```bash
./mvnw clean verify
```

```bash
java -jar target/auth-service-0.0.1-SNAPSHOT.jar
```

Antes de rodar, defina as variáveis da seção 4, de preferência a partir de um cofre de segredos.

### Chaves RSA
- Gere um par por ambiente e guarde a chave privada no cofre. Ela nunca deve ir para o git nem
  para a imagem.

  ```bash
  openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out private.pem && openssl rsa -in private.pem -pubout -out public.pem
  ```

- **Todas as instâncias precisam da mesma chave.** Com a chave efêmera, cada instância assinaria
  com uma chave diferente e os tokens só valeriam na instância que os emitiu.
- **Para trocar a chave sem derrubar sessões**, o JWKS precisaria publicar a chave antiga e a nova
  ao mesmo tempo, com `kid` diferentes. Hoje o serviço publica uma única chave, então a troca
  invalida todos os access tokens emitidos (no máximo 15 minutos de impacto).

### Banco de dados (princípio do menor privilégio)
Hoje a aplicação e o Liquibase usam a mesma credencial. Em produção, separe:

- **Usuário de migração:** dono do schema, usado só pelo Liquibase
  (`spring.liquibase.user` / `spring.liquibase.password`).
- **Usuário da aplicação:** só lê e grava dados, sem DDL.

```sql
GRANT USAGE ON SCHEMA public TO auth_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO auth_app;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO auth_app;
```

Os nomes são ilustrativos, e o comando deve rodar conectado como o usuário de migração.

Refresh tokens usados, revogados ou expirados ficam na tabela. Planeje um job que apague as
linhas com `expires_at` vencido.

### Valkey
- Ative autenticação (ACL) e TLS. Configure `spring.data.redis.username`, `password` e `ssl`.
- **Persistência em disco é opcional.** Todo dado no Valkey tem TTL de no máximo 15 minutos (o
  tempo de vida de um access token).
- Se o Valkey for perdido, os tokens que fizeram logout voltam a ser aceitos até expirar, e os
  contadores do rate limit recomeçam.
- **Indisponibilidade do Valkey derruba a autenticação.** Toda validação de token consulta a
  blacklist e todo login consulta o rate limit. Sem Valkey, essas requisições falham em vez de
  passar sem verificação. O código de resposta exato nesse cenário não foi testado. Use um Valkey
  gerenciado com réplica.

### Rede e proxy
- Exponha o serviço só atrás de um proxy reverso com TLS.
- Configure `server.forward-headers-strategy=native` (ou `framework`) para que o rate limit por IP
  use o IP real do cliente. Aceite `X-Forwarded-For` **somente** dos proxies confiáveis; caso
  contrário, um atacante troca de "IP" a cada tentativa.
- `JWT_ISSUER` deve ser a URL pública do serviço, e as outras APIs devem validar o `iss`.

### Escalar
O serviço não guarda estado em memória, então roda em N instâncias atrás de um balanceador.
Requisitos: mesma chave RSA em todas, mesmo Postgres e mesmo Valkey.

### Checklist antes do primeiro deploy

| Item | Estado |
|---|---|
| Chaves RSA fixas vindas do cofre | a fazer |
| Credenciais separadas para Liquibase e aplicação | a fazer |
| Valkey com ACL, TLS e réplica | a fazer |
| `server.forward-headers-strategy` e proxies confiáveis | a fazer |
| Profile `prod` com Swagger desligado e sem geração de chave efêmera | a fazer (hoje não há profiles) |
| Testes de integração (Postgres, Valkey, filtros de segurança) | a fazer (hoje só testes unitários + verificação manual) |
| Job de limpeza de refresh tokens expirados | a fazer |
| Somente dependências open source (Liquibase 4.33.0, Valkey) | feito |
| Plano de saída se o Liquibase 4.33.0 tiver CVE (migrar para Flyway) | a acompanhar |
| Métricas de logins, falhas, 429 e bloqueios | a fazer |

## 7. Migrations: Liquibase × Flyway

O Liquibase foi usado aqui no lugar do Flyway para comparar os dois. Os changelogs estão em
`src/main/resources/db/changelog`: um master em YAML inclui arquivos `.sql` no formato
*formatted SQL*.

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
| Rollback | Nativo: `--rollback` no SQL, ou automático para muitas mudanças em YAML/XML | Apenas *undo migrations* (`U1__...`), na edição paga |
| Controle | Tabelas `DATABASECHANGELOG` e `DATABASECHANGELOGLOCK` (checksum por changeset) | Tabela `flyway_schema_history` (checksum por arquivo) |
| Execução condicional | `contexts`, `labels` e `preconditions` | Limitada (placeholders, callbacks) |
| Diff e geração de changelog | `diff` e `generate-changelog` a partir de um banco existente | Não tem na edição Community |
| Licença | Apache-2.0 até a 4.33.0; FSL-1.1-ALv2 a partir da 5.0 | Apache-2.0 (Community) |
| Curva de aprendizado | Maior | Menor: "uma pasta de arquivos SQL numerados" |

**Na prática, neste projeto:**
- O formato SQL deixa o Liquibase quase tão simples quanto o Flyway. A diferença visível são os
  comentários `--changeset` e `--rollback`, e o master que define a ordem.
- Agrupar mudanças relacionadas no mesmo arquivo, como `users` e `user_roles` em `001`, é natural
  no Liquibase.
- O rollback declarado permite `liquibase rollback-count 1` em dev. No Flyway Community, voltar
  atrás exige uma nova migração "para frente".
- **Licença:** manter o Liquibase open source exige ficar na 4.33.0, que não recebe mais
  correções. O Flyway Community continua Apache-2.0 e mantido.
- Para um serviço com um só banco e equipe pequena, o Flyway ganha em simplicidade e licença. O
  Liquibase compensa quando rollback, `contexts` (ex.: seed só em `dev`), *preconditions* ou
  suporte a vários bancos importam.
