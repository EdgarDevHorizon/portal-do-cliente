-- S2 e S3: etapas do projeto, entregaveis e versoes.
-- SQL portavel (PostgreSQL e H2 em modo PostgreSQL). Toda tabela tem client_id e FKs compostas
-- (client_id, ...) impedem ligar um objeto do cliente A a um objeto do cliente B.

CREATE TABLE project_stages (
    id             UUID         NOT NULL PRIMARY KEY,
    client_id      UUID         NOT NULL,
    project_id     UUID         NOT NULL,
    name           VARCHAR(120) NOT NULL,
    position       INTEGER      NOT NULL,
    status         VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    owner_id       UUID REFERENCES users (id),
    start_date     DATE,
    due_date       DATE,
    completed_at   TIMESTAMP WITH TIME ZONE,
    client_visible BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    created_by     UUID REFERENCES users (id),
    deleted_at     TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uq_project_stages_client_id UNIQUE (client_id, id),
    CONSTRAINT fk_project_stages_project FOREIGN KEY (client_id, project_id) REFERENCES projects (client_id, id),
    CONSTRAINT ck_project_stages_status CHECK (status IN ('PENDING', 'IN_PROGRESS', 'WAITING_CLIENT', 'DONE', 'BLOCKED')),
    CONSTRAINT ck_project_stages_position CHECK (position >= 1)
);
CREATE INDEX ix_project_stages_project ON project_stages (client_id, project_id, position);

CREATE TABLE deliverables (
    id                  UUID         NOT NULL PRIMARY KEY,
    client_id           UUID         NOT NULL,
    project_id          UUID         NOT NULL,
    stage_id            UUID,
    title               VARCHAR(200) NOT NULL,
    description         VARCHAR(4000),
    media_kind          VARCHAR(10)  NOT NULL,
    review_status       VARCHAR(20)  NOT NULL DEFAULT 'AWAITING_UPLOAD',
    current_version_id  UUID,
    approved_version_id UUID,
    due_date            DATE,
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    created_by          UUID REFERENCES users (id),
    deleted_at          TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uq_deliverables_client_id UNIQUE (client_id, id),
    CONSTRAINT fk_deliverables_project FOREIGN KEY (client_id, project_id) REFERENCES projects (client_id, id),
    CONSTRAINT fk_deliverables_stage FOREIGN KEY (client_id, stage_id) REFERENCES project_stages (client_id, id),
    CONSTRAINT ck_deliverables_media CHECK (media_kind IN ('VIDEO', 'IMAGE', 'PDF')),
    CONSTRAINT ck_deliverables_review CHECK (review_status IN ('AWAITING_UPLOAD', 'IN_REVIEW', 'CHANGES_REQUESTED', 'APPROVED'))
);
CREATE INDEX ix_deliverables_project ON deliverables (client_id, project_id);

-- Versao: arquivo imutavel. O sha256 e calculado pelo servidor no upload e e a base da prova de aprovacao.
CREATE TABLE deliverable_versions (
    id                UUID          NOT NULL PRIMARY KEY,
    client_id         UUID          NOT NULL,
    project_id        UUID          NOT NULL,
    deliverable_id    UUID          NOT NULL,
    version_number    INTEGER       NOT NULL,
    processing_status VARCHAR(20)   NOT NULL,
    review_status     VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    storage_provider  VARCHAR(30)   NOT NULL,
    storage_key       VARCHAR(500),
    stream_uid        VARCHAR(100),
    original_filename VARCHAR(300)  NOT NULL,
    mime_type         VARCHAR(100)  NOT NULL,
    size_bytes        BIGINT        NOT NULL,
    sha256            VARCHAR(64)   NOT NULL,
    duration_ms       BIGINT,
    fps               DOUBLE PRECISION,
    width             INTEGER,
    height            INTEGER,
    change_notes      VARCHAR(2000),
    uploaded_by       UUID          NOT NULL REFERENCES users (id),
    published_by      UUID REFERENCES users (id),
    published_at      TIMESTAMP WITH TIME ZONE,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_versions_client_id UNIQUE (client_id, id),
    CONSTRAINT uq_versions_number UNIQUE (deliverable_id, version_number),
    CONSTRAINT fk_versions_deliverable FOREIGN KEY (client_id, deliverable_id) REFERENCES deliverables (client_id, id),
    CONSTRAINT fk_versions_project FOREIGN KEY (client_id, project_id) REFERENCES projects (client_id, id),
    CONSTRAINT ck_versions_processing CHECK (processing_status IN ('UPLOADING', 'PROCESSING', 'READY', 'FAILED')),
    CONSTRAINT ck_versions_review CHECK (review_status IN ('DRAFT', 'IN_REVIEW', 'CHANGES_REQUESTED', 'APPROVED', 'SUPERSEDED')),
    CONSTRAINT ck_versions_sha256 CHECK (LENGTH(sha256) = 64),
    CONSTRAINT ck_versions_size CHECK (size_bytes >= 0),
    CONSTRAINT ck_versions_published CHECK (review_status = 'DRAFT' OR published_at IS NOT NULL)
);
CREATE INDEX ix_versions_deliverable ON deliverable_versions (client_id, deliverable_id, version_number);

-- Ponteiros do entregavel para versoes do mesmo cliente.
ALTER TABLE deliverables ADD CONSTRAINT fk_deliverables_current_version
    FOREIGN KEY (client_id, current_version_id) REFERENCES deliverable_versions (client_id, id);
ALTER TABLE deliverables ADD CONSTRAINT fk_deliverables_approved_version
    FOREIGN KEY (client_id, approved_version_id) REFERENCES deliverable_versions (client_id, id);

-- A FK de approvals para a versao, prevista na V2, entra agora que a tabela existe.
ALTER TABLE approvals ADD CONSTRAINT fk_approvals_version
    FOREIGN KEY (client_id, version_id) REFERENCES deliverable_versions (client_id, id);
ALTER TABLE approvals ADD CONSTRAINT fk_approvals_deliverable
    FOREIGN KEY (client_id, deliverable_id) REFERENCES deliverables (client_id, id);
