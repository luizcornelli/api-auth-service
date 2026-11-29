# Auth Service: desenho arquitetural (HLD)

Visão de alto nível do sistema: com quem o serviço se comunica e em que ordem os endpoints são
usados. A versão completa (containers, módulos, modelo de dados, ambientes e atributos de
qualidade) está em [docs/ARQUITETURA_HLD_COMPLETO.md](docs/ARQUITETURA_HLD_COMPLETO.md). Stack,
configuração e tutorial estão em [DEPLOY_PLANNING.md](DEPLOY_PLANNING.md).

## 1. Contexto

Quem interage com o sistema e com o que ele se comunica.

![Visão geral: cliente, auth-service, PostgreSQL, Valkey e outras APIs](docs/diagramas/hld-visao-geral.svg)

- **Cliente** (front-end, app, Postman): fala com o auth-service só para obter e renovar tokens.
  Para usar o sistema, envia o access token às outras APIs no header `Authorization: Bearer`.
- **Outras APIs**: buscam a chave pública em `/.well-known/jwks.json` de vez em quando e validam
  cada token sozinhas, sem chamar o auth-service a cada requisição.
- **PostgreSQL**: dados permanentes (usuários, roles, tentativas de login e refresh tokens).
- **Valkey**: dados temporários que precisam ser rápidos e compartilhados entre instâncias
  (blacklist de logout e contadores do rate limit).

## 2. Ordem de uso (por onde começar)

Toda interação começa no **cliente**. As setas significam "vem antes de".

```mermaid
flowchart LR
    cadastro["1. Cadastro<br/>POST /auth/register"]
    login["2. Login<br/>POST /auth/login"]
    uso["3. Usar o token<br/>GET /users/me<br/>ou outra API"]
    refresh["4. Renovar<br/>POST /auth/refresh<br/>(a cada 15 min)"]
    logout["5. Logout<br/>POST /auth/logout"]

    cadastro --> login --> uso
    uso --> refresh --> uso
    uso --> logout
```

| Etapa | Depende de | Se faltar ou falhar |
|---|---|---|
| 1. Cadastro | nada | 409 e-mail já cadastrado, 400 dados inválidos |
| 2. Login | usuário cadastrado | 401 credenciais inválidas, 423 conta bloqueada, 429 excesso de tentativas |
| 3. Usar o token | access token válido | 401 token ausente, expirado ou revogado; 403 sem a role exigida |
| 4. Renovar | refresh token válido e ainda não usado | 401; reapresentar um refresh já usado revoga toda a família |
| 5. Logout | access token válido | 401 |

O fluxo de login, com as verificações na ordem em que acontecem:

![Fluxo de login: rate limit no Valkey, senha e bloqueio no PostgreSQL, emissão dos tokens](docs/diagramas/fluxo-login.svg)

O rate limit vem primeiro porque é a verificação mais barata: barra ataques antes de chegarem ao
banco e ao BCrypt, que é lento de propósito.

## 3. Sequência de eventos

Mensagens trocadas entre os componentes, em ordem no tempo, nos cinco fluxos principais.

![Diagrama de sequência: login, uso em outra API, refresh, logout e token antigo após logout](docs/diagramas/sequencia-eventos.svg)

- **Outras APIs não consultam a blacklist.** Um token de quem fez logout continua aceito por
  elas até expirar (no máximo 15 minutos). Se isso importar, a API precisa consultar o mesmo
  Valkey (seta tracejada "Blacklist (opcional)" do diagrama de contexto).
- **O access token não é salvo em lugar nenhum.** Ele vale por si, graças à assinatura RS256. Do
  refresh token, só o hash SHA-256 fica no banco.
