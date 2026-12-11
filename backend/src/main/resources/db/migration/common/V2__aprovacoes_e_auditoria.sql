-- Tabelas append-only acessadas via JdbcTemplate (sem JPA).
-- UPDATE/DELETE sao bloqueados por gatilho na migration V3 especifica de cada banco.

-- Registro imutavel de decisao sobre uma versao. A FK para deliverable_versions
-- entra na S3, quando a tabela de versoes existir.
CREATE TABLE approvals (
    id                         UUID         NOT NULL PRIMARY KEY,
    client_id                  UUID         NOT NULL,
    project_id                 UUID         NOT NULL,
    deliverable_id             UUID         NOT NULL,
    version_id                 UUID         NOT NULL,
    version_number             INTEGER      NOT NULL,
    decision                   VARCHAR(20)  NOT NULL,
    decided_by                 UUID         NOT NULL REFERENCES users (id),
    decided_by_name            VARCHAR(200) NOT NULL,
    decided_by_email           VARCHAR(320) NOT NULL,
    decided_at                 TIMESTAMP WITH TIME ZONE NOT NULL,
    asset_sha256               VARCHAR(64)  NOT NULL,
    note                       VARCHAR(2000),
    open_comments_count        INTEGER      NOT NULL DEFAULT 0,
    acknowledged_open_comments BOOLEAN      NOT NULL DEFAULT FALSE,
    ip                         VARCHAR(45),
    user_agent                 VARCHAR(500),
    idempotency_key            VARCHAR(100) NOT NULL,
    CONSTRAINT fk_approvals_project FOREIGN KEY (client_id, project_id) REFERENCES projects (client_id, id),
    CONSTRAINT ck_approvals_decision CHECK (decision IN ('APPROVED', 'CHANGES_REQUESTED')),
    CONSTRAINT uq_approvals_idempotency UNIQUE (decided_by, idempotency_key)
);
CREATE INDEX ix_approvals_client_deliverable ON approvals (client_id, deliverable_id, decided_at);

CREATE TABLE audit_log (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    occurred_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    actor_id       UUID,
    actor_type     VARCHAR(20)  NOT NULL,
    client_id      UUID,
    project_id     UUID,
    entity_type    VARCHAR(40)  NOT NULL,
    entity_id      UUID,
    action         VARCHAR(40)  NOT NULL,
    before_data    ${json_type},
    after_data     ${json_type},
    client_visible BOOLEAN      NOT NULL DEFAULT FALSE,
    ip             VARCHAR(45),
    user_agent     VARCHAR(500),
    request_id     VARCHAR(100),
    CONSTRAINT ck_audit_actor_type CHECK (actor_type IN ('USER', 'SYSTEM', 'WEBHOOK'))
);
CREATE INDEX ix_audit_client_time ON audit_log (client_id, occurred_at);
CREATE INDEX ix_audit_entity ON audit_log (entity_type, entity_id, occurred_at);
CREATE INDEX ix_audit_actor ON audit_log (actor_id, occurred_at);
