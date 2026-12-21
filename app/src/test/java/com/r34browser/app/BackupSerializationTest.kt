package com.r34browser.app

import com.r34browser.app.data.backup.AppBackupPayload
import com.r34browser.app.data.backup.BackupCollection
import com.r34browser.app.data.backup.BackupDoujinFavorite
import com.r34browser.app.data.backup.BackupDoujinProgress
import com.r34browser.app.data.backup.BackupFavorite
import com.r34browser.app.data.backup.BackupFollowedCreator
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.SearchPreset
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSerializationTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun legacyV1BackupJson_deserializesWithSafeDefaults() {
        val v1Json = """
            {
              "version": 1,
              "favorites": [
                {
                  "id": 12345,
                  "previewUrl": "https://cdn.example/p.jpg",
                  "sampleUrl": "https://cdn.example/s.jpg",
                  "fileUrl": "https://cdn.example/f.jpg",
                  "tags": "tag1 tag2"
                }
              ],
              "collections": [
                { "name": "Best", "postIds": [12345] }
              ],
              "blacklist": ["gore"]
            }
        """.trimIndent()

        val decoded = json.decodeFromString(AppBackupPayload.serializer(), v1Json)
        assertEquals(1, decoded.version)
        assertEquals(1, decoded.favorites.size)
        assertEquals(BooruSource.RULE34.name, decoded.favorites.first().booruSource)
        assertTrue(decoded.doujinFavorites.isEmpty())
        assertTrue(decoded.followedCreators.isEmpty())
        assertEquals(listOf("gore"), decoded.blacklist)
    }

    @Test
    fun v2BackupPayload_roundTripsAllFieldsIncludingBooruSourceAndManga() {
        val original = AppBackupPayload(
            version = 2,
            favorites = listOf(
                BackupFavorite(
                    id = 999L,
                    previewUrl = "https://danbooru.donmai.us/p.jpg",
                    sampleUrl = "https://danbooru.donmai.us/s.jpg",
                    fileUrl = "https://danbooru.donmai.us/f.png",
                    width = 1200,
                    height = 1800,
                    booruSource = BooruSource.DANBOORU.name
                )
            ),
            collections = listOf(
                BackupCollection(
                    name = "Top Picks",
                    postIds = listOf(999L),
                    postKeys = listOf("DANBOORU:999", "RULE34:999")
                )
            ),
            doujinFavorites = listOf(
                BackupDoujinFavorite(
                    uniqueKey = "HITOMI:123456",
                    id = "123456",
                    source = "HITOMI",
                    title = "Sample Gallery",
                    coverUrl = "https://cdn.example/cover.webp",
                    pageCount = 42
                )
            ),
            doujinProgress = listOf(
                BackupDoujinProgress("HITOMI:123456", lastPage = 18, totalPages = 42)
            ),
            followedCreators = listOf(
                BackupFollowedCreator("REDDIT:hentai", "REDDIT", "hentai", "r/hentai")
            ),
            savedSubreddits = listOf("hentai", "rule34"),
            searchPresets = listOf(SearchPreset("p1", "Top HD", "highres")),
            blacklist = listOf("ai_generated")
        )

        val encoded = json.encodeToString(AppBackupPayload.serializer(), original)
        val decoded = json.decodeFromString(AppBackupPayload.serializer(), encoded)
        assertEquals(original, decoded)
    }
}
