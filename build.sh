#!/bin/sh
# Builds Lehar.apk. Needs: aapt, dalvik-exchange, zipalign, apksigner, android-sdk-platform-23
set -e
cd "$(dirname "$0")"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf out && mkdir -p out/classes out/gen
aapt package -f -m -J out/gen -M AndroidManifest.xml -S res -I $JAR --min-sdk-version 26 --target-sdk-version 33
# stand-ins for newer SDK classes: on the compile path only, never packaged
javac -nowarn -source 8 -target 8 -classpath $JAR -d out/stubs stubs/android/webkit/*.java
javac -nowarn -source 8 -target 8 -encoding utf-8 -classpath $JAR:out/stubs -d out/classes src/com/lehar/browser/*.java out/gen/com/lehar/browser/R.java
dalvik-exchange --dex --min-sdk-version=26 --output=out/classes.dex out/classes
aapt package -f -M AndroidManifest.xml -S res -I $JAR --min-sdk-version 26 --target-sdk-version 33 -A assets -F out/unsigned.apk
(cd out && aapt add unsigned.apk classes.dex >/dev/null)
zipalign -f 4 out/unsigned.apk out/aligned.apk
[ -f lehar.keystore ] || keytool -genkeypair -keystore lehar.keystore -storepass leharpass -keypass leharpass -alias lehar -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Lehar"
apksigner sign --ks lehar.keystore --ks-pass pass:leharpass --out out/Lehar.apk out/aligned.apk
