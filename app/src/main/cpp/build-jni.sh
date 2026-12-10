#!/usr/bin/env bash
# Build liblibrezam for Android when needed, then compile the JNI shim.
set -euo pipefail

root=$(cd "$(dirname "$0")/../../../.." && pwd)
ndk=${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-$HOME/Android/Sdk/ndk/android-ndk-r27c}}
api=26
toolchain="$ndk/toolchains/llvm/prebuilt/linux-x86_64"
cargo_target=${CARGO_TARGET_DIR:-$root/.native/cargo}
lib_src="$root/libLibrezam/rust/liblibrezam"
if [[ ! -f "$lib_src/build-android.sh" ]]; then
  echo "libLibrezam submodule is missing. Run: git submodule update --init" >&2
  exit 1
fi
out_root="$root/app/src/main/jniLibs"

if [[ ! -x "$toolchain/bin/clang" && ! -d "$toolchain/bin" ]]; then
  echo "Android NDK toolchain not found: $toolchain" >&2
  exit 1
fi

export PATH="${HOME}/.cargo/bin:${PATH}"
export ANDROID_NDK_HOME="$ndk"
export ANDROID_NDK_ROOT="$ndk"
export ANDROID_NDK="$ndk"
export CARGO_TARGET_DIR="$cargo_target"
export ANDROID_BUILD_PROFILE="${ANDROID_BUILD_PROFILE:-release}"

declare -A rust_target_for=()
declare -A clang_for=()
rust_target_for[arm64-v8a]=aarch64-linux-android
clang_for[arm64-v8a]=aarch64-linux-android
rust_target_for[armeabi-v7a]=armv7-linux-androideabi
clang_for[armeabi-v7a]=armv7a-linux-androideabi
rust_target_for[x86_64]=x86_64-linux-android
clang_for[x86_64]=x86_64-linux-android
rust_target_for[x86]=i686-linux-android
clang_for[x86]=i686-linux-android

abis=(arm64-v8a armeabi-v7a x86_64 x86)
missing=0
for abi in "${abis[@]}"; do
  so="$cargo_target/${rust_target_for[$abi]}/$ANDROID_BUILD_PROFILE/libliblibrezam.so"
  if [[ ! -f "$so" ]]; then
    missing=1
  fi
done

if [[ "$missing" -eq 1 ]]; then
  echo "Building liblibrezam Android libraries"
  bash "$lib_src/build-android.sh" "${abis[@]}"
fi

strip="$toolchain/bin/llvm-strip"
for abi in "${abis[@]}"; do
  rust_target=${rust_target_for[$abi]}
  src_so="$cargo_target/$rust_target/$ANDROID_BUILD_PROFILE/libliblibrezam.so"
  if [[ ! -f "$src_so" ]]; then
    echo "Missing $src_so" >&2
    exit 1
  fi
  dest="$out_root/$abi"
  mkdir -p "$dest"
  cp "$src_so" "$dest/libliblibrezam.so"
  "$strip" --strip-unneeded "$dest/libliblibrezam.so"
  cc="$toolchain/bin/${clang_for[$abi]}${api}-clang"
  "$cc" \
    -shared -fPIC -O2 \
    -o "$dest/liblibrezamjni.so" \
    "$root/app/src/main/cpp/jni.c" \
    -I "$root/app/src/main/cpp/include" \
    -L "$dest" \
    -lliblibrezam \
    -llog \
    -Wl,-soname,liblibrezamjni.so \
    -Wl,-z,max-page-size=16384 \
    -Wl,--no-undefined \
    -Wl,-z,relro -Wl,-z,now
  "$strip" --strip-unneeded "$dest/liblibrezamjni.so"
  echo "JNI ready: $dest"
done
