#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
bt="${BUILD_TOOLS:-$sdk/build-tools/35.0.0}"
jar="${ANDROID_JAR:-$sdk/platforms/android-35/android.jar}"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
mkdir "$out/classes"
python3 tools/pack.py "$out/assets"
if [[ -n "${ECJ:-}" ]]; then
    java -jar "$ECJ" -nowarn -1.8 -bootclasspath "$jar" -d "$out/classes" src/Ride.java
else
    javac --release 8 -classpath "$jar" -d "$out/classes" src/Ride.java
fi
"$bt/d8" --min-api 26 --lib "$jar" --output "$out" "$out"/classes/de/landwind/radtour/*.class
"$bt/aapt" package -f -M AndroidManifest.xml -S res -A "$out/assets" -I "$jar" -F "$out/base.apk"
zip -qj "$out/base.apk" "$out/classes.dex"
"$bt/zipalign" -f -p 4 "$out/base.apk" "$out/aligned.apk"
key="${LANDWIND_KEYSTORE:-$HOME/.android/landwind-dev.p12}"
if [[ ! -f "$key" ]]; then
    mkdir -p "$(dirname "$key")"
    keytool -genkeypair -keystore "$key" -alias landwind -keyalg RSA -keysize 3072 -validity 10000 \
      -storepass:env LANDWIND_PASS -dname "CN=Landwind Android"
fi
"$bt/apksigner" sign --ks "$key" --ks-pass env:LANDWIND_PASS --v4-signing-enabled false --out Landwind.apk "$out/aligned.apk"
"$bt/apksigner" verify --verbose Landwind.apk
sha256sum Landwind.apk > SHA256SUMS
