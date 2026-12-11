-- Convite de cliente ligado a um projeto: ao aceitar, a pessoa ja entra no projeto
-- (e vira a aprovadora, se o convite pedir). Convites antigos seguem sem projeto.
-- SQL portavel (PostgreSQL e H2 em modo PostgreSQL).
ALTER TABLE invitations ADD COLUMN project_id UUID;
ALTER TABLE invitations ADD COLUMN is_approver BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE invitations ADD CONSTRAINT fk_invitations_project
    FOREIGN KEY (client_id, project_id) REFERENCES projects (client_id, id);
ALTER TABLE invitations ADD CONSTRAINT ck_invitations_approver
    CHECK (is_approver = FALSE OR project_id IS NOT NULL);
