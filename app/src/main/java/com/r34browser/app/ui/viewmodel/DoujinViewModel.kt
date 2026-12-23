package com.r34browser.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r34browser.app.data.api.CloudflareChallengeException
import com.r34browser.app.data.local.DownloadedDoujinEntity
import com.r34browser.app.data.local.toSummary
import com.r34browser.app.data.model.DoujinDetail
import com.r34browser.app.data.model.DoujinLanguage
import com.r34browser.app.data.model.DoujinSort
import com.r34browser.app.data.model.DoujinSource
import com.r34browser.app.data.model.DoujinSummary
import com.r34browser.app.data.model.DownloadTaskProgress
import com.r34browser.app.data.model.ReadingMode
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.data.prefs.SettingsRepository
import com.r34browser.app.data.repository.DoujinRepository
import com.r34browser.app.data.repository.LibraryRepository
import com.r34browser.app.data.session.VaultSessionManager
import com.r34browser.app.ui.AppEvents
import com.r34browser.app.ui.DoujinBrowseState
import com.r34browser.app.ui.DoujinReaderUiState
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
import java.util.concurrent.ConcurrentHashMap

/**
 * Owns multi-source manga/doujinshi browsing, reader state, offline chapter downloads,
 * reading progress, favorites, and Cloudflare verification flow.
 */
class DoujinViewModel(
    private val doujinRepository: DoujinRepository,
    libraryRepository: LibraryRepository,
    private val settingsRepo: SettingsRepository,
    private val vaultSession: VaultSessionManager,
    private val appEvents: AppEvents
) : ViewModel() {

    val settings: StateFlow<AppSettings> = vaultSession.effectiveSettings
    val isDecoySafeMode: StateFlow<Boolean> = vaultSession.isDecoySafeMode
    val volumeKeyEvents: SharedFlow<Int> = appEvents.volumeKeyEvents

    private val _doujinState = MutableStateFlow(DoujinBrowseState())
    val doujinState: StateFlow<DoujinBrowseState> = _doujinState.asStateFlow()

    private val _doujinReaderState = MutableStateFlow(DoujinReaderUiState())
    val doujinReaderState: StateFlow<DoujinReaderUiState> = _doujinReaderState.asStateFlow()

    private val _cloudflareWebUrl = MutableStateFlow("https://nhentai.net/")
    val cloudflareWebUrl: StateFlow<String> = _cloudflareWebUrl.asStateFlow()

    val doujinFavoriteKeys: StateFlow<Set<String>> = doujinRepository.observeDoujinFavoriteKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val downloadedDoujinKeys: StateFlow<Set<String>> = doujinRepository.observeDownloadedDoujinKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val doujinProgressMap: StateFlow<Map<String, Pair<Int, Int>>> = doujinRepository.observeDoujinProgressMap()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val activeDownloadTasks: StateFlow<List<DownloadTaskProgress>> = libraryRepository.activeDownloadTasksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var doujinFetchJob: Job? = null
    private val perDoujinSourceQuery = ConcurrentHashMap<DoujinSource, String>()

    init {
        viewModelScope.launch {
            vaultSession.sessionPurgeEvents.collect {
                doujinFetchJob?.cancel()
                perDoujinSourceQuery.clear()
                _doujinState.value = DoujinBrowseState()
                _doujinReaderState.value = DoujinReaderUiState()
                _cloudflareWebUrl.value = "https://nhentai.net/"
            }
        }
    }

    fun loadDoujins(reset: Boolean = false, isPullToRefresh: Boolean = false, customQuery: String? = null) {
        if (isDecoySafeMode.value) return
        val current = _doujinState.value
        val targetQuery = customQuery ?: current.query
        if (!reset && (current.isLoading || current.isLoadingMore || current.endReached)) return

        doujinFetchJob?.cancel()
        doujinFetchJob = viewModelScope.launch {
            val nextPage = if (reset) 0 else current.currentPage + 1
            val s = vaultSession.currentPersistedSettings()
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
                val fetched = doujinRepository.fetchGalleries(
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
        if (isDecoySafeMode.value) return
        val st = _doujinState.value
        if (st.items.isEmpty() && !st.isLoading && st.errorMessage == null) {
            loadDoujins(reset = true)
        }
    }

    fun setActiveDoujinSource(source: DoujinSource) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            val prevSource = vaultSession.currentPersistedSettings().activeDoujinSource
            perDoujinSourceQuery[prevSource] = _doujinState.value.query
            settingsRepo.setActiveDoujinSource(source)
            val restoredQuery = perDoujinSourceQuery[source].orEmpty()
            _doujinState.update { it.copy(query = restoredQuery, items = emptyList(), endReached = false) }
            loadDoujins(reset = true, customQuery = restoredQuery)
        }
    }

    fun setDoujinLanguage(language: DoujinLanguage) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            settingsRepo.setDoujinLanguage(language)
            loadDoujins(reset = true)
        }
    }

    fun setDoujinSort(sort: DoujinSort) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            settingsRepo.setDoujinSort(sort)
            _doujinState.update { it.copy(items = emptyList(), endReached = false) }
            loadDoujins(reset = true)
        }
    }

    fun setReadingMode(mode: ReadingMode) {
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { it.copy(readingMode = mode) }
            return
        }
        viewModelScope.launch { settingsRepo.setReadingMode(mode) }
    }

    fun setCloudflareWebUrl(url: String) {
        if (isDecoySafeMode.value) return
        _cloudflareWebUrl.value = url
    }

    fun onCloudflareVerificationDone() {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            doujinRepository.resetWebViewSession()
            loadDoujins(reset = true)
            if (_doujinReaderState.value.cloudflareUrl != null) {
                retryOpenDoujin()
            }
        }
    }

    fun openDoujin(summary: DoujinSummary) {
        if (isDecoySafeMode.value) return
        val savedPage = doujinProgressMap.value[summary.uniqueKey]?.first ?: 0
        _doujinReaderState.value = DoujinReaderUiState(
            summary = summary,
            initialPage = savedPage,
            isLoading = true
        )
        viewModelScope.launch {
            try {
                val detail = doujinRepository.loadDetailPreferOffline(summary)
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
        if (isDecoySafeMode.value) return
        val summary = entity.toSummary()
        val savedPage = doujinProgressMap.value[summary.uniqueKey]?.first ?: 0
        _doujinReaderState.value = DoujinReaderUiState(summary = summary, initialPage = savedPage, isLoading = true)
        viewModelScope.launch {
            val detail = doujinRepository.loadOfflineDetail(entity)
            _doujinReaderState.update { it.copy(detail = detail, isLoading = false) }
        }
    }

    fun retryOpenDoujin() {
        if (isDecoySafeMode.value) return
        _doujinReaderState.value.summary?.let { openDoujin(it) }
    }

    suspend fun resolveDoujinPageUrl(rawPageRef: String): String {
        if (isDecoySafeMode.value) return ""
        return doujinRepository.resolvePageImageUrl(rawPageRef)
    }

    fun saveDoujinProgress(uniqueKey: String, pageIdx: Int, totalPages: Int) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch { doujinRepository.saveProgress(uniqueKey, pageIdx, totalPages) }
    }

    fun toggleDoujinFavorite(summary: DoujinSummary) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            val added = doujinRepository.toggleFavorite(summary)
            appEvents.showMessage(if (added) "Added manga to favorites" else "Removed manga from favorites")
        }
    }

    fun downloadDoujinOffline(detail: DoujinDetail) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            appEvents.showMessage("Downloading \"${detail.summary.title.take(28)}\"...")
            val res = doujinRepository.downloadDoujinOffline(detail) ?: return@launch
            res.onSuccess { entity ->
                appEvents.showMessage("Downloaded manga offline (${entity.pageCount} pages)!")
            }.onFailure { err ->
                appEvents.showMessage("Manga download error: ${err.message}")
            }
        }
    }
}
