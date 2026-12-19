package com.platter.music.data.api

import com.platter.music.data.local.AppSettings
import com.platter.music.domain.model.SoundCloudRoutingMode
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import okhttp3.Authenticator
import okhttp3.Credentials

data class ParsedProxySpec(
    val type: Proxy.Type,
    val host: String,
    val port: Int,
    val username: String? = null,
    val password: String? = null,
) {
    fun toJavaProxy(): Proxy = Proxy(type, InetSocketAddress(host, port))
}

object SoundCloudProxySupport {
    private val SC_HOSTS = setOf(
        "soundcloud.com",
        "www.soundcloud.com",
        "m.soundcloud.com",
        "on.soundcloud.com",
        "api-v2.soundcloud.com",
        "media.soundcloud.com",
    )

    fun isSoundCloudHost(host: String?): Boolean {
        val cleaned = host?.trim()?.trimEnd('.')?.lowercase() ?: return false
        if (cleaned in SC_HOSTS) return true
        return cleaned.endsWith(".sndcdn.com") ||
            cleaned.endsWith(".soundcloud.com") ||
            cleaned.endsWith(".soundcloud.cloud")
    }

    fun parseProxySpec(raw: String?): ParsedProxySpec? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val normalized = if ("://" in trimmed) trimmed else "http://$trimmed"
        val uri = runCatching { URI(normalized) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase().orEmpty()
        val type = when (scheme) {
            "socks", "socks5", "socks4" -> Proxy.Type.SOCKS
            "http", "https" -> Proxy.Type.HTTP
            else -> return null
        }
        val host = uri.host?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val port = uri.port.takeIf { it in 1..65535 } ?: when (type) {
            Proxy.Type.SOCKS -> 1080
            Proxy.Type.HTTP -> 8080
            else -> return null
        }
        val userInfo = uri.userInfo
        var user: String? = null
        var pass: String? = null
        if (!userInfo.isNullOrBlank()) {
            val idx = userInfo.indexOf(':')
            if (idx >= 0) {
                user = userInfo.substring(0, idx)
                pass = userInfo.substring(idx + 1)
            } else {
                user = userInfo
                pass = ""
            }
        }
        return ParsedProxySpec(type = type, host = host, port = port, username = user, password = pass)
    }

    fun buildSoundCloudProxySelector(settingsProvider: () -> AppSettings): ProxySelector =
        object : ProxySelector() {
            override fun select(uri: URI?): List<Proxy> {
                val host = uri?.host
                val settings = settingsProvider()
                if (settings.soundCloudRoutingMode == SoundCloudRoutingMode.CUSTOM_PROXY && isSoundCloudHost(host)) {
                    val spec = parseProxySpec(settings.soundCloudProxyUrl)
                    if (spec != null) return listOf(spec.toJavaProxy())
                }
                return listOf(Proxy.NO_PROXY)
            }

            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
        }

    fun buildSoundCloudProxyAuthenticator(settingsProvider: () -> AppSettings): Authenticator =
        Authenticator { _, response ->
            val settings = settingsProvider()
            if (settings.soundCloudRoutingMode != SoundCloudRoutingMode.CUSTOM_PROXY) return@Authenticator null
            val spec = parseProxySpec(settings.soundCloudProxyUrl) ?: return@Authenticator null
            val user = spec.username ?: return@Authenticator null
            if (response.request.header("Proxy-Authorization") != null) return@Authenticator null
            val credential = Credentials.basic(user, spec.password.orEmpty())
            response.request.newBuilder()
                .header("Proxy-Authorization", credential)
                .build()
        }
}
