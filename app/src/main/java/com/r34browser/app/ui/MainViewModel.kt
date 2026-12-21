package com.r34browser.app.ui

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.imageLoader
import com.r34browser.app.BuildConfig
import com.r34browser.app.R34Application
import com.r34browser.app.data.api.CloudflareChallengeException
import com.r34browser.app.data.api.DohDns
import com.r34browser.app.data.api.MissingAuthException
import com.r34browser.app.data.local.CollectionEntity
import com.r34browser.app.data.local.CollectionPostCrossRef
import com.r34browser.app.data.local.DoujinProgressEntity
import com.r34browser.app.data.local.DownloadedDoujinEntity
import com.r34browser.app.data.local.DownloadedMediaEntity
import com.r34browser.app.data.local.FollowedCreatorEntity
import com.r34browser.app.data.local.SavedSearchEntity
import com.r34browser.app.data.local.SearchHistoryEntity
import com.r34browser.app.data.local.toFavoriteEntity
import com.r34browser.app.data.local.toPost
import com.r34browser.app.data.local.toSummary
import com.r34browser.app.data.local.toViewHistoryEntity
import com.r34browser.app.data.model.AccentTheme
import com.r34browser.app.data.model.AppReleaseUpdate
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.DoujinDetail
import com.r34browser.app.data.model.DoujinLanguage
import com.r34browser.app.data.model.DoujinSort
import com.r34browser.app.data.model.DoujinSource
import com.r34browser.app.data.model.DoujinSummary
import com.r34browser.app.data.model.DownloadTaskProgress
import com.r34browser.app.data.model.FormatFilter
import com.r34browser.app.data.model.LayoutMode
import com.r34browser.app.data.model.MediaFilter
import com.r34browser.app.data.model.MediaType
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.model.PostComment
import com.r34browser.app.data.model.PostNote
import com.r34browser.app.data.model.ReadingMode
import com.r34browser.app.data.model.SearchPreset
import com.r34browser.app.data.model.SortMode
import com.r34browser.app.data.model.StorageBreakdown
import com.r34browser.app.data.model.TagCategory
import com.r34browser.app.data.model.TagSuggestion
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.data.update.InstallLaunchOutcome
import com.r34browser.app.data.update.UpdateInstallState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

data class ExploreUiState(
    val queryTags: List<String> = emptyList(),
    val sortMode: SortMode = SortMode.TOP_SCORE,
    val mediaFilter: MediaFilter = MediaFilter.ALL,
    val formatFilter: FormatFilter = FormatFilter.ALL,
    val isCrossSearch: Boolean = false,
    val posts: List<Post> = emptyList(),
    val currentPage: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val endReached: Boolean = false,
    val errorMessage: String? = null,
    val needsApiAuth: Boolean = false
) {
    val displayQuery: String
        get() = queryTags.joinToString(" ")

    val visiblePosts: List<Post>
        get() = if (formatFilter == FormatFilter.ALL) posts else posts.filter { it.matchesFormatFilter(formatFilter) }
}

data class ReelsUiState(
    val videos: List<Post> = emptyList(),
    val title: String = "Video Reels",
    val isCustomPlaylist: Boolean = false,
    val currentPage: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val endReached: Boolean = false,
    val errorMessage: String? = null
)

data class DoujinBrowseState(
    val query: String = "",
    val items: List<DoujinSummary> = emptyList(),
    val currentPage: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val endReached: Boolean = false,
    val errorMessage: String? = null,
    val cloudflareUrl: String? = null
)

data class DoujinReaderUiState(
    val summary: DoujinSummary? = null,
    val detail: DoujinDetail? = null,
    val initialPage: Int = 0,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val cloudflareUrl: String? = null
)

data class ViewerContext(
    val posts: List<Post> = emptyList(),
    val initialIndex: Int = 0,
    val sourceTitle: String = "Explore",
    val canLoadMoreFromExplore: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as R34Application
    private val api = app.apiClient
    private val redGifsApi = app.redGifsApiClient
    private val redditApi = app.redditApiClient
    private val kemonoApi = app.kemonoApiClient
    private val doujinApi = app.doujinApiClient
    private val dao = app.database.appDao()
    private val settingsRepo = app.settingsRepository
    private val downloader = app.mediaDownloader
    private val backupManager = app.backupManager
    private val appUpdater = app.appUpdater

    val okHttpClient = app.okHttpClient

    // Single source of truth for cold-start lock: null until DataStore emits real persisted settings
    val settingsState: StateFlow<AppSettings?> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val settings: StateFlow<AppSettings> = settingsState
        .map { it ?: AppSettings() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private var bootstrappedForDecoy: Boolean? = null

    private val _exploreState = MutableStateFlow(ExploreUiState())
    val exploreState: StateFlow<ExploreUiState> = _exploreState.asStateFlow()

    private val _reelsState = MutableStateFlow(ReelsUiState())
    val reelsState: StateFlow<ReelsUiState> = _reelsState.asStateFlow()

    private val _doujinState = MutableStateFlow(DoujinBrowseState())
    val doujinState: StateFlow<DoujinBrowseState> = _doujinState.asStateFlow()

    private val _doujinReaderState = MutableStateFlow(DoujinReaderUiState())
    val doujinReaderState: StateFlow<DoujinReaderUiState> = _doujinReaderState.asStateFlow()

    private val _cloudflareWebUrl = MutableStateFlow("https://nhentai.net/")
    val cloudflareWebUrl: StateFlow<String> = _cloudflareWebUrl.asStateFlow()

    private val _autocomplete = MutableStateFlow<List<TagSuggestion>>(emptyList())
    val autocomplete: StateFlow<List<TagSuggestion>> = _autocomplete.asStateFlow()

    private val _isLoadingAutocomplete = MutableStateFlow(false)
    val isLoadingAutocomplete: StateFlow<Boolean> = _isLoadingAutocomplete.asStateFlow()

    private val _viewerContext = MutableStateFlow(ViewerContext())
    val viewerContext: StateFlow<ViewerContext> = _viewerContext.asStateFlow()

    private val _commentsMap = MutableStateFlow<Map<Long, List<PostComment>>>(emptyMap())
    val commentsMap: StateFlow<Map<Long, List<PostComment>>> = _commentsMap.asStateFlow()

    private val _notesMap = MutableStateFlow<Map<Long, List<PostNote>>>(emptyMap())
    val notesMap: StateFlow<Map<Long, List<PostNote>>> = _notesMap.asStateFlow()

    private val _isDecoySafeMode = MutableStateFlow(false)
    val isDecoySafeMode: StateFlow<Boolean> = _isDecoySafeMode.asStateFlow()

    private val _volumeKeyEvents = MutableSharedFlow<Int>(extraBufferCapacity = 8)
    val volumeKeyEvents = _volumeKeyEvents.asSharedFlow()

    private val _loadingCommentsPostId = MutableStateFlow<Long?>(null)
    val loadingCommentsPostId: StateFlow<Long?> = _loadingCommentsPostId.asStateFlow()

    private val _tagCategoryCache = MutableStateFlow<Map<String, TagCategory>>(emptyMap())
    val tagCategoryCache: StateFlow<Map<String, TagCategory>> = _tagCategoryCache.asStateFlow()

    private val _downloadingPostIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingPostIds: StateFlow<Set<String>> = _downloadingPostIds.asStateFlow()

    private val _activeDownloadTasks = MutableStateFlow<Map<String, DownloadTaskProgress>>(emptyMap())
    val activeDownloadTasks: StateFlow<List<DownloadTaskProgress>> = _activeDownloadTasks
        .map { it.values.toList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isImportingFavorites = MutableStateFlow(false)
    val isImportingFavorites: StateFlow<Boolean> = _isImportingFavorites.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppReleaseUpdate?>(null)
    val availableUpdate: StateFlow<AppReleaseUpdate?> = _availableUpdate.asStateFlow()

    private val _updateInstallState = MutableStateFlow<UpdateInstallState>(UpdateInstallState.Idle)
    val updateInstallState: StateFlow<UpdateInstallState> = _updateInstallState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    // Room Flows
    val favorites: StateFlow<List<Post>> = dao.observeFavorites()
        .map { list -> list.map { it.toPost() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteIds: StateFlow<Set<String>> = dao.observeFavoriteKeys()
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val collections: StateFlow<List<CollectionEntity>> = dao.observeCollections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedSearches: StateFlow<List<SavedSearchEntity>> = dao.observeSavedSearches()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchHistory: StateFlow<List<SearchHistoryEntity>> = dao.observeSearchHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val viewHistory: StateFlow<List<Post>> = dao.observeViewHistory()
        .map { list -> list.map { it.toPost() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedMedia: StateFlow<List<DownloadedMediaEntity>> = dao.observeDownloadedMedia()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedPostIds: StateFlow<Set<String>> = dao.observeDownloadedMediaKeys()
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val doujinFavorites: StateFlow<List<DoujinSummary>> = dao.observeDoujinFavorites()
        .map { list -> list.map { it.toSummary() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val doujinFavoriteKeys: StateFlow<Set<String>> = dao.observeDoujinFavoriteKeys()
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val downloadedDoujins: StateFlow<List<DownloadedDoujinEntity>> = dao.observeDownloadedDoujins()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedDoujinKeys: StateFlow<Set<String>> = dao.observeDownloadedDoujinKeys()
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val doujinProgressMap: StateFlow<Map<String, Pair<Int, Int>>> = dao.observeDoujinProgress()
        .map { list -> list.associate { it.uniqueKey to (it.lastPage to it.totalPages) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val followedCreators: StateFlow<List<FollowedCreatorEntity>> = dao.observeFollowedCreators()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val storageBreakdown: StateFlow<StorageBreakdown> = combine(
        _cacheSizeBytes,
        downloadedMedia,
        downloadedDoujins
    ) { cacheBytes, mediaList, doujinList ->
        val publicFiles = mediaList.filterNot { it.isPrivate }
        val privateFiles = mediaList.filter { it.isPrivate }
        StorageBreakdown(
            cacheBytes = cacheBytes,
            publicDownloadsBytes = publicFiles.sumOf { it.fileSizeBytes.coerceAtLeast(0L) },
            publicDownloadsCount = publicFiles.size,
            privateDownloadsBytes = privateFiles.sumOf { it.fileSizeBytes.coerceAtLeast(0L) },
            privateDownloadsCount = privateFiles.size,
            doujinsBytes = doujinList.sumOf { it.totalSizeBytes.coerceAtLeast(0L) },
            doujinsCount = doujinList.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StorageBreakdown())

    private var autocompleteJob: Job? = null
    private var fetchJob: Job? = null
    private var sourceSwitchJob: Job? = null
    private var doujinFetchJob: Job? = null
    private var reelsFetchJob: Job? = null

    // Thread-safe independent search query memory per source (and per subreddit / cross-search / manga source)
    private val perSourceQueryTags = ConcurrentHashMap<String, List<String>>()
    private val perDoujinSourceQuery = ConcurrentHashMap<DoujinSource, String>()

    private fun searchScopeKey(
        isCrossSearch: Boolean = _exploreState.value.isCrossSearch,
        booru: BooruSource = settings.value.activeBooru,
        subreddit: String = settings.value.activeSubreddit
    ): String = when {
        isCrossSearch -> "CROSS_SEARCH"
        booru == BooruSource.REDDIT -> "REDDIT:${subreddit.trim().lowercase()}"
        else -> booru.name
    }

    init {
        viewModelScope.launch {
            val initial = settingsRepo.settingsFlow.first()
            DohDns.enabled = initial.useDohDns
            // Only fetch network feeds & check updates immediately when no vault lock is configured.
            // When locked, wait until MainActivity confirms unlock via onVaultUnlocked().
            if (!initial.hasAnyLock) {
                bootstrapSession(isDecoy = false)
            }
        }
        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { s ->
                DohDns.enabled = s.useDohDns
            }
        }
    }

    fun onVaultUnlocked(isDecoy: Boolean) {
        val prevDecoy = bootstrappedForDecoy
        setDecoySafeMode(isDecoy)
        if (prevDecoy == null || prevDecoy != isDecoy) {
            bootstrapSession(isDecoy = isDecoy)
        }
    }

    private fun bootstrapSession(isDecoy: Boolean) {
        bootstrappedForDecoy = isDecoy
        viewModelScope.launch {
            if (!isDecoy) {
                loadPosts(reset = true)
                syncExistingDownloads()
            }
            refreshCacheSize()
            appUpdater.checkForUpdate(BuildConfig.VERSION_NAME).onSuccess { info ->
                _availableUpdate.value = info
                if (info.isNewer && !isDecoy) {
                    _snackbarEvents.tryEmit("Update ${info.tagName} available! Open Settings → App Updates.")
                }
            }
        }
    }

    // ==================== MULTI-BOORU EXPLORE ====================

    private fun buildEffectiveTags(state: ExploreUiState, currentSettings: AppSettings): String {
        val parts = mutableListOf<String>()
        parts.addAll(state.queryTags.filter { it.isNotBlank() })

        // Decoy vault safe mode strips any user-entered rating override and prepends rating:safe
        // at index 0 so even 2-tag APIs (Danbooru) NEVER drop rating:safe during take(2).
        if (_isDecoySafeMode.value) {
            parts.removeAll { token ->
                val lower = token.lowercase().removePrefix("-")
                lower.startsWith("rating:")
            }
            parts.add(0, "rating:safe")
        }

        // Danbooru anonymous only allows max 2 tags, so don't append blacklist/extra modifiers when on Danbooru
        if (currentSettings.activeBooru == BooruSource.DANBOORU) {
            state.mediaFilter.tagModifier?.split(" ")?.firstOrNull()?.let { mod ->
                if (parts.size < 2 && mod.isNotBlank()) parts.add(mod)
            }
            if (parts.size < 2) {
                state.sortMode.tagModifier?.let { parts.add(it) }
            }
            return parts.take(2).joinToString(" ")
        }

        state.mediaFilter.tagModifier?.let { mod ->
            mod.split(" ").forEach { token ->
                if (token.isNotBlank() && parts.none { it.equals(token, ignoreCase = true) }) {
                    parts.add(token)
                }
            }
        }

        if (currentSettings.defaultMinScore > 0 && parts.none { it.startsWith("score:", ignoreCase = true) }) {
            parts.add("score:>=${currentSettings.defaultMinScore}")
        }

        state.sortMode.tagModifier?.let { sortMod ->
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

    fun loadPosts(reset: Boolean = false, isPullToRefresh: Boolean = false) {
        val currentState = _exploreState.value
        if (!reset && (currentState.isLoading || currentState.isLoadingMore || currentState.endReached)) {
            return
        }

        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            val nextPage = if (reset) 0 else currentState.currentPage + 1
            val currentSettings = settingsRepo.settingsFlow.first()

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
                val fetched = if (stateNow.isCrossSearch) {
                    fetchCrossSearchPosts(stateNow, currentSettings, nextPage)
                } else {
                    when (currentSettings.activeBooru) {
                        BooruSource.REDGIFS -> redGifsApi.fetchPosts(
                            query = stateNow.displayQuery,
                            sortMode = stateNow.sortMode,
                            page = nextPage,
                            count = 30
                        )
                        BooruSource.REDDIT -> redditApi.fetchPosts(
                            subreddit = currentSettings.activeSubreddit,
                            query = stateNow.displayQuery,
                            sortMode = stateNow.sortMode,
                            page = nextPage,
                            videosOnly = stateNow.mediaFilter == MediaFilter.VIDEOS
                        )
                        BooruSource.KEMONO, BooruSource.COOMER -> kemonoApi.fetchPosts(
                            source = currentSettings.activeBooru,
                            query = stateNow.displayQuery,
                            sortMode = stateNow.sortMode,
                            mediaFilter = stateNow.mediaFilter,
                            page = nextPage
                        )
                        else -> {
                            val effectiveTags = buildEffectiveTags(stateNow, currentSettings)
                            api.fetchPostsForSource(
                                source = currentSettings.activeBooru,
                                tags = effectiveTags,
                                page = nextPage,
                                limit = 40,
                                r34UserId = currentSettings.userId,
                                r34ApiKey = currentSettings.apiKey,
                                gelbooruUserId = currentSettings.gelbooruUserId,
                                gelbooruApiKey = currentSettings.gelbooruApiKey
                            )
                        }
                    }
                }

                // Pre-populate tag categories if provided by Danbooru or e621
                val preloadedCats = mutableMapOf<String, TagCategory>()
                fetched.forEach { p ->
                    if (p.preloadedTagCategories.isNotEmpty()) preloadedCats.putAll(p.preloadedTagCategories)
                }
                if (preloadedCats.isNotEmpty()) {
                    _tagCategoryCache.update { trimMap(it + preloadedCats, maxSize = 600) }
                }

                _exploreState.update { prev ->
                    val merged = if (reset) {
                        fetched
                    } else {
                        val existingIds = prev.posts.map { it.id }.toHashSet()
                        prev.posts + fetched.filterNot { existingIds.contains(it.id) }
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

                if (_viewerContext.value.canLoadMoreFromExplore) {
                    _viewerContext.update { vc -> vc.copy(posts = _exploreState.value.posts) }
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

    private suspend fun fetchCrossSearchPosts(
        state: ExploreUiState,
        s: AppSettings,
        page: Int
    ): List<Post> = coroutineScope {
        val q = state.displayQuery
        val tasks = mutableListOf(
            async {
                runCatching {
                    val r34Tags = buildEffectiveTags(state, s.copy(activeBooru = BooruSource.RULE34))
                    api.fetchPostsForSource(
                        source = BooruSource.RULE34,
                        tags = r34Tags,
                        page = page,
                        limit = 15,
                        r34UserId = s.userId,
                        r34ApiKey = s.apiKey,
                        gelbooruUserId = s.gelbooruUserId,
                        gelbooruApiKey = s.gelbooruApiKey
                    )
                }.getOrDefault(emptyList())
            },
            async {
                runCatching {
                    val danTags = buildEffectiveTags(state, s.copy(activeBooru = BooruSource.DANBOORU))
                    api.fetchPostsForSource(
                        source = BooruSource.DANBOORU,
                        tags = danTags,
                        page = page,
                        limit = 15,
                        r34UserId = "",
                        r34ApiKey = "",
                        gelbooruUserId = "",
                        gelbooruApiKey = ""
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
                        subreddit = s.activeSubreddit,
                        query = q,
                        sortMode = state.sortMode,
                        page = page,
                        videosOnly = state.mediaFilter == MediaFilter.VIDEOS
                    ).take(12)
                }.getOrDefault(emptyList())
            },
            async {
                runCatching {
                    val e621Tags = buildEffectiveTags(state, s.copy(activeBooru = BooruSource.E621))
                    api.fetchPostsForSource(
                        source = BooruSource.E621,
                        tags = e621Tags,
                        page = page,
                        limit = 12,
                        r34UserId = "",
                        r34ApiKey = "",
                        gelbooruUserId = "",
                        gelbooruApiKey = ""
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

        // Interleave round-robin across sources so results feel rich and balanced
        val interleaved = mutableListOf<Post>()
        val seenKeys = HashSet<String>()
        val maxLen = buckets.maxOf { it.size }
        for (i in 0 until maxLen) {
            for (bucket in buckets) {
                val p = bucket.getOrNull(i) ?: continue
                if (seenKeys.add("${p.booruSource.name}:${p.id}")) {
                    interleaved.add(p)
                }
            }
        }
        interleaved
    }

    fun toggleCrossSearch(enabled: Boolean? = null) {
        val target = enabled ?: !_exploreState.value.isCrossSearch
        if (target && _isDecoySafeMode.value) {
            _snackbarEvents.tryEmit("Cross-Search is unavailable in Safe Mode")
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
        _snackbarEvents.tryEmit(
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
        val favs = favorites.value
        val s = settings.value

        // On sources supporting random sort, jump to RANDOM; otherwise randomize page/order or pick a favorite tag
        if (current.queryTags.isEmpty() && favs.size >= 3 && Random.nextBoolean()) {
            val stopWords = setOf(
                "1girl", "1boy", "solo", "highres", "absurdres", "sound", "video", "animated",
                "mp4", "webm", "explicit", "nsfw", "nude", "female", "male", "long_hair", "breasts"
            )
            val candidates = favs.flatMap { it.tags }
                .map { it.lowercase() }
                .filter { it.length >= 3 && it !in stopWords && !it.startsWith("r/") }
                .distinct()
            val pick = candidates.randomOrNull()
            if (pick != null) {
                _exploreState.update { it.copy(queryTags = listOf(pick), sortMode = SortMode.RANDOM, endReached = false) }
                _snackbarEvents.tryEmit("Surprise! Random feed for \"$pick\"")
                loadPosts(reset = true)
                return
            }
        }

        _exploreState.update { it.copy(sortMode = SortMode.RANDOM, endReached = false) }
        _snackbarEvents.tryEmit("Surprise! Loading random ${if (current.isCrossSearch) "multi-source" else s.activeBooru.shortLabel} feed")
        loadPosts(reset = true)
    }

    fun applySearchPreset(preset: SearchPreset) {
        val tags = preset.query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        _exploreState.update {
            it.copy(
                queryTags = tags,
                mediaFilter = preset.mediaFilter,
                sortMode = preset.sortMode,
                endReached = false
            )
        }
        _snackbarEvents.tryEmit("Applied preset \"${preset.label}\"")
        loadPosts(reset = true)
    }

    fun saveCurrentAsPreset(label: String) {
        val cleanLabel = label.trim()
        if (cleanLabel.isBlank()) return
        val state = _exploreState.value
        viewModelScope.launch {
            settingsRepo.addSearchPreset(
                SearchPreset(
                    id = "preset_${System.currentTimeMillis()}",
                    label = cleanLabel,
                    query = state.displayQuery,
                    mediaFilterName = state.mediaFilter.name,
                    sortModeName = state.sortMode.name
                )
            )
            _snackbarEvents.tryEmit("Saved preset \"$cleanLabel\"")
        }
    }

    fun removeSearchPreset(id: String) = viewModelScope.launch {
        settingsRepo.removeSearchPreset(id)
        _snackbarEvents.tryEmit("Preset removed")
    }

    fun setActiveBooru(source: BooruSource) {
        if (_isDecoySafeMode.value && source in setOf(BooruSource.REDGIFS, BooruSource.REDDIT, BooruSource.KEMONO, BooruSource.COOMER)) {
            _snackbarEvents.tryEmit("${source.label} is unavailable in Safe Mode")
            return
        }
        if (settings.value.activeBooru == source && !_exploreState.value.isCrossSearch) return
        sourceSwitchJob?.cancel()
        sourceSwitchJob = viewModelScope.launch {
            val prevSettings = settingsRepo.settingsFlow.first()
            val outgoingKey = searchScopeKey(
                isCrossSearch = _exploreState.value.isCrossSearch,
                booru = prevSettings.activeBooru,
                subreddit = prevSettings.activeSubreddit
            )
            if (!_isDecoySafeMode.value) {
                perSourceQueryTags[outgoingKey] = _exploreState.value.queryTags
            }

            settingsRepo.setActiveBooru(source)
            val incomingKey = searchScopeKey(
                isCrossSearch = false,
                booru = source,
                subreddit = prevSettings.activeSubreddit
            )
            val restoredTags = if (_isDecoySafeMode.value) emptyList() else perSourceQueryTags[incomingKey].orEmpty()
            _exploreState.update {
                it.copy(isCrossSearch = false, posts = emptyList(), queryTags = restoredTags, endReached = false)
            }
            loadPosts(reset = true)
        }
    }

    fun selectSubreddit(subreddit: String) {
        viewModelScope.launch {
            val prevSub = settingsRepo.settingsFlow.first().activeSubreddit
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
        viewModelScope.launch {
            val prevSub = settingsRepo.settingsFlow.first().activeSubreddit
            perSourceQueryTags[searchScopeKey(isCrossSearch = false, booru = BooruSource.REDDIT, subreddit = prevSub)] =
                _exploreState.value.queryTags
            val clean = subreddit.trim().removePrefix("r/").removePrefix("/r/").trim('/')
            settingsRepo.addSavedSubreddit(clean)
            val restoredTags = perSourceQueryTags[
                searchScopeKey(isCrossSearch = false, booru = BooruSource.REDDIT, subreddit = clean)
            ].orEmpty()
            _exploreState.update { it.copy(posts = emptyList(), queryTags = restoredTags, endReached = false) }
            loadPosts(reset = true)
            _snackbarEvents.tryEmit("Added subreddit r/$clean")
        }
    }

    fun removeSavedSubreddit(subreddit: String) {
        viewModelScope.launch {
            settingsRepo.removeSavedSubreddit(subreddit)
        }
    }

    // ==================== TIKTOK REELS VIDEO FEED ====================

    fun loadReels(reset: Boolean = false) {
        val current = _reelsState.value
        if (!reset && (current.isCustomPlaylist || current.isLoading || current.isLoadingMore || current.endReached)) return

        reelsFetchJob?.cancel()
        reelsFetchJob = viewModelScope.launch {
            val nextPage = if (reset) 0 else current.currentPage + 1
            val s = settingsRepo.settingsFlow.first()
            val effectiveBooru = if (_isDecoySafeMode.value &&
                s.activeBooru in setOf(BooruSource.REDGIFS, BooruSource.REDDIT, BooruSource.KEMONO, BooruSource.COOMER)
            ) {
                BooruSource.RULE34
            } else {
                s.activeBooru
            }
            _reelsState.update {
                it.copy(
                    title = "Reels ${effectiveBooru.shortLabel}",
                    isCustomPlaylist = false,
                    isLoading = reset,
                    isLoadingMore = !reset,
                    errorMessage = null
                )
            }
            try {
                val fetched = when (effectiveBooru) {
                    BooruSource.REDGIFS -> redGifsApi.fetchPosts(
                        query = _exploreState.value.displayQuery,
                        sortMode = _exploreState.value.sortMode,
                        page = nextPage,
                        count = 30
                    )
                    BooruSource.REDDIT -> redditApi.fetchPosts(
                        subreddit = s.activeSubreddit,
                        query = _exploreState.value.displayQuery,
                        sortMode = _exploreState.value.sortMode,
                        page = nextPage,
                        videosOnly = true
                    )
                    BooruSource.KEMONO, BooruSource.COOMER -> kemonoApi.fetchPosts(
                        source = effectiveBooru,
                        query = _exploreState.value.displayQuery,
                        sortMode = _exploreState.value.sortMode,
                        mediaFilter = MediaFilter.VIDEOS,
                        page = nextPage
                    )
                    else -> {
                        val baseTags = _exploreState.value.queryTags.toMutableList()
                        val videoTag = if (effectiveBooru == BooruSource.E621) "type:webm" else "video"
                        if (_isDecoySafeMode.value) {
                            baseTags.removeAll { it.lowercase().removePrefix("-").startsWith("rating:") }
                            baseTags.add(0, "rating:safe")
                        }
                        if (baseTags.none { it.equals(videoTag, ignoreCase = true) }) {
                            baseTags.add(if (_isDecoySafeMode.value && effectiveBooru == BooruSource.DANBOORU) 1 else baseTags.size, videoTag)
                        }
                        val finalTags = if (effectiveBooru == BooruSource.DANBOORU) {
                            baseTags.take(2)
                        } else {
                            s.blacklist.forEach { b ->
                                val neg = "-${b.removePrefix("-")}"
                                if (baseTags.none { it.equals(neg, ignoreCase = true) }) baseTags.add(neg)
                            }
                            baseTags
                        }
                        api.fetchPostsForSource(
                            source = effectiveBooru,
                            tags = finalTags.joinToString(" "),
                            page = nextPage,
                            limit = 35,
                            r34UserId = s.userId,
                            r34ApiKey = s.apiKey,
                            gelbooruUserId = s.gelbooruUserId,
                            gelbooruApiKey = s.gelbooruApiKey
                        )
                    }
                }.filter { it.mediaType == MediaType.VIDEO }

                _reelsState.update { prev ->
                    val merged = if (reset) fetched else {
                        val seen = prev.videos.map { it.id }.toHashSet()
                        prev.videos + fetched.filterNot { seen.contains(it.id) }
                    }
                    prev.copy(
                        videos = merged,
                        currentPage = nextPage,
                        isLoading = false,
                        isLoadingMore = false,
                        endReached = fetched.isEmpty()
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _reelsState.update {
                    it.copy(isLoading = false, isLoadingMore = false, errorMessage = e.message)
                }
            }
        }
    }

    fun openReelsPlaylist(posts: List<Post>, title: String): Boolean {
        val videos = posts.filter { it.mediaType == MediaType.VIDEO }
        if (videos.isEmpty()) {
            _snackbarEvents.tryEmit("No videos in this list")
            return false
        }
        reelsFetchJob?.cancel()
        _reelsState.value = ReelsUiState(
            videos = videos,
            title = title,
            isCustomPlaylist = true,
            endReached = true
        )
        return true
    }

    // ==================== FOR YOU & FOLLOWING (100% LOCAL) ====================

    fun loadForYouRecommendations() {
        val favs = favorites.value
        if (favs.isEmpty()) {
            _snackbarEvents.tryEmit("Add a few favorites first to generate your \"For You\" feed!")
            return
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
            _snackbarEvents.tryEmit("Not enough diverse tags in your favorites yet.")
            return
        }
        val chosen = topTags.shuffled().first()
        _snackbarEvents.tryEmit("For You: exploring \"$chosen\"")
        applySearchTags(listOf(chosen))
    }

    fun toggleFollowCreator(source: BooruSource, query: String, label: String) {
        if (_isDecoySafeMode.value) return
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return
        val key = "${source.name}:${cleanQuery.lowercase()}"
        viewModelScope.launch {
            val exists = followedCreators.value.any { it.uniqueKey == key }
            if (exists) {
                dao.deleteFollowedCreator(key)
                _snackbarEvents.tryEmit("Unfollowed \"$label\"")
            } else {
                dao.upsertFollowedCreator(
                    FollowedCreatorEntity(
                        uniqueKey = key,
                        source = source.name,
                        query = cleanQuery,
                        label = label.ifBlank { cleanQuery }
                    )
                )
                _snackbarEvents.tryEmit("Now following \"$label\"")
            }
        }
    }

    fun openFollowedCreator(creator: FollowedCreatorEntity) {
        val src = BooruSource.fromName(creator.source)
        viewModelScope.launch {
            settingsRepo.setActiveBooru(src)
            if (src == BooruSource.REDDIT) {
                settingsRepo.setActiveSubreddit(creator.query)
                _exploreState.update { it.copy(posts = emptyList(), queryTags = emptyList(), endReached = false) }
                loadPosts(reset = true)
            } else {
                applySearchTags(creator.query.split(Regex("\\s+")).filter { it.isNotBlank() })
            }
        }
    }

    fun deleteFollowedCreator(key: String) = viewModelScope.launch {
        if (_isDecoySafeMode.value) return@launch
        dao.deleteFollowedCreator(key)
    }

    fun emitVolumeKey(direction: Int) {
        _volumeKeyEvents.tryEmit(direction)
    }

    fun setDecoySafeMode(enabled: Boolean) {
        _isDecoySafeMode.value = enabled
        if (enabled) {
            // Purge in-memory search caches so private tags never leak when switching sources in Decoy mode
            perSourceQueryTags.clear()
            perDoujinSourceQuery.clear()
            _doujinState.update { it.copy(query = "", items = emptyList(), endReached = false) }
            viewModelScope.launch {
                val active = settingsRepo.settingsFlow.first().activeBooru
                if (active in setOf(BooruSource.REDGIFS, BooruSource.REDDIT, BooruSource.KEMONO, BooruSource.COOMER)) {
                    settingsRepo.setActiveBooru(BooruSource.RULE34)
                }
                _exploreState.update { it.copy(isCrossSearch = false, queryTags = emptyList(), posts = emptyList(), endReached = false) }
                loadPosts(reset = true)
            }
        }
    }

    suspend fun checkForGithubUpdate(): Result<AppReleaseUpdate> {
        val res = appUpdater.checkForUpdate(BuildConfig.VERSION_NAME)
        res.onSuccess { info ->
            _availableUpdate.value = info
            if (info.isNewer && _updateInstallState.value is UpdateInstallState.Error) {
                _updateInstallState.value = UpdateInstallState.Idle
            }
        }
        return res
    }

    fun downloadAndInstallUpdate(update: AppReleaseUpdate) {
        if (_updateInstallState.value is UpdateInstallState.Downloading ||
            _updateInstallState.value is UpdateInstallState.Verifying
        ) return
        viewModelScope.launch {
            val res = appUpdater.downloadAndVerifyUpdate(update) { st ->
                _updateInstallState.value = st
            }
            res.onSuccess { (apkFile, shaVerified) ->
                val outcome = appUpdater.launchApkInstaller(app, apkFile)
                when (outcome) {
                    InstallLaunchOutcome.LAUNCHED -> {
                        _snackbarEvents.tryEmit(
                            if (shaVerified) "SHA-256 verified ✓ Launching installer..."
                            else "Launching Android installer..."
                        )
                    }
                    InstallLaunchOutcome.NEEDS_PERMISSION -> {
                        _snackbarEvents.tryEmit("Enable 'Allow from this source', then tap Install Now.")
                    }
                }
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "Update download error")
            }
        }
    }

    fun launchReadyUpdateInstall(apkFile: File) {
        if (!apkFile.exists()) {
            _updateInstallState.value = UpdateInstallState.Idle
            _snackbarEvents.tryEmit("Cached APK expired — tap Download & Install again.")
            return
        }
        val outcome = appUpdater.launchApkInstaller(app, apkFile)
        if (outcome == InstallLaunchOutcome.NEEDS_PERMISSION) {
            _snackbarEvents.tryEmit("Enable 'Allow from this source', then return and tap Install Now.")
        }
    }

    fun loadDoujins(reset: Boolean = false, isPullToRefresh: Boolean = false, customQuery: String? = null) {
        val current = _doujinState.value
        val targetQuery = customQuery ?: current.query
        if (!reset && (current.isLoading || current.isLoadingMore || current.endReached)) return

        doujinFetchJob?.cancel()
        doujinFetchJob = viewModelScope.launch {
            val nextPage = if (reset) 0 else current.currentPage + 1
            val s = settingsRepo.settingsFlow.first()
            perDoujinSourceQuery[s.activeDoujinSource] = targetQuery
            _doujinState.update {
                it.copy(
                    query = targetQuery,
                    isLoading = reset && !isPullToRefresh,
                    isRefreshing = isPullToRefresh,
                    isLoadingMore = !reset,
                    errorMessage = null,
                    cloudflareUrl = null
                )
            }

            try {
                val fetched = doujinApi.fetchGalleries(
                    source = s.activeDoujinSource,
                    query = targetQuery,
                    language = s.doujinLanguage,
                    sort = s.doujinSort,
                    page = nextPage
                )
                _doujinState.update { prev ->
                    val merged = if (reset) fetched else {
                        val seen = prev.items.map { it.uniqueKey }.toHashSet()
                        prev.items + fetched.filterNot { seen.contains(it.uniqueKey) }
                    }
                    prev.copy(
                        items = merged,
                        currentPage = nextPage,
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        endReached = fetched.isEmpty(),
                        errorMessage = null,
                        cloudflareUrl = null
                    )
                }
            } catch (e: CloudflareChallengeException) {
                _doujinState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        errorMessage = e.message,
                        cloudflareUrl = e.targetUrl
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _doujinState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        errorMessage = e.message ?: "Failed to load mangas"
                    )
                }
            }
        }
    }

    fun ensureDoujinsLoaded() {
        val st = _doujinState.value
        if (st.items.isEmpty() && !st.isLoading && st.errorMessage == null) {
            loadDoujins(reset = true)
        }
    }

    fun setActiveDoujinSource(source: DoujinSource) {
        viewModelScope.launch {
            val prevSource = settingsRepo.settingsFlow.first().activeDoujinSource
            perDoujinSourceQuery[prevSource] = _doujinState.value.query
            settingsRepo.setActiveDoujinSource(source)
            val restoredQuery = perDoujinSourceQuery[source].orEmpty()
            _doujinState.update { it.copy(query = restoredQuery, items = emptyList(), endReached = false) }
            loadDoujins(reset = true, customQuery = restoredQuery)
        }
    }

    fun setDoujinLanguage(language: DoujinLanguage) {
        viewModelScope.launch {
            settingsRepo.setDoujinLanguage(language)
            loadDoujins(reset = true)
        }
    }

    fun setDoujinSort(sort: DoujinSort) {
        viewModelScope.launch {
            settingsRepo.setDoujinSort(sort)
            _doujinState.update { it.copy(items = emptyList(), endReached = false) }
            loadDoujins(reset = true)
        }
    }

    fun setReadingMode(mode: ReadingMode) = viewModelScope.launch {
        settingsRepo.setReadingMode(mode)
    }

    fun setCloudflareWebUrl(url: String) {
        _cloudflareWebUrl.value = url
    }

    fun onCloudflareVerificationDone() {
        viewModelScope.launch {
            doujinApi.resetWebViewSession()
            loadDoujins(reset = true)
            if (_doujinReaderState.value.cloudflareUrl != null) {
                retryOpenDoujin()
            }
        }
    }

    fun openDoujin(summary: DoujinSummary) {
        val savedPage = doujinProgressMap.value[summary.uniqueKey]?.first ?: 0
        _doujinReaderState.value = DoujinReaderUiState(
            summary = summary,
            initialPage = savedPage,
            isLoading = true
        )
        viewModelScope.launch {
            // If downloaded offline, open straight from disk!
            val offlineEntity = dao.getDownloadedDoujin(summary.uniqueKey)
            if (offlineEntity != null) {
                val detail = withContext(Dispatchers.IO) { downloader.loadOfflineDoujinDetail(offlineEntity) }
                if (detail.pages.isNotEmpty()) {
                    _doujinReaderState.update {
                        it.copy(detail = detail, isLoading = false, errorMessage = null, cloudflareUrl = null)
                    }
                    return@launch
                }
            }

            try {
                val detail = doujinApi.fetchDetail(summary)
                _doujinReaderState.update {
                    it.copy(detail = detail, isLoading = false, errorMessage = null, cloudflareUrl = null)
                }
            } catch (e: CloudflareChallengeException) {
                _doujinReaderState.update {
                    it.copy(isLoading = false, errorMessage = e.message, cloudflareUrl = e.targetUrl)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _doujinReaderState.update {
                    it.copy(isLoading = false, errorMessage = e.message ?: "Failed to open manga")
                }
            }
        }
    }

    fun openOfflineDoujin(entity: DownloadedDoujinEntity) {
        val summary = entity.toSummary()
        val savedPage = doujinProgressMap.value[summary.uniqueKey]?.first ?: 0
        _doujinReaderState.value = DoujinReaderUiState(summary = summary, initialPage = savedPage, isLoading = true)
        viewModelScope.launch {
            val detail = withContext(Dispatchers.IO) { downloader.loadOfflineDoujinDetail(entity) }
            _doujinReaderState.update { it.copy(detail = detail, isLoading = false) }
        }
    }

    fun retryOpenDoujin() {
        _doujinReaderState.value.summary?.let { openDoujin(it) }
    }

    suspend fun resolveDoujinPageUrl(rawPageRef: String): String {
        return doujinApi.resolvePageImageUrl(rawPageRef)
    }

    fun saveDoujinProgress(uniqueKey: String, pageIdx: Int, totalPages: Int) {
        viewModelScope.launch {
            dao.upsertDoujinProgress(DoujinProgressEntity(uniqueKey = uniqueKey, lastPage = pageIdx, totalPages = totalPages))
        }
    }

    fun toggleDoujinFavorite(summary: DoujinSummary) {
        viewModelScope.launch {
            if (doujinFavoriteKeys.value.contains(summary.uniqueKey)) {
                dao.deleteDoujinFavorite(summary.uniqueKey)
                _snackbarEvents.tryEmit("Removed manga from favorites")
            } else {
                dao.upsertDoujinFavorite(summary.toFavoriteEntity())
                _snackbarEvents.tryEmit("Added manga to favorites")
            }
        }
    }

    fun downloadDoujinOffline(detail: DoujinDetail) {
        if (_isDecoySafeMode.value) return
        val key = detail.summary.uniqueKey
        if (_activeDownloadTasks.value.containsKey(key)) return

        viewModelScope.launch {
            _snackbarEvents.tryEmit("Downloading \"${detail.summary.title.take(28)}\"...")
            _activeDownloadTasks.update {
                it + (key to DownloadTaskProgress(key, detail.summary.title.take(36), 0, detail.pages.size))
            }
            try {
                val res = downloader.downloadDoujin(detail, doujinApi) { current, total ->
                    _activeDownloadTasks.update {
                        it + (key to DownloadTaskProgress(key, detail.summary.title.take(36), current, total))
                    }
                }
                res.onSuccess { entity ->
                    dao.upsertDownloadedDoujin(entity)
                    _snackbarEvents.tryEmit("Downloaded manga offline (${entity.pageCount} pages)!")
                }.onFailure { err ->
                    _snackbarEvents.tryEmit("Manga download error: ${err.message}")
                }
            } finally {
                _activeDownloadTasks.update { it - key }
            }
        }
    }

    fun deleteOfflineDoujin(entity: DownloadedDoujinEntity) {
        if (_isDecoySafeMode.value) return
        viewModelScope.launch {
            downloader.deleteOfflineDoujin(entity)
            dao.deleteDownloadedDoujin(entity.uniqueKey)
            _snackbarEvents.tryEmit("Deleted offline manga")
        }
    }

    // ==================== SEARCH & AUTOCOMPLETE ====================

    fun applySearchTags(tags: List<String>) {
        val cleaned = tags.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        perSourceQueryTags[searchScopeKey()] = cleaned
        _exploreState.update { it.copy(queryTags = cleaned, endReached = false) }
        if (cleaned.isNotEmpty() && !_isDecoySafeMode.value) {
            viewModelScope.launch {
                dao.upsertSearchHistory(SearchHistoryEntity(query = cleaned.joinToString(" ")))
            }
        }
        loadPosts(reset = true)
    }

    fun searchSingleTag(tag: String) {
        applySearchTags(listOf(tag.trim()))
    }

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
            val suggestions = when (s.activeBooru) {
                BooruSource.REDGIFS -> redGifsApi.fetchAutocomplete(input.trim())
                BooruSource.REDDIT -> redditApi.fetchSubredditAutocomplete(input.trim())
                else -> api.fetchAutocompleteForSource(s.activeBooru, normalized, s.userId, s.apiKey)
            }
            _autocomplete.value = suggestions
            _isLoadingAutocomplete.value = false
        }
    }

    fun clearAutocomplete() {
        autocompleteJob?.cancel()
        _autocomplete.value = emptyList()
        _isLoadingAutocomplete.value = false
    }

    // ==================== VIEWER, FAVORITES & COLLECTIONS ====================

    fun openViewer(posts: List<Post>, index: Int, sourceTitle: String, fromExplore: Boolean) {
        if (posts.isEmpty()) return
        val safeIdx = index.coerceIn(0, posts.lastIndex)
        _viewerContext.value = ViewerContext(
            posts = posts,
            initialIndex = safeIdx,
            sourceTitle = sourceTitle,
            canLoadMoreFromExplore = fromExplore
        )
        recordPostView(posts[safeIdx])
    }

    fun recordPostView(post: Post) {
        if (_isDecoySafeMode.value || !settings.value.recordHistory || post.isLocalFile) return
        viewModelScope.launch {
            dao.upsertViewHistory(post.toViewHistoryEntity())
        }
    }

    fun loadPostDetails(post: Post) {
        if (post.isLocalFile) return
        if (post.booruSource == BooruSource.RULE34) {
            loadCommentsForPost(post.id)
            loadTagCategoriesForPost(post)
        } else if (post.booruSource == BooruSource.DANBOORU) {
            loadDanbooruNotes(post.id)
        }
    }

    private fun loadDanbooruNotes(postId: Long) {
        if (_notesMap.value.containsKey(postId)) return
        viewModelScope.launch {
            val notes = api.fetchDanbooruNotes(postId)
            _notesMap.update { trimMap(it + (postId to notes), maxSize = 80) }
        }
    }

    private fun loadCommentsForPost(postId: Long) {
        if (_commentsMap.value.containsKey(postId)) return
        viewModelScope.launch {
            _loadingCommentsPostId.value = postId
            val s = settings.value
            val comments = api.fetchComments(postId, s.userId, s.apiKey)
            _commentsMap.update { trimMap(it + (postId to comments), maxSize = 80) }
            if (_loadingCommentsPostId.value == postId) {
                _loadingCommentsPostId.value = null
            }
        }
    }

    private fun loadTagCategoriesForPost(post: Post) {
        val currentCache = _tagCategoryCache.value
        val missing = post.tags.filter { !currentCache.containsKey(it) }
        if (missing.isEmpty()) return
        viewModelScope.launch {
            val s = settings.value
            val fetched = api.fetchTagCategories(missing, s.userId, s.apiKey)
            if (fetched.isNotEmpty()) {
                _tagCategoryCache.update { trimMap(it + fetched, maxSize = 600) }
            }
        }
    }

    private fun <K, V> trimMap(map: Map<K, V>, maxSize: Int): Map<K, V> {
        if (map.size <= maxSize) return map
        return map.entries.drop(map.size - maxSize).associate { it.key to it.value }
    }

    fun toggleFavorite(post: Post) {
        if (post.isLocalFile || _isDecoySafeMode.value) return
        viewModelScope.launch {
            val isFav = favoriteIds.value.contains(post.postKey)
            if (isFav) {
                dao.deleteFavorite(post.postKey)
                _snackbarEvents.tryEmit("Removed from favorites")
            } else {
                dao.upsertFavorite(post.toFavoriteEntity())
                _snackbarEvents.tryEmit("Added to favorites")
            }
        }
    }

    fun addMultipleToFavorites(posts: List<Post>) {
        if (_isDecoySafeMode.value) return
        viewModelScope.launch {
            val valid = posts.filterNot { it.isLocalFile }
            valid.forEach { dao.upsertFavorite(it.toFavoriteEntity()) }
            _snackbarEvents.tryEmit("Added ${valid.size} post(s) to favorites")
        }
    }

    fun addMultipleToCollection(posts: List<Post>, collectionId: Long, collectionName: String) {
        if (_isDecoySafeMode.value) return
        viewModelScope.launch {
            val valid = posts.filterNot { it.isLocalFile }
            valid.forEach { post ->
                dao.upsertFavorite(post.toFavoriteEntity())
                dao.addPostToCollection(CollectionPostCrossRef(collectionId = collectionId, postKey = post.postKey))
            }
            _snackbarEvents.tryEmit("Added ${valid.size} post(s) to \"$collectionName\"")
        }
    }

    fun captureVideoSnapshot(post: Post, positionMs: Long) {
        if (_isDecoySafeMode.value) return
        viewModelScope.launch {
            _snackbarEvents.tryEmit("Capturing HD video frame...")
            val res = downloader.saveVideoFrameSnapshot(post, positionMs, settings.value.hideFromGallery)
            res.onSuccess { outcome ->
                dao.upsertDownloadedMedia(outcome.entity)
                _snackbarEvents.tryEmit(outcome.message)
            }.onFailure { err ->
                _snackbarEvents.tryEmit("Snapshot error: ${err.message}")
            }
        }
    }

    fun downloadPost(post: Post) {
        if (_isDecoySafeMode.value || post.isLocalFile || _downloadingPostIds.value.contains(post.postKey)) return
        viewModelScope.launch {
            _downloadingPostIds.update { it + post.postKey }
            try {
                val result = downloader.downloadPost(post, settings.value.hideFromGallery)
                result.onSuccess { outcome ->
                    dao.upsertDownloadedMedia(outcome.entity)
                    _snackbarEvents.tryEmit(outcome.message)
                }.onFailure { err ->
                    _snackbarEvents.tryEmit("Download error: ${err.message}")
                }
            } finally {
                _downloadingPostIds.update { it - post.postKey }
            }
        }
    }

    fun downloadMultiplePosts(posts: List<Post>) {
        if (_isDecoySafeMode.value) return
        val targets = posts.filterNot { it.isLocalFile || _downloadingPostIds.value.contains(it.postKey) }
        if (targets.isEmpty()) return
        val batchKey = "batch_${System.currentTimeMillis()}"
        viewModelScope.launch {
            val hideFromGallery = settingsRepo.settingsFlow.first().hideFromGallery
            _snackbarEvents.tryEmit("Downloading ${targets.size} file(s)...")
            _activeDownloadTasks.update {
                it + (batchKey to DownloadTaskProgress(batchKey, "Batch of ${targets.size} files", 0, targets.size))
            }
            val okCount = AtomicInteger(0)
            val completedCount = AtomicInteger(0)
            val sem = Semaphore(permits = 3)
            try {
                coroutineScope {
                    targets.map { post ->
                        async {
                            sem.withPermit {
                                _downloadingPostIds.update { it + post.postKey }
                                try {
                                    val res = downloader.downloadPost(post, hideFromGallery)
                                    res.onSuccess { outcome ->
                                        dao.upsertDownloadedMedia(outcome.entity)
                                        okCount.incrementAndGet()
                                    }
                                } finally {
                                    _downloadingPostIds.update { it - post.postKey }
                                }
                                val done = completedCount.incrementAndGet()
                                _activeDownloadTasks.update {
                                    it + (batchKey to DownloadTaskProgress(batchKey, "Batch of ${targets.size} files", done, targets.size))
                                }
                            }
                        }
                    }.awaitAll()
                }
                _snackbarEvents.tryEmit("Downloaded ${okCount.get()} / ${targets.size} file(s)")
            } finally {
                _activeDownloadTasks.update { it - batchKey }
            }
        }
    }

    fun syncExistingDownloads() {
        if (_isDecoySafeMode.value) return
        viewModelScope.launch {
            val existingKeys = dao.observeDownloadedMediaKeys().first().toHashSet()
            val discovered = downloader.discoverExistingDownloads()
            discovered.forEach { entity ->
                if (!existingKeys.contains(entity.postKey)) {
                    dao.upsertDownloadedMedia(entity)
                }
            }
        }
    }

    fun deleteDownloadedPost(post: Post) {
        if (_isDecoySafeMode.value) return
        viewModelScope.launch {
            val entity = dao.getDownloadedMediaByKey(post.postKey)
            if (entity != null) {
                downloader.deleteDownloadedMedia(entity)
                dao.deleteDownloadedMedia(post.postKey)
                _snackbarEvents.tryEmit("File deleted")
            } else if (post.isLocalFile) {
                val f = File(post.source.removePrefix("file://"))
                if (f.exists()) f.delete()
                dao.deleteDownloadedMedia(post.postKey)
                _snackbarEvents.tryEmit("File deleted")
            }
        }
    }

    fun createCollection(name: String) {
        if (_isDecoySafeMode.value) return
        val clean = name.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            dao.insertCollection(CollectionEntity(name = clean))
            _snackbarEvents.tryEmit("Created collection \"$clean\"")
        }
    }

    fun deleteCollection(collectionId: Long) {
        if (_isDecoySafeMode.value) return
        viewModelScope.launch {
            dao.deleteCollection(collectionId)
            _snackbarEvents.tryEmit("Collection deleted")
        }
    }

    fun observePostsInCollection(collectionId: Long): Flow<List<Post>> =
        dao.observePostsInCollection(collectionId).map { list -> list.map { it.toPost() } }

    fun observeCollectionIdsForPost(postKey: String): Flow<Set<Long>> =
        dao.observeCollectionIdsForPost(postKey).map { it.toSet() }

    fun togglePostInCollection(post: Post, collectionId: Long, currentlyIn: Boolean) {
        if (post.isLocalFile || _isDecoySafeMode.value) return
        viewModelScope.launch {
            if (currentlyIn) {
                dao.removePostFromCollection(collectionId, post.postKey)
            } else {
                dao.upsertFavorite(post.toFavoriteEntity())
                dao.addPostToCollection(CollectionPostCrossRef(collectionId = collectionId, postKey = post.postKey))
            }
        }
    }

    fun saveSearch(label: String, query: String) {
        if (_isDecoySafeMode.value) return
        val q = query.trim()
        if (q.isBlank()) return
        viewModelScope.launch {
            dao.insertSavedSearch(SavedSearchEntity(label = label.ifBlank { q }, query = q))
            _snackbarEvents.tryEmit("Search saved")
        }
    }

    fun deleteSavedSearch(id: Long) = viewModelScope.launch {
        if (_isDecoySafeMode.value) return@launch
        dao.deleteSavedSearch(id)
    }
    fun deleteSearchHistoryItem(query: String) = viewModelScope.launch {
        if (_isDecoySafeMode.value) return@launch
        dao.deleteSearchHistoryItem(query)
    }
    fun clearSearchHistory() = viewModelScope.launch {
        if (_isDecoySafeMode.value) return@launch
        dao.clearSearchHistory()
        _snackbarEvents.tryEmit("Search history cleared")
    }
    fun clearViewHistory() = viewModelScope.launch {
        if (_isDecoySafeMode.value) return@launch
        dao.clearViewHistory()
        _snackbarEvents.tryEmit("Viewing history cleared")
    }

    suspend fun prepareShareableMedia(post: Post): Result<Pair<Uri, String>> =
        downloader.prepareShareableMedia(post)

    fun importRule34AccountFavorites() {
        if (_isDecoySafeMode.value) return
        val currentSettings = settings.value
        val uid = currentSettings.userId.trim()
        if (uid.isBlank() || currentSettings.apiKey.isBlank()) {
            _snackbarEvents.tryEmit("Configure your User ID and API key in Settings first.")
            return
        }
        if (_isImportingFavorites.value) return

        viewModelScope.launch {
            _isImportingFavorites.value = true
            _snackbarEvents.tryEmit("Importing favorites from account #$uid...")
            var totalImported = 0
            try {
                for (page in 0 until 20) {
                    val batch = api.fetchPosts(
                        tags = "fav:$uid",
                        page = page,
                        limit = 100,
                        userId = uid,
                        apiKey = currentSettings.apiKey
                    )
                    if (batch.isEmpty()) break
                    batch.forEach { post -> dao.upsertFavorite(post.toFavoriteEntity()) }
                    totalImported += batch.size
                    if (batch.size < 100) break
                }
                _snackbarEvents.tryEmit(
                    if (totalImported > 0) "Imported $totalImported favorite(s) from rule34.xxx!"
                    else "No public favorites found on account #$uid."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbarEvents.tryEmit("Favorites import error: ${e.message}")
            } finally {
                _isImportingFavorites.value = false
            }
        }
    }

    // Export / Import Backup
    fun exportBackupToUri(uri: Uri) {
        if (_isDecoySafeMode.value) return
        viewModelScope.launch {
            runCatching {
                val jsonString = backupManager.exportToJson()
                withContext(Dispatchers.IO) {
                    app.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(jsonString.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to write to file")
                }
            }.onSuccess {
                _snackbarEvents.tryEmit("Backup exported successfully!")
            }.onFailure { err ->
                _snackbarEvents.tryEmit("Export error: ${err.message}")
            }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        if (_isDecoySafeMode.value) return
        viewModelScope.launch {
            runCatching {
                val content = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Unable to read file")
                }
                backupManager.importFromJson(content).getOrThrow()
            }.onSuccess { summary ->
                _snackbarEvents.tryEmit(summary)
                loadPosts(reset = true)
            }.onFailure { err ->
                _snackbarEvents.tryEmit("Import error: ${err.message}")
            }
        }
    }

    // Settings mutations
    fun saveApiCredentials(userId: String, apiKey: String, reloadAfter: Boolean = true) {
        if (_isDecoySafeMode.value) return
        viewModelScope.launch {
            settingsRepo.setApiCredentials(userId, apiKey)
            _snackbarEvents.tryEmit("Rule34 credentials saved")
            if (reloadAfter) {
                loadPosts(reset = true)
            }
        }
    }

    fun saveGelbooruCredentials(userId: String, apiKey: String) {
        if (_isDecoySafeMode.value) return
        viewModelScope.launch {
            settingsRepo.setGelbooruCredentials(userId, apiKey)
            _snackbarEvents.tryEmit("Gelbooru credentials saved")
            if (settingsRepo.settingsFlow.first().activeBooru == BooruSource.GELBOORU) {
                loadPosts(reset = true)
            }
        }
    }

    suspend fun testApiConnection(userId: String, apiKey: String): Result<Int> =
        api.testConnection(userId, apiKey)

    fun addBlacklistTag(tag: String) {
        viewModelScope.launch {
            settingsRepo.addBlacklistTag(tag)
            _snackbarEvents.tryEmit("Added \"$tag\" to blacklist")
            loadPosts(reset = true)
        }
    }

    fun removeBlacklistTag(tag: String) {
        viewModelScope.launch {
            settingsRepo.removeBlacklistTag(tag)
            loadPosts(reset = true)
        }
    }

    fun setGridColumns(cols: Int) = viewModelScope.launch { settingsRepo.setGridColumns(cols) }
    fun setLayoutMode(mode: LayoutMode) = viewModelScope.launch { settingsRepo.setLayoutMode(mode) }
    fun setDataSaver(enabled: Boolean) = viewModelScope.launch { settingsRepo.setDataSaver(enabled) }
    fun setAutoPlayVideos(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAutoPlayVideos(enabled) }
    fun setMuteVideosByDefault(enabled: Boolean) = viewModelScope.launch { settingsRepo.setMuteVideosByDefault(enabled) }
    fun setRecordHistory(enabled: Boolean) = viewModelScope.launch { settingsRepo.setRecordHistory(enabled) }
    fun setBiometricLock(enabled: Boolean) = viewModelScope.launch {
        if (_isDecoySafeMode.value) return@launch
        settingsRepo.setBiometricLock(enabled)
    }
    fun setPrivacyScreen(enabled: Boolean) = viewModelScope.launch { settingsRepo.setPrivacyScreen(enabled) }
    fun setHideFromGallery(enabled: Boolean) = viewModelScope.launch { settingsRepo.setHideFromGallery(enabled) }
    fun setShowWebMode(enabled: Boolean) = viewModelScope.launch { settingsRepo.setShowWebMode(enabled) }
    fun setVolumeButtonNav(enabled: Boolean) = viewModelScope.launch { settingsRepo.setVolumeButtonNav(enabled) }
    fun setPanicShakeEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setPanicShakeEnabled(enabled) }
    fun setVaultPins(realPin: String, decoyPin: String, keepExistingDecoyIfBlank: Boolean = false) = viewModelScope.launch {
        if (_isDecoySafeMode.value) return@launch
        settingsRepo.setVaultPins(realPin, decoyPin, keepExistingDecoyIfBlank)
        settingsRepo.clearPinFailures()
        _snackbarEvents.tryEmit(
            if (realPin.isBlank()) "PIN lock disabled" else "PIN codes saved"
        )
    }

    fun recordPinFailure() = viewModelScope.launch {
        settingsRepo.recordPinFailure()
    }

    fun clearPinFailures() = viewModelScope.launch {
        settingsRepo.clearPinFailures()
    }

    fun upgradeLegacyPin(isDecoy: Boolean, plaintextPin: String) = viewModelScope.launch {
        settingsRepo.upgradeLegacyPin(isDecoy, plaintextPin)
    }
    fun setAccentTheme(theme: AccentTheme) = viewModelScope.launch { settingsRepo.setAccentTheme(theme) }
    fun setPureAmoledBlack(enabled: Boolean) = viewModelScope.launch { settingsRepo.setPureAmoledBlack(enabled) }
    fun setGridVideoPreview(enabled: Boolean) = viewModelScope.launch { settingsRepo.setGridVideoPreview(enabled) }
    fun setGridVideoPreviewWifiOnly(enabled: Boolean) = viewModelScope.launch { settingsRepo.setGridVideoPreviewWifiOnly(enabled) }
    fun setUseDohDns(enabled: Boolean) = viewModelScope.launch {
        DohDns.enabled = enabled
        DohDns.clearCache()
        settingsRepo.setUseDohDns(enabled)
        _snackbarEvents.tryEmit(
            if (enabled) "Encrypted DNS (Cloudflare 1.1.1.1 DoH) enabled" else "Switched back to System DNS"
        )
    }

    fun deleteLargestDownloads(limit: Int = 10) {
        if (_isDecoySafeMode.value) return
        viewModelScope.launch {
            val largest = downloadedMedia.value
                .sortedByDescending { it.fileSizeBytes }
                .take(limit)
            if (largest.isEmpty()) {
                _snackbarEvents.tryEmit("No downloaded files to delete")
                return@launch
            }
            var freed = 0L
            largest.forEach { item ->
                downloader.deleteDownloadedMedia(item)
                dao.deleteDownloadedMedia(item.postKey)
                freed += item.fileSizeBytes.coerceAtLeast(0L)
            }
            _snackbarEvents.tryEmit("Deleted ${largest.size} largest file(s) (${freed / (1024 * 1024)} MB freed)")
        }
    }

    fun deleteOldDownloads(olderThanDays: Int = 30) {
        if (_isDecoySafeMode.value) return
        viewModelScope.launch {
            val cutoff = System.currentTimeMillis() - olderThanDays * 24L * 60L * 60L * 1000L
            val oldItems = downloadedMedia.value.filter { it.downloadedAt in 1L..cutoff }
            if (oldItems.isEmpty()) {
                _snackbarEvents.tryEmit("No downloads older than $olderThanDays days")
                return@launch
            }
            oldItems.forEach { item ->
                downloader.deleteDownloadedMedia(item)
                dao.deleteDownloadedMedia(item.postKey)
            }
            _snackbarEvents.tryEmit("Cleaned up ${oldItems.size} file(s) older than $olderThanDays days")
        }
    }

    fun clearAllOfflineDoujins() {
        if (_isDecoySafeMode.value) return
        viewModelScope.launch {
            val all = downloadedDoujins.value
            if (all.isEmpty()) {
                _snackbarEvents.tryEmit("No offline manga to delete")
                return@launch
            }
            all.forEach { entity ->
                downloader.deleteOfflineDoujin(entity)
                dao.deleteDownloadedDoujin(entity.uniqueKey)
            }
            _snackbarEvents.tryEmit("Deleted ${all.size} offline manga(s)")
        }
    }

    fun setDiscreetIcon(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setDiscreetIcon(enabled)
            val pm = app.packageManager
            // Activity-alias names resolve against the manifest namespace (com.r34browser.app),
            // even in debug builds where applicationId has a ".debug" suffix.
            val defaultAlias = ComponentName(app.packageName, "com.r34browser.app.DefaultLauncherAlias")
            val discreetAlias = ComponentName(app.packageName, "com.r34browser.app.DiscreetLauncherAlias")

            pm.setComponentEnabledSetting(
                if (enabled) discreetAlias else defaultAlias,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            pm.setComponentEnabledSetting(
                if (enabled) defaultAlias else discreetAlias,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
            _snackbarEvents.tryEmit(
                if (enabled) "Discreet \"Notes\" icon enabled (launcher may take 2-3s to refresh)"
                else "Restored \"LewdBox\" icon"
            )
        }
    }

    fun setDefaultMinScore(score: Int) = viewModelScope.launch {
        settingsRepo.setDefaultMinScore(score)
        loadPosts(reset = true)
    }

    fun refreshCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            val dirs = listOf(
                File(app.cacheDir, "coil_media_cache"),
                File(app.cacheDir, "comic_hd_cache"),
                File(app.cacheDir, "shared_media"),
                File(app.cacheDir, "updates")
            )
            val bytes = dirs.sumOf { dir ->
                if (dir.exists()) dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L
            }
            _cacheSizeBytes.value = bytes
        }
    }

    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    fun clearMediaCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                app.imageLoader.memoryCache?.clear()
                app.imageLoader.diskCache?.clear()
                File(app.cacheDir, "comic_hd_cache").deleteRecursively()
                File(app.cacheDir, "shared_media").deleteRecursively()
                File(app.cacheDir, "updates").deleteRecursively()
            }
            refreshCacheSize()
            _snackbarEvents.tryEmit("Media cache cleared")
        }
    }

    fun showMessage(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }
}
