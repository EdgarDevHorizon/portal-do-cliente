-- Fecha uma brecha da V1: com user_client_id NULL, a FK composta (user_client_id, user_id)
-- nao e verificada (MATCH SIMPLE). Assim um usuario CLIENT podia ser gravado como se fosse
-- da equipe e vinculado a projeto de outro cliente, se a aplicacao tivesse bug.
-- Agora o papel do usuario e copiado para o vinculo e conferido por FK, e CLIENT exige user_client_id.

ALTER TABLE users ADD CONSTRAINT uq_users_id_role UNIQUE (id, role);

ALTER TABLE project_members ADD COLUMN user_role VARCHAR(20);
UPDATE project_members
   SET user_role = (SELECT u.role FROM users u WHERE u.id = project_members.user_id);
ALTER TABLE project_members ALTER COLUMN user_role SET NOT NULL;

-- ON UPDATE CASCADE: promover STAFF a ADMIN continua possivel. Trocar CLIENT por papel da
-- equipe e barrado pela FK (user_client_id, user_id) e pelo CHECK abaixo.
ALTER TABLE project_members ADD CONSTRAINT fk_project_members_user_role
    FOREIGN KEY (user_id, user_role) REFERENCES users (id, role) ON UPDATE CASCADE;

ALTER TABLE project_members ADD CONSTRAINT ck_project_members_role_client CHECK (
    (user_role = 'CLIENT' AND user_client_id IS NOT NULL) OR (user_role <> 'CLIENT' AND user_client_id IS NULL)
);
