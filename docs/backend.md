# Portal do Cliente QWERTY

Portal em que os clientes da QWERTY acompanham projetos, revisam entregáveis com comentários ancorados e aprovam versões. As decisões do fundador ficam em [`docs/decisoes.md`](decisoes.md) e prevalecem sobre [`docs/arquitetura-mvp.md`](arquitetura-mvp.md).

## Estrutura do monorepo

| Pasta | Conteúdo |
|---|---|
| `backend/` | API REST `/api/v1` em Spring Boot 4.2 (Java 21), com PostgreSQL (JPA, Flyway e JdbcTemplate), MongoDB e Spring AI |
| `mobile/` | App Expo/React Native para Android e iOS (veja [`mobile/README.md`](../mobile/README.md)) |
| `docs/` | Arquitetura, decisões e ADRs |

## Pré-requisitos

- **JDK 21 ou mais novo**, com `JAVA_HOME` apontando para ele. O código é compilado com `--release 21`, então o bytecode e a API usados são os do Java 21 mesmo se o JDK do build for mais novo.
- Maven **não** é necessário, porque o Maven Wrapper (`mvnw`) baixa a versão certa.
- Para **rodar** a aplicação (profile `dev`): PostgreSQL em `localhost:5432`, banco `qwerty_portal`, e MongoDB em `mongodb://localhost:27017/qwerty_portal`.
- Para **rodar os testes**: nada além do JDK. Os testes usam H2 em modo PostgreSQL e um MongoDB embutido. Na primeira execução, o MongoDB embutido baixa cerca de 100 MB (`fastdl.mongodb.org`), que ficam em cache em `~/.embedmongo`.

## Comandos

Todos os comandos rodam dentro de `backend/` (Linux, com o Maven Wrapper `./mvnw`).

```bash
cd backend

# Build (compila, roda os testes e gera target/portal-backend-0.1.0-SNAPSHOT.jar)
./mvnw clean package

# Build sem testes
./mvnw clean package -DskipTests

# Todos os testes
./mvnw test

# Uma classe de teste
./mvnw test -Dtest=TenantIsolationTest

# Um único método de teste
./mvnw test -Dtest="TenantIsolationTest#usuarioDoClienteARecebe404NoProjetoDoClienteB"

# Rodar a API (profile dev, porta 8080), com as variáveis de backend/.env
./iniciar-api.sh
```

### Rodar tudo em container (API + PostgreSQL + MongoDB)

Na raiz do projeto:

```bash
cp .env.docker.example .env.docker   # troque todas as senhas e o JWT_SECRET (openssl rand -base64 48)
docker compose --env-file .env.docker up -d --build
curl http://localhost:8080/api/v1/ai/status   # 401 = API no ar (rota exige login)
```

O `docker-compose.yml` cria a role `qwerty_app` (só DML) na primeira subida e guarda os dados em volumes (`pgdata`, `mongodata`, `storage`).

### Criar o banco PostgreSQL local (uma vez)

```sql
CREATE DATABASE qwerty_portal;
```

O Flyway cria as tabelas ao subir a aplicação. Para a lista de variáveis de ambiente, veja [`backend/.env.example`](../backend/.env.example).

## Profiles e configuração

| Profile | Uso | PostgreSQL | MongoDB |
|---|---|---|---|
| `dev` (padrão) | Desenvolvimento local | `DB_URL`, com padrão `jdbc:postgresql://localhost:5432/qwerty_portal` | `MONGODB_URI`, com padrão `mongodb://localhost:27017/qwerty_portal` |
| `test` | Testes automatizados | H2 em memória (modo PostgreSQL) | Embutido (flapdoodle), em porta aleatória |
| `prod` | Produção | `DB_URL` obrigatória | `MONGODB_URI` obrigatória |

A IA é configurada com `AI_PROVIDER` (`none`, `openai` ou `anthropic`), `AI_MODEL` e a chave correspondente (`OPENAI_API_KEY` ou `ANTHROPIC_API_KEY`). Sem provedor, a aplicação sobe normalmente e `GET /api/v1/ai/status` responde `enabled: false`.

## API da fase 1

| Método | Rota | Quem pode usar |
|---|---|---|
| POST | `/api/v1/auth/login` | Público. Recebe `{email, password}` e devolve `{accessToken, tokenType, expiresIn, expiresAt}` |
| GET | `/api/v1/me` | Autenticado. Devolve o perfil, o cliente e os projetos vinculados, com a flag de aprovador |
| GET | `/api/v1/clients`, `/api/v1/clients/{id}` | Admin vê todos. Equipe vê os clientes dos seus projetos. Cliente vê só o próprio |
| POST | `/api/v1/clients` | Admin |
| GET | `/api/v1/projects`, `/api/v1/projects/{id}` | Admin vê todos. Os demais veem só os projetos em que foram incluídos. Fora disso, 404 |
| POST | `/api/v1/projects` | Admin |
| GET | `/api/v1/projects/{id}/members` | Quem enxerga o projeto |
| PUT / DELETE | `/api/v1/projects/{id}/members/{userId}` | Admin. O corpo do PUT é `{approver: bool}`, e há um único aprovador por projeto |
| POST | `/api/v1/clients/{id}/invitations` | Admin. Convida um usuário do cliente |
| POST | `/api/v1/staff/invitations` | Admin. Convida alguém da equipe (`STAFF` ou `ADMIN`) |
| POST | `/api/v1/invitations/accept` | Público. Recebe `{token, fullName, password}`. O convite é de uso único e vale 7 dias |
| GET | `/api/v1/ai/status` | Autenticado |

Os erros seguem o formato `application/problem+json`, com o campo `code` (`not_found`, `forbidden`, `validation_error` e outros).

## Fase 4: IA e download do arquivo final

As faturas e o Stripe foram removidos (dezembro de 2026): pagamentos são acertados com o cliente fora do app.

### Rotas novas

| Método | Rota | Quem pode usar |
|---|---|---|
| GET | `/api/v1/versions/{id}/download` | Cliente do projeto e equipe, só com a versão aprovada (antes: 409 `version_not_approved`). URL assinada e auditoria |
| POST | `/api/v1/versions/{id}/ai/summary` | Admin e equipe do projeto. Resume os ajustes abertos (notas internas entram) |
| POST / GET | `/api/v1/projects/{id}/ai/chat` | Quem vê o projeto. POST `{message}` pergunta; GET devolve o histórico do próprio usuário |

### Orçamento do projeto

Os serviços são vendidos por orçamento. Cada projeto pode ter um orçamento (opcional).

| Método | Rota | Quem pode usar |
|---|---|---|
| GET | `/api/v1/projects/{id}/budget` | Admin e cliente incluído no projeto. **Equipe (STAFF) recebe 404**. Projeto sem orçamento: 404 `budget_not_found` |
| PUT | `/api/v1/projects/{id}/budget` | Admin. Corpo `{amountCents, description, status: PROPOSTO\|APROVADO, approvedOn?, note?, expectedRevision?}`. Cada chamada grava uma **nova revisão** |

- A resposta traz a revisão vigente (`amountCents`, `approvedAmountCents`, `status`, `approvedOn`) e o histórico em `revisions`.
- Revisões ficam em `project_budget_revisions`, append-only no PostgreSQL (gatilho e REVOKE). Tipo da revisão: `INICIAL`, `REVISAO` (proposta ajustada), `APROVACAO` e `ADITIVO` (mudança depois de aprovado; o orçamento aprovado não volta a proposto: 422 `budget_already_approved`). Toda revisão gera um evento `project_budget` no `audit_log`.
- `expectedRevision` diferente da atual: 409 `budget_changed`. Nada mudou: 422 `budget_unchanged`.

### Ativar a IA

Sem provedor (`AI_PROVIDER=none`), os endpoints de IA respondem 503 `ai_disabled` e o app mostra um aviso amigável.

- **OpenAI:** gere a chave em https://platform.openai.com/api-keys (precisa de crédito em Billing). No `.env`: `AI_PROVIDER=openai` e `OPENAI_API_KEY=sk-...`. Modelo padrão: `gpt-4o-mini` (troque em `AI_MODEL`).
- **Anthropic:** gere a chave em https://console.anthropic.com/settings/keys (precisa de crédito em Billing). No `.env`: `AI_PROVIDER=anthropic` e `ANTHROPIC_API_KEY=sk-ant-...`. Modelo padrão: `claude-sonnet-4-5` (troque em `AI_MODEL`).

Com o provedor ligado, preencha também a chave: o Spring AI exige a chave do provedor escolhido para subir. Limites: `AI_LIMIT_PER_USER` chamadas por `AI_LIMIT_WINDOW` (padrão 30 por hora, em memória) e `AI_MAX_MESSAGE_CHARS` (padrão 1000).

O contexto enviado ao modelo é montado só com o que o usuário já vê (`AiProjectContext`): o cliente nunca recebe notas internas, etapas internas, rascunhos nem dados de outro projeto. O histórico fica no MongoDB (`ai_chat_messages`), por cliente, projeto e usuário.
