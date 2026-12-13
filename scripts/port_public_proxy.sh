#!/usr/bin/env bash
# port_public_proxy.sh — Apply the Nullgram "Built-in Public Proxy" feature to
# a freshly checked-out official Telegram Android tree.
#
# Mechanism (from qwq233/Nullgram):
#   1. A local SOCKS5 server (tcp2ws) tunnels TCP -> WebSocket via a CDN host.
#   2. ConnectionsManager redirects the built-in proxy address to 127.0.0.1:<port>.
#   3. ProxyListActivity renders that entry as "Built-in Public Proxy" and opens
#      a dedicated WsSettingsActivity instead of the normal proxy editor.
#
# Usage: ./scripts/port_public_proxy.sh [TELEGRAM_TREE]

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TREE="${1:-$ROOT/build/telegram}"
PATCHDIR="$ROOT/patches/public-proxy"
SRCDIR="$TREE/TMessagesProj/src/main"

echo "==> Porting public proxy into ${TREE}"

# 1. Ported Kotlin/Java sources (namespace: org.cattygram.proxy).
mkdir -p "$SRCDIR/java/org/cattygram/proxy"
cp "$PATCHDIR/WebSocketHelper.kt"      "$SRCDIR/java/org/cattygram/proxy/WebSocketHelper.kt"
cp "$PATCHDIR/WsSettingsActivity.java" "$SRCDIR/java/org/cattygram/proxy/WsSettingsActivity.java"

# 2. Proxy strings resource.
mkdir -p "$SRCDIR/res/values"
cp "$PATCHDIR/strings_cattygram.xml"   "$SRCDIR/res/values/strings_cattygram.xml"

# 3. tcp2ws library module. Use the vendored source shipped in this repo
#    (patches/public-proxy/tcp2ws) — no network fetch, fully self-contained.
moddir="$TREE/TMessagesProj_Modules/tcp2ws"
echo "==> Installing vendored tcp2ws module into ${moddir}"
rm -rf "$moddir"
mkdir -p "$moddir"
cp -r "$PATCHDIR/tcp2ws/." "$moddir/"

# 4. Surgical, idempotent integration edits to upstream files.
python3 "$ROOT/scripts/integrate_proxy.py" "$TREE"

echo "==> Public proxy port applied"
