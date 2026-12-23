package com.r34browser.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.MediaType
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.model.SortMode
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.data.repository.ApiCredentials
import com.r34browser.app.data.repository.BooruRepository
import com.r34browser.app.data.repository.LibraryRepository
import com.r34browser.app.data.session.VaultSessionManager
import com.r34browser.app.ui.AppEvents
import com.r34browser.app.ui.ReelsUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/**
 * Owns TikTok-style Reels video feeds and custom favorite/collection video playlists.
 */
class ReelsViewModel(
    private val booruRepository: BooruRepository,
    private val libraryRepository: LibraryRepository,
    private val vaultSession: VaultSessionManager,
    private val appEvents: AppEvents,
    val okHttpClient: OkHttpClient
) : ViewModel() {

    val settings: StateFlow<AppSettings> = vaultSession.effectiveSettings
    val isDecoySafeMode: StateFlow<Boolean> = vaultSession.isDecoySafeMode
    val volumeKeyEvents: SharedFlow<Int> = appEvents.volumeKeyEvents

    private val _reelsState = MutableStateFlow(ReelsUiState())
    val reelsState: StateFlow<ReelsUiState> = _reelsState.asStateFlow()

    val favoriteIds: StateFlow<Set<String>> = libraryRepository.observeFavoriteKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val downloadingPostIds: StateFlow<Set<String>> = libraryRepository.downloadingPostIds

    val downloadedPostIds: StateFlow<Set<String>> = libraryRepository.observeDownloadedMediaKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private var reelsFetchJob: Job? = null
    private var activeQueryTags: List<String> = emptyList()
    private var activeDisplayQuery: String = ""
    private var activeSortMode: SortMode = SortMode.TOP_SCORE

    init {
        viewModelScope.launch {
            vaultSession.sessionPurgeEvents.collect {
                reelsFetchJob?.cancel()
                activeQueryTags = emptyList()
                activeDisplayQuery = ""
                _reelsState.value = ReelsUiState()
            }
        }
    }

    fun openSourceReels(queryTags: List<String>, displayQuery: String, sortMode: SortMode) {
        activeQueryTags = queryTags
        activeDisplayQuery = displayQuery
        activeSortMode = sortMode
        loadReels(reset = true)
    }

    fun loadReels(reset: Boolean = false) {
        val current = _reelsState.value
        if (!reset && (current.isCustomPlaylist || current.isLoading || current.isLoadingMore || current.endReached)) return

        reelsFetchJob?.cancel()
        reelsFetchJob = viewModelScope.launch {
            val nextPage = if (reset) 0 else current.currentPage + 1
            val isDecoy = isDecoySafeMode.value
            val persisted = vaultSession.currentPersistedSettings()
            val s = if (isDecoy) vaultSession.currentDecoySettings() else persisted
            val effectiveBooru = if (isDecoy && s.activeBooru in AppSettings.DECOY_UNSUPPORTED_SOURCES) {
                BooruSource.DANBOORU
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
                val fetched = booruRepository.fetchReelsPage(
                    queryTags = activeQueryTags,
                    displayQuery = activeDisplayQuery,
                    sortMode = activeSortMode,
                    effectiveSettings = s,
                    credentials = ApiCredentials.from(persisted),
                    isDecoySafeMode = isDecoy,
                    page = nextPage
                )
                _reelsState.update { prev ->
                    val merged = if (reset) fetched else {
                        val seen = prev.videos.map { it.postKey }.toHashSet()
                        prev.videos + fetched.filterNot { seen.contains(it.postKey) }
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
            appEvents.showMessage("No videos in this list")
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

    fun captureVideoSnapshot(post: Post, positionMs: Long) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            appEvents.showMessage("Capturing HD video frame...")
            val res = libraryRepository.captureVideoSnapshot(post, positionMs, settings.value.hideFromGallery)
            res.onSuccess { outcome -> appEvents.showMessage(outcome.message) }
                .onFailure { err -> appEvents.showMessage("Snapshot error: ${err.message}") }
        }
    }
}
