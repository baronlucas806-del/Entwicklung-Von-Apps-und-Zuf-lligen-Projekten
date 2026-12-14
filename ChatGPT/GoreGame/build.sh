#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
bt="${BUILD_TOOLS:-$sdk/build-tools/35.0.0}"
jar="${ANDROID_JAR:-$sdk/platforms/android-35/android.jar}"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
mkdir "$out/classes" "$out/assets"
# One self-contained document. WebView never resolves separate font, image or script URLs.
python3 tools/standalone.py "$out/assets/index.html"
if [[ -n "${ECJ:-}" ]]; then
    java -jar "$ECJ" -nowarn -1.8 -bootclasspath "$jar" -d "$out/classes" src/Game.java
else
    javac --release 8 -classpath "$jar" -d "$out/classes" src/Game.java
fi
"$bt/d8" --min-api 26 --lib "$jar" --output "$out" "$out"/classes/de/goregame/city/*.class
"$bt/aapt" package -f -M AndroidManifest.xml -S res -A "$out/assets" -I "$jar" -F "$out/base.apk"
zip -qj "$out/base.apk" "$out/classes.dex"
"$bt/zipalign" -f -p 4 "$out/base.apk" "$out/aligned.apk"
key="${GOREGAME_KEYSTORE:-$HOME/.android/goregame-dev.p12}"
: "${GOREGAME_PASS:?Bitte GOREGAME_PASS für den lokalen Signaturschlüssel setzen}"
if [[ ! -f "$key" ]]; then
    mkdir -p "$(dirname "$key")"
    keytool -genkeypair -keystore "$key" -alias goregame -keyalg RSA -keysize 3072 -validity 10000 \
      -storepass:env GOREGAME_PASS -dname "CN=GoreGame Development"
fi
"$bt/apksigner" sign --ks "$key" --ks-pass env:GOREGAME_PASS --v4-signing-enabled false --out GoreGame.apk "$out/aligned.apk"
"$bt/apksigner" verify --verbose GoreGame.apk
sha256sum GoreGame.apk > SHA256SUMS
