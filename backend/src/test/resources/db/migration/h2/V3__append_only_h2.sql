-- Equivalente H2 (somente testes) da V3 do PostgreSQL: bloqueia UPDATE e DELETE nas tabelas append-only.
CREATE TRIGGER trg_approvals_append_only BEFORE UPDATE, DELETE ON approvals
    FOR EACH ROW CALL 'br.com.qwerty.portal.support.H2AppendOnlyTrigger';
CREATE TRIGGER trg_audit_log_append_only BEFORE UPDATE, DELETE ON audit_log
    FOR EACH ROW CALL 'br.com.qwerty.portal.support.H2AppendOnlyTrigger';
