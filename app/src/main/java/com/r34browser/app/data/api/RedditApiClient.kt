package com.r34browser.app.data.api

import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.model.SortMode
import com.r34browser.app.data.model.TagSuggestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

class RedditApiClient(
    private val okHttpClient: OkHttpClient,
    private val redGifsApiClient: RedGifsApiClient
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val afterCursors = ConcurrentHashMap<String, String>()
    private val arcticBeforeCursors = ConcurrentHashMap<String, Long>()

    suspend fun fetchPosts(
        subreddit: String,
        query: String,
        sortMode: SortMode,
        page: Int,
        videosOnly: Boolean = false
    ): List<Post> = withContext(Dispatchers.IO) {
        val rawTokens = query.trim().split(Regex("\\s+"))
            .filter { it.isNotBlank() && !it.startsWith("-") && !it.startsWith("sort:") && !it.startsWith("score:") }

        // If user typed "r/something" in search bar, browse that subreddit directly!
        val explicitSub = rawTokens.firstOrNull { it.startsWith("r/", ignoreCase = true) }
            ?.substringAfter("r/")?.trim('/')
        val activeSub = (explicitSub ?: subreddit).trim().removePrefix("r/").ifBlank { "hentai" }
        val searchTerms = rawTokens.filterNot { it.startsWith("r/", ignoreCase = true) || it.equals("video", ignoreCase = true) }
            .joinToString(" ")

        val cursorKey = "$activeSub|$searchTerms|${sortMode.name}|$videosOnly"
        if (page == 0) {
            afterCursors.remove(cursorKey)
            arcticBeforeCursors.remove(cursorKey)
        }
        val afterToken = if (page > 0) afterCursors[cursorKey] else null
        val arcticBefore = if (page > 0) arcticBeforeCursors[cursorKey] else null

        val directResult = if (page == 0 || !afterToken.isNullOrBlank()) {
            fetchDirectRedditJson(activeSub, searchTerms, sortMode, afterToken, cursorKey)
        } else {
            null
        }

        val postObjects: List<JsonObject> = if (directResult != null) {
            directResult
        } else {
            // Seamless fallback via Arctic Shift mirror (bypasses Reddit HTTP 403 on VPNs / anonymous clients!)
            fetchViaArcticShift(activeSub, searchTerms, arcticBefore, cursorKey)
        }

        val sem = Semaphore(permits = 5)
        val parsed = coroutineScope {
            postObjects.map { postObj ->
                async { sem.withPermit { parseRedditPost(postObj, activeSub, videosOnly) } }
            }.awaitAll().filterNotNull()
        }

        when (sortMode) {
            SortMode.TOP_SCORE -> if (directResult == null) parsed.sortedByDescending { it.score } else parsed
            SortMode.RANDOM -> parsed.shuffled()
            else -> parsed
        }
    }

    private fun fetchDirectRedditJson(
        activeSub: String,
        searchTerms: String,
        sortMode: SortMode,
        afterToken: String?,
        cursorKey: String
    ): List<JsonObject>? = runCatching {
        val url = if (searchTerms.isNotBlank()) {
            val redditSort = when (sortMode) {
                SortMode.TOP_SCORE -> "top"
                SortMode.RECENT -> "new"
                SortMode.MOST_UPDATED -> "relevance"
                SortMode.RANDOM -> "top"
            }
            "https://www.reddit.com/r/$activeSub/search.json".toHttpUrl().newBuilder()
                .addQueryParameter("q", searchTerms)
                .addQueryParameter("restrict_sr", "1")
                .addQueryParameter("include_over_18", "1")
                .addQueryParameter("sort", redditSort)
                .addQueryParameter("limit", "40")
                .addQueryParameter("raw_json", "1")
                .apply { if (!afterToken.isNullOrBlank()) addQueryParameter("after", afterToken) }
                .build()
        } else {
            val (pathSort, timeWindow) = when (sortMode) {
                SortMode.TOP_SCORE -> "top" to "week"
                SortMode.RECENT -> "new" to null
                SortMode.MOST_UPDATED -> "hot" to null
                SortMode.RANDOM -> "top" to "all"
            }
            "https://www.reddit.com/r/$activeSub/$pathSort.json".toHttpUrl().newBuilder()
                .addQueryParameter("limit", "40")
                .addQueryParameter("raw_json", "1")
                .apply {
                    if (timeWindow != null) addQueryParameter("t", timeWindow)
                    if (!afterToken.isNullOrBlank()) addQueryParameter("after", afterToken)
                }
                .build()
        }

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", NetworkConfig.REDDIT_USER_AGENT)
            .get()
            .build()

        okHttpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@runCatching null
            val body = res.body?.string().orEmpty().trim()
            if (!body.startsWith("{")) return@runCatching null
            val dataObj = json.parseToJsonElement(body).jsonObject["data"] as? JsonObject
                ?: return@runCatching null
            val nextAfter = dataObj["after"]?.jsonPrimitive?.contentOrNull
            if (!nextAfter.isNullOrBlank()) {
                afterCursors[cursorKey] = nextAfter
            } else {
                afterCursors.remove(cursorKey)
            }
            val arr = dataObj["children"] as? JsonArray ?: return@runCatching emptyList()
            arr.mapNotNull { (it as? JsonObject)?.get("data") as? JsonObject }
        }
    }.getOrNull()

    private fun fetchViaArcticShift(
        activeSub: String,
        searchTerms: String,
        beforeEpoch: Long?,
        cursorKey: String
    ): List<JsonObject> {
        val urlBuilder = "https://arctic-shift.photon-reddit.com/api/posts/search".toHttpUrl().newBuilder()
            .addQueryParameter("subreddit", activeSub)
            .addQueryParameter("limit", "50")
            .addQueryParameter("sort", "desc")
        if (searchTerms.isNotBlank()) {
            urlBuilder.addQueryParameter("title", searchTerms)
        }
        if (beforeEpoch != null && beforeEpoch > 0L) {
            urlBuilder.addQueryParameter("before", beforeEpoch.toString())
        }
        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", NetworkConfig.E621_USER_AGENT)
            .get()
            .build()
        return okHttpClient.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty().trim()
            if (!res.isSuccessful) {
                throw IOException("Reddit r/$activeSub unavailable (HTTP ${res.code})")
            }
            if (!body.startsWith("{")) return emptyList()
            val arr = json.parseToJsonElement(body).jsonObject["data"] as? JsonArray ?: return emptyList()
            val objs = arr.mapNotNull { it as? JsonObject }
            val oldestUtc = objs.mapNotNull { it["created_utc"]?.jsonPrimitive?.longOrNull }.minOrNull()
            if (oldestUtc != null && objs.size >= 10) {
                arcticBeforeCursors[cursorKey] = oldestUtc - 1L
            } else {
                arcticBeforeCursors.remove(cursorKey)
            }
            objs
        }
    }

    internal suspend fun parseRedditPost(
        obj: JsonObject,
        subreddit: String,
        videosOnly: Boolean
    ): Post? {
        if (obj["stickied"]?.jsonPrimitive?.booleanOrNull == true) return null
        val redditId = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val title = unescapeHtmlText(obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty())
        val permalink = unescapeHtmlUrl(obj["permalink"]?.jsonPrimitive?.contentOrNull.orEmpty())
        val score = obj["score"]?.jsonPrimitive?.intOrNull ?: 0
        val author = obj["author"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val destUrl = unescapeHtmlUrl(
            obj["url_overridden_by_dest"]?.jsonPrimitive?.contentOrNull
                ?: obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
        )
        val thumb = unescapeHtmlUrl(
            obj["thumbnail"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.startsWith("http") }.orEmpty()
        )

        // Extract preview image + dimensions if present
        val previewImageObj = ((obj["preview"] as? JsonObject)
            ?.get("images") as? JsonArray)
            ?.firstOrNull() as? JsonObject
        val previewSource = previewImageObj?.get("source") as? JsonObject
        val previewUrl = unescapeHtmlUrl(
            previewSource?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
        ).ifBlank { thumb }
        var width = previewSource?.get("width")?.jsonPrimitive?.intOrNull ?: 0
        var height = previewSource?.get("height")?.jsonPrimitive?.intOrNull ?: 0

        var fileUrl = ""
        var sampleUrl = ""
        var bestPreview = previewUrl
        var hasSound = false
        val galleryUrls = mutableListOf<String>()

        // 1. Native Reddit video (v.redd.it): prefer HLS (.m3u8) for full native audio via Media3 HLS!
        val redditVideo = ((obj["secure_media"] as? JsonObject)?.get("reddit_video") as? JsonObject)
            ?: ((obj["media"] as? JsonObject)?.get("reddit_video") as? JsonObject)
            ?: (((obj["crosspost_parent_list"] as? JsonArray)?.firstOrNull() as? JsonObject)
                ?.get("secure_media") as? JsonObject)?.get("reddit_video") as? JsonObject

        if (redditVideo != null) {
            val hls = unescapeHtmlUrl(redditVideo["hls_url"]?.jsonPrimitive?.contentOrNull.orEmpty())
            val fallback = unescapeHtmlUrl(redditVideo["fallback_url"]?.jsonPrimitive?.contentOrNull.orEmpty())
            val bestVideo = hls.ifBlank { fallback }
            if (bestVideo.isNotBlank()) {
                fileUrl = bestVideo
                sampleUrl = fallback.ifBlank { bestVideo }
                width = redditVideo["width"]?.jsonPrimitive?.intOrNull ?: width
                height = redditVideo["height"]?.jsonPrimitive?.intOrNull ?: height
                hasSound = redditVideo["has_audio"]?.jsonPrimitive?.booleanOrNull
                    ?: !(redditVideo["is_gif"]?.jsonPrimitive?.booleanOrNull ?: true)
            }
        }

        // 2. Embedded RedGIFs link -> resolve HD MP4 with audio!
        if (fileUrl.isBlank() && destUrl.contains("redgifs.com", ignoreCase = true)) {
            val slug = Regex("""redgifs\.com/(?:watch|ifr)/([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)
                .find(destUrl)?.groupValues?.getOrNull(1)
            if (!slug.isNullOrBlank()) {
                val resolved = redGifsApiClient.resolveRedGifsSlug(slug)
                if (resolved != null) {
                    fileUrl = resolved.first
                    sampleUrl = resolved.first
                    bestPreview = resolved.second.ifBlank { bestPreview }
                    hasSound = true
                }
            }
        }

        // 3. Reddit preview mp4 variant (for animated GIFs / imgur gifv)
        if (fileUrl.isBlank()) {
            val mp4Variant = ((previewImageObj?.get("variants") as? JsonObject)
                ?.get("mp4") as? JsonObject)
                ?.get("source") as? JsonObject
            val mp4Url = unescapeHtmlUrl(mp4Variant?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty())
            if (mp4Url.isNotBlank()) {
                fileUrl = mp4Url
                sampleUrl = mp4Url
            }
        }

        // 4. Reddit Gallery (multi-image: extract ALL ordered gallery photos!)
        if (fileUrl.isBlank() && !videosOnly && obj["is_gallery"]?.jsonPrimitive?.booleanOrNull == true) {
            val metadata = obj["media_metadata"] as? JsonObject
            val orderedIds = ((obj["gallery_data"] as? JsonObject)?.get("items") as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.get("media_id")?.jsonPrimitive?.contentOrNull }
                .orEmpty()
            val keys = if (orderedIds.isNotEmpty()) orderedIds else metadata?.keys?.toList().orEmpty()
            keys.forEach { key ->
                val mediaObj = metadata?.get(key) as? JsonObject ?: return@forEach
                val src = mediaObj["s"] as? JsonObject ?: return@forEach
                val urlStr = unescapeHtmlUrl(
                    src["u"]?.jsonPrimitive?.contentOrNull
                        ?: src["gif"]?.jsonPrimitive?.contentOrNull.orEmpty()
                )
                if (urlStr.isNotBlank()) {
                    galleryUrls.add(urlStr)
                    if (width == 0) width = src["x"]?.jsonPrimitive?.intOrNull ?: 0
                    if (height == 0) height = src["y"]?.jsonPrimitive?.intOrNull ?: 0
                }
            }
            if (galleryUrls.isNotEmpty()) {
                fileUrl = galleryUrls.first()
                sampleUrl = galleryUrls.first()
                bestPreview = galleryUrls.first()
            }
        }

        // 5. Direct image / gif / mp4 URL
        if (fileUrl.isBlank()) {
            val lower = destUrl.lowercase().substringBefore('#').substringBefore('?')
            if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
                lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".mp4") || lower.endsWith(".webm")
            ) {
                fileUrl = destUrl
                sampleUrl = previewUrl.ifBlank { destUrl }
                bestPreview = previewUrl.ifBlank { destUrl }
            } else if (lower.endsWith(".gifv") && destUrl.contains("imgur.com", ignoreCase = true)) {
                fileUrl = destUrl.replace(".gifv", ".mp4", ignoreCase = true)
                sampleUrl = fileUrl
            }
        }

        if (fileUrl.isBlank()) return null

        val lowerFile = fileUrl.lowercase().substringBefore('#').substringBefore('?')
        val isVideo = lowerFile.endsWith(".mp4") || lowerFile.endsWith(".webm") || lowerFile.endsWith(".mov") || lowerFile.endsWith(".m3u8")
        if (videosOnly && !isVideo) return null

        val tags = buildList {
            add("r/$subreddit")
            if (hasSound) add("sound")
            val flair = unescapeHtmlText(obj["link_flair_text"]?.jsonPrimitive?.contentOrNull.orEmpty()).trim()
            if (flair.isNotBlank()) add(flair.replace(" ", "_"))
            title.split(Regex("[^A-Za-z0-9_]+"))
                .filter { it.length >= 3 }
                .take(5)
                .forEach { add(it.lowercase()) }
        }.distinct()

        // 60-bit deterministic synthetic ID in Reddit namespace (2L shl 60)
        val h1 = redditId.hashCode().toLong() and 0xFFFFFFFFL
        val h2 = redditId.reversed().hashCode().toLong() and 0xFFFFFFFL
        val stableId = (2L shl 60) or (h1 shl 28) or h2
        return Post(
            id = stableId,
            previewUrl = bestPreview.ifBlank { fileUrl },
            sampleUrl = sampleUrl.ifBlank { fileUrl },
            fileUrl = fileUrl,
            width = width.coerceAtLeast(1),
            height = height.coerceAtLeast(1),
            owner = if (author.isNotBlank()) "u/$author • r/$subreddit" else "r/$subreddit",
            rating = "explicit",
            score = score,
            tags = tags,
            source = if (permalink.startsWith("/")) "https://www.reddit.com$permalink" else destUrl,
            booruSource = BooruSource.REDDIT,
            galleryUrls = galleryUrls
        )
    }

    suspend fun fetchSubredditAutocomplete(query: String): List<TagSuggestion> = withContext(Dispatchers.IO) {
        val cleaned = query.trim().removePrefix("r/").removePrefix("-")
        if (cleaned.length < 2) return@withContext emptyList()
        runCatching {
            val url = "https://www.reddit.com/api/subreddit_autocomplete_v2.json".toHttpUrl().newBuilder()
                .addQueryParameter("query", cleaned)
                .addQueryParameter("include_over_18", "true")
                .addQueryParameter("include_profiles", "false")
                .addQueryParameter("limit", "12")
                .addQueryParameter("raw_json", "1")
                .build()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", NetworkConfig.REDDIT_USER_AGENT)
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty().trim()
                if (!res.isSuccessful || !body.startsWith("{")) return@use emptyList()
                val children = (json.parseToJsonElement(body).jsonObject["data"] as? JsonObject)
                    ?.get("children") as? JsonArray ?: return@use emptyList()
                children.mapNotNull { el ->
                    val data = (el as? JsonObject)?.get("data") as? JsonObject ?: return@mapNotNull null
                    val name = data["display_name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val subs = data["subscribers"]?.jsonPrimitive?.intOrNull
                    TagSuggestion(value = "r/$name", label = "r/$name", count = subs)
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        /**
         * Arctic Shift archives raw Reddit JSON without `raw_json=1`, leaving `&amp;` in signed
         * preview/gallery/video URLs which causes HTTP 403 on `preview.redd.it` / `v.redd.it`.
         */
        internal fun unescapeHtmlUrl(raw: String): String {
            if (!raw.contains('&')) return raw
            var current = raw
            // Unescape up to twice in case of double-encoded ampersands in mirrored payloads
            repeat(2) {
                val next = current
                    .replace("&amp;", "&")
                    .replace("&#38;", "&")
                    .replace("&#x26;", "&", ignoreCase = true)
                if (next == current) return current
                current = next
            }
            return current
        }

        internal fun unescapeHtmlText(raw: String): String {
            if (!raw.contains('&')) return raw
            return raw
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&#x27;", "'", ignoreCase = true)
                .replace("&apos;", "'")
                .replace("&#38;", "&")
                .replace("&#x26;", "&", ignoreCase = true)
                .replace("&amp;", "&")
        }
    }
}
