#!/usr/bin/env bash
# Builds CozyBikeWorld.apk with the official Android SDK tools (no Gradle needed).
# Needs: JDK 17, python3 and an Android SDK ($ANDROID_HOME) with a platform and build-tools.
# GitHub Actions runners already have all of this installed.
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
[ -n "$SDK" ] || { echo "Bitte ANDROID_HOME setzen."; exit 1; }
BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)
PLAT=$(ls -d "$SDK"/platforms/android-* | sort -V | tail -1)
echo "Build-Tools: $BT  Plattform: $PLAT"

B=build; rm -rf "$B"; mkdir -p "$B/classes" "$B/dex" "$B/apk"
javac -source 1.8 -target 1.8 -bootclasspath "$PLAT/android.jar" -d "$B/classes" app/java/de/cozybike/world/*.java
"$BT/d8" --lib "$PLAT/android.jar" --min-api 21 --output "$B/dex" $(find "$B/classes" -name '*.class')
python3 tools/make_manifest.py "$B/apk/AndroidManifest.xml"

python3 - "$B" <<'EOF'
import sys, zipfile, os
b = sys.argv[1]
with zipfile.ZipFile(f"{b}/unsigned.apk", "w", zipfile.ZIP_DEFLATED) as z:
    z.write(f"{b}/apk/AndroidManifest.xml", "AndroidManifest.xml")
    z.write(f"{b}/dex/classes.dex", "classes.dex")
    for f in sorted(os.listdir("app/assets")):
        z.write(f"app/assets/{f}", f"assets/{f}")
EOF

"$BT/zipalign" -f 4 "$B/unsigned.apk" "$B/aligned.apk"
KS=debug.keystore
[ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -storepass android -keypass android -alias cozybike \
  -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Cozy Bike World"
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android --ks-key-alias cozybike \
  --out ../CozyBikeWorld.apk "$B/aligned.apk"
"$BT/apksigner" verify --verbose ../CozyBikeWorld.apk | head -5
echo "Fertig: CozyBikeWorld.apk"
