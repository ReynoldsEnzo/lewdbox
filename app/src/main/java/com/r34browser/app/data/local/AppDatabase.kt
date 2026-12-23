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
    version = 5,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        internal val MIGRATION_1_2 = object : Migration(1, 2) {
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

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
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

        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE view_history ADD COLUMN booruSource TEXT NOT NULL DEFAULT 'RULE34'"
                )
            }
        }

        // Migrate favorite_posts, collection_posts, view_history, and downloaded_media
        // to collision-free multi-source primary keys (postKey = "<booruSource>:<id>").
        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. favorite_posts -> favorite_posts_new
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS favorite_posts_new (
                        postKey TEXT NOT NULL,
                        id INTEGER NOT NULL,
                        previewUrl TEXT NOT NULL,
                        sampleUrl TEXT NOT NULL,
                        fileUrl TEXT NOT NULL,
                        width INTEGER NOT NULL,
                        height INTEGER NOT NULL,
                        owner TEXT NOT NULL,
                        rating TEXT NOT NULL,
                        score INTEGER NOT NULL,
                        tags TEXT NOT NULL,
                        source TEXT NOT NULL,
                        savedAt INTEGER NOT NULL,
                        booruSource TEXT NOT NULL,
                        PRIMARY KEY(postKey)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO favorite_posts_new (
                        postKey, id, previewUrl, sampleUrl, fileUrl, width, height,
                        owner, rating, score, tags, source, savedAt, booruSource
                    )
                    SELECT
                        booruSource || ':' || id, id, previewUrl, sampleUrl, fileUrl, width, height,
                        owner, rating, score, tags, source, savedAt, booruSource
                    FROM favorite_posts
                    """.trimIndent()
                )

                // 2. Stage collection_posts mappings before dropping old tables
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS collection_posts_stage (
                        collectionId INTEGER NOT NULL,
                        postKey TEXT NOT NULL,
                        addedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO collection_posts_stage (collectionId, postKey, addedAt)
                    SELECT cp.collectionId, fp.booruSource || ':' || cp.postId, cp.addedAt
                    FROM collection_posts cp
                    INNER JOIN favorite_posts fp ON cp.postId = fp.id
                    """.trimIndent()
                )

                // Drop child table BEFORE parent table to respect active FK constraints
                db.execSQL("DROP TABLE collection_posts")
                db.execSQL("DROP TABLE favorite_posts")
                db.execSQL("ALTER TABLE favorite_posts_new RENAME TO favorite_posts")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_favorite_posts_id ON favorite_posts (id)")

                // Recreate collection_posts with FK referencing favorite_posts(postKey)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS collection_posts (
                        collectionId INTEGER NOT NULL,
                        postKey TEXT NOT NULL,
                        addedAt INTEGER NOT NULL,
                        PRIMARY KEY(collectionId, postKey),
                        FOREIGN KEY(collectionId) REFERENCES collections(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(postKey) REFERENCES favorite_posts(postKey) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO collection_posts (collectionId, postKey, addedAt)
                    SELECT collectionId, postKey, addedAt FROM collection_posts_stage
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE collection_posts_stage")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_collection_posts_collectionId ON collection_posts (collectionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_collection_posts_postKey ON collection_posts (postKey)")

                // 3. view_history -> postKey PK
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS view_history_new (
                        postKey TEXT NOT NULL,
                        id INTEGER NOT NULL,
                        previewUrl TEXT NOT NULL,
                        sampleUrl TEXT NOT NULL,
                        fileUrl TEXT NOT NULL,
                        width INTEGER NOT NULL,
                        height INTEGER NOT NULL,
                        owner TEXT NOT NULL,
                        rating TEXT NOT NULL,
                        score INTEGER NOT NULL,
                        tags TEXT NOT NULL,
                        source TEXT NOT NULL,
                        viewedAt INTEGER NOT NULL,
                        booruSource TEXT NOT NULL,
                        PRIMARY KEY(postKey)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO view_history_new (
                        postKey, id, previewUrl, sampleUrl, fileUrl, width, height,
                        owner, rating, score, tags, source, viewedAt, booruSource
                    )
                    SELECT
                        booruSource || ':' || id, id, previewUrl, sampleUrl, fileUrl, width, height,
                        owner, rating, score, tags, source, viewedAt, booruSource
                    FROM view_history
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE view_history")
                db.execSQL("ALTER TABLE view_history_new RENAME TO view_history")

                // 4. downloaded_media -> postKey PK
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS downloaded_media_new (
                        postKey TEXT NOT NULL,
                        id INTEGER NOT NULL,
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
                        downloadedAt INTEGER NOT NULL,
                        PRIMARY KEY(postKey)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO downloaded_media_new (
                        postKey, id, booruSource, fileName, localUri, localPath, mediaType,
                        width, height, score, tags, isPrivate, fileSizeBytes, downloadedAt
                    )
                    SELECT
                        booruSource || ':' || id, id, booruSource, fileName, localUri, localPath, mediaType,
                        width, height, score, tags, isPrivate, fileSizeBytes, downloadedAt
                    FROM downloaded_media
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE downloaded_media")
                db.execSQL("ALTER TABLE downloaded_media_new RENAME TO downloaded_media")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_downloaded_media_id ON downloaded_media (id)")
            }
        }

        internal val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5
        )

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "r34_browser.db"
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
