package com.r34browser.app.data.backup

import com.r34browser.app.data.local.AppDao
import com.r34browser.app.data.local.CollectionEntity
import com.r34browser.app.data.local.CollectionPostCrossRef
import com.r34browser.app.data.local.FavoritePostEntity
import com.r34browser.app.data.local.SavedSearchEntity
import com.r34browser.app.data.prefs.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupFavorite(
    val id: Long,
    val previewUrl: String,
    val sampleUrl: String,
    val fileUrl: String,
    val width: Int,
    val height: Int,
    val owner: String = "",
    val rating: String = "explicit",
    val score: Int = 0,
    val tags: String = "",
    val source: String = "",
    val savedAt: Long = 0L
)

@Serializable
data class BackupCollection(
    val name: String,
    val postIds: List<Long>
)

@Serializable
data class BackupSavedSearch(
    val label: String,
    val query: String
)

@Serializable
data class AppBackupPayload(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val favorites: List<BackupFavorite> = emptyList(),
    val collections: List<BackupCollection> = emptyList(),
    val savedSearches: List<BackupSavedSearch> = emptyList(),
    val blacklist: List<String> = emptyList()
)

class BackupManager(
    private val dao: AppDao,
    private val settingsRepository: SettingsRepository
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportToJson(): String {
        val favs = dao.observeFavorites().first()
        val cols = dao.observeCollections().first()
        val saved = dao.observeSavedSearches().first()
        val settings = settingsRepository.settingsFlow.first()

        val backupCols = cols.map { col ->
            val posts = dao.observePostsInCollection(col.id).first()
            BackupCollection(name = col.name, postIds = posts.map { it.id })
        }

        val payload = AppBackupPayload(
            favorites = favs.map {
                BackupFavorite(
                    id = it.id,
                    previewUrl = it.previewUrl,
                    sampleUrl = it.sampleUrl,
                    fileUrl = it.fileUrl,
                    width = it.width,
                    height = it.height,
                    owner = it.owner,
                    rating = it.rating,
                    score = it.score,
                    tags = it.tags,
                    source = it.source,
                    savedAt = it.savedAt
                )
            },
            collections = backupCols,
            savedSearches = saved.map { BackupSavedSearch(it.label, it.query) },
            blacklist = settings.blacklist
        )
        return json.encodeToString(payload)
    }

    suspend fun importFromJson(rawJson: String): Result<String> = runCatching {
        val payload = json.decodeFromString(AppBackupPayload.serializer(), rawJson)

        payload.favorites.forEach { fav ->
            dao.upsertFavorite(
                FavoritePostEntity(
                    id = fav.id,
                    previewUrl = fav.previewUrl,
                    sampleUrl = fav.sampleUrl,
                    fileUrl = fav.fileUrl,
                    width = fav.width,
                    height = fav.height,
                    owner = fav.owner,
                    rating = fav.rating,
                    score = fav.score,
                    tags = fav.tags,
                    source = fav.source,
                    savedAt = if (fav.savedAt > 0L) fav.savedAt else System.currentTimeMillis()
                )
            )
        }

        val existingCollections = dao.observeCollections().first()
        val favIdSet = dao.observeFavoriteIds().first().toSet()

        payload.collections.forEach { bCol ->
            val existing = existingCollections.find { it.name.equals(bCol.name, ignoreCase = true) }
            val colId = existing?.id ?: dao.insertCollection(CollectionEntity(name = bCol.name))
            bCol.postIds.forEach { postId ->
                if (favIdSet.contains(postId)) {
                    dao.addPostToCollection(CollectionPostCrossRef(collectionId = colId, postId = postId))
                }
            }
        }

        val existingSearches = dao.observeSavedSearches().first().map { it.query.lowercase() }.toSet()
        payload.savedSearches.forEach { s ->
            if (!existingSearches.contains(s.query.lowercase())) {
                dao.insertSavedSearch(SavedSearchEntity(label = s.label, query = s.query))
            }
        }

        if (payload.blacklist.isNotEmpty()) {
            val currentBlacklist = settingsRepository.settingsFlow.first().blacklist
            settingsRepository.setBlacklist((currentBlacklist + payload.blacklist).distinct())
        }

        "Imported: ${payload.favorites.size} favorites, ${payload.collections.size} collections, ${payload.savedSearches.size} saved searches"
    }
}
