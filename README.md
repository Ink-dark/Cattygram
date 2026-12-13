# Cattygram

基于 [Nullgram](https://github.com/qwq233/Nullgram) 和 [Telegram Android](https://github.com/TelegramMessenger/Telegram-Android) 的究极缝合怪。

Cattygram 不是一份源码拷贝，而是一套**重写 / 补丁集**：它在构建时拉取最新的官方 Telegram Android 提交，完成品牌重写（包名、应用名），移植 Nullgram 的**内置公共代理**，然后由 GitHub Actions 构建 **arm64-v8a** 安装包并自动发版。

## 工作流

```
config.properties  ──pin──▶  最新 Telegram commit (4a0740dc / v13.4.6 / 7421)
        │
        ▼
scripts/rewrite.sh             克隆上游 + 品牌重写
        └─ port_public_proxy.sh 移植内置公共代理
              └─ integrate_proxy.py  锚点匹配、幂等的源码注入
        │
        ▼
.github/workflows/build-release.yml
        注入 secrets → assembleRelease → 上传 arm64-v8a APK → 创建 Release
```

## 内置公共代理（移植自 Nullgram）

Nullgram 的做法是：在设备本地启动一个 SOCKS5 服务（`tcp2ws`），把 MTProto 的 TCP 流量经 WebSocket 通过 CDN 网关转发到 Telegram 数据中心；在代理列表里用一个固定域名作为“内置代理”条目，命中它时把连接重定向到 `127.0.0.1:<port>`，并在 UI 上显示为 **Built-in Public Proxy**、禁止删除。

我们把这个机制完整移植了过来，且去掉了 Nullgram 私有框架依赖，改为使用原版 Telegram 的 `SharedPreferences` / `BaseFragment`，可在干净的上游树上编译。详见 [docs/PUBLIC_PROXY.md](docs/PUBLIC_PROXY.md)。

## 目录

| 路径 | 说明 |
| --- | --- |
| `config.properties` | 上游 pin、品牌身份、代理配置 |
| `scripts/rewrite.sh` | 拉取最新上游 + 重写入口 |
| `scripts/port_public_proxy.sh` | 移植内置公共代理 |
| `scripts/integrate_proxy.py` | 幂等的源码注入脚本 |
| `patches/public-proxy/` | 移植的 Kotlin/Java/字符串源码 |
| `.github/workflows/build-release.yml` | 构建 + 发版工作流 |
| `docs/` | 构建说明与移植分析 |

## 构建 / 发版

推送 `v*` 标签，或在 Actions 手动触发 **Build & Release (arm64-v8a)**。
所需 Secrets 见 [docs/BUILD.md](docs/BUILD.md)。API 凭据与签名密钥均不入库。

## 许可

上游 Telegram 与 Nullgram 源码均遵循 GPL v2 或更高版本。本项目作为补丁集沿用相同许可。
