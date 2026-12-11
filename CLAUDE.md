# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## O que é

Portal do Cliente QWERTY: app interno em que os clientes da agência QWERTY acompanham projetos, comentam em vídeos e layouts no ponto exato e aprovam entregas com 1 clique. Pagamentos e cobranças são acertados com o cliente fora do app. É um monorepo com:

- `backend/`: API REST `/api/v1` em Spring Boot 4.2 (Java 21).
- `mobile/`: app Expo/React Native para Android e iOS, usado pelo admin, pela equipe e pelos clientes.
- `docs/`: documentos de arquitetura e decisões.

**Leia `docs/decisoes.md` antes de mudar escopo ou arquitetura.** Ele prevalece sobre `docs/arquitetura-mvp.md`, que ainda descreve a stack antiga (Next.js e Supabase) mas continua sendo a referência para:

- o modelo de dados;
- o contrato da API (seção 4);
- a matriz de permissões;
- o roadmap S0–S7.

Os ADRs ficam em `docs/adr/`. A documentação e os textos do app são em português do Brasil.

## Comandos

### Backend (dentro de `backend/`)

O Maven não é instalado: o projeto usa o wrapper `./mvnw`.

```bash
./mvnw test                                   # todos os testes (H2 + Mongo embutido, sem serviços externos)
./mvnw test -Dtest=TenantIsolationTest        # uma classe
./mvnw test -Dtest="TenantIsolationTest#usuarioDoClienteARecebe404NoProjetoDoClienteB"  # um método
./mvnw clean package                          # build do jar
./iniciar-api.sh                              # API na porta 8080, profile dev, com as variáveis do .env
```

O Spring **não** lê `backend/.env` sozinho: o `iniciar-api.sh` exporta as variáveis dele antes de chamar `./mvnw spring-boot:run`. O arquivo contém segredos locais, então nunca exiba os valores nem faça commit dele.

As variáveis disponíveis estão em `backend/.env.example`. O banco usa duas credenciais: `DB_*` (role `qwerty_app`, só DML, usada pela API) e `FLYWAY_*` (dono das tabelas, usado pelas migrations). Veja `docs/banco-de-dados.md`.

### Mobile (dentro de `mobile/`)

```bash
npm test                              # Jest + React Native Testing Library
npx jest __tests__/pin.test.ts        # um arquivo
npx jest -t "nome do teste"           # um teste pelo nome
npm run typecheck                     # tsc --noEmit
npm run doctor                        # expo-doctor
npm run start:mock                    # app com backend em memória (perfis de demo, senha qwerty123)
```

Siga `mobile/AGENTS.md`:

- O Expo muda a cada SDK. Consulte a documentação da versão instalada (SDK 58) em vez de confiar na memória.
- Adicione dependências com `npx expo install`.
- Nunca edite `ios/` nem `android/` à mão.

## Ambiente local (Linux Mint)

- Java 21 (OpenJDK) em `/usr/bin/java`.
- Node.js instalado pelo nvm em `~/.nvm` (sem sudo). Em um shell novo: `. ~/.nvm/nvm.sh`. O `mobile/iniciar-app.sh` já faz isso.
- `./liberar-rede.sh` libera as portas 8080 (API) e 8081 (Expo) no ufw, só para a rede local, para o celular conectar.
- PostgreSQL e MongoDB: rode pelo `docker-compose.yml` da raiz (veja "Deploy em container"), ou instale os serviços locais. A API conecta como `qwerty_app` (sem posse das tabelas); o Flyway, como o dono das tabelas.
- No profile dev, os arquivos de entregáveis ficam em `backend/var/storage` (fora do git).
- Os testes não podem depender de Testcontainers: usam H2 e Mongo embutido.

## Deploy em container

- `backend/Dockerfile`: build em duas etapas (JDK + Maven wrapper, depois só JRE), roda sem root, profile `prod`, arquivos em `/app/storage` (volume).
- `docker-compose.yml` (raiz): API + PostgreSQL 18 + MongoDB 8. Na primeira subida, `backend/docker/postgres-init.sh` cria a role da API com `backend/db/criar-role-da-aplicacao.sql`.
- Variáveis: copie `.env.docker.example` para `.env.docker` (ignorado pelo git) e troque todas as senhas e o `JWT_SECRET`. Suba com `docker compose --env-file .env.docker up -d --build`.

## Arquitetura

### Persistência dividida em três

1. **JPA + Flyway:** entidades principais (clientes, usuários, projetos, vínculos, convites, etapas, entregáveis, versões e revisões do orçamento).
   - `project_budget_revisions` também é append-only no PostgreSQL (gatilho em `V7_1` e REVOKE no callback), mas é lida e gravada por JPA (`@Immutable`). Correção = nova revisão.
2. **JdbcTemplate:** as tabelas append-only `approvals` e `audit_log`.
   - O banco bloqueia UPDATE e DELETE com gatilho e REVOKE.
   - Nunca escreva código que altere ou apague linhas dessas tabelas.
   - Correções entram como novos registros.
3. **Spring Data MongoDB:** comentários ancorados, threads, feed de atividades e histórico do assistente de IA (`ai_chat_messages`, por cliente, projeto e usuário).
   - Âncora de vídeo: timecode em ms, dentro da duração da versão.
   - Âncora de imagem: x/y normalizados de 0 a 1.
   - O id do comentário é um UUID em texto (entra no `audit_log`).
   - O feed (`ActivityFeedService`) é visão derivada: é gravado depois do commit e a fonte de verdade é o `audit_log`. Eventos visíveis ao cliente nunca levam texto de nota interna.
4. **Arquivos:** atrás de `StorageProvider` (imagem; no dev também vídeo) e `VideoProvider` (`VIDEO_PROVIDER=local` ou `cloudflare-stream`, este ainda um esqueleto).
   - No dev, o disco local é servido pela própria API em `GET /api/v1/media` com URL assinada (HMAC, 5 min para imagem e 2 h para vídeo, com Range). Assinatura inválida ou expirada devolve 404.
   - O SHA-256 é calculado pelo servidor durante o upload. Versão é imutável: para corrigir, sobe-se outra.

### Migrations

- As migrations em `db/migration/common` rodam no H2 dos testes e no PostgreSQL.
- As tabelas `invoices` e `webhook_events` (e a coluna `clients.stripe_customer_id`) continuam nas migrations `V6`, `V7` e `V8`, mas o código não as usa mais: as faturas e o Stripe saíram do app. Não apague nem edite migrations já aplicadas; para remover as tabelas, crie uma migration nova.
- O que é só do PostgreSQL (gatilhos, REVOKE, índices parciais) fica em `db/migration/postgresql`. Esses arquivos **não rodam nos testes**, então valide-os também subindo a API no profile `dev`.
- O callback `afterMigrate__privilegios_da_aplicacao.sql` (só PostgreSQL) concede os privilégios da role da aplicação a cada subida.

### Isolamento entre clientes

O isolamento é a regra mais importante do sistema e é feito no backend, sem RLS (veja `docs/adr/0001`).

- Todo acesso a dados de projeto passa pelo `ProjectAccessService`:
  - o ADMIN vê tudo;
  - STAFF e CLIENT veem só os projetos em que estão em `project_members`;
  - o CLIENT fica restrito também ao próprio `client_id`.
- Um recurso fora do alcance devolve **404, e não 403**, com resposta idêntica à de um recurso inexistente.
- FKs compostas impedem, no banco, vincular dados entre clientes.
- As consultas ao Mongo sempre filtram por `clientId`.
- Recursos filhos de projeto (entregável, versão, comentário) são carregados por `DeliverableAccess`, que passa pelo `ProjectAccessService`. Para o cliente, rascunho (`DRAFT`), entregável sem versão publicada, etapa interna e nota interna respondem 404 e nunca aparecem em listas.
- Todo endpoint novo precisa de teste de isolamento no estilo de `TenantIsolationTest` e `ReviewIsolationTest`.

### Papéis e aprovação

- Os papéis são `ADMIN`, `STAFF` e `CLIENT`.
- O aprovador é uma flag por projeto (`project_members.is_approver`): só um por projeto, e só um usuário CLIENT.
- Só o aprovador designado aprova (outros recebem 403 `not_approver`).
- A aprovação usa `Idempotency-Key` (obrigatória): a mesma chave devolve o mesmo registro. O mobile segura o envio por 5 s para permitir "desfazer".
- Ordem das regras em `ApprovalService`: acesso (404), aprovador (403), chave já usada (replay), versão atual (409 `version_not_current`), em revisão (409 `already_approved` / `version_not_in_review`), ajustes abertos sem `acknowledgedOpenComments` (422 `open_comments_pending`, com `openCommentsCount`).
- Ajuste aberto = comentário original visível ao cliente com status `OPEN` ou `IN_PROGRESS`. Nota interna não conta.
- Status e responsável do ajuste: só ADMIN/STAFF com acesso ao projeto.

### Segurança

- O JWT é HS256, emitido pelo próprio backend.
- O usuário é relido do banco a cada requisição, então um usuário desativado perde o acesso na hora.
- Os erros seguem o formato `application/problem+json`, com o campo `code`.
- Login tem limite de tentativas em memória, por IP e por e-mail (`LOGIN_LIMIT_*`): 429 `rate_limited` com `Retry-After`. Com várias instâncias, mover para Redis.

### Orçamento do projeto

- Pacote `budget`: `BudgetRevision` (JPA `@Immutable`), `BudgetService`, `BudgetController`. O orçamento vigente é a revisão de maior número; projeto sem revisão não tem orçamento (tudo funciona como antes).
- Quem vê: ADMIN todos; CLIENT dos projetos em que está incluído (via `ProjectAccessService`); **STAFF recebe 404**. Escrita só ADMIN (CLIENT com acesso recebe 403).
- `PUT /projects/{id}/budget` sempre grava uma nova revisão (`INICIAL`, `REVISAO`, `APROVACAO` ou `ADITIVO`) e um evento `project_budget` no `audit_log` com antes e depois. Aprovado não volta a proposto (422 `budget_already_approved`); `expectedRevision` desatualizada ou corrida no número da revisão = 409 `budget_changed`; sem mudança = 422 `budget_unchanged`.
- O orçamento não tem totais de faturas (faturado, pago, saldo): a cobrança é acertada fora do app.
- O orçamento não entra no feed de atividades (a equipe vê o feed interno e não pode ver valores) nem no contexto da IA.

### IA

- Spring AI, com o provedor escolhido por `AI_PROVIDER` (`none`, `openai` ou `anthropic`) e as chaves só em variáveis de ambiente. Na Anthropic o padrão é `claude-opus-5-5` (`AI_MODEL`, `AI_MAX_TOKENS`); não configure `temperature`/`top_p` (a API recusa). Resposta vazia do modelo vira 502 `ai_provider_error`. Sem provedor, os endpoints respondem 503 `ai_disabled`.
- `AiAssistantService.complete` é o único ponto que chama o `ChatModel`. Erros do provedor viram 502 `ai_provider_error`.
- O contexto do assistente é montado por `AiProjectContext` só com o que o usuário vê: cliente sem notas internas, etapas internas, rascunhos nem outros projetos. O system prompt proíbe inventar prazos e valores.
- O resumo de ajustes (`/versions/{id}/ai/summary`) é só da equipe e inclui notas internas.
- Limite por usuário em memória (`AiRateLimiter`, `AI_LIMIT_*`) e tamanho máximo da pergunta (`AI_MAX_MESSAGE_CHARS`, 400 `message_too_long`).
- Nos testes, use `support/FakeExternalServices` (`RecordingChatModel` grava os prompts) com `@Import`. Nunca chame a API real.

### Mobile

- **Rotas:** o Expo Router fica em `src/app`. Os guards por papel ficam em `src/app/_layout.tsx` (`Stack.Protected`): `/equipe` para ADMIN e STAFF, `/cliente` para CLIENT.
- **Regras puras:** ficam em `src/domain` (aprovação, pin, timecode, threads e validação de âncora em `comments.ts`, zoom, leitura de valores e datas em `parse.ts`, download final em `download.ts`, IA em `ai.ts`) e são onde os testes se concentram.
- **Início e painel:** a aba de projetos (`ProjectListScreen`) tem o card "Olá" com números, atalhos redondos (`ShortcutButton`), um botão por projeto e cartões em degradê por tipo de serviço (`ProjectCard`, cores em `domain/metrics.ts`). A aba "Painel" (rota `/equipe/rendimentos`, `MetricsScreen`) só aparece para ADMIN e mostra clientes, projetos, orçamentos, aprovações e avaliação. A avaliação do app fica na aba Conta (`RateAppCard`).
- **Orçamento no app:** `BudgetCard` no detalhe do projeto (só ADMIN e CLIENT, `canSeeBudget`), com valor, status e histórico de revisões; regras puras em `domain/budget.ts` (validação e rótulos).
- **Sem faturas nem pagamentos:** a cobrança é acertada fora do app. O download e compartilhamento de arquivos fica em `features/files/share.ts`.
- **API:** `src/api` tem o cliente HTTP, os tipos do contrato (espelham os DTOs do backend: camelCase e enums em MAIÚSCULAS), os hooks do TanStack Query e o backend mock (`src/api/mock`).
  - O mock reproduz as regras de acesso do backend. Mantenha os dois coerentes.
  - O modo mock é ligado por `EXPO_PUBLIC_USE_MOCK`.
- **Sessão:** fica no Zustand, com o JWT no `expo-secure-store`.
- **Marca:** as artes-fonte ficam em `design/` (SVG). Os PNGs do app (ícone, ícone adaptativo do Android, splash, favicon, `assets/brand/simbolo.png` e os fundos do login) são gerados a partir delas com o Edge headless; ao mudar a arte, gere os PNGs de novo. O logo no app é o componente `Wordmark` (`inverse` para fundo azul).
- **Visual:** o fundo padrão (`AppBackground`, PNGs `fundo-app-*`) é aplicado pelos navegadores via `screenLayout` (Stack raiz e `AreaTabs`); as telas não pintam fundo próprio. Barra superior e abas usam `colors.chrome`/`onChrome` (azul no claro, preto no escuro). Degradês ficam em `colors.gradients` como CSS `linear-gradient` na prop `backgroundImage` (nativa no RN 0.88, sem biblioteca), sempre com `backgroundColor` de reserva. O mascote do assistente é o Digazinho (`Mascot`, arte em `design/mascote/`).
- **Variáveis `EXPO_PUBLIC_*`:** ficam visíveis dentro do app, então nunca coloque segredos nelas.

## Rotas da API

Todas em `/api/v1`, com Bearer, exceto `/media`.

### Fase 3

| Rota | Quem |
|---|---|
| `GET /projects/{id}/stages` | todos com acesso (cliente só vê `clientVisible`) |
| `POST /projects/{id}/stages`, `POST /projects/{id}/stages/template`, `PUT /projects/{id}/stages/order`, `PATCH` e `DELETE /stages/{id}` | ADMIN/STAFF |
| `GET /projects/{id}/activity?limit=` | todos com acesso (cliente só eventos visíveis a ele) |
| `GET /projects/{id}/deliverables` | todos (cliente: só com versão publicada; `latestVersion*` só para a equipe) |
| `POST /projects/{id}/deliverables` | ADMIN/STAFF (`IMAGE` ou `VIDEO`; PDF fica para depois) |
| `GET /deliverables/{id}/versions`, `GET /deliverables/{id}/approvals` | todos com acesso |
| `POST /deliverables/{id}/versions` (multipart `file`, `changeNotes`, `durationMs` obrigatório em vídeo, `fps`, `width`, `height`) | ADMIN/STAFF; nasce `DRAFT` |
| `POST /versions/{id}/publish` | ADMIN/STAFF; a anterior vira `SUPERSEDED` |
| `GET /versions/{id}`, `GET /versions/{id}/playback` | todos com acesso (cliente: 404 em rascunho) |
| `GET /versions/{id}/comments`, `POST /versions/{id}/comments` (com `parentId` vira resposta) | todos com acesso; `INTERNAL` só equipe |
| `PATCH /comments/{id}/status` (`status`, `assigneeId?`) | ADMIN/STAFF |
| `POST /versions/{id}/decision` (header `Idempotency-Key`) | aprovador designado |
| `GET /media?k&t&e&s` | público, com URL assinada |

### Fase 4

| Rota | Quem |
|---|---|
| `GET /versions/{id}/download` | quem vê a versão, só `APPROVED` (409 `version_not_approved`); URL assinada + auditoria |
| `POST /versions/{id}/ai/summary` | ADMIN/STAFF com acesso |
| `POST /projects/{id}/ai/chat` (`{message}`), `GET /projects/{id}/ai/chat` (histórico do próprio usuário) | todos com acesso ao projeto |

### Orçamento

| Rota | Quem |
|---|---|
| `GET /projects/{id}/budget` | ADMIN e CLIENT do projeto; STAFF 404; sem orçamento 404 `budget_not_found` |
| `PUT /projects/{id}/budget` (`amountCents`, `description`, `status`, `approvedOn?`, `note?`, `expectedRevision?`) | ADMIN; grava nova revisão |

### Cadastro e convite

| Rota | Quem |
|---|---|
| `POST /clients`, `POST /projects` | ADMIN (no app: `/projeto/novo`, que cadastra o cliente novo se preciso) |
| `POST /clients/{id}/invitations` (`email`, `projectId?`, `approver?`) | ADMIN; devolve `acceptToken` (só na criação). Com `projectId` (migration `V9`), quem aceita já entra no projeto, e como aprovador se `approver` |
| `POST /invitations/accept` (`token`, `fullName`, `password` ≥ 10) | público; no app, "Tenho um convite" (`/convite`), que entra logo em seguida |

Sem e-mail transacional, o admin manda o código pelo WhatsApp (botão de compartilhar no `InviteCard`).

### Painel e avaliação

| Rota | Quem |
|---|---|
| `GET /admin/metrics` | só ADMIN (STAFF e CLIENT 404). Agregados por SQL de leitura em `AdminMetricsService` (clientes, projetos por status, orçamentos aprovados, aprovações, avaliação do app) |
| `GET` e `PUT /app-rating` (`score` 1–5, `comment?`) | qualquer usuário, só a própria avaliação (uma por usuário, tabela `app_ratings`, migration `V8`) |

`POST /projects` aceita `applyTemplate` (padrão `true`) e cria as etapas do tipo de serviço (`StageTemplates`). `ProjectResponse` traz `pmName`, `clientName` e `progressPct` (etapas concluídas sobre o total; `null` sem etapas).

## Estado atual

- Fases 1 (identidade e tenancy), 2 (base do app) e 3 (etapas, entregáveis, comentários ancorados e aprovação, com o app ligado ao backend real) estão prontas.
- Orçamento do projeto pronto (migrations `V7` e `V7_1`): revisões com aditivos.
- Fase 4 pronta: IA (resumo de ajustes e assistente por projeto) e download do arquivo aprovado.
- Dezembro de 2026: faturas, Stripe (cartão, boleto e Pix), NFS-e e o painel de recebimentos foram removidos do backend e do app, por decisão do fundador: pagamentos são acertados com o cliente fora do app.
- Pendências conhecidas: e-mails transacionais (nova versão, convite), upload tus e webhook do Cloudflare Stream, comentários em PDF, pinch-to-zoom, limites em memória (login e IA) que precisam de Redis com várias instâncias.
