package com.r34browser.app.data.api

import android.util.Xml
import android.webkit.CookieManager
import com.r34browser.app.data.model.ApiPostDto
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.model.PostComment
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
    const val E621_USER_AGENT = "R34Browser/2.1 (Android; Personal Client)"
    const val REDDIT_USER_AGENT = "android:com.r34browser.app:v2.1.0 (by /u/r34browser)"
    const val REFERER = "https://rule34.xxx/"

    private fun refererForHost(host: String): String = when {
        host.contains("redgifs.com") -> "https://www.redgifs.com/"
        host.contains("reddit.com") || host.contains("redd.it") -> "https://www.reddit.com/"
        host.contains("donmai.us") || host.contains("danbooru") -> "https://danbooru.donmai.us/"
        host.contains("e621.net") -> "https://e621.net/"
        host.contains("gelbooru.com") -> "https://gelbooru.com/"
        host.contains("realbooru.com") -> "https://realbooru.com/"
        host.contains("nhentai.net") -> "https://nhentai.net/"
        host.contains("hentaifox.com") -> "https://hentaifox.com/"
        host.contains("e-hentai.org") || host.contains("hath.network") -> "https://e-hentai.org/"
        else -> REFERER
    }

    fun createOkHttpClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .addInterceptor { chain ->
                val original = chain.request()
                val host = original.url.host.lowercase()
                val ua = when {
                    original.header("User-Agent") != null -> original.header("User-Agent")!!
                    host.contains("e621.net") -> E621_USER_AGENT
                    host.contains("reddit.com") -> REDDIT_USER_AGENT
                    else -> USER_AGENT
                }
                val builder = original.newBuilder()
                    .header("User-Agent", ua)
                    .header("Referer", refererForHost(host))
                    .header("Accept", "application/json, text/html, text/plain, */*")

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
        BooruSource.E621 -> fetchE621Posts(tags, page, limit)
        BooruSource.GELBOORU -> fetchGelbooruPosts(tags, page, limit, gelbooruUserId, gelbooruApiKey)
        BooruSource.REALBOORU -> fetchRealbooruPosts(tags, page, limit)
        BooruSource.REDGIFS, BooruSource.REDDIT -> emptyList()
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
                    throw MissingAuthException("Authentification API Rule34 requise (clé gratuite).")
                }
                throw IOException("Erreur serveur HTTP ${response.code}")
            }

            if (body.isBlank() || body == "[]") {
                return@withContext emptyList()
            }

            if (body.contains("Missing authentication", ignoreCase = true) ||
                (body.contains("api_key", ignoreCase = true) && !body.startsWith("["))
            ) {
                throw MissingAuthException(
                    "L'API Rule34 demande ton User ID et ta clé API (gratuits sur rule34.xxx)."
                )
            }

            val element: JsonElement = try {
                json.parseToJsonElement(body)
            } catch (e: Exception) {
                if (body.startsWith("<")) {
                    throw IOException("Réponse inattendue du serveur (HTML/XML). Vérifie ta connexion ou ta clé API.")
                }
                throw IOException("Impossible de lire la réponse API : ${e.message}")
            }

            if (element is JsonPrimitive) {
                val msg = element.contentOrNull.orEmpty()
                if (msg.contains("auth", ignoreCase = true) || msg.contains("key", ignoreCase = true)) {
                    throw MissingAuthException(msg)
                }
                throw IOException(msg.ifBlank { "Réponse API invalide" })
            }

            if (element is JsonObject) {
                val msg = element["message"]?.jsonPrimitive?.contentOrNull
                    ?: element["error"]?.jsonPrimitive?.contentOrNull
                    ?: "Réponse API inattendue"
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

    private suspend fun fetchDanbooruPosts(
        tags: String,
        page: Int,
        limit: Int
    ): List<Post> = withContext(Dispatchers.IO) {
        // Danbooru anonymous API supports max 2 tags per search; translate sort modifiers nicely
        val tokens = tags.trim().split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .map { token ->
                when (token.lowercase()) {
                    "sort:score:desc" -> "order:score"
                    "sort:updated:desc" -> "order:change"
                    "sort:random" -> "order:random"
                    else -> token
                }
            }
            .take(2)

        val urlBuilder = "https://danbooru.donmai.us/posts.json".toHttpUrl().newBuilder()
            .addQueryParameter("page", (page + 1).toString())
            .addQueryParameter("limit", limit.coerceAtMost(100).toString())
        if (tokens.isNotEmpty()) {
            urlBuilder.addQueryParameter("tags", tokens.joinToString(" "))
        }

        val req = Request.Builder().url(urlBuilder.build()).get().build()
        okHttpClient.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty().trim()
            if (!res.isSuccessful) {
                throw IOException("Danbooru HTTP ${res.code}")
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

        val req = Request.Builder().url(urlBuilder.build()).get().build()
        okHttpClient.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty().trim()
            if (!res.isSuccessful) throw IOException("e621 HTTP ${res.code}")
            if (!body.startsWith("{")) return@withContext emptyList()
            val root = json.parseToJsonElement(body).jsonObject
            val postsArr = root["posts"]?.jsonArray ?: return@withContext emptyList()

            postsArr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val fileObj = obj["file"] as? JsonObject ?: return@mapNotNull null
                val fileUrl = fileObj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (fileUrl.isBlank()) return@mapNotNull null
                val previewUrl = (obj["preview"] as? JsonObject)?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                val sampleUrl = (obj["sample"] as? JsonObject)?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                val scoreTotal = (obj["score"] as? JsonObject)?.get("total")?.jsonPrimitive?.intOrNull ?: 0
                val parentId = (obj["relationships"] as? JsonObject)?.get("parent_id")?.jsonPrimitive?.longOrNull ?: 0L
                val firstSource = (obj["sources"] as? JsonArray)?.firstOrNull()?.jsonPrimitive?.contentOrNull.orEmpty()

                val allTags = mutableListOf<String>()
                val catMap = mutableMapOf<String, TagCategory>()
                val tagsObj = obj["tags"] as? JsonObject
                fun readCat(key: String, cat: TagCategory) {
                    (tagsObj?.get(key) as? JsonArray)?.forEach { t ->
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

                Post(
                    id = obj["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null,
                    previewUrl = previewUrl.ifBlank { sampleUrl }.ifBlank { fileUrl },
                    sampleUrl = sampleUrl.ifBlank { fileUrl },
                    fileUrl = fileUrl,
                    width = fileObj["width"]?.jsonPrimitive?.intOrNull ?: 0,
                    height = fileObj["height"]?.jsonPrimitive?.intOrNull ?: 0,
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
                    throw IOException("Gelbooru demande une clé API gratuite (à configurer dans Réglages).")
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

    private suspend fun fetchRealbooruPosts(
        tags: String,
        page: Int,
        limit: Int
    ): List<Post> = withContext(Dispatchers.IO) {
        val urlBuilder = "https://realbooru.com/index.php".toHttpUrl().newBuilder()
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
            if (!res.isSuccessful) throw IOException("Realbooru HTTP ${res.code}")
            if (body.isBlank() || body == "[]") return@withContext emptyList()
            val element = json.parseToJsonElement(body)
            val arr = element as? JsonArray ?: return@withContext emptyList()
            arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                val directory = obj["directory"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val image = obj["image"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val hash = obj["hash"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val rawFile = obj["file_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val fileUrl = rawFile.ifBlank {
                    if (directory.isNotBlank() && image.isNotBlank()) {
                        "https://realbooru.com/images/$directory/$image"
                    } else ""
                }
                if (fileUrl.isBlank()) return@mapNotNull null
                val previewUrl = obj["preview_url"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank {
                    if (directory.isNotBlank() && hash.isNotBlank()) {
                        "https://realbooru.com/thumbnails/$directory/thumbnail_$hash.jpg"
                    } else fileUrl
                }
                val sampleUrl = obj["sample_url"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { fileUrl }
                Post(
                    id = id,
                    previewUrl = previewUrl,
                    sampleUrl = sampleUrl,
                    fileUrl = fileUrl,
                    width = obj["width"]?.jsonPrimitive?.intOrNull ?: 0,
                    height = obj["height"]?.jsonPrimitive?.intOrNull ?: 0,
                    owner = obj["owner"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    rating = obj["rating"]?.jsonPrimitive?.contentOrNull ?: "explicit",
                    score = obj["score"]?.jsonPrimitive?.intOrNull ?: 0,
                    tags = obj["tags"]?.jsonPrimitive?.contentOrNull.orEmpty().split(Regex("\\s+")).filter { it.isNotBlank() },
                    source = obj["source"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    parentId = obj["parent_id"]?.jsonPrimitive?.longOrNull ?: 0L,
                    booruSource = BooruSource.REALBOORU
                )
            }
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
                val creator = obj["creator"]?.jsonPrimitive?.contentOrNull ?: "Anonyme"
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
                    val creator = parser.getAttributeValue(null, "creator").orEmpty().ifBlank { "Anonyme" }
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
