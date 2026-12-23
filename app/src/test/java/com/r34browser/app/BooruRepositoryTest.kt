package com.r34browser.app

import com.r34browser.app.data.api.KemonoApiClient
import com.r34browser.app.data.api.RedGifsApiClient
import com.r34browser.app.data.api.RedditApiClient
import com.r34browser.app.data.api.Rule34ApiClient
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.MediaFilter
import com.r34browser.app.data.model.SortMode
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.data.repository.BooruRepository
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BooruRepositoryTest {

    private fun createRepo(): BooruRepository {
        val client = OkHttpClient()
        val redGifs = RedGifsApiClient(client)
        return BooruRepository(
            rule34Api = Rule34ApiClient(client),
            redGifsApi = redGifs,
            redditApi = RedditApiClient(client, redGifs),
            kemonoApi = KemonoApiClient(client)
        )
    }

    @Test
    fun buildEffectiveTags_decoyModeStripsAllRatingBypassesAndEnforcesSafeRating() {
        val repo = createRepo()
        val r34Settings = AppSettings(activeBooru = BooruSource.RULE34, blacklist = listOf("gore"))
        val r34Tags = repo.buildEffectiveTags(
            queryTags = listOf("rating:explicit", "-rating:safe", "~rating:questionable", "cat"),
            sortMode = SortMode.TOP_SCORE,
            mediaFilter = MediaFilter.ALL,
            currentSettings = r34Settings,
            isDecoySafeMode = true
        )
        assertTrue(r34Tags.startsWith("rating:safe "))
        assertFalse(r34Tags.contains("rating:explicit"))
        assertFalse(r34Tags.contains("-rating:safe"))
        assertFalse(r34Tags.contains("~rating:questionable"))
        assertTrue(r34Tags.contains("cat"))
        assertTrue(r34Tags.contains("-gore"))

        // Danbooru anonymous caps at 2 tags: rating:g must ALWAYS stay at index 0
        val danSettings = AppSettings(activeBooru = BooruSource.DANBOORU, blacklist = listOf("gore"))
        val danTags = repo.buildEffectiveTags(
            queryTags = listOf("rating:e", "landscape", "clouds"),
            sortMode = SortMode.TOP_SCORE,
            mediaFilter = MediaFilter.IMAGES,
            currentSettings = danSettings,
            isDecoySafeMode = true
        )
        assertEquals("rating:g landscape", danTags)
    }

    @Test
    fun buildEffectiveTags_appliesMinScoreSortAndBlacklistUnlessExplicitlySearched() {
        val repo = createRepo()
        val settings = AppSettings(
            activeBooru = BooruSource.RULE34,
            defaultMinScore = 50,
            blacklist = listOf("ai_generated", "scat", "gore")
        )
        val tags = repo.buildEffectiveTags(
            queryTags = listOf("ai_generated", "highres"),
            sortMode = SortMode.TOP_SCORE,
            mediaFilter = MediaFilter.VIDEOS,
            currentSettings = settings,
            isDecoySafeMode = false
        )
        assertTrue(tags.contains("ai_generated"))
        assertFalse("Explicitly searched tag must not be negated", tags.contains("-ai_generated"))
        assertTrue(tags.contains("-scat"))
        assertTrue(tags.contains("-gore"))
        assertTrue(tags.contains("score:>=50"))
        assertTrue(tags.contains("sort:score:desc"))
        assertTrue(tags.contains("video"))
    }
}
