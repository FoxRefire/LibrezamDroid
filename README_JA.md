# LibrezamDroid

[English](README.md)

Librezam の Android アプリです。端末のマイクで録音し、git サブモジュール `libLibrezam` の [liblibrezam](https://github.com/FoxRefire/libLibrezam/tree/master/rust/liblibrezam) で楽曲を認識します。

認識の流れ、設定、履歴はブラウザ拡張の Librezam に合わせています。

- フォールバックは録音時間ごとのバックエンド順です。既定は 3.5 秒、7.2 秒、12 秒で、それぞれ Shazam を試します。
- 結果には選んだストリーミングプロバイダーを最大 5 件、選んだ順に出します。
- 履歴はタイトル、アーティスト、日付で昇順・降順を切り替えられます。
- クイック設定の「認識」タイルから、アプリを開かずに認識を開始できます。設定から一度追加すると、結果はタイルと通知に出ます。
- 設定のフローティングボタンをオンにすると、他のアプリの上にボタンを出せます。タップすると、今の画面のまま認識できます。
- 設定の自動認識をオンにすると、バックグラウンドで 9 秒ごとに 7.2 秒録音し、Shazam で認識します。同じ曲が続いているあいだは通知しません。
- 設定と履歴の JSON は拡張機能のバックアップと同じ形です。CSV の履歴書き出しもできます。
- Shazam、Tencent、Kugou は追加の鍵なしで使えます。AudD の既定トークンは `test`、Netease の既定プロキシは `https://ncm-recognizer-proxy-0vx43g2d4hq2.foxrefire.deno.net/api` です。欄を空にすると、そのバックエンドは使われません。ACRCloud はホストと鍵が必要です。ACRCloud の既定の認証情報はこのアプリには含まれていません。

画面は拡張機能の Midnight と同じ暗い配色です。

## ビルド

必要です。

- JDK 17
- Android SDK Platform 35
- Android NDK r27c
- Rust と Android ターゲット（`aarch64-linux-android`、`armv7-linux-androideabi`、`x86_64-linux-android`、`i686-linux-android`）
- CMake（Shazam の指紋ライブラリが使います）

```sh
git submodule update --init
export JAVA_HOME="$HOME/.local/jdk"
export ANDROID_HOME="$HOME/Android/Sdk"
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/android-ndk-r27c"
./gradlew :app:assembleDebug
```

ネイティブライブラリは `app/src/main/cpp/build-jni.sh` が、サブモジュールの `libLibrezam/rust/liblibrezam` を NDK 向けにビルドしてから JNI をリンクします。成果物は `app/build/outputs/apk/debug/app-debug.apk` です。

単体テスト:

```sh
./gradlew :core:test
```

## リリース

GitHub でリリースを公開すると、Actions が APK をビルドしてそのリリースに追加します。付け直すときは Actions の Release を手動実行し、タグを指定します。

同じインストールへ上書きできるようにするには、リポジトリシークレットに署名鍵を置きます。

- `ANDROID_KEYSTORE_BASE64`（keystore ファイルを base64 にした文字列）
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

シークレットが無いときは、実行のたびに新しい鍵で署名します。別の鍵で署名した APK は、上書きインストールできません。

