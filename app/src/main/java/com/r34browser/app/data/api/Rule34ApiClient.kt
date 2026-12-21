package com.r34browser.app.data.api

import android.util.Xml
import com.r34browser.app.data.model.ApiPostDto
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
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.io.StringReader
import java.util.concurrent.TimeUnit

class MissingAuthException(message: String) : IOException(message)

object NetworkConfig {
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; SM-S928B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    const val REFERER = "https://rule34.xxx/"

    fun createOkHttpClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", USER_AGENT)
                    .header("Referer", REFERER)
                    .header("Accept", "application/json, text/plain, */*")
                    .build()
                chain.proceed(req)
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
                body.contains("api_key", ignoreCase = true) && !body.startsWith("[")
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
            dtos.map { it.toDomain() }.filter { it.fileUrl.isNotBlank() }
        }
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
                // Try fallback
            }
        }

        // Fallback via dapi tag search if user configured API key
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

            if (body.startsWith("[")) {
                return@withContext parseJsonComments(body)
            }
            if (body.startsWith("<")) {
                return@withContext parseXmlComments(body)
            }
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
        // Query in chunks of 35 tags so URL stays compact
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
