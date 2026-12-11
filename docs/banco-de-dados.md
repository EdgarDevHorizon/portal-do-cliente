# Banco de dados: roles e privilégios

A API e o Flyway conectam no PostgreSQL com usuários diferentes:

| Variáveis | Quem usa | O que pode |
|---|---|---|
| `FLYWAY_USER` / `FLYWAY_PASSWORD` | Flyway (migrations) | Dono das tabelas: DDL, gatilhos, GRANTs |
| `DB_USERNAME` / `DB_PASSWORD` | API (JPA, JdbcTemplate) | Só DML. Em `approvals` e `audit_log`, só `SELECT` e `INSERT` |

Por quê: só o dono de uma tabela (ou um superusuário) consegue desligar gatilhos (`ALTER TABLE ... DISABLE TRIGGER`). Se a API conectasse como dona, um bug ou uma injeção de SQL poderia desligar o bloqueio append-only de `approvals` e `audit_log`. Com a role da aplicação, isso falha com "é necessário ser o dono da tabela".

## Como funciona

1. A role é criada **uma vez** por um superusuário: `backend/db/criar-role-da-aplicacao.sql`.

   ```powershell
   psql -U postgres -d qwerty_portal -v app_role=qwerty_app -v app_password='SENHA-FORTE' -f db/criar-role-da-aplicacao.sql
   ```

2. A cada subida, depois das migrations, o callback `db/migration/postgresql/afterMigrate__privilegios_da_aplicacao.sql` concede os privilégios à role `DB_USERNAME` (tabelas novas entram automaticamente). Se a role não existir, ou se for o mesmo usuário do Flyway, o callback não faz nada.
3. Na inicialização, `DatabaseRoleCheck` confere se a conexão da API é superusuário ou dona de `approvals`/`audit_log`. Com `DB_REQUIRE_NON_OWNER=true` (padrão em prod), a API não sobe nesse caso; senão, só registra um aviso.

## Produção

Use um dono dedicado (ex.: `qwerty_owner`, sem superusuário) em `FLYWAY_*`, e não o `postgres`.
