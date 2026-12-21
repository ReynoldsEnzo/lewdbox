package com.r34browser.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class BooruSource(val label: String, val shortLabel: String, val baseUrl: String) {
    RULE34("Rule34.xxx", "R34", "https://rule34.xxx"),
    REDGIFS("RedGIFs", "RedGIFs", "https://www.redgifs.com"),
    REDDIT("Reddit", "Reddit", "https://www.reddit.com"),
    DANBOORU("Danbooru", "Danbooru", "https://danbooru.donmai.us"),
    YANDERE("Yande.re", "Yande.re", "https://yande.re"),
    E621("e621", "e621", "https://e621.net"),
    GELBOORU("Gelbooru", "Gelbooru", "https://gelbooru.com"),
    REALBOORU("Realbooru", "Real", "https://realbooru.com"),
    PAHEAL("R34 Paheal", "Paheal", "https://rule34.paheal.net");

    companion object {
        fun fromName(name: String?): BooruSource =
            entries.find { it.name.equals(name, ignoreCase = true) } ?: RULE34
    }
}

enum class DoujinSource(val label: String, val baseUrl: String) {
    NHENTAI("nhentai", "https://nhentai.net"),
    HENTAIFOX("HentaiFox", "https://hentaifox.com"),
    EHENTAI("E-Hentai", "https://e-hentai.org");

    companion object {
        fun fromName(name: String?): DoujinSource =
            entries.find { it.name.equals(name, ignoreCase = true) } ?: HENTAIFOX
    }
}

enum class DoujinLanguage(val label: String, val nhentaiTag: String?, val hentaifoxSlug: String?, val ehentaiTag: String?) {
    ALL("Toutes", null, null, null),
    FRENCH("Français", "language:french", "french", "language:french"),
    ENGLISH("English", "language:english", "english", "language:english"),
    JAPANESE("日本語", "language:japanese", "japanese", "language:japanese")
}

enum class ReadingMode(val label: String) {
    WEBTOON("Scroll vertical"),
    MANGA_RTL("Manga (D → G)"),
    CLASSIC_LTR("Pages (G → D)")
}

enum class MediaType {
    IMAGE,
    GIF,
    VIDEO
}

enum class TagCategory(val code: Int, val label: String, val sortOrder: Int) {
    ARTIST(1, "Artiste", 0),
    COPYRIGHT(3, "Série / Copyright", 1),
    CHARACTER(4, "Personnage", 2),
    META(5, "Meta", 3),
    GENERAL(0, "Général", 4);

    companion object {
        fun fromCode(code: Int): TagCategory = entries.find { it.code == code } ?: GENERAL
        fun fromName(name: String): TagCategory = when (name.lowercase()) {
            "artist", "1" -> ARTIST
            "copyright", "3" -> COPYRIGHT
            "character", "4" -> CHARACTER
            "meta", "metadata", "5" -> META
            else -> GENERAL
        }
    }
}

enum class SortMode(val label: String, val tagModifier: String?) {
    RECENT("Récents", null),
    TOP_SCORE("Meilleur score", "sort:score:desc"),
    MOST_UPDATED("Mis à jour", "sort:updated:desc"),
    RANDOM("Aléatoire", "sort:random")
}

enum class MediaFilter(val label: String, val tagModifier: String?) {
    ALL("Tout", null),
    IMAGES("Images", "-video -animated"),
    VIDEOS("Vidéos", "video"),
    ANIMATED("Animés / GIF", "animated")
}

enum class LayoutMode(val label: String) {
    GRID("Grille"),
    FEED("Feed vertical")
}

enum class AccentTheme(val label: String) {
    MINT("Menthe R34"),
    GALAXY_BLUE("Bleu Galaxy"),
    PURPLE("Violet"),
    ROSE("Rose"),
    ORANGE("Orange")
}

@Serializable
data class ApiPostDto(
    val id: Long = 0L,
    @SerialName("preview_url") val previewUrl: String = "",
    @SerialName("sample_url") val sampleUrl: String = "",
    @SerialName("file_url") val fileUrl: String = "",
    val width: Int = 0,
    val height: Int = 0,
    @SerialName("sample_width") val sampleWidth: Int = 0,
    @SerialName("sample_height") val sampleHeight: Int = 0,
    @SerialName("preview_width") val previewWidth: Int = 0,
    @SerialName("preview_height") val previewHeight: Int = 0,
    val owner: String = "",
    @SerialName("parent_id") val parentId: Long = 0L,
    val rating: String = "explicit",
    val score: Int = 0,
    val tags: String = "",
    val source: String = "",
    val status: String = "",
    @SerialName("comment_count") val commentCount: Int = 0,
    val change: Long = 0L
)

data class Post(
    val id: Long,
    val previewUrl: String,
    val sampleUrl: String,
    val fileUrl: String,
    val width: Int,
    val height: Int,
    val owner: String,
    val rating: String,
    val score: Int,
    val tags: List<String>,
    val source: String,
    val parentId: Long = 0L,
    val commentCount: Int = 0,
    val change: Long = 0L,
    val isLocalFile: Boolean = false,
    val booruSource: BooruSource = BooruSource.RULE34,
    val preloadedTagCategories: Map<String, TagCategory> = emptyMap(),
    val galleryUrls: List<String> = emptyList()
) {
    val mediaType: MediaType
        get() {
            val lower = fileUrl.lowercase().substringBefore('?')
            return when {
                lower.endsWith(".mp4") || lower.endsWith(".webm") || lower.endsWith(".mov") || lower.endsWith(".m3u8") -> MediaType.VIDEO
                lower.endsWith(".gif") -> MediaType.GIF
                else -> MediaType.IMAGE
            }
        }

    val hasSound: Boolean
        get() = tags.any {
            it.equals("sound", ignoreCase = true) ||
                it.equals("audio", ignoreCase = true) ||
                it.equals("has_audio", ignoreCase = true)
        }

    val isLongStripComic: Boolean
        get() = mediaType == MediaType.IMAGE &&
            width > 0 && height > 0 &&
            (height.toFloat() / width.toFloat()) >= 2.0f

    val aspectRatio: Float
        get() = if (width > 0 && height > 0) {
            (width.toFloat() / height.toFloat()).coerceIn(0.45f, 2.2f)
        } else {
            1f
        }

    val bestPreviewUrl: String
        get() = previewUrl.ifBlank { sampleUrl }.ifBlank { fileUrl }

    val bestDisplayUrl: String
        get() = when (mediaType) {
            MediaType.VIDEO -> fileUrl
            MediaType.GIF -> fileUrl
            MediaType.IMAGE -> sampleUrl.ifBlank { fileUrl }
        }

    val webUrl: String
        get() = when (booruSource) {
            BooruSource.RULE34 -> "https://rule34.xxx/index.php?page=post&s=view&id=$id"
            BooruSource.REDGIFS -> source.takeIf { it.startsWith("http") } ?: "https://www.redgifs.com/"
            BooruSource.REDDIT -> source.takeIf { it.startsWith("http") } ?: "https://www.reddit.com/"
            BooruSource.DANBOORU -> "https://danbooru.donmai.us/posts/$id"
            BooruSource.YANDERE -> "https://yande.re/post/show/$id"
            BooruSource.E621 -> "https://e621.net/posts/$id"
            BooruSource.GELBOORU -> "https://gelbooru.com/index.php?page=post&s=view&id=$id"
            BooruSource.REALBOORU -> "https://realbooru.com/index.php?page=post&s=view&id=$id"
            BooruSource.PAHEAL -> "https://rule34.paheal.net/post/view/$id"
        }

    val rawTags: String
        get() = tags.joinToString(" ")
}

fun ApiPostDto.toDomain(booruSource: BooruSource = BooruSource.RULE34): Post {
    val cleanFile = fileUrl.trim()
    val cleanSample = sampleUrl.trim().ifBlank { cleanFile }
    val cleanPreview = previewUrl.trim().ifBlank { cleanSample }
    return Post(
        id = id,
        previewUrl = cleanPreview,
        sampleUrl = cleanSample,
        fileUrl = cleanFile,
        width = width,
        height = height,
        owner = owner,
        rating = rating,
        score = score,
        tags = tags.trim().split(Regex("\\s+")).filter { it.isNotBlank() },
        source = source,
        parentId = parentId,
        commentCount = commentCount,
        change = change,
        booruSource = booruSource
    )
}

data class TagSuggestion(
    val value: String,
    val label: String,
    val count: Int? = null,
    val type: String = ""
)

data class PostComment(
    val id: Long,
    val postId: Long,
    val creator: String,
    val createdAt: String,
    val body: String
)

data class DoujinSummary(
    val id: String,
    val source: DoujinSource,
    val title: String,
    val coverUrl: String,
    val pageCount: Int = 0,
    val language: String = "",
    val tags: List<String> = emptyList(),
    val token: String = "", // Used by E-Hentai
    val isOffline: Boolean = false,
    val localFolderPath: String = ""
) {
    val uniqueKey: String get() = "${source.name}_$id"
    val webUrl: String
        get() = when (source) {
            DoujinSource.NHENTAI -> "https://nhentai.net/g/$id/"
            DoujinSource.HENTAIFOX -> "https://hentaifox.com/gallery/$id/"
            DoujinSource.EHENTAI -> "https://e-hentai.org/g/$id/$token/"
        }
}

data class DoujinDetail(
    val summary: DoujinSummary,
    val pages: List<String>, // Direct image URLs, E-Hentai page URLs (prefixed with "ehpage:"), or local file:// URIs
    val artists: List<String> = emptyList(),
    val parodies: List<String> = emptyList(),
    val characters: List<String> = emptyList(),
    val tags: List<String> = emptyList()
)

data class DownloadTaskProgress(
    val key: String,
    val title: String,
    val current: Int,
    val total: Int
)

data class PostNote(
    val id: Long,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val body: String
)

data class AppReleaseUpdate(
    val tagName: String,
    val releaseName: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val notes: String,
    val isNewer: Boolean
)
