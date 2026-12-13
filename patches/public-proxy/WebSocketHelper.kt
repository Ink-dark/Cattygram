/*
 * Cattygram — built-in public proxy (ported from qwq233/Nullgram).
 *
 * Copyright (C) 2019-2024 qwq233 <qwq233@qwq2333.top>
 * Portions (C) 2026 Cattygram contributors.
 * Licensed under GNU GPL v2 or later.
 *
 * Original: top.qwq2333.nullgram.helpers.WebSocketHelper
 *
 * Behavior: starts a local SOCKS5 server (tcp2ws) that tunnels TCP traffic
 * to a Telegram datacenter over WebSocket via a CDN host. The rest of the app
 * only ever talks to 127.0.0.1:<socksPort>, wired in ConnectionsManager.
 */
package org.cattygram.proxy

import android.content.SharedPreferences
import org.tcp2ws.tcp2wsServer
import org.telegram.messenger.BuildConfig
import org.telegram.messenger.MessagesController
import java.net.ServerSocket

object WebSocketHelper {

    /** Identifies the built-in proxy entry inside SharedConfig.proxyList. */
    const val proxyServer: String = BuildConfig.CATTYGRAM_PROXY_HOST

    /** Default local SOCKS5 listening port. */
    private const val DEFAULT_SOCKS_PORT = 6356

    private var socksPort = -1
    private var tcp2wsStarted = false
    private var tcp2wsServer: tcp2wsServer? = null

    private val userAgent = "Cattygram ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    private val connHash = BuildConfig.CATTYGRAM_PROXY_CONN_HASH

    enum class WsProvider(val num: Int, var host: String) {
        Cattygram(0, BuildConfig.CATTYGRAM_PROXY_HOST),
        Custom(2, "");
    }

    // ---- preferences -----------------------------------------------------
    private val prefs: SharedPreferences
        get() = MessagesController.getGlobalMainSettings()

    @JvmStatic
    var currentProvider: WsProvider
        get() = when (prefs.getInt(PREF_BACKEND, WsProvider.Cattygram.num)) {
            WsProvider.Custom.num -> {
                WsProvider.Custom.host = prefs.getString(PREF_HOST, "") ?: ""
                WsProvider.Custom
            }
            else -> WsProvider.Cattygram
        }
        set(value) {
            if (value == WsProvider.Custom) {
                value.host = prefs.getString(PREF_HOST, "") ?: ""
            }
            prefs.edit().putInt(PREF_BACKEND, value.num).apply()
        }

    @JvmStatic
    var wsEnableTLS: Boolean
        get() = prefs.getBoolean(PREF_TLS, BuildConfig.CATTYGRAM_PROXY_TLS)
        set(value) { prefs.edit().putBoolean(PREF_TLS, value).apply() }

    @JvmStatic
    fun getProviders(): Pair<ArrayList<String>, ArrayList<WsProvider>> {
        val names = arrayListOf("Cattygram", "Custom")
        val types = arrayListOf(WsProvider.Cattygram, WsProvider.Custom)
        return Pair(names, types)
    }

    @JvmStatic
    fun toggleWsEnableTLS() { wsEnableTLS = !wsEnableTLS }

    @JvmStatic
    fun setCustomHost(host: String) { prefs.edit().putString(PREF_HOST, host).apply() }

    @JvmStatic
    fun wsReloadConfig() {
        tcp2wsServer?.let { server ->
            try {
                server.setCdnDomain(currentProvider.host)
                    .setTls(wsEnableTLS)
                    .setUserAgent((System.getProperty("http.agent") ?: "") + " " + userAgent)
                    .setConnHash(connHash)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    @JvmStatic
    fun getSocksPort(): Int = getSocksPort(if (DEFAULT_SOCKS_PORT > 0) DEFAULT_SOCKS_PORT else -1)

    fun getSocksPort(port: Int): Int {
        if (tcp2wsStarted && socksPort != -1) return socksPort
        return try {
            socksPort = if (port != -1) port else {
                val socket = ServerSocket(0)
                val p = socket.localPort
                socket.close()
                p
            }
            if (!tcp2wsStarted) {
                tcp2wsServer = tcp2wsServer()
                    .setCdnDomain(currentProvider.host)
                    .setTls(wsEnableTLS)
                    .setUserAgent((System.getProperty("http.agent") ?: "") + " " + userAgent)
                    .setConnHash(connHash)
                tcp2wsServer!!.start(socksPort)
                tcp2wsStarted = true
            }
            socksPort
        } catch (e: Exception) {
            e.printStackTrace()
            if (port != -1) getSocksPort(-1) else -1
        }
    }

    private const val PREF_BACKEND = "catty_ws_backend"
    private const val PREF_HOST = "catty_ws_host"
    private const val PREF_TLS = "catty_ws_tls"
}
