#!/usr/bin/env bash
# Builds SlideOS.apk without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner.
set -euo pipefail
cd "$(dirname "$0")"
SDK="$LOCALAPPDATA/Android/Sdk"
BT="$SDK/build-tools/36.1.0"
JAR="$SDK/platforms/android-34/android.jar"
export JAVA_HOME="/c/Program Files/Java/jdk-21"
export PATH="$JAVA_HOME/bin:$PATH"

rm -rf build
mkdir -p build/classes build/dex build/gen assets

"$BT/aapt2.exe" compile --dir res -o build/res.zip
"$BT/aapt2.exe" link -o build/base.apk -I "$JAR" --manifest AndroidManifest.xml -A assets --java build/gen build/res.zip

javac -nowarn -Xlint:-options -source 8 -target 8 -bootclasspath "$JAR" -d build/classes $(find src build/gen -name "*.java")
"$BT/d8.bat" --min-api 26 --release --lib "$JAR" --output build/dex $(find build/classes -name '*.class')

(cd build/dex && "$BT/aapt.exe" add ../base.apk classes.dex >/dev/null)
"$BT/zipalign.exe" -f -p 4 build/base.apk build/aligned.apk

if [ ! -f debug.keystore ]; then
  keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias slide \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=SlideOS" >/dev/null 2>&1
fi
"$BT/apksigner.bat" sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android --out SlideOS.apk build/aligned.apk
ls -la SlideOS.apk
