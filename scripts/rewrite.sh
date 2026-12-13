#!/usr/bin/env bash
# rewrite.sh — Fetch the latest official Telegram Android commit and "rewrite"
# it into Cattygram (rebrand applicationId / app name, then port the Nullgram
# built-in public proxy).
#
# Usage:  ./scripts/rewrite.sh [WORKDIR]
#   WORKDIR defaults to ./build/telegram (git-ignored).
#
# The script is idempotent: it always resets to the pinned upstream commit
# before applying patches, so it can be re-run safely.

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CFG="$ROOT/config.properties"
WORKDIR="${1:-$ROOT/build/telegram}"

# --- tiny .properties reader (key=value, '#' comments) --------------------
cfg() {
  grep -E "^${1}=" "$CFG" | head -n1 | cut -d'=' -f2- | sed 's/^[[:space:]]*//;s/[[:space:]]*$//'
}

UP_OWNER="$(cfg upstream.owner)"
UP_REPO="$(cfg upstream.repo)"
UP_BRANCH="$(cfg upstream.branch)"
UP_COMMIT="$(cfg upstream.commit)"
APP_NAME="$(cfg app.name)"
APP_ID="$(cfg app.applicationId)"

echo "==> Cattygram rewrite"
echo "    upstream : ${UP_OWNER}/${UP_REPO} @ ${UP_COMMIT}"
echo "    identity : ${APP_NAME} (${APP_ID})"
echo "    workdir  : ${WORKDIR}"

mkdir -p "$(dirname "$WORKDIR")"
if [ ! -d "$WORKDIR/.git" ]; then
  echo "==> Cloning upstream"
  git clone --filter=blob:none --no-checkout "https://github.com/${UP_OWNER}/${UP_REPO}.git" "$WORKDIR"
fi

cd "$WORKDIR"
echo "==> Fetching & resetting to pinned commit"
git fetch --depth 1 origin "$UP_COMMIT" 2>/dev/null || git fetch origin "$UP_BRANCH"
git checkout -f "$UP_COMMIT"
git clean -fdx -e .git

# --- Apply branding rewrite -----------------------------------------------
echo "==> Rebranding (applicationId / app name)"
# Upstream reads applicationId from APP_PACKAGE in gradle.properties.
if [ -f gradle.properties ]; then
  sed -i "s/^APP_PACKAGE=.*/APP_PACKAGE=${APP_ID}/" gradle.properties
fi
# Publish the app under the Cattygram package namespace in TMessagesProj too.
GRADLE="TMessagesProj/build.gradle"
if [ -f "$GRADLE" ]; then
  sed -i "s/applicationId \"org.telegram.messenger\"/applicationId \"${APP_ID}\"/g" "$GRADLE"
fi

STRINGS="TMessagesProj/src/main/res/values/strings.xml"
if [ -f "$STRINGS" ]; then
  sed -i "s|<string name=\"AppName\">Telegram</string>|<string name=\"AppName\">${APP_NAME}</string>|g" "$STRINGS"
fi

# --- Port the built-in public proxy ---------------------------------------
echo "==> Porting Nullgram built-in public proxy"
bash "$ROOT/scripts/port_public_proxy.sh" "$WORKDIR"

echo "==> Rewrite complete: ${WORKDIR}"
echo "    Next: build with GitHub Actions, see docs/BUILD.md"
