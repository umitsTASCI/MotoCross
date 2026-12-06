#!/usr/bin/env bash
# =============================================================================
# scripts/build-rust-android.sh
#
# Ubuntu/macOS twin of scripts/build-rust-android.ps1. The two scripts are kept
# line-for-line equivalent on purpose: same pinned NDK lookup, same
# `RUSTFLAGS` SONAME, same three ABIs, same `llvm-readelf -d` gate, same
# optional NDK link probe. A change here belongs in the .ps1 file too (and the
# paragraph in scripts/README.md names that difference).
#
# What it does, per ABI:
#   1. `cargo ndk -t <abi> -p 26 -o <out> build --release -p motocross-ffi`
#      produces `target/<triple>/release/libmotocross_ffi.a` and copies
#      `libmotocross_ffi.so` to `<out>/<abi>/`.
#   2. Rejects any `.so` whose `SONAME` is not `libmotocross_ffi.so`, or whose
#      `DT_NEEDED` carries an absolute path. Rust cdylibs have no SONAME by
#      default, so a library linked by full path gets that path embedded and
#      the device fails with `dlopen failed: library "C:/.../libmotocross_ffi.so"
#      not found`. `RUSTFLAGS` below adds the SONAME explicitly.
#   3. Unless `--skip-link-probe`: compiles a throw-away C++ translation unit
#      that includes the frozen `motocross.h` with this NDK's clang (every
#      `static_assert` runs for that ABI), links a throw-away C program against
#      the staticlib calling `mc_engine_create`, `mc_engine_cluster_step` and
#      `mc_engine_destroy`, and reads the ELF machine plus the exported
#      `mc_engine_*` symbols with the NDK's `llvm-readelf` / `llvm-nm`.
#
# Outputs live under `rust/target/` (git-ignored). A JSON summary is written
# next to them for the W2 hand-off; nothing outside `rust/target/` is written.
#
# The script also runs under Git Bash on Windows, which is how it was verified
# locally; the .ps1 file is the native Windows path and needs no bash.
#
# Usage:
#   bash scripts/build-rust-android.sh
#   bash scripts/build-rust-android.sh --abi arm64-v8a --skip-link-probe
#
# Environment overrides:
#   NDK_VERSION  (default 27.0.12077973, the app's ndkVersion)
#   API_LEVEL    (default 26, the app's minSdk)
#   OUTPUT_DIR   (default rust/target/android-jniLibs)
# =============================================================================
set -euo pipefail

DEFAULT_NDK_VERSION="27.0.12077973"
DEFAULT_API_LEVEL="26"

ndk_version="${NDK_VERSION:-$DEFAULT_NDK_VERSION}"
api_level="${API_LEVEL:-$DEFAULT_API_LEVEL}"
output_dir="${OUTPUT_DIR:-}"
skip_link_probe=0
abis=(arm64-v8a armeabi-v7a x86_64)

usage() {
    sed -n '2,40p' "${BASH_SOURCE[0]}" | sed -e 's/^# \{0,1\}//' -e '/^$/d'
}

die() {
    echo "error: $*" >&2
    exit 1
}

# The scripts twin: keep this table identical to $targets in the .ps1 file.
triple_for_abi() {
    case "$1" in
        arm64-v8a)   echo "aarch64-linux-android" ;;
        armeabi-v7a) echo "armv7-linux-androideabi" ;;
        x86_64)      echo "x86_64-linux-android" ;;
        *)           return 1 ;;
    esac
}

# cygpath exists only in Git Bash/MSYS; on Linux/macOS it is a no-op.
native_path() {
    if command -v cygpath >/dev/null 2>&1; then
        cygpath -w "$1"
    else
        printf '%s\n' "$1"
    fi
}

json_escape() {
    printf '%s' "$1" | sed -e 's/\\/\\\\/g' -e 's/"/\\"/g'
}

json_list() {
    local first=1 item
    for item in "$@"; do
        [ -n "$item" ] || continue
        [ "$first" -eq 1 ] || printf ', '
        first=0
        printf '"%s"' "$(json_escape "$item")"
    done
}

while [ $# -gt 0 ]; do
    case "$1" in
        --abi)
            [ $# -ge 2 ] || die "--abi needs a value"
            IFS=',' read -r -a abis <<< "$2"
            shift 2
            ;;
        --ndk-version)
            [ $# -ge 2 ] || die "--ndk-version needs a value"
            ndk_version="$2"
            shift 2
            ;;
        --api-level)
            [ $# -ge 2 ] || die "--api-level needs a value"
            api_level="$2"
            shift 2
            ;;
        --output-dir)
            [ $# -ge 2 ] || die "--output-dir needs a value"
            output_dir="$2"
            shift 2
            ;;
        --skip-link-probe)
            skip_link_probe=1
            shift
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        *)
            echo "unknown argument: $1" >&2
            usage >&2
            exit 2
            ;;
    esac
done

script_dir="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
repo_root="$(cd -- "$script_dir/.." && pwd)"
rust_root="$repo_root/rust"
ffi_root="$rust_root/motocross-ffi"
include_dir="$ffi_root/include"
header_file="$include_dir/motocross.h"

if [ ! -f "$header_file" ]; then
    die "frozen header not found: $header_file"
fi
if [ ! -f "$rust_root/Cargo.toml" ]; then
    die "rust workspace not found: $rust_root"
fi
if [ -z "$output_dir" ]; then
    output_dir="$rust_root/target/android-jniLibs"
fi

for abi in "${abis[@]}"; do
    triple_for_abi "$abi" >/dev/null || die "unsupported ABI: $abi (expected arm64-v8a, armeabi-v7a or x86_64)"
done

# ---------------------------------------------------------------------------
# Pinned NDK: the same revision app/build.gradle.kts declares. A different
# revision would not prove that the APK's NDK links the Rust archive.
# ---------------------------------------------------------------------------
resolve_pinned_ndk() {
    local version="$1"
    local candidates=() candidate properties found sdk

    [ -n "${ANDROID_NDK_HOME:-}" ] && candidates+=("$(native_path "$ANDROID_NDK_HOME")")
    [ -n "${ANDROID_NDK_ROOT:-}" ] && candidates+=("$(native_path "$ANDROID_NDK_ROOT")")
    for sdk in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" \
               "$HOME/Android/Sdk" "$HOME/Library/Android/sdk" \
               "${LOCALAPPDATA:-}/Android/Sdk"; do
        [ -n "$sdk" ] || continue
        candidates+=("$(native_path "$sdk")/ndk/$version")
    done

    for candidate in "${candidates[@]}"; do
        properties="$candidate/source.properties"
        [ -f "$properties" ] || continue
        found="$(sed -nE 's/^[[:space:]]*Pkg\.Revision[[:space:]]*=[[:space:]]*(.+)$/\1/p' "$properties" | head -n1 | tr -d '\r' | sed -e 's/^[[:space:]]*//' -e 's/[[:space:]]*$//')"
        [ "$found" = "$version" ] || continue
        printf '%s\n' "$candidate"
        return 0
    done

    echo "NDK $version was not found." >&2
    echo "Searched: ${candidates[*]}" >&2
    echo "Install it with sdkmanager \"ndk;$version\", or point ANDROID_NDK_HOME at the" >&2
    echo "matching folder. The app pins ndkVersion = \"$version\" in app/build.gradle.kts," >&2
    echo "so building against another revision would not prove anything." >&2
    return 1
}

ndk="$(resolve_pinned_ndk "$ndk_version")" || exit 1

toolchain_bin=""
exe=""
for host in linux-x86_64 darwin-x86_64 windows-x86_64; do
    candidate="$ndk/toolchains/llvm/prebuilt/$host/bin"
    if [ -d "$candidate" ]; then
        toolchain_bin="$candidate"
        [ "$host" = "windows-x86_64" ] && exe=".exe"
        break
    fi
done
[ -n "$toolchain_bin" ] || die "no llvm toolchain under $ndk/toolchains/llvm/prebuilt"

clang="$toolchain_bin/clang$exe"
clangxx="$toolchain_bin/clang++$exe"
readelf="$toolchain_bin/llvm-readelf$exe"
nm="$toolchain_bin/llvm-nm$exe"
for tool in "$clang" "$clangxx" "$readelf" "$nm"; do
    [ -f "$tool" ] || die "NDK tool missing: $tool"
done

cargo_ndk_version=""
if ! cargo_ndk_version="$(cargo ndk --version 2>&1)"; then
    die "cargo-ndk is not available; install it with: cargo install cargo-ndk --version 4.1.2 --locked"
fi
cargo_ndk_version="$(printf '%s\n' "$cargo_ndk_version" | head -n1 | tr -d '\r')"

export ANDROID_NDK_HOME="$ndk"
if [ -n "$exe" ]; then
    export ANDROID_NDK_HOME="$(native_path "$ndk")"
fi

echo "NDK       : $ndk"
echo "cargo ndk : $cargo_ndk_version"
echo "clang     : $("$clang" --version 2>&1 | head -n1 | tr -d '\r')"
echo "output    : $output_dir"
echo

installed_targets="$(rustup target list --installed | tr -d '\r')"
for abi in "${abis[@]}"; do
    triple="$(triple_for_abi "$abi")"
    if ! printf '%s\n' "$installed_targets" | grep -Fqx "$triple"; then
        die "rust target $triple is not installed; run: rustup target add $triple"
    fi
done

# Only ever clean inside rust/target.
target_root="$rust_root/target"
mkdir -p "$target_root"
mkdir -p "$(dirname "$output_dir")"
target_abs="$(cd -- "$target_root" && pwd)"
output_parent_abs="$(cd -- "$(dirname "$output_dir")" && pwd)"
case "$output_parent_abs/" in
    "$target_abs"/*) ;;
    *) die "refusing to clean $output_parent_abs/$(basename "$output_dir"); output must live under $target_abs" ;;
esac
output_abs="$output_parent_abs/$(basename "$output_dir")"
rm -rf -- "$output_abs"
mkdir -p "$output_abs"

cargo_args=(ndk)
for abi in "${abis[@]}"; do
    cargo_args+=(-t "$abi")
done
cargo_args+=(--platform "$api_level" -o "$(native_path "$output_abs")" build --release -p motocross-ffi)

# Android's linker takes the DT_NEEDED entry from the SONAME, not from the
# linker argument path. Rust cdylibs carry no SONAME by default: linking the
# library by full path embedded the build machine's absolute Windows path
# (`dlopen failed: library "C:/.../libmotocross_ffi.so" not found`). Passing
# the SONAME explicitly leaves DT_NEEDED as just `libmotocross_ffi.so`.
previous_rustflags="${RUSTFLAGS:-}"
soname_rustflag="-C link-arg=-Wl,-soname,libmotocross_ffi.so"
export RUSTFLAGS="${previous_rustflags:+$previous_rustflags }$soname_rustflag"

(cd -- "$rust_root" && cargo "${cargo_args[@]}")

if [ -n "$previous_rustflags" ]; then
    export RUSTFLAGS="$previous_rustflags"
else
    unset RUSTFLAGS
fi

row_abi=()
row_triple=()
row_ndk=()
row_clang=()
row_so_path=()
row_so_bytes=()
row_static_path=()
row_static_bytes=()
row_elf_machine=()
row_soname=()
row_needed_json=()
row_exported_json=()
row_probe_path=()
row_probe_bytes=()

probe_dir="$target_root/ndk-link-probe"
mkdir -p "$probe_dir"

for abi in "${abis[@]}"; do
    triple="$(triple_for_abi "$abi")"
    release_dir="$rust_root/target/$triple/release"
    so_path="$output_abs/$abi/libmotocross_ffi.so"
    static_lib="$release_dir/libmotocross_ffi.a"
    [ -f "$so_path" ] || die "cargo-ndk did not produce $so_path"
    [ -f "$static_lib" ] || die "cargo-ndk did not produce $static_lib"

    # SONAME contract (v5.11.0 fix): DT_NEEDED must be the bare library name,
    # never a path. Verified independently of the link probe.
    dynamic="$("$readelf" -d "$so_path" | tr -d '\r')"
    soname="$(printf '%s\n' "$dynamic" | sed -n 's/.*(SONAME).*\[\(.*\)\].*/\1/p' | head -n1)"
    needed_entries=()
    while IFS= read -r entry; do
        [ -n "$entry" ] || continue
        needed_entries+=("$entry")
    done < <(printf '%s\n' "$dynamic" | sed -n 's/.*(NEEDED).*\[\(.*\)\].*/\1/p')

    [ "$soname" = "libmotocross_ffi.so" ] || die "$so_path has SONAME '$soname'; expected libmotocross_ffi.so"
    for entry in "${needed_entries[@]:-}"; do
        [ -n "$entry" ] || continue
        case "$entry" in
            */*|*\\*|[A-Za-z]:*) die "$so_path embeds a path in DT_NEEDED: $entry" ;;
        esac
    done

    elf_machine=""
    exported=()
    probe_path=""
    probe_bytes=0

    if [ "$skip_link_probe" -eq 0 ]; then
        header_probe="$probe_dir/header-$abi.cpp"
        printf '%s\n' \
            '// generated by scripts/build-rust-android.sh' \
            '#include "motocross.h"' \
            'int main() { return 0; }' > "$header_probe"
        header_object="$probe_dir/header-$abi.o"
        "$clangxx" "--target=$triple$api_level" -std=c++17 -c \
            "-I$(native_path "$include_dir")" "$header_probe" -o "$header_object"

        probe_source="$probe_dir/probe-$abi.c"
        cat > "$probe_source" <<'PROBE'
/* generated by scripts/build-rust-android.sh: links the Rust archive and
   calls the frozen cluster ABI, so a successful link is the NDK proof. */
#include "motocross.h"
#include <stdio.h>

int main(void) {
    McEngine* engine = mc_engine_create();
    if (!engine) {
        return 1;
    }
    McClusterInput input;
    input.dt_sec = 1.0 / 120.0;
    input.true_speed_ms = 25.0;
    input.lean_angle_rad = 0.0;
    input.load = 0.6;
    input.ambient_lux = 20.0f;
    input.lights_on = 1;
    input.ignition_on = 1;
    input.telltale_flags = MC_TT_NEUTRAL | MC_TT_LOW_BEAM;

    double cluster[MC_CLUSTER_SLOTS];
    int rc = mc_engine_cluster_step(engine, &input, cluster, MC_CLUSTER_SLOTS);
    printf("api=%u cluster_api=%u slots=%zu input_size=%zu step=%d schema=%.0f\n",
           mc_engine_api_version(), mc_engine_cluster_api_version(),
           mc_engine_cluster_slots(), mc_engine_cluster_input_size(), rc,
           cluster[MC_CLUSTER_SLOT_SCHEMA_VERSION]);
    mc_engine_destroy(engine);
    return (rc == MC_OK && cluster[MC_CLUSTER_SLOT_SCHEMA_VERSION] == 1.0) ? 0 : 2;
}
PROBE
        probe_binary="$probe_dir/probe-$abi"
        "$clang" "--target=$triple$api_level" -std=c11 -fPIE -pie \
            "-I$(native_path "$include_dir")" "$probe_source" "$(native_path "$static_lib")" \
            -o "$probe_binary" -llog -ldl -lm
        probe_path="$probe_binary"
        probe_bytes="$(wc -c < "$probe_binary" | tr -d '[:space:]')"

        elf_machine="$("$readelf" -h "$so_path" | tr -d '\r' | sed -n 's/^[[:space:]]*Machine:[[:space:]]*//p' | head -n1)"
        while IFS= read -r symbol; do
            [ -n "$symbol" ] && exported+=("$symbol")
        done < <("$nm" -D --defined-only "$so_path" | tr -d '\r' | awk '{print $NF}' | grep '^mc_engine_' | sort -u || true)
        printf '%s\n' "${exported[@]:-}" | grep -Fqx "mc_engine_cluster_step" \
            || die "$so_path does not export mc_engine_cluster_step"
    fi

    row_abi+=("$abi")
    row_triple+=("$triple")
    row_ndk+=("$ndk_version")
    row_clang+=("$("$clang" --version 2>&1 | head -n1 | tr -d '\r')")
    row_so_path+=("$so_path")
    row_so_bytes+=("$(wc -c < "$so_path" | tr -d '[:space:]')")
    row_static_path+=("$static_lib")
    row_static_bytes+=("$(wc -c < "$static_lib" | tr -d '[:space:]')")
    row_elf_machine+=("$elf_machine")
    row_soname+=("$soname")
    row_needed_json+=("$(json_list "${needed_entries[@]:-}")")
    row_exported_json+=("$(json_list "${exported[@]:-}")")
    row_probe_path+=("$probe_path")
    row_probe_bytes+=("$probe_bytes")
done

echo
printf '%-13s  %10s  %10s  %-20s  %-21s  %11s  %-20s\n' \
    'ABI' '.so bytes' '.a bytes' 'ELF machine' 'SONAME' 'probe bytes' 'cluster_step exported'
printf '%-13s  %10s  %10s  %-20s  %-21s  %11s  %-20s\n' \
    '-------------' '----------' '----------' '--------------------' '---------------------' '-----------' '--------------------'
index=0
while [ "$index" -lt "${#row_abi[@]}" ]; do
    if [ "$skip_link_probe" -ne 0 ]; then
        exported_state="n/a"
        probe_bytes_state="n/a"
    else
        exported_state="no"
        case ",${row_exported_json[$index]}," in
            *'"mc_engine_cluster_step"'*) exported_state="yes" ;;
        esac
        probe_bytes_state="${row_probe_bytes[$index]}"
    fi
    printf '%-13s  %10s  %10s  %-20s  %-21s  %11s  %-20s\n' \
        "${row_abi[$index]}" "${row_so_bytes[$index]}" "${row_static_bytes[$index]}" \
        "${row_elf_machine[$index]}" "${row_soname[$index]}" "$probe_bytes_state" "$exported_state"
    index=$((index + 1))
done

report_path="$target_root/rust-android-spike.json"
{
    printf '{\n'
    printf '  "generated_at": "%s",\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
    printf '  "ndk": "%s",\n' "$(json_escape "$ndk")"
    printf '  "ndk_version": "%s",\n' "$(json_escape "$ndk_version")"
    printf '  "cargo_ndk": "%s",\n' "$(json_escape "$cargo_ndk_version")"
    printf '  "api_level": "%s",\n' "$(json_escape "$api_level")"
    if [ "$skip_link_probe" -ne 0 ]; then
        printf '  "skip_link_probe": true,\n'
    else
        printf '  "skip_link_probe": false,\n'
    fi
    printf '  "abis": [\n'
    index=0
    while [ "$index" -lt "${#row_abi[@]}" ]; do
        [ "$index" -eq 0 ] || printf ',\n'
        printf '    {\n'
        printf '      "abi": "%s",\n' "$(json_escape "${row_abi[$index]}")"
        printf '      "triple": "%s",\n' "$(json_escape "${row_triple[$index]}")"
        printf '      "ndk": "%s",\n' "$(json_escape "${row_ndk[$index]}")"
        printf '      "clang": "%s",\n' "$(json_escape "${row_clang[$index]}")"
        printf '      "so_path": "%s",\n' "$(json_escape "${row_so_path[$index]}")"
        printf '      "so_bytes": %s,\n' "${row_so_bytes[$index]}"
        printf '      "static_path": "%s",\n' "$(json_escape "${row_static_path[$index]}")"
        printf '      "static_bytes": %s,\n' "${row_static_bytes[$index]}"
        printf '      "elf_machine": "%s",\n' "$(json_escape "${row_elf_machine[$index]}")"
        printf '      "soname": "%s",\n' "$(json_escape "${row_soname[$index]}")"
        printf '      "needed": [%s],\n' "${row_needed_json[$index]}"
        printf '      "exported": [%s],\n' "${row_exported_json[$index]}"
        printf '      "probe_path": "%s",\n' "$(json_escape "${row_probe_path[$index]}")"
        printf '      "probe_bytes": %s\n' "${row_probe_bytes[$index]}"
        printf '    }'
        index=$((index + 1))
    done
    printf '\n  ]\n'
    printf '}\n'
} > "$report_path"

echo
echo "report: $report_path"
echo "spike: OK"
