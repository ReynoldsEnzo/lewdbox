package com.r34browser.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.DoujinSource
import com.r34browser.app.data.model.DoujinSummary
import com.r34browser.app.data.model.Post

@Entity(
    tableName = "favorite_posts",
    indices = [Index("id")]
)
data class FavoritePostEntity(
    @PrimaryKey val postKey: String,
    val id: Long,
    val previewUrl: String,
    val sampleUrl: String,
    val fileUrl: String,
    val width: Int,
    val height: Int,
    val owner: String,
    val rating: String,
    val score: Int,
    val tags: String,
    val source: String,
    val savedAt: Long = System.currentTimeMillis(),
    val booruSource: String = BooruSource.RULE34.name
)

fun FavoritePostEntity.toPost(): Post = Post(
    id = id,
    previewUrl = previewUrl,
    sampleUrl = sampleUrl,
    fileUrl = fileUrl,
    width = width,
    height = height,
    owner = owner,
    rating = rating,
    score = score,
    tags = tags.trim().split(Regex("\\s+")).filter { it.isNotBlank() },
    source = source,
    booruSource = BooruSource.fromName(booruSource)
)

fun Post.toFavoriteEntity(): FavoritePostEntity = FavoritePostEntity(
    postKey = postKey,
    id = id,
    previewUrl = previewUrl,
    sampleUrl = sampleUrl,
    fileUrl = fileUrl,
    width = width,
    height = height,
    owner = owner,
    rating = rating,
    score = score,
    tags = rawTags,
    source = source,
    booruSource = booruSource.name
)

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "collection_posts",
    primaryKeys = ["collectionId", "postKey"],
    foreignKeys = [
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collectionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = FavoritePostEntity::class,
            parentColumns = ["postKey"],
            childColumns = ["postKey"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("collectionId"), Index("postKey")]
)
data class CollectionPostCrossRef(
    val collectionId: Long,
    val postKey: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_searches")
data class SavedSearchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val query: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "view_history")
data class ViewHistoryEntity(
    @PrimaryKey val postKey: String,
    val id: Long,
    val previewUrl: String,
    val sampleUrl: String,
    val fileUrl: String,
    val width: Int,
    val height: Int,
    val owner: String,
    val rating: String,
    val score: Int,
    val tags: String,
    val source: String,
    val viewedAt: Long = System.currentTimeMillis(),
    val booruSource: String = BooruSource.RULE34.name
)

fun ViewHistoryEntity.toPost(): Post = Post(
    id = id,
    previewUrl = previewUrl,
    sampleUrl = sampleUrl,
    fileUrl = fileUrl,
    width = width,
    height = height,
    owner = owner,
    rating = rating,
    score = score,
    tags = tags.trim().split(Regex("\\s+")).filter { it.isNotBlank() },
    source = source,
    booruSource = BooruSource.fromName(booruSource)
)

fun Post.toViewHistoryEntity(): ViewHistoryEntity = ViewHistoryEntity(
    postKey = postKey,
    id = id,
    previewUrl = previewUrl,
    sampleUrl = sampleUrl,
    fileUrl = fileUrl,
    width = width,
    height = height,
    owner = owner,
    rating = rating,
    score = score,
    tags = rawTags,
    source = source,
    booruSource = booruSource.name
)

/**
 * Tracks ALL downloaded single posts (both public Gallery MediaStore AND private .nomedia)
 * so they appear inside the dedicated Downloads tab with offline tag search!
 */
@Entity(
    tableName = "downloaded_media",
    indices = [Index("id")]
)
data class DownloadedMediaEntity(
    @PrimaryKey val postKey: String,
    val id: Long,
    val booruSource: String,
    val fileName: String,
    val localUri: String, // content:// or file:// URI
    val localPath: String, // absolute path if private file, else empty
    val mediaType: String,
    val width: Int,
    val height: Int,
    val score: Int,
    val tags: String,
    val isPrivate: Boolean,
    val fileSizeBytes: Long,
    val downloadedAt: Long = System.currentTimeMillis()
)

fun DownloadedMediaEntity.toPost(): Post = Post(
    id = id,
    previewUrl = localUri,
    sampleUrl = localUri,
    fileUrl = localUri,
    width = width,
    height = height,
    owner = if (isPrivate) "Private (.nomedia)" else "Gallery",
    rating = if (isPrivate) "private" else "gallery",
    score = score,
    tags = tags.trim().split(Regex("\\s+")).filter { it.isNotBlank() },
    source = localPath.ifBlank { localUri },
    isLocalFile = true,
    booruSource = BooruSource.fromName(booruSource),
    customPostKey = postKey
)

@Entity(tableName = "doujin_favorites")
data class DoujinFavoriteEntity(
    @PrimaryKey val uniqueKey: String,
    val id: String,
    val source: String,
    val title: String,
    val coverUrl: String,
    val pageCount: Int,
    val language: String,
    val tags: String,
    val token: String,
    val savedAt: Long = System.currentTimeMillis()
)

fun DoujinFavoriteEntity.toSummary(): DoujinSummary = DoujinSummary(
    id = id,
    source = DoujinSource.fromName(source),
    title = title,
    coverUrl = coverUrl,
    pageCount = pageCount,
    language = language,
    tags = tags.split(",").map { it.trim() }.filter { it.isNotBlank() },
    token = token
)

fun DoujinSummary.toFavoriteEntity(): DoujinFavoriteEntity = DoujinFavoriteEntity(
    uniqueKey = uniqueKey,
    id = id,
    source = source.name,
    title = title,
    coverUrl = coverUrl,
    pageCount = pageCount,
    language = language,
    tags = tags.joinToString(", "),
    token = token
)

@Entity(tableName = "downloaded_doujins")
data class DownloadedDoujinEntity(
    @PrimaryKey val uniqueKey: String,
    val id: String,
    val source: String,
    val title: String,
    val coverPath: String,
    val folderPath: String,
    val pageCount: Int,
    val language: String,
    val tags: String,
    val totalSizeBytes: Long,
    val downloadedAt: Long = System.currentTimeMillis()
)

fun DownloadedDoujinEntity.toSummary(): DoujinSummary = DoujinSummary(
    id = id,
    source = DoujinSource.fromName(source),
    title = title,
    coverUrl = coverPath,
    pageCount = pageCount,
    language = language,
    tags = tags.split(",").map { it.trim() }.filter { it.isNotBlank() },
    isOffline = true,
    localFolderPath = folderPath
)

@Entity(tableName = "doujin_progress")
data class DoujinProgressEntity(
    @PrimaryKey val uniqueKey: String,
    val lastPage: Int,
    val totalPages: Int,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "followed_creators")
data class FollowedCreatorEntity(
    @PrimaryKey val uniqueKey: String, // e.g. "RULE34:artist_name" or "REDDIT:hentai"
    val source: String,
    val query: String,
    val label: String,
    val createdAt: Long = System.currentTimeMillis()
)
