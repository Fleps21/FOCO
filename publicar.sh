#!/usr/bin/env bash
# Publica uma versão nova no GitHub para a atualização automática do app.
# Uso: ./publicar.sh USUARIO_GITHUB VERSAO CODIGO "notas da versão"
# Ex.: ./publicar.sh edyexemplo 2.6 8 "Lembretes e correções"
# Requer: gh autenticado (gh auth login) e o APK já compilado (./build-apk.sh).
set -euo pipefail
cd "$(dirname "$0")"

USER_GH="${1:?informe o usuário do GitHub}"
VERSION="${2:?informe a versão, ex.: 2.6}"
CODE="${3:?informe o versionCode, ex.: 8}"
NOTES="${4:-Nova versão do foco}"
APK="FOCO-v${VERSION}.apk"

[ -f foco.apk ] || { echo "Compile antes com ./build-apk.sh"; exit 1; }
cp foco.apk "$APK"

echo "==> Atualizando update.json"
cat > update.json <<EOF
{"versionCode": ${CODE}, "versionName": "${VERSION}", "apkUrl": "https://github.com/${USER_GH}/foco/releases/download/v${VERSION}/${APK}", "notes": "${NOTES}"}
EOF

echo "==> Commit e push"
git add -A
git commit -m "foco v${VERSION}: ${NOTES}" || echo "(nada novo para commitar)"
git push

echo "==> Release no GitHub com o APK"
gh release create "v${VERSION}" "$APK" --repo "${USER_GH}/foco" \
  --title "foco v${VERSION}" --notes "${NOTES}" \
  || gh release upload "v${VERSION}" "$APK" --repo "${USER_GH}/foco" --clobber

rm -f "$APK"
echo "Publicado! O app vai oferecer a v${VERSION} ao abrir."
echo "Endereço de atualização: https://raw.githubusercontent.com/${USER_GH}/foco/main/update.json"
