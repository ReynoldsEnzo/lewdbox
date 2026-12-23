package com.r34browser.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.r34browser.app.data.local.CollectionEntity
import com.r34browser.app.data.model.DoujinSummary
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.data.repository.DoujinRepository
import com.r34browser.app.data.repository.LibraryRepository
import com.r34browser.app.data.session.VaultSessionManager
import com.r34browser.app.ui.AppEvents
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Owns Favorites, Manga Favorites, Collections, View History, and R34 account favorites import.
 */
class LibraryViewModel(
    private val libraryRepository: LibraryRepository,
    doujinRepository: DoujinRepository,
    private val vaultSession: VaultSessionManager,
    private val appEvents: AppEvents
) : ViewModel() {

    val settings: StateFlow<AppSettings> = vaultSession.effectiveSettings
    val isDecoySafeMode: StateFlow<Boolean> = vaultSession.isDecoySafeMode
    val isImportingFavorites: StateFlow<Boolean> = libraryRepository.isImportingFavorites

    val favorites: StateFlow<List<Post>> = libraryRepository.observeFavorites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteIds: StateFlow<Set<String>> = libraryRepository.observeFavoriteKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val downloadedIds: StateFlow<Set<String>> = libraryRepository.observeDownloadedMediaKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val doujinFavorites: StateFlow<List<DoujinSummary>> = doujinRepository.observeDoujinFavorites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedDoujinKeys: StateFlow<Set<String>> = doujinRepository.observeDownloadedDoujinKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val doujinProgressMap: StateFlow<Map<String, Pair<Int, Int>>> = doujinRepository.observeDoujinProgressMap()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val collections: StateFlow<List<CollectionEntity>> = libraryRepository.observeCollections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val viewHistory: StateFlow<List<Post>> = libraryRepository.observeViewHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun observePostsInCollection(collectionId: Long): Flow<List<Post>> =
        if (isDecoySafeMode.value) flowOf(emptyList())
        else libraryRepository.observePostsInCollection(collectionId)

    fun createCollection(name: String) {
        if (isDecoySafeMode.value) return
        val clean = name.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            libraryRepository.createCollection(clean)
            appEvents.showMessage("Created collection \"$clean\"")
        }
    }

    fun deleteCollection(collectionId: Long) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            libraryRepository.deleteCollection(collectionId)
            appEvents.showMessage("Collection deleted")
        }
    }

    fun downloadCollectionPosts(posts: List<Post>) {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            val hideFromGallery = vaultSession.currentPersistedSettings().hideFromGallery
            val eligibleCount = posts.count { !it.isLocalFile && !libraryRepository.downloadingPostIds.value.contains(it.postKey) }
            if (eligibleCount == 0) return@launch
            appEvents.showMessage("Downloading $eligibleCount file(s)...")
            val (ok, total) = libraryRepository.downloadMultiplePosts(posts, hideFromGallery)
            if (total > 0) {
                appEvents.showMessage("Downloaded $ok / $total file(s)")
            }
        }
    }

    fun importRule34AccountFavorites() {
        if (isDecoySafeMode.value) return
        val currentSettings = vaultSession.persistedSettings.value ?: return
        val uid = currentSettings.userId.trim()
        if (uid.isBlank() || currentSettings.apiKey.isBlank()) {
            appEvents.showMessage("Configure your User ID and API key in Settings first.")
            return
        }
        if (isImportingFavorites.value) return
        viewModelScope.launch {
            appEvents.showMessage("Importing favorites from account #$uid...")
            val res = libraryRepository.importRule34AccountFavorites(uid, currentSettings.apiKey)
            res.onSuccess { count ->
                appEvents.showMessage(
                    if (count > 0) "Imported $count favorite(s) from rule34.xxx!"
                    else "No public favorites found on account #$uid."
                )
            }.onFailure { err ->
                appEvents.showMessage("Favorites import error: ${err.message}")
            }
        }
    }

    fun clearViewHistory() {
        if (isDecoySafeMode.value) return
        viewModelScope.launch {
            libraryRepository.clearViewHistory()
            appEvents.showMessage("Viewing history cleared")
        }
    }
}
