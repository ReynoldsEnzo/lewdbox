package com.r34browser.app.data.api

import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.MediaFilter
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.model.SortMode
import com.r34browser.app.data.model.TagCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Native JSON API client for Kemono (Patreon/Fanbox/Gumroad/SubscribeStar) and Coomer (OnlyFans/Fansly).
 * Automatically falls back across active mirrors if one domain is unreachable.
 */
class KemonoApiClient(
    private val okHttpClient: OkHttpClient
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val mediaExtensions = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "mp4", "webm", "mov"
    )

    suspend fun fetchPosts(
        source: BooruSource,
        query: String,
        sortMode: SortMode,
        mediaFilter: MediaFilter,
        page: Int // 0-indexed (API offset step = 50)
    ): List<Post> = withContext(Dispatchers.IO) {
        val hosts = if (source == BooruSource.COOMER) {
            listOf("https://coomer.st", "https://coomer.su")
        } else {
            listOf("https://kemono.cr", "https://kemono.su")
        }

        val offset = (page.coerceAtLeast(0)) * 50
        var lastError: Exception? = null

        for (host in hosts) {
            try {
                val urlBuilder = "$host/api/v1/posts".toHttpUrl().newBuilder()
                    .addQueryParameter("o", offset.toString())
                val cleanQuery = query.trim()
                if (cleanQuery.isNotBlank()) {
                    urlBuilder.addQueryParameter("q", cleanQuery)
                }

                val req = Request.Builder()
                    .url(urlBuilder.build())
                    .header("Accept", "application/json, text/css")
                    .header("Referer", "$host/")
                    .get()
                    .build()

                okHttpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) {
                        throw IOException("${source.label} HTTP ${res.code}")
                    }
                    val body = res.body?.string().orEmpty().trim()
                    if (body.isBlank()) return@withContext emptyList()

                    val root = json.parseToJsonElement(body)
                    val postsArray: JsonArray = when (root) {
                        is JsonArray -> root
                        is JsonObject -> (root["posts"] as? JsonArray) ?: JsonArray(emptyList())
                        else -> JsonArray(emptyList())
                    }

                    val parsed = postsArray.mapNotNull { el ->
                        val obj = el as? JsonObject ?: return@mapNotNull null
                        parsePost(obj, host, source)
                    }.filter { post ->
                        when (mediaFilter) {
                            MediaFilter.ALL -> true
                            MediaFilter.VIDEOS -> post.mediaType == com.r34browser.app.data.model.MediaType.VIDEO
                            MediaFilter.IMAGES -> post.mediaType == com.r34browser.app.data.model.MediaType.IMAGE
                            MediaFilter.ANIMATED -> post.mediaType == com.r34browser.app.data.model.MediaType.GIF ||
                                post.mediaType == com.r34browser.app.data.model.MediaType.VIDEO
                        }
                    }

                    return@withContext if (sortMode == SortMode.RANDOM) parsed.shuffled() else parsed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }

        throw lastError ?: IOException("Unable to load ${source.label}")
    }

    private fun parsePost(obj: JsonObject, host: String, source: BooruSource): Post? {
        val rawId = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val user = obj["user"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val service = obj["service"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()

        val mediaPaths = mutableListOf<String>()
        val fileObj = obj["file"] as? JsonObject
        fileObj?.get("path")?.jsonPrimitive?.contentOrNull?.let { path ->
            if (isSupportedMedia(path)) mediaPaths.add(path)
        }
        (obj["attachments"] as? JsonArray)?.forEach { attEl ->
            val attObj = attEl as? JsonObject ?: return@forEach
            attObj["path"]?.jsonPrimitive?.contentOrNull?.let { path ->
                if (isSupportedMedia(path) && !mediaPaths.contains(path)) {
                    mediaPaths.add(path)
                }
            }
        }

        if (mediaPaths.isEmpty()) return null

        val fullUrls = mediaPaths.map { path ->
            if (path.startsWith("http")) path else "$host/data$path"
        }
        val primaryPath = mediaPaths.first()
        val primaryUrl = fullUrls.first()
        val isVideo = primaryPath.substringAfterLast('.', "").lowercase() in setOf("mp4", "webm", "mov")

        val imgHost = host.replace("https://", "https://img.")
        val firstImagePath = mediaPaths.firstOrNull {
            it.substringAfterLast('.', "").lowercase() in setOf("jpg", "jpeg", "png", "webp", "gif")
        }
        val previewUrl = when {
            firstImagePath != null -> "$imgHost/thumbnail/data$firstImagePath"
            !isVideo -> "$imgHost/thumbnail/data$primaryPath"
            else -> primaryUrl
        }

        val galleryUrls = if (fullUrls.size > 1) {
            fullUrls.filter { url ->
                url.substringBefore('?').substringAfterLast('.', "").lowercase() !in setOf("mp4", "webm", "mov")
            }.ifEmpty { fullUrls }
        } else {
            emptyList()
        }

        val tagsList = mutableListOf<String>()
        val tagCategories = mutableMapOf<String, TagCategory>()
        if (service.isNotBlank()) {
            val svcTag = service.lowercase()
            tagsList.add(svcTag)
            tagCategories[svcTag] = TagCategory.META
        }
        if (user.isNotBlank()) {
            tagsList.add(user)
            tagCategories[user] = TagCategory.ARTIST
        }
        if (galleryUrls.size > 1) {
            tagsList.add("gallery_${galleryUrls.size}p")
            tagCategories["gallery_${galleryUrls.size}p"] = TagCategory.META
        }
        if (isVideo) {
            tagsList.add("video")
            tagsList.add("sound")
        }
        title.split(Regex("[^A-Za-z0-9_]+"))
            .map { it.lowercase() }
            .filter { it.length in 3..24 }
            .distinct()
            .take(8)
            .forEach { t ->
                if (!tagsList.contains(t)) tagsList.add(t)
            }

        // 60-bit deterministic synthetic ID in Kemono (3L shl 60) / Coomer (4L shl 60) namespace
        val keySeed = "${source.name}_${service}_${user}_$rawId"
        val h1 = keySeed.hashCode().toLong() and 0xFFFFFFFFL
        val h2 = keySeed.reversed().hashCode().toLong() and 0xFFFFFFFL
        val ns = if (source == BooruSource.COOMER) (4L shl 60) else (3L shl 60)
        val syntheticId = ns or (h1 shl 28) or h2

        val postUrl = if (service.isNotBlank() && user.isNotBlank() && rawId.isNotBlank()) {
            "$host/$service/user/$user/post/$rawId"
        } else {
            "$host/"
        }

        return Post(
            id = syntheticId,
            previewUrl = previewUrl,
            sampleUrl = if (isVideo) primaryUrl else previewUrl,
            fileUrl = primaryUrl,
            width = 0,
            height = 0,
            owner = if (service.isNotBlank()) "$service/$user" else user.ifBlank { source.label },
            rating = "explicit",
            score = galleryUrls.size.coerceAtLeast(1),
            tags = tagsList.distinct(),
            source = postUrl,
            booruSource = source,
            preloadedTagCategories = tagCategories,
            galleryUrls = galleryUrls
        )
    }

    private fun isSupportedMedia(path: String): Boolean {
        val ext = path.substringBefore('?').substringAfterLast('.', "").lowercase()
        return ext in mediaExtensions
    }
}
