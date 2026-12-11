-- Equivalente H2 (somente testes) da V7_1 do PostgreSQL: revisoes do orcamento sao append-only.
CREATE TRIGGER trg_project_budget_append_only BEFORE UPDATE, DELETE ON project_budget_revisions
    FOR EACH ROW CALL 'br.com.qwerty.portal.support.H2AppendOnlyTrigger';
