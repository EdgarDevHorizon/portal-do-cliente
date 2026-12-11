#!/usr/bin/env bash
# Inicia o app mobile (Expo). Uso: ./iniciar-app.sh
# Para o modo demonstracao (sem backend): ./iniciar-app.sh mock
set -euo pipefail
cd "$(dirname "$0")"

# Node instalado pelo nvm (sem sudo), se existir.
export NVM_DIR="${NVM_DIR:-$HOME/.nvm}"
# shellcheck disable=SC1091
[ -s "$NVM_DIR/nvm.sh" ] && . "$NVM_DIR/nvm.sh"

if [ ! -d node_modules ]; then
  echo "Instalando dependencias pela primeira vez..."
  npm ci
fi

if [ "${1:-}" = "mock" ]; then
  exec npm run start:mock
else
  exec npx expo start --clear
fi
