# Built-in Public Proxy — how Nullgram does it, and how we ported it

This document explains the mechanism we copied from
[qwq233/Nullgram](https://github.com/qwq233/Nullgram) and how it is applied to
the latest official Telegram commit by this repo's scripts.

## 1. What "public proxy" means here

It is **not** a normal SOCKS/HTTP proxy the user configures. It is a *built-in*
entry that appears at the top of Telegram's proxy list as **"Built-in Public
Proxy"**. When selected, all MTProto TCP traffic is tunneled through a
WebSocket connection to a public CDN-backed gateway, which then reaches
Telegram's datacenters. This lets users connect in networks that block direct
DC connections but allow HTTPS/WebSocket to CDNs.

Nullgram's implementation is spread across four files:

| File | Role |
| --- | --- |
| `top/qwq2333/nullgram/helpers/WebSocketHelper.kt` | Starts a local SOCKS5 server (`tcp2ws`) and tunnels it to a CDN host over WebSocket; exposes `proxyServer` (the sentinel address) and `getSocksPort()`. |
| `libs/tcp2ws` (submodule / `:libs:tcp2ws`) | The `tcp2wsServer` class that bridges local SOCKS5 ↔ remote WebSocket. |
| `org/telegram/tgnet/ConnectionsManager.java` | If the chosen proxy address equals `proxyServer`, redirects native connections to `127.0.0.1:<socksPort>` instead of using the address directly. |
| `org/telegram/ui/ProxyListActivity.java` | Renders that entry with a localized label, opens the dedicated settings page, and prevents it from being deleted/shared/selected. |
| `top/qwq2333/nullgram/activity/WsSettingsActivity.java` | Settings UI: provider (built-in/custom host) and TLS toggle. |
| `res/values/strings_nullgram.xml` | `PublicProxy`, `WsProvider`, `WsEnableTls`, descriptions. |

Key constants in `WebSocketHelper.kt`:

```kotlin
const val proxyServer = "ck2ut7v3g5zudnjw.top"   // sentinel address in proxy list
enum class WsProvider(val num: Int, var host: String) {
    Nullgram(0, "ck2ut7v3g5zudnjw.top"),
    Custom(2, <user host>)
}
fun getSocksPort(): Int   // starts tcp2ws on 127.0.0.1:6356 (or an ephemeral port)
```

The `ConnectionsManager` hook is the crux:

```java
if (WebSocketHelper.proxyServer.equals(proxySettings.getAddress())) {
    native_setProxySettings(currentAccount, "127.0.0.1",
                            WebSocketHelper.getSocksPort(), "", "", "");
}
```

## 2. How the port works in this repo

Because the official Telegram Android tree is huge (thousands of files + ~25
native submodules), we do **not** commit a fork of the whole source. Instead
this repo is a **rewrite/patch set**:

1. `config.properties` pins the upstream commit (`4a0740dc`, v13.4.6 / 7421)
   and the Cattygram identity + proxy settings.
2. `scripts/rewrite.sh` clones that exact upstream commit, then rebrands it
   (`applicationId`, `AppName`).
3. `scripts/port_public_proxy.sh`:
   - copies the ported `WebSocketHelper.kt` / `WsSettingsActivity.java` /
     `strings_cattygram.xml` into the tree (namespace `org.cattygram.proxy`);
   - fetches the `tcp2ws` module;
   - runs `scripts/integrate_proxy.py`.
4. `scripts/integrate_proxy.py` applies the same edits Nullgram makes, matched
   by **stable anchor strings** (not line numbers), so it survives upstream
   drift and is idempotent:
   - `ConnectionsManager`: 3 hooks (init / checkProxy / setProxySettings);
   - `SharedConfig`: inject built-in proxy on load, exclude from serialization,
     make delete a no-op;
   - `ProxyListActivity`: label, dedicated settings page, no select/share/delete;
   - `build.gradle` / `settings.gradle`: BuildConfig fields + tcp2ws module.

The ported Java/Kotlin deliberately removes Nullgram-specific infrastructure
(`gen.Config`, `ConfigManager`, `Defines`, `Log`, `BaseActivity`, `PopupBuilder`)
and uses stock Telegram APIs (`SharedPreferences`, `BaseFragment`,
`AlertDialog`) so it compiles on a clean upstream tree.

## 3. Differences from Nullgram

- Namespace is `org.cattygram.proxy` (not `top.qwq2333.nullgram`).
- The sentinel host comes from `BuildConfig.CATTYGRAM_PROXY_HOST`, injected at
  build time from `CATTYGRAM_WS_HOST` — no hardcoded third-party domain.
- Provider names and strings are rebranded to Cattygram.

## 4. Caveats

- You must run your own WS gateway (or point `CATTYGRAM_WS_HOST` at one you are
  authorized to use). Nullgram's default host is **not** reused.
- `connHash` / user-agent must match what your gateway expects.
