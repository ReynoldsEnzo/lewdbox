package com.r34browser.app.data.backup

import androidx.room.withTransaction
import com.r34browser.app.data.local.AppDatabase
import com.r34browser.app.data.local.CollectionEntity
import com.r34browser.app.data.local.CollectionPostCrossRef
import com.r34browser.app.data.local.DoujinFavoriteEntity
import com.r34browser.app.data.local.DoujinProgressEntity
import com.r34browser.app.data.local.FavoritePostEntity
import com.r34browser.app.data.local.FollowedCreatorEntity
import com.r34browser.app.data.local.SavedSearchEntity
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.SearchPreset
import com.r34browser.app.data.prefs.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupFavorite(
    val id: Long,
    val previewUrl: String = "",
    val sampleUrl: String = "",
    val fileUrl: String,
    val width: Int = 0,
    val height: Int = 0,
    val owner: String = "",
    val rating: String = "explicit",
    val score: Int = 0,
    val tags: String = "",
    val source: String = "",
    val savedAt: Long = 0L,
    val booruSource: String = BooruSource.RULE34.name
)

@Serializable
data class BackupCollection(
    val name: String,
    val postIds: List<Long> = emptyList(),
    val postKeys: List<String> = emptyList()
)

@Serializable
data class BackupSavedSearch(
    val label: String,
    val query: String
)

@Serializable
data class BackupDoujinFavorite(
    val uniqueKey: String,
    val id: String,
    val source: String,
    val title: String,
    val coverUrl: String,
    val pageCount: Int = 0,
    val language: String = "",
    val tags: String = "",
    val token: String = "",
    val savedAt: Long = 0L
)

@Serializable
data class BackupDoujinProgress(
    val uniqueKey: String,
    val lastPage: Int,
    val totalPages: Int,
    val updatedAt: Long = 0L
)

@Serializable
data class BackupFollowedCreator(
    val uniqueKey: String,
    val source: String,
    val query: String,
    val label: String,
    val createdAt: Long = 0L
)

@Serializable
data class AppBackupPayload(
    val version: Int = 3,
    val exportedAt: Long = System.currentTimeMillis(),
    val favorites: List<BackupFavorite> = emptyList(),
    val collections: List<BackupCollection> = emptyList(),
    val savedSearches: List<BackupSavedSearch> = emptyList(),
    val doujinFavorites: List<BackupDoujinFavorite> = emptyList(),
    val doujinProgress: List<BackupDoujinProgress> = emptyList(),
    val followedCreators: List<BackupFollowedCreator> = emptyList(),
    val savedSubreddits: List<String> = emptyList(),
    val searchPresets: List<SearchPreset> = emptyList(),
    val blacklist: List<String> = emptyList()
)

class BackupManager(
    private val database: AppDatabase,
    private val settingsRepository: SettingsRepository
) {
    private val dao = database.appDao()
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportToJson(): String {
        val (favs, backupCols, saved, doujinFavs, doujinProg, followed) = database.withTransaction {
            val f = dao.getAllFavorites()
            val cols = dao.getAllCollections()
            val s = dao.getAllSavedSearches()
            val df = dao.getAllDoujinFavorites()
            val dp = dao.getAllDoujinProgress()
            val fc = dao.getAllFollowedCreators()
            val bCols = cols.map { col ->
                val postKeys = dao.getPostKeysInCollection(col.id)
                val postIds = postKeys.mapNotNull { it.substringAfter(':').toLongOrNull() }
                BackupCollection(name = col.name, postIds = postIds, postKeys = postKeys)
            }
            BackupDbSnapshot(f, bCols, s, df, dp, fc)
        }
        val settings = settingsRepository.settingsFlow.first()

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
                    savedAt = it.savedAt,
                    booruSource = it.booruSource
                )
            },
            collections = backupCols,
            savedSearches = saved.map { BackupSavedSearch(it.label, it.query) },
            doujinFavorites = doujinFavs.map {
                BackupDoujinFavorite(
                    uniqueKey = it.uniqueKey,
                    id = it.id,
                    source = it.source,
                    title = it.title,
                    coverUrl = it.coverUrl,
                    pageCount = it.pageCount,
                    language = it.language,
                    tags = it.tags,
                    token = it.token,
                    savedAt = it.savedAt
                )
            },
            doujinProgress = doujinProg.map {
                BackupDoujinProgress(
                    uniqueKey = it.uniqueKey,
                    lastPage = it.lastPage,
                    totalPages = it.totalPages,
                    updatedAt = it.updatedAt
                )
            },
            followedCreators = followed.map {
                BackupFollowedCreator(
                    uniqueKey = it.uniqueKey,
                    source = it.source,
                    query = it.query,
                    label = it.label,
                    createdAt = it.createdAt
                )
            },
            savedSubreddits = settings.savedSubreddits,
            searchPresets = settings.searchPresets,
            blacklist = settings.blacklist
        )
        return json.encodeToString(payload)
    }

    suspend fun importFromJson(rawJson: String): Result<String> = try {
        val payload = json.decodeFromString(AppBackupPayload.serializer(), rawJson)

        // Atomic Room transaction using direct suspend DAO queries so partial failures never corrupt local data
        database.withTransaction {
            val importedIdToKey = mutableMapOf<Long, String>()
            payload.favorites.forEach { fav ->
                val srcName = BooruSource.fromName(fav.booruSource).name
                val postKey = "$srcName:${fav.id}"
                importedIdToKey[fav.id] = postKey
                dao.upsertFavorite(
                    FavoritePostEntity(
                        postKey = postKey,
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
                        savedAt = if (fav.savedAt > 0L) fav.savedAt else System.currentTimeMillis(),
                        booruSource = srcName
                    )
                )
            }

            val collectionIdByName = dao.getAllCollections()
                .associate { it.name.lowercase() to it.id }
                .toMutableMap()
            val favKeySet = dao.getAllFavoriteKeys().toSet()
            val existingIdToKey = dao.getAllFavorites().associate { it.id to it.postKey }

            payload.collections.forEach { bCol ->
                val cleanName = bCol.name.trim()
                if (cleanName.isBlank()) return@forEach
                val colId = collectionIdByName[cleanName.lowercase()]
                    ?: dao.insertCollection(CollectionEntity(name = cleanName)).also { newId ->
                        collectionIdByName[cleanName.lowercase()] = newId
                    }
                val resolvedKeys = if (bCol.postKeys.isNotEmpty()) {
                    bCol.postKeys
                } else {
                    // Backward compatibility with v1/v2 backups that only stored numeric postIds
                    bCol.postIds.mapNotNull { pid -> importedIdToKey[pid] ?: existingIdToKey[pid] }
                }
                resolvedKeys.distinct().forEach { postKey ->
                    if (favKeySet.contains(postKey)) {
                        dao.addPostToCollection(CollectionPostCrossRef(collectionId = colId, postKey = postKey))
                    }
                }
            }

            val seenSearches = dao.getAllSavedSearches().map { it.query.lowercase() }.toMutableSet()
            payload.savedSearches.forEach { s ->
                val cleanQuery = s.query.trim()
                if (cleanQuery.isNotBlank() && seenSearches.add(cleanQuery.lowercase())) {
                    dao.insertSavedSearch(SavedSearchEntity(label = s.label, query = cleanQuery))
                }
            }

            payload.doujinFavorites.forEach { df ->
                dao.upsertDoujinFavorite(
                    DoujinFavoriteEntity(
                        uniqueKey = df.uniqueKey,
                        id = df.id,
                        source = df.source,
                        title = df.title,
                        coverUrl = df.coverUrl,
                        pageCount = df.pageCount,
                        language = df.language,
                        tags = df.tags,
                        token = df.token,
                        savedAt = if (df.savedAt > 0L) df.savedAt else System.currentTimeMillis()
                    )
                )
            }

            payload.doujinProgress.forEach { dp ->
                dao.upsertDoujinProgress(
                    DoujinProgressEntity(
                        uniqueKey = dp.uniqueKey,
                        lastPage = dp.lastPage,
                        totalPages = dp.totalPages,
                        updatedAt = if (dp.updatedAt > 0L) dp.updatedAt else System.currentTimeMillis()
                    )
                )
            }

            payload.followedCreators.forEach { fc ->
                dao.upsertFollowedCreator(
                    FollowedCreatorEntity(
                        uniqueKey = fc.uniqueKey,
                        source = fc.source,
                        query = fc.query,
                        label = fc.label,
                        createdAt = if (fc.createdAt > 0L) fc.createdAt else System.currentTimeMillis()
                    )
                )
            }
        }

        settingsRepository.applyBackupSettings(
            blacklist = payload.blacklist,
            savedSubreddits = payload.savedSubreddits,
            searchPresets = payload.searchPresets
        )

        Result.success(
            "Imported: ${payload.favorites.size} favorites, ${payload.collections.size} collections, ${payload.doujinFavorites.size} manga favs, ${payload.followedCreators.size} followed"
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }

    private data class BackupDbSnapshot(
        val favs: List<FavoritePostEntity>,
        val backupCols: List<BackupCollection>,
        val saved: List<SavedSearchEntity>,
        val doujinFavs: List<DoujinFavoriteEntity>,
        val doujinProg: List<DoujinProgressEntity>,
        val followed: List<FollowedCreatorEntity>
    )
}
