#!/usr/bin/env bash
# Compile Strates et Strates Relais sans Gradle ni Android Studio (Ubuntu/Debian) :
#   sudo apt install aapt apksigner zipalign dalvik-exchange libandroid-23-java android-sdk-platform-23 openjdk-21-jdk-headless
#   ./build.sh            -> build/Strates.apk et build/StratesRelais.apk
# La clé de signature (strates.keystore) est créée au premier lancement et ignorée par git.
# Garde-la : Android refuse une mise à jour signée avec une autre clé, et les deux applis doivent partager la même.
set -euo pipefail
cd "$(dirname "$0")"
JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
KEY=${KEYSTORE:-strates.keystore}; PASS=${KEYSTORE_PASS:-strates}
rm -rf build
[ -f "$KEY" ] || keytool -genkeypair -keystore "$KEY" -storepass "$PASS" -keypass "$PASS" -alias strates \
  -keyalg RSA -keysize 3072 -validity 20000 -dname "CN=Strates"
compile() { # dossier source, nom de l'APK
  local S=$1 B=build/$1; mkdir -p "$B/classes" "$B/gen"
  aapt package -f -m -J "$B/gen" -M "$S/AndroidManifest.xml" -S "$S/res" -I "$JAR"
  javac -nowarn -Xlint:-options -encoding UTF-8 -source 8 -target 8 -bootclasspath "$JAR" -d "$B/classes" \
    $(find "$S/src" "$B/gen" -name '*.java')
  dalvik-exchange --dex --min-sdk-version=26 --output="$B/classes.dex" "$B/classes"
  aapt package -f -M "$S/AndroidManifest.xml" -S "$S/res" $([ -d "$S/assets" ] && echo "-A $S/assets") -I "$JAR" \
    --min-sdk-version 26 --target-sdk-version 35 -0 arsc -F "$B/u.apk"
  (cd "$B" && aapt add u.apk classes.dex >/dev/null)
  zipalign -f -p 4 "$B/u.apk" "$B/a.apk"
  apksigner sign --ks "$KEY" --ks-pass "pass:$PASS" --out "build/$2.apk" "$B/a.apk"
  echo "OK : build/$2.apk"
}
compile app Strates
compile relais StratesRelais
