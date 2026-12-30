#!/usr/bin/env bash
set -Eeuo pipefail

REPO_NAME="bharat-radar-nav"
EXPECTED_OWNER="0556sagar"
GRADLE_VERSION="9.9.4"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd -P)"

for command in git gh java curl unzip; do
  command -v "$command" >/dev/null 2>&1 || {
    echo "Missing required command: $command" >&2
    exit 1
  }
done

JAVA_VERSION="$(java -XshowSettings:properties -version 2>&1 | awk '/java.specification.version =/ {print $3; exit}')"
JAVA_MAJOR="${JAVA_VERSION%%.*}"
if [[ "$JAVA_MAJOR" == "1" ]]; then JAVA_MAJOR="${JAVA_VERSION#1.}"; JAVA_MAJOR="${JAVA_MAJOR%%.*}"; fi
if [[ -z "$JAVA_MAJOR" || "$JAVA_MAJOR" -lt 17 ]]; then
  echo "JDK 17 or newer is required; detected Java ${JAVA_VERSION:-unknown}." >&2
  exit 1
fi

gh auth status >/dev/null 2>&1 || {
  echo "GitHub CLI is not authenticated. Run: gh auth login" >&2
  exit 1
}

OWNER="$(gh api user --jq .login)"
if [[ "$OWNER" != "$EXPECTED_OWNER" ]]; then
  echo "Authenticated GitHub account is '$OWNER', expected '$EXPECTED_OWNER'." >&2
  echo "Switch accounts with: gh auth switch" >&2
  exit 1
fi

cd "$ROOT"

# The source archive intentionally does not ship a generated wrapper JAR.
# Bootstrap the official wrapper using a temporary, minimal Gradle project.
if [[ ! -f gradle/wrapper/gradle-wrapper.jar ]]; then
  echo "Generating Gradle ${GRADLE_VERSION} wrapper..."
  TMP_DIR="$(mktemp -d)"
  trap 'rm -rf "${TMP_DIR:-}"' EXIT
  curl --fail --location --retry 3 \
    "https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip" \
    --output "$TMP_DIR/gradle.zip"
  unzip -q "$TMP_DIR/gradle.zip" -d "$TMP_DIR"
  mkdir -p "$TMP_DIR/wrapper-bootstrap"
  printf "rootProject.name = 'wrapper-bootstrap'\n" > "$TMP_DIR/wrapper-bootstrap/settings.gradle"
  printf "" > "$TMP_DIR/wrapper-bootstrap/build.gradle"
  (
    cd "$TMP_DIR/wrapper-bootstrap"
    "$TMP_DIR/gradle-${GRADLE_VERSION}/bin/gradle" \
      wrapper --gradle-version "$GRADLE_VERSION" --distribution-type bin
  )
  mkdir -p gradle/wrapper
  cp "$TMP_DIR/wrapper-bootstrap/gradlew" .
  cp "$TMP_DIR/wrapper-bootstrap/gradlew.bat" .
  cp "$TMP_DIR/wrapper-bootstrap/gradle/wrapper/gradle-wrapper.jar" gradle/wrapper/
  cp "$TMP_DIR/wrapper-bootstrap/gradle/wrapper/gradle-wrapper.properties" gradle/wrapper/
  chmod +x ./gradlew
  rm -rf "$TMP_DIR"
  trap - EXIT
fi

if [[ ! -f gradle/wrapper/gradle-wrapper.jar || ! -x ./gradlew ]]; then
  echo "Gradle wrapper generation did not produce the required files." >&2
  exit 1
fi

if [[ ! -d .git ]]; then
  git init -b main
fi

git config user.name >/dev/null 2>&1 || git config user.name "$OWNER"
if ! git config user.email >/dev/null 2>&1; then
  USER_ID="$(gh api user --jq .id)"
  git config user.email "${USER_ID}+${OWNER}@users.noreply.github.com"
fi

git branch -M main
git add -A
if ! git diff --cached --quiet; then
  git commit -m "Build Bharat Radar Nav Android app"
fi

FULL_NAME="$OWNER/$REPO_NAME"
if gh repo view "$FULL_NAME" >/dev/null 2>&1; then
  echo "Repository already exists; attempting a normal fast-forward push."
else
  gh repo create "$FULL_NAME" --public --confirm
fi

if git remote get-url origin >/dev/null 2>&1; then
  git remote set-url origin "https://github.com/$FULL_NAME.git"
else
  git remote add origin "https://github.com/$FULL_NAME.git"
fi

git push -u origin main

echo
echo "Repository: https://github.com/$FULL_NAME"
echo "Actions:    https://github.com/$FULL_NAME/actions"
echo "The first Android CI run should start automatically after push."
