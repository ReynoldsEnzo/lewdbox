package com.r34browser.app.data.repository

import com.r34browser.app.data.api.DoujinApiClient
import com.r34browser.app.data.download.MediaDownloader
import com.r34browser.app.data.local.AppDatabase
import com.r34browser.app.data.local.DoujinProgressEntity
import com.r34browser.app.data.local.DownloadedDoujinEntity
import com.r34browser.app.data.local.toFavoriteEntity
import com.r34browser.app.data.local.toSummary
import com.r34browser.app.data.model.DoujinDetail
import com.r34browser.app.data.model.DoujinLanguage
import com.r34browser.app.data.model.DoujinSort
import com.r34browser.app.data.model.DoujinSource
import com.r34browser.app.data.model.DoujinSummary
import com.r34browser.app.data.model.DownloadTaskProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Encapsulates multi-source manga/doujinshi browsing, offline chapter storage,
 * reading progress, favorites, and Cloudflare WebView session resets.
 */
class DoujinRepository(
    private val doujinApi: DoujinApiClient,
    database: AppDatabase,
    private val downloader: MediaDownloader,
    private val libraryRepository: LibraryRepository
) {
    private val dao = database.appDao()

    fun observeDoujinFavorites(): Flow<List<DoujinSummary>> =
        dao.observeDoujinFavorites().map { list -> list.map { it.toSummary() } }

    fun observeDoujinFavoriteKeys(): Flow<Set<String>> =
        dao.observeDoujinFavoriteKeys().map { it.toSet() }

    fun observeDownloadedDoujins(): Flow<List<DownloadedDoujinEntity>> =
        dao.observeDownloadedDoujins()

    fun observeDownloadedDoujinKeys(): Flow<Set<String>> =
        dao.observeDownloadedDoujinKeys().map { it.toSet() }

    fun observeDoujinProgressMap(): Flow<Map<String, Pair<Int, Int>>> =
        dao.observeDoujinProgress().map { list -> list.associate { it.uniqueKey to (it.lastPage to it.totalPages) } }

    suspend fun fetchGalleries(
        source: DoujinSource,
        query: String,
        language: DoujinLanguage,
        sort: DoujinSort,
        page: Int
    ): List<DoujinSummary> = doujinApi.fetchGalleries(source, query, language, sort, page)

    suspend fun loadDetailPreferOffline(summary: DoujinSummary): DoujinDetail {
        val offlineEntity = dao.getDownloadedDoujin(summary.uniqueKey)
        if (offlineEntity != null) {
            val detail = withContext(Dispatchers.IO) { downloader.loadOfflineDoujinDetail(offlineEntity) }
            if (detail.pages.isNotEmpty()) return detail
        }
        return doujinApi.fetchDetail(summary)
    }

    suspend fun loadOfflineDetail(entity: DownloadedDoujinEntity): DoujinDetail =
        withContext(Dispatchers.IO) { downloader.loadOfflineDoujinDetail(entity) }

    suspend fun resolvePageImageUrl(rawPageRef: String): String =
        doujinApi.resolvePageImageUrl(rawPageRef)

    suspend fun resetWebViewSession() = doujinApi.resetWebViewSession()

    suspend fun saveProgress(uniqueKey: String, pageIdx: Int, totalPages: Int) {
        dao.upsertDoujinProgress(
            DoujinProgressEntity(uniqueKey = uniqueKey, lastPage = pageIdx, totalPages = totalPages)
        )
    }

    suspend fun toggleFavorite(summary: DoujinSummary): Boolean {
        val isFav = dao.observeDoujinFavoriteKeys().first().contains(summary.uniqueKey)
        return if (isFav) {
            dao.deleteDoujinFavorite(summary.uniqueKey)
            false
        } else {
            dao.upsertDoujinFavorite(summary.toFavoriteEntity())
            true
        }
    }

    suspend fun downloadDoujinOffline(detail: DoujinDetail): Result<DownloadedDoujinEntity>? {
        val key = detail.summary.uniqueKey
        if (libraryRepository.isTaskActive(key)) return null
        val shortTitle = detail.summary.title.take(36)
        libraryRepository.updateActiveTask(DownloadTaskProgress(key, shortTitle, 0, detail.pages.size))
        return try {
            val res = downloader.downloadDoujin(detail, doujinApi) { current, total ->
                libraryRepository.updateActiveTask(DownloadTaskProgress(key, shortTitle, current, total))
            }
            res.onSuccess { entity -> dao.upsertDownloadedDoujin(entity) }
            res
        } finally {
            libraryRepository.removeActiveTask(key)
        }
    }

    suspend fun deleteOfflineDoujin(entity: DownloadedDoujinEntity) {
        downloader.deleteOfflineDoujin(entity)
        dao.deleteDownloadedDoujin(entity.uniqueKey)
    }

    suspend fun clearAllOfflineDoujins(): Int {
        val all = dao.observeDownloadedDoujins().first()
        if (all.isEmpty()) return 0
        all.forEach { entity ->
            downloader.deleteOfflineDoujin(entity)
            dao.deleteDownloadedDoujin(entity.uniqueKey)
        }
        return all.size
    }
}
