-- Avaliacao do app pelos usuarios (nota de 1 a 5 e comentario opcional).
-- Uma avaliacao por usuario: avaliar de novo substitui a anterior.
-- SQL portavel (PostgreSQL e H2 em modo PostgreSQL).
CREATE TABLE app_ratings (
    id          UUID          NOT NULL PRIMARY KEY,
    user_id     UUID          NOT NULL REFERENCES users (id),
    -- Cliente do usuario no momento da avaliacao (null para a equipe QWERTY).
    client_id   UUID          REFERENCES clients (id),
    score       SMALLINT      NOT NULL,
    comment     VARCHAR(1000),
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    version     BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uq_app_ratings_user UNIQUE (user_id),
    CONSTRAINT ck_app_ratings_score CHECK (score BETWEEN 1 AND 5)
);
CREATE INDEX ix_app_ratings_updated ON app_ratings (updated_at);

-- Pagamentos por mes no painel de rendimentos.
CREATE INDEX ix_invoices_paid_at ON invoices (paid_at);
