#!/usr/bin/env bash
# Libera o celular para acessar a API (8080) e o Expo (8081) neste computador (Linux com ufw).
# So libera para a rede local (192.168.x.x, 10.x.x.x, 172.16-31.x.x). Uso: ./liberar-rede.sh (pede a senha do sudo).
set -euo pipefail

if ! command -v ufw >/dev/null 2>&1; then
  echo "ufw nao esta instalado: nao ha firewall do ufw bloqueando as portas."
  exit 0
fi

for net in 192.168.0.0/16 10.0.0.0/8 172.16.0.0/12; do
  sudo ufw allow from "$net" to any port 8080,8081 proto tcp comment 'QWERTY Portal (API e Expo)'
done

echo
sudo ufw status | grep -E "8080|8081" || true
echo "Pronto. O celular na mesma rede Wi-Fi ja pode conectar. IP deste computador: $(hostname -I | awk '{print $1}')"
