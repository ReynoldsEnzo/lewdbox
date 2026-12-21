package com.r34browser.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    // Favorites
    @Query("SELECT * FROM favorite_posts ORDER BY savedAt DESC")
    fun observeFavorites(): Flow<List<FavoritePostEntity>>

    @Query("SELECT postKey FROM favorite_posts")
    fun observeFavoriteKeys(): Flow<List<String>>

    // Use @Upsert (INSERT or UPDATE) instead of REPLACE so ON DELETE CASCADE on collection_posts is NEVER triggered!
    @Upsert
    suspend fun upsertFavorite(post: FavoritePostEntity)

    @Query("DELETE FROM favorite_posts WHERE postKey = :postKey")
    suspend fun deleteFavorite(postKey: String)

    // Collections
    @Query("SELECT * FROM collections ORDER BY createdAt DESC")
    fun observeCollections(): Flow<List<CollectionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollection(collection: CollectionEntity): Long

    @Query("DELETE FROM collections WHERE id = :collectionId")
    suspend fun deleteCollection(collectionId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addPostToCollection(ref: CollectionPostCrossRef)

    @Query("DELETE FROM collection_posts WHERE collectionId = :collectionId AND postKey = :postKey")
    suspend fun removePostFromCollection(collectionId: Long, postKey: String)

    @Query(
        """
        SELECT fp.* FROM favorite_posts fp
        INNER JOIN collection_posts cp ON fp.postKey = cp.postKey
        WHERE cp.collectionId = :collectionId
        ORDER BY cp.addedAt DESC
        """
    )
    fun observePostsInCollection(collectionId: Long): Flow<List<FavoritePostEntity>>

    @Query("SELECT collectionId FROM collection_posts WHERE postKey = :postKey")
    fun observeCollectionIdsForPost(postKey: String): Flow<List<Long>>

    // Saved searches
    @Query("SELECT * FROM saved_searches ORDER BY createdAt DESC")
    fun observeSavedSearches(): Flow<List<SavedSearchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedSearch(item: SavedSearchEntity)

    @Query("DELETE FROM saved_searches WHERE id = :id")
    suspend fun deleteSavedSearch(id: Long)

    // Search history
    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT 25")
    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>>

    @Upsert
    suspend fun upsertSearchHistory(item: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun deleteSearchHistoryItem(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()

    // View history
    @Query("SELECT * FROM view_history ORDER BY viewedAt DESC LIMIT 150")
    fun observeViewHistory(): Flow<List<ViewHistoryEntity>>

    @Upsert
    suspend fun upsertViewHistory(item: ViewHistoryEntity)

    @Query("DELETE FROM view_history")
    suspend fun clearViewHistory()

    // Unified Downloads (Gallery + Private)
    @Query("SELECT * FROM downloaded_media ORDER BY downloadedAt DESC")
    fun observeDownloadedMedia(): Flow<List<DownloadedMediaEntity>>

    @Query("SELECT postKey FROM downloaded_media")
    fun observeDownloadedMediaKeys(): Flow<List<String>>

    @Upsert
    suspend fun upsertDownloadedMedia(item: DownloadedMediaEntity)

    @Query("DELETE FROM downloaded_media WHERE postKey = :postKey")
    suspend fun deleteDownloadedMedia(postKey: String)

    @Query("SELECT * FROM downloaded_media WHERE postKey = :postKey LIMIT 1")
    suspend fun getDownloadedMediaByKey(postKey: String): DownloadedMediaEntity?

    // Doujin Favorites
    @Query("SELECT * FROM doujin_favorites ORDER BY savedAt DESC")
    fun observeDoujinFavorites(): Flow<List<DoujinFavoriteEntity>>

    @Query("SELECT uniqueKey FROM doujin_favorites")
    fun observeDoujinFavoriteKeys(): Flow<List<String>>

    @Upsert
    suspend fun upsertDoujinFavorite(item: DoujinFavoriteEntity)

    @Query("DELETE FROM doujin_favorites WHERE uniqueKey = :key")
    suspend fun deleteDoujinFavorite(key: String)

    // Offline Downloaded Doujins
    @Query("SELECT * FROM downloaded_doujins ORDER BY downloadedAt DESC")
    fun observeDownloadedDoujins(): Flow<List<DownloadedDoujinEntity>>

    @Query("SELECT uniqueKey FROM downloaded_doujins")
    fun observeDownloadedDoujinKeys(): Flow<List<String>>

    @Upsert
    suspend fun upsertDownloadedDoujin(item: DownloadedDoujinEntity)

    @Query("DELETE FROM downloaded_doujins WHERE uniqueKey = :key")
    suspend fun deleteDownloadedDoujin(key: String)

    @Query("SELECT * FROM downloaded_doujins WHERE uniqueKey = :key LIMIT 1")
    suspend fun getDownloadedDoujin(key: String): DownloadedDoujinEntity?

    // Doujin Reading Progress
    @Query("SELECT * FROM doujin_progress")
    fun observeDoujinProgress(): Flow<List<DoujinProgressEntity>>

    @Upsert
    suspend fun upsertDoujinProgress(item: DoujinProgressEntity)

    // Followed Artists / Creators / Subreddits
    @Query("SELECT * FROM followed_creators ORDER BY createdAt DESC")
    fun observeFollowedCreators(): Flow<List<FollowedCreatorEntity>>

    @Upsert
    suspend fun upsertFollowedCreator(item: FollowedCreatorEntity)

    @Query("DELETE FROM followed_creators WHERE uniqueKey = :key")
    suspend fun deleteFollowedCreator(key: String)

    // Direct suspend snapshots for atomic transactions (BackupManager)
    @Query("SELECT * FROM favorite_posts ORDER BY savedAt DESC")
    suspend fun getAllFavorites(): List<FavoritePostEntity>

    @Query("SELECT postKey FROM favorite_posts")
    suspend fun getAllFavoriteKeys(): List<String>

    @Query("SELECT * FROM collections ORDER BY createdAt DESC")
    suspend fun getAllCollections(): List<CollectionEntity>

    @Query("SELECT postKey FROM collection_posts WHERE collectionId = :collectionId ORDER BY addedAt DESC")
    suspend fun getPostKeysInCollection(collectionId: Long): List<String>

    @Query("SELECT * FROM saved_searches ORDER BY createdAt DESC")
    suspend fun getAllSavedSearches(): List<SavedSearchEntity>

    @Query("SELECT * FROM doujin_favorites ORDER BY savedAt DESC")
    suspend fun getAllDoujinFavorites(): List<DoujinFavoriteEntity>

    @Query("SELECT * FROM doujin_progress")
    suspend fun getAllDoujinProgress(): List<DoujinProgressEntity>

    @Query("SELECT * FROM followed_creators ORDER BY createdAt DESC")
    suspend fun getAllFollowedCreators(): List<FollowedCreatorEntity>
}
