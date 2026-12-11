-- Fase 4: faturas (Stripe ou modo manual) e eventos de webhook.
-- SQL portavel (PostgreSQL e H2 em modo PostgreSQL). A fatura pertence a um cliente e,
-- opcionalmente, a um projeto do MESMO cliente (FK composta).

-- Cliente no gateway de pagamento (Stripe customer id), sincronizado na primeira emissao.
ALTER TABLE clients ADD COLUMN stripe_customer_id VARCHAR(100);

CREATE TABLE invoices (
    id                       UUID          NOT NULL PRIMARY KEY,
    client_id                UUID          NOT NULL REFERENCES clients (id),
    project_id               UUID,
    number                   VARCHAR(40)   NOT NULL,
    description              VARCHAR(500)  NOT NULL,
    amount_cents             BIGINT        NOT NULL,
    currency                 VARCHAR(3)    NOT NULL DEFAULT 'BRL',
    issue_date               DATE          NOT NULL,
    due_date                 DATE          NOT NULL,
    -- DRAFT: so o admin ve. OPEN/OVERDUE: aguardando pagamento. PAID e CANCELED sao finais.
    status                   VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    -- MANUAL: admin anexa o PDF e marca como paga. STRIPE: cobranca pelo Checkout.
    provider                 VARCHAR(20)   NOT NULL DEFAULT 'MANUAL',
    provider_session_id      VARCHAR(200),
    provider_payment_id      VARCHAR(200),
    payment_url              VARCHAR(2000),
    payment_url_expires_at   TIMESTAMP WITH TIME ZONE,
    pix_copy_paste           VARCHAR(1000),
    boleto_line              VARCHAR(200),
    boleto_url               VARCHAR(2000),
    -- PDF da fatura e da NFS-e: gravados uma vez (a fatura emitida nao troca de PDF).
    pdf_key                  VARCHAR(500),
    pdf_sha256               VARCHAR(64),
    nfse_number              VARCHAR(60),
    nfse_key                 VARCHAR(500),
    nfse_sha256              VARCHAR(64),
    paid_at                  TIMESTAMP WITH TIME ZONE,
    canceled_at              TIMESTAMP WITH TIME ZONE,
    cancel_reason            VARCHAR(500),
    issued_at                TIMESTAMP WITH TIME ZONE,
    issued_by                UUID REFERENCES users (id),
    row_version              BIGINT        NOT NULL DEFAULT 0,
    created_at               TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at               TIMESTAMP WITH TIME ZONE NOT NULL,
    created_by               UUID REFERENCES users (id),
    CONSTRAINT uq_invoices_number UNIQUE (number),
    CONSTRAINT uq_invoices_client_id UNIQUE (client_id, id),
    CONSTRAINT fk_invoices_project FOREIGN KEY (client_id, project_id) REFERENCES projects (client_id, id),
    CONSTRAINT ck_invoices_amount CHECK (amount_cents > 0),
    CONSTRAINT ck_invoices_currency CHECK (currency = 'BRL'),
    CONSTRAINT ck_invoices_status CHECK (status IN ('DRAFT', 'OPEN', 'PAID', 'OVERDUE', 'CANCELED')),
    CONSTRAINT ck_invoices_provider CHECK (provider IN ('MANUAL', 'STRIPE')),
    CONSTRAINT ck_invoices_dates CHECK (due_date >= issue_date),
    CONSTRAINT ck_invoices_issued CHECK (status IN ('DRAFT', 'CANCELED') OR issued_at IS NOT NULL),
    CONSTRAINT ck_invoices_paid CHECK (status <> 'PAID' OR paid_at IS NOT NULL)
);
CREATE INDEX ix_invoices_client_status ON invoices (client_id, status, due_date);
CREATE INDEX ix_invoices_session ON invoices (provider_session_id);

-- Eventos de webhook ja processados: a chave (provider, event_id) torna o processamento idempotente.
CREATE TABLE webhook_events (
    id          UUID         NOT NULL PRIMARY KEY,
    provider    VARCHAR(20)  NOT NULL,
    event_id    VARCHAR(200) NOT NULL,
    event_type  VARCHAR(100) NOT NULL,
    received_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_webhook_events UNIQUE (provider, event_id)
);
