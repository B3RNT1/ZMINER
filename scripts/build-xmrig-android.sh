#!/usr/bin/env bash
# Cross-compile upstream XMRig for Android arm64-v8a and armeabi-v7a.
# XMRig's own donate level is patched to 0. The 0.5% ZMINER fee is implemented
# in the Android app, not inside XMRig.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
XMRIG_VERSION="${XMRIG_VERSION:-v6.27.0}"
LIBUV_VERSION="${LIBUV_VERSION:-v1.53.0}"
ANDROID_API="${ANDROID_API:-28}"
ABIS="${ABIS:-arm64-v8a armeabi-v7a}"
JOBS="${JOBS:-$(getconf _NPROCESSORS_ONLN 2>/dev/null || echo 2)}"
NDK_VERSION="${NDK_VERSION:-27.2.12479018}"

ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "${ANDROID_HOME}" ]]; then
  echo "Set ANDROID_HOME to your Android SDK." >&2
  exit 1
fi
ANDROID_NDK_ROOT="${ANDROID_NDK_ROOT:-$ANDROID_HOME/ndk/$NDK_VERSION}"
if [[ ! -d "$ANDROID_NDK_ROOT" ]]; then
  echo "Android NDK not found at $ANDROID_NDK_ROOT" >&2
  exit 1
fi

CMAKE="${CMAKE:-}"
if [[ -z "$CMAKE" && -d "$ANDROID_HOME/cmake" ]]; then
  CMAKE_VER="$(ls "$ANDROID_HOME/cmake" | sort -V | tail -n 1)"
  CMAKE="$ANDROID_HOME/cmake/$CMAKE_VER/bin/cmake"
fi
CMAKE="${CMAKE:-$(command -v cmake)}"
NINJA="${NINJA:-}"
if [[ -z "$NINJA" && -x "$(dirname "$CMAKE")/ninja" ]]; then
  NINJA="$(dirname "$CMAKE")/ninja"
fi

WORK="${WORK:-$ROOT/native/work}"
SRC="$WORK/src"
PREFIX="$WORK/prefix"
JNI="$ROOT/app/src/main/jniLibs"
TOOLCHAIN="$ANDROID_NDK_ROOT/build/cmake/android.toolchain.cmake"
TOOLCHAINS_PATH="$(ls -d "$ANDROID_NDK_ROOT/toolchains/llvm/prebuilt/"* | head -n 1)"
export PATH="$TOOLCHAINS_PATH/bin:$PATH"

mkdir -p "$SRC" "$PREFIX" "$JNI"

fetch_git() {
  local name="$1" url="$2" ref="$3"
  local dir="$SRC/$name"
  if [[ -d "$dir/.git" ]] && [[ "$(git -C "$dir" describe --tags --exact-match HEAD 2>/dev/null || true)" == "$ref" ]]; then
    return 0
  fi
  echo "==> Fetching $name $ref"
  rm -rf "$dir"
  git clone --depth 1 --branch "$ref" "$url" "$dir"
}

arm_target_for() {
  case "$1" in
    arm64-v8a) echo 8 ;;
    armeabi-v7a) echo 7 ;;
    *) echo "Unsupported ABI $1" >&2; exit 1 ;;
  esac
}

build_libuv() {
  fetch_git libuv https://github.com/libuv/libuv.git "$LIBUV_VERSION"
  for abi in $ABIS; do
    local target="$PREFIX/libuv/$abi"
    if [[ -f "$target/lib/libuv.a" || -f "$target/lib/libuv_a.a" ]]; then
      continue
    fi
    echo "==> Building libuv ($abi)"
    local bdir="$SRC/libuv/build/$abi"
    "$CMAKE" -S "$SRC/libuv" -B "$bdir" \
      -DCMAKE_TOOLCHAIN_FILE="$TOOLCHAIN" \
      -DANDROID_ABI="$abi" \
      -DANDROID_PLATFORM="android-$ANDROID_API" \
      -DCMAKE_INSTALL_PREFIX="$target" \
      -DBUILD_SHARED_LIBS=OFF \
      -DLIBUV_BUILD_SHARED=OFF \
      -DBUILD_TESTING=OFF \
      -DLIBUV_BUILD_TESTS=OFF
    "$CMAKE" --build "$bdir" -j "$JOBS"
    "$CMAKE" --install "$bdir"
    if [[ -f "$target/lib/libuv_a.a" && ! -f "$target/lib/libuv.a" ]]; then
      cp "$target/lib/libuv_a.a" "$target/lib/libuv.a"
    elif [[ -f "$target/lib/libuv.a" && ! -f "$target/lib/libuv_a.a" ]]; then
      cp "$target/lib/libuv.a" "$target/lib/libuv_a.a"
    fi
  done
}

prepare_xmrig() {
  fetch_git xmrig https://github.com/xmrig/xmrig.git "$XMRIG_VERSION"
  local src="$SRC/xmrig"
  local stamp="$src/.zminer-prepared"
  if [[ -f "$stamp" ]] && grep -q "kDefaultDonateLevel = 0" "$src/src/donate.h"; then
    return 0
  fi
  echo "==> Patching XMRig donate level to 0 and Android linker libs"
  git -C "$src" checkout -f HEAD
  sed -i 's/kDefaultDonateLevel = 1/kDefaultDonateLevel = 0/; s/kMinimumDonateLevel = 1/kMinimumDonateLevel = 0/' "$src/src/donate.h"
  grep -q "kDefaultDonateLevel = 0" "$src/src/donate.h"
  grep -q "kMinimumDonateLevel = 0" "$src/src/donate.h"
  # Android bionic already provides pthread/rt; linking -lpthread/-lrt fails on modern NDKs.
  sed -i 's/set(EXTRA_LIBS pthread rt dl log)/set(EXTRA_LIBS dl log)/' "$src/CMakeLists.txt"
  echo prepared > "$stamp"
}

build_xmrig() {
  prepare_xmrig
  local src="$SRC/xmrig"
  for abi in $ABIS; do
    echo "==> Building XMRig ($abi)"
    local bdir="$src/build/$abi"
    local uvlib="$PREFIX/libuv/$abi/lib/libuv_a.a"
    [[ -f "$uvlib" ]] || uvlib="$PREFIX/libuv/$abi/lib/libuv.a"
    rm -rf "$bdir"
    "$CMAKE" -S "$src" -B "$bdir" \
      -DCMAKE_TOOLCHAIN_FILE="$TOOLCHAIN" \
      -DANDROID_ABI="$abi" \
      -DANDROID_PLATFORM="android-$ANDROID_API" \
      -DANDROID_CROSS_COMPILE=ON \
      -DWITH_OPENCL=OFF \
      -DWITH_CUDA=OFF \
      -DWITH_HWLOC=OFF \
      -DWITH_TLS=OFF \
      -DWITH_MSR=OFF \
      -DWITH_DMI=OFF \
      -DARM_TARGET="$(arm_target_for "$abi")" \
      -DCMAKE_BUILD_TYPE=Release \
      -DCMAKE_EXE_LINKER_FLAGS="-Wl,-z,max-page-size=16384" \
      -DUV_LIBRARY="$uvlib" \
      -DUV_INCLUDE_DIR="$PREFIX/libuv/$abi/include"
    "$CMAKE" --build "$bdir" -j "$JOBS"
    local built=""
    if [[ -f "$bdir/xmrig" ]]; then
      built="$bdir/xmrig"
    elif [[ -f "$bdir/xmrig-notls" ]]; then
      built="$bdir/xmrig-notls"
    else
      echo "XMRig binary missing in $bdir" >&2
      exit 1
    fi
    mkdir -p "$JNI/$abi"
    cp "$built" "$JNI/$abi/libxmrig.so"
    "$TOOLCHAINS_PATH/bin/llvm-strip" "$JNI/$abi/libxmrig.so" || true
    echo "==> Installed $JNI/$abi/libxmrig.so"
    file "$JNI/$abi/libxmrig.so" || true
  done
}

build_libuv
build_xmrig
echo "XMRig Android binaries are in $JNI"
