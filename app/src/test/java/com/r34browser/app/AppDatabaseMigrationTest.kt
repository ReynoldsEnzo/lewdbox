package com.r34browser.app

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.r34browser.app.data.local.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppDatabaseMigrationTest {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    @Test
    fun migrate1To2_addsBooruSourceAndNewTablesPreservingFavorites() {
        val dbName = "migration-test-1-2.db"
        helper.createDatabase(dbName, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO favorite_posts (
                    id, previewUrl, sampleUrl, fileUrl, width, height,
                    owner, rating, score, tags, source, savedAt
                ) VALUES (
                    101, 'https://p/101.jpg', 'https://s/101.jpg', 'https://f/101.jpg',
                    800, 600, 'artist1', 'explicit', 42, 'tag1 tag2', 'https://src/101', 1000
                )
                """.trimIndent()
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            2,
            true,
            AppDatabase.MIGRATION_1_2
        )
        migrated.use { db ->
            db.query("SELECT id, booruSource, score FROM favorite_posts").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(101L, c.getLong(0))
                assertEquals("RULE34", c.getString(1))
                assertEquals(42, c.getInt(2))
            }
        }
    }

    @Test
    fun migrate2To3_addsFollowedCreatorsTable() {
        val dbName = "migration-test-2-3.db"
        helper.createDatabase(dbName, 2).close()

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            3,
            true,
            AppDatabase.MIGRATION_2_3
        )
        migrated.use { db ->
            db.execSQL(
                """
                INSERT INTO followed_creators (uniqueKey, source, query, label, createdAt)
                VALUES ('RULE34:artist_x', 'RULE34', 'artist_x', 'Artist X', 1234)
                """.trimIndent()
            )
            db.query("SELECT label FROM followed_creators WHERE uniqueKey = 'RULE34:artist_x'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Artist X", c.getString(0))
            }
        }
    }

    @Test
    fun migrate3To4_addsBooruSourceToViewHistory() {
        val dbName = "migration-test-3-4.db"
        helper.createDatabase(dbName, 3).use { db ->
            db.execSQL(
                """
                INSERT INTO view_history (
                    id, previewUrl, sampleUrl, fileUrl, width, height,
                    owner, rating, score, tags, source, viewedAt
                ) VALUES (
                    55, 'https://p/55.jpg', 'https://s/55.jpg', 'https://f/55.jpg',
                    640, 480, 'u', 'safe', 5, 'solo', 'https://src/55', 2000
                )
                """.trimIndent()
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            4,
            true,
            AppDatabase.MIGRATION_3_4
        )
        migrated.use { db ->
            db.query("SELECT id, booruSource FROM view_history WHERE id = 55").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(55L, c.getLong(0))
                assertEquals("RULE34", c.getString(1))
            }
        }
    }

    @Test
    fun migrate4To5_migratesToMultiSourcePostKeysAndPreservesCollections() {
        val dbName = "migration-test-4-5.db"
        helper.createDatabase(dbName, 4).use { db ->
            db.execSQL("PRAGMA foreign_keys = ON")
            db.execSQL(
                """
                INSERT INTO favorite_posts (
                    id, previewUrl, sampleUrl, fileUrl, width, height,
                    owner, rating, score, tags, source, savedAt, booruSource
                ) VALUES
                    (101, 'p1', 's1', 'f1', 800, 600, 'u1', 'e', 10, 't1', 'src1', 1000, 'RULE34'),
                    (202, 'p2', 's2', 'f2', 900, 700, 'u2', 'g', 25, 't2', 'src2', 2000, 'DANBOORU')
                """.trimIndent()
            )
            db.execSQL("INSERT INTO collections (id, name, createdAt) VALUES (1, 'My Collection', 1000)")
            db.execSQL(
                """
                INSERT INTO collection_posts (collectionId, postId, addedAt) VALUES
                    (1, 101, 1500),
                    (1, 202, 2500)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO view_history (
                    id, previewUrl, sampleUrl, fileUrl, width, height,
                    owner, rating, score, tags, source, viewedAt, booruSource
                ) VALUES (303, 'p3', 's3', 'f3', 100, 100, 'u3', 'e', 3, 't3', 'src3', 3000, 'YANDERE')
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO downloaded_media (
                    id, booruSource, fileName, localUri, localPath, mediaType,
                    width, height, score, tags, isPrivate, fileSizeBytes, downloadedAt
                ) VALUES (
                    404, 'E621', 'e621_404.mp4', 'file:///tmp/e621_404.mp4', '/tmp/e621_404.mp4',
                    'VIDEO', 1280, 720, 80, 'animated', 1, 2048, 4000
                )
                """.trimIndent()
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            5,
            true,
            AppDatabase.MIGRATION_4_5
        )
        migrated.use { db ->
            val favKeys = mutableListOf<String>()
            db.query("SELECT postKey FROM favorite_posts ORDER BY id").use { c ->
                while (c.moveToNext()) favKeys.add(c.getString(0))
            }
            assertEquals(listOf("RULE34:101", "DANBOORU:202"), favKeys)

            val colKeys = mutableListOf<String>()
            db.query("SELECT postKey FROM collection_posts WHERE collectionId = 1 ORDER BY postKey").use { c ->
                while (c.moveToNext()) colKeys.add(c.getString(0))
            }
            assertEquals(listOf("DANBOORU:202", "RULE34:101"), colKeys)

            db.query("SELECT postKey FROM view_history").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("YANDERE:303", c.getString(0))
            }

            db.query("SELECT postKey, fileName FROM downloaded_media").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("E621:404", c.getString(0))
                assertEquals("e621_404.mp4", c.getString(1))
            }
        }
    }

    @Test
    fun migrateAll_1To5_andOpenWithRoomDatabase() = runBlocking {
        val dbName = "migration-test-all-1-5.db"
        helper.createDatabase(dbName, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO favorite_posts (
                    id, previewUrl, sampleUrl, fileUrl, width, height,
                    owner, rating, score, tags, source, savedAt
                ) VALUES (
                    777, 'p777', 's777', 'f777', 500, 500, 'u', 'e', 99, 'classic', 'src', 5000
                )
                """.trimIndent()
            )
            db.execSQL("INSERT INTO collections (id, name, createdAt) VALUES (1, 'Legacy', 5000)")
            db.execSQL("INSERT INTO collection_posts (collectionId, postId, addedAt) VALUES (1, 777, 5001)")
        }

        helper.runMigrationsAndValidate(dbName, 5, true, *AppDatabase.ALL_MIGRATIONS).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = roomDb.appDao()
            val favorites = dao.getAllFavorites()
            assertEquals(1, favorites.size)
            assertEquals("RULE34:777", favorites.first().postKey)

            val colPostKeys = dao.getPostKeysInCollection(1L)
            assertEquals(listOf("RULE34:777"), colPostKeys)
        } finally {
            roomDb.close()
        }
    }
}
