# Building & releasing Cattygram

Cattygram is a **rewrite/patch set** on top of the official Telegram for Android
source (pinned to commit `4a0740dc`, v13.4.6 / build 7421). No source tree is
committed here; everything is fetched and patched at build time.

## Pipeline

```
config.properties (pins upstream commit)
        │
        ▼
scripts/rewrite.sh
  ├─ clone Telegram @ pinned commit + git submodule update --init --recursive
  ├─ rebrand (APP_PACKAGE / AppName)
  ├─ rewrite bundled google-services.json package_name to our applicationId
  └─ scripts/port_public_proxy.sh
        ├─ copy ported proxy sources (org.cattygram.proxy)
        ├─ install vendored tcp2ws module (patches/public-proxy/tcp2ws)
        └─ scripts/integrate_proxy.py (anchor-matched, idempotent)
        │
        ▼
.github/workflows/build-release.yml
  ├─ inject secrets (proxy host/hash, API id/hash, keystore, FCM)
  ├─ ./gradlew :TMessagesProj_App:assembleAfatRelease
  ├─ rename app.apk -> Cattygram-arm64-v8a.apk
  └─ gh release create/upload
```

> **Why `TMessagesProj_App` and `afat`?** In upstream 13.4.6 `TMessagesProj` is
> an **Android library** (it produces no APK). The APK comes from the
> `TMessagesProj_App` application module. Upstream no longer ships per-ABI
> splits: the `afat` flavor is a **fat APK** containing `arm64-v8a`,
> `armeabi-v7a`, `x86` and `x86_64`, named `app.apk`. We rename it to
> `Cattygram-arm64-v8a.apk` for the release; the artifact genuinely contains
> the arm64-v8a native libraries.

## GitHub Secrets

Configure in **Settings → Secrets and variables → Actions**:

| Secret | Required | Purpose |
| --- | --- | --- |
| `CATTYGRAM_WS_HOST` | no | Built-in proxy WS/CDN gateway host (default `proxy.cattygram.example`) |
| `CATTYGRAM_WS_CONN_HASH` | no | Gateway connection hash (default `cattygram`) |
| `KEYSTORE` | recommended | Base64 release keystore; falls back to AOSP android debug key if absent |
| `RELEASE_KEY_ALIAS` | recommended | Keystore key alias (default `androidkey`) |
| `RELEASE_KEY_PASSWORD` | recommended | Key password (default `android`) |
| `RELEASE_STORE_PASSWORD` | recommended | Store password (default `android`) |
| `TELEGRAM_API_ID` | no | Telegram API id; official client defaults are used if absent |
| `TELEGRAM_API_HASH` | no | Telegram API hash |
| `GOOGLE_SERVICES_JSON` | no | Base64 `google-services.json` matching `org.cattygram.messenger` for real FCM |

> The default keystore is the well-known AOSP `android` debug key — fine for
> testing, **not** for distribution. Supply your own `KEYSTORE` + passwords for
> a genuine signed release. API credentials and signing keys are never stored
> in this repository.
>
> Without `GOOGLE_SERVICES_JSON`, the bundled file is patched to our package
> name so the build succeeds, but push notifications need a real Firebase
> project configured for `org.cattygram.messenger`.

## Triggering a release

1. **Push a tag** matching `v*` (e.g. `git tag v13.4.6-cattygram && git push --tags`).
2. **Manual**: Actions → *Build & Release (arm64-v8a)* → Run workflow →
   optionally set the `tag` input (otherwise auto-generated).

Both produce an artifact `Cattygram-arm64-v8a` and publish a GitHub Release
with `Cattygram-arm64-v8a.apk` attached.

## Building locally

```bash
bash scripts/rewrite.sh build/telegram
# optional: add proxy host/hash + credentials to build/telegram/gradle.properties
#   CATTYGRAM_PROXY_HOST=...
#   CATTYGRAM_PROXY_CONN_HASH=...
cd build/telegram
./gradlew :TMessagesProj_App:assembleAfatRelease --no-configuration-cache
cp TMessagesProj_App/build/outputs/apk/afat/release/app.apk Cattygram-arm64-v8a.apk
```

`build/` is git-ignored. The first run clones large native submodules and
downloads the NDK/CMake, so it takes a while.
