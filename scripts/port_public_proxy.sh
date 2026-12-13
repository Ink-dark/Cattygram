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

# 3. tcp2ws library module: clone the source queue's tcp2ws implementation
#    (the same one Nullgram uses) into the tree so the build is self-contained.
#    Override TCP2WS_REPO to point at your own mirror.
TCP2WS_REPO="${TCP2WS_REPO:-https://github.com/qwq233/tcp2ws.git}"
moddir="$TREE/TMessagesProj_Modules/tcp2ws"
if [ ! -d "$moddir/.git" ]; then
  echo "==> Fetching tcp2ws module from ${TCP2WS_REPO}"
  git clone --depth 1 "$TCP2WS_REPO" "$moddir" 2>/dev/null || {
    echo "    ! could not fetch tcp2ws; see docs/PUBLIC_PROXY.md for manual setup" >&2
  }
fi

# 4. Surgical, idempotent integration edits to upstream files.
python3 "$ROOT/scripts/integrate_proxy.py" "$TREE"

echo "==> Public proxy port applied"
