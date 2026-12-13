#!/usr/bin/env bash
# Baut Sonnenpfad.apk ohne Gradle – nur mit den Android-SDK-Build-Tools.
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)
PLAT=$(ls -d "$SDK"/platforms/android-* | sort -V | tail -1)
JAR="$PLAT/android.jar"
echo "Build-Tools: $BT"
echo "Plattform:   $PLAT"

OUT=build
rm -rf "$OUT"
mkdir -p "$OUT/classes" "$OUT/dex"

"$BT/aapt2" compile --dir res -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/base.apk" -I "$JAR" \
  --manifest AndroidManifest.xml -A assets "$OUT/res.zip" \
  --min-sdk-version 24 --target-sdk-version 34 \
  --version-code 1 --version-name 1.0

javac -encoding UTF-8 -source 8 -target 8 -nowarn -bootclasspath "$JAR" \
  -d "$OUT/classes" $(find java -name '*.java')
"$BT/d8" --min-api 24 --lib "$JAR" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')

cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex" && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

if [ ! -f debug.keystore ]; then
  keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US"
fi
"$BT/apksigner" sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias androiddebugkey --out ../Sonnenpfad.apk "$OUT/aligned.apk"
"$BT/apksigner" verify ../Sonnenpfad.apk
ls -la ../Sonnenpfad.apk
