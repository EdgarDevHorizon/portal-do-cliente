#!/usr/bin/env bash
# Roda uma vez, na primeira subida do PostgreSQL do docker-compose: cria a role da API (so DML).
# O dono das tabelas e o POSTGRES_USER, usado pelo Flyway. Veja docs/banco-de-dados.md.
set -euo pipefail
psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" \
  -v app_role="$APP_DB_USER" -v app_password="$APP_DB_PASSWORD" \
  -f /docker-init/criar-role-da-aplicacao.sql
