package com.r34browser.app.data.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Lightweight, dependency-free DNS-over-HTTPS (DoH) resolver using direct IP endpoints
 * (Cloudflare 1.1.1.1 / 1.0.0.1 and Google 8.8.8.8) so ISP DNS blocks/sinkholes
 * that cause "Unable to parse TLS packet header" are cleanly bypassed.
 */
object DohDns : Dns {
    @Volatile
    var enabled: Boolean = true

    private data class CacheEntry(
        val addresses: List<InetAddress>,
        val expiresAtMs: Long
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val bootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(Dns.SYSTEM)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    private val ipLiteralRegex = Regex("^(\\d{1,3}\\.){3}\\d{1,3}$")

    fun clearCache() {
        cache.clear()
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val cleanHost = hostname.trim().lowercase()
        if (!enabled || cleanHost == "localhost" || ipLiteralRegex.matches(cleanHost) || cleanHost.contains(":")) {
            return Dns.SYSTEM.lookup(hostname)
        }

        val now = System.currentTimeMillis()
        cache[cleanHost]?.let { entry ->
            if (entry.expiresAtMs > now && entry.addresses.isNotEmpty()) {
                return entry.addresses
            }
        }

        // Try Cloudflare 1.1.1.1 -> Cloudflare 1.0.0.1 -> Google 8.8.8.8 via direct HTTPS IP (never touches ISP DNS)
        val endpoints = listOf(
            "https://1.1.1.1/dns-query",
            "https://1.0.0.1/dns-query",
            "https://8.8.8.8/resolve"
        )

        for (endpoint in endpoints) {
            val resolved = resolveViaJsonDoh(endpoint, cleanHost)
            if (resolved.isNotEmpty()) {
                cache[cleanHost] = CacheEntry(
                    addresses = resolved,
                    expiresAtMs = now + 5L * 60L * 1000L // 5 min cache
                )
                return resolved
            }
        }

        return Dns.SYSTEM.lookup(hostname)
    }

    private fun resolveViaJsonDoh(endpoint: String, hostname: String): List<InetAddress> {
        return runCatching {
            val url = endpoint.toHttpUrl().newBuilder()
                .addQueryParameter("name", hostname)
                .addQueryParameter("type", "A")
                .build()

            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/dns-json")
                .get()
                .build()

            bootstrapClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val body = res.body?.string().orEmpty().trim()
                if (!body.startsWith("{")) return emptyList()
                val root = json.parseToJsonElement(body).jsonObject
                val answers = root["Answer"] as? JsonArray ?: return emptyList()
                answers.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val type = obj["type"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                    if (type != 1) return@mapNotNull null // Type 1 = A (IPv4)
                    val ip = obj["data"]?.jsonPrimitive?.contentOrNull?.trim() ?: return@mapNotNull null
                    if (!ipLiteralRegex.matches(ip)) return@mapNotNull null
                    // Ignore ISP loopback/unspecified sinkholes
                    if (ip == "0.0.0.0" || ip.startsWith("127.")) return@mapNotNull null
                    runCatching { InetAddress.getByName(ip) }.getOrNull()
                }
            }
        }.getOrDefault(emptyList())
    }
}
