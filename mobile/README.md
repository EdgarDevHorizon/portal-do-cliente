# QWERTY Portal: app mobile (Android e iOS)

App do Portal do Cliente QWERTY, feito em **Expo (SDK 58) + React Native 0.88 + TypeScript**, com Expo Router.
O admin, a equipe e os clientes usam o mesmo app, com telas diferentes por papel.

Ele consome a API REST do backend Spring Boot (`../backend`, prefixo `/api/v1`, JWT no header `Authorization`).
Há também um **modo mock**, que permite navegar por todo o app sem backend.

## Requisitos

- Node.js 20 ou mais novo, com npm.
- No celular: o app **Expo Go** (Google Play ou App Store), na versão que suporta o SDK 58. Se a versão da loja ainda não suportar o SDK 58, gere o APK de teste com o EAS (seção 5).
- Não é preciso Android Studio nem Xcode para testar no celular.

## 1. Instalar as dependências

```bash
cd mobile
npm install
```

## 2. Rodar no celular com o Expo Go (Android e iPhone)

1. Deixe o computador e o celular **na mesma rede Wi-Fi**.
2. Inicie o servidor de desenvolvimento:

   ```bash
   npm start            # equivale a: npx expo start
   ```

3. Abra no celular:
   - **Android**: abra o Expo Go e toque em "Scan QR code", depois aponte para o QR code do terminal.
   - **iPhone**: abra a **Câmera** do iOS, aponte para o QR code e toque no aviso "Abrir no Expo Go".

Se o celular não conseguir conectar (rede corporativa, firewall ou Wi-Fi diferente), use o túnel:

```bash
npm run start:tunnel   # equivale a: npx expo start --tunnel
```

### Apontar para o backend

Crie `mobile/.env.local` a partir de `.env.example`:

```bash
EXPO_PUBLIC_API_URL=http://192.168.0.10:8080
EXPO_PUBLIC_USE_MOCK=false
```

- No celular, `localhost` é o próprio celular. Use o **IP do computador na rede local** (no Linux: `hostname -I`, primeiro número). Se o celular não conectar, rode `../liberar-rede.sh` para liberar as portas 8080 e 8081 no firewall.
- Depois de mudar o `.env.local`, reinicie com `npx expo start --clear`.
- Variáveis `EXPO_PUBLIC_*` ficam visíveis dentro do app: **nunca coloque segredos nelas**.

## 3. Rodar em modo mock (sem backend)

```bash
npm run start:mock   # equivale a: EXPO_PUBLIC_USE_MOCK=true npx expo start --clear
```

O script funciona no Windows, no macOS e no Linux. Para combinar com o túnel: `npm run start:mock -- --tunnel`.

Na tela de login aparecem os perfis de demonstração. A senha de todos é `qwerty123`.

| E-mail | Papel | O que dá para ver |
|---|---|---|
| `admin@qwerty.dev` | Admin | Todos os projetos de todos os clientes e o painel |
| `equipe@qwerty.dev` | Equipe | Só os projetos em que foi incluída; sem valores de orçamento |
| `aprovador@acme.com.br` | Cliente | Os projetos da Acme em que foi incluído. É o **aprovador designado** do vídeo institucional |
| `revisor@acme.com.br` | Cliente | Comenta, mas **não vê o botão "Aprovar"** |

Os dados mock ficam em memória: reabrir o app restaura o estado inicial.

## 4. Testes

```bash
npm test                                   # todos os testes (Jest + React Native Testing Library)
npx jest __tests__/pin.test.ts             # um arquivo
npx jest -t "envia só depois da janela"    # um teste pelo nome
npm run typecheck                          # npx tsc --noEmit
npm run doctor                             # npx expo-doctor
```

O que está coberto:

- `__tests__/approval.test.tsx`: regra do botão "Aprovar" (só o aprovador designado, versão atual em revisão), confirmação com ajustes abertos e janela de 5 s para desfazer.
- `__tests__/pin.test.ts`: conversão do pin para coordenadas normalizadas de 0 a 1, incluindo telas de 375 px e 1920 px e as faixas do modo "contain".
- `__tests__/routing.test.tsx`: roteamento por papel. Testa as regras e o app inteiro com o Expo Router: login, área da equipe, área do cliente, bloqueio por link direto e logout.

## 5. Builds com EAS (Android e iOS)

Os builds rodam na nuvem da Expo (EAS). É preciso uma conta gratuita em https://expo.dev.

```bash
npx eas-cli@latest login
npx eas-cli@latest init                         # liga o projeto à conta (só na primeira vez)

# Android: APK para instalar direto no celular (modo mock ligado)
npx eas-cli@latest build --platform android --profile preview

# Android: AAB para a Google Play (backend real)
npx eas-cli@latest build --platform android --profile production

# iOS: precisa de uma conta Apple Developer (paga)
npx eas-cli@latest build --platform ios --profile production
npx eas-cli@latest submit --platform ios        # envia para o TestFlight / App Store
```

- **iOS sem Mac**: o EAS compila e assina na nuvem, então não é preciso Mac. Sem EAS, o build iOS só sai num Mac com Xcode (`npx expo run:ios`).
- Para o perfil `production`, defina `EXPO_PUBLIC_API_URL` (URL pública do backend, com HTTPS) nas variáveis de ambiente do projeto em expo.dev, ambiente "production", ou no bloco `env` do perfil em `eas.json`.
- Os perfis ficam em `eas.json`. Identificadores: `br.com.qwerty.portal` (Android e iOS).

## Fase 4: IA e download final

Faturas, Stripe (Pagar, Pix, boleto) e NFS-e foram removidos em dezembro de 2026: pagamentos são acertados com o cliente fora do app.

- **Assistente:** chat por projeto (`POST /projects/{id}/ai/chat`), com histórico. Sem IA no servidor, mostra um aviso.
- **Revisão:** "Resumir ajustes com IA" (só equipe) e "Baixar arquivo final" (só depois da aprovação).
- **Modo mock:** segue as mesmas regras (cliente sem rascunho, download só depois da aprovação, resumo só da equipe). A IA do mock responde com um texto de demonstração montado com os dados visíveis.

## Orçamento do projeto

- **Card "Orçamento"** no detalhe do projeto (só admin e cliente; a equipe não vê valores): valor aprovado (ou proposto), status e descrição do escopo. "Ver histórico" lista as revisões (inicial, revisão, aprovação e aditivos).
- **Admin:** "Criar orçamento" e "Editar orçamento"; depois de aprovado, o botão vira "Registrar aditivo" (novo valor total e motivo). A revisão anterior continua no histórico.
- **Modo mock:** o vídeo institucional tem orçamento aprovado com um aditivo (R$ 20 mil), a landing page tem orçamento aprovado de R$ 12 mil e a Black Friday não tem orçamento. Mesmas regras do backend (STAFF 404, aditivo).

## Estrutura

```
src/
  app/                 rotas (Expo Router)
    _layout.tsx        provedores e guards por papel (Stack.Protected)
    index.tsx          redireciona para /login, /equipe ou /cliente
    login.tsx
    equipe/            abas da equipe QWERTY (admin e staff)
    cliente/           abas do usuário do cliente
    projeto/[id].tsx   detalhe do projeto: etapas, prazos, responsável, entregas
    revisao/[versionId].tsx  revisão de vídeo ou imagem e aprovação
  api/                 cliente HTTP, tipos do contrato, hooks do TanStack Query e backend mock
  auth/                sessão (Zustand), JWT no expo-secure-store, regras de papel
  domain/              regras puras: aprovação, pin normalizado, timecode, formatos, rótulos
  features/            telas por assunto (projetos, revisão, painel, assistente, conta)
  components/          componentes de interface reutilizáveis
  theme/               cores da marca, tema claro e escuro
```

## Contrato com o backend

Os tipos em `src/api/types.ts` seguem o backend: JSON em camelCase, enums em MAIÚSCULAS e erros em `problem+json` com o campo `code`.

| Rota | Situação no backend |
|---|---|
| `POST /auth/login`, `GET /me`, `GET /projects`, `GET /projects/{id}`, `GET /projects/{id}/members`, `GET /ai/status` | Já existem |
| `GET /projects/{id}/stages`, `GET /projects/{id}/deliverables`, `GET /projects/{id}/activity`, `GET /versions/{id}`, `GET /versions/{id}/playback`, `GET/POST /versions/{id}/comments` (com `parentId` para responder), `PATCH /comments/{id}/status`, `POST /versions/{id}/decision` | Já existem (fase 3). A lista completa, com quem pode o quê, está no `CLAUDE.md` da raiz |
| Orçamento | `GET /projects/{id}/budget` (admin e cliente; 404 `budget_not_found` vira `null`); admin: `PUT /projects/{id}/budget` |
| IA | `POST /versions/{id}/ai/summary` (equipe), `POST` e `GET /projects/{id}/ai/chat` |
| Arquivo final | `GET /versions/{id}/download` (só depois da aprovação) |

No modo real, a imagem e o vídeo vêm de uma URL assinada servida pelo próprio backend (`/api/v1/media`). Se o celular não abrir a mídia, configure `STORAGE_PUBLIC_BASE_URL` no backend com o IP do computador na rede (o mesmo de `EXPO_PUBLIC_API_URL`).
