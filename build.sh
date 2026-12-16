#!/bin/sh
# Builds Lehar.apk. Needs: aapt, dalvik-exchange, zipalign, apksigner and an android.jar (see JAR below)
set -e
cd "$(dirname "$0")"
# android.jar of API 33 (the newest the packaged aapt can read), e.g. from github.com/Sable/android-platforms
JAR=${ANDROID_JAR:-/home/claude/sdk/android-33.jar}
TARGET=${TARGET_SDK:-36}
rm -rf out && mkdir -p out/classes out/gen
aapt package -f -m -J out/gen -M AndroidManifest.xml -S res -I $JAR --min-sdk-version 26 --target-sdk-version $TARGET
# stand-ins for newer SDK classes: on the compile path only, never packaged
javac -nowarn -source 8 -target 8 -classpath $JAR -d out/stubs stubs/android/webkit/*.java
javac -nowarn -source 8 -target 8 -encoding utf-8 -classpath $JAR:out/stubs -d out/classes src/com/lehar/browser/*.java out/gen/com/lehar/browser/R.java
dalvik-exchange --dex --min-sdk-version=26 --output=out/classes.dex out/classes
aapt package -f -M AndroidManifest.xml -S res -I $JAR --min-sdk-version 26 --target-sdk-version $TARGET -A assets -F out/unsigned.apk
(cd out && aapt add unsigned.apk classes.dex >/dev/null)
zipalign -f 4 out/unsigned.apk out/aligned.apk
[ -f lehar.keystore ] || keytool -genkeypair -keystore lehar.keystore -storepass leharpass -keypass leharpass -alias lehar -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Lehar"
apksigner sign --ks lehar.keystore --ks-pass pass:leharpass --out out/Lehar.apk out/aligned.apk
