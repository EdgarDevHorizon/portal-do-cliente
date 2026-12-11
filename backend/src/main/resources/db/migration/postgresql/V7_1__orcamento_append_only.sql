-- Especifico do PostgreSQL: as revisoes do orcamento sao append-only (um aditivo nunca
-- sobrescreve a revisao anterior). Reaproveita a funcao criada em V3.
CREATE TRIGGER trg_project_budget_append_only
    BEFORE UPDATE OR DELETE ON project_budget_revisions
    FOR EACH ROW EXECUTE FUNCTION forbid_append_only_change();
CREATE TRIGGER trg_project_budget_no_truncate
    BEFORE TRUNCATE ON project_budget_revisions
    FOR EACH STATEMENT EXECUTE FUNCTION forbid_append_only_change();

REVOKE UPDATE, DELETE, TRUNCATE ON project_budget_revisions FROM PUBLIC;
