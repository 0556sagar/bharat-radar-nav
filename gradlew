#!/usr/bin/env bash
set -Eeuo pipefail

APP_HOME="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
PROPERTIES="$APP_HOME/gradle/wrapper/gradle-wrapper.properties"
if [[ ! -f "$PROPERTIES" ]]; then
  echo "Missing $PROPERTIES" >&2
  exit 1
fi

DIST_URL="$(sed -n 's/^distributionUrl=//p' "$PROPERTIES" | sed 's/\\:/:/g' | tr -d '\r')"
DIST_SHA="$(sed -n 's/^distributionSha256Sum=//p' "$PROPERTIES" | tr -d '\r')"
if [[ -z "$DIST_URL" || -z "$DIST_SHA" ]]; then
  echo "Gradle distribution URL or SHA-256 is missing" >&2
  exit 1
fi
DIST_FILE="${DIST_URL##*/}"
DIST_NAME="${DIST_FILE%.zip}"
GRADLE_USER_HOME="${GRADLE_USER_HOME:-$HOME/.gradle}"
CACHE="$GRADLE_USER_HOME/wrapper/dists/$DIST_NAME/bootstrap"
GRADLE_BIN="$CACHE/$DIST_NAME/bin/gradle"

if [[ ! -x "$GRADLE_BIN" ]]; then
  mkdir -p "$CACHE"
  ZIP="$CACHE/$DIST_FILE"
  TMP="$ZIP.part"
  echo "Downloading verified Gradle distribution $DIST_NAME..."
  if command -v curl >/dev/null 2>&1; then
    curl --fail --location --retry 3 --connect-timeout 20 "$DIST_URL" --output "$TMP"
  elif command -v wget >/dev/null 2>&1; then
    wget -O "$TMP" "$DIST_URL"
  else
    echo "Install curl or wget to bootstrap Gradle." >&2
    exit 1
  fi
  if command -v sha256sum >/dev/null 2>&1; then
    ACTUAL_SHA="$(sha256sum "$TMP" | awk '{print $1}')"
  else
    ACTUAL_SHA="$(shasum -a 256 "$TMP" | awk '{print $1}')"
  fi
  if [[ "$ACTUAL_SHA" != "$DIST_SHA" ]]; then
    rm -f "$TMP"
    echo "Gradle checksum mismatch. Expected $DIST_SHA, got $ACTUAL_SHA" >&2
    exit 1
  fi
  mv "$TMP" "$ZIP"
  unzip -q "$ZIP" -d "$CACHE"
  rm -f "$ZIP"
fi

exec "$GRADLE_BIN" -p "$APP_HOME" "$@"
