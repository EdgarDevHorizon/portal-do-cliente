<p align="center">
  <img src="design/previa/logo-horizontal.png" alt="QWERTY Portal" width="320">
</p>

# Portal do Cliente QWERTY

Aplicativo mobile (Android e iOS) com backend próprio para uma agência digital acompanhar projetos com seus clientes. O cliente vê o andamento de cada projeto, comenta **no ponto exato** de um vídeo ou de uma imagem e **aprova entregas com um toque**. A equipe da agência organiza etapas, sobe versões, responde aos ajustes e acompanha tudo num painel.

É um projeto full stack completo: API REST em **Java / Spring Boot**, app em **React Native / Expo**, dois bancos de dados (**PostgreSQL** e **MongoDB**), assistente com **IA generativa** e deploy em **Docker**.

<p align="center">
  <img src="design/previa/banner.png" alt="Banner do QWERTY Portal" width="720">
</p>

## Funcionalidades

**Para o cliente**
- Lista dos seus projetos, com etapas, prazos, responsável e progresso.
- Revisão de vídeo com comentário preso ao **timecode** (milissegundos) e de imagem com comentário preso a um **ponto ou região** (coordenadas normalizadas).
- Threads de resposta em cada comentário.
- **Aprovação com 1 toque** e janela de 5 segundos para desfazer; se houver ajustes em aberto, o app pede confirmação.
- Download do arquivo final só depois da aprovação, por link assinado e temporário.
- Orçamento do projeto com histórico de revisões e aditivos.
- Assistente com IA que responde dúvidas sobre o projeto usando **apenas** os dados que aquele usuário pode ver.

**Para a agência (admin e equipe)**
- Cadastro de clientes e projetos, com etapas criadas a partir de modelos por tipo de serviço.
- Upload de versões (imagem e vídeo), rascunho invisível ao cliente até a publicação.
- Status e responsável de cada ajuste, e notas internas que o cliente nunca vê.
- Resumo dos ajustes de uma versão gerado por IA.
- Convite de usuários do cliente por código (com o aprovador do projeto já definido).
- Painel do admin com clientes, projetos por status, orçamentos aprovados, aprovações e avaliação do app.

## Tecnologias

| Camada | Tecnologias |
|---|---|
| **App mobile** | React Native 0.88, Expo SDK 58, Expo Router (rotas por arquivo e guards por papel), TypeScript 6, TanStack Query 5, Zustand 5, expo-video, expo-secure-store |
| **Backend** | Java 21, Spring Boot 4.2, Spring Security (JWT HS256, OAuth2 Resource Server), Spring Data JPA, JdbcTemplate, Spring Data MongoDB, Bean Validation, Maven Wrapper |
| **Bancos de dados** | PostgreSQL 18 (dados relacionais, migrations com Flyway, gatilhos append-only) e MongoDB 8 (comentários, feed de atividades e histórico da IA) |
| **IA** | Spring AI, com provedor configurável (OpenAI, Anthropic ou desligado) |
| **Testes** | JUnit 5, Spring Boot Test, MockMvc, H2 e MongoDB embutido no backend; Jest 30 e React Native Testing Library no app |
| **Infra** | Docker (build multi-stage, imagem sem root), Docker Compose, EAS Build para gerar APK e IPA |

## Arquitetura

```
┌──────────────────────────┐        HTTPS + JWT        ┌───────────────────────────────┐
│  App Expo / React Native │  ───────────────────────▶ │   API REST Spring Boot        │
│  (Android e iOS)         │        /api/v1            │   (Java 21)                   │
│                          │                           │                               │
│  Expo Router + guards    │                           │  Spring Security (JWT)        │
│  TanStack Query (cache)  │                           │  ProjectAccessService         │
│  Zustand (sessão)        │                           │  (isolamento entre clientes)  │
│  Backend mock embutido   │                           │                               │
└──────────────────────────┘                           └──────┬───────────┬──────┬─────┘
                                                              │           │      │
                                                 JPA + Flyway │  MongoDB  │      │ Spring AI
                                                 JdbcTemplate │           │      │
                                                       ┌──────▼─────┐ ┌───▼────┐ ┌▼──────────┐
                                                       │ PostgreSQL │ │MongoDB │ │ OpenAI /  │
                                                       │ entidades, │ │coment.,│ │ Anthropic │
                                                       │ aprovações,│ │ feed,  │ └───────────┘
                                                       │ auditoria  │ │ chat IA│
                                                       └────────────┘ └────────┘
```

O repositório é um monorepo:

| Pasta | Conteúdo |
|---|---|
| [`backend/`](backend/) | API REST, migrations, testes e `Dockerfile` |
| [`mobile/`](mobile/) | App Expo/React Native, testes e backend mock |
| [`design/`](design/) | Identidade visual em SVG (logo, ícones, fundos e o mascote Digazinho) |
| [`docs/`](docs/) | Arquitetura, modelo de dados, decisões (ADRs) e a referência completa da API em [`docs/backend.md`](docs/backend.md) |

## Decisões técnicas em destaque

- **Isolamento entre clientes no backend.** Todo acesso a dados de projeto passa por um único serviço (`ProjectAccessService`). Recurso de outro cliente responde **404, e não 403**, para não revelar que existe. Chaves estrangeiras compostas impedem, no próprio banco, ligar dados de clientes diferentes. Cada endpoint tem teste de isolamento.
- **Trilha de auditoria imutável.** As tabelas de aprovações e de auditoria são *append-only*: gatilhos no PostgreSQL bloqueiam `UPDATE` e `DELETE`, e a API conecta com uma role que só tem permissão de leitura e inserção (o dono das tabelas é outro usuário, usado só pelo Flyway).
- **Persistência poliglota.** Dados estruturados e com integridade forte no PostgreSQL; comentários ancorados, threads e histórico de chat no MongoDB, sempre filtrados por cliente.
- **Aprovação idempotente.** O endpoint de decisão exige o header `Idempotency-Key`: repetir a mesma chave devolve o mesmo registro, sem aprovação duplicada.
- **Arquivos por URL assinada.** Mídias e downloads saem por links com assinatura HMAC e validade curta (5 min para imagem, 2 h para vídeo, com suporte a Range). O SHA-256 de cada arquivo é calculado no upload, e versões são imutáveis.
- **IA com escopo restrito.** O contexto enviado ao modelo é montado só com o que o usuário já pode ver (o cliente nunca recebe notas internas, rascunhos ou dados de outro projeto), e o prompt de sistema proíbe inventar prazos e valores. Há limite de uso por usuário.
- **Erros padronizados** no formato `application/problem+json` (RFC 9457), com um campo `code` que o app traduz para mensagens amigáveis.
- **App testável e demonstrável.** As regras de negócio do app ficam em funções puras (`src/domain`), e um backend mock em memória reproduz as regras de acesso da API, o que permite navegar por todo o app sem servidor.

## Testes

| Parte | Ferramentas | Testes |
|---|---|---|
| Backend | JUnit 5, MockMvc, H2 (modo PostgreSQL), MongoDB embutido | 103 testes de integração, incluindo isolamento entre clientes, aprovação, auditoria e IA (com modelo falso, sem chamar a API real) |
| App | Jest, React Native Testing Library | 90 testes de regras puras, telas e backend mock |

```bash
cd backend && ./mvnw test      # não precisa de banco instalado
cd mobile && npm test          # Jest
cd mobile && npm run typecheck # TypeScript
```

## Como rodar

**Pré-requisitos:** Docker, Java 21 e Node.js 20 ou mais novo. No celular, o app **Expo Go**.

**1. Backend, PostgreSQL e MongoDB com Docker Compose**

```bash
cp .env.docker.example .env.docker   # troque as senhas e gere o JWT_SECRET: openssl rand -base64 48
docker compose --env-file .env.docker up -d --build
```

A API sobe em `http://localhost:8080/api/v1`, aplica as migrations e cria o primeiro admin com o e-mail e a senha do `.env.docker`.

**2. App no celular**

```bash
cd mobile
npm ci
cp .env.example .env.local           # EXPO_PUBLIC_API_URL=http://IP-DO-COMPUTADOR:8080
npx expo start
```

Leia o QR code com o Expo Go (o celular precisa estar na mesma rede Wi-Fi).

**Só para ver as telas, sem backend:**

```bash
cd mobile && npm run start:mock
```

Perfis de demonstração (senha `qwerty123`): `admin@qwerty.dev`, `equipe@qwerty.dev`, `aprovador@acme.com.br` e `revisor@acme.com.br`.

## Documentação

- [`docs/backend.md`](docs/backend.md): comandos, rotas da API e configuração (IA, orçamento, convites).
- [`mobile/README.md`](mobile/README.md): app, modo mock, build com EAS e contrato com o backend.
- [`docs/banco-de-dados.md`](docs/banco-de-dados.md): roles do PostgreSQL e permissões.
- [`docs/arquitetura-mvp.md`](docs/arquitetura-mvp.md) e [`docs/adr/`](docs/adr/): arquitetura original e decisões registradas.

## Autor

**Edgar Viana Silva**: [github.com/EdgarDevHorizon](https://github.com/EdgarDevHorizon)
