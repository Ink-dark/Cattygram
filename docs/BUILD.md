# Building & releasing Cattygram

Cattygram is a **rewrite/patch set** on top of the official Telegram for Android
source. The build is fully automated by GitHub Actions; no source tree is
committed here.

## Pipeline

```
config.properties (pins upstream commit)
        │
        ▼
scripts/rewrite.sh
  ├─ clone Telegram @ pinned commit
  ├─ rebrand (applicationId / AppName)
  └─ scripts/port_public_proxy.sh
        ├─ copy ported proxy sources
        ├─ fetch tcp2ws module
        └─ scripts/integrate_proxy.py (anchor-matched, idempotent)
        │
        ▼
.github/workflows/build-release.yml
  ├─ inject secrets (API id/hash, keystore, FCM, proxy host)
  ├─ ./gradlew :TMessagesProj:assembleRelease
  ├─ pick *arm64*.apk
  └─ gh release create/upload
```

## Required GitHub Secrets

Configure these in **Settings → Secrets and variables → Actions**:

| Secret | Required | Purpose |
| --- | --- | --- |
| `TELEGRAM_API_ID` | yes | Telegram API id (app id) |
| `TELEGRAM_API_HASH` | yes | Telegram API hash |
| `KEYSTORE` | yes | Base64 of the release keystore |
| `RELEASE_KEY_ALIAS` | yes | Keystore key alias |
| `RELEASE_KEY_PASSWORD` | yes | Key password |
| `RELEASE_STORE_PASSWORD` | yes | Store password |
| `GOOGLE_SERVICES_JSON` | no | Base64 of `google-services.json` for FCM |
| `CATTYGRAM_WS_HOST` | no | Public-proxy WS gateway host |
| `CATTYGRAM_WS_CONN_HASH` | no | Gateway connection hash |

> Telegram API credentials and signing keys must be your own. They are never
> stored in this repository.

## Triggering a release

Two ways:

1. **Push a tag** matching `v*` (e.g. `git tag v13.4.6-cattygram && git push --tags`).
2. **Manual**: Actions → *Build & Release (arm64-v8a)* → Run workflow →
   optionally set the `tag` input.

Both produce an artifact `Cattygram-arm64-v8a` and publish a GitHub Release
with the APK attached.

## Building locally

```bash
bash scripts/rewrite.sh build/telegram
# add your credentials to build/telegram/TMessagesProj/gradle.properties
# add signing + google-services.json as described above
cd build/telegram
./gradlew :TMessagesProj:assembleRelease
find . -name '*arm64*.apk'
```

`build/` is git-ignored.
