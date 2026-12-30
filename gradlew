#!/usr/bin/env bash
set -Eeuo pipefail

APP_HOME="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
PROPERTIES="$APP_HOME/gradle/wrapper/gradle-wrapper.properties"
if [[ ! -f "$PROPERTIES" ]]; then
  echo "Missing $PROPERTIES" >&2
  exit 1
fi

DIST_URL="$(sed -n 's/^distributionUrl=//p' "$PROPERTIES" | sed 's/\\:/\:/g' | tr -d '\r')"
DIST_SHA="$(sed -n 's/^distributionSha256Sum=//p' "$PROPERTIES" | tr -d '\r')"
if [[ -z "$DIST_URL" || -z "$DIST_SHA" ]]; then
  echo "Gradle distribution URL or SHA-256 is missing" >&2
  exit 1
fi

DIST_FILE="${DIST_URL##*/}"
DIST_NAME="${DIST_FILE%.zip}"
DIST_DIR="${DIST_NAME%-bin}"
DIST_DIR="${DIST_DIR%-all}"
GRADLE_USER_HOME="${GRADLE_USER_HOME:-$HOME/.gradle}"
CACHE="$GRADLE_USER_HOME/wrapper/dists/$DIST_NAME/bootstrap"
GRADLE_BIN="$CACHE/$DIST_DIR/bin/gradle"

if [[ ! -x "$GRADLE_BIN" ]]; then
  mkdir -p "$CACHE"
  TMP_DIR="$(mktemp -d "$CACHE/.gradle-install.XXXXXX")"
  cleanup() { rm -rf "$TMP_DIR"; }
  trap cleanup EXIT
  ZIP="$TMP_DIR/$DIST_FILE"
  echo "Downloading verified Gradle distribution $DIST_NAME..."
  if command -v curl >/dev/null 2>&1; then
    curl --fail --location --retry 3 --connect-timeout 20 "$DIST_URL" --output "$ZIP"
  elif command -v wget >/dev/null 2>&1; then
    wget -O "$ZIP" "$DIST_URL"
  else
    echo "Install curl or wget to bootstrap Gradle." >&2
    exit 1
  fi

  if command -v sha256sum >/dev/null 2>&1; then
    ACTUAL_SHA="$(sha256sum "$ZIP" | awk '{print $1}')"
  else
    ACTUAL_SHA="$(shasum -a 256 "$ZIP" | awk '{print $1}')"
  fi
  if [[ "$ACTUAL_SHA" != "$DIST_SHA" ]]; then
    echo "Gradle checksum mismatch. Expected $DIST_SHA, got $ACTUAL_SHA" >&2
    exit 1
  fi

  unzip -q "$ZIP" -d "$TMP_DIR"
  if [[ ! -x "$TMP_DIR/$DIST_DIR/bin/gradle" ]]; then
    echo "Gradle archive did not contain $DIST_DIR/bin/gradle" >&2
    exit 1
  fi
  rm -rf "$CACHE/$DIST_DIR"
  mv "$TMP_DIR/$DIST_DIR" "$CACHE/$DIST_DIR"
fi

if [[ ! -x "$GRADLE_BIN" ]]; then
  echo "Gradle executable not found at $GRADLE_BIN" >&2
  exit 1
fi

exec "$GRADLE_BIN" -p "$APP_HOME" "$@"
