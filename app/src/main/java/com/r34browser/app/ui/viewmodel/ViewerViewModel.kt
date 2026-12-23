package com.r34browser.app.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r34browser.app.data.local.CollectionEntity
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.model.PostComment
import com.r34browser.app.data.model.PostNote
import com.r34browser.app.data.model.TagCategory
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.data.prefs.SettingsRepository
import com.r34browser.app.data.repository.ApiCredentials
import com.r34browser.app.data.repository.BooruRepository
import com.r34browser.app.data.repository.LibraryRepository
import com.r34browser.app.data.session.VaultSessionManager
import com.r34browser.app.ui.AppEvents
import com.r34browser.app.ui.ViewerContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/**
 * Owns full-screen Viewer state: active post pager context, comments, Danbooru notes,
 * tag categories, view history recording, and single-post actions.
 */
class ViewerViewModel(
    private val booruRepository: BooruRepository,
    private val libraryRepository: LibraryRepository,
    private val settingsRepo: SettingsRepository,
    private val vaultSession: VaultSessionManager,
    private val appEvents: AppEvents,
    val okHttpClient: OkHttpClient
) : ViewModel() {

    val settings: StateFlow<AppSettings> = vaultSession.effectiveSettings
    val isDecoySafeMode: StateFlow<Boolean> = vaultSession.isDecoySafeMode
    val volumeKeyEvents: SharedFlow<Int> = appEvents.volumeKeyEvents

    private val _viewerContext = MutableStateFlow(ViewerContext())
    val viewerContext: StateFlow<ViewerContext> = _viewerContext.asStateFlow()

    private val _commentsMap = MutableStateFlow<Map<String, List<PostComment>>>(emptyMap())
    val commentsMap: StateFlow<Map<String, List<PostComment>>> = _commentsMap.asStateFlow()

    private val _notesMap = MutableStateFlow<Map<String, List<PostNote>>>(emptyMap())
    val notesMap: StateFlow<Map<String, List<PostNote>>> = _notesMap.asStateFlow()

    private val _loadingCommentsPostKey = MutableStateFlow<String?>(null)
    val loadingCommentsPostKey: StateFlow<String?> = _loadingCommentsPostKey.asStateFlow()

    val tagCategoryCache: StateFlow<Map<String, TagCategory>> = booruRepository.tagCategoryCache

    val favoriteIds: StateFlow<Set<String>> = libraryRepository.observeFavoriteKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val downloadingPostIds: StateFlow<Set<String>> = libraryRepository.downloadingPostIds

    val downloadedPostIds: StateFlow<Set<String>> = libraryRepository.observeDownloadedMediaKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val collections: StateFlow<List<CollectionEntity>> = libraryRepository.observeCollections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            vaultSession.sessionPurgeEvents.collect {
                _viewerContext.value = ViewerContext()
                _commentsMap.value = emptyMap()
                _notesMap.value = emptyMap()
                _loadingCommentsPostKey.value = null
            }
        }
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

    fun syncExplorePosts(posts: List<Post>) {
        if (_viewerContext.value.canLoadMoreFromExplore && posts.isNotEmpty()) {
            _viewerContext.update { vc -> vc.copy(posts = posts) }
        }
    }

    fun recordPostView(post: Post) {
        if (isDecoySafeMode.value || !settings.value.recordHistory || post.isLocalFile) return
        viewModelScope.launch { libraryRepository.recordPostView(post) }
    }

    fun loadPostDetails(post: Post) {
        if (post.isLocalFile) return
        if (post.booruSource == BooruSource.RULE34) {
            loadCommentsForPost(post)
            loadTagCategoriesForPost(post)
        } else if (post.booruSource == BooruSource.DANBOORU) {
            loadDanbooruNotes(post)
        }
    }

    private fun loadDanbooruNotes(post: Post) {
        val key = post.postKey
        if (_notesMap.value.containsKey(key)) return
        viewModelScope.launch {
            val notes = booruRepository.fetchDanbooruNotes(post.id)
            _notesMap.update { trimMap(it + (key to notes), maxSize = 80) }
        }
    }

    private fun loadCommentsForPost(post: Post) {
        val key = post.postKey
        if (_commentsMap.value.containsKey(key)) return
        viewModelScope.launch {
            _loadingCommentsPostKey.value = key
            val persisted = vaultSession.persistedSettings.value ?: AppSettings()
            val comments = booruRepository.fetchComments(post.id, ApiCredentials.from(persisted))
            _commentsMap.update { trimMap(it + (key to comments), maxSize = 80) }
            if (_loadingCommentsPostKey.value == key) {
                _loadingCommentsPostKey.value = null
            }
        }
    }

    private fun loadTagCategoriesForPost(post: Post) {
        val currentCache = tagCategoryCache.value
        val missing = post.tags.filter { !currentCache.containsKey(it) }
        if (missing.isEmpty()) return
        viewModelScope.launch {
            val persisted = vaultSession.persistedSettings.value ?: AppSettings()
            val fetched = booruRepository.fetchTagCategories(missing, ApiCredentials.from(persisted))
            booruRepository.mergeTagCategories(fetched)
        }
    }

    fun observeCollectionIdsForPost(postKey: String): Flow<Set<Long>> =
        if (isDecoySafeMode.value) flowOf(emptySet())
        else libraryRepository.observeCollectionIdsForPost(postKey)

    fun toggleFavorite(post: Post) {
        if (post.isLocalFile || isDecoySafeMode.value) return
        viewModelScope.launch {
            val added = libraryRepository.toggleFavorite(post)
            appEvents.showMessage(if (added) "Added to favorites" else "Removed from favorites")
        }
    }

    fun togglePostInCollection(post: Post, collectionId: Long, currentlyIn: Boolean) {
        if (post.isLocalFile || isDecoySafeMode.value) return
        viewModelScope.launch { libraryRepository.togglePostInCollection(post, collectionId, currentlyIn) }
    }

    fun createCollection(name: String) {
        if (isDecoySafeMode.value) return
        val clean = name.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            libraryRepository.createCollection(clean)
            appEvents.showMessage("Created collection \"$clean\"")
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

    fun deleteDownloadedPost(post: Post) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            if (libraryRepository.deleteDownloadedPost(post)) {
                appEvents.showMessage("File deleted")
            }
        }
    }

    suspend fun prepareShareableMedia(post: Post): Result<Pair<Uri, String>> =
        libraryRepository.prepareShareableMedia(post)

    fun toggleFollowCreator(source: BooruSource, query: String, label: String) {
        if (isDecoySafeMode.value) return
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return
        viewModelScope.launch {
            val followed = libraryRepository.toggleFollowCreator(source, cleanQuery, label)
            appEvents.showMessage(if (followed) "Now following \"$label\"" else "Unfollowed \"$label\"")
        }
    }

    fun addBlacklistTag(tag: String) {
        val clean = tag.trim().lowercase().removePrefix("-")
        if (clean.isBlank()) return
        if (isDecoySafeMode.value) {
            vaultSession.updateDecoySettings { cur ->
                if (cur.blacklist.any { it.equals(clean, ignoreCase = true) }) cur
                else cur.copy(blacklist = cur.blacklist + clean)
            }
            appEvents.showMessage("Added \"$clean\" to blacklist")
            appEvents.requestExploreReload()
            return
        }
        viewModelScope.launch {
            settingsRepo.addBlacklistTag(clean)
            appEvents.showMessage("Added \"$clean\" to blacklist")
            appEvents.requestExploreReload()
        }
    }

    fun showMessage(msg: String) = appEvents.showMessage(msg)

    private fun <K, V> trimMap(map: Map<K, V>, maxSize: Int): Map<K, V> {
        if (map.size <= maxSize) return map
        return map.entries.drop(map.size - maxSize).associate { it.key to it.value }
    }
}
