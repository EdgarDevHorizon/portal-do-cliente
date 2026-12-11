-- S1: identidade e tenancy.
-- SQL portavel (PostgreSQL e H2 em modo PostgreSQL). UUIDs sao gerados pela aplicacao.
-- Isolamento: toda tabela com dado de cliente tem client_id, e FKs compostas (client_id, id)
-- impedem que um objeto do cliente A aponte para um objeto do cliente B.

CREATE TABLE clients (
    id            UUID         NOT NULL PRIMARY KEY,
    name          VARCHAR(200) NOT NULL,
    legal_name    VARCHAR(300),
    cnpj          VARCHAR(18),
    billing_email VARCHAR(320),
    status        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    created_by    UUID,
    deleted_at    TIMESTAMP WITH TIME ZONE,
    CONSTRAINT ck_clients_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT uq_clients_cnpj UNIQUE (cnpj)
);

CREATE TABLE users (
    id            UUID         NOT NULL PRIMARY KEY,
    -- sempre gravado em minusculas pela aplicacao
    email         VARCHAR(320) NOT NULL,
    full_name     VARCHAR(200) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL,
    client_id     UUID REFERENCES clients (id),
    is_active     BOOLEAN      NOT NULL DEFAULT TRUE,
    last_login_at TIMESTAMP WITH TIME ZONE,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT uq_users_client_id UNIQUE (client_id, id),
    CONSTRAINT ck_users_role CHECK (role IN ('ADMIN', 'STAFF', 'CLIENT')),
    -- usuario do cliente sempre pertence a um cliente; equipe QWERTY nunca
    CONSTRAINT ck_users_role_client CHECK (
        (role = 'CLIENT' AND client_id IS NOT NULL) OR (role <> 'CLIENT' AND client_id IS NULL)
    )
);
CREATE INDEX ix_users_client ON users (client_id);

CREATE TABLE projects (
    id           UUID         NOT NULL PRIMARY KEY,
    client_id    UUID         NOT NULL REFERENCES clients (id),
    code         VARCHAR(40)  NOT NULL,
    name         VARCHAR(200) NOT NULL,
    description  VARCHAR(4000),
    service_type VARCHAR(20)  NOT NULL,
    status       VARCHAR(20)  NOT NULL DEFAULT 'PLANNING',
    pm_id        UUID REFERENCES users (id),
    start_date   DATE,
    due_date     DATE,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    created_by   UUID REFERENCES users (id),
    deleted_at   TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uq_projects_code UNIQUE (code),
    CONSTRAINT uq_projects_client_id UNIQUE (client_id, id),
    CONSTRAINT ck_projects_service CHECK (service_type IN ('VIDEO', 'WEBSITE', 'APP', 'MARKETING', 'AI_CHATBOT', 'OTHER')),
    CONSTRAINT ck_projects_status CHECK (status IN ('PLANNING', 'IN_PROGRESS', 'IN_REVIEW', 'ON_HOLD', 'COMPLETED', 'CANCELED'))
);
CREATE INDEX ix_projects_client_status ON projects (client_id, status);

-- Vinculo usuario-projeto. Define o que cada usuario (exceto admin) enxerga.
-- user_client_id: cliente do usuario (NULL para equipe QWERTY). A FK composta garante
-- que um usuario do cliente so pode ser vinculado a projetos do proprio cliente.
CREATE TABLE project_members (
    project_id     UUID    NOT NULL,
    client_id      UUID    NOT NULL,
    user_id        UUID    NOT NULL REFERENCES users (id),
    user_client_id UUID,
    is_approver    BOOLEAN NOT NULL DEFAULT FALSE,
    added_by       UUID REFERENCES users (id),
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_project_members PRIMARY KEY (project_id, user_id),
    CONSTRAINT fk_project_members_project FOREIGN KEY (client_id, project_id) REFERENCES projects (client_id, id),
    CONSTRAINT fk_project_members_user_client FOREIGN KEY (user_client_id, user_id) REFERENCES users (client_id, id),
    CONSTRAINT ck_project_members_same_client CHECK (user_client_id IS NULL OR user_client_id = client_id),
    -- so usuario do cliente pode ser o aprovador designado
    CONSTRAINT ck_project_members_approver CHECK (is_approver = FALSE OR user_client_id IS NOT NULL)
);
CREATE INDEX ix_project_members_user ON project_members (user_id);
CREATE INDEX ix_project_members_client_project ON project_members (client_id, project_id);

-- Convites: guarda so o hash SHA-256 do token. Uso unico, expira em 7 dias.
-- client_id NULL = convite para a equipe QWERTY.
CREATE TABLE invitations (
    id          UUID         NOT NULL PRIMARY KEY,
    client_id   UUID REFERENCES clients (id),
    email       VARCHAR(320) NOT NULL,
    role        VARCHAR(20)  NOT NULL,
    token_hash  VARCHAR(64)  NOT NULL,
    expires_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    accepted_at TIMESTAMP WITH TIME ZONE,
    invited_by  UUID REFERENCES users (id),
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_invitations_token UNIQUE (token_hash),
    CONSTRAINT ck_invitations_role CHECK (role IN ('ADMIN', 'STAFF', 'CLIENT')),
    CONSTRAINT ck_invitations_role_client CHECK (
        (role = 'CLIENT' AND client_id IS NOT NULL) OR (role <> 'CLIENT' AND client_id IS NULL)
    )
);
CREATE INDEX ix_invitations_client ON invitations (client_id);
