package com.r34browser.app.data.api

import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.model.SortMode
import com.r34browser.app.data.model.TagSuggestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

class RedGifsApiClient(
    private val okHttpClient: OkHttpClient
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val tokenMutex = Mutex()
    @Volatile
    private var cachedToken: String? = null
    @Volatile
    private var tokenFetchedAtMs: Long = 0L

    private data class CachedSlug(val pair: Pair<String, String>, val expiresAtMs: Long)
    private val resolvedSlugCache = ConcurrentHashMap<String, CachedSlug>()

    private suspend fun getToken(forceRefresh: Boolean = false): String = tokenMutex.withLock {
        val now = System.currentTimeMillis()
        val existing = cachedToken
        if (!forceRefresh && !existing.isNullOrBlank() && (now - tokenFetchedAtMs) < 8 * 60 * 1000L) {
            return existing
        }
        val req = Request.Builder()
            .url("https://api.redgifs.com/v2/auth/temporary")
            .get()
            .build()
        okHttpClient.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty().trim()
            if (!res.isSuccessful) {
                throw IOException("RedGIFs auth HTTP ${res.code}")
            }
            val token = json.parseToJsonElement(body).jsonObject["token"]?.jsonPrimitive?.contentOrNull
                ?: throw IOException("RedGIFs token not found")
            cachedToken = token
            tokenFetchedAtMs = now
            token
        }
    }

    private suspend fun executeAuthenticatedGet(url: String): String = withContext(Dispatchers.IO) {
        var token = getToken(forceRefresh = false)
        repeat(2) { attempt ->
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty().trim()
                if (res.code == 401 && attempt == 0) {
                    token = getToken(forceRefresh = true)
                    return@use
                }
                if (!res.isSuccessful) {
                    throw IOException("RedGIFs HTTP ${res.code}")
                }
                return@withContext body
            }
        }
        throw IOException("RedGIFs authentication failed")
    }

    companion object {
        internal fun buildSearchUrl(
            query: String,
            sortMode: SortMode,
            page: Int,
            count: Int = 30
        ): String {
            val cleanedQuery = query.trim()
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() && !it.startsWith("-") && !it.startsWith("sort:") && !it.startsWith("score:") }
                .joinToString(" ") { it.replace('_', ' ') }
                .trim()

            // RedGIFs API v2 valid order values: top28, top, latest, trending (note: "new" returns HTTP 400,
            // and "trending" without a query returns empty results).
            val order = when (sortMode) {
                SortMode.TOP_SCORE -> "top28"
                SortMode.RECENT -> "latest"
                SortMode.MOST_UPDATED -> if (cleanedQuery.isNotBlank()) "trending" else "top28"
                SortMode.RANDOM -> "top"
            }

            return "https://api.redgifs.com/v2/gifs/search".toHttpUrl().newBuilder()
                .addQueryParameter("order", order)
                .addQueryParameter("page", (page + 1).toString())
                .addQueryParameter("count", count.coerceIn(10, 60).toString())
                .apply {
                    if (cleanedQuery.isNotBlank()) {
                        addQueryParameter("query", cleanedQuery)
                    }
                }
                .build()
                .toString()
        }
    }

    suspend fun fetchPosts(
        query: String,
        sortMode: SortMode,
        page: Int,
        count: Int = 30
    ): List<Post> = withContext(Dispatchers.IO) {
        val url = buildSearchUrl(query = query, sortMode = sortMode, page = page, count = count)
        val body = executeAuthenticatedGet(url)
        if (!body.startsWith("{")) return@withContext emptyList()
        val root = json.parseToJsonElement(body).jsonObject
        val gifs = root["gifs"] as? JsonArray ?: return@withContext emptyList()
        val parsed = gifs.mapNotNull { el -> parseGifToPost(el as? JsonObject ?: return@mapNotNull null) }
        if (sortMode == SortMode.RANDOM) parsed.shuffled() else parsed
    }

    suspend fun resolveRedGifsSlug(slug: String): Pair<String, String>? = withContext(Dispatchers.IO) {
        val clean = slug.trim().lowercase().substringBefore('?').substringBefore('#')
        if (clean.isBlank()) return@withContext null
        val now = System.currentTimeMillis()
        resolvedSlugCache[clean]?.let { cached ->
            if (cached.expiresAtMs > now) return@withContext cached.pair
            resolvedSlugCache.remove(clean)
        }

        runCatching {
            val body = executeAuthenticatedGet("https://api.redgifs.com/v2/gifs/$clean")
            val gifObj = json.parseToJsonElement(body).jsonObject["gif"] as? JsonObject ?: return@runCatching null
            val urls = gifObj["urls"] as? JsonObject ?: return@runCatching null
            val hd = urls["hd"]?.jsonPrimitive?.contentOrNull.orEmpty()
                .ifBlank { urls["sd"]?.jsonPrimitive?.contentOrNull.orEmpty() }
            val poster = urls["poster"]?.jsonPrimitive?.contentOrNull.orEmpty()
                .ifBlank { urls["thumbnail"]?.jsonPrimitive?.contentOrNull.orEmpty() }
            if (hd.isNotBlank()) {
                val pair = hd to poster
                if (resolvedSlugCache.size >= 200) {
                    val expiredKeys = resolvedSlugCache.entries.filter { it.value.expiresAtMs <= now }.map { it.key }
                    expiredKeys.forEach { resolvedSlugCache.remove(it) }
                    if (resolvedSlugCache.size >= 200) resolvedSlugCache.clear()
                }
                resolvedSlugCache[clean] = CachedSlug(pair, now + 15L * 60L * 1000L)
                pair
            } else null
        }.getOrNull()
    }

    suspend fun fetchAutocomplete(query: String): List<TagSuggestion> = withContext(Dispatchers.IO) {
        val cleaned = query.trim().removePrefix("-")
        if (cleaned.length < 2) return@withContext emptyList()
        runCatching {
            val url = "https://api.redgifs.com/v2/tags/suggest".toHttpUrl().newBuilder()
                .addQueryParameter("query", cleaned)
                .build()
                .toString()
            val body = executeAuthenticatedGet(url)
            if (body.startsWith("[")) {
                json.parseToJsonElement(body).jsonArray.mapNotNull { el ->
                    val name = el.jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    TagSuggestion(value = name, label = name)
                }
            } else if (body.startsWith("{")) {
                val arr = json.parseToJsonElement(body).jsonObject["tags"] as? JsonArray ?: return@runCatching emptyList()
                arr.mapNotNull { el ->
                    val name = when (el) {
                        is JsonObject -> el["name"]?.jsonPrimitive?.contentOrNull
                        else -> el.jsonPrimitive.contentOrNull
                    } ?: return@mapNotNull null
                    val count = (el as? JsonObject)?.get("count")?.jsonPrimitive?.intOrNull
                    TagSuggestion(value = name, label = name, count = count)
                }
            } else emptyList()
        }.getOrDefault(emptyList())
    }

    private fun parseGifToPost(obj: JsonObject): Post? {
        val slug = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val urls = obj["urls"] as? JsonObject ?: return null
        val hd = urls["hd"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val sd = urls["sd"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val fileUrl = hd.ifBlank { sd }
        if (fileUrl.isBlank()) return null

        val poster = urls["poster"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val thumb = urls["thumbnail"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val preview = thumb.ifBlank { poster }.ifBlank { fileUrl }

        val hasAudio = obj["hasAudio"]?.jsonPrimitive?.booleanOrNull ?: false
        val rawTags = (obj["tags"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.replace(" ", "_") }
            ?.filter { it.isNotBlank() }
            ?.toMutableList()
            ?: mutableListOf()
        if (hasAudio && rawTags.none { it.equals("sound", ignoreCase = true) }) {
            rawTags.add(0, "sound")
        }

        // 60-bit deterministic synthetic ID (near-zero birthday collision risk)
        val h1 = slug.hashCode().toLong() and 0xFFFFFFFFL
        val h2 = slug.reversed().hashCode().toLong() and 0xFFFFFFFL
        val stableId = (1L shl 60) or (h1 shl 28) or h2
        return Post(
            id = stableId,
            previewUrl = preview,
            sampleUrl = sd.ifBlank { fileUrl },
            fileUrl = fileUrl,
            width = obj["width"]?.jsonPrimitive?.intOrNull ?: 720,
            height = obj["height"]?.jsonPrimitive?.intOrNull ?: 1280,
            owner = obj["userName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            rating = "explicit",
            score = obj["likes"]?.jsonPrimitive?.intOrNull ?: 0,
            tags = rawTags.distinct(),
            source = "https://www.redgifs.com/watch/$slug",
            booruSource = BooruSource.REDGIFS
        )
    }
}
