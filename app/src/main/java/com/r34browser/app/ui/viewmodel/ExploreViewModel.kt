package com.r34browser.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r34browser.app.data.api.MissingAuthException
import com.r34browser.app.data.local.CollectionEntity
import com.r34browser.app.data.local.FollowedCreatorEntity
import com.r34browser.app.data.local.SavedSearchEntity
import com.r34browser.app.data.local.SearchHistoryEntity
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.FormatFilter
import com.r34browser.app.data.model.LayoutMode
import com.r34browser.app.data.model.MediaFilter
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.model.SearchPreset
import com.r34browser.app.data.model.SortMode
import com.r34browser.app.data.model.TagCategory
import com.r34browser.app.data.model.TagSuggestion
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.data.prefs.SettingsRepository
import com.r34browser.app.data.repository.ApiCredentials
import com.r34browser.app.data.repository.BooruRepository
import com.r34browser.app.data.repository.LibraryRepository
import com.r34browser.app.data.session.VaultSessionManager
import com.r34browser.app.ui.AppEvents
import com.r34browser.app.ui.ExploreUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * Owns Explore browsing, multi-source & cross-search feeds, per-source query memory,
 * autocomplete, saved searches, search history, followed creators, and Explore batch actions.
 */
class ExploreViewModel(
    private val booruRepository: BooruRepository,
    private val libraryRepository: LibraryRepository,
    private val settingsRepo: SettingsRepository,
    private val vaultSession: VaultSessionManager,
    private val appEvents: AppEvents,
    val okHttpClient: OkHttpClient
) : ViewModel() {

    val settings: StateFlow<AppSettings> = vaultSession.effectiveSettings
    val isDecoySafeMode: StateFlow<Boolean> = vaultSession.isDecoySafeMode

    private val _exploreState = MutableStateFlow(ExploreUiState())
    val exploreState: StateFlow<ExploreUiState> = _exploreState.asStateFlow()

    private val _autocomplete = MutableStateFlow<List<TagSuggestion>>(emptyList())
    val autocomplete: StateFlow<List<TagSuggestion>> = _autocomplete.asStateFlow()

    private val _isLoadingAutocomplete = MutableStateFlow(false)
    val isLoadingAutocomplete: StateFlow<Boolean> = _isLoadingAutocomplete.asStateFlow()

    val favoriteIds: StateFlow<Set<String>> = libraryRepository.observeFavoriteKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val downloadingPostIds: StateFlow<Set<String>> = libraryRepository.downloadingPostIds

    val downloadedPostIds: StateFlow<Set<String>> = libraryRepository.observeDownloadedMediaKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val collections: StateFlow<List<CollectionEntity>> = libraryRepository.observeCollections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedSearches: StateFlow<List<SavedSearchEntity>> = libraryRepository.observeSavedSearches()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchHistory: StateFlow<List<SearchHistoryEntity>> = libraryRepository.observeSearchHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val followedCreators: StateFlow<List<FollowedCreatorEntity>> = libraryRepository.observeFollowedCreators()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var fetchJob: Job? = null
    private var sourceSwitchJob: Job? = null
    private var autocompleteJob: Job? = null

    private val perSourceQueryTags = ConcurrentHashMap<String, List<String>>()

    init {
        viewModelScope.launch {
            vaultSession.sessionPurgeEvents.collect {
                fetchJob?.cancel()
                sourceSwitchJob?.cancel()
                autocompleteJob?.cancel()
                perSourceQueryTags.clear()
                booruRepository.clearTagCategoryCache()
                _exploreState.value = ExploreUiState()
                _autocomplete.value = emptyList()
                _isLoadingAutocomplete.value = false
            }
        }
        viewModelScope.launch {
            vaultSession.sessionBootstrapEvents.collect {
                loadPosts(reset = true)
            }
        }
        viewModelScope.launch {
            appEvents.exploreReloadEvents.collect {
                loadPosts(reset = true)
            }
        }
    }

    private fun searchScopeKey(
        isCrossSearch: Boolean = _exploreState.value.isCrossSearch,
        booru: BooruSource = settings.value.activeBooru,
        subreddit: String = settings.value.activeSubreddit
    ): String = when {
        isCrossSearch -> "CROSS_SEARCH"
        booru == BooruSource.REDDIT -> "REDDIT:${subreddit.trim().lowercase()}"
        else -> booru.name
    }

    fun loadPosts(reset: Boolean = false, isPullToRefresh: Boolean = false) {
        val currentState = _exploreState.value
        if (!reset && (currentState.isLoading || currentState.isLoadingMore || currentState.endReached)) {
            return
        }

        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            val nextPage = if (reset) 0 else currentState.currentPage + 1
            val isDecoy = isDecoySafeMode.value
            val persisted = vaultSession.currentPersistedSettings()
            val currentSettings = if (isDecoy) vaultSession.currentDecoySettings() else persisted

            _exploreState.update {
                it.copy(
                    isLoading = reset && !isPullToRefresh,
                    isRefreshing = isPullToRefresh,
                    isLoadingMore = !reset,
                    errorMessage = null,
                    needsApiAuth = false
                )
            }

            try {
                val stateNow = _exploreState.value
                val fetched = booruRepository.fetchExplorePage(
                    state = stateNow,
                    effectiveSettings = currentSettings,
                    credentials = ApiCredentials.from(persisted),
                    isDecoySafeMode = isDecoy,
                    page = nextPage
                )

                val preloadedCats = mutableMapOf<String, TagCategory>()
                fetched.forEach { p ->
                    if (p.preloadedTagCategories.isNotEmpty()) preloadedCats.putAll(p.preloadedTagCategories)
                }
                if (preloadedCats.isNotEmpty()) {
                    booruRepository.mergeTagCategories(preloadedCats)
                }

                _exploreState.update { prev ->
                    val merged = if (reset) {
                        fetched
                    } else {
                        val existingKeys = prev.posts.map { it.postKey }.toHashSet()
                        prev.posts + fetched.filterNot { existingKeys.contains(it.postKey) }
                    }
                    val isSparseFilteredSource = currentSettings.activeBooru in setOf(
                        BooruSource.REDDIT,
                        BooruSource.KEMONO,
                        BooruSource.COOMER
                    )
                    prev.copy(
                        posts = merged,
                        currentPage = nextPage,
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        endReached = if (isSparseFilteredSource) fetched.isEmpty() else fetched.size < 15,
                        errorMessage = null,
                        needsApiAuth = false
                    )
                }
            } catch (e: MissingAuthException) {
                _exploreState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        needsApiAuth = true,
                        errorMessage = e.message
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _exploreState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        errorMessage = e.message ?: "Unknown network error"
                    )
                }
            }
        }
    }

    fun toggleCrossSearch(enabled: Boolean? = null) {
        val target = enabled ?: !_exploreState.value.isCrossSearch
        if (target && isDecoySafeMode.value) {
            appEvents.showMessage("Cross-Search is unavailable in Safe Mode")
            return
        }
        if (_exploreState.value.isCrossSearch == target) return
        val outgoingKey = searchScopeKey()
        perSourceQueryTags[outgoingKey] = _exploreState.value.queryTags
        val incomingKey = searchScopeKey(isCrossSearch = target)
        val restoredTags = perSourceQueryTags[incomingKey].orEmpty()
        _exploreState.update {
            it.copy(isCrossSearch = target, queryTags = restoredTags, posts = emptyList(), endReached = false)
        }
        appEvents.showMessage(
            if (target) "Multi-Source Cross-Search enabled (6 sources)" else "Switched back to ${settings.value.activeBooru.label}"
        )
        loadPosts(reset = true)
    }

    fun setFormatFilter(filter: FormatFilter) {
        if (_exploreState.value.formatFilter == filter) return
        _exploreState.update { it.copy(formatFilter = filter) }
    }

    fun triggerSurpriseRandom() {
        val current = _exploreState.value
        val s = settings.value

        if (!isDecoySafeMode.value && current.queryTags.isEmpty() && Random.nextBoolean()) {
            viewModelScope.launch {
                val favs = libraryRepository.observeFavorites().first()
                if (favs.size >= 3) {
                    val stopWords = setOf(
                        "1girl", "1boy", "solo", "highres", "absurdres", "sound", "video", "animated",
                        "mp4", "webm", "explicit", "nsfw", "nude", "female", "male", "long_hair", "breasts"
                    )
                    val pick = favs.flatMap { it.tags }
                        .map { it.lowercase() }
                        .filter { it.length >= 3 && it !in stopWords && !it.startsWith("r/") }
                        .distinct()
                        .randomOrNull()
                    if (pick != null) {
                        _exploreState.update { it.copy(queryTags = listOf(pick), sortMode = SortMode.RANDOM, endReached = false) }
                        appEvents.showMessage("Surprise! Random feed for \"$pick\"")
                        loadPosts(reset = true)
                        return@launch
                    }
                }
                _exploreState.update { it.copy(sortMode = SortMode.RANDOM, endReached = false) }
                appEvents.showMessage("Surprise! Loading random ${if (current.isCrossSearch) "multi-source" else s.activeBooru.shortLabel} feed")
                loadPosts(reset = true)
            }
            return
        }

        _exploreState.update { it.copy(sortMode = SortMode.RANDOM, endReached = false) }
        appEvents.showMessage("Surprise! Loading random ${if (current.isCrossSearch) "multi-source" else s.activeBooru.shortLabel} feed")
        loadPosts(reset = true)
    }

    fun applySearchPreset(preset: SearchPreset) {
        val tags = preset.query.trim().split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        _exploreState.update {
            it.copy(
                queryTags = tags,
                mediaFilter = preset.mediaFilter,
                sortMode = preset.sortMode,
                endReached = false
            )
        }
        appEvents.showMessage("Applied preset \"${preset.label}\"")
        loadPosts(reset = true)
    }

    fun saveCurrentAsPreset(label: String) {
        val cleanLabel = label.trim()
        if (cleanLabel.isBlank()) return
        val state = _exploreState.value
        val preset = SearchPreset(
            id = "preset_${System.currentTimeMillis()}",
            label = cleanLabel,
            query = state.displayQuery,
            mediaFilterName = state.mediaFilter.name,
            sortModeName = state.sortMode.name
        )
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { cur ->
                val updated = listOf(preset) + cur.searchPresets.filterNot {
                    it.id == preset.id || it.label.equals(preset.label, ignoreCase = true)
                }
                cur.copy(searchPresets = updated.take(16))
            }
            appEvents.showMessage("Saved preset \"$cleanLabel\"")
            return
        }
        viewModelScope.launch {
            settingsRepo.addSearchPreset(preset)
            appEvents.showMessage("Saved preset \"$cleanLabel\"")
        }
    }

    fun removeSearchPreset(id: String) {
        viewModelScope.launch {
            if (isDecoySafeMode.value) {
                vaultSession.updateDecoySettings { cur ->
                    cur.copy(searchPresets = cur.searchPresets.filterNot { it.id == id })
                }
                appEvents.showMessage("Preset removed")
                return@launch
            }
            settingsRepo.removeSearchPreset(id)
            appEvents.showMessage("Preset removed")
        }
    }

    fun setActiveBooru(source: BooruSource) {
        if (isDecoySafeMode.value) {
            if (source in AppSettings.DECOY_UNSUPPORTED_SOURCES) {
                appEvents.showMessage("${source.label} is unavailable in Safe Mode")
                return
            }
            if (vaultSession.currentDecoySettings().activeBooru == source && !_exploreState.value.isCrossSearch) return
            sourceSwitchJob?.cancel()
            vaultSession.updateDecoySettings { it.copy(activeBooru = source) }
            _exploreState.update {
                it.copy(isCrossSearch = false, posts = emptyList(), queryTags = emptyList(), endReached = false)
            }
            loadPosts(reset = true)
            return
        }
        if (settings.value.activeBooru == source && !_exploreState.value.isCrossSearch) return
        sourceSwitchJob?.cancel()
        sourceSwitchJob = viewModelScope.launch {
            val prevSettings = vaultSession.currentPersistedSettings()
            val outgoingKey = searchScopeKey(
                isCrossSearch = _exploreState.value.isCrossSearch,
                booru = prevSettings.activeBooru,
                subreddit = prevSettings.activeSubreddit
            )
            perSourceQueryTags[outgoingKey] = _exploreState.value.queryTags
            settingsRepo.setActiveBooru(source)
            val incomingKey = searchScopeKey(
                isCrossSearch = false,
                booru = source,
                subreddit = prevSettings.activeSubreddit
            )
            val restoredTags = perSourceQueryTags[incomingKey].orEmpty()
            _exploreState.update {
                it.copy(isCrossSearch = false, posts = emptyList(), queryTags = restoredTags, endReached = false)
            }
            loadPosts(reset = true)
        }
    }

    fun selectSubreddit(subreddit: String) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            val prevSub = vaultSession.currentPersistedSettings().activeSubreddit
            perSourceQueryTags[searchScopeKey(isCrossSearch = false, booru = BooruSource.REDDIT, subreddit = prevSub)] =
                _exploreState.value.queryTags
            val clean = subreddit.trim().removePrefix("r/").removePrefix("/r/").trim('/')
            settingsRepo.setActiveSubreddit(clean)
            val restoredTags = perSourceQueryTags[
                searchScopeKey(isCrossSearch = false, booru = BooruSource.REDDIT, subreddit = clean)
            ].orEmpty()
            _exploreState.update { it.copy(posts = emptyList(), queryTags = restoredTags, endReached = false) }
            loadPosts(reset = true)
        }
    }

    fun addSavedSubreddit(subreddit: String) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            val prevSub = vaultSession.currentPersistedSettings().activeSubreddit
            perSourceQueryTags[searchScopeKey(isCrossSearch = false, booru = BooruSource.REDDIT, subreddit = prevSub)] =
                _exploreState.value.queryTags
            val clean = subreddit.trim().removePrefix("r/").removePrefix("/r/").trim('/')
            settingsRepo.addSavedSubreddit(clean)
            val restoredTags = perSourceQueryTags[
                searchScopeKey(isCrossSearch = false, booru = BooruSource.REDDIT, subreddit = clean)
            ].orEmpty()
            _exploreState.update { it.copy(posts = emptyList(), queryTags = restoredTags, endReached = false) }
            loadPosts(reset = true)
            appEvents.showMessage("Added subreddit r/$clean")
        }
    }

    fun removeSavedSubreddit(subreddit: String) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch { settingsRepo.removeSavedSubreddit(subreddit) }
    }

    fun loadForYouRecommendations() {
        if (isDecoySafeMode.value) {
            appEvents.showMessage("Add a few favorites first to generate your \"For You\" feed!")
            return
        }
        viewModelScope.launch {
            val favs = libraryRepository.observeFavorites().first()
            if (favs.isEmpty()) {
                appEvents.showMessage("Add a few favorites first to generate your \"For You\" feed!")
                return@launch
            }
            val stopWords = setOf(
                "1girl", "1boy", "solo", "highres", "absurdres", "sound", "video", "animated",
                "mp4", "webm", "explicit", "nsfw", "nude", "female", "male", "long_hair", "breasts",
                "ass", "big_breasts", "looking_at_viewer", "blush", "open_mouth", "english_text"
            )
            val tagFreq = mutableMapOf<String, Int>()
            favs.forEach { post ->
                post.tags.forEach { tag ->
                    val lower = tag.lowercase()
                    if (lower.length >= 3 && !stopWords.contains(lower) && !lower.startsWith("r/")) {
                        tagFreq[lower] = (tagFreq[lower] ?: 0) + 1
                    }
                }
            }
            val topTags = tagFreq.entries.sortedByDescending { it.value }.take(6).map { it.key }
            if (topTags.isEmpty()) {
                appEvents.showMessage("Not enough diverse tags in your favorites yet.")
                return@launch
            }
            val chosen = topTags.shuffled().first()
            appEvents.showMessage("For You: exploring \"$chosen\"")
            applySearchTags(listOf(chosen))
        }
    }

    fun openFollowedCreator(creator: FollowedCreatorEntity) {
        if (isDecoySafeMode.value) return
        val src = BooruSource.fromName(creator.source)
        viewModelScope.launch {
            settingsRepo.setActiveBooru(src)
            if (src == BooruSource.REDDIT) {
                settingsRepo.setActiveSubreddit(creator.query)
                _exploreState.update { it.copy(posts = emptyList(), queryTags = emptyList(), endReached = false) }
                loadPosts(reset = true)
            } else {
                val cleaned = creator.query.split(WHITESPACE_REGEX).map { it.trim() }.filter { it.isNotBlank() }.distinct()
                perSourceQueryTags[searchScopeKey(isCrossSearch = false, booru = src)] = cleaned
                _exploreState.update { it.copy(isCrossSearch = false, queryTags = cleaned, endReached = false) }
                loadPosts(reset = true)
            }
        }
    }

    fun deleteFollowedCreator(key: String) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch { libraryRepository.deleteFollowedCreator(key) }
    }

    fun applySearchTags(tags: List<String>) {
        val cleaned = tags.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (!isDecoySafeMode.value) {
            perSourceQueryTags[searchScopeKey()] = cleaned
        }
        _exploreState.update { it.copy(queryTags = cleaned, endReached = false) }
        if (cleaned.isNotEmpty() && !isDecoySafeMode.value) {
            viewModelScope.launch { libraryRepository.recordSearchHistory(cleaned.joinToString(" ")) }
        }
        loadPosts(reset = true)
    }

    fun searchSingleTag(tag: String) = applySearchTags(listOf(tag.trim()))

    fun addTagToCurrentSearch(tag: String) {
        val clean = tag.trim()
        if (clean.isBlank()) return
        val current = _exploreState.value.queryTags.toMutableList()
        if (current.none { it.equals(clean, ignoreCase = true) }) {
            current.add(clean)
        }
        applySearchTags(current)
    }

    fun setSortMode(mode: SortMode) {
        if (_exploreState.value.sortMode == mode) return
        _exploreState.update { it.copy(sortMode = mode, endReached = false) }
        loadPosts(reset = true)
    }

    fun setMediaFilter(filter: MediaFilter) {
        if (_exploreState.value.mediaFilter == filter) return
        _exploreState.update { it.copy(mediaFilter = filter, endReached = false) }
        loadPosts(reset = true)
    }

    fun toggleLayoutMode() {
        val next = if (settings.value.layoutMode == LayoutMode.GRID) LayoutMode.FEED else LayoutMode.GRID
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { it.copy(layoutMode = next) }
            return
        }
        viewModelScope.launch { settingsRepo.setLayoutMode(next) }
    }

    fun requestAutocomplete(input: String) {
        autocompleteJob?.cancel()
        val normalized = input.trim().removePrefix("-").replace(" ", "_")
        if (normalized.length < 2) {
            _autocomplete.value = emptyList()
            _isLoadingAutocomplete.value = false
            return
        }
        autocompleteJob = viewModelScope.launch {
            _isLoadingAutocomplete.value = true
            delay(200)
            val s = settings.value
            val persisted = vaultSession.persistedSettings.value ?: AppSettings()
            val suggestions = booruRepository.fetchAutocomplete(
                source = s.activeBooru,
                rawInput = input,
                normalized = normalized,
                credentials = ApiCredentials.from(persisted)
            )
            _autocomplete.value = suggestions
            _isLoadingAutocomplete.value = false
        }
    }

    fun clearAutocomplete() {
        autocompleteJob?.cancel()
        _autocomplete.value = emptyList()
        _isLoadingAutocomplete.value = false
    }

    fun toggleFavorite(post: Post) {
        if (post.isLocalFile || isDecoySafeMode.value) return
        viewModelScope.launch {
            val added = libraryRepository.toggleFavorite(post)
            appEvents.showMessage(if (added) "Added to favorites" else "Removed from favorites")
        }
    }

    fun downloadPost(post: Post) {
        if (isDecoySafeMode.value || post.isLocalFile) return
        viewModelScope.launch {
            val result = libraryRepository.downloadPost(post, settings.value.hideFromGallery) ?: return@launch
            result.onSuccess { outcome -> appEvents.showMessage(outcome.message) }
                .onFailure { err -> appEvents.showMessage("Download error: ${err.message}") }
        }
    }

    fun addMultipleToFavorites(posts: List<Post>) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            val count = libraryRepository.addMultipleToFavorites(posts)
            appEvents.showMessage("Added $count post(s) to favorites")
        }
    }

    fun addMultipleToCollection(posts: List<Post>, collectionId: Long, collectionName: String) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            val count = libraryRepository.addMultipleToCollection(posts, collectionId)
            appEvents.showMessage("Added $count post(s) to \"$collectionName\"")
        }
    }

    fun downloadMultiplePosts(posts: List<Post>) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            val hideFromGallery = vaultSession.currentPersistedSettings().hideFromGallery
            val eligibleCount = posts.count { !it.isLocalFile && !downloadingPostIds.value.contains(it.postKey) }
            if (eligibleCount == 0) return@launch
            appEvents.showMessage("Downloading $eligibleCount file(s)...")
            val (ok, total) = libraryRepository.downloadMultiplePosts(posts, hideFromGallery)
            if (total > 0) {
                appEvents.showMessage("Downloaded $ok / $total file(s)")
            }
        }
    }

    fun saveSearch(label: String, query: String) {
        if (isDecoySafeMode.value) return
        val q = query.trim()
        if (q.isBlank()) return
        viewModelScope.launch {
            libraryRepository.saveSearch(label, q)
            appEvents.showMessage("Search saved")
        }
    }

    fun deleteSavedSearch(id: Long) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch { libraryRepository.deleteSavedSearch(id) }
    }

    fun deleteSearchHistoryItem(query: String) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch { libraryRepository.deleteSearchHistoryItem(query) }
    }

    fun clearSearchHistory() {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            libraryRepository.clearSearchHistory()
            appEvents.showMessage("Search history cleared")
        }
    }

    companion object {
        private val WHITESPACE_REGEX = Regex("\\s+")
    }
}
