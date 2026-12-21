package com.r34browser.app

import com.r34browser.app.data.api.RedGifsApiClient
import com.r34browser.app.data.model.ApiPostDto
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.MediaFilter
import com.r34browser.app.data.model.MediaType
import com.r34browser.app.data.model.SearchPreset
import com.r34browser.app.data.model.SortMode
import com.r34browser.app.data.model.TagCategory
import com.r34browser.app.data.model.toDomain
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiParserTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun apiPostDto_parsesRule34FixtureAndConvertsToDomain() {
        val rawJson = """
            {
              "id": 9876543,
              "preview_url": "https://wimg.rule34.xxx/thumbnails/1/thumbnail_abc.jpg",
              "sample_url": "https://wimg.rule34.xxx/samples/1/sample_abc.jpg",
              "file_url": "https://wimg.rule34.xxx/images/1/full_abc.mp4",
              "width": 1920,
              "height": 1080,
              "owner": "uploader1",
              "rating": "explicit",
              "score": 450,
              "tags": "sound animation 1girl  highres ",
              "source": "https://example.org/work/1",
              "parent_id": 12345,
              "comment_count": 7
            }
        """.trimIndent()

        val dto = json.decodeFromString(ApiPostDto.serializer(), rawJson)
        val post = dto.toDomain()

        assertEquals(9876543L, post.id)
        assertEquals(MediaType.VIDEO, post.mediaType)
        assertTrue(post.hasSound)
        assertEquals(listOf("sound", "animation", "1girl", "highres"), post.tags)
        assertEquals(12345L, post.parentId)
        assertEquals("https://rule34.xxx/index.php?page=post&s=view&id=9876543", post.webUrl)
    }

    @Test
    fun tagCategory_mapsCodesAndNamesConsistently() {
        assertEquals(TagCategory.ARTIST, TagCategory.fromCode(1))
        assertEquals(TagCategory.ARTIST, TagCategory.fromName("artist"))
        assertEquals(TagCategory.COPYRIGHT, TagCategory.fromCode(3))
        assertEquals(TagCategory.CHARACTER, TagCategory.fromCode(4))
        assertEquals(TagCategory.META, TagCategory.fromName("metadata"))
        assertEquals(TagCategory.GENERAL, TagCategory.fromCode(99))
    }

    @Test
    fun searchPreset_gracefullyFallsBackOnUnknownEnumNames() {
        val raw = """
            {
              "id": "p_custom",
              "label": "Custom",
              "query": "highres",
              "mediaFilterName": "REMOVED_FILTER",
              "sortModeName": "REMOVED_SORT"
            }
        """.trimIndent()

        val preset = json.decodeFromString(SearchPreset.serializer(), raw)
        assertEquals(MediaFilter.ALL, preset.mediaFilter)
        assertEquals(SortMode.TOP_SCORE, preset.sortMode)
    }

    @Test
    fun post_webUrlMatchesEachBooruSource() {
        val base = ApiPostDto(
            id = 42L,
            previewUrl = "https://cdn.example/p.jpg",
            sampleUrl = "https://cdn.example/s.jpg",
            fileUrl = "https://cdn.example/f.png",
            width = 800,
            height = 600
        ).toDomain()

        assertEquals("https://danbooru.donmai.us/posts/42", base.copy(booruSource = BooruSource.DANBOORU).webUrl)
        assertEquals("https://e621.net/posts/42", base.copy(booruSource = BooruSource.E621).webUrl)
        assertEquals("https://yande.re/post/show/42", base.copy(booruSource = BooruSource.YANDERE).webUrl)
        assertEquals("https://konachan.com/post/show/42", base.copy(booruSource = BooruSource.KONACHAN).webUrl)
        assertFalse(base.isLongStripComic)
    }

    @Test
    fun redGifs_buildSearchUrl_usesQueryParamAndValidOrderValues() {
        val searchUrl = RedGifsApiClient.buildSearchUrl(
            query = "big_ass -excluded sort:score:desc",
            sortMode = SortMode.TOP_SCORE,
            page = 0,
            count = 30
        )
        assertTrue(searchUrl.contains("query=big%20ass"))
        assertFalse(searchUrl.contains("search_text="))
        assertTrue(searchUrl.contains("order=top28"))

        val recentUrl = RedGifsApiClient.buildSearchUrl(
            query = "overwatch",
            sortMode = SortMode.RECENT,
            page = 1
        )
        assertTrue(recentUrl.contains("order=latest"))
        assertFalse(recentUrl.contains("order=new"))
        assertTrue(recentUrl.contains("query=overwatch"))
        assertTrue(recentUrl.contains("page=2"))

        // Empty query with MOST_UPDATED must fall back from trending -> top28
        val emptyTrendingUrl = RedGifsApiClient.buildSearchUrl(
            query = "",
            sortMode = SortMode.MOST_UPDATED,
            page = 0
        )
        assertTrue(emptyTrendingUrl.contains("order=top28"))
        assertFalse(emptyTrendingUrl.contains("query="))
    }
}
