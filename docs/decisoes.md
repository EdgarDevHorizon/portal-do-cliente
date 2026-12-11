# Decisões do fundador (dezembro de 2026)

Este documento **prevalece sobre `arquitetura-mvp.md`** onde os dois divergirem. O modelo de dados, as regras de negócio, a auditoria e o escopo do MVP de `arquitetura-mvp.md` continuam valendo. O que mudou foi a stack e as respostas às perguntas da seção 8.

## Nova stack (substitui Next.js + Supabase)

| Camada | Escolha |
|---|---|
| App | **React Native** (Expo + TypeScript), **Android e iOS**. Não há app web no MVP: o admin e os clientes usam o mesmo app, com telas diferentes por papel. |
| Backend | **Spring Boot** (Java 21), API REST `/api/v1`, Spring Security com JWT |
| Dados relacionais | **PostgreSQL** via **Spring Data JPA** (entidades principais) e **Spring Data JDBC / JdbcTemplate** (tabelas append-only: aprovações e trilha de auditoria) |
| Dados de documento | **MongoDB** via Spring Data MongoDB: comentários ancorados e threads, feed de atividades, histórico de conversas da IA |
| IA integrada | **Spring AI**. Usos iniciais: resumir os comentários de uma versão em uma lista de ajustes e um assistente que responde dúvidas do cliente sobre o projeto dele, com escopo restrito aos dados que ele pode ver. Chave do provedor só por variável de ambiente. |
| Vídeo, arquivos e e-mail | Continuam como em `arquitetura-mvp.md` (Cloudflare Stream, storage de objetos, Resend), atrás de interfaces que permitam trocar o fornecedor |

O isolamento entre clientes, que antes era feito por RLS do Supabase, passa a ser feito no backend. Toda consulta filtra pelo projeto e pelo cliente do usuário autenticado, e testes automáticos garantem que um usuário nunca acessa dados de outro cliente nem de outro projeto.

## Respostas às perguntas da seção 8

1. **Faturas:** a QWERTY ainda não emite NFS-e nem boleto. A cobrança entra no MVP pelo **Stripe** (cartão, Pix e boleto). O Asaas foi descartado porque não foi possível criar a conta. O Stripe não emite NFS-e, então no MVP o admin anexa o PDF da nota emitida por fora, e uma integração de NFS-e (NFE.io ou Focus NFe) fica para depois.
2. **Quem aprova:** existe um **aprovador designado por projeto**. Os outros usuários do cliente podem comentar, mas não aprovar.
3. **Visibilidade:** o acesso é **por projeto**. O admin (fundador) vê tudo. Cada usuário do cliente vê só os projetos em que foi incluído.
4. **Venda do portal:** o portal é **interno** e não será vendido. Não há `agency_id` nem multi-agência. A QWERTY pode vender apps parecidos feitos sob medida para outras empresas, então o código deve ser modular e reaproveitável.
5. **Sair da tela durante a janela de 5 s:** se o aprovador tocar em "Aprovar" e sair da tela antes de terminarem os 5 s, a aprovação é enviada mesmo assim. Só o botão "Desfazer" cancela.
6. **As demais perguntas** (aprovar com ajustes em aberto, desfazer a aprovação, download, retenção, freelancers, marca) foram aprovadas como o arquiteto propôs. Aprovar com ajustes abertos exige confirmação. Há uma janela de 5 s para desfazer. O download fica liberado depois da aprovação.

## Atualização (11 de dezembro de 2026)

- **Pagamentos fora do app:** o fundador decidiu acertar cobrança e pagamento direto com o cliente, fora do aplicativo. Faturas, Stripe (cartão, Pix e boleto), NFS-e, o webhook e os números de recebimento do painel foram removidos do backend e do app. Isso substitui a resposta 1 acima. O orçamento do projeto continua, só com valor, status e histórico.
- **Ambiente:** o desenvolvimento passou do Windows para o Linux Mint. O deploy será em container (`backend/Dockerfile` e `docker-compose.yml`).
