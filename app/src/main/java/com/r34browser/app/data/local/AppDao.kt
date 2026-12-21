package com.r34browser.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    // Favorites
    @Query("SELECT * FROM favorite_posts ORDER BY savedAt DESC")
    fun observeFavorites(): Flow<List<FavoritePostEntity>>

    @Query("SELECT id FROM favorite_posts")
    fun observeFavoriteIds(): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavorite(post: FavoritePostEntity)

    @Query("DELETE FROM favorite_posts WHERE id = :postId")
    suspend fun deleteFavorite(postId: Long)

    // Collections
    @Query("SELECT * FROM collections ORDER BY createdAt DESC")
    fun observeCollections(): Flow<List<CollectionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollection(collection: CollectionEntity): Long

    @Query("DELETE FROM collections WHERE id = :collectionId")
    suspend fun deleteCollection(collectionId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addPostToCollection(ref: CollectionPostCrossRef)

    @Query("DELETE FROM collection_posts WHERE collectionId = :collectionId AND postId = :postId")
    suspend fun removePostFromCollection(collectionId: Long, postId: Long)

    @Query(
        """
        SELECT fp.* FROM favorite_posts fp
        INNER JOIN collection_posts cp ON fp.id = cp.postId
        WHERE cp.collectionId = :collectionId
        ORDER BY cp.addedAt DESC
        """
    )
    fun observePostsInCollection(collectionId: Long): Flow<List<FavoritePostEntity>>

    @Query("SELECT collectionId FROM collection_posts WHERE postId = :postId")
    fun observeCollectionIdsForPost(postId: Long): Flow<List<Long>>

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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearchHistory(item: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun deleteSearchHistoryItem(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()

    // View history
    @Query("SELECT * FROM view_history ORDER BY viewedAt DESC LIMIT 150")
    fun observeViewHistory(): Flow<List<ViewHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertViewHistory(item: ViewHistoryEntity)

    @Query("DELETE FROM view_history")
    suspend fun clearViewHistory()
}
