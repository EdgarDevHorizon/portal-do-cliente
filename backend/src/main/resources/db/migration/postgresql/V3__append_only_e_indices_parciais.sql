-- Especifico do PostgreSQL.

-- 1) approvals e audit_log sao append-only: qualquer UPDATE, DELETE ou TRUNCATE falha,
--    inclusive para o dono das tabelas.
CREATE OR REPLACE FUNCTION forbid_append_only_change() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION 'A tabela % e append-only: % nao e permitido', TG_TABLE_NAME, TG_OP
        USING ERRCODE = 'insufficient_privilege';
END;
$$;

CREATE TRIGGER trg_approvals_append_only
    BEFORE UPDATE OR DELETE ON approvals
    FOR EACH ROW EXECUTE FUNCTION forbid_append_only_change();
CREATE TRIGGER trg_approvals_no_truncate
    BEFORE TRUNCATE ON approvals
    FOR EACH STATEMENT EXECUTE FUNCTION forbid_append_only_change();

CREATE TRIGGER trg_audit_log_append_only
    BEFORE UPDATE OR DELETE ON audit_log
    FOR EACH ROW EXECUTE FUNCTION forbid_append_only_change();
CREATE TRIGGER trg_audit_log_no_truncate
    BEFORE TRUNCATE ON audit_log
    FOR EACH STATEMENT EXECUTE FUNCTION forbid_append_only_change();

-- Camada extra: ninguem alem do dono recebe privilegio de alteracao.
REVOKE UPDATE, DELETE, TRUNCATE ON approvals, audit_log FROM PUBLIC;

-- 2) Regras que dependem de indice parcial (o H2 nao suporta).
-- Um unico aprovador designado por projeto.
CREATE UNIQUE INDEX uq_project_members_one_approver
    ON project_members (project_id) WHERE is_approver;
-- Uma versao so e aprovada uma vez.
CREATE UNIQUE INDEX uq_approvals_version_approved
    ON approvals (version_id) WHERE decision = 'APPROVED';
-- Listagens ignoram registros apagados logicamente.
CREATE INDEX ix_projects_client_active ON projects (client_id, status) WHERE deleted_at IS NULL;
