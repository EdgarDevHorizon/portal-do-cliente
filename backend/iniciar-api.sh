#!/usr/bin/env bash
# Sobe a API do Portal QWERTY (profile dev) carregando as variaveis do arquivo .env.
# Uso: ./iniciar-api.sh (dentro de backend/ ou de qualquer pasta).
set -uo pipefail
cd "$(dirname "$0")"

# Aberto com dois cliques, o terminal fecharia sem mostrar o erro: espera um Enter antes de sair.
pausar() { echo; read -r -p "Pressione Enter para fechar..." _ || true; }
trap pausar EXIT

# A API normalmente roda no Docker (docker-compose.yml da raiz). Se ja houver algo na porta 8080, nao sobe outra.
if curl -s -m 3 -o /dev/null http://localhost:8080/api/v1/ai/status; then
  echo "A API ja esta rodando em http://localhost:8080 (provavelmente no Docker). Nada a fazer."
  echo "Para ver os containers: docker ps    Para reiniciar: docker compose --env-file .env.docker restart api (na raiz)"
  exit 0
fi

if [ ! -f .env ]; then
  echo "[ERRO] Arquivo .env nao encontrado em $PWD (copie de .env.example)." >&2
  exit 1
fi

# Exporta cada linha CHAVE=valor do .env (ignora comentarios e linhas vazias; aceita CRLF do Windows).
while IFS= read -r line || [ -n "$line" ]; do
  line="${line%$'\r'}"
  case "$line" in ''|'#'*) continue ;; esac
  export "${line%%=*}=${line#*=}"
done < .env

echo "Usando Java: $(java -version 2>&1 | head -n 1)"
echo "Subindo a API fora do Docker (profile dev): precisa de PostgreSQL e MongoDB acessiveis pelos enderecos do .env."
./mvnw spring-boot:run
