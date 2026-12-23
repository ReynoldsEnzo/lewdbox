package com.r34browser.app.data.repository

import com.r34browser.app.data.api.KemonoApiClient
import com.r34browser.app.data.api.RedGifsApiClient
import com.r34browser.app.data.api.RedditApiClient
import com.r34browser.app.data.api.Rule34ApiClient
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.MediaFilter
import com.r34browser.app.data.model.MediaType
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.model.PostComment
import com.r34browser.app.data.model.PostNote
import com.r34browser.app.data.model.SortMode
import com.r34browser.app.data.model.TagCategory
import com.r34browser.app.data.model.TagSuggestion
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.ui.ExploreUiState
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ApiCredentials(
    val r34UserId: String = "",
    val r34ApiKey: String = "",
    val gelbooruUserId: String = "",
    val gelbooruApiKey: String = ""
) {
    companion object {
        fun from(settings: AppSettings): ApiCredentials = ApiCredentials(
            r34UserId = settings.userId,
            r34ApiKey = settings.apiKey,
            gelbooruUserId = settings.gelbooruUserId,
            gelbooruApiKey = settings.gelbooruApiKey
        )
    }
}

/**
 * Coordinates all 11 booru & media sources (Explore, Cross-Search, Reels, Autocomplete,
 * Comments, Danbooru Notes, and Tag Categories) behind a single testable repository.
 */
class BooruRepository(
    private val rule34Api: Rule34ApiClient,
    private val redGifsApi: RedGifsApiClient,
    private val redditApi: RedditApiClient,
    private val kemonoApi: KemonoApiClient
) {
    private val _tagCategoryCache = MutableStateFlow<Map<String, TagCategory>>(emptyMap())
    val tagCategoryCache: StateFlow<Map<String, TagCategory>> = _tagCategoryCache.asStateFlow()

    fun mergeTagCategories(entries: Map<String, TagCategory>) {
        if (entries.isEmpty()) return
        _tagCategoryCache.update { cur ->
            val merged = cur + entries
            if (merged.size <= 600) merged
            else merged.entries.drop(merged.size - 600).associate { it.key to it.value }
        }
    }

    fun clearTagCategoryCache() {
        _tagCategoryCache.value = emptyMap()
    }
    fun buildEffectiveTags(
        queryTags: List<String>,
        sortMode: SortMode,
        mediaFilter: MediaFilter,
        currentSettings: AppSettings,
        isDecoySafeMode: Boolean
    ): String {
        val parts = mutableListOf<String>()
        parts.addAll(queryTags.filter { it.isNotBlank() })

        // Decoy vault safe mode strips any user-entered rating override (including -rating: / ~rating:)
        // and prepends a safe rating at index 0 so even 2-tag APIs (Danbooru) never drop it.
        if (isDecoySafeMode) {
            parts.removeAll { token ->
                val lower = token.lowercase().trimStart('-', '~')
                lower.startsWith("rating:")
            }
            val safeRating = if (currentSettings.activeBooru == BooruSource.DANBOORU) "rating:g" else "rating:safe"
            parts.add(0, safeRating)
        }

        // Danbooru anonymous only allows max 2 tags
        if (currentSettings.activeBooru == BooruSource.DANBOORU) {
            mediaFilter.tagModifier?.split(" ")?.firstOrNull()?.let { mod ->
                if (parts.size < 2 && mod.isNotBlank()) parts.add(mod)
            }
            if (parts.size < 2) {
                sortMode.tagModifier?.let { parts.add(it) }
            }
            return parts.take(2).joinToString(" ")
        }

        mediaFilter.tagModifier?.let { mod ->
            mod.split(" ").forEach { token ->
                if (token.isNotBlank() && parts.none { it.equals(token, ignoreCase = true) }) {
                    parts.add(token)
                }
            }
        }

        if (currentSettings.defaultMinScore > 0 && parts.none { it.startsWith("score:", ignoreCase = true) }) {
            parts.add("score:>=${currentSettings.defaultMinScore}")
        }

        sortMode.tagModifier?.let { sortMod ->
            if (parts.none { it.startsWith("sort:", ignoreCase = true) }) {
                parts.add(sortMod)
            }
        }

        val explicitPositives = parts.filterNot { it.startsWith("-") }.map { it.lowercase() }.toSet()
        currentSettings.blacklist.forEach { blocked ->
            val clean = blocked.trim().lowercase().removePrefix("-")
            if (clean.isNotBlank() && !explicitPositives.contains(clean)) {
                val neg = "-$clean"
                if (parts.none { it.equals(neg, ignoreCase = true) }) {
                    parts.add(neg)
                }
            }
        }

        return parts.joinToString(" ")
    }

    suspend fun fetchExplorePage(
        state: ExploreUiState,
        effectiveSettings: AppSettings,
        credentials: ApiCredentials,
        isDecoySafeMode: Boolean,
        page: Int
    ): List<Post> {
        val effectiveBooru = if (isDecoySafeMode && effectiveSettings.activeBooru in AppSettings.DECOY_UNSUPPORTED_SOURCES) {
            BooruSource.DANBOORU
        } else {
            effectiveSettings.activeBooru
        }
        val normalizedSettings = if (effectiveBooru != effectiveSettings.activeBooru) {
            effectiveSettings.copy(activeBooru = effectiveBooru)
        } else {
            effectiveSettings
        }

        if (state.isCrossSearch && !isDecoySafeMode) {
            return fetchCrossSearchPage(state, normalizedSettings, credentials, page)
        }

        return when (effectiveBooru) {
            BooruSource.REDGIFS -> redGifsApi.fetchPosts(
                query = state.displayQuery,
                sortMode = state.sortMode,
                page = page,
                count = 30
            )
            BooruSource.REDDIT -> redditApi.fetchPosts(
                subreddit = normalizedSettings.activeSubreddit,
                query = state.displayQuery,
                sortMode = state.sortMode,
                page = page,
                videosOnly = state.mediaFilter == MediaFilter.VIDEOS
            )
            BooruSource.KEMONO, BooruSource.COOMER -> kemonoApi.fetchPosts(
                source = effectiveBooru,
                query = state.displayQuery,
                sortMode = state.sortMode,
                mediaFilter = state.mediaFilter,
                page = page
            )
            else -> {
                val effectiveTags = buildEffectiveTags(
                    queryTags = state.queryTags,
                    sortMode = state.sortMode,
                    mediaFilter = state.mediaFilter,
                    currentSettings = normalizedSettings,
                    isDecoySafeMode = isDecoySafeMode
                )
                rule34Api.fetchPostsForSource(
                    source = effectiveBooru,
                    tags = effectiveTags,
                    page = page,
                    limit = 40,
                    r34UserId = credentials.r34UserId,
                    r34ApiKey = credentials.r34ApiKey,
                    gelbooruUserId = credentials.gelbooruUserId,
                    gelbooruApiKey = credentials.gelbooruApiKey
                )
            }
        }
    }

    private suspend fun fetchCrossSearchPage(
        state: ExploreUiState,
        settings: AppSettings,
        credentials: ApiCredentials,
        page: Int
    ): List<Post> = coroutineScope {
        val q = state.displayQuery
        val tasks = listOf(
            async {
                runCatching {
                    val r34Tags = buildEffectiveTags(
                        state.queryTags, state.sortMode, state.mediaFilter,
                        settings.copy(activeBooru = BooruSource.RULE34), isDecoySafeMode = false
                    )
                    rule34Api.fetchPostsForSource(
                        source = BooruSource.RULE34,
                        tags = r34Tags,
                        page = page,
                        limit = 15,
                        r34UserId = credentials.r34UserId,
                        r34ApiKey = credentials.r34ApiKey,
                        gelbooruUserId = credentials.gelbooruUserId,
                        gelbooruApiKey = credentials.gelbooruApiKey
                    )
                }.getOrDefault(emptyList())
            },
            async {
                runCatching {
                    val danTags = buildEffectiveTags(
                        state.queryTags, state.sortMode, state.mediaFilter,
                        settings.copy(activeBooru = BooruSource.DANBOORU), isDecoySafeMode = false
                    )
                    rule34Api.fetchPostsForSource(
                        source = BooruSource.DANBOORU,
                        tags = danTags,
                        page = page,
                        limit = 15
                    )
                }.getOrDefault(emptyList())
            },
            async {
                runCatching {
                    redGifsApi.fetchPosts(query = q, sortMode = state.sortMode, page = page, count = 12)
                }.getOrDefault(emptyList())
            },
            async {
                runCatching {
                    redditApi.fetchPosts(
                        subreddit = settings.activeSubreddit,
                        query = q,
                        sortMode = state.sortMode,
                        page = page,
                        videosOnly = state.mediaFilter == MediaFilter.VIDEOS
                    ).take(12)
                }.getOrDefault(emptyList())
            },
            async {
                runCatching {
                    val e621Tags = buildEffectiveTags(
                        state.queryTags, state.sortMode, state.mediaFilter,
                        settings.copy(activeBooru = BooruSource.E621), isDecoySafeMode = false
                    )
                    rule34Api.fetchPostsForSource(
                        source = BooruSource.E621,
                        tags = e621Tags,
                        page = page,
                        limit = 12
                    )
                }.getOrDefault(emptyList())
            },
            async {
                runCatching {
                    kemonoApi.fetchPosts(
                        source = BooruSource.KEMONO,
                        query = q,
                        sortMode = state.sortMode,
                        mediaFilter = state.mediaFilter,
                        page = page
                    ).take(10)
                }.getOrDefault(emptyList())
            }
        )

        val buckets = tasks.awaitAll().filter { it.isNotEmpty() }
        if (buckets.isEmpty()) return@coroutineScope emptyList()

        val interleaved = mutableListOf<Post>()
        val seenKeys = HashSet<String>()
        val maxLen = buckets.maxOf { it.size }
        for (i in 0 until maxLen) {
            for (bucket in buckets) {
                val p = bucket.getOrNull(i) ?: continue
                if (seenKeys.add(p.postKey)) {
                    interleaved.add(p)
                }
            }
        }
        interleaved
    }

    suspend fun fetchReelsPage(
        queryTags: List<String>,
        displayQuery: String,
        sortMode: SortMode,
        effectiveSettings: AppSettings,
        credentials: ApiCredentials,
        isDecoySafeMode: Boolean,
        page: Int
    ): List<Post> {
        val effectiveBooru = if (isDecoySafeMode && effectiveSettings.activeBooru in AppSettings.DECOY_UNSUPPORTED_SOURCES) {
            BooruSource.DANBOORU
        } else {
            effectiveSettings.activeBooru
        }
        return when (effectiveBooru) {
            BooruSource.REDGIFS -> redGifsApi.fetchPosts(
                query = displayQuery,
                sortMode = sortMode,
                page = page,
                count = 30
            )
            BooruSource.REDDIT -> redditApi.fetchPosts(
                subreddit = effectiveSettings.activeSubreddit,
                query = displayQuery,
                sortMode = sortMode,
                page = page,
                videosOnly = true
            )
            BooruSource.KEMONO, BooruSource.COOMER -> kemonoApi.fetchPosts(
                source = effectiveBooru,
                query = displayQuery,
                sortMode = sortMode,
                mediaFilter = MediaFilter.VIDEOS,
                page = page
            )
            else -> {
                val baseTags = queryTags.toMutableList()
                val videoTag = if (effectiveBooru == BooruSource.E621) "type:webm" else "video"
                if (isDecoySafeMode) {
                    baseTags.removeAll { it.lowercase().trimStart('-', '~').startsWith("rating:") }
                    val safeRating = if (effectiveBooru == BooruSource.DANBOORU) "rating:g" else "rating:safe"
                    baseTags.add(0, safeRating)
                }
                if (baseTags.none { it.equals(videoTag, ignoreCase = true) }) {
                    baseTags.add(if (isDecoySafeMode && effectiveBooru == BooruSource.DANBOORU) 1 else baseTags.size, videoTag)
                }
                val finalTags = if (effectiveBooru == BooruSource.DANBOORU) {
                    baseTags.take(2)
                } else {
                    effectiveSettings.blacklist.forEach { b ->
                        val neg = "-${b.removePrefix("-")}"
                        if (baseTags.none { it.equals(neg, ignoreCase = true) }) baseTags.add(neg)
                    }
                    baseTags
                }
                rule34Api.fetchPostsForSource(
                    source = effectiveBooru,
                    tags = finalTags.joinToString(" "),
                    page = page,
                    limit = 35,
                    r34UserId = credentials.r34UserId,
                    r34ApiKey = credentials.r34ApiKey,
                    gelbooruUserId = credentials.gelbooruUserId,
                    gelbooruApiKey = credentials.gelbooruApiKey
                )
            }
        }.filter { it.mediaType == MediaType.VIDEO }
    }

    suspend fun fetchAutocomplete(
        source: BooruSource,
        rawInput: String,
        normalized: String,
        credentials: ApiCredentials
    ): List<TagSuggestion> = when (source) {
        BooruSource.REDGIFS -> redGifsApi.fetchAutocomplete(rawInput.trim())
        BooruSource.REDDIT -> redditApi.fetchSubredditAutocomplete(rawInput.trim())
        else -> rule34Api.fetchAutocompleteForSource(source, normalized, credentials.r34UserId, credentials.r34ApiKey)
    }

    suspend fun fetchComments(postId: Long, credentials: ApiCredentials): List<PostComment> =
        rule34Api.fetchComments(postId, credentials.r34UserId, credentials.r34ApiKey)

    suspend fun fetchDanbooruNotes(postId: Long): List<PostNote> =
        rule34Api.fetchDanbooruNotes(postId)

    suspend fun fetchTagCategories(tags: List<String>, credentials: ApiCredentials): Map<String, TagCategory> =
        rule34Api.fetchTagCategories(tags, credentials.r34UserId, credentials.r34ApiKey)

    suspend fun fetchRule34FavoritesPage(
        userId: String,
        apiKey: String,
        page: Int,
        limit: Int = 100
    ): List<Post> = rule34Api.fetchPosts(
        tags = "fav:$userId",
        page = page,
        limit = limit,
        userId = userId,
        apiKey = apiKey
    )

    suspend fun testRule34Connection(userId: String, apiKey: String): Result<Int> =
        rule34Api.testConnection(userId, apiKey)
}
