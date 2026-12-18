#!/usr/bin/env bash
# Compila o APK do FOCO sem Gradle: aapt2 + javac + d8 + zipalign + apksigner.
# Requer: JDK 17 e Android SDK com platforms;android-34 e build-tools;34.0.0
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_SDK_ROOT:-$PWD/sdk}"
BT="$SDK/build-tools/34.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
OUT="$PWD/build"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex" "$OUT/compiled" android/assets
cp www/index.html android/assets/index.html

echo "==> Compilando recursos"
"$BT/aapt2" compile --dir android/res -o "$OUT/compiled/res.zip"

echo "==> Ligando APK (manifest + recursos + assets)"
"$BT/aapt2" link \
  -I "$ANDROID_JAR" \
  --manifest android/AndroidManifest.xml \
  -A android/assets \
  --java "$OUT/gen" \
  -o "$OUT/foco-unsigned.apk" \
  "$OUT/compiled/res.zip"

echo "==> Compilando Java"
find android/src "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -encoding UTF-8 -source 8 -target 8 \
  -cp "$ANDROID_JAR" \
  -d "$OUT/classes" @"$OUT/sources.txt"

echo "==> Gerando classes.dex (d8)"
"$BT/d8" --lib "$ANDROID_JAR" --min-api 24 --output "$OUT/dex" \
  $(find "$OUT/classes" -name '*.class')

echo "==> Empacotando e alinhando"
cp "$OUT/foco-unsigned.apk" "$OUT/foco-unaligned.apk"
(cd "$OUT/dex" && zip -q "$OUT/foco-unaligned.apk" classes.dex)
"$BT/zipalign" -f 4 "$OUT/foco-unaligned.apk" "$OUT/foco-aligned.apk"

echo "==> Assinando"
KEYSTORE="$PWD/foco.keystore"
# Senha fora do repositório: variável de ambiente ou arquivo .keypass (ignorado pelo git)
KEYPASS="${FOCO_KEY_PASS:-$(cat .keypass 2>/dev/null || true)}"
[ -n "$KEYPASS" ] || { echo "Defina FOCO_KEY_PASS ou crie o arquivo .keypass"; exit 1; }
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -v -keystore "$KEYSTORE" -alias foco \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$KEYPASS" -keypass "$KEYPASS" \
    -dname "CN=FOCO, OU=Apps, O=Edy, L=Brasil, ST=BR, C=BR"
fi
"$BT/apksigner" sign \
  --ks "$KEYSTORE" --ks-key-alias foco \
  --ks-pass "pass:$KEYPASS" --key-pass "pass:$KEYPASS" \
  --out "$PWD/foco.apk" "$OUT/foco-aligned.apk"

echo "==> Verificando"
"$BT/apksigner" verify --verbose --print-certs "$PWD/foco.apk" > "$OUT/verify.txt"
head -12 "$OUT/verify.txt"
"$BT/aapt2" dump badging "$PWD/foco.apk" > "$OUT/badging.txt"
head -8 "$OUT/badging.txt"
ls -lh "$PWD/foco.apk"
echo "APK_OK"
