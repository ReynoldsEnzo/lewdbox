package com.r34browser.app.data.repository

import android.net.Uri
import androidx.room.withTransaction
import com.r34browser.app.data.download.DownloadOutcome
import com.r34browser.app.data.download.MediaDownloader
import com.r34browser.app.data.local.AppDatabase
import com.r34browser.app.data.local.CollectionEntity
import com.r34browser.app.data.local.CollectionPostCrossRef
import com.r34browser.app.data.local.DownloadedMediaEntity
import com.r34browser.app.data.local.FollowedCreatorEntity
import com.r34browser.app.data.local.SavedSearchEntity
import com.r34browser.app.data.local.SearchHistoryEntity
import com.r34browser.app.data.local.toFavoriteEntity
import com.r34browser.app.data.local.toPost
import com.r34browser.app.data.local.toViewHistoryEntity
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.DownloadTaskProgress
import com.r34browser.app.data.model.Post
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * Owns local Room library state (favorites, collections, history, saved searches,
 * followed creators) plus single/batch media downloads and shared download progress.
 */
class LibraryRepository(
    private val database: AppDatabase,
    private val downloader: MediaDownloader,
    private val booruRepository: BooruRepository
) {
    private val dao = database.appDao()

    private val _downloadingPostIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingPostIds: StateFlow<Set<String>> = _downloadingPostIds.asStateFlow()

    private val _activeDownloadTasks = MutableStateFlow<Map<String, DownloadTaskProgress>>(emptyMap())
    val activeDownloadTasksFlow: Flow<List<DownloadTaskProgress>> =
        _activeDownloadTasks.map { it.values.toList() }

    private val _isImportingFavorites = MutableStateFlow(false)
    val isImportingFavorites: StateFlow<Boolean> = _isImportingFavorites.asStateFlow()

    // Reactive Room observers
    fun observeFavorites(): Flow<List<Post>> = dao.observeFavorites().map { list -> list.map { it.toPost() } }
    fun observeFavoriteKeys(): Flow<Set<String>> = dao.observeFavoriteKeys().map { it.toSet() }
    fun observeCollections(): Flow<List<CollectionEntity>> = dao.observeCollections()
    fun observeSavedSearches(): Flow<List<SavedSearchEntity>> = dao.observeSavedSearches()
    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>> = dao.observeSearchHistory()
    fun observeViewHistory(): Flow<List<Post>> = dao.observeViewHistory().map { list -> list.map { it.toPost() } }
    fun observeDownloadedMedia(): Flow<List<DownloadedMediaEntity>> = dao.observeDownloadedMedia()
    fun observeDownloadedMediaKeys(): Flow<Set<String>> = dao.observeDownloadedMediaKeys().map { it.toSet() }
    fun observeFollowedCreators(): Flow<List<FollowedCreatorEntity>> = dao.observeFollowedCreators()
    fun observePostsInCollection(collectionId: Long): Flow<List<Post>> =
        dao.observePostsInCollection(collectionId).map { list -> list.map { it.toPost() } }
    fun observeCollectionIdsForPost(postKey: String): Flow<Set<Long>> =
        dao.observeCollectionIdsForPost(postKey).map { it.toSet() }

    fun isTaskActive(key: String): Boolean = _activeDownloadTasks.value.containsKey(key)

    fun updateActiveTask(progress: DownloadTaskProgress) {
        _activeDownloadTasks.update { it + (progress.key to progress) }
    }

    fun removeActiveTask(key: String) {
        _activeDownloadTasks.update { it - key }
    }

    suspend fun toggleFavorite(post: Post): Boolean {
        val existingKeys = dao.getAllFavoriteKeys().toSet()
        return if (existingKeys.contains(post.postKey)) {
            dao.deleteFavorite(post.postKey)
            false
        } else {
            dao.upsertFavorite(post.toFavoriteEntity())
            true
        }
    }

    suspend fun addMultipleToFavorites(posts: List<Post>): Int {
        val valid = posts.filterNot { it.isLocalFile }
        if (valid.isEmpty()) return 0
        database.withTransaction {
            valid.forEach { dao.upsertFavorite(it.toFavoriteEntity()) }
        }
        return valid.size
    }

    suspend fun addMultipleToCollection(posts: List<Post>, collectionId: Long): Int {
        val valid = posts.filterNot { it.isLocalFile }
        if (valid.isEmpty()) return 0
        database.withTransaction {
            valid.forEach { post ->
                dao.upsertFavorite(post.toFavoriteEntity())
                dao.addPostToCollection(CollectionPostCrossRef(collectionId = collectionId, postKey = post.postKey))
            }
        }
        return valid.size
    }

    suspend fun togglePostInCollection(post: Post, collectionId: Long, currentlyIn: Boolean) {
        if (currentlyIn) {
            dao.removePostFromCollection(collectionId, post.postKey)
        } else {
            database.withTransaction {
                dao.upsertFavorite(post.toFavoriteEntity())
                dao.addPostToCollection(CollectionPostCrossRef(collectionId = collectionId, postKey = post.postKey))
            }
        }
    }

    suspend fun createCollection(name: String) {
        dao.insertCollection(CollectionEntity(name = name))
    }

    suspend fun deleteCollection(collectionId: Long) {
        dao.deleteCollection(collectionId)
    }

    suspend fun saveSearch(label: String, query: String) {
        dao.insertSavedSearch(SavedSearchEntity(label = label.ifBlank { query }, query = query))
    }

    suspend fun deleteSavedSearch(id: Long) = dao.deleteSavedSearch(id)
    suspend fun recordSearchHistory(query: String) = dao.upsertSearchHistory(SearchHistoryEntity(query = query))
    suspend fun deleteSearchHistoryItem(query: String) = dao.deleteSearchHistoryItem(query)
    suspend fun clearSearchHistory() = dao.clearSearchHistory()

    suspend fun recordPostView(post: Post) = dao.upsertViewHistory(post.toViewHistoryEntity())
    suspend fun clearViewHistory() = dao.clearViewHistory()

    suspend fun toggleFollowCreator(source: BooruSource, query: String, label: String): Boolean {
        val key = "${source.name}:${query.lowercase()}"
        val exists = dao.getAllFollowedCreators().any { it.uniqueKey == key }
        return if (exists) {
            dao.deleteFollowedCreator(key)
            false
        } else {
            dao.upsertFollowedCreator(
                FollowedCreatorEntity(
                    uniqueKey = key,
                    source = source.name,
                    query = query,
                    label = label.ifBlank { query }
                )
            )
            true
        }
    }

    suspend fun deleteFollowedCreator(key: String) = dao.deleteFollowedCreator(key)

    suspend fun downloadPost(post: Post, hideFromGallery: Boolean): Result<DownloadOutcome>? {
        if (post.isLocalFile || _downloadingPostIds.value.contains(post.postKey)) return null
        _downloadingPostIds.update { it + post.postKey }
        return try {
            val result = downloader.downloadPost(post, hideFromGallery)
            result.onSuccess { outcome -> dao.upsertDownloadedMedia(outcome.entity) }
            result
        } finally {
            _downloadingPostIds.update { it - post.postKey }
        }
    }

    suspend fun downloadMultiplePosts(posts: List<Post>, hideFromGallery: Boolean): Pair<Int, Int> {
        val targets = posts.filterNot { it.isLocalFile || _downloadingPostIds.value.contains(it.postKey) }
        if (targets.isEmpty()) return 0 to 0
        val batchKey = "batch_${System.currentTimeMillis()}"
        updateActiveTask(DownloadTaskProgress(batchKey, "Batch of ${targets.size} files", 0, targets.size))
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
                            updateActiveTask(
                                DownloadTaskProgress(batchKey, "Batch of ${targets.size} files", done, targets.size)
                            )
                        }
                    }
                }.awaitAll()
            }
            return okCount.get() to targets.size
        } finally {
            removeActiveTask(batchKey)
        }
    }

    suspend fun captureVideoSnapshot(post: Post, positionMs: Long, hideFromGallery: Boolean): Result<DownloadOutcome> {
        val res = downloader.saveVideoFrameSnapshot(post, positionMs, hideFromGallery)
        res.onSuccess { outcome -> dao.upsertDownloadedMedia(outcome.entity) }
        return res
    }

    suspend fun syncExistingDownloads() {
        val existing = dao.observeDownloadedMedia().first()
        val existingKeys = existing.mapTo(HashSet()) { it.postKey }
        val existingUris = existing.mapNotNullTo(HashSet()) { it.localUri.takeIf { u -> u.isNotBlank() } }
        val existingPaths = existing.mapNotNullTo(HashSet()) { it.localPath.takeIf { p -> p.isNotBlank() } }
        val discovered = downloader.discoverExistingDownloads()
        val toInsert = discovered.filterNot { item ->
            existingKeys.contains(item.postKey) ||
                (item.localUri.isNotBlank() && existingUris.contains(item.localUri)) ||
                (item.localPath.isNotBlank() && existingPaths.contains(item.localPath))
        }
        if (toInsert.isNotEmpty()) {
            database.withTransaction {
                toInsert.forEach { dao.upsertDownloadedMedia(it) }
            }
        }
    }

    suspend fun deleteDownloadedPost(post: Post): Boolean {
        val entity = dao.getDownloadedMediaByKey(post.postKey)
        return if (entity != null) {
            downloader.deleteDownloadedMedia(entity)
            dao.deleteDownloadedMedia(post.postKey)
            true
        } else if (post.isLocalFile) {
            val localPath = if (post.source.startsWith("file://")) {
                Uri.parse(post.source).path.orEmpty()
            } else {
                post.source
            }
            val f = File(localPath)
            if (f.exists()) f.delete()
            dao.deleteDownloadedMedia(post.postKey)
            true
        } else {
            false
        }
    }

    suspend fun deleteLargestDownloads(limit: Int = 10): Pair<Int, Long> {
        val largest = dao.observeDownloadedMedia().first()
            .sortedByDescending { it.fileSizeBytes }
            .take(limit)
        if (largest.isEmpty()) return 0 to 0L
        var freed = 0L
        largest.forEach { item ->
            downloader.deleteDownloadedMedia(item)
            dao.deleteDownloadedMedia(item.postKey)
            freed += item.fileSizeBytes.coerceAtLeast(0L)
        }
        return largest.size to freed
    }

    suspend fun deleteOldDownloads(olderThanDays: Int = 30): Int {
        val cutoff = System.currentTimeMillis() - olderThanDays * 24L * 60L * 60L * 1000L
        val oldItems = dao.observeDownloadedMedia().first().filter { it.downloadedAt in 1L..cutoff }
        if (oldItems.isEmpty()) return 0
        oldItems.forEach { item ->
            downloader.deleteDownloadedMedia(item)
            dao.deleteDownloadedMedia(item.postKey)
        }
        return oldItems.size
    }

    suspend fun prepareShareableMedia(post: Post): Result<Pair<Uri, String>> =
        downloader.prepareShareableMedia(post)

    suspend fun importRule34AccountFavorites(userId: String, apiKey: String): Result<Int> {
        if (_isImportingFavorites.value) return Result.success(0)
        _isImportingFavorites.value = true
        var totalImported = 0
        return try {
            for (page in 0 until 20) {
                val batch = booruRepository.fetchRule34FavoritesPage(
                    userId = userId,
                    apiKey = apiKey,
                    page = page,
                    limit = 100
                )
                if (batch.isEmpty()) break
                database.withTransaction {
                    batch.forEach { post -> dao.upsertFavorite(post.toFavoriteEntity()) }
                }
                totalImported += batch.size
                if (batch.size < 100) break
            }
            Result.success(totalImported)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            _isImportingFavorites.value = false
        }
    }
}
