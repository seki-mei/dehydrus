#!/bin/sh
# Debian/Ubuntu: apt install aapt apksigner zipalign dalvik-exchange libandroid-23-java default-jdk-headless zip
set -e
cd "$(dirname "$0")"
JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
OUT=dehydrus-$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml).apk
rm -rf build; mkdir -p build/classes
aapt package -f -M AndroidManifest.xml -S res -A assets -I "$JAR" -0 arsc -F build/a.apk
mkdir -p build/stubs
javac -nowarn -source 8 -target 8 -bootclasspath "$JAR" -d build/stubs stubs/android/webkit/*.java
javac -nowarn -source 8 -target 8 -bootclasspath "$JAR" -cp build/stubs -d build/classes src/app/dehydrus/*.java
dalvik-exchange --dex --min-sdk-version=26 --output=build/classes.dex build/classes
(cd build && zip -q a.apk classes.dex)
zipalign -f 4 build/a.apk build/b.apk
# This key must stay the same, or Android refuses to install updates over the old version.
[ -f dehydrus.jks ] || keytool -genkeypair -keystore dehydrus.jks -storepass dehydrus -alias k -keyalg RSA -keysize 3072 -validity 20000 -dname CN=Dehydrus
apksigner sign --ks dehydrus.jks --ks-pass pass:dehydrus --out "$OUT" build/b.apk
apksigner verify --min-sdk-version 26 "$OUT" && ls -l "$OUT"
