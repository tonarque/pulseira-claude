#!/usr/bin/env bash
# Troca a assinatura de teste do APK pela fixa. Sem o segredo, deixa o APK como esta.
set -euo pipefail
apk=$1
aqui=$(dirname "$0")
if [ -z "${ASSINATURA:-}" ]; then
  echo "::notice::Segredo ASSINATURA ausente. O APK saiu com assinatura de teste."
  exit 0
fi
pasta=$(mktemp -d)
trap 'rm -rf "$pasta"' EXIT
SENHA_COFRE=$(openssl rand -hex 32)
export SENHA_COFRE
python3 -m venv "$pasta/py"
"$pasta/py/bin/pip" install -q --require-hashes --only-binary=:all: -r "$aqui/requirements.txt"
"$pasta/py/bin/python" "$aqui/gerar.py" "$pasta/cofre.p12" | tee "$pasta/saida"
unset ASSINATURA
digital=$(awk '{print $NF}' "$pasta/saida")
esperada=$(tr -d '[:space:]' < "$aqui/certificado.txt" 2>/dev/null || true)
if [ -n "$esperada" ] && [ "$digital" != "$esperada" ]; then
  echo "::error::A assinatura mudou. O segredo ASSINATURA nao e o original."
  exit 1
fi
ferramenta=$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)apksigner
"$ferramenta" sign --ks "$pasta/cofre.p12" --ks-type PKCS12 --ks-key-alias app --ks-pass env:SENHA_COFRE "$apk"
"$ferramenta" verify --print-certs "$apk" | tee "$pasta/certs"
grep -qi "$digital" "$pasta/certs"
echo "::notice::APK assinado com a chave fixa."
