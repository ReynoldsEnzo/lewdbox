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
 *
 * Includes per-host request coalescing (prevents thundering herd), TTL-aware bounded caching,
 * and IPv6 (AAAA) fallback for IPv6-only mobile networks.
 */
object DohDns : Dns {
    @Volatile
    var enabled: Boolean = true

    private const val MAX_CACHE_ENTRIES = 256
    private const val MIN_TTL_SECONDS = 60L
    private const val MAX_TTL_SECONDS = 600L

    private data class CacheEntry(
        val addresses: List<InetAddress>,
        val expiresAtMs: Long
    )

    private data class DohAnswer(
        val addresses: List<InetAddress>,
        val ttlSeconds: Long
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val hostLocks = ConcurrentHashMap<String, Any>()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val bootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(Dns.SYSTEM)
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(2500, TimeUnit.MILLISECONDS)
            .build()
    }

    private val ipLiteralRegex = Regex("^(\\d{1,3}\\.){3}\\d{1,3}$")

    fun clearCache() {
        cache.clear()
        hostLocks.clear()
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

        // Coalesce concurrent lookups for the same host so parallel image loads share one DoH call
        if (hostLocks.size > MAX_CACHE_ENTRIES * 2) {
            hostLocks.keys.filterNot { cache.containsKey(it) }.forEach { hostLocks.remove(it) }
        }
        val lock = hostLocks.computeIfAbsent(cleanHost) { Any() }
        synchronized(lock) {
            val freshNow = System.currentTimeMillis()
            cache[cleanHost]?.let { entry ->
                if (entry.expiresAtMs > freshNow && entry.addresses.isNotEmpty()) {
                    return entry.addresses
                }
            }

            // Try Cloudflare 1.1.1.1 -> Google 8.8.8.8 via direct HTTPS IP (capped latency before system fallback)
            val endpoints = listOf(
                "https://1.1.1.1/dns-query",
                "https://8.8.8.8/resolve"
            )

            for (endpoint in endpoints) {
                val ipv4 = resolveViaJsonDoh(endpoint, cleanHost, recordType = "A", expectedNumericType = 1)
                val resolved = if (ipv4 != null && ipv4.addresses.isNotEmpty()) {
                    ipv4
                } else {
                    // Fallback to IPv6 (AAAA) for IPv6-only networks/hosts
                    resolveViaJsonDoh(endpoint, cleanHost, recordType = "AAAA", expectedNumericType = 28)
                }
                if (resolved != null && resolved.addresses.isNotEmpty()) {
                    if (cache.size >= MAX_CACHE_ENTRIES) {
                        val expired = cache.entries.filter { it.value.expiresAtMs <= freshNow }.map { it.key }
                        expired.forEach { cache.remove(it) }
                        if (cache.size >= MAX_CACHE_ENTRIES) cache.clear()
                    }
                    val ttlMs = resolved.ttlSeconds.coerceIn(MIN_TTL_SECONDS, MAX_TTL_SECONDS) * 1000L
                    cache[cleanHost] = CacheEntry(
                        addresses = resolved.addresses,
                        expiresAtMs = freshNow + ttlMs
                    )
                    return resolved.addresses
                }
            }
        }

        return Dns.SYSTEM.lookup(hostname)
    }

    private fun resolveViaJsonDoh(
        endpoint: String,
        hostname: String,
        recordType: String,
        expectedNumericType: Int
    ): DohAnswer? {
        return runCatching {
            val url = endpoint.toHttpUrl().newBuilder()
                .addQueryParameter("name", hostname)
                .addQueryParameter("type", recordType)
                .build()

            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/dns-json")
                .get()
                .build()

            bootstrapClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val body = res.body?.string().orEmpty().trim()
                if (!body.startsWith("{")) return null
                val root = json.parseToJsonElement(body).jsonObject
                val answers = root["Answer"] as? JsonArray ?: return null
                var minTtl = MAX_TTL_SECONDS
                val addresses = answers.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val type = obj["type"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                    if (type != expectedNumericType) return@mapNotNull null
                    val ip = obj["data"]?.jsonPrimitive?.contentOrNull?.trim() ?: return@mapNotNull null
                    if (expectedNumericType == 1) {
                        if (!ipLiteralRegex.matches(ip)) return@mapNotNull null
                        if (ip == "0.0.0.0" || ip.startsWith("127.")) return@mapNotNull null
                    } else {
                        if (!ip.contains(":") || ip == "::" || ip == "::1") return@mapNotNull null
                    }
                    val ttl = obj["TTL"]?.jsonPrimitive?.intOrNull?.toLong()
                    if (ttl != null && ttl > 0L) {
                        minTtl = minOf(minTtl, ttl)
                    }
                    runCatching { InetAddress.getByName(ip) }.getOrNull()
                }
                if (addresses.isEmpty()) null else DohAnswer(addresses, minTtl)
            }
        }.getOrNull()
    }
}
