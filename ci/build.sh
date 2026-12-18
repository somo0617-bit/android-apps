#!/usr/bin/env bash
# CI 빌드 스크립트 — 서명된 APK 3종과 플레이스토어용 AAB 3종을 만든다.
# 필요한 환경변수(워크플로에서 secrets 로 주입):
#   KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD
set -euo pipefail

cd "$(dirname "$0")/.."

GRADLE_VERSION="8.7"

if [ -z "${KEYSTORE_BASE64:-}" ]; then
  echo "::error::KEYSTORE_BASE64 secret is not set"
  exit 1
fi

mkdir -p keystore
printf '%s' "$KEYSTORE_BASE64" | base64 -d > keystore/release.jks
ls -l keystore/release.jks

export KEYSTORE_PATH="keystore/release.jks"
export KEYSTORE_PASSWORD="${KEYSTORE_PASSWORD:?KEYSTORE_PASSWORD missing}"
export KEY_ALIAS="${KEY_ALIAS:-appstudio}"
export KEY_PASSWORD="${KEY_PASSWORD:-$KEYSTORE_PASSWORD}"

# Gradle 8.7 (AGP 8.5.x 와 짝이 맞는 버전) 준비
GRADLE_BIN="$(command -v gradle || true)"
if [ -z "$GRADLE_BIN" ]; then
  echo "Downloading Gradle ${GRADLE_VERSION}"
  curl -sSL -o /tmp/gradle.zip "https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip"
  unzip -q /tmp/gradle.zip -d "$HOME/gradle-dist"
  GRADLE_BIN="$HOME/gradle-dist/gradle-${GRADLE_VERSION}/bin/gradle"
fi
echo "Gradle: $($GRADLE_BIN --version | grep -E '^Gradle' || true)"
echo "JAVA: $(java -version 2>&1 | head -1)"
echo "ANDROID_HOME: ${ANDROID_HOME:-unset}"

"$GRADLE_BIN" assembleRelease bundleRelease --no-daemon --stacktrace

mkdir -p out
echo "== outputs tree"
find app/build/outputs -type f \( -name '*.apk' -o -name '*.aab' \) | sort

pick() { find "$1" -type f -name "$2" | sort -V | tail -1; }

cp "$(pick app/build/outputs/apk/piggy .apk)"   out/chicken-piggy.apk
cp "$(pick app/build/outputs/apk/grocery .apk)" out/grocery-budget.apk
cp "$(pick app/build/outputs/apk/health .apk)"  out/family-health.apk
cp "$(pick app/build/outputs/bundle/piggyRelease .aab)"   out/chicken-piggy.aab
cp "$(pick app/build/outputs/bundle/groceryRelease .aab)" out/grocery-budget.aab
cp "$(pick app/build/outputs/bundle/healthRelease .aab)"  out/family-health.aab
ls -l out

# 서명 검증
APKSIGNER="$(ls -d "$ANDROID_HOME"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -1 || true)"
for f in out/*.apk; do
  echo "== verify $f"
  if [ -n "$APKSIGNER" ]; then
    "$APKSIGNER" verify --print-certs "$f" | head -20
  else
    unzip -l "$f" | grep -E "META-INF/(CERT|.*\.RSA)" || true
  fi
done
