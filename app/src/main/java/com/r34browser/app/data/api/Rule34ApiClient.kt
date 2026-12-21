package com.r34browser.app.data.api

import android.util.Xml
import android.webkit.CookieManager
import com.r34browser.app.data.model.ApiPostDto
import com.r34browser.app.data.model.AppReleaseUpdate
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.model.PostComment
import com.r34browser.app.data.model.PostNote
import com.r34browser.app.data.model.TagCategory
import com.r34browser.app.data.model.TagSuggestion
import com.r34browser.app.data.model.toDomain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.io.StringReader
import java.util.concurrent.TimeUnit

class MissingAuthException(message: String) : IOException(message)
class CloudflareChallengeException(val targetUrl: String, message: String) : IOException(message)

object NetworkConfig {
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; SM-S928B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    const val E621_USER_AGENT = "LewdBox/2.4 (Android; Open-Source Client)"
    const val REDDIT_USER_AGENT = "android:com.r34browser.app:v2.1.0 (by /u/r34browser)"
    const val REFERER = "https://rule34.xxx/"

    internal fun refererForHost(host: String): String? = when {
        host == "rule34.xxx" || host.endsWith(".rule34.xxx") -> REFERER
        host.contains("redgifs.com") -> "https://www.redgifs.com/"
        host.contains("reddit.com") || host.contains("redd.it") -> "https://www.reddit.com/"
        host.contains("donmai.us") || host.contains("danbooru") -> "https://danbooru.donmai.us/"
        host.contains("yande.re") -> "https://yande.re/"
        host.contains("konachan.com") -> "https://konachan.com/"
        host.contains("e621.net") -> "https://e621.net/"
        host.contains("xbooru.com") -> "https://xbooru.com/"
        host.contains("gelbooru.com") -> "https://gelbooru.com/"
        host.contains("nhentai.net") -> "https://nhentai.net/"
        host.contains("hentaifox.com") -> "https://hentaifox.com/"
        host.contains("imhentai.xxx") -> "https://imhentai.xxx/"
        host.contains("gold-usergeneratedcontent.net") || host.contains("hitomi.la") -> "https://hitomi.la/"
        host.contains("kemono.cr") || host.contains("kemono.su") -> "https://kemono.cr/"
        host.contains("coomer.st") || host.contains("coomer.su") -> "https://coomer.st/"
        host.contains("e-hentai.org") || host.contains("hath.network") -> "https://e-hentai.org/"
        else -> null
    }

    fun createOkHttpClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .dns(DohDns)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .addInterceptor { chain ->
                val original = chain.request()
                val host = original.url.host.lowercase()
                val ua = when {
                    original.header("User-Agent") != null -> original.header("User-Agent")!!
                    host.contains("e621.net") || host.contains("donmai.us") || host.contains("danbooru") -> E621_USER_AGENT
                    host.contains("reddit.com") -> REDDIT_USER_AGENT
                    else -> USER_AGENT
                }
                val builder = original.newBuilder()
                    .header("User-Agent", ua)
                    .header("Accept", "application/json, text/html, text/plain, */*")

                refererForHost(host)?.let { ref ->
                    builder.header("Referer", ref)
                }

                if (host.contains("redgifs.com")) {
                    builder.header("Origin", "https://www.redgifs.com")
                }

                // Share WebView cookies automatically (useful after user completes Cloudflare verification)
                val cookies = runCatching {
                    CookieManager.getInstance().getCookie(original.url.toString())
                }.getOrNull()
                if (!cookies.isNullOrBlank() && original.header("Cookie").isNullOrBlank()) {
                    builder.header("Cookie", cookies)
                }

                chain.proceed(builder.build())
            }
            .build()
    }
}

class Rule34ApiClient(
    val okHttpClient: OkHttpClient
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun fetchPostsForSource(
        source: BooruSource,
        tags: String,
        page: Int,
        limit: Int = 40,
        r34UserId: String = "",
        r34ApiKey: String = "",
        gelbooruUserId: String = "",
        gelbooruApiKey: String = ""
    ): List<Post> = when (source) {
        BooruSource.RULE34 -> fetchPosts(tags, page, limit, r34UserId, r34ApiKey)
        BooruSource.DANBOORU -> fetchDanbooruPosts(tags, page, limit)
        BooruSource.YANDERE -> fetchMoebooruPosts("https://yande.re/post.json", BooruSource.YANDERE, tags, page, limit)
        BooruSource.KONACHAN -> fetchMoebooruPosts("https://konachan.com/post.json", BooruSource.KONACHAN, tags, page, limit)
        BooruSource.E621 -> fetchE621Posts(tags, page, limit)
        BooruSource.XBOORU -> fetchXbooruPosts(tags, page, limit)
        BooruSource.GELBOORU -> fetchGelbooruPosts(tags, page, limit, gelbooruUserId, gelbooruApiKey)
        BooruSource.REDGIFS, BooruSource.REDDIT, BooruSource.KEMONO, BooruSource.COOMER -> emptyList()
    }

    suspend fun fetchPosts(
        tags: String,
        page: Int,
        limit: Int = 40,
        userId: String = "",
        apiKey: String = ""
    ): List<Post> = withContext(Dispatchers.IO) {
        val urlBuilder = "https://api.rule34.xxx/index.php".toHttpUrl().newBuilder()
            .addQueryParameter("page", "dapi")
            .addQueryParameter("s", "post")
            .addQueryParameter("q", "index")
            .addQueryParameter("json", "1")
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("pid", page.toString())

        if (tags.isNotBlank()) {
            urlBuilder.addQueryParameter("tags", tags.trim())
        }
        if (userId.isNotBlank() && apiKey.isNotBlank()) {
            urlBuilder.addQueryParameter("user_id", userId.trim())
            urlBuilder.addQueryParameter("api_key", apiKey.trim())
        }

        val request = Request.Builder()
            .url(urlBuilder.build())
            .get()
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty().trim()
            if (!response.isSuccessful) {
                if (response.code == 401 || response.code == 403 || body.contains("Missing authentication", ignoreCase = true)) {
                    throw MissingAuthException("Rule34 API authentication required (free API key).")
                }
                throw IOException("Server error HTTP ${response.code}")
            }

            if (body.isBlank() || body == "[]") {
                return@withContext emptyList()
            }

            if (body.contains("Missing authentication", ignoreCase = true) ||
                (body.contains("api_key", ignoreCase = true) && !body.startsWith("["))
            ) {
                throw MissingAuthException(
                    "The Rule34 API requires your free User ID and API Key from rule34.xxx."
                )
            }

            val element: JsonElement = try {
                json.parseToJsonElement(body)
            } catch (e: Exception) {
                if (body.startsWith("<")) {
                    throw IOException("Unexpected server response (HTML/XML). Check your connection or API key.")
                }
                throw IOException("Failed to parse API response: ${e.message}")
            }

            if (element is JsonPrimitive) {
                val msg = element.contentOrNull.orEmpty()
                if (msg.contains("auth", ignoreCase = true) || msg.contains("key", ignoreCase = true)) {
                    throw MissingAuthException(msg)
                }
                throw IOException(msg.ifBlank { "Invalid API response" })
            }

            if (element is JsonObject) {
                val msg = element["message"]?.jsonPrimitive?.contentOrNull
                    ?: element["error"]?.jsonPrimitive?.contentOrNull
                    ?: "Unexpected API response"
                if (msg.contains("auth", ignoreCase = true) || msg.contains("key", ignoreCase = true)) {
                    throw MissingAuthException(msg)
                }
                throw IOException(msg)
            }

            val dtos = json.decodeFromJsonElement(
                kotlinx.serialization.builtins.ListSerializer(ApiPostDto.serializer()),
                element
            )
            dtos.map { it.toDomain(BooruSource.RULE34) }.filter { it.fileUrl.isNotBlank() }
        }
    }

    private suspend fun fetchMoebooruPosts(
        endpoint: String,
        source: BooruSource,
        tags: String,
        page: Int,
        limit: Int
    ): List<Post> = withContext(Dispatchers.IO) {
        val mapped = tags.trim().split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .map { token ->
                when (token.lowercase()) {
                    "sort:score:desc" -> "order:score"
                    "sort:updated:desc" -> "order:change"
                    "sort:random" -> "order:random"
                    else -> token
                }
            }
            .joinToString(" ")

        val urlBuilder = endpoint.toHttpUrl().newBuilder()
            .addQueryParameter("page", (page + 1).toString())
            .addQueryParameter("limit", limit.coerceAtMost(100).toString())
        if (mapped.isNotBlank()) urlBuilder.addQueryParameter("tags", mapped)

        val req = Request.Builder().url(urlBuilder.build()).get().build()
        okHttpClient.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty().trim()
            if (!res.isSuccessful) throw IOException("${source.label} HTTP ${res.code}")
            if (!body.startsWith("[")) return@withContext emptyList()
            json.parseToJsonElement(body).jsonArray.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val fileUrl = obj["file_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (fileUrl.isBlank()) return@mapNotNull null
                val sampleUrl = obj["sample_url"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { fileUrl }
                val previewUrl = obj["preview_url"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { sampleUrl }
                Post(
                    id = obj["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null,
                    previewUrl = previewUrl,
                    sampleUrl = sampleUrl,
                    fileUrl = fileUrl,
                    width = obj["width"]?.jsonPrimitive?.intOrNull ?: 0,
                    height = obj["height"]?.jsonPrimitive?.intOrNull ?: 0,
                    owner = obj["author"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    rating = obj["rating"]?.jsonPrimitive?.contentOrNull ?: "e",
                    score = obj["score"]?.jsonPrimitive?.intOrNull ?: 0,
                    tags = obj["tags"]?.jsonPrimitive?.contentOrNull.orEmpty().split(Regex("\\s+")).filter { it.isNotBlank() },
                    source = obj["source"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    parentId = obj["parent_id"]?.jsonPrimitive?.longOrNull ?: 0L,
                    booruSource = source
                )
            }
        }
    }

    suspend fun fetchDanbooruNotes(postId: Long): List<PostNote> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://danbooru.donmai.us/notes.json".toHttpUrl().newBuilder()
                .addQueryParameter("search[post_id]", postId.toString())
                .addQueryParameter("search[is_active]", "true")
                .build()
            okHttpClient.newCall(Request.Builder().url(url).get().build()).execute().use { res ->
                val body = res.body?.string().orEmpty().trim()
                if (!res.isSuccessful || !body.startsWith("[")) return@use emptyList()
                json.parseToJsonElement(body).jsonArray.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val rawBody = obj["body"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val cleanBody = android.text.Html.fromHtml(rawBody, android.text.Html.FROM_HTML_MODE_LEGACY)
                        .toString().trim()
                    if (cleanBody.isBlank()) return@mapNotNull null
                    PostNote(
                        id = obj["id"]?.jsonPrimitive?.longOrNull ?: 0L,
                        x = obj["x"]?.jsonPrimitive?.intOrNull ?: 0,
                        y = obj["y"]?.jsonPrimitive?.intOrNull ?: 0,
                        width = obj["width"]?.jsonPrimitive?.intOrNull ?: 100,
                        height = obj["height"]?.jsonPrimitive?.intOrNull ?: 60,
                        body = cleanBody
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun checkGithubReleaseUpdate(currentVersionName: String): Result<AppReleaseUpdate> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/reynoldsenzobeta-dotcom/r34-browser-android/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .get()
                .build()
            okHttpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty().trim()
                if (!res.isSuccessful) throw IOException("GitHub API HTTP ${res.code}")
                val obj = json.parseToJsonElement(body).jsonObject
                val tag = obj["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { tag }
                val htmlUrl = obj["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val notes = obj["body"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val assets = obj["assets"] as? JsonArray
                val apkUrl = assets?.firstNotNullOfOrNull { el ->
                    val a = el as? JsonObject ?: return@firstNotNullOfOrNull null
                    val dl = a["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    dl.takeIf { it.endsWith(".apk", ignoreCase = true) }
                }
                val isNewer = isRemoteVersionNewer(currentVersionName, tag.removePrefix("v"))
                AppReleaseUpdate(
                    tagName = tag,
                    releaseName = name,
                    htmlUrl = htmlUrl,
                    apkDownloadUrl = apkUrl,
                    notes = notes,
                    isNewer = isNewer
                )
            }
        }
    }

    private fun isRemoteVersionNewer(localVer: String, remoteVer: String): Boolean {
        val lParts = localVer.removePrefix("v").substringBefore("-").split(".").mapNotNull { it.toIntOrNull() }
        val rParts = remoteVer.removePrefix("v").substringBefore("-").split(".").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(lParts.size, rParts.size)
        for (i in 0 until maxLen) {
            val l = lParts.getOrElse(i) { 0 }
            val r = rParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private suspend fun fetchDanbooruPosts(
        tags: String,
        page: Int,
        limit: Int
    ): List<Post> = withContext(Dispatchers.IO) {
        // Danbooru anonymous API supports max 2 tags per search; use order:rank for global Top Score (order:score times out globally)
        val rawTokens = tags.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val hasRealSearchTag = rawTokens.any { !it.startsWith("sort:", ignoreCase = true) && !it.startsWith("order:", ignoreCase = true) }
        val tokens = rawTokens
            .map { token ->
                when (token.lowercase()) {
                    "sort:score:desc" -> if (hasRealSearchTag) "order:score" else "order:rank"
                    "sort:updated:desc" -> "order:change"
                    "sort:random" -> "order:random"
                    else -> token
                }
            }
            .take(2)

        fun executeDanbooru(queryTokens: List<String>): Pair<Int, String> {
            val urlBuilder = "https://danbooru.donmai.us/posts.json".toHttpUrl().newBuilder()
                .addQueryParameter("page", (page + 1).toString())
                .addQueryParameter("limit", limit.coerceAtMost(100).toString())
            if (queryTokens.isNotEmpty()) {
                urlBuilder.addQueryParameter("tags", queryTokens.joinToString(" "))
            }
            val req = Request.Builder()
                .url(urlBuilder.build())
                .header("User-Agent", NetworkConfig.E621_USER_AGENT)
                .get()
                .build()
            return okHttpClient.newCall(req).execute().use { res ->
                res.code to res.body?.string().orEmpty().trim()
            }
        }

        var (code, body) = executeDanbooru(tokens)
        if (code >= 500 && tokens.contains("order:score")) {
            val fallbackTokens = tokens.map { if (it == "order:score") "order:rank" else it }
            val retry = executeDanbooru(fallbackTokens)
            code = retry.first
            body = retry.second
        }
        if (code !in 200..299) {
            throw IOException("Danbooru HTTP $code")
        }
        if (!body.startsWith("[")) return@withContext emptyList()
        val arr = json.parseToJsonElement(body).jsonArray
        arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val fileUrl = obj["file_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val largeUrl = obj["large_file_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val previewUrl = obj["preview_file_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val bestFile = fileUrl.ifBlank { largeUrl }
            if (bestFile.isBlank()) return@mapNotNull null

            val catMap = mutableMapOf<String, TagCategory>()
            fun collect(field: String, cat: TagCategory) {
                obj[field]?.jsonPrimitive?.contentOrNull.orEmpty()
                    .split(Regex("\\s+")).filter { it.isNotBlank() }
                    .forEach { catMap[it] = cat }
            }
            collect("tag_string_artist", TagCategory.ARTIST)
            collect("tag_string_copyright", TagCategory.COPYRIGHT)
            collect("tag_string_character", TagCategory.CHARACTER)
            collect("tag_string_meta", TagCategory.META)

            val allTags = obj["tag_string"]?.jsonPrimitive?.contentOrNull.orEmpty()
                .split(Regex("\\s+")).filter { it.isNotBlank() }

            Post(
                id = obj["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null,
                previewUrl = previewUrl.ifBlank { largeUrl }.ifBlank { bestFile },
                sampleUrl = largeUrl.ifBlank { bestFile },
                fileUrl = bestFile,
                width = obj["image_width"]?.jsonPrimitive?.intOrNull ?: 0,
                height = obj["image_height"]?.jsonPrimitive?.intOrNull ?: 0,
                owner = "",
                rating = obj["rating"]?.jsonPrimitive?.contentOrNull ?: "e",
                score = obj["score"]?.jsonPrimitive?.intOrNull ?: 0,
                tags = allTags,
                source = obj["source"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                parentId = obj["parent_id"]?.jsonPrimitive?.longOrNull ?: 0L,
                booruSource = BooruSource.DANBOORU,
                preloadedTagCategories = catMap
            )
        }
    }

    private suspend fun fetchE621Posts(
        tags: String,
        page: Int,
        limit: Int
    ): List<Post> = withContext(Dispatchers.IO) {
        val mappedTags = tags.trim().split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .map { token ->
                when (token.lowercase()) {
                    "sort:score:desc" -> "order:score"
                    "sort:updated:desc" -> "order:change"
                    "sort:random" -> "order:random"
                    "video" -> "type:webm"
                    "-video" -> "-type:webm"
                    else -> token
                }
            }
            .joinToString(" ")

        val urlBuilder = "https://e621.net/posts.json".toHttpUrl().newBuilder()
            .addQueryParameter("page", (page + 1).toString())
            .addQueryParameter("limit", limit.coerceAtMost(100).toString())
        if (mappedTags.isNotBlank()) {
            urlBuilder.addQueryParameter("tags", mappedTags)
        }

        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", NetworkConfig.E621_USER_AGENT)
            .get()
            .build()
        okHttpClient.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty().trim()
            if (!res.isSuccessful) throw IOException("e621 HTTP ${res.code}")
            if (body.isBlank()) return@withContext emptyList()

            // Support BOTH new top-level JSON array schema AND legacy {"posts": [...]} schema
            val parsedRoot = json.parseToJsonElement(body)
            val postsArr: JsonArray = when (parsedRoot) {
                is JsonArray -> parsedRoot
                is JsonObject -> parsedRoot["posts"] as? JsonArray ?: return@withContext emptyList()
                else -> return@withContext emptyList()
            }

            postsArr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null

                // New schema: "files": { "original": {...}, "preview": {"jpg": ...}, "sample": {"jpg": ...}, "video": {"variants": {"mp4": {"url": ...}}} }
                // Legacy schema: "file": {"url": ...}, "preview": {"url": ...}, "sample": {"url": ...}
                val filesObj = obj["files"] as? JsonObject
                val origObj = (filesObj?.get("original") as? JsonObject) ?: (obj["file"] as? JsonObject)
                val videoObj = filesObj?.get("video") as? JsonObject
                val mp4VariantUrl = ((videoObj?.get("variants") as? JsonObject)?.get("mp4") as? JsonObject)
                    ?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                val rawOriginalUrl = origObj?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                val fileUrl = mp4VariantUrl.ifBlank { rawOriginalUrl }
                if (fileUrl.isBlank()) return@mapNotNull null

                val previewObj = (filesObj?.get("preview") as? JsonObject) ?: (obj["preview"] as? JsonObject)
                val previewUrl = previewObj?.get("jpg")?.jsonPrimitive?.contentOrNull
                    ?: previewObj?.get("webp")?.jsonPrimitive?.contentOrNull
                    ?: previewObj?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()

                val sampleObj = (filesObj?.get("sample") as? JsonObject) ?: (obj["sample"] as? JsonObject)
                val sampleUrl = sampleObj?.get("jpg")?.jsonPrimitive?.contentOrNull
                    ?: sampleObj?.get("webp")?.jsonPrimitive?.contentOrNull
                    ?: sampleObj?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()

                val scoreEl = obj["score"]
                val scoreTotal = when (scoreEl) {
                    is JsonObject -> scoreEl["total"]?.jsonPrimitive?.intOrNull ?: 0
                    is JsonPrimitive -> scoreEl.intOrNull ?: 0
                    else -> 0
                }
                val parentId = (obj["relationships"] as? JsonObject)?.get("parent_id")?.jsonPrimitive?.longOrNull ?: 0L
                val firstSource = (obj["sources"] as? JsonArray)?.firstOrNull()?.jsonPrimitive?.contentOrNull.orEmpty()

                val allTags = mutableListOf<String>()
                val catMap = mutableMapOf<String, TagCategory>()
                val tagsEl = obj["tags"]
                if (tagsEl is JsonObject) {
                    fun readCat(key: String, cat: TagCategory) {
                        (tagsEl[key] as? JsonArray)?.forEach { t ->
                            val name = t.jsonPrimitive.contentOrNull.orEmpty()
                            if (name.isNotBlank()) {
                                allTags.add(name)
                                catMap[name] = cat
                            }
                        }
                    }
                    readCat("artist", TagCategory.ARTIST)
                    readCat("copyright", TagCategory.COPYRIGHT)
                    readCat("character", TagCategory.CHARACTER)
                    readCat("meta", TagCategory.META)
                    readCat("species", TagCategory.CHARACTER)
                    readCat("general", TagCategory.GENERAL)
                } else if (tagsEl is JsonArray) {
                    tagsEl.forEach { t ->
                        t.jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() }?.let { allTags.add(it) }
                    }
                }

                Post(
                    id = obj["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null,
                    previewUrl = previewUrl.ifBlank { sampleUrl }.ifBlank { fileUrl },
                    sampleUrl = sampleUrl.ifBlank { fileUrl },
                    fileUrl = fileUrl,
                    width = origObj?.get("width")?.jsonPrimitive?.intOrNull ?: 0,
                    height = origObj?.get("height")?.jsonPrimitive?.intOrNull ?: 0,
                    owner = "",
                    rating = obj["rating"]?.jsonPrimitive?.contentOrNull ?: "e",
                    score = scoreTotal,
                    tags = allTags.distinct(),
                    source = firstSource,
                    parentId = parentId,
                    booruSource = BooruSource.E621,
                    preloadedTagCategories = catMap
                )
            }
        }
    }

    private suspend fun fetchGelbooruPosts(
        tags: String,
        page: Int,
        limit: Int,
        userId: String,
        apiKey: String
    ): List<Post> = withContext(Dispatchers.IO) {
        val urlBuilder = "https://gelbooru.com/index.php".toHttpUrl().newBuilder()
            .addQueryParameter("page", "dapi")
            .addQueryParameter("s", "post")
            .addQueryParameter("q", "index")
            .addQueryParameter("json", "1")
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("pid", page.toString())
        if (tags.isNotBlank()) urlBuilder.addQueryParameter("tags", tags.trim())
        if (userId.isNotBlank() && apiKey.isNotBlank()) {
            urlBuilder.addQueryParameter("user_id", userId.trim())
            urlBuilder.addQueryParameter("api_key", apiKey.trim())
        }

        val req = Request.Builder().url(urlBuilder.build()).get().build()
        okHttpClient.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty().trim()
            if (!res.isSuccessful) {
                if (res.code == 401 || res.code == 403) {
                    throw IOException("Gelbooru requires a free API key (configure it in Settings).")
                }
                throw IOException("Gelbooru HTTP ${res.code}")
            }
            if (body.isBlank() || body == "[]") return@withContext emptyList()
            val element = json.parseToJsonElement(body)
            val arr = when (element) {
                is JsonArray -> element
                is JsonObject -> element["post"] as? JsonArray ?: return@withContext emptyList()
                else -> return@withContext emptyList()
            }
            val dtos = json.decodeFromJsonElement(
                kotlinx.serialization.builtins.ListSerializer(ApiPostDto.serializer()),
                arr
            )
            dtos.map { it.toDomain(BooruSource.GELBOORU) }.filter { it.fileUrl.isNotBlank() }
        }
    }

    private suspend fun fetchXbooruPosts(
        tags: String,
        page: Int,
        limit: Int
    ): List<Post> = withContext(Dispatchers.IO) {
        val urlBuilder = "https://xbooru.com/index.php".toHttpUrl().newBuilder()
            .addQueryParameter("page", "dapi")
            .addQueryParameter("s", "post")
            .addQueryParameter("q", "index")
            .addQueryParameter("json", "1")
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("pid", page.toString())
        if (tags.isNotBlank()) urlBuilder.addQueryParameter("tags", tags.trim())

        val req = Request.Builder().url(urlBuilder.build()).get().build()
        okHttpClient.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty().trim()
            if (!res.isSuccessful) throw IOException("Xbooru HTTP ${res.code}")
            if (body.isBlank() || body == "[]" || !body.startsWith("[")) return@withContext emptyList()
            val dtos = json.decodeFromString(
                kotlinx.serialization.builtins.ListSerializer(ApiPostDto.serializer()),
                body
            )
            dtos.map { it.toDomain(BooruSource.XBOORU) }.filter { it.fileUrl.isNotBlank() }
        }
    }

    suspend fun fetchAutocompleteForSource(
        source: BooruSource,
        query: String,
        userId: String = "",
        apiKey: String = ""
    ): List<TagSuggestion> = when (source) {
        BooruSource.DANBOORU -> fetchDanbooruAutocomplete(query)
        BooruSource.E621 -> fetchE621Autocomplete(query)
        else -> fetchAutocomplete(query, userId, apiKey)
    }

    private suspend fun fetchDanbooruAutocomplete(query: String): List<TagSuggestion> = withContext(Dispatchers.IO) {
        val cleaned = query.trim().removePrefix("-")
        if (cleaned.length < 2) return@withContext emptyList()
        runCatching {
            val url = "https://danbooru.donmai.us/autocomplete.json".toHttpUrl().newBuilder()
                .addQueryParameter("search[query]", cleaned)
                .addQueryParameter("search[type]", "tag_query")
                .addQueryParameter("limit", "15")
                .build()
            okHttpClient.newCall(Request.Builder().url(url).get().build()).execute().use { res ->
                val body = res.body?.string().orEmpty().trim()
                if (!res.isSuccessful || !body.startsWith("[")) return@use emptyList()
                json.parseToJsonElement(body).jsonArray.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val value = obj["value"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val count = obj["post_count"]?.jsonPrimitive?.intOrNull
                    TagSuggestion(value = value, label = value, count = count)
                }
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun fetchE621Autocomplete(query: String): List<TagSuggestion> = withContext(Dispatchers.IO) {
        val cleaned = query.trim().removePrefix("-")
        if (cleaned.length < 2) return@withContext emptyList()
        runCatching {
            val url = "https://e621.net/tags/autocomplete.json".toHttpUrl().newBuilder()
                .addQueryParameter("search[name_matches]", cleaned)
                .build()
            okHttpClient.newCall(Request.Builder().url(url).get().build()).execute().use { res ->
                val body = res.body?.string().orEmpty().trim()
                if (!res.isSuccessful || !body.startsWith("[")) return@use emptyList()
                json.parseToJsonElement(body).jsonArray.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val count = obj["post_count"]?.jsonPrimitive?.intOrNull
                    TagSuggestion(value = name, label = name, count = count)
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchAutocomplete(
        query: String,
        userId: String = "",
        apiKey: String = ""
    ): List<TagSuggestion> = withContext(Dispatchers.IO) {
        val cleaned = query.trim().removePrefix("-")
        if (cleaned.length < 2) return@withContext emptyList()

        val endpoints = listOf(
            "https://ac.rule34.xxx/autocomplete.php".toHttpUrl().newBuilder()
                .addQueryParameter("q", cleaned)
                .build(),
            "https://api.rule34.xxx/autocomplete.php".toHttpUrl().newBuilder()
                .addQueryParameter("q", cleaned)
                .build()
        )

        for (url in endpoints) {
            try {
                val req = Request.Builder().url(url).get().build()
                okHttpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val body = res.body?.string().orEmpty().trim()
                    if (body.startsWith("[")) {
                        val arr = json.parseToJsonElement(body).jsonArray
                        val parsed = arr.mapNotNull { item ->
                            val obj = item as? JsonObject ?: return@mapNotNull null
                            val value = obj["value"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                            val label = obj["label"]?.jsonPrimitive?.contentOrNull ?: value
                            val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: ""
                            val countMatch = Regex("\\((\\d+)\\)\\s*$").find(label)
                            val count = countMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
                            TagSuggestion(
                                value = value,
                                label = label,
                                count = count,
                                type = type
                            )
                        }
                        if (parsed.isNotEmpty()) return@withContext parsed
                    }
                }
            } catch (_: Exception) {
            }
        }

        if (userId.isNotBlank() && apiKey.isNotBlank()) {
            try {
                val tagUrl = "https://api.rule34.xxx/index.php".toHttpUrl().newBuilder()
                    .addQueryParameter("page", "dapi")
                    .addQueryParameter("s", "tag")
                    .addQueryParameter("q", "index")
                    .addQueryParameter("json", "1")
                    .addQueryParameter("limit", "20")
                    .addQueryParameter("name_pattern", "${cleaned}%")
                    .addQueryParameter("user_id", userId.trim())
                    .addQueryParameter("api_key", apiKey.trim())
                    .build()
                val req = Request.Builder().url(tagUrl).get().build()
                okHttpClient.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty().trim()
                    if (res.isSuccessful && body.startsWith("[")) {
                        val arr = json.parseToJsonElement(body).jsonArray
                        return@withContext arr.mapNotNull { item ->
                            val obj = item as? JsonObject ?: return@mapNotNull null
                            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                            val count = obj["count"]?.jsonPrimitive?.intOrNull
                            TagSuggestion(
                                value = name,
                                label = if (count != null) "$name ($count)" else name,
                                count = count
                            )
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        emptyList()
    }

    suspend fun fetchComments(
        postId: Long,
        userId: String = "",
        apiKey: String = ""
    ): List<PostComment> = withContext(Dispatchers.IO) {
        val urlBuilder = "https://api.rule34.xxx/index.php".toHttpUrl().newBuilder()
            .addQueryParameter("page", "dapi")
            .addQueryParameter("s", "comment")
            .addQueryParameter("q", "index")
            .addQueryParameter("post_id", postId.toString())

        if (userId.isNotBlank() && apiKey.isNotBlank()) {
            urlBuilder.addQueryParameter("user_id", userId.trim())
            urlBuilder.addQueryParameter("api_key", apiKey.trim())
        }

        val req = Request.Builder().url(urlBuilder.build()).get().build()
        okHttpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@withContext emptyList()
            val body = res.body?.string().orEmpty().trim()
            if (body.isBlank()) return@withContext emptyList()

            if (body.startsWith("[")) return@withContext parseJsonComments(body)
            if (body.startsWith("<")) return@withContext parseXmlComments(body)
            emptyList()
        }
    }

    private fun parseJsonComments(body: String): List<PostComment> {
        return try {
            val arr: JsonArray = json.parseToJsonElement(body).jsonArray
            arr.mapNotNull { el ->
                val obj = el.jsonObject
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                val postId = obj["post_id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
                val creator = obj["creator"]?.jsonPrimitive?.contentOrNull ?: "Anonymous"
                val createdAt = obj["created_at"]?.jsonPrimitive?.contentOrNull ?: ""
                val text = obj["body"]?.jsonPrimitive?.contentOrNull ?: ""
                if (text.isBlank()) null else PostComment(id, postId, creator, createdAt, text)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseXmlComments(xml: String): List<PostComment> {
        val list = mutableListOf<PostComment>()
        try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xml))
            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG && parser.name == "comment") {
                    val id = parser.getAttributeValue(null, "id")?.toLongOrNull() ?: 0L
                    val postId = parser.getAttributeValue(null, "post_id")?.toLongOrNull() ?: 0L
                    val creator = parser.getAttributeValue(null, "creator").orEmpty().ifBlank { "Anonymous" }
                    val createdAt = parser.getAttributeValue(null, "created_at").orEmpty()
                    val text = parser.getAttributeValue(null, "body").orEmpty()
                    if (text.isNotBlank()) {
                        list.add(PostComment(id, postId, creator, createdAt, text))
                    }
                }
                eventType = parser.next()
            }
        } catch (_: Exception) {
        }
        return list
    }

    suspend fun testConnection(userId: String, apiKey: String): Result<Int> {
        return try {
            val posts = fetchPosts(tags = "", page = 0, limit = 5, userId = userId, apiKey = apiKey)
            Result.success(posts.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchTagCategories(
        tags: List<String>,
        userId: String = "",
        apiKey: String = ""
    ): Map<String, TagCategory> = withContext(Dispatchers.IO) {
        if (tags.isEmpty()) return@withContext emptyMap()
        val result = mutableMapOf<String, TagCategory>()
        tags.distinct().chunked(35).forEach { chunk ->
            try {
                val urlBuilder = "https://api.rule34.xxx/index.php".toHttpUrl().newBuilder()
                    .addQueryParameter("page", "dapi")
                    .addQueryParameter("s", "tag")
                    .addQueryParameter("q", "index")
                    .addQueryParameter("names", chunk.joinToString(" "))

                if (userId.isNotBlank() && apiKey.isNotBlank()) {
                    urlBuilder.addQueryParameter("user_id", userId.trim())
                    urlBuilder.addQueryParameter("api_key", apiKey.trim())
                }

                val req = Request.Builder().url(urlBuilder.build()).get().build()
                okHttpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val body = res.body?.string().orEmpty().trim()
                    if (body.startsWith("<")) {
                        val parser = Xml.newPullParser()
                        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                        parser.setInput(StringReader(body))
                        var eventType = parser.eventType
                        while (eventType != XmlPullParser.END_DOCUMENT) {
                            if (eventType == XmlPullParser.START_TAG && parser.name == "tag") {
                                val name = parser.getAttributeValue(null, "name")
                                val typeCode = parser.getAttributeValue(null, "type")?.toIntOrNull()
                                if (!name.isNullOrBlank() && typeCode != null) {
                                    result[name] = TagCategory.fromCode(typeCode)
                                }
                            }
                            eventType = parser.next()
                        }
                    } else if (body.startsWith("[")) {
                        val arr = json.parseToJsonElement(body).jsonArray
                        arr.forEach { el ->
                            val obj = el as? JsonObject ?: return@forEach
                            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                            val typeCode = obj["type"]?.jsonPrimitive?.intOrNull ?: 0
                            result[name] = TagCategory.fromCode(typeCode)
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        result
    }
}
