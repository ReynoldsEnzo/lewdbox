package com.r34browser.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FavoritePostEntity::class,
        CollectionEntity::class,
        CollectionPostCrossRef::class,
        SavedSearchEntity::class,
        SearchHistoryEntity::class,
        ViewHistoryEntity::class,
        DownloadedMediaEntity::class,
        DoujinFavoriteEntity::class,
        DownloadedDoujinEntity::class,
        DoujinProgressEntity::class,
        FollowedCreatorEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE favorite_posts ADD COLUMN booruSource TEXT NOT NULL DEFAULT 'RULE34'"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS downloaded_media (
                        id INTEGER NOT NULL PRIMARY KEY,
                        booruSource TEXT NOT NULL,
                        fileName TEXT NOT NULL,
                        localUri TEXT NOT NULL,
                        localPath TEXT NOT NULL,
                        mediaType TEXT NOT NULL,
                        width INTEGER NOT NULL,
                        height INTEGER NOT NULL,
                        score INTEGER NOT NULL,
                        tags TEXT NOT NULL,
                        isPrivate INTEGER NOT NULL,
                        fileSizeBytes INTEGER NOT NULL,
                        downloadedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS doujin_favorites (
                        uniqueKey TEXT NOT NULL PRIMARY KEY,
                        id TEXT NOT NULL,
                        source TEXT NOT NULL,
                        title TEXT NOT NULL,
                        coverUrl TEXT NOT NULL,
                        pageCount INTEGER NOT NULL,
                        language TEXT NOT NULL,
                        tags TEXT NOT NULL,
                        token TEXT NOT NULL,
                        savedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS downloaded_doujins (
                        uniqueKey TEXT NOT NULL PRIMARY KEY,
                        id TEXT NOT NULL,
                        source TEXT NOT NULL,
                        title TEXT NOT NULL,
                        coverPath TEXT NOT NULL,
                        folderPath TEXT NOT NULL,
                        pageCount INTEGER NOT NULL,
                        language TEXT NOT NULL,
                        tags TEXT NOT NULL,
                        totalSizeBytes INTEGER NOT NULL,
                        downloadedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS doujin_progress (
                        uniqueKey TEXT NOT NULL PRIMARY KEY,
                        lastPage INTEGER NOT NULL,
                        totalPages INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS followed_creators (
                        uniqueKey TEXT NOT NULL PRIMARY KEY,
                        source TEXT NOT NULL,
                        query TEXT NOT NULL,
                        label TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE view_history ADD COLUMN booruSource TEXT NOT NULL DEFAULT 'RULE34'"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "r34_browser.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
