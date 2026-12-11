-- Callback do Flyway (roda depois de toda migracao, so no PostgreSQL), com o usuario dono das tabelas.
-- Concede a role da aplicacao (${app_db_role} = DB_USERNAME) so o necessario para operar:
--   - DML nas tabelas comuns;
--   - SELECT e INSERT em approvals, audit_log e project_budget_revisions (append-only);
--   - nenhum privilegio de DDL, e ela nao e dona de nada, entao nao consegue desligar os gatilhos.
-- Se a role nao existir, ou se a API e o Flyway usarem o mesmo usuario, nada e feito.
-- A role e criada uma vez pelo script backend/db/criar-role-da-aplicacao.sql.
DO $$
DECLARE
    app_role text := '${app_db_role}';
BEGIN
    IF app_role = current_user OR NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = app_role) THEN
        RAISE NOTICE 'Role da aplicacao % ausente ou igual ao dono: GRANTs ignorados', app_role;
        RETURN;
    END IF;

    EXECUTE format('GRANT USAGE ON SCHEMA public TO %I', app_role);
    EXECUTE format('GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO %I', app_role);
    EXECUTE format('GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO %I', app_role);
    -- Append-only: so leitura e insercao.
    EXECUTE format('REVOKE UPDATE, DELETE, TRUNCATE ON approvals, audit_log, project_budget_revisions FROM %I', app_role);
    -- O historico do Flyway e so do dono.
    EXECUTE format('REVOKE ALL ON flyway_schema_history FROM %I', app_role);
    -- Nada de DDL no schema.
    EXECUTE format('REVOKE CREATE ON SCHEMA public FROM %I', app_role);
END
$$;
