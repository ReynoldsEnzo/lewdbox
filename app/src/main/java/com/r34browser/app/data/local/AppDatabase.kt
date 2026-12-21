package com.r34browser.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        FavoritePostEntity::class,
        CollectionEntity::class,
        CollectionPostCrossRef::class,
        SavedSearchEntity::class,
        SearchHistoryEntity::class,
        ViewHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "r34_browser.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
