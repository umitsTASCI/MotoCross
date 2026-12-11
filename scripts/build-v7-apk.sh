#!/usr/bin/env bash
# Build the pure-Rust MotoCross v7 NativeActivity APK without Gradle.
set -euo pipefail

VERSION_NAME=7.0.0
VERSION_CODE=70000
PACKAGE=com.oemcluster.pro
ACTIVITY=android.app.NativeActivity
LIB=motocross_app
NDK_VERSION=27.0.12077973
BUILD_TOOLS=35.0.0
COMPILE_SDK=android-35
API=26
PROFILE=debug
ABIS=(x86_64)
INSTALL=0

say() { printf '%s\n' "$*"; }
die() { printf 'error: %s\n' "$*" >&2; exit 1; }

while [[ $# -gt 0 ]]; do
    case "$1" in
        --release) PROFILE=release; shift ;;
        --abi) IFS=',' read -r -a ABIS <<< "${2:?--abi needs a comma-separated list}"; shift 2 ;;
        --api) API="${2:?--api needs a number}"; shift 2 ;;
        --install) INSTALL=1; shift ;;
        -h|--help)
            sed -n '2,12p' "$0"
            exit 0
            ;;
        *) die "unknown argument: $1" ;;
    esac
done

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUST_ROOT="$ROOT/rust"
MANIFEST="$RUST_ROOT/motocross-app/AndroidManifest.xml"
[[ -f "$MANIFEST" ]] || die "manifest not found: $MANIFEST"
[[ -f "$RUST_ROOT/Cargo.toml" ]] || die "rust workspace not found: $RUST_ROOT"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
[[ -d "$SDK" ]] || die "Android SDK not found; set ANDROID_HOME"
NDK="${ANDROID_NDK_HOME:-$SDK/ndk/$NDK_VERSION}"
[[ -f "$NDK/source.properties" ]] || die "NDK $NDK_VERSION not found at $NDK"
if ! grep -q "Pkg.Revision[[:space:]]*=[[:space:]]*$NDK_VERSION" "$NDK/source.properties"; then
    die "NDK at $NDK is not $NDK_VERSION"
fi

ANDROID_JAR="$SDK/platforms/$COMPILE_SDK/android.jar"
AAPT2="$SDK/build-tools/$BUILD_TOOLS/aapt2"
ZIPALIGN="$SDK/build-tools/$BUILD_TOOLS/zipalign"
APKSIGNER="$SDK/build-tools/$BUILD_TOOLS/apksigner"
ADB="$SDK/platform-tools/adb"
JAR="$(command -v jar || true)"
KEYTOOL="$(command -v keytool || true)"
[[ -f "$ANDROID_JAR" ]] || die "android.jar not found: $ANDROID_JAR"
[[ -x "$AAPT2" ]] || die "aapt2 not found: $AAPT2"
[[ -x "$ZIPALIGN" ]] || die "zipalign not found: $ZIPALIGN"
[[ -x "$APKSIGNER" ]] || die "apksigner not found: $APKSIGNER"
[[ -n "$JAR" ]] || die "jar not found; install a JDK"
[[ -n "$KEYTOOL" ]] || die "keytool not found; install a JDK"

KEYSTORE="${HOME}/.android/debug.keystore"
if [[ ! -f "$KEYSTORE" ]]; then
    say "creating debug keystore: $KEYSTORE"
    mkdir -p "$(dirname "$KEYSTORE")"
    "$KEYTOOL" -genkeypair -v \
        -keystore "$KEYSTORE" -storepass android -keypass android \
        -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=Android Debug,O=Android,C=US" >/dev/null
fi

OUT_ROOT="$RUST_ROOT/target/v7-apk"
NATIVE_OUT="$OUT_ROOT/native"
STAGE="$OUT_ROOT/stage"
UNSIGNED="$OUT_ROOT/unsigned.apk"
ALIGNED="$OUT_ROOT/aligned.apk"
if [[ "$PROFILE" == release ]]; then
    APK_NAME="MotoCross-v$VERSION_NAME.apk"
else
    APK_NAME="MotoCross-v$VERSION_NAME-debug.apk"
fi
SIGNED="$OUT_ROOT/$APK_NAME"

rm -rf "$NATIVE_OUT" "$STAGE"
mkdir -p "$NATIVE_OUT" "$STAGE"
rm -f "$UNSIGNED" "$ALIGNED" "$SIGNED"

CARGO_ARGS=(build -p motocross-app)
if [[ "$PROFILE" == release ]]; then
    CARGO_ARGS+=(--release)
fi

export ANDROID_HOME="$SDK"
export ANDROID_NDK_HOME="$NDK"
for abi in "${ABIS[@]}"; do
    say "==> cargo ndk: $abi (API $API, $PROFILE)"
    (
        cd "$RUST_ROOT"
        cargo ndk -t "$abi" -P "$API" -o "$NATIVE_OUT" "${CARGO_ARGS[@]}"
    )
done

for abi in "${ABIS[@]}"; do
    so="$NATIVE_OUT/$abi/lib$LIB.so"
    [[ -f "$so" ]] || die "native library missing after cargo ndk: $so"
    mkdir -p "$STAGE/lib/$abi"
    cp "$so" "$STAGE/lib/$abi/lib$LIB.so"
done

say "==> aapt2 link"
"$AAPT2" link -o "$UNSIGNED" --manifest "$MANIFEST" -I "$ANDROID_JAR" \
    --min-sdk-version "$API" --target-sdk-version 35 \
    --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
    --no-compile-sdk-metadata

say "==> add native libraries"
(
    cd "$STAGE"
    "$JAR" uf "$UNSIGNED" lib
)

say "==> zipalign"
"$ZIPALIGN" -f -p 4 "$UNSIGNED" "$ALIGNED"

say "==> apksigner"
"$APKSIGNER" sign --ks "$KEYSTORE" --ks-pass pass:android \
    --key-pass pass:android --ks-key-alias androiddebugkey \
    --out "$SIGNED" "$ALIGNED"

say "==> verify"
"$APKSIGNER" verify --print-certs "$SIGNED"
BADGING="$("$AAPT2" dump badging "$SIGNED")"
printf '%s\n' "$BADGING" | grep -E 'package:|launchable-activity:|native-code:|sdkVersion:|targetSdkVersion:'
ENTRIES="$("$JAR" tf "$SIGNED")"
if grep -q 'classes\.dex' <<< "$ENTRIES"; then
    die "APK contains classes.dex; the pure-Rust app must have no JVM bytecode"
fi
NATIVE_COUNT="$(grep -cE "^lib/[^/]+/lib$LIB\.so$" <<< "$ENTRIES" || true)"
[[ "$NATIVE_COUNT" -eq "${#ABIS[@]}" ]] || die "expected ${#ABIS[@]} native libraries, found $NATIVE_COUNT"
printf '%s\n' "$ENTRIES" | grep -E "^lib/"
say "apk: $SIGNED"
say "sha256: $(sha256sum "$SIGNED" | awk '{print $1}')"
say "size: $(stat -c %s "$SIGNED") bytes"

if [[ "$INSTALL" == 1 ]]; then
    [[ -x "$ADB" ]] || die "adb not found: $ADB"
    say "==> install and launch"
    "$ADB" install -r "$SIGNED"
    "$ADB" shell am force-stop "$PACKAGE"
    "$ADB" shell am start -W -n "$PACKAGE/$ACTIVITY"
fi

printf '%s\n' "$SIGNED"
