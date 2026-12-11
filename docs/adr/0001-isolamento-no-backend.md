# ADR 0001: isolamento entre clientes no backend Spring

**Status:** aceito (dezembro de 2026). Substitui a estratégia de RLS do Supabase descrita em `arquitetura-mvp.md`, seção 3.5.

## Contexto

A stack passou a ser Spring Boot com PostgreSQL e MongoDB (ver `decisoes.md`). Sem o Supabase, não há sessão do usuário dentro do Postgres para alimentar a RLS. O acesso é **por projeto**: o admin vê tudo e os demais usuários veem só os projetos em que foram incluídos.

## Decisão

1. **Um ponto único de decisão:** `ProjectAccessService` resolve quais projetos o usuário enxerga. Todo recurso filho de projeto (entregáveis, versões, comentários, aprovações, feed) deve ser carregado a partir de um projeto validado por ele.
2. **As consultas filtram no banco**, e não depois de carregar os dados: `project_members.user_id` e, para usuários do cliente, também `projects.client_id = cliente do usuário` (defesa em profundidade).
3. **404 em vez de 403** para recurso fora do alcance. A resposta é idêntica à de um recurso inexistente, e há um teste que garante isso.
4. **O papel e o cliente nunca vêm do token.** O JWT carrega só o `sub`, e o usuário é relido do banco a cada requisição. Um usuário desativado perde o acesso na hora.
5. **Garantias no banco**, independentes da aplicação:
   - FKs compostas `(client_id, id)`: um usuário do cliente B não pode ser vinculado a um projeto do cliente A.
   - Um único aprovador por projeto (índice parcial no PostgreSQL), e só usuário do cliente pode ser aprovador (CHECK).
   - `approvals` e `audit_log` são append-only: um gatilho bloqueia UPDATE, DELETE e TRUNCATE.
6. **MongoDB:** todo documento tem `clientId` e `projectId`, e os métodos de repositório exigem `clientId`.
7. **IA:** recebe apenas dados já filtrados pelo `ProjectAccessService` e nunca consulta o banco por conta própria.

## Consequências

- Os testes de isolamento (`TenantIsolationTest`, `DatabaseGuardsTest`) são obrigatórios e devem crescer a cada endpoint novo.
- Não há RLS no Postgres nesta fase. Se for preciso, ela pode entrar depois, usando `SET LOCAL app.user_id` por transação.
