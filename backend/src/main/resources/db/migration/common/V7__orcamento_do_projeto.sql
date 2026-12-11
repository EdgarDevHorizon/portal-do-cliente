-- Orcamento do projeto (servicos vendidos por orcamento, nunca por preco fixo).
-- SQL portavel (PostgreSQL e H2 em modo PostgreSQL).
--
-- Cada linha e uma REVISAO imutavel: o orcamento vigente e a revisao de maior numero.
-- Uma mudanca (ajuste de proposta, aprovacao ou aditivo) sempre gera uma nova linha e nunca
-- sobrescreve a anterior. No PostgreSQL a tabela e append-only (gatilho em V7_1 e REVOKE no callback).
-- Projeto sem revisao = projeto sem orcamento (funciona como antes).
CREATE TABLE project_budget_revisions (
    id            UUID          NOT NULL PRIMARY KEY,
    client_id     UUID          NOT NULL,
    project_id    UUID          NOT NULL,
    revision      INTEGER       NOT NULL,
    -- INICIAL (1a revisao), REVISAO (proposta ajustada), APROVACAO (proposta aprovada),
    -- ADITIVO (mudanca depois de aprovado).
    kind          VARCHAR(20)   NOT NULL,
    status        VARCHAR(20)   NOT NULL,
    amount_cents  BIGINT        NOT NULL,
    currency      VARCHAR(3)    NOT NULL DEFAULT 'BRL',
    description   VARCHAR(4000) NOT NULL,
    approved_on   DATE,
    note          VARCHAR(1000),
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    created_by    UUID REFERENCES users (id),
    CONSTRAINT uq_project_budget_revision UNIQUE (project_id, revision),
    CONSTRAINT fk_project_budget_project FOREIGN KEY (client_id, project_id) REFERENCES projects (client_id, id),
    CONSTRAINT ck_project_budget_revision CHECK (revision >= 1),
    CONSTRAINT ck_project_budget_amount CHECK (amount_cents > 0),
    CONSTRAINT ck_project_budget_currency CHECK (currency = 'BRL'),
    CONSTRAINT ck_project_budget_status CHECK (status IN ('PROPOSTO', 'APROVADO')),
    CONSTRAINT ck_project_budget_kind CHECK (kind IN ('INICIAL', 'REVISAO', 'APROVACAO', 'ADITIVO')),
    CONSTRAINT ck_project_budget_approved CHECK (status <> 'APROVADO' OR approved_on IS NOT NULL)
);
CREATE INDEX ix_project_budget_client_project ON project_budget_revisions (client_id, project_id, revision);

-- Soma do faturado por projeto (orcamento x faturas).
CREATE INDEX ix_invoices_project_status ON invoices (project_id, status);
