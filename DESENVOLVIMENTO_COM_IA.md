# Como este projeto foi desenvolvido com IA

Este projeto foi construído com um assistente de IA para código (Claude Code). A IA executou a
maior parte da digitação. As decisões, os requisitos e a validação ficaram comigo.

Este documento explica o fluxo de trabalho, os controles usados e mostra exemplos reais deste
repositório, inclusive o que deu errado.

> **Princípio central:** eu terceirizo trabalho para a IA, não responsabilidade. Tudo o que foi
> entregue eu preciso conseguir entender, explicar e defender.

---

## 1. Ponto de partida

O pedido inicial foi curto:

> Auth Service: Spring Security + OAuth2/JWT (login, refresh token, roles e `@PreAuthorize`);
> Redis (blacklist de tokens no logout e rate limiting no login); Liquibase no lugar do Flyway,
> para comparar os dois; testes com Testcontainers, Postgres e Redis reais. Java 25 LTS.

E uma exigência: **a IA deveria fazer perguntas até ter 98% de confiança** antes de escrever
código.

## 2. Fluxo de trabalho

```
perguntas → especificação → confirmação → TDD por funcionalidade → verificação manual → commit
```

| Etapa | O que a IA fez | O que eu fiz |
|---|---|---|
| Perguntas | 4 rodadas de perguntas de múltipla escolha, cada uma com uma opção recomendada e o trade-off das outras | Escolhi cada opção. Em algumas recusei a recomendação |
| Especificação | Consolidou as respostas numa especificação única (stack, endpoints, regras, testes) e disse o que tinha assumido sozinha (limites do rate limit e do bloqueio) | Pedi ajustes: TDD, só testes unitários, nomes `deve...` |
| TDD | Para cada funcionalidade: testes primeiro, execução falhando (red), implementação (green), execução passando | Acompanhei pelo plano de tarefas |
| Verificação manual | Subiu Postgres e Redis reais (depois Valkey) e exercitou cada fluxo com `curl`, conferindo também o banco e as chaves gravadas | Avaliei os achados |
| Commit | Um commit por funcionalidade, numa branch própria | Push e PR ficam comigo |

### Decisões que foram minhas, não da IA

- **Spring Boot 4.2 em vez de 4.0.** A IA recomendou a 4.0 nas perguntas. Ao gerar o projeto, ela
  consultou o Spring Initializr, viu que a versão atual era a 4.2.0, avisou que o suporte da 4.0
  terminava em breve e perguntou de novo. Escolhi a 4.2.
- **Liquibase em SQL formatado** em vez de YAML (a recomendação da IA), para a comparação com o
  Flyway ficar mais direta.
- **Só testes unitários.** O pedido original tinha Testcontainers. Quando pedi "apenas testes
  unitários", a IA apontou o conflito com o requisito original e com o TDD outside-in que eu tinha
  escolhido, e perguntou o que fazer. Mantive só unitários. A consequência está registrada na
  seção 5.
- **Funcionalidades além do pedido:** cadastro público, administração de roles, `/users/me` e
  bloqueio de conta por tentativas foram escolhas minhas numa pergunta de múltipla escolha.
- **Nome do pacote** `com.api.auth.service`, digitado por mim fora das opções sugeridas.
- **Somente open source.** Depois que a IA apontou as licenças do Liquibase 5 (FSL) e do Redis 8
  (AGPLv3/RSALv2/SSPLv1), decidi que a stack inteira deveria ter licenças aprovadas pela OSI. A
  IA testou as alternativas antes de perguntar (Liquibase 4.33.0 e Valkey 8 rodando todos os
  fluxos) e eu escolhi as duas. O custo aceito: a 4.33.0 não recebe mais correções.

### Números

- 25 perguntas de múltipla escolha ao longo do projeto, 16 delas antes de qualquer código.
- 95 testes unitários em 21 classes, todos com nome iniciado por `deve`
  (ex.: `deveRevogarAFamiliaInteiraQuandoTokenJaUsadoForReutilizado`).
- 51 classes de produção, 3 changesets Liquibase.
- Commits granulares numa branch própria: esqueleto, um por funcionalidade (usuário, login,
  refresh, logout, rate limit, controllers e segurança), documentação e a troca para open source.

## 3. Controles usados

| Área | Como foi feito |
|---|---|
| **Dependências** | Versões conferidas na hora no Spring Initializr e no Maven Central (compatibilidade do springdoc e do Bucket4j com o Boot 4.2). CVEs conferidas na base do OSV. Licenças lidas nos POMs |
| **Segredos** | Nenhum segredo versionado. Chaves `*.pem` no `.gitignore`. Credenciais de exemplo são fictícias |
| **Proteção de dados** | Testes e exemplos usam e-mails fictícios. Senhas e refresh tokens nunca são guardados em claro |
| **Git** | Trabalho numa branch (`feature/auth-service`), commits por funcionalidade, sem push |
| **Verificação** | Além dos testes, cada fluxo foi exercitado contra Postgres e Valkey reais, conferindo o estado gravado |

Este projeto **não** teve o conjunto de regras em `.claude/` (persona, segurança, padrões de
código, bloqueio de leitura de `.env` etc.) que uso no api-library. Os controles acima foram
aplicados por instrução na conversa, não por configuração. Portar essas regras é uma melhoria
pendente.

## 4. Problemas reais encontrados no caminho

**1. Um teste pegou uma mudança do Spring Security 7.** O teste do conversor de roles esperava
exatamente `ROLE_USER` e `ROLE_ADMIN`, mas recebeu também `FACTOR_BEARER`. O Spring Security 7
adiciona essa authority (parte do suporte a MFA). O comportamento do framework estava correto e a
expectativa do teste é que estava errada. O teste passou a filtrar as authorities `ROLE_*` e
continua exigindo exatamente as duas roles.

**2. A transação desfaria a contagem de falhas.** Uma senha errada termina em exceção, e a exceção
faria rollback da tentativa gravada, então o bloqueio nunca aconteceria. A IA previu isso no
desenho (`noRollbackFor`). Como os testes unitários não cobrem transações, a confirmação veio na
verificação manual: depois de 5 senhas erradas, o banco mostrava `failed_login_attempts = 5` e
`locked_until` preenchido.

**3. A verificação manual achou o que os testes unitários não acham:**
- Os erros 400 de validação diziam só "Invalid request content.", sem o campo. A IA adicionou o
  campo `errors` e mensagens em pt-BR, com teste antes.
- O jar empacotado não sobe o Docker Compose sozinho (o suporte do Spring Boot é só para dev).
  Ficou documentado no tutorial.
- Com os limites padrão, o rate limit por e-mail (5/min) barra a 6ª tentativa antes de o 423 do
  bloqueio aparecer. Ficou documentado.

**4. Licença do Liquibase.** Ao montar a tabela de stack, a IA leu a licença no POM e encontrou
FSL-1.1-ALv2: a partir da versão 5.0, o Liquibase deixou de ser open source no sentido OSI. O
Spring Boot 4.2 traz a 5.0.4 por padrão, então ninguém tinha escolhido essa licença
conscientemente. A versão foi fixada na 4.33.0 com TDD: primeiro o teste
`deveUsarLiquibase4ComLicencaApache` falhou com a 5.0.4, depois a versão foi fixada no `pom.xml`
e o teste passou. Ele protege a decisão contra uma atualização distraída. Detalhes em
[DEPLOY_PLANNING.md](DEPLOY_PLANNING.md#política-somente-open-source).

**5. Um defeito introduzido pela própria IA, pego na verificação visual.** Ao adicionar as
anotações do Swagger com um script, a IA usou uma f-string do Python que interpretou o `{id}` de
`@PutMapping("/{id}/roles")` como código e gravou `/<built-in function id>/roles`. Os 94 testes
passaram, porque os testes de controller chamam o método diretamente e não passam pelo
mapeamento HTTP. O defeito apareceu no screenshot do Swagger UI. Antes de corrigir, a IA escreveu
o teste `deveMapearAtualizacaoDeRolesEmAdminUsersIdRoles`, viu-o falhar com o caminho errado e só
então corrigiu. A rota foi conferida com uma chamada real (200). O defeito nunca chegou a um commit.

**6. O Swagger descrevia os erros com o tipo errado.** O springdoc associava o tipo de sucesso
(ex.: `TokenResponse`) a todas as respostas, inclusive 401 e 429, e copiava 401 e 403 para
endpoints públicos como o JWKS. A correção ficou num só lugar
(`ProblemDetailResponsesCustomizer`, com teste antes): erros passam a ser `ProblemDetail` em
`application/problem+json`, e cada endpoint lista só as respostas que pode dar.

## 5. Transparência: onde o processo não seguiu a regra

- **O "red" do TDD foi, na maioria, erro de compilação.** Os testes de cada funcionalidade foram
  escritos em lote e só então implementados, e não um teste por vez com uma falha de asserção
  própria.
- **A proteção HTTP não tem teste automatizado.** Os controllers são testados chamando os métodos
  diretamente. O teste de `@PreAuthorize` só confere que a anotação está lá. Mapeamento de rotas,
  filtros de segurança, Liquibase e Valkey foram verificados manualmente. Essa é a consequência
  direta de não ter testes de integração.
- **Edições em lote por script são arriscadas.** O defeito do item 5 da seção 4 veio de uma
  substituição de texto feita sem revisar o resultado. Mapeamentos HTTP não tinham teste.
- **O acesso ao Valkey é mockado nos testes da blacklist** (`StringRedisTemplate`). O rate limiter usa buckets reais do Bucket4j em
  memória, mas a integração com o Valkey só foi verificada manualmente.
- **Uma melhoria entrou sem eu pedir:** o detalhamento dos erros de validação (item 3 acima). Foi
  feita com teste e está registrada no commit, mas não passou pela especificação.
- **A recomendação inicial de versão estava desatualizada** (Spring Boot 4.0). Foi corrigida
  porque a IA consultou a fonte antes de gerar o projeto, e não depois.

Eu decido se cada desvio é aceitável ou se precisa de correção. Esse é o papel da validação
humana.
