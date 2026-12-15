# Lehar

A fast, light Android browser built on the system WebView, with an iOS-Safari-style liquid glass UI.

- Native Java, no Gradle or AndroidX. Build with `sh build.sh` (needs aapt, dalvik-exchange, zipalign, apksigner, android-sdk-platform-23).
- Android 8+ (minSdk 26). Full glass effect on Android 13+, blur only on 12, solid panels below.
- The signing key is not in this repo. `build.sh` makes a new one on first run, so APKs built here will not update an installed release signed with a different key.
