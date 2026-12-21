package com.r34browser.app.ui

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.imageLoader
import com.r34browser.app.R34Application
import com.r34browser.app.data.api.MissingAuthException
import com.r34browser.app.data.local.CollectionEntity
import com.r34browser.app.data.local.CollectionPostCrossRef
import com.r34browser.app.data.local.SavedSearchEntity
import com.r34browser.app.data.local.SearchHistoryEntity
import com.r34browser.app.data.local.toFavoriteEntity
import com.r34browser.app.data.local.toPost
import com.r34browser.app.data.local.toViewHistoryEntity
import com.r34browser.app.data.model.AccentTheme
import com.r34browser.app.data.model.LayoutMode
import com.r34browser.app.data.model.MediaFilter
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.model.PostComment
import com.r34browser.app.data.model.SortMode
import com.r34browser.app.data.model.TagCategory
import com.r34browser.app.data.model.TagSuggestion
import com.r34browser.app.data.prefs.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ExploreUiState(
    val queryTags: List<String> = emptyList(),
    val sortMode: SortMode = SortMode.RECENT,
    val mediaFilter: MediaFilter = MediaFilter.ALL,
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
}

data class ViewerContext(
    val posts: List<Post> = emptyList(),
    val initialIndex: Int = 0,
    val sourceTitle: String = "Explorer",
    val canLoadMoreFromExplore: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as R34Application
    private val api = app.apiClient
    private val dao = app.database.appDao()
    private val settingsRepo = app.settingsRepository
    private val downloader = app.mediaDownloader
    private val backupManager = app.backupManager

    val okHttpClient = app.okHttpClient

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _exploreState = MutableStateFlow(ExploreUiState())
    val exploreState: StateFlow<ExploreUiState> = _exploreState.asStateFlow()

    private val _autocomplete = MutableStateFlow<List<TagSuggestion>>(emptyList())
    val autocomplete: StateFlow<List<TagSuggestion>> = _autocomplete.asStateFlow()

    private val _isLoadingAutocomplete = MutableStateFlow(false)
    val isLoadingAutocomplete: StateFlow<Boolean> = _isLoadingAutocomplete.asStateFlow()

    private val _viewerContext = MutableStateFlow(ViewerContext())
    val viewerContext: StateFlow<ViewerContext> = _viewerContext.asStateFlow()

    private val _commentsMap = MutableStateFlow<Map<Long, List<PostComment>>>(emptyMap())
    val commentsMap: StateFlow<Map<Long, List<PostComment>>> = _commentsMap.asStateFlow()

    private val _loadingCommentsPostId = MutableStateFlow<Long?>(null)
    val loadingCommentsPostId: StateFlow<Long?> = _loadingCommentsPostId.asStateFlow()

    private val _tagCategoryCache = MutableStateFlow<Map<String, TagCategory>>(emptyMap())
    val tagCategoryCache: StateFlow<Map<String, TagCategory>> = _tagCategoryCache.asStateFlow()

    private val _downloadingPostIds = MutableStateFlow<Set<Long>>(emptySet())
    val downloadingPostIds: StateFlow<Set<Long>> = _downloadingPostIds.asStateFlow()

    private val _downloadedPostIds = MutableStateFlow<Set<Long>>(emptySet())
    val downloadedPostIds: StateFlow<Set<Long>> = _downloadedPostIds.asStateFlow()

    private val _privateDownloads = MutableStateFlow<List<Post>>(emptyList())
    val privateDownloads: StateFlow<List<Post>> = _privateDownloads.asStateFlow()

    private val _isImportingFavorites = MutableStateFlow(false)
    val isImportingFavorites: StateFlow<Boolean> = _isImportingFavorites.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    val favorites: StateFlow<List<Post>> = dao.observeFavorites()
        .map { list -> list.map { it.toPost() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteIds: StateFlow<Set<Long>> = dao.observeFavoriteIds()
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

    private var autocompleteJob: Job? = null
    private var fetchJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepo.settingsFlow.first()
            loadPosts(reset = true)
            refreshCacheSize()
            refreshLocalDownloads()
        }
    }

    private fun buildEffectiveTags(state: ExploreUiState, currentSettings: AppSettings): String {
        val parts = mutableListOf<String>()
        parts.addAll(state.queryTags.filter { it.isNotBlank() })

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
            val currentSettings = settings.value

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
                val effectiveTags = buildEffectiveTags(_exploreState.value, currentSettings)
                val fetched = api.fetchPosts(
                    tags = effectiveTags,
                    page = nextPage,
                    limit = 40,
                    userId = currentSettings.userId,
                    apiKey = currentSettings.apiKey
                )

                _exploreState.update { prev ->
                    val merged = if (reset) {
                        fetched
                    } else {
                        val existingIds = prev.posts.map { it.id }.toHashSet()
                        prev.posts + fetched.filterNot { existingIds.contains(it.id) }
                    }
                    prev.copy(
                        posts = merged,
                        currentPage = nextPage,
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        endReached = fetched.size < 20,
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
            } catch (e: Exception) {
                _exploreState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        errorMessage = e.message ?: "Erreur réseau inconnue"
                    )
                }
            }
        }
    }

    fun applySearchTags(tags: List<String>) {
        val cleaned = tags.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        _exploreState.update { it.copy(queryTags = cleaned, endReached = false) }
        if (cleaned.isNotEmpty()) {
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
            val suggestions = api.fetchAutocomplete(normalized, s.userId, s.apiKey)
            _autocomplete.value = suggestions
            _isLoadingAutocomplete.value = false
        }
    }

    fun clearAutocomplete() {
        autocompleteJob?.cancel()
        _autocomplete.value = emptyList()
        _isLoadingAutocomplete.value = false
    }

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
        if (!settings.value.recordHistory || post.isLocalFile) return
        viewModelScope.launch {
            dao.upsertViewHistory(post.toViewHistoryEntity())
        }
    }

    fun loadPostDetails(post: Post) {
        if (post.isLocalFile) return
        loadCommentsForPost(post.id)
        loadTagCategoriesForPost(post)
    }

    private fun loadCommentsForPost(postId: Long) {
        if (_commentsMap.value.containsKey(postId)) return
        viewModelScope.launch {
            _loadingCommentsPostId.value = postId
            val s = settings.value
            val comments = api.fetchComments(postId, s.userId, s.apiKey)
            _commentsMap.update { it + (postId to comments) }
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
                _tagCategoryCache.update { it + fetched }
            }
        }
    }

    fun toggleFavorite(post: Post) {
        if (post.isLocalFile) return
        viewModelScope.launch {
            val isFav = favoriteIds.value.contains(post.id)
            if (isFav) {
                dao.deleteFavorite(post.id)
                _snackbarEvents.tryEmit("Retiré des favoris")
            } else {
                dao.upsertFavorite(post.toFavoriteEntity())
                _snackbarEvents.tryEmit("Ajouté aux favoris")
            }
        }
    }

    fun addMultipleToFavorites(posts: List<Post>) {
        viewModelScope.launch {
            val valid = posts.filterNot { it.isLocalFile }
            valid.forEach { dao.upsertFavorite(it.toFavoriteEntity()) }
            _snackbarEvents.tryEmit("${valid.size} post(s) ajouté(s) aux favoris")
        }
    }

    fun downloadMultiplePosts(posts: List<Post>) {
        val targets = posts.filterNot { it.isLocalFile || _downloadingPostIds.value.contains(it.id) }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            _snackbarEvents.tryEmit("Téléchargement de ${targets.size} fichier(s)...")
            var okCount = 0
            targets.forEach { post ->
                _downloadingPostIds.update { it + post.id }
                val res = downloader.downloadPost(post, settings.value.hideFromGallery)
                _downloadingPostIds.update { it - post.id }
                if (res.isSuccess) {
                    okCount++
                    _downloadedPostIds.update { it + post.id }
                }
            }
            refreshLocalDownloads()
            _snackbarEvents.tryEmit("$okCount / ${targets.size} fichier(s) téléchargé(s)")
        }
    }

    fun createCollection(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            dao.insertCollection(CollectionEntity(name = clean))
            _snackbarEvents.tryEmit("Collection \"$clean\" créée")
        }
    }

    fun deleteCollection(collectionId: Long) {
        viewModelScope.launch {
            dao.deleteCollection(collectionId)
            _snackbarEvents.tryEmit("Collection supprimée")
        }
    }

    fun observePostsInCollection(collectionId: Long): Flow<List<Post>> {
        return dao.observePostsInCollection(collectionId).map { list -> list.map { it.toPost() } }
    }

    fun observeCollectionIdsForPost(postId: Long): Flow<Set<Long>> {
        return dao.observeCollectionIdsForPost(postId).map { it.toSet() }
    }

    fun togglePostInCollection(post: Post, collectionId: Long, currentlyIn: Boolean) {
        if (post.isLocalFile) return
        viewModelScope.launch {
            if (currentlyIn) {
                dao.removePostFromCollection(collectionId, post.id)
            } else {
                dao.upsertFavorite(post.toFavoriteEntity())
                dao.addPostToCollection(CollectionPostCrossRef(collectionId = collectionId, postId = post.id))
            }
        }
    }

    fun saveSearch(label: String, query: String) {
        val q = query.trim()
        if (q.isBlank()) return
        viewModelScope.launch {
            dao.insertSavedSearch(SavedSearchEntity(label = label.ifBlank { q }, query = q))
            _snackbarEvents.tryEmit("Recherche sauvegardée")
        }
    }

    fun deleteSavedSearch(id: Long) {
        viewModelScope.launch { dao.deleteSavedSearch(id) }
    }

    fun deleteSearchHistoryItem(query: String) {
        viewModelScope.launch { dao.deleteSearchHistoryItem(query) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            dao.clearSearchHistory()
            _snackbarEvents.tryEmit("Historique de recherche effacé")
        }
    }

    fun clearViewHistory() {
        viewModelScope.launch {
            dao.clearViewHistory()
            _snackbarEvents.tryEmit("Historique de navigation effacé")
        }
    }

    fun downloadPost(post: Post) {
        if (post.isLocalFile || _downloadingPostIds.value.contains(post.id)) return
        viewModelScope.launch {
            _downloadingPostIds.update { it + post.id }
            val result = downloader.downloadPost(post, settings.value.hideFromGallery)
            _downloadingPostIds.update { it - post.id }
            result.onSuccess { msg ->
                _downloadedPostIds.update { it + post.id }
                refreshLocalDownloads()
                _snackbarEvents.tryEmit(msg)
            }.onFailure { err ->
                _snackbarEvents.tryEmit("Erreur téléchargement : ${err.message}")
            }
        }
    }

    fun refreshLocalDownloads() {
        viewModelScope.launch {
            _privateDownloads.value = downloader.listPrivateDownloadsAsPosts()
            _downloadedPostIds.value = downloader.scanDownloadedPostIds()
        }
    }

    fun deletePrivateDownload(post: Post) {
        viewModelScope.launch {
            if (downloader.deletePrivateFile(post)) {
                refreshLocalDownloads()
                _snackbarEvents.tryEmit("Fichier privé supprimé")
            }
        }
    }

    suspend fun prepareShareableMedia(post: Post): Result<Pair<Uri, String>> {
        return downloader.prepareShareableMedia(post)
    }

    fun importRule34AccountFavorites() {
        val currentSettings = settings.value
        val uid = currentSettings.userId.trim()
        if (uid.isBlank() || currentSettings.apiKey.isBlank()) {
            _snackbarEvents.tryEmit("Configure d'abord ton User ID et ta clé API dans Réglages.")
            return
        }
        if (_isImportingFavorites.value) return

        viewModelScope.launch {
            _isImportingFavorites.value = true
            _snackbarEvents.tryEmit("Importation des favoris du compte #$uid...")
            var totalImported = 0
            try {
                for (page in 0 until 4) {
                    val batch = api.fetchPosts(
                        tags = "fav:$uid",
                        page = page,
                        limit = 100,
                        userId = uid,
                        apiKey = currentSettings.apiKey
                    )
                    if (batch.isEmpty()) break
                    batch.forEach { post ->
                        dao.upsertFavorite(post.toFavoriteEntity())
                    }
                    totalImported += batch.size
                    if (batch.size < 100) break
                }
                _snackbarEvents.tryEmit(
                    if (totalImported > 0) "$totalImported favori(s) importé(s) depuis rule34.xxx !"
                    else "Aucun favori public trouvé sur le compte #$uid."
                )
            } catch (e: Exception) {
                _snackbarEvents.tryEmit("Erreur import favoris : ${e.message}")
            } finally {
                _isImportingFavorites.value = false
            }
        }
    }

    // Export / Import Backup
    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val jsonString = backupManager.exportToJson()
                withContext(Dispatchers.IO) {
                    app.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(jsonString.toByteArray(Charsets.UTF_8))
                    } ?: error("Impossible d'écrire dans le fichier")
                }
            }.onSuccess {
                _snackbarEvents.tryEmit("Sauvegarde exportée avec succès !")
            }.onFailure { err ->
                _snackbarEvents.tryEmit("Erreur export : ${err.message}")
            }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val content = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Fichier illisible")
                }
                backupManager.importFromJson(content).getOrThrow()
            }.onSuccess { summary ->
                _snackbarEvents.tryEmit(summary)
                loadPosts(reset = true)
            }.onFailure { err ->
                _snackbarEvents.tryEmit("Erreur import : ${err.message}")
            }
        }
    }

    // Settings mutations
    fun saveApiCredentials(userId: String, apiKey: String, reloadAfter: Boolean = true) {
        viewModelScope.launch {
            settingsRepo.setApiCredentials(userId, apiKey)
            _snackbarEvents.tryEmit("Identifiants API enregistrés")
            if (reloadAfter) {
                delay(120)
                loadPosts(reset = true)
            }
        }
    }

    suspend fun testApiConnection(userId: String, apiKey: String): Result<Int> {
        return api.testConnection(userId, apiKey)
    }

    fun addBlacklistTag(tag: String) {
        viewModelScope.launch {
            settingsRepo.addBlacklistTag(tag)
            _snackbarEvents.tryEmit("Tag \"$tag\" ajouté à la blacklist")
            delay(100)
            loadPosts(reset = true)
        }
    }

    fun removeBlacklistTag(tag: String) {
        viewModelScope.launch {
            settingsRepo.removeBlacklistTag(tag)
            delay(100)
            loadPosts(reset = true)
        }
    }

    fun setGridColumns(cols: Int) = viewModelScope.launch { settingsRepo.setGridColumns(cols) }
    fun setLayoutMode(mode: LayoutMode) = viewModelScope.launch { settingsRepo.setLayoutMode(mode) }
    fun setDataSaver(enabled: Boolean) = viewModelScope.launch { settingsRepo.setDataSaver(enabled) }
    fun setAutoPlayVideos(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAutoPlayVideos(enabled) }
    fun setMuteVideosByDefault(enabled: Boolean) = viewModelScope.launch { settingsRepo.setMuteVideosByDefault(enabled) }
    fun setRecordHistory(enabled: Boolean) = viewModelScope.launch { settingsRepo.setRecordHistory(enabled) }
    fun setBiometricLock(enabled: Boolean) = viewModelScope.launch { settingsRepo.setBiometricLock(enabled) }
    fun setPrivacyScreen(enabled: Boolean) = viewModelScope.launch { settingsRepo.setPrivacyScreen(enabled) }
    fun setHideFromGallery(enabled: Boolean) = viewModelScope.launch { settingsRepo.setHideFromGallery(enabled) }
    fun setAccentTheme(theme: AccentTheme) = viewModelScope.launch { settingsRepo.setAccentTheme(theme) }
    fun setPureAmoledBlack(enabled: Boolean) = viewModelScope.launch { settingsRepo.setPureAmoledBlack(enabled) }

    fun setDiscreetIcon(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setDiscreetIcon(enabled)
            val pm = app.packageManager
            val defaultAlias = ComponentName(app.packageName, "${app.packageName}.DefaultLauncherAlias")
            val discreetAlias = ComponentName(app.packageName, "${app.packageName}.DiscreetLauncherAlias")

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
                if (enabled) "Icône discrète « Notes » activée (le lanceur Samsung met 2-3s à se rafraîchir)"
                else "Icône « R34 Browser » restaurée"
            )
        }
    }

    fun setDefaultMinScore(score: Int) = viewModelScope.launch {
        settingsRepo.setDefaultMinScore(score)
        delay(100)
        loadPosts(reset = true)
    }

    fun refreshCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            val dirs = listOf(
                File(app.cacheDir, "coil_media_cache"),
                File(app.cacheDir, "comic_hd_cache"),
                File(app.cacheDir, "shared_media")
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
            }
            refreshCacheSize()
            _snackbarEvents.tryEmit("Cache média vidé")
        }
    }

    fun showMessage(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }
}
