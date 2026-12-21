package com.r34browser.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.r34browser.app.data.model.Post

@Entity(tableName = "favorite_posts")
data class FavoritePostEntity(
    @PrimaryKey val id: Long,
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
    val savedAt: Long = System.currentTimeMillis()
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
    source = source
)

fun Post.toFavoriteEntity(): FavoritePostEntity = FavoritePostEntity(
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
    source = source
)

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "collection_posts",
    primaryKeys = ["collectionId", "postId"],
    foreignKeys = [
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collectionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = FavoritePostEntity::class,
            parentColumns = ["id"],
            childColumns = ["postId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("collectionId"), Index("postId")]
)
data class CollectionPostCrossRef(
    val collectionId: Long,
    val postId: Long,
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
    @PrimaryKey val id: Long,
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
    val viewedAt: Long = System.currentTimeMillis()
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
    source = source
)

fun Post.toViewHistoryEntity(): ViewHistoryEntity = ViewHistoryEntity(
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
    source = source
)
