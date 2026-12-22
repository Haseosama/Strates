#!/usr/bin/env bash
# Compile Strates sans Gradle ni Android Studio (Ubuntu/Debian) :
#   sudo apt install aapt apksigner zipalign dalvik-exchange libandroid-23-java android-sdk-platform-23 openjdk-21-jdk-headless
#   ./build.sh            -> build/Strates.apk
# La clé de signature (strates.keystore) est créée au premier lancement et ignorée par git.
# Garde-la : Android refuse une mise à jour signée avec une autre clé.
set -euo pipefail
cd "$(dirname "$0")"
JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
KEY=${KEYSTORE:-strates.keystore}; PASS=${KEYSTORE_PASS:-strates}
rm -rf build; mkdir -p build/classes build/gen
aapt package -f -m -J build/gen -M app/AndroidManifest.xml -S app/res -I "$JAR"
javac -nowarn -Xlint:-options -encoding UTF-8 -source 8 -target 8 -bootclasspath "$JAR" -d build/classes \
  $(find app/src build/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=26 --output=build/classes.dex build/classes
aapt package -f -M app/AndroidManifest.xml -S app/res -A app/assets -I "$JAR" \
  --min-sdk-version 26 --target-sdk-version 35 -0 arsc -F build/u.apk
(cd build && aapt add u.apk classes.dex >/dev/null)
zipalign -f -p 4 build/u.apk build/a.apk
[ -f "$KEY" ] || keytool -genkeypair -keystore "$KEY" -storepass "$PASS" -keypass "$PASS" -alias strates \
  -keyalg RSA -keysize 3072 -validity 20000 -dname "CN=Strates"
apksigner sign --ks "$KEY" --ks-pass "pass:$PASS" --out build/Strates.apk build/a.apk
echo "OK : build/Strates.apk"
