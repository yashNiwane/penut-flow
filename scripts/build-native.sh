#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TINYASR_DIR="${ROOT_DIR}/native/tinyasr"
OUT_BASE="${ROOT_DIR}/app/src/main/cpp/prebuilt"
API_LEVEL="${ANDROID_API_LEVEL:-26}"
ABIS="${ABIS:-arm64-v8a x86_64}"

# Resolve Android NDK
NDK_DIR="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}"
if [[ -z "${NDK_DIR}" ]]; then
  SDK_DIR="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/android-sdk}}"
  if [[ -d "${SDK_DIR}/ndk" ]]; then
    NDK_DIR="$(ls -d "${SDK_DIR}/ndk/"* | sort -V | tail -n 1)"
  fi
fi

if [[ -z "${NDK_DIR}" || ! -d "${NDK_DIR}" ]]; then
  echo "ERROR: Android NDK not found. Set ANDROID_NDK_HOME or install NDK via sdkmanager." >&2
  exit 1
fi

HOST_OS="$(uname -s | tr '[:upper:]' '[:lower:]')"
case "${HOST_OS}" in
  linux*) HOST_TAG="linux-x86_64" ;;
  darwin*) HOST_TAG="darwin-x86_64" ;;
  *) echo "Unsupported host OS: ${HOST_OS}" >&2; exit 1 ;;
esac

TOOLCHAIN="${NDK_DIR}/toolchains/llvm/prebuilt/${HOST_TAG}/bin"
if [[ ! -d "${TOOLCHAIN}" ]]; then
  # Support Apple Silicon host tag fallback
  TOOLCHAIN="${NDK_DIR}/toolchains/llvm/prebuilt/darwin-arm64/bin"
fi
if [[ ! -d "${TOOLCHAIN}" ]]; then
  echo "ERROR: LLVM toolchain not found inside ${NDK_DIR}" >&2
  exit 1
fi

echo "Using NDK: ${NDK_DIR}"
echo "Building TinyASR static library for ABIs: ${ABIS} (API ${API_LEVEL})"

for ABI in ${ABIS}; do
  case "${ABI}" in
    arm64-v8a)
      TARGET="aarch64-linux-android"
      CARGO_ENV="AARCH64_LINUX_ANDROID"
      CLANG="${TOOLCHAIN}/aarch64-linux-android${API_LEVEL}-clang"
      ;;
    armeabi-v7a)
      TARGET="armv7-linux-androideabi"
      CARGO_ENV="ARMV7_LINUX_ANDROIDEABI"
      CLANG="${TOOLCHAIN}/armv7a-linux-androideabi${API_LEVEL}-clang"
      ;;
    x86_64)
      TARGET="x86_64-linux-android"
      CARGO_ENV="X86_64_LINUX_ANDROID"
      CLANG="${TOOLCHAIN}/x86_64-linux-android${API_LEVEL}-clang"
      ;;
    *)
      echo "ERROR: Unsupported ABI: ${ABI}" >&2
      exit 1
      ;;
  esac

  echo "--> Compiling TinyASR for ${ABI} (${TARGET})..."
  env \
    "CC_${TARGET//-/_}=${CLANG}" \
    "CXX_${TARGET//-/_}=${CLANG}++" \
    "AR_${TARGET//-/_}=${TOOLCHAIN}/llvm-ar" \
    "RANLIB_${TARGET//-/_}=${TOOLCHAIN}/llvm-ranlib" \
    "CARGO_TARGET_${CARGO_ENV}_LINKER=${CLANG}" \
    "CARGO_TARGET_${CARGO_ENV}_AR=${TOOLCHAIN}/llvm-ar" \
    cargo build \
      --manifest-path "${TINYASR_DIR}/Cargo.toml" \
      --release \
      --features c-api \
      --target "${TARGET}"

  mkdir -p "${OUT_BASE}/${ABI}"
  cp "${TINYASR_DIR}/target/${TARGET}/release/libtinyasr.a" "${OUT_BASE}/${ABI}/libtinyasr.a"
  ls -lh "${OUT_BASE}/${ABI}/libtinyasr.a"
done

echo "Done building native TinyASR archives."
