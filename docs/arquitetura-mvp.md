# Portal de Clientes QWERTY: arquitetura e plano técnico do MVP

> Documento de planejamento, sem código implementado. Repositório-alvo: `C:\Users\Mestre da Obra\building apps\Projectapp1` (conferido: está vazio).
> Data: dezembro de 2026. Os preços citados são aproximados e precisam ser confirmados antes da contratação.

---

## 1. Resumo executivo

1. É um portal web em que as empresas clientes da QWERTY acompanham projetos, revisam entregáveis com comentários presos a um ponto (timecode no vídeo, x/y na imagem), aprovam versões com 1 clique e baixam faturas.
2. Stack: **Next.js + TypeScript** na Vercel, **Supabase** (Postgres + Auth + Storage, região São Paulo) e **Cloudflare Stream** para upload e streaming de vídeo. E-mail pelo **Resend**. PDF de fatura enviado ou gerado e guardado sem alteração posterior.
3. Multi-tenant com **coluna `client_id` + Row Level Security** em todas as tabelas de dados de cliente, FKs compostas que impedem referência cruzada entre clientes e storage com caminho prefixado pelo cliente. **Toda query de dado de cliente é filtrada por tenant no banco, e não só na aplicação.**
4. As aprovações e a trilha de auditoria são append-only. A aprovação guarda o SHA-256 do arquivo aprovado, o número da versão, o usuário, a data e hora, o IP e o user-agent.
5. MVP em cerca de 12 a 14 semanas com 1 dev fullstack, ou 8 a 9 semanas com 2. O gateway brasileiro (**Asaas**: Pix, boleto e NFS-e) entra na fase 2. No MVP a fatura é cadastrada pela equipe com o PDF.

---

## 2. Stack recomendada

| Camada | Escolha | Justificativa curta |
|---|---|---|
| Frontend + BFF | **Next.js (App Router) + TypeScript + Tailwind + shadcn/ui** | Um repositório e uma linguagem. Server Components buscam dados com a sessão do usuário. Route Handlers expõem a API REST `/api/v1`. |
| Hospedagem web | **Vercel** | Deploy por PR com preview, custo baixo no início. A alternativa é Cloudflare Pages ou um container em qualquer cloud, já que o Next.js não depende da Vercel. |
| Banco | **Supabase Postgres** (região `sa-east-1`, São Paulo) | Postgres puro com RLS nativa. A região ajuda na LGPD e na latência. Backups diários no plano Pro. |
| Autenticação | **Supabase Auth** | Magic link para o cliente (menos atrito) e senha + MFA TOTP para a equipe. O JWT já chega ao Postgres (`auth.uid()`), e isso alimenta a RLS. |
| Acesso a dados | **supabase-js com a sessão do usuário** (RLS sempre aplicada) + **funções SQL (RPC)** para operações transacionais (aprovar, publicar versão) + tipos gerados pelo CLI | Evita o principal risco de vazamento: um ORM conectado como superusuário que ignora a RLS. A chave `service_role` só aparece em webhooks e jobs, isolada num único módulo. |
| Vídeo | **Cloudflare Stream** | Upload direto do navegador para o Stream (tus, retomável, arquivos de vários GB) sem passar pelo nosso servidor. Transcodificação, HLS adaptativo, URLs assinadas e download MP4. Custo aproximado: US$ 5 por 1.000 minutos armazenados e US$ 1 por 1.000 minutos assistidos. As alternativas são **Mux** (mais recursos, mais caro) e **Bunny Stream** (mais barato, ecossistema menor). |
| Arquivos (imagens, layouts, PDFs, faturas) | **Supabase Storage** (buckets privados, upload retomável) | A mesma RLS protege os objetos e o acesso é por URL assinada de vida curta. |
| Masters de vídeo (fase 2) | **Cloudflare R2** | Sem custo de egress. É onde o cliente baixa o arquivo master (ProRes ou 4K) da versão aprovada. |
| PDF de fatura | MVP: **upload do PDF** (fatura ou NFS-e emitida fora). Opcional: geração com `@react-pdf/renderer` | O PDF é gravado uma vez, com SHA-256, e nunca é regerado. O documento fiscal não pode mudar depois de emitido. |
| Pagamento | **Fase 2: Asaas** | Gateway brasileiro com boleto, Pix e cartão, cobrança recorrente, **emissão de NFS-e** e webhooks. O Stripe tem Pix e boleto no Brasil, mas não emite NFS-e e o foco dele é cartão internacional. Para uma agência B2B brasileira o Asaas cobre melhor o fluxo fiscal. Confirmar a tabela de taxas atual. |
| E-mail transacional | **Resend** + React Email | Templates em TSX no mesmo repositório e free tier suficiente para o MVP. |
| Jobs e webhooks | Route Handlers + tabela `webhook_events` (idempotência). Fase 2: **Inngest** ou **Trigger.dev** se surgirem retries e agendamentos | Evita fila própria no MVP. |
| Rate limiting | **Upstash Redis** + `@upstash/ratelimit` | Serverless e barato. Aplicar em login, convites, comentários e aprovações. |
| Observabilidade | **Sentry** (erros) + logs da Vercel e do Supabase | O free tier atende. |
| Testes | **Vitest** (unidade), **pgTAP** (testes de RLS no banco), **Playwright** (E2E) | Os testes de isolamento entre tenants são obrigatórios no CI. |

**Custo mensal estimado no MVP:** Supabase Pro (~US$ 25) + Vercel Pro (~US$ 20 por membro) + Stream (~US$ 5 a 30, conforme o volume) + Resend (US$ 0 a 20) + Sentry/Upstash (US$ 0) ≈ **US$ 70 a 120 por mês**. O PITR do Supabase (~US$ 100 por mês) fica para quando houver muitos clientes ativos.

---

## 3. Modelo de dados multi-tenant

### 3.1 Conceitos

- **Tenant = empresa cliente** (tabela `clients`). A QWERTY é o operador único e não vira tenant. Decisão: **não** criar `agency_id` agora. Se um dia o produto for vendido para outras agências, entra uma camada `agencies` acima de `clients` (ver decisões em aberto).
- **Usuários** de dois tipos:
  - `staff` (equipe QWERTY), com papel global: `admin`, `pm` (gestor de projeto) ou `producer` (produtor).
  - `client` (usuário do cliente), com papel **por empresa** em `client_memberships`: `client_admin`, `client_reviewer` ou `client_billing`.
- **Entregável** é o item lógico (ex.: "Vídeo institucional 60s"). **Versão** é cada arquivo enviado (v1, v2, v3...). Comentários e aprovações sempre apontam para uma **versão específica**.
- **Pedido de ajuste** é o comentário raiz de uma thread, que tem status (`open`, `in_progress`, `resolved`, `wont_fix`) e responsável. As respostas não têm status.

### 3.2 Convenções aplicadas a todas as tabelas

- PK `id uuid default gen_random_uuid()`. A exceção é `audit_log`, que usa `bigint identity`.
- Toda tabela com dado de cliente tem **`client_id uuid not null`**, inclusive as tabelas filhas, que recebem o valor denormalizado. Assim a RLS fica simples e rápida, sem joins.
- **FKs compostas** `(client_id, parent_id) → parent(client_id, id)` impedem que um comentário do cliente A aponte para uma versão do cliente B, mesmo com bug na aplicação. Para isso cada tabela pai tem `unique (client_id, id)`.
- Auditoria de linha: `created_at timestamptz default now()`, `updated_at` (atualizado por trigger) e `created_by uuid references profiles`.
- Soft delete com `deleted_at timestamptz` em `clients`, `client_memberships`, `projects`, `project_stages`, `deliverables` e `comments`. **Não existe** em `approvals`, `audit_log` e `invoices`, que são imutáveis ou canceladas por status.
- Os índices **sempre começam por `client_id`**. Índices parciais `where deleted_at is null` nas listagens.
- Valores monetários ficam em `bigint` de centavos (`amount_cents`), sempre em BRL.
- Coordenadas são **normalizadas de 0 a 1** em relação às dimensões originais do arquivo, para resistir a zoom, responsividade e telas diferentes. Tempo é guardado em **milissegundos** e o `fps` da versão serve para exibir no formato `HH:MM:SS:FF`.

### 3.3 Diagrama ER

```mermaid
erDiagram
    clients ||--o{ client_memberships : "tem"
    profiles ||--o{ client_memberships : "participa"
    clients ||--o{ invitations : "convida"
    clients ||--o{ projects : "possui"
    profiles ||--o{ projects : "gerencia (pm_id)"
    projects ||--o{ project_members : "aloca equipe"
    profiles ||--o{ project_members : "alocado"
    projects ||--o{ project_stages : "etapas"
    profiles ||--o{ project_stages : "responsável"
    projects ||--o{ deliverables : "entregáveis"
    project_stages ||--o{ deliverables : "agrupa (opcional)"
    deliverables ||--o{ deliverable_versions : "versões"
    deliverable_versions ||--o{ comments : "comentários ancorados"
    comments ||--o{ comments : "respostas (parent_id)"
    deliverable_versions ||--o{ approvals : "decisões"
    profiles ||--o{ approvals : "decide"
    clients ||--o{ invoices : "faturas"
    projects ||--o{ invoices : "opcional"
    invoices ||--o{ invoice_items : "itens"
    clients ||--o{ audit_log : "eventos"
    profiles ||--o{ notifications : "recebe"

    clients {
        uuid id PK
        text name
        text legal_name
        text cnpj
        text billing_email
        text status
        text asaas_customer_id
        timestamptz deleted_at
    }
    profiles {
        uuid id PK "= auth.users.id"
        text full_name
        text email
        text user_type "staff|client"
        text staff_role "admin|pm|producer|null"
        bool is_active
    }
    client_memberships {
        uuid id PK
        uuid client_id FK
        uuid user_id FK
        text role "client_admin|client_reviewer|client_billing"
    }
    projects {
        uuid id PK
        uuid client_id FK
        text code
        text name
        text service_type
        text status
        uuid pm_id FK
        date due_date
    }
    project_stages {
        uuid id PK
        uuid client_id FK
        uuid project_id FK
        text name
        int position
        text status
        uuid owner_id FK
        date due_date
    }
    deliverables {
        uuid id PK
        uuid client_id FK
        uuid project_id FK
        text title
        text media_kind "video|image|pdf"
        text review_status
        uuid current_version_id FK
        uuid approved_version_id FK
    }
    deliverable_versions {
        uuid id PK
        uuid client_id FK
        uuid deliverable_id FK
        int version_number
        text processing_status
        text review_status
        text stream_uid
        text storage_path
        text sha256
        int duration_ms
        numeric fps
        int width
        int height
    }
    comments {
        uuid id PK
        uuid client_id FK
        uuid version_id FK
        uuid parent_id FK
        uuid author_id FK
        text body
        text visibility "client|internal"
        text anchor_type "none|timecode|point|region"
        int time_ms
        numeric x
        numeric y
        text status
        uuid assignee_id FK
    }
    approvals {
        uuid id PK
        uuid client_id FK
        uuid version_id FK
        text decision
        uuid decided_by FK
        timestamptz decided_at
        text asset_sha256
        inet ip
    }
    invoices {
        uuid id PK
        uuid client_id FK
        uuid project_id FK
        text number
        bigint amount_cents
        date due_date
        text status
        text pdf_path
        text pdf_sha256
    }
    audit_log {
        bigint id PK
        uuid client_id
        uuid actor_id
        text entity_type
        uuid entity_id
        text action
        jsonb before
        jsonb after
        timestamptz occurred_at
    }
```

### 3.4 Tabelas em detalhe

#### `clients` (tenant)
| Coluna | Tipo | Notas |
|---|---|---|
| id | uuid PK | |
| name | text not null | Nome fantasia |
| legal_name, cnpj | text | `cnpj` é unique quando não nulo |
| billing_email | citext | Recebe as faturas |
| status | text | `active`, `inactive` |
| asaas_customer_id | text null | Fase 2 |
| logo_path | text null | |
| created_at, updated_at, created_by, deleted_at | | |

Índices: `unique (cnpj) where deleted_at is null` e `(name) where deleted_at is null`.

#### `profiles` (1:1 com `auth.users`)
| Coluna | Tipo | Notas |
|---|---|---|
| id | uuid PK FK `auth.users` | |
| full_name, email | text / citext | |
| user_type | text | `staff` ou `client` |
| staff_role | text null | `admin`, `pm` ou `producer`. Check: preenchido somente se `user_type = 'staff'` |
| is_active | bool default true | Desativar corta o acesso imediatamente, porque as funções de RLS checam esse campo |
| mfa_required | bool | true para staff |
| last_seen_at | timestamptz | |

O usuário não pode alterar `user_type` nem `staff_role` do próprio perfil. A policy de update só deixa mudar `full_name` e o avatar. Um trigger bloqueia o resto.

#### `client_memberships`
| Coluna | Tipo | Notas |
|---|---|---|
| id | uuid PK | |
| client_id | uuid FK | |
| user_id | uuid FK profiles | |
| role | text | `client_admin` (tudo, inclusive convidar e ver faturas), `client_reviewer` (projetos, comentar, aprovar), `client_billing` (só faturas e status dos projetos) |
| invited_by, accepted_at, deleted_at | | |

Índices: `unique (client_id, user_id) where deleted_at is null` e `(user_id)`, este último usado pela RLS.

#### `invitations`
`id, client_id null (null = convite para staff), email citext, role, token_hash text unique, expires_at, accepted_at, invited_by, created_at`. Guardar só o hash do token. O token expira em 7 dias e é de uso único.

#### `projects`
| Coluna | Tipo | Notas |
|---|---|---|
| id, client_id | uuid | `unique (client_id, id)` para as FKs compostas |
| code | text | Ex.: `QW-2026-014`, `unique` |
| name, description | text | |
| service_type | text | `video`, `website`, `app`, `marketing`, `ai_chatbot`, `other` |
| status | text | `planning`, `in_progress`, `in_review`, `on_hold`, `completed`, `canceled` |
| pm_id | uuid FK profiles (staff) | Responsável visível ao cliente |
| start_date, due_date, completed_at | date / timestamptz | |
| progress_pct | smallint | Calculado pelas etapas (trigger) ou manual |
| audit cols + deleted_at | | |

Índices: `(client_id, status) where deleted_at is null`, `(client_id, due_date)` e `(pm_id)`.

#### `project_members` (alocação da equipe interna)
`project_id, client_id, user_id (staff), role_in_project text, created_at`. PK `(project_id, user_id)`. FK composta `(client_id, project_id)`. Índices `(user_id)` e `(client_id, project_id)`. Define quais projetos o **produtor** enxerga.

#### `project_stages` (etapas)
| Coluna | Tipo | Notas |
|---|---|---|
| id, client_id, project_id | uuid | FK composta para projects |
| name | text | Ex.: "Roteiro", "Captação", "Edição", "Color", "Entrega" |
| position | int | Ordenação |
| status | text | `pending`, `in_progress`, `waiting_client`, `done`, `blocked` |
| owner_id | uuid FK profiles | Quem é o responsável |
| start_date, due_date, completed_at | | |
| client_visible | bool default true | Permite etapas internas |

Índice: `(client_id, project_id, position)`. Os templates de etapas por `service_type` ficam como seed em código no MVP.

#### `deliverables`
| Coluna | Tipo | Notas |
|---|---|---|
| id, client_id, project_id | uuid | FK composta |
| stage_id | uuid null | |
| title, description | text | |
| media_kind | text | `video`, `image`, `pdf` (o PDF com comentário por página entra na fase 2) |
| review_status | text | `awaiting_upload`, `in_review`, `changes_requested`, `approved` |
| current_version_id | uuid null | Última versão publicada |
| approved_version_id | uuid null | |
| due_date | date | |
| audit cols + deleted_at | | |

Índices: `(client_id, project_id) where deleted_at is null` e `(client_id, review_status)`.

#### `deliverable_versions` (versionamento)
| Coluna | Tipo | Notas |
|---|---|---|
| id, client_id, deliverable_id | uuid | FK composta |
| version_number | int | `unique (deliverable_id, version_number)`, atribuído no servidor (`max + 1` em transação) |
| processing_status | text | `uploading`, `processing`, `ready`, `failed` |
| review_status | text | `draft` (só a equipe vê), `in_review`, `changes_requested`, `approved`, `superseded` |
| storage_provider | text | `stream` ou `supabase` |
| stream_uid | text null | ID do vídeo no Cloudflare Stream |
| storage_bucket, storage_path | text null | Imagem ou PDF. Caminho: `clients/{client_id}/projects/{project_id}/deliverables/{deliverable_id}/v{n}/{arquivo}` |
| original_filename, mime_type | text | |
| size_bytes | bigint | |
| sha256 | text | Hash do arquivo, base da prova de aprovação. No vídeo, calculado no navegador durante o upload (Web Crypto em streaming) e conferido quando possível |
| duration_ms, fps, width, height | | Metadados para timecode e coordenadas |
| thumbnail_path | text | |
| change_notes | text | "O que mudou nesta versão" |
| uploaded_by, published_by, published_at | | |
| created_at | | |

Regras:
- O cliente **só vê versões com `review_status <> 'draft'`** (garantido pela RLS).
- Publicar uma nova versão marca a anterior como `superseded`. As aprovações antigas continuam válidas e ligadas à versão antiga.
- A versão é imutável depois de publicada: o arquivo não pode ser trocado. Para corrigir, sobe-se uma nova versão.

Índices: `(client_id, deliverable_id, version_number desc)` e `unique (stream_uid) where stream_uid is not null`, este último usado no webhook do Stream.

#### `comments` (comentários ancorados e pedidos de ajuste)
| Coluna | Tipo | Notas |
|---|---|---|
| id, client_id | uuid | |
| project_id, deliverable_id, version_id | uuid | Denormalizados para filtros. FK composta `(client_id, version_id)` |
| parent_id | uuid null | Resposta. Só 1 nível de thread |
| author_id | uuid FK profiles | |
| body | text not null | Limite de 5.000 caracteres |
| visibility | text | `client` ou `internal` (nota interna da equipe, que o cliente nunca vê) |
| anchor_type | text | `none`, `timecode`, `point`, `region` |
| time_ms | int null | Obrigatório se `timecode`. Pode ser combinado com `x`/`y` para marcar um ponto num frame |
| time_end_ms | int null | Intervalo opcional |
| x, y | numeric(6,5) null | 0..1, obrigatórios se `point` ou `region` |
| w, h | numeric(6,5) null | Se `region` |
| page | int null | PDF multipágina (fase 2) |
| drawing | jsonb null | Desenho livre (fase 3) |
| status | text null | Só no comentário raiz: `open`, `in_progress`, `resolved`, `wont_fix` |
| assignee_id | uuid null | Staff responsável pelo ajuste |
| resolved_by, resolved_at | | |
| resolved_in_version_id | uuid null | "Resolvido na v3" |
| carried_from_comment_id | uuid null | Ajuste em aberto copiado para a nova versão (fase 2) |
| edited_at, deleted_at, created_at | | |

Checks:
- `anchor_type = 'timecode'` implica `time_ms is not null`.
- `point` e `region` implicam `x`/`y` entre 0 e 1.
- `parent_id is not null` implica `status is null`.
- O comentário de um cliente nunca pode ter `visibility = 'internal'`. Isso é garantido na policy de insert.

Índices:
- `(client_id, version_id, time_ms) where deleted_at is null`: timeline do player.
- `(client_id, project_id, status) where parent_id is null and deleted_at is null`: painel de ajustes.
- `(assignee_id, status) where parent_id is null`: "meus ajustes" da equipe.
- `(parent_id)`.

#### `approvals` (registro de auditoria da aprovação, append-only)
| Coluna | Tipo | Notas |
|---|---|---|
| id, client_id | uuid | |
| project_id, deliverable_id, version_id | uuid | FK composta |
| decision | text | `approved` ou `changes_requested` |
| decided_by | uuid FK profiles | |
| decided_at | timestamptz default now() | Horário do servidor, nunca do cliente |
| version_number | int | Snapshot |
| asset_sha256 | text | Snapshot do hash da versão aprovada |
| decided_by_name, decided_by_email | text | Snapshot: se o usuário for removido depois, o registro continua legível |
| note | text null | |
| open_comments_count | int | Quantos ajustes estavam em aberto no momento |
| acknowledged_open_comments | bool | O usuário confirmou que aprova mesmo com pendências |
| ip | inet, user_agent text | |
| idempotency_key | text | `unique (decided_by, idempotency_key)` |

Regras:
- **Sem UPDATE e sem DELETE.** Um trigger lança exceção e a RLS não tem policy de update ou delete.
- `unique (version_id) where decision = 'approved'`: uma versão só é aprovada uma vez.
- O insert é feito apenas pela função `approve_version()`, descrita na seção 3.6.

Índices: `(client_id, deliverable_id, decided_at desc)` e `(client_id, decided_at desc)`.

#### `invoices` e `invoice_items`
| Coluna | Tipo | Notas |
|---|---|---|
| id, client_id | uuid | |
| project_id | uuid null | A fatura pode cobrir vários projetos ou uma mensalidade |
| number | text unique | Sequencial interno, ex.: `FAT-2026-0042` |
| description | text | |
| amount_cents | bigint check > 0 | |
| currency | char(3) default 'BRL' | |
| issue_date, due_date | date | |
| status | text | `draft` (só a equipe vê), `open`, `paid`, `overdue`, `canceled` |
| paid_at | timestamptz null | |
| pdf_path, pdf_sha256 | text | Imutáveis depois de `open` |
| nfse_number, nfse_pdf_path | text null | |
| provider | text | `manual` ou `asaas` |
| provider_id | text null | `unique (provider, provider_id)` |
| payment_url, boleto_url, pix_copy_paste | text null | Fase 2 (Asaas) |
| audit cols | | Sem soft delete, cancela-se por status |

`invoice_items`: `id, client_id, invoice_id, description, quantity numeric, unit_amount_cents bigint, total_cents bigint, position`.

Índices: `(client_id, status, due_date)`, `(client_id, issue_date desc)` e `(due_date) where status = 'open'`, usado no job que marca faturas como vencidas.

#### `audit_log` (trilha de auditoria, append-only)
| Coluna | Tipo | Notas |
|---|---|---|
| id | bigint identity PK | |
| occurred_at | timestamptz default now() | |
| actor_id | uuid null | null quando o ator é o sistema ou um webhook |
| actor_type | text | `user`, `system` ou `webhook` |
| client_id, project_id | uuid null | |
| entity_type | text | `project`, `stage`, `deliverable`, `version`, `comment`, `approval`, `invoice`, `membership`... |
| entity_id | uuid | |
| action | text | `created`, `updated`, `status_changed`, `published`, `approved`, `downloaded`, `login`, `invited`... |
| before, after | jsonb | Só os campos alterados |
| client_visible | bool | Alimenta o "feed de atividades" do projeto para o cliente |
| ip, user_agent, request_id | | |

O log é escrito por **triggers** genéricos nas tabelas principais (mudanças de dados) e pela **aplicação**, com uma função `log_event()`, para eventos sem mudança de linha (download de fatura, visualização de versão, login). Fica sem UPDATE e sem DELETE. Índices: `(client_id, occurred_at desc)`, `(entity_type, entity_id, occurred_at desc)` e `(actor_id, occurred_at desc)`. Quando passar de alguns milhões de linhas, particionar por mês.

#### Tabelas de apoio
- `notifications`: `id, user_id, client_id, type, payload jsonb, read_at, created_at`. Índice `(user_id, read_at, created_at desc)`. In-app na fase 2. No MVP só existe e-mail.
- `webhook_events`: `id, provider, event_id, payload jsonb, received_at, processed_at, error`. Tem `unique (provider, event_id)` para idempotência. Sem acesso pela RLS (só `service_role`).
- `idempotency_keys`: `user_id, key, endpoint, response_status, response_body jsonb, created_at`. PK `(user_id, key)`, TTL de 24 h.

### 3.5 Estratégia de isolamento entre clientes

**Decisão: banco compartilhado, coluna `client_id` + RLS do Postgres.**

| Opção | Prós | Contras | Veredito |
|---|---|---|---|
| **Coluna `client_id` + RLS** | Uma migration serve para todos, barato, a equipe cruza clientes com facilidade (painel do gestor) | O isolamento depende de policies corretas | **Escolhida.** Dezenas a centenas de clientes cabem com folga |
| Schema por tenant | Isolamento lógico maior | N migrations, painel interno exige UNION, o Supabase Auth não ajuda | Não vale a complexidade |
| Banco por tenant | Isolamento físico | Custo e operação altos | Só se algum contrato exigir |

**Camadas de defesa (todas obrigatórias):**

1. **RLS habilitada e forçada** (`enable` + `force row level security`) em todas as tabelas do schema `public`. Um teste de CI falha se alguma tabela nova vier sem RLS.
2. **Funções auxiliares** `security definer stable`, com `search_path` fixo, num schema `app` que não fica exposto pela API:
   - `app.is_active_user()`
   - `app.staff_role()`: devolve `admin`, `pm`, `producer` ou null
   - `app.is_staff_full()`: admin ou pm (veem todos os clientes)
   - `app.my_client_ids()`: `setof uuid` com as empresas do usuário
   - `app.client_role(client_id)`
   - `app.can_access_project(project_id)`: staff full; produtor alocado em `project_members`; ou membro do cliente com papel adequado
3. **Policies por tabela**, por exemplo para `comments`:
   - SELECT: `app.is_staff_full() or (app.staff_role() = 'producer' and app.can_access_project(project_id)) or (client_id in (select app.my_client_ids()) and visibility = 'client' and deleted_at is null)`
   - INSERT: o cliente só insere com `author_id = auth.uid()`, `visibility = 'client'`, `client_id` nos seus clientes, papel `client_admin` ou `client_reviewer`, e a versão precisa estar publicada.
   - Usar `(select auth.uid())` e `(select app.fn())` dentro das policies para que o Postgres avalie uma vez por query (initPlan) e não linha a linha.
4. **FKs compostas** com `client_id`: o banco recusa ligar objetos de clientes diferentes.
5. **Storage**: buckets privados (`deliverables`, `invoices`) e caminho começando por `clients/{client_id}/...`. A policy de `storage.objects` valida o primeiro segmento contra `app.my_client_ids()`. Downloads sempre por URL assinada de **60 a 300 s**, geradas pelo servidor depois da checagem de permissão.
6. **Vídeo (Stream)**: `requireSignedURLs = true`. O token de playback é gerado pelo servidor (`GET /versions/{id}/playback`) só depois de checar `can_access_project`, com expiração curta (~2 h) e sem permitir download quando a versão não estiver aprovada.
7. **`service_role` confinada** a `src/server/db/admin-client.ts`, importado apenas por webhooks e jobs. Uma regra de lint (`no-restricted-imports`) bloqueia o uso em qualquer outro lugar.
8. **Respostas 404 em vez de 403** para recursos de outro tenant, evitando enumeração.
9. **Testes de isolamento** (pgTAP + Playwright): o usuário do cliente A tenta ler, escrever e baixar recursos do cliente B em todos os endpoints. Esses testes rodam em todo PR.

> **Regra de ouro para o dev:** nenhuma query de dado de cliente sai do servidor sem passar pela RLS com a sessão do usuário. Filtrar por `client_id` na aplicação é desejável para performance e clareza, mas **não substitui** a RLS. Os dois existem.

### 3.6 Operações transacionais (funções SQL)

- `publish_version(version_id)`: valida `processing_status = 'ready'` e staff com acesso; marca a anterior como `superseded`; atualiza `deliverables.current_version_id` e `review_status = 'in_review'`; grava em `audit_log`. A notificação ao cliente é disparada pela aplicação depois do commit.
- `approve_version(version_id, decision, note, acknowledged_open_comments, idempotency_key, ip, user_agent)`, `security definer`:
  1. Verifica se `auth.uid()` é `client_admin` ou `client_reviewer` do `client_id` da versão. Opcionalmente, staff admin ou pm registra uma aprovação recebida por outro canal, com o campo `on_behalf_of` (fase 2).
  2. Verifica se a versão é a `current_version_id` e está `in_review`. Caso contrário, retorna erro (vira HTTP 409).
  3. Conta os ajustes abertos. Se houver e `acknowledged_open_comments = false`, retorna erro (vira HTTP 422 com a contagem).
  4. Insere em `approvals` com os snapshots, atualiza versão e entregável e grava em `audit_log`, tudo na mesma transação.
- `resolve_comment(comment_id, status, resolved_in_version_id)`: só staff.

### 3.7 Migrations, seeds e backup

- **Migrations**: SQL versionado em `supabase/migrations` (Supabase CLI). Uma migration por entrega. O CI aplica num banco efêmero e roda pgTAP. Proibido alterar o schema pelo dashboard em produção.
- **Ambientes**: `local` (Supabase CLI + Docker), `staging` (projeto Supabase separado) e `production`.
- **Seeds**: `supabase/seed.sql` com 2 clientes fictícios, 1 usuário por papel, projetos com etapas, entregável de vídeo e de imagem com 2 versões, comentários e uma fatura. Serve para desenvolvimento e para os testes de isolamento. Templates de etapas por tipo de serviço em `src/server/domain/stage-templates.ts`.
- **Backup**:
  - Supabase Pro: backup diário, retenção de 7 dias. Avaliar PITR quando houver contratos com SLA.
  - Dump lógico semanal (`pg_dump`) por GitHub Action, criptografado e enviado para o R2, com retenção de 90 dias.
  - **Os arquivos não estão no backup do banco.** Bucket de faturas com replicação semanal para o R2. Vídeos: o master original fica com a QWERTY (drive ou NAS da produção) no MVP e no R2 na fase 2.
  - Teste de restauração trimestral documentado.

---

## 4. Contrato da API

### 4.1 Convenções

- REST em `/api/v1`, JSON, datas em ISO 8601 UTC, valores monetários em centavos.
- Os Server Components chamam a mesma camada de serviço (`src/server/services`) diretamente. Os Route Handlers expõem essa camada para o frontend client-side, futuras integrações e um eventual app mobile.
- **Autenticação**: cookie de sessão do Supabase (SSR). Para integrações, `Authorization: Bearer <jwt>`.
- **Paginação por cursor**: `?limit=20&cursor=<opaco>`, com resposta `{ "data": [...], "next_cursor": "..." | null }`. Limite máximo de 100.
- **Erros** no formato RFC 7807 (`application/problem+json`): `{ "type", "title", "status", "code", "detail", "errors"?: [{field, message}] }`.

| HTTP | `code` | Quando |
|---|---|---|
| 400 | `validation_error` | Payload inválido (Zod) |
| 401 | `unauthenticated` | Sem sessão |
| 403 | `forbidden` | Autenticado, mas o papel não permite a ação num recurso que o usuário consegue ver |
| 404 | `not_found` | Não existe **ou pertence a outro tenant** |
| 409 | `conflict` / `version_not_current` / `already_approved` | Estado mudou |
| 422 | `open_comments_pending` / `version_not_ready` | Regra de negócio |
| 429 | `rate_limited` | Com o header `Retry-After` |

- **Idempotência**: o header `Idempotency-Key` (UUID) é obrigatório em `POST /versions/{id}/decision`, `POST /invoices` e `POST /versions/{id}/comments`. A mesma chave devolve a mesma resposta por 24 h.
- **Rate limit**: login e magic link pelo Supabase. Comentários: 30 por minuto por usuário. Decisão: 10 por minuto. URLs de download: 60 por minuto.
- **Versionamento**: prefixo `/v1`. Mudança incompatível cria `/v2`, e a anterior fica com aviso de descontinuação.

### 4.2 Endpoints

Papéis: **A** = admin, **G** = gestor (pm), **P** = produtor (só projetos alocados), **CA** = client_admin, **CR** = client_reviewer, **CB** = client_billing.

#### Sessão, usuários e convites
| Método | Rota | Quem | Descrição |
|---|---|---|---|
| GET | `/me` | todos | Perfil, tipo, papel de staff e lista de `{client_id, role}` |
| PATCH | `/me` | todos | Nome e avatar |
| GET | `/clients/{clientId}/members` | A, G, CA | Lista os usuários do cliente |
| POST | `/clients/{clientId}/invitations` | A, G, CA | `{email, role}`. O CA não pode convidar staff |
| POST | `/invitations/{token}/accept` | público com token | Cria o usuário ou vincula, e define a membership |
| PATCH | `/clients/{clientId}/members/{userId}` | A, G, CA | Troca o papel |
| DELETE | `/clients/{clientId}/members/{userId}` | A, G, CA | Soft delete. O último CA não pode ser removido |
| POST | `/staff/invitations` | A | Convida membro da equipe com `staff_role` |

#### Clientes
| Método | Rota | Quem | Descrição |
|---|---|---|---|
| GET | `/clients` | A, G (todos); P (os dos seus projetos); cliente (os seus) | Lista paginada, `?q=` |
| POST | `/clients` | A, G | `{name, legal_name, cnpj, billing_email}` |
| GET / PATCH | `/clients/{id}` | leitura: A, G, P*, CA, CR, CB; edição: A, G | |
| DELETE | `/clients/{id}` | A | Soft delete (inativa) |

#### Projetos e etapas
| Método | Rota | Quem | Descrição |
|---|---|---|---|
| GET | `/projects?client_id=&status=&cursor=` | todos (filtrado pela RLS) | O cliente vê só os seus |
| POST | `/projects` | A, G | `{client_id, name, service_type, pm_id, start_date, due_date, apply_template?: true}` cria as etapas pelo template |
| GET | `/projects/{id}` | A, G, P*, CA, CR, CB | Inclui etapas visíveis, PM, progresso, contagem de entregáveis pendentes |
| PATCH | `/projects/{id}` | A, G | Status, prazos, PM |
| DELETE | `/projects/{id}` | A | Soft delete |
| GET / PUT | `/projects/{id}/members` | leitura A, G, P*; escrita A, G | Alocação de produtores |
| GET | `/projects/{id}/stages` | todos com acesso | O cliente só vê as etapas com `client_visible` |
| POST | `/projects/{id}/stages` | A, G | |
| PATCH | `/stages/{id}` | A, G, P* (só `status` e as etapas de que é `owner`) | |
| PUT | `/projects/{id}/stages/order` | A, G | `{stage_ids: [...]}` |
| GET | `/projects/{id}/activity?cursor=` | todos com acesso | Feed do `audit_log` (o cliente vê só `client_visible`) |

#### Entregáveis e versões
| Método | Rota | Quem | Descrição |
|---|---|---|---|
| GET | `/projects/{id}/deliverables` | todos com acesso | O cliente não vê entregáveis sem versão publicada |
| POST | `/projects/{id}/deliverables` | A, G, P* | `{title, media_kind, stage_id?, due_date?}` |
| GET / PATCH | `/deliverables/{id}` | leitura: todos com acesso; edição: A, G, P* | |
| GET | `/deliverables/{id}/versions` | todos com acesso | O cliente não vê `draft` |
| POST | `/deliverables/{id}/versions` | A, G, P* | `{filename, size_bytes, mime_type, sha256, change_notes}` devolve `{version, upload: {provider: "stream", tus_url} \| {provider: "supabase", signed_upload_url, path}}` |
| POST | `/versions/{id}/upload-complete` | A, G, P* | Imagem/PDF: lê dimensões e marca `ready`. Vídeo: aguarda o webhook do Stream |
| POST | `/versions/{id}/publish` | A, G, P* | Envia para revisão do cliente e notifica por e-mail |
| GET | `/versions/{id}` | todos com acesso | Metadados (duração, fps, dimensões) e resumo de ajustes |
| GET | `/versions/{id}/playback` | todos com acesso | Vídeo: `{hls_url, token, expires_at}`. Imagem: `{image_url (assinada), width, height}` |
| GET | `/versions/{id}/download` | staff com acesso; cliente só se a versão estiver `approved` ou se o staff liberar | Devolve 302 para a URL assinada e registra `downloaded` |

#### Comentários e pedidos de ajuste
| Método | Rota | Quem | Descrição |
|---|---|---|---|
| GET | `/versions/{id}/comments?status=&include_internal=` | todos com acesso | `include_internal` só funciona para staff. Ordenado por `time_ms` ou `created_at` |
| POST | `/versions/{id}/comments` | A, G, P*, CA, CR | Corpo abaixo |
| POST | `/comments/{id}/replies` | A, G, P*, CA, CR | `{body, visibility?}` |
| PATCH | `/comments/{id}` | autor, até 15 min ou enquanto não houver respostas | Altera só o `body` |
| DELETE | `/comments/{id}` | autor, A, G | Soft delete |
| PATCH | `/comments/{id}/status` | A, G, P* | `{status: in_progress \| resolved \| wont_fix \| open, resolved_in_version_id?}` |
| PATCH | `/comments/{id}/assignee` | A, G | `{assignee_id}` |
| GET | `/projects/{id}/change-requests?status=open` | todos com acesso | Painel consolidado de ajustes de todas as versões |

Corpo de `POST /versions/{id}/comments`:

```json
{
  "body": "Trocar a trilha a partir daqui",
  "anchor": { "type": "timecode", "time_ms": 83420, "x": 0.42, "y": 0.61 },
  "visibility": "client"
}
```

Na imagem: `"anchor": {"type": "point", "x": 0.731, "y": 0.284}` ou `{"type": "region", "x":..., "y":..., "w":..., "h":...}`.

#### Aprovação
| Método | Rota | Quem | Descrição |
|---|---|---|---|
| POST | `/versions/{id}/decision` | CA, CR | `{decision: "approved" \| "changes_requested", note?, acknowledged_open_comments?: bool}` com `Idempotency-Key`. Responde 201 com o registro de aprovação |
| GET | `/deliverables/{id}/approvals` | todos com acesso | Histórico completo |
| GET | `/approvals/{id}/receipt` | todos com acesso | Fase 2: comprovante em PDF (quem, quando, versão, hash) |

**UX do "1 clique"**: o botão "Aprovar v3" fica fixo no viewer. Se não houver ajustes em aberto, um clique aprova e mostra um toast com a opção de desfazer por 5 s. O registro só é gravado depois desses 5 s, ou então o "desfazer" vira uma reabertura auditada (decisão em aberto). Se houver ajustes em aberto, aparece um modal: "Existem 3 ajustes em aberto. Aprovar mesmo assim?".

#### Faturas
| Método | Rota | Quem | Descrição |
|---|---|---|---|
| GET | `/invoices?client_id=&status=&cursor=` | A, G (leitura), CA, CB | O cliente não vê `draft`. **CR e P não veem faturas** |
| GET | `/invoices/{id}` | A, G, CA, CB | Com os itens |
| GET | `/invoices/{id}/pdf` | A, G, CA, CB | 302 para a URL assinada (120 s) e registra `downloaded` |
| GET | `/invoices/{id}/nfse` | A, G, CA, CB | Idem, para a NFS-e |
| POST | `/invoices` | A | `{client_id, project_id?, number?, description, items[], issue_date, due_date}` |
| POST | `/invoices/{id}/pdf` | A | Devolve uma URL de upload assinada. Também existe `POST /invoices/{id}/pdf/generate` |
| POST | `/invoices/{id}/issue` | A | `draft` para `open`: congela o PDF, calcula o hash e notifica o `billing_email` e os CA/CB |
| POST | `/invoices/{id}/mark-paid` | A | Manual, no MVP |
| POST | `/invoices/{id}/cancel` | A | `{reason}` |

#### Notificações, auditoria e webhooks
| Método | Rota | Quem | Descrição |
|---|---|---|---|
| GET | `/notifications` / POST `/notifications/read` | todos | Fase 2 |
| GET | `/audit-log?client_id=&entity_type=&entity_id=&actor_id=&from=&to=` | A | Exportação em CSV na fase 2 |
| POST | `/webhooks/cloudflare-stream` | Stream (assinatura HMAC verificada) | Atualiza `processing_status`, `duration_ms`, dimensões e thumbnail |
| POST | `/webhooks/asaas` | Asaas (token no header) | Fase 2: `PAYMENT_RECEIVED`, `PAYMENT_OVERDUE`, NFS-e emitida. Idempotente via `webhook_events` |
| GET | `/cron/mark-overdue` | Vercel Cron (secret) | Marca como vencidas as faturas `open` com `due_date` no passado |

### 4.3 Matriz de permissões

| Ação | Admin | Gestor (pm) | Produtor | Client admin | Client reviewer | Client billing |
|---|---|---|---|---|---|---|
| Gerenciar equipe interna | Sim | Não | Não | Não | Não | Não |
| Criar e editar clientes | Sim | Sim | Não | Não | Não | Não |
| Convidar usuários do cliente | Sim | Sim | Não | Sim (da própria empresa) | Não | Não |
| Ver projetos | Todos | Todos | Alocados | Da empresa | Da empresa | Da empresa (só status) |
| Criar e editar projetos e etapas | Sim | Sim | Só o status das etapas próprias | Não | Não | Não |
| Subir e publicar versões | Sim | Sim | Alocados | Não | Não | Não |
| Ver versões em rascunho | Sim | Sim | Alocados | Não | Não | Não |
| Comentar (visível ao cliente) | Sim | Sim | Alocados | Sim | Sim | Não |
| Comentário interno | Sim | Sim | Alocados | Não (nem vê) | Não (nem vê) | Não |
| Resolver e atribuir ajustes | Sim | Sim | Resolver: alocados. Atribuir: não | Não | Não | Não |
| Aprovar ou pedir ajustes | Não* | Não* | Não | Sim | Sim | Não |
| Baixar o arquivo do entregável | Sim | Sim | Alocados | Versão aprovada | Versão aprovada | Não |
| Ver e baixar faturas | Sim | Leitura | Não | Sim | Não | Sim |
| Criar e emitir faturas | Sim | Não | Não | Não | Não | Não |
| Ver a trilha de auditoria completa | Sim | Não | Não | Não | Não | Não |
| Ver o feed de atividades do projeto | Sim | Sim | Alocados | Sim | Sim | Sim |

\* Fase 2: o staff registra a aprovação "em nome de" um cliente (aprovação recebida por WhatsApp ou e-mail), com evidência anexada e marcação explícita no registro.

---

## 5. Escopo do MVP (MoSCoW)

### Must have (MVP)
- Login por magic link (cliente) e e-mail com senha (staff). Convites por e-mail. Papéis de staff e de cliente.
- Cadastro de clientes e usuários, e multi-tenant com RLS e testes de isolamento.
- Projetos com etapas, prazos, responsável e status. Dashboard do cliente com "o que precisa da minha atenção" (versões aguardando revisão, faturas em aberto).
- Entregáveis com versionamento: upload de vídeo pelo Stream (tus, retomável) e de imagem pelo Storage, publicação e histórico de versões.
- Player de vídeo com comentários por timecode (marcadores na timeline, clique leva ao tempo). Viewer de imagem com pins x/y e zoom.
- Threads de comentários e pedidos de ajuste com status, responsável e "resolvido na vN". Notas internas.
- Aprovação ou pedido de ajustes com registro imutável (usuário, data e hora, versão, hash, IP).
- Trilha de auditoria (triggers + eventos de download e aprovação) e feed de atividades do projeto.
- Faturas: cadastro manual pela equipe, upload do PDF (e da NFS-e), emissão, listagem e download pelo cliente. Status pago e vencido manual, mais o cron de vencimento.
- E-mails transacionais: convite, nova versão para revisão, novo comentário (resumo, com debounce de 10 min), aprovação recebida (para a equipe), fatura emitida.
- Painel interno: lista de clientes, projetos e "meus ajustes".

### Should have (fase 2, logo após o MVP)
- Integração com o **Asaas**: cliente sincronizado, cobrança com boleto, Pix e cartão a partir da fatura, webhook de pagamento, emissão de NFS-e, link de pagamento no portal.
- Comentários em **PDF multipágina** (layouts e propostas) com `page` + x/y.
- Comparar versões lado a lado e levar ajustes abertos para a nova versão (`carried_from_comment_id`).
- Masters no R2 com download do arquivo final em alta qualidade.
- Notificações in-app e preferências de e-mail.
- MFA obrigatório para staff, comprovante PDF da aprovação, aprovação "em nome de".
- Exportação da auditoria em CSV e geração de PDF de fatura pelo sistema.

### Could have
- Desenho livre e região no frame do vídeo, anexos em comentários, menções `@`.
- Restringir um usuário do cliente a projetos específicos.
- White label (logo do cliente), domínio próprio do portal.
- Templates de etapas editáveis pela interface, cronograma em Gantt.
- Resumo de feedback com IA ("agrupe os 40 comentários em 5 ajustes"). Combina com a oferta de IA da QWERTY.
- Integração com Slack ou WhatsApp para alertas da equipe.

### Won't have (agora)
- Comentários sobre site ou app ao vivo (overlay em URL). No MVP, revisar por screenshots.
- Edição de vídeo no navegador, transcodificação própria com ffmpeg.
- App mobile nativo (o web é responsivo).
- Multi-agência (vender o portal para outras agências).
- Chat em tempo real e contratos com assinatura digital ICP-Brasil.

---

## 6. Roadmap em sprints

Premissas: 1 dev fullstack sênior em tempo integral, sprints de 2 semanas e designer em meio período nas sprints 0 a 3. Com 2 devs, o total cai para cerca de 8 a 9 semanas, paralelizando os blocos de vídeo/comentários e de faturas/painel.

| Sprint | Duração | Entregas | Critério de aceite testável |
|---|---|---|---|
| **S0: Fundação** | 1 sem | Repo, Next.js, Tailwind/shadcn, Supabase local, staging e prod, CI (lint, typecheck, migrations, pgTAP, Playwright), Sentry, layout base | Um PR abre o preview na Vercel. O CI falha se uma tabela nova vier sem RLS |
| **S1: Identidade e tenancy** | 2 sem | `profiles`, `clients`, `client_memberships`, `invitations`, funções `app.*`, policies, convites por e-mail, login magic link e senha, `GET /me` | O usuário do cliente A recebe 404 em qualquer recurso do cliente B (teste automatizado). O convite expira e não pode ser reutilizado |
| **S2: Projetos e etapas** | 2 sem | CRUD de projetos e etapas, templates por serviço, alocação de produtores, dashboard do cliente e painel interno, feed de atividades | O gestor cria um projeto de vídeo com etapas e o cliente vê etapas, prazos e responsável. O produtor não alocado não vê o projeto |
| **S3: Entregáveis e versões** | 2 sem | Entregáveis, criação de versão, upload tus para o Stream e upload para o Storage, webhook do Stream, publicação, player HLS com token assinado, viewer de imagem | Um vídeo de 5 GB sobe com retomada depois de queda de rede. O cliente não vê o rascunho. O link HLS expira e não funciona logado como outro cliente |
| **S4: Comentários ancorados** | 2 sem | Comentário por timecode (marcadores na timeline, atalho para pausar e comentar), pins x/y em imagem, threads, notas internas, status, atribuição, painel de ajustes, e-mail de resumo | Um comentário em 01:23:10 reabre exatamente nesse tempo. Um pin continua no mesmo lugar em telas de 375 px e 1920 px. O cliente nunca recebe nota interna, nem pela API |
| **S5: Aprovação e auditoria** | 1,5 sem | `approve_version()`, UI de 1 clique, aviso de ajustes abertos, histórico de aprovações, triggers de `audit_log`, bloqueio de UPDATE e DELETE | Aprovar duas vezes com a mesma `Idempotency-Key` gera um único registro. Aprovar uma versão não atual devolve 409. `UPDATE approvals` falha mesmo com `service_role` |
| **S6: Faturas** | 1,5 sem | CRUD de faturas (admin), upload de PDF e NFS-e, emissão com hash, listagem e download pelo cliente, cron de vencimento, e-mail | O client_billing baixa a fatura e o client_reviewer recebe 404. Uma fatura emitida não aceita troca de PDF |
| **S7: Hardening e beta** | 1,5 sem | Revisão de segurança (checklist de RLS, storage, tokens), testes E2E dos fluxos principais, carga básica, backup e restauração testados, onboarding de 2 a 3 clientes piloto | Zero falha nos testes de isolamento. Restauração de backup em staging documentada. Feedback dos pilotos registrado |

**Total do MVP: cerca de 13 semanas (aproximadamente 3 meses) com 1 dev.** Margem recomendada: +20%.

**Fase 2 (6 a 8 semanas):** Asaas e NFS-e (2 sem), comentários em PDF (1,5 sem), comparação de versões e ajustes que passam para a versão seguinte (1,5 sem), masters no R2 (1 sem), notificações in-app, MFA e comprovante de aprovação (1,5 sem).

---

## 7. Riscos técnicos e trade-offs

| Risco | Impacto | Mitigação |
|---|---|---|
| **Vazamento entre clientes** (policy errada, uso indevido de `service_role`, caminho de storage, URL assinada compartilhada) | Crítico | Defesa em camadas (seção 3.5), FKs compostas, lint contra `service_role`, testes de isolamento obrigatórios no CI, URLs de vida curta, revisão de segurança na S7 |
| **Precisão do timecode** (vídeo com frame rate variável, diferença entre o player e o NLE) | Médio | Guardar em ms, exibir `HH:MM:SS:FF` com o `fps` da versão. Orientar a exportar em CFR. Testar com os exports reais da equipe (Premiere, DaVinci) |
| **Formatos e tamanhos de vídeo** (ProRes, MOV de dezenas de GB) | Médio | Validar na S3 se o Stream aceita os formatos reais da produção. Revisão com proxy H.264 e master separado (R2, fase 2). Upload tus retomável |
| **Custo de vídeo** crescendo com o volume de minutos armazenados | Médio | Política de retenção: apagar do Stream as versões `superseded` X dias depois da aprovação final, mantendo hash e metadados. Alerta de custo |
| **Validade jurídica da aprovação** | Médio | Registro com usuário autenticado, data e hora do servidor, IP, user-agent, hash do arquivo e trilha imutável. Isso é evidência de assinatura eletrônica simples (MP 2.200-2/2001 e Lei 14.063/2020). Validar com o jurídico e citar no contrato que o aceite pelo portal vale como aprovação |
| **Ajustes ancorados entre versões** (o pin da v1 não corresponde à v2) | Baixo no MVP | Os comentários ficam presos à versão. Ao publicar a v2, o painel mostra os ajustes abertos da v1. A cópia automática fica para a fase 2 |
| **LGPD** | Médio | Dados em `sa-east-1`, DPA com Supabase, Cloudflare e Resend, política de retenção, exportação e exclusão de dados do usuário sob pedido. Os vídeos podem conter imagem de pessoas, então o acesso fica restrito |
| **Lock-in no Supabase** | Baixo | O núcleo é Postgres + SQL padrão. Auth e Storage são substituíveis (Auth.js + S3/R2). A RLS é do Postgres e não proprietária |
| **Lock-in no Cloudflare Stream** | Baixo | Abstração `VideoProvider` em `src/server/integrations/video`. Trocar por Mux ou Bunny é localizado |
| **Entregabilidade de e-mail** (magic link no spam) | Médio | Domínio com SPF, DKIM e DMARC, subdomínio dedicado (ex.: `portal.`), fallback de login por senha |
| **Performance da RLS** com funções em toda linha | Baixo | `(select fn())` nas policies, índices começando por `client_id`, `EXPLAIN` nas queries principais na S7 |
| **Escopo crescendo** (pedidos de "comentar no site ao vivo", chat) | Alto | MoSCoW congelado. Novas ideias vão para o backlog da fase 2 |

---

## 8. Decisões em aberto (perguntas para o fundador)

1. **Faturas**: a QWERTY já emite NFS-e e boleto em algum sistema (contador, ERP, banco)? Se sim, o MVP só faz upload. Se não, vale antecipar o Asaas para o MVP (+2 semanas).
2. **Aprovação com ajustes em aberto**: permitir com confirmação (proposta atual) ou bloquear até que todos sejam resolvidos?
3. **"Desfazer" aprovação**: a janela de 5 s antes de gravar é aceitável, ou a aprovação é definitiva no clique?
4. **Quem aprova**: qualquer client_reviewer ou só um "aprovador designado" por projeto? Aprovação dupla (cliente com comitê)?
5. **Usuários do cliente e projetos**: todo usuário da empresa vê todos os projetos dela, ou é preciso restringir por projeto já no MVP?
6. **Download pelo cliente**: só depois da aprovação, ou também durante a revisão (com marca d'água)?
7. **Retenção de vídeos**: por quanto tempo manter as versões antigas e os masters depois da entrega final? Isso define o custo de storage.
8. **Produtores freelancers**: produtores externos vão usar o portal? Se sim, o isolamento por `project_members` é essencial (já previsto) e o MFA deve ser obrigatório.
9. **Marca**: o portal usa o domínio `portal.qwerty...`? Precisa de white label por cliente?
10. **Futuro como produto**: existe intenção de vender o portal para outras agências? Se sim, vale reservar desde já um `agency_id` (custo baixo agora, migração cara depois).

---

## 9. Estrutura de pastas sugerida

```
Projectapp1/
├─ .github/
│  └─ workflows/
│     ├─ ci.yml                  # lint, typecheck, vitest, migrations + pgTAP, playwright
│     └─ backup.yml              # pg_dump semanal -> R2
├─ docs/
│  ├─ arquitetura.md             # este documento
│  └─ adr/                       # decisões registradas (0001-rls-multi-tenant.md, ...)
├─ supabase/
│  ├─ config.toml
│  ├─ migrations/                # 0001_tenancy.sql, 0002_projects.sql, 0003_deliverables.sql, ...
│  ├─ functions.sql?             # (opcional) funções app.* ficam nas migrations
│  ├─ seed.sql
│  └─ tests/                     # pgTAP: rls_isolation.test.sql, approvals_immutable.test.sql
├─ src/
│  ├─ app/
│  │  ├─ (auth)/
│  │  │  ├─ login/
│  │  │  └─ convite/[token]/
│  │  ├─ (portal)/               # área do cliente
│  │  │  ├─ page.tsx             # dashboard "precisa da sua atenção"
│  │  │  ├─ projetos/
│  │  │  │  └─ [projectId]/
│  │  │  │     ├─ page.tsx       # etapas, prazos, responsável, atividades
│  │  │  │     └─ entregas/[deliverableId]/v/[version]/page.tsx  # viewer + comentários + aprovar
│  │  │  ├─ faturas/
│  │  │  └─ equipe/              # client_admin gerencia usuários
│  │  ├─ (interno)/admin/        # área da QWERTY
│  │  │  ├─ clientes/
│  │  │  ├─ projetos/
│  │  │  ├─ ajustes/             # "meus ajustes"
│  │  │  ├─ faturas/
│  │  │  └─ auditoria/
│  │  └─ api/
│  │     ├─ v1/                  # route handlers REST (finos: validam e chamam services)
│  │     │  ├─ me/
│  │     │  ├─ clients/
│  │     │  ├─ projects/
│  │     │  ├─ stages/
│  │     │  ├─ deliverables/
│  │     │  ├─ versions/
│  │     │  ├─ comments/
│  │     │  ├─ invoices/
│  │     │  └─ audit-log/
│  │     ├─ webhooks/
│  │     │  ├─ cloudflare-stream/route.ts
│  │     │  └─ asaas/route.ts
│  │     └─ cron/mark-overdue/route.ts
│  ├─ components/
│  │  ├─ ui/                     # shadcn
│  │  ├─ review/
│  │  │  ├─ VideoReviewer.tsx    # hls.js + timeline com marcadores
│  │  │  ├─ ImageReviewer.tsx    # zoom/pan + pins normalizados
│  │  │  ├─ CommentPin.tsx
│  │  │  ├─ CommentThread.tsx
│  │  │  └─ ApproveButton.tsx
│  │  ├─ projects/
│  │  └─ invoices/
│  ├─ server/                    # só roda no servidor ("server-only")
│  │  ├─ db/
│  │  │  ├─ server-client.ts     # supabase com a sessão do usuário (padrão; RLS ativa)
│  │  │  ├─ admin-client.ts      # service_role: SOMENTE webhooks/cron (lint bloqueia o resto)
│  │  │  └─ types.gen.ts         # tipos gerados pelo supabase CLI
│  │  ├─ auth/                   # getSession, requireRole, contexto de tenant
│  │  ├─ services/               # regras de negócio por domínio
│  │  │  ├─ projects.service.ts
│  │  │  ├─ versions.service.ts
│  │  │  ├─ comments.service.ts
│  │  │  ├─ approvals.service.ts
│  │  │  ├─ invoices.service.ts
│  │  │  └─ audit.service.ts
│  │  ├─ integrations/
│  │  │  ├─ video/               # interface VideoProvider + cloudflare-stream.ts
│  │  │  ├─ storage/             # URLs assinadas Supabase/R2
│  │  │  ├─ email/               # resend.ts
│  │  │  └─ payments/            # asaas.ts (fase 2)
│  │  ├─ http/                   # problem+json, idempotência, rate limit, paginação
│  │  └─ domain/
│  │     └─ stage-templates.ts
│  ├─ lib/
│  │  ├─ schemas/                # Zod compartilhado (request/response)
│  │  ├─ timecode.ts             # ms <-> HH:MM:SS:FF
│  │  └─ coords.ts               # normalização x/y
│  ├─ emails/                    # templates React Email
│  └─ middleware.ts              # refresh de sessão, separa (portal) x (interno)
├─ tests/
│  ├─ unit/
│  ├─ integration/               # services contra Supabase local
│  └─ e2e/                       # Playwright: isolamento, revisão, aprovação, faturas
├─ .env.example
├─ eslint.config.mjs             # inclui no-restricted-imports para admin-client
├─ package.json
└─ README.md
```

---

## 10. Próximos passos imediatos para o `dev-fullstack`

1. S0: criar o projeto Next.js, o Supabase local e o CI, e registrar o ADR-0001 (RLS multi-tenant).
2. Escrever a migration `0001_tenancy.sql` com as funções `app.*` e o teste pgTAP de isolamento **antes** de qualquer tela.
3. Fazer um spike de meio dia no Cloudflare Stream com um export real da produção (formato, tamanho, upload tus, token assinado, `currentTime` no hls.js) para validar o maior risco técnico logo no início.
4. Levar as perguntas da seção 8 ao fundador antes da S5 (aprovação) e da S6 (faturas).
