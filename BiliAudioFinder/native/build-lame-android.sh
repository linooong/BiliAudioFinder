#!/usr/bin/env bash
set -Eeuo pipefail
SRC="${1:-}"
[[ -n "$SRC" && -f "$SRC/configure" ]] || { echo 'ERROR: provide extracted LAME source directory with configure' >&2; exit 2; }
[[ -n "${ANDROID_NDK_HOME:-}" ]] || { echo 'ERROR: set ANDROID_NDK_HOME' >&2; exit 2; }
ROOT="$(cd "$(dirname "$0")" && pwd)"
SRC="$(cd "$SRC" && pwd)"
NDK="$(cd "$ANDROID_NDK_HOME" && pwd)"
case "$(uname -s)" in Linux) TAG=linux-x86_64;; Darwin) TAG=darwin-x86_64;; *) echo 'ERROR: Linux/macOS required' >&2;exit 2;;esac
BIN="$NDK/toolchains/llvm/prebuilt/$TAG/bin"
API="${ANDROID_API:-29}"
[[ "$API" =~ ^[0-9]+$ ]] && ((API>=29)) || { echo 'ERROR: invalid ANDROID_API' >&2;exit 2; }
for tool in "aarch64-linux-android${API}-clang" llvm-ar llvm-ranlib;do [[ -x "$BIN/$tool" ]] || { echo "ERROR: missing $BIN/$tool" >&2;exit 2; };done
GUESS=""
for f in "$SRC/config.guess" "$SRC/config/config.guess" "$SRC/build-aux/config.guess";do [[ -f "$f" ]] && { GUESS="$f";break; };done
[[ -n "$GUESS" ]] || { echo 'ERROR: config.guess not found' >&2;exit 2; }
export PATH="$BIN:$PATH" CC="$BIN/aarch64-linux-android${API}-clang" AR="$BIN/llvm-ar" RANLIB="$BIN/llvm-ranlib" CFLAGS='-O2 -fPIC'
PREFIX="$ROOT/lame/arm64-v8a";BUILD="$ROOT/.build-lame-arm64";mkdir -p "$BUILD" "$PREFIX";cd "$BUILD"
"$SRC/configure" --host=aarch64-linux-android --build="$(bash "$GUESS")" --disable-shared --enable-static --disable-frontend --prefix="$PREFIX"
make -j "${JOBS:-4}";make install
[[ -s "$PREFIX/lib/libmp3lame.a" && -f "$PREFIX/include/lame/lame.h" ]] || { echo 'ERROR: LAME artifacts missing' >&2;exit 1; }
"$AR" t "$PREFIX/lib/libmp3lame.a" > "$BUILD/archive-members.txt"
[[ -s "$BUILD/archive-members.txt" ]] || { echo 'ERROR: empty archive' >&2;exit 1; }
echo "SUCCESS: $PREFIX/lib/libmp3lame.a"
