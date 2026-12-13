#!/usr/bin/env python3
"""
integrate_proxy.py — Robustly inject the Cattygram built-in public proxy into a
fresh official Telegram Android source tree (pinned 13.4.6 / 4a0740dc).

Instead of line-number-dependent diffs, this script matches stable anchor
strings and inserts the same changes Nullgram makes. It is idempotent: if an
anchor is already patched it is skipped, so re-running is safe.

Usage: python3 integrate_proxy.py <TELEGRAM_TREE>
"""
import sys, os, re

TREE = sys.argv[1] if len(sys.argv) > 1 else "build/telegram"
PROJ = os.path.join(TREE, "TMessagesProj")
JAVA = os.path.join(PROJ, "src/main/java")

CAM = os.path.join(JAVA, "org/telegram/tgnet/ConnectionsManager.java")
SHC = os.path.join(JAVA, "org/telegram/messenger/SharedConfig.java")
PLA = os.path.join(JAVA, "org/telegram/ui/ProxyListActivity.java")
GRADLE = os.path.join(PROJ, "build.gradle")
SETTINGS = os.path.join(TREE, "settings.gradle")

IMPORT = "import org.cattygram.proxy.WebSocketHelper;"


def edit(path, replacements):
    if not os.path.isfile(path):
        print(f"  ! skip (missing): {path}")
        return
    with open(path, encoding="utf-8") as f:
        s = f.read()
    orig = s
    for anchor, addition, mode in replacements:
        if addition.strip() and addition.strip() in s:
            continue  # already applied
        if anchor not in s:
            print(f"  ! anchor not found in {os.path.basename(path)}: {anchor[:60]!r}")
            continue
        if mode == "after":
            s = s.replace(anchor, anchor + "\n" + addition, 1)
        elif mode == "before":
            s = s.replace(anchor, addition + "\n" + anchor, 1)
        elif mode == "replace":
            old, new = anchor, addition
            s = s.replace(old, new, 1)
    if s != orig:
        with open(path, "w", encoding="utf-8") as f:
            f.write(s)
        print(f"  patched: {os.path.basename(path)}")
    else:
        print(f"  unchanged: {os.path.basename(path)}")


print("==> Integrating built-in public proxy (idempotent)")

# ---- ConnectionsManager --------------------------------------------------
edit(CAM, [
    ("import org.telegram.ui.LoginActivity;",
     IMPORT, "after"),
    ("            if (proxySettings.getType() == ProxySettings.Type.WEB) {\n                int localPort = WebProxyTransport.start(proxySettings.getAddress(), proxySettings.getSecret());",
     "            if (WebSocketHelper.proxyServer.equals(proxySettings.getAddress())) {\n"
     "                native_setProxySettings(currentAccount, \"127.0.0.1\", WebSocketHelper.getSocksPort(), \"\", \"\", \"\");\n"
     "            } else if (proxySettings.getType() == ProxySettings.Type.WEB) {\n"
     "                int localPort = WebProxyTransport.start(proxySettings.getAddress(), proxySettings.getSecret());",
     "replace"),
    ("        if (settings.getType() == ProxySettings.Type.WEB) {\n            WebProxyConnectionTester.getInstance().checkProxy(settings, requestTimeDelegate, this::checkWebProxyInternal);",
     "        if (WebSocketHelper.proxyServer.equals(settings.getAddress())) {\n"
     "            return native_checkProxy(currentAccount, \"127.0.0.1\", WebSocketHelper.getSocksPort(), \"\", \"\", \"\", requestTimeDelegate);\n"
     "        }\n"
     "        if (settings.getType() == ProxySettings.Type.WEB) {\n"
     "            WebProxyConnectionTester.getInstance().checkProxy(settings, requestTimeDelegate, this::checkWebProxyInternal);",
     "replace"),
    ("            if (settings.getType() == ProxySettings.Type.WEB) {\n                int localPort = WebProxyTransport.start(address, secret);",
     "            if (WebSocketHelper.proxyServer.equals(address)) {\n"
     "                address = \"127.0.0.1\";\n"
     "                port = WebSocketHelper.getSocksPort();\n"
     "                username = \"\";\n"
     "                password = \"\";\n"
     "                secret = \"\";\n"
     "            } else if (settings.getType() == ProxySettings.Type.WEB) {\n"
     "                int localPort = WebProxyTransport.start(address, secret);",
     "replace"),
])

# ---- SharedConfig --------------------------------------------------------
edit(SHC, [
    ("import org.telegram.utils.proxy.ProxySettings;",
     IMPORT, "after"),
    ("        if (currentProxy == null && proxySettings.isValid()) {\n            ProxyInfo info = currentProxy = new ProxyInfo(proxySettings);\n            proxyList.add(0, info);\n        }\n    }",
     "        if (currentProxy == null && proxySettings.isValid()) {\n"
     "            ProxyInfo info = currentProxy = new ProxyInfo(proxySettings);\n"
     "            proxyList.add(0, info);\n"
     "        }\n"
     "        boolean hasBuiltIn = false;\n"
     "        for (ProxyInfo pi : proxyList) {\n"
     "            if (WebSocketHelper.proxyServer.equals(pi.settings.getAddress())) { hasBuiltIn = true; break; }\n"
     "        }\n"
     "        if (!hasBuiltIn) {\n"
     "            proxyList.add(new ProxyInfo(ProxySettings.builder()\n"
     "                    .setAddress(WebSocketHelper.proxyServer).setPort(1080).build()));\n"
     "        }\n"
     "    }",
     "replace"),
    ("        List<ProxyInfo> infoToSerialize = new ArrayList<>(proxyList);",
     "        infoToSerialize.removeIf(info -> WebSocketHelper.proxyServer.equals(info.settings.getAddress()));",
     "after"),
    ("    public static void deleteProxy(ProxyInfo proxyInfo) {",
     "        if (proxyInfo != null && WebSocketHelper.proxyServer.equals(proxyInfo.settings.getAddress())) return;\n",
     "after"),
])

# ---- ProxyListActivity ---------------------------------------------------
edit(PLA, [
    ("import java.util.List;",
     "import org.cattygram.proxy.WebSocketHelper;\nimport org.cattygram.proxy.WsSettingsActivity;", "after"),
    ("            checkImageView.setOnClickListener(v -> presentFragment(new ProxySettingsActivity(currentInfo)));",
     "            checkImageView.setOnClickListener(v -> {\n"
     "                if (WebSocketHelper.proxyServer.equals(currentInfo.settings.getAddress())) {\n"
     "                    presentFragment(new WsSettingsActivity(currentInfo));\n"
     "                } else {\n"
     "                    presentFragment(new ProxySettingsActivity(currentInfo));\n"
     "                }\n"
     "            });",
     "replace"),
    ("        public void setProxy(SharedConfig.ProxyInfo proxyInfo) {\n            textView.setText(proxyInfo.settings.getType() == ProxySettings.Type.WEB",
     "        public void setProxy(SharedConfig.ProxyInfo proxyInfo) {\n"
     "            if (WebSocketHelper.proxyServer.equals(proxyInfo.settings.getAddress())) {\n"
     "                textView.setText(LocaleController.getString(\"PublicProxy\", R.string.PublicProxy));\n"
     "            } else {\n"
     "            textView.setText(proxyInfo.settings.getType() == ProxySettings.Type.WEB",
     "replace"),
    ("                    : proxyInfo.settings.getAddress() + \":\" + proxyInfo.settings.getPort());\n            currentInfo = proxyInfo;",
     "                    : proxyInfo.settings.getAddress() + \":\" + proxyInfo.settings.getPort());\n"
     "            }\n"
     "            currentInfo = proxyInfo;",
     "replace"),
    ("            SharedConfig.ProxyInfo info = proxyList.get(position - proxyStartRow);\n            if (selectedItems.contains(info)) {",
     "            SharedConfig.ProxyInfo info = proxyList.get(position - proxyStartRow);\n"
     "            if (WebSocketHelper.proxyServer.equals(info.settings.getAddress())) return;\n"
     "            if (selectedItems.contains(info)) {",
     "replace"),
    ("                    cell.setSelectionEnabled(!selectedItems.isEmpty(), false);",
     "                    if (!WebSocketHelper.proxyServer.equals(info.settings.getAddress())) {\n"
     "                        cell.setSelectionEnabled(!selectedItems.isEmpty(), false);\n"
     "                    }",
     "replace"),
])

# ---- build.gradle: BuildConfig fields + tcp2ws dep -------------------------
# Values come from Gradle properties (local.properties / -P / env-derived),
# with safe fallbacks so a missing secret never breaks configuration.
edit(GRADLE, [
    ("    defaultConfig {\n        minSdk 23",
     "    defaultConfig {\n"
     "        buildConfigField \"String\", \"CATTYGRAM_PROXY_HOST\", '\"' + (project.findProperty(\"CATTYGRAM_PROXY_HOST\") ?: \"proxy.cattygram.example\") + '\"'\n"
     "        buildConfigField \"String\", \"CATTYGRAM_PROXY_CONN_HASH\", '\"' + (project.findProperty(\"CATTYGRAM_PROXY_CONN_HASH\") ?: \"cattygram\") + '\"'\n"
     "        buildConfigField \"boolean\", \"CATTYGRAM_PROXY_TLS\", \"true\"\n"
     "        minSdk 23",
     "replace"),
    ("dependencies {",
     "    implementation project(':TMessagesProj_Modules:tcp2ws')", "after"),
])

edit(SETTINGS, [
    ("include ':TMessagesProj_Modules:jlatexmath'",
     "include ':TMessagesProj_Modules:tcp2ws'\ninclude ':TMessagesProj_Modules:jlatexmath'", "replace"),
])

print("==> Integration complete")
