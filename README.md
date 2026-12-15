<div align="center">

<img src="docs/logo.png" width="128" alt="Lehar logo" />

# Lehar

**A fast, light Android browser with a liquid glass look inspired by iOS Safari.**

[![Download](https://img.shields.io/badge/download-v1.20-0A84FF?style=for-the-badge)](https://github.com/NoWayShub/Lehar/blob/main/apk/Lehar-v1.20.apk)
[![License: MIT](https://img.shields.io/github/license/NoWayShub/Lehar?style=for-the-badge&color=34C759)](LICENSE)
[![Android 8+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](#install)
[![APK size](https://img.shields.io/badge/APK-under%201%20MB-FF9F0A?style=for-the-badge)](https://github.com/NoWayShub/Lehar/blob/main/apk/Lehar-v1.20.apk)

[Download](https://github.com/NoWayShub/Lehar/blob/main/apk/Lehar-v1.20.apk) &nbsp;·&nbsp; [Features](#features) &nbsp;·&nbsp; [Versions](docs/VERSIONS.md) &nbsp;·&nbsp; [Build](#build-it-yourself)

</div>

---

Lehar is a native Android browser written in plain Java. It runs pages on the Chromium engine already inside your phone (Android System WebView), so the app itself stays under 1 MB and keeps getting engine and security updates from Google.

## Features

**Look and feel**
- Liquid glass toolbar, sheets, tab bars and popups, with a lens that bends and magnifies what is under it
- Slidable selector bars everywhere: tap or drag
- Spring animations, 90/120 Hz where the screen supports it
- Dark (pure black), Light, or follow the system, for the whole app

**Browsing**
- Search suggestions from your history and your search engine, in a glass box over the page
- Tabs with previews, reopen closed tab, close all with undo, mute and duplicate
- Private tabs in a separate process with their own cookies and no history
- Start page with Favourites, History, Reading List and a Discover news feed
- Collapsible toolbar that can be dragged anywhere, for sites with their own bottom bar
- Find in page, desktop site, text size, read aloud, translate, save as PDF, offline pages

**Control**
- Built-in ad and tracker blocking (about 87,000 domains) plus scripts for in-page ads, with a per-site pause
- Download manager with pause, resume, retry and delete
- Site permission prompts, pop-up blocking, clear data, bookmark export and import
- Dark mode for websites that have none

## Install

1. On your phone, open [`apk/Lehar-v1.20.apk`](apk/Lehar-v1.20.apk) and tap **Download** (older builds are in the [`apk`](apk) folder, notes in [VERSIONS](docs/VERSIONS.md))
2. Allow installs from your browser or file manager when Android asks
3. If Play Protect warns, choose **More details, Install anyway**. The app is new and not from the Play Store

Needs Android 8.0 or newer. The full glass effect needs Android 13 or newer; Android 12 gets blur only and older versions get solid panels.

## Build it yourself

No Gradle or AndroidX. You need `aapt`, `dalvik-exchange`, `zipalign`, `apksigner` and `android-sdk-platform-23` (on Debian or Ubuntu: `apt install aapt dalvik-exchange zipalign apksigner android-sdk-platform-23`).

```sh
sh build.sh        # writes out/Lehar.apk
```

The signing key is not in this repo. The first build creates a new one, so a build from here will not update an APK signed with a different key.

## Notes

- Lehar is an independent project. It is not made by or affiliated with Apple. Safari is a trademark of Apple Inc.
- Pages are rendered by the system WebView, so behaviour on a site can differ from Chrome.
- The bundled blocklist is `assets/hosts.txt`. Check its terms before redistributing it separately.
- This is an early build and has been tested mainly on a few phones. Bug reports are welcome in Issues.

## License

[MIT](LICENSE)
