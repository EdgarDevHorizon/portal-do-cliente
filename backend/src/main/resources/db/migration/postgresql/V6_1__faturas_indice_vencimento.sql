-- Especifico do PostgreSQL: indice parcial usado pelo job diario que marca faturas vencidas.
CREATE INDEX ix_invoices_open_due ON invoices (due_date) WHERE status = 'OPEN';
