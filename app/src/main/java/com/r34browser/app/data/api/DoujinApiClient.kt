package com.r34browser.app.data.api

import android.text.Html
import com.r34browser.app.data.model.DoujinDetail
import com.r34browser.app.data.model.DoujinLanguage
import com.r34browser.app.data.model.DoujinSort
import com.r34browser.app.data.model.DoujinSource
import com.r34browser.app.data.model.DoujinSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

class DoujinApiClient(
    private val okHttpClient: OkHttpClient
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val ehPageImageCache = ConcurrentHashMap<String, String>()

    suspend fun fetchGalleries(
        source: DoujinSource,
        query: String,
        language: DoujinLanguage,
        sort: DoujinSort = DoujinSort.POPULAR,
        page: Int // 0-indexed
    ): List<DoujinSummary> = when (source) {
        DoujinSource.NHENTAI -> fetchNhentaiGalleries(query, language, sort, page)
        DoujinSource.HENTAIFOX -> fetchHentaiFoxGalleries(query, language, sort, page)
        DoujinSource.IMHENTAI -> fetchImHentaiGalleries(query, language, sort, page)
        DoujinSource.EHENTAI -> fetchEHentaiGalleries(query, language, sort, page)
    }

    suspend fun fetchDetail(summary: DoujinSummary): DoujinDetail = when (summary.source) {
        DoujinSource.NHENTAI -> fetchNhentaiDetail(summary)
        DoujinSource.HENTAIFOX -> fetchHentaiFoxDetail(summary)
        DoujinSource.IMHENTAI -> fetchImHentaiDetail(summary)
        DoujinSource.EHENTAI -> fetchEHentaiDetail(summary)
    }

    // ==================== NHENTAI ====================

    private fun nhentaiExt(typeCode: String?): String = when (typeCode?.lowercase()) {
        "p" -> "png"
        "g" -> "gif"
        "w" -> "webp"
        else -> "jpg"
    }

    private fun checkCloudflare(code: Int, body: String, targetUrl: String) {
        if (code == 403 || code == 503 ||
            body.contains("Just a moment", ignoreCase = true) ||
            body.contains("cf-browser-verification", ignoreCase = true) ||
            body.contains("challenges.cloudflare.com", ignoreCase = true)
        ) {
            throw CloudflareChallengeException(
                targetUrl = targetUrl,
                message = "Cloudflare verification required by the site. Tap below to verify in the built-in browser."
            )
        }
    }

    private suspend fun fetchNhentaiGalleries(
        query: String,
        language: DoujinLanguage,
        sort: DoujinSort,
        page: Int
    ): List<DoujinSummary> = withContext(Dispatchers.IO) {
        val cleaned = query.trim().removePrefix("#")
        // Direct magic 5-7 digit code lookup!
        if (page == 0 && cleaned.matches(Regex("^\\d{4,7}$"))) {
            val detail = fetchNhentaiDetail(
                DoujinSummary(id = cleaned, source = DoujinSource.NHENTAI, title = "#$cleaned", coverUrl = "")
            )
            return@withContext listOf(detail.summary)
        }

        val combinedQuery = buildList {
            if (cleaned.isNotBlank()) add(cleaned)
            language.nhentaiTag?.let { add(it) }
        }.joinToString(" ")

        val nhentaiSortParam = when (sort) {
            DoujinSort.LATEST -> null
            DoujinSort.POPULAR -> "popular"
            DoujinSort.POPULAR_WEEK -> "popular-week"
            DoujinSort.POPULAR_TODAY -> "popular-today"
        }

        val url = if (combinedQuery.isBlank() && nhentaiSortParam == null) {
            "https://nhentai.net/api/galleries/all".toHttpUrl().newBuilder()
                .addQueryParameter("page", (page + 1).toString())
                .build()
        } else {
            val b = "https://nhentai.net/api/galleries/search".toHttpUrl().newBuilder()
                .addQueryParameter("query", combinedQuery.ifBlank { "*" })
                .addQueryParameter("page", (page + 1).toString())
            if (nhentaiSortParam != null) {
                b.addQueryParameter("sort", nhentaiSortParam)
            }
            b.build()
        }

        val req = Request.Builder().url(url).get().build()
        okHttpClient.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty().trim()
            checkCloudflare(res.code, body, "https://nhentai.net/")
            if (!res.isSuccessful) throw IOException("nhentai HTTP ${res.code}")
            if (!body.startsWith("{")) return@withContext emptyList()
            val root = json.parseToJsonElement(body).jsonObject
            val arr = root["result"] as? JsonArray ?: return@withContext emptyList()
            arr.mapNotNull { parseNhentaiSummary(it as? JsonObject ?: return@mapNotNull null) }
        }
    }

    private fun parseNhentaiSummary(obj: JsonObject): DoujinSummary? {
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val mediaId = obj["media_id"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val titleObj = obj["title"] as? JsonObject
        val title = titleObj?.get("pretty")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?: titleObj?.get("english")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?: titleObj?.get("japanese")?.jsonPrimitive?.contentOrNull
            ?: "Gallery #$id"

        val imagesObj = obj["images"] as? JsonObject
        val coverExt = nhentaiExt((imagesObj?.get("cover") as? JsonObject)?.get("t")?.jsonPrimitive?.contentOrNull)
        val coverUrl = if (mediaId.isNotBlank()) {
            "https://t3.nhentai.net/galleries/$mediaId/cover.$coverExt"
        } else ""

        val numPages = obj["num_pages"]?.jsonPrimitive?.intOrNull
            ?: (imagesObj?.get("pages") as? JsonArray)?.size ?: 0

        val tagsList = mutableListOf<String>()
        var lang = ""
        (obj["tags"] as? JsonArray)?.forEach { tEl ->
            val tObj = tEl as? JsonObject ?: return@forEach
            val type = tObj["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val name = tObj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (type == "language" && name != "translated") {
                lang = name
            } else if (name.isNotBlank()) {
                tagsList.add(name)
            }
        }

        return DoujinSummary(
            id = id,
            source = DoujinSource.NHENTAI,
            title = decodeHtml(title),
            coverUrl = coverUrl,
            pageCount = numPages,
            language = lang,
            tags = tagsList.take(15)
        )
    }

    private suspend fun fetchNhentaiDetail(summary: DoujinSummary): DoujinDetail = withContext(Dispatchers.IO) {
        val url = "https://nhentai.net/api/gallery/${summary.id}"
        val req = Request.Builder().url(url).get().build()
        okHttpClient.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty().trim()
            checkCloudflare(res.code, body, summary.webUrl)
            if (!res.isSuccessful) throw IOException("nhentai HTTP ${res.code}")
            val obj = json.parseToJsonElement(body).jsonObject
            val parsedSummary = parseNhentaiSummary(obj) ?: summary
            val mediaId = obj["media_id"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val pagesArr = (obj["images"] as? JsonObject)?.get("pages") as? JsonArray ?: JsonArray(emptyList())

            val pages = pagesArr.mapIndexed { index, el ->
                val ext = nhentaiExt((el as? JsonObject)?.get("t")?.jsonPrimitive?.contentOrNull)
                "https://i3.nhentai.net/galleries/$mediaId/${index + 1}.$ext"
            }

            val artists = mutableListOf<String>()
            val parodies = mutableListOf<String>()
            val characters = mutableListOf<String>()
            val generalTags = mutableListOf<String>()
            (obj["tags"] as? JsonArray)?.forEach { tEl ->
                val tObj = tEl as? JsonObject ?: return@forEach
                val type = tObj["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val name = tObj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (name.isBlank()) return@forEach
                when (type) {
                    "artist" -> artists.add(name)
                    "parody" -> parodies.add(name)
                    "character" -> characters.add(name)
                    "tag" -> generalTags.add(name)
                }
            }

            DoujinDetail(
                summary = parsedSummary.copy(pageCount = pages.size),
                pages = pages,
                artists = artists,
                parodies = parodies,
                characters = characters,
                tags = generalTags
            )
        }
    }

    // ==================== HENTAIFOX ====================

    private suspend fun fetchHentaiFoxGalleries(
        query: String,
        language: DoujinLanguage,
        sort: DoujinSort,
        page: Int
    ): List<DoujinSummary> = withContext(Dispatchers.IO) {
        val cleaned = query.trim().removePrefix("#")
        if (page == 0 && cleaned.matches(Regex("^\\d{3,8}$"))) {
            val detail = fetchHentaiFoxDetail(
                DoujinSummary(id = cleaned, source = DoujinSource.HENTAIFOX, title = "#$cleaned", coverUrl = "")
            )
            return@withContext listOf(detail.summary)
        }

        val pageNum = page + 1
        val isPopular = sort != DoujinSort.LATEST
        val url = when {
            cleaned.isNotBlank() -> {
                val q = if (language.hentaifoxSlug != null && !cleaned.contains(language.hentaifoxSlug, ignoreCase = true)) {
                    "$cleaned ${language.hentaifoxSlug}"
                } else cleaned
                val b = "https://hentaifox.com/search/".toHttpUrl().newBuilder()
                    .addQueryParameter("q", q)
                    .addQueryParameter("page", pageNum.toString())
                if (isPopular) b.addQueryParameter("sort", "popular")
                b.build().toString()
            }
            language.hentaifoxSlug != null -> {
                if (isPopular) {
                    if (pageNum == 1) "https://hentaifox.com/language/${language.hentaifoxSlug}/popular/"
                    else "https://hentaifox.com/language/${language.hentaifoxSlug}/popular/pag/$pageNum/"
                } else {
                    if (pageNum == 1) "https://hentaifox.com/language/${language.hentaifoxSlug}/"
                    else "https://hentaifox.com/language/${language.hentaifoxSlug}/pag/$pageNum/"
                }
            }
            isPopular -> {
                if (pageNum == 1) "https://hentaifox.com/popular/"
                else "https://hentaifox.com/popular/pag/$pageNum/"
            }
            else -> {
                if (pageNum == 1) "https://hentaifox.com/"
                else "https://hentaifox.com/pag/$pageNum/"
            }
        }

        val req = Request.Builder().url(url).get().build()
        okHttpClient.newCall(req).execute().use { res ->
            val html = res.body?.string().orEmpty()
            checkCloudflare(res.code, html, url)
            if (!res.isSuccessful) throw IOException("HentaiFox HTTP ${res.code}")

            val results = mutableListOf<DoujinSummary>()
            val seenIds = mutableSetOf<String>()

            // Match each gallery thumb block
            val blockRegex = Regex(
                """<div class="thumb"[\s\S]*?<a href="/gallery/(\d+)/"[\s\S]*?(?:data-src|src)="(https?://[^"]+)"[\s\S]*?<h2 class="g_title"[^>]*>\s*<a[^>]*>([\s\S]*?)</a>""",
                RegexOption.IGNORE_CASE
            )
            blockRegex.findAll(html).forEach { m ->
                val id = m.groupValues[1]
                val cover = m.groupValues[2].trim()
                val rawTitle = m.groupValues[3].replace(Regex("<[^>]+>"), "").trim()
                if (seenIds.add(id)) {
                    results.add(
                        DoujinSummary(
                            id = id,
                            source = DoujinSource.HENTAIFOX,
                            title = decodeHtml(rawTitle),
                            coverUrl = cover,
                            language = language.hentaifoxSlug.orEmpty()
                        )
                    )
                }
            }
            results
        }
    }

    private suspend fun fetchHentaiFoxDetail(summary: DoujinSummary): DoujinDetail = withContext(Dispatchers.IO) {
        val url = "https://hentaifox.com/gallery/${summary.id}/"
        val req = Request.Builder().url(url).get().build()
        okHttpClient.newCall(req).execute().use { res ->
            val html = res.body?.string().orEmpty()
            checkCloudflare(res.code, html, url)
            if (!res.isSuccessful) throw IOException("HentaiFox HTTP ${res.code}")

            val titleMatch = Regex("""<h1[^>]*>([\s\S]*?)</h1>""", RegexOption.IGNORE_CASE).find(html)
            val title = titleMatch?.groupValues?.getOrNull(1)
                ?.replace(Regex("<[^>]+>"), "")?.trim()
                ?.takeIf { it.isNotBlank() } ?: summary.title

            val loadDir = Regex("""id="load_dir"[^>]*value="([^"]+)"""").find(html)?.groupValues?.getOrNull(1).orEmpty()
            val loadId = Regex("""id="load_id"[^>]*value="([^"]+)"""").find(html)?.groupValues?.getOrNull(1).orEmpty()
            val totalPages = Regex("""id="load_pages"[^>]*value="(\d+)"""").find(html)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

            val pages = mutableListOf<String>()
            val gThMatch = Regex("""g_th\s*=\s*\$\.parseJSON\('(\{[^']+\})'\)""").find(html)
            if (gThMatch != null && loadDir.isNotBlank() && loadId.isNotBlank()) {
                val gThObj = json.parseToJsonElement(gThMatch.groupValues[1]).jsonObject
                val sortedKeys = gThObj.keys.mapNotNull { it.toIntOrNull() }.sorted()
                sortedKeys.forEach { pageNum ->
                    val entry = gThObj[pageNum.toString()]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val code = entry.substringBefore(',')
                    val ext = when (code.lowercase()) {
                        "p" -> "png"
                        "g" -> "gif"
                        "w" -> "webp"
                        else -> "jpg"
                    }
                    pages.add("https://i.hentaifox.com/$loadDir/$loadId/$pageNum.$ext")
                }
            } else if (loadDir.isNotBlank() && loadId.isNotBlank() && totalPages > 0) {
                for (i in 1..totalPages) {
                    pages.add("https://i.hentaifox.com/$loadDir/$loadId/$i.jpg")
                }
            }

            fun extractLinks(pathSegment: String): List<String> {
                val r = Regex("""href="/$pathSegment/[^"]+"[^>]*>([^<]+)<span""", RegexOption.IGNORE_CASE)
                return r.findAll(html).map { decodeHtml(it.groupValues[1].trim()) }.filter { it.isNotBlank() }.distinct().toList()
            }

            val artists = extractLinks("artist")
            val parodies = extractLinks("parody")
            val characters = extractLinks("character")
            val tags = extractLinks("tag")
            val cover = summary.coverUrl.ifBlank {
                if (loadDir.isNotBlank() && loadId.isNotBlank()) "https://i.hentaifox.com/$loadDir/$loadId/thumb.jpg" else ""
            }

            DoujinDetail(
                summary = summary.copy(
                    title = decodeHtml(title),
                    coverUrl = cover,
                    pageCount = pages.size,
                    tags = tags.take(15)
                ),
                pages = pages,
                artists = artists,
                parodies = parodies,
                characters = characters,
                tags = tags
            )
        }
    }

    // ==================== IMHENTAI ====================

    private suspend fun fetchImHentaiGalleries(
        query: String,
        language: DoujinLanguage,
        sort: DoujinSort,
        page: Int
    ): List<DoujinSummary> = withContext(Dispatchers.IO) {
        val cleaned = query.trim().removePrefix("#")
        if (page == 0 && cleaned.matches(Regex("^\\d{3,8}$"))) {
            val detail = fetchImHentaiDetail(
                DoujinSummary(id = cleaned, source = DoujinSource.IMHENTAI, title = "#$cleaned", coverUrl = "")
            )
            return@withContext listOf(detail.summary)
        }

        val pageNum = page + 1
        val isPopular = sort != DoujinSort.LATEST
        val url = when {
            cleaned.isNotBlank() -> {
                val b = "https://imhentai.xxx/search/".toHttpUrl().newBuilder()
                    .addQueryParameter("key", cleaned)
                    .addQueryParameter("page", pageNum.toString())
                if (isPopular) b.addQueryParameter("pp", "1")
                when (language) {
                    DoujinLanguage.ENGLISH -> b.addQueryParameter("en", "1")
                    DoujinLanguage.FRENCH -> b.addQueryParameter("fr", "1")
                    DoujinLanguage.JAPANESE -> b.addQueryParameter("jp", "1")
                    DoujinLanguage.ALL -> Unit
                }
                b.build().toString()
            }
            language.hentaifoxSlug != null -> {
                val popParam = if (isPopular) "&pp=1" else ""
                "https://imhentai.xxx/language/${language.hentaifoxSlug}/?page=$pageNum$popParam"
            }
            isPopular -> {
                "https://imhentai.xxx/popular/?page=$pageNum"
            }
            else -> {
                if (pageNum == 1) "https://imhentai.xxx/" else "https://imhentai.xxx/?page=$pageNum"
            }
        }

        val req = Request.Builder().url(url).get().build()
        okHttpClient.newCall(req).execute().use { res ->
            val html = res.body?.string().orEmpty()
            checkCloudflare(res.code, html, url)
            if (!res.isSuccessful) throw IOException("IMHentai HTTP ${res.code}")

            val results = mutableListOf<DoujinSummary>()
            val seenIds = mutableSetOf<String>()

            val blockRegex = Regex(
                """<div class="thumb"[\s\S]*?<a href="/gallery/(\d+)/"[\s\S]*?(?:data-src|src)="(https?://[^"]+)"[\s\S]*?<h2 class="gallery_title"[^>]*>\s*<a[^>]*>([\s\S]*?)</a>""",
                RegexOption.IGNORE_CASE
            )
            blockRegex.findAll(html).forEach { m ->
                val id = m.groupValues[1]
                val cover = m.groupValues[2].trim()
                val rawTitle = m.groupValues[3].replace(Regex("<[^>]+>"), "").trim()
                if (seenIds.add(id)) {
                    results.add(
                        DoujinSummary(
                            id = id,
                            source = DoujinSource.IMHENTAI,
                            title = decodeHtml(rawTitle),
                            coverUrl = cover,
                            language = language.hentaifoxSlug.orEmpty()
                        )
                    )
                }
            }
            results
        }
    }

    private suspend fun fetchImHentaiDetail(summary: DoujinSummary): DoujinDetail = withContext(Dispatchers.IO) {
        val url = "https://imhentai.xxx/gallery/${summary.id}/"
        val req = Request.Builder().url(url).get().build()
        okHttpClient.newCall(req).execute().use { res ->
            val html = res.body?.string().orEmpty()
            checkCloudflare(res.code, html, url)
            if (!res.isSuccessful) throw IOException("IMHentai HTTP ${res.code}")

            val titleMatch = Regex("""<h1[^>]*>([\s\S]*?)</h1>""", RegexOption.IGNORE_CASE).find(html)
            val title = titleMatch?.groupValues?.getOrNull(1)
                ?.replace(Regex("<[^>]+>"), "")?.trim()
                ?.takeIf { it.isNotBlank() } ?: summary.title

            val loadDir = Regex("""id="load_dir"[^>]*value="([^"]+)"""").find(html)?.groupValues?.getOrNull(1).orEmpty()
            val loadId = Regex("""id="load_id"[^>]*value="([^"]+)"""").find(html)?.groupValues?.getOrNull(1).orEmpty()
            val loadServer = Regex("""id="load_server"[^>]*value="(\d+)"""").find(html)?.groupValues?.getOrNull(1) ?: "1"
            val totalPages = Regex("""id="load_pages"[^>]*value="(\d+)"""").find(html)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val imgBase = "https://m$loadServer.imhentai.xxx/$loadDir/$loadId"

            val pages = mutableListOf<String>()
            val gThMatch = Regex("""g_th\s*=\s*\$\.parseJSON\('(\{[^']+\})'\)""").find(html)
            if (gThMatch != null && loadDir.isNotBlank() && loadId.isNotBlank()) {
                val gThObj = json.parseToJsonElement(gThMatch.groupValues[1]).jsonObject
                val sortedKeys = gThObj.keys.mapNotNull { it.toIntOrNull() }.sorted()
                sortedKeys.forEach { pageNum ->
                    val entry = gThObj[pageNum.toString()]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val code = entry.substringBefore(',')
                    val ext = when (code.lowercase()) {
                        "p" -> "png"
                        "g" -> "gif"
                        "w" -> "webp"
                        else -> "jpg"
                    }
                    pages.add("$imgBase/$pageNum.$ext")
                }
            } else if (loadDir.isNotBlank() && loadId.isNotBlank() && totalPages > 0) {
                for (i in 1..totalPages) {
                    pages.add("$imgBase/$i.jpg")
                }
            }

            fun extractLinks(pathSegment: String): List<String> {
                val r = Regex("""href="/$pathSegment/[^"]+"[^>]*>([^<]+)<span""", RegexOption.IGNORE_CASE)
                return r.findAll(html).map { decodeHtml(it.groupValues[1].trim()) }.filter { it.isNotBlank() }.distinct().toList()
            }

            val artists = extractLinks("artist")
            val parodies = extractLinks("parody")
            val characters = extractLinks("character")
            val tags = extractLinks("tag")
            val cover = summary.coverUrl.ifBlank {
                if (loadDir.isNotBlank() && loadId.isNotBlank()) "$imgBase/cover.jpg" else ""
            }

            DoujinDetail(
                summary = summary.copy(
                    title = decodeHtml(title),
                    coverUrl = cover,
                    pageCount = pages.size,
                    tags = tags.take(15)
                ),
                pages = pages,
                artists = artists,
                parodies = parodies,
                characters = characters,
                tags = tags
            )
        }
    }

    // ==================== E-HENTAI ====================

    private suspend fun fetchEHentaiGalleries(
        query: String,
        language: DoujinLanguage,
        sort: DoujinSort,
        page: Int
    ): List<DoujinSummary> = withContext(Dispatchers.IO) {
        val effectiveQuery = buildList {
            if (query.trim().isNotBlank()) add(query.trim())
            language.ehentaiTag?.let { add(it) }
        }.joinToString(" ")

        val isPopular = sort != DoujinSort.LATEST
        val builtUrl = if (isPopular && effectiveQuery.isBlank() && page == 0) {
            "https://e-hentai.org/popular".toHttpUrl()
        } else {
            val urlBuilder = "https://e-hentai.org/".toHttpUrl().newBuilder()
            if (effectiveQuery.isNotBlank()) {
                urlBuilder.addQueryParameter("f_search", effectiveQuery)
            }
            if (isPopular) {
                // Filter to 4★+ top-rated galleries on E-Hentai
                urlBuilder.addQueryParameter("f_sr", "on")
                urlBuilder.addQueryParameter("f_srdd", "4")
            }
            if (page > 0) {
                urlBuilder.addQueryParameter("page", page.toString())
            }
            urlBuilder.build()
        }

        val req = Request.Builder().url(builtUrl).get().build()
        val pairs = mutableListOf<Pair<String, String>>()
        okHttpClient.newCall(req).execute().use { res ->
            val html = res.body?.string().orEmpty()
            checkCloudflare(res.code, html, "https://e-hentai.org/")
            if (!res.isSuccessful) throw IOException("E-Hentai HTTP ${res.code}")
            val linkRegex = Regex("""https://e-hentai\.org/g/(\d+)/([0-9a-f]+)/""")
            val seen = mutableSetOf<String>()
            linkRegex.findAll(html).forEach { m ->
                val gid = m.groupValues[1]
                val token = m.groupValues[2]
                if (seen.add(gid) && pairs.size < 25) {
                    pairs.add(gid to token)
                }
            }
        }

        if (pairs.isEmpty()) return@withContext emptyList()

        // Batch-fetch crisp metadata via official E-Hentai JSON API!
        val payload = buildJsonObject {
            put("method", "gdata")
            put("namespace", 1)
            put("gidlist", buildJsonArray {
                pairs.forEach { (gid, token) ->
                    add(buildJsonArray {
                        add(kotlinx.serialization.json.JsonPrimitive(gid.toLong()))
                        add(kotlinx.serialization.json.JsonPrimitive(token))
                    })
                }
            })
        }.toString()

        val apiReq = Request.Builder()
            .url("https://api.e-hentai.org/api.php")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()

        okHttpClient.newCall(apiReq).execute().use { res ->
            val body = res.body?.string().orEmpty().trim()
            if (!res.isSuccessful || !body.startsWith("{")) return@withContext emptyList()
            val gmetadata = json.parseToJsonElement(body).jsonObject["gmetadata"] as? JsonArray
                ?: return@withContext emptyList()
            gmetadata.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val gid = obj["gid"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val token = obj["token"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val title = decodeHtml(obj["title"]?.jsonPrimitive?.contentOrNull ?: "Gallery #$gid")
                val thumb = obj["thumb"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val filecount = obj["filecount"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
                val rawTags = (obj["tags"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                val lang = rawTags.firstOrNull { it.startsWith("language:") && !it.endsWith("translated") }
                    ?.substringAfter("language:").orEmpty()
                DoujinSummary(
                    id = gid,
                    source = DoujinSource.EHENTAI,
                    title = title,
                    coverUrl = thumb,
                    pageCount = filecount,
                    language = lang,
                    tags = rawTags.map { it.substringAfter(":") }.take(15),
                    token = token
                )
            }
        }
    }

    private suspend fun fetchEHentaiDetail(summary: DoujinSummary): DoujinDetail = withContext(Dispatchers.IO) {
        val pageLinks = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        val maxGalleryIndexPages = ((summary.pageCount.coerceAtLeast(1) - 1) / 40 + 1).coerceAtMost(8)

        for (p in 0 until maxGalleryIndexPages) {
            val url = "https://e-hentai.org/g/${summary.id}/${summary.token}/?p=$p"
            val req = Request.Builder().url(url).get().build()
            okHttpClient.newCall(req).execute().use { res ->
                val html = res.body?.string().orEmpty()
                if (!res.isSuccessful) return@use
                val viewerLinkRegex = Regex("""https://e-hentai\.org/s/[0-9a-f]+/${summary.id}-\d+""")
                var foundAny = false
                viewerLinkRegex.findAll(html).forEach { m ->
                    val link = m.value
                    if (seen.add(link)) {
                        pageLinks.add("ehpage:$link")
                        foundAny = true
                    }
                }
                if (!foundAny) return@withContext DoujinDetail(summary = summary, pages = pageLinks, tags = summary.tags)
            }
        }

        DoujinDetail(
            summary = summary.copy(pageCount = pageLinks.size.coerceAtLeast(summary.pageCount)),
            pages = pageLinks,
            tags = summary.tags
        )
    }

    suspend fun resolvePageImageUrl(rawPageRef: String): String = withContext(Dispatchers.IO) {
        if (!rawPageRef.startsWith("ehpage:")) return@withContext rawPageRef
        val pageUrl = rawPageRef.removePrefix("ehpage:")
        ehPageImageCache[pageUrl]?.let { return@withContext it }

        val req = Request.Builder().url(pageUrl).get().build()
        okHttpClient.newCall(req).execute().use { res ->
            val html = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw IOException("E-Hentai page HTTP ${res.code}")
            val imgMatch = Regex("""<img[^>]*id="img"[^>]*src="(https?://[^"]+)"""", RegexOption.IGNORE_CASE).find(html)
                ?: Regex("""src="(https?://[^"]+hath\.network/[^"]+)"""", RegexOption.IGNORE_CASE).find(html)
            val imgUrl = imgMatch?.groupValues?.getOrNull(1)?.let { decodeHtml(it) }
                ?: throw IOException("E-Hentai image not found")
            ehPageImageCache[pageUrl] = imgUrl
            imgUrl
        }
    }

    private fun decodeHtml(raw: String): String {
        return Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY).toString().trim()
    }
}
