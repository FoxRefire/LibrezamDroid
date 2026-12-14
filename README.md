<h1 align="center">
  <img src="fastlane/metadata/android/en-US/images/icon.png" alt="Librezam icon" width="128" height="128"/>
  <br>
  Librezam
</h1>

<p align="center"><strong>Open-source song recognition from your microphone, files, and more.</strong></p>

<div align="center">

[![License: GPL-3.0](https://img.shields.io/github/license/FoxRefire/LibrezamDroid?style=flat)](https://www.gnu.org/licenses/gpl-3.0)
[![Latest release](https://img.shields.io/github/v/release/FoxRefire/LibrezamDroid?style=flat)](https://github.com/FoxRefire/LibrezamDroid/releases/latest)

</div>

<div align="center">

<a href="https://f-droid.org/packages/dev.librezam.droid/"><img src="https://camo.githubusercontent.com/749a5326a2b96499780f4d9f186a01406688c4c36f97c6f25fbd41f6ce12aa60/68747470733a2f2f6664726f69642e6769746c61622e696f2f617274776f726b2f62616467652f6765742d69742d6f6e2e706e67" alt="Get it on F-Droid" height="60"></a>
<a href="https://github.com/FoxRefire/LibrezamDroid/releases"><img src="https://raw.githubusercontent.com/NeoApplications/Neo-Backup/034b226cea5c1b30eb4f6a6f313e4dadcbb0ece4/badge_github.png" alt="Get it on GitHub" height="60"></a>
<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/FoxRefire/LibrezamDroid"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/refs/heads/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="60"></a>

</div>

---

**Librezam** is an open-source app that helps you find out what song is playing. The UI is built with Jetpack Compose; recognition runs through [libLibrezam](https://github.com/FoxRefire/libLibrezam) (Rust) via JNI.

## Features

- **Multiple recognition backends**  
  Shazam, AudD, ACRCloud, Tencent, Kugou, and NetEase are available. ACRCloud, Tencent, and Kugou can match humming and cover versions. In backend settings you choose which services to try for each fallback rule. Presets include Shazam-only (default, privacy-focused) and a multi-backend mode tuned for accuracy.

- **Streaming providers you choose**  
  After a match, tap a provider button to open the song. Pick up to five from Apple Music, Deezer, Spotify, YouTube, YouTube Music, KKBOX, SoundCloud, Tidal, Beatport, QQ Music, Netease Music, Google Search, DuckDuckGo Search, MusicBrainz, and LRCLIB.

- **History**  
  Browse recognition history in a clear UI. Sort by date, title, or artist. Export or import history as CSV or JSON.

- **Automatic recognition**  
  When enabled, Librezam listens in the background on a fixed schedule: record 7.2 seconds, wait 9 seconds, then repeat. Matches appear in a notification. Only Shazam is used to protect audio privacy. This feature increases battery use.

- **Floating button**  
  Like the official Shazam app, recognize music from a floating button over other apps. A small status appears while listening and when a song is found.

- **Quick Settings**  
  Add a tile in Quick Settings. Tap it to start recognition without opening the app. You get a notification when a song is identified.

- **Recognize from a file**  
  Pick an audio file on your device and recognize the track.

## Screenshots

| Listening & history | Match result | Menu & floating button |
|:---:|:---:|:---:|
| <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="260" alt="Listening screen and history"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="260" alt="Recognition result and streaming links"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="260" alt="Overflow menu and floating button"> |

| Settings | Backends | Streaming providers |
|:---:|:---:|:---:|
| <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="260" alt="Settings overview"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="260" alt="Recognition rules and backends"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="260" alt="Provider selection"> |

## Get the app

| Source | Notes |
|--------|--------|
| [F-Droid](https://f-droid.org/packages/dev.librezam.droid/) | Recommended. Build recipe: [`fdroid/dev.librezam.droid.yml`](fdroid/dev.librezam.droid.yml) |
| [GitHub Releases](https://github.com/FoxRefire/LibrezamDroid/releases) | Pushing a tag attaches an APK via CI |
| [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/FoxRefire/LibrezamDroid) | Tracks GitHub releases for updates |

## Build from source

Recognition is built with **Rust 1.92** (`libLibrezam` with the `c-api` feature). Shazam fingerprinting uses songrec-lib, which pulls in **CMake / aws-lc**, so you need native build tools on Linux.

### Requirements

- **JDK 17**
- **Android SDK**: Platform 35, Build-Tools 35.0.0
- **Android NDK r27c** (set `ANDROID_NDK_HOME` or equivalent)
- **Rust 1.92** and Android targets:  
  `aarch64-linux-android`, `armv7-linux-androideabi`, `x86_64-linux-android`, `i686-linux-android`
- **Native dependencies on Linux** (same as F-Droid / CI):  
  `cmake`, `ninja-build`, `pkg-config`, `g++`, `perl`, `nasm`, `golang-go`, `libclang-dev`

### Steps

```bash
git clone --recurse-submodules https://github.com/FoxRefire/LibrezamDroid.git
cd LibrezamDroid

# Example NDK path (adjust to your install)
export ANDROID_NDK_HOME="$HOME/Android/Sdk/ndk/27.2.12479018"

# Debug APK
./gradlew :app:assembleDebug

# Release APK (unsigned unless signing env vars are set)
./gradlew :app:assembleRelease
```

On each `preBuild`, [`app/src/main/cpp/build-jni.sh`](app/src/main/cpp/build-jni.sh) runs and compiles `libLibrezam` per ABI when needed, then copies libraries into `jniLibs`.

### Release signing (optional)

Set these environment variables to sign `assembleRelease` (same as [`.github/workflows/release.yml`](.github/workflows/release.yml)):

- `ANDROID_KEYSTORE_PATH`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

Version comes from [`gradle.properties`](gradle.properties) (`versionCode` / `versionName`) or Gradle properties `-PversionCode` / `-PversionName`.

Output paths:

- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Release: `app/build/outputs/apk/release/app-release.apk`

## Privacy and non-free network services

Song recognition sends an audio fingerprint to **Shazam, Tencent, Kugou, AudD, ACRCloud, or NetEase**. Those services are not free software (F-Droid [NonFreeNet](https://f-droid.org/docs/Antifeatures/)). The default Shazam-only preset and Shazam-only automatic recognition limit what leaves your device.

Backends that need API keys (AudD, ACRCloud, etc.) are configured in the app’s API settings.

## License

Copyright © FoxRefire

This app and [libLibrezam](https://github.com/FoxRefire/libLibrezam) are licensed under the **GNU General Public License v3.0** (GPL-3.0-only).

## Links

- **Source**: [github.com/FoxRefire/LibrezamDroid](https://github.com/FoxRefire/LibrezamDroid)
- **Issues**: [github.com/FoxRefire/LibrezamDroid/issues](https://github.com/FoxRefire/LibrezamDroid/issues)
- **Recognition library**: [github.com/FoxRefire/libLibrezam](https://github.com/FoxRefire/libLibrezam)