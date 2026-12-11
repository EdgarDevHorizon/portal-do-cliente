-- Cria a role com que a API conecta no PostgreSQL. Rode UMA vez, como superusuario, no banco do portal:
--
--   psql -U postgres -d qwerty_portal -v app_role=qwerty_app -v app_password='SENHA-FORTE' -f db/criar-role-da-aplicacao.sql
--
-- A role nao e dona de nenhuma tabela, nao cria objetos e nao e superusuario: assim nao consegue
-- desligar os gatilhos append-only de approvals e audit_log. Os GRANTs sao aplicados pelo Flyway
-- (callback afterMigrate) a cada subida da API. Depois, use DB_USERNAME/DB_PASSWORD com esta role e
-- FLYWAY_USER/FLYWAY_PASSWORD com o dono das tabelas.

CREATE ROLE :"app_role" LOGIN PASSWORD :'app_password'
    NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS;

GRANT CONNECT ON DATABASE qwerty_portal TO :"app_role";
