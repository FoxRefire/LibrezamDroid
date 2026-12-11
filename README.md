# LibrezamDroid

[日本語](README_JA.md)

Android app for Librezam. It records from the device microphone and recognizes songs with [liblibrezam](https://github.com/FoxRefire/libLibrezam/tree/master/rust/liblibrezam), checked out as the `libLibrezam` git submodule.

Recognition flow, settings, and history match the Librezam browser extension.

- Fallbacks follow a backend order for each recording length. The defaults are 3.5 seconds, 7.2 seconds, and 12 seconds, and each tries Shazam.
- Results list up to five streaming providers, in the order you selected.
- History can be sorted ascending or descending by title, artist, and date.
- Quick Settings has a Recognize tile. Add it once from Settings, then start listening without opening the app. The result shows on the tile and in a notification.
- A floating button can sit over other apps. Turn it on in Settings, then tap it to recognize a song without leaving the current app.
- Automatic recognition listens in the background. It records 7.2 seconds every 9 seconds and recognizes each clip with Shazam. The same song is not announced again while it keeps playing.
- Settings and history JSON use the same shape as the extension backup. History can also be exported as CSV.
- Shazam, Tencent, and Kugou work without extra keys. AudD starts with the token `test`, and Netease starts with `https://ncm-recognizer-proxy-0vx43g2d4hq2.foxrefire.deno.net/api`. Clear either field to skip that backend. ACRCloud needs a host and keys. Default ACRCloud credentials are not included in this app.

The UI uses the same dark palette as the extension's Midnight theme.

## Build

Requirements:

- JDK 17
- Android SDK Platform 35
- Android NDK r27c
- Rust and the Android targets (`aarch64-linux-android`, `armv7-linux-androideabi`, `x86_64-linux-android`, `i686-linux-android`)
- CMake (used by the Shazam fingerprint library)

```sh
git submodule update --init
export JAVA_HOME="$HOME/.local/jdk"
export ANDROID_HOME="$HOME/Android/Sdk"
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/android-ndk-r27c"
./gradlew :app:assembleDebug
```

`app/src/main/cpp/build-jni.sh` builds `libLibrezam/rust/liblibrezam` from the submodule for the NDK, then links JNI. The artifact is `app/build/outputs/apk/debug/app-debug.apk`.

Unit tests:

```sh
./gradlew :core:test
```

## Release

Publishing a GitHub release builds the APK and attaches it to that release. To attach it again, run the Release workflow and enter the tag.

Keep these repository secrets so later releases can update an existing install:

- `ANDROID_KEYSTORE_BASE64` (base64 of the keystore file)
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

Without those secrets, the APK is signed with a new key each time. Android will not install that build over a copy signed with a different key.

