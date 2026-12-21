package com.r34browser.app

import com.r34browser.app.data.api.DoujinApiClient
import com.r34browser.app.data.api.RedGifsApiClient
import com.r34browser.app.data.api.Rule34ApiClient
import com.r34browser.app.data.model.ApiPostDto
import okhttp3.OkHttpClient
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

    @Test
    fun danbooru_parsePostsJson_extractsTagCategoriesAndDistinctPostKey() {
        val fixture = """
            [
              {
                "id": 500000,
                "file_url": "https://cdn.donmai.us/original/ab/cd/test.png",
                "large_file_url": "https://cdn.donmai.us/sample/ab/cd/sample.jpg",
                "preview_file_url": "https://cdn.donmai.us/180x180/ab/cd/prev.jpg",
                "image_width": 1600,
                "image_height": 2400,
                "rating": "q",
                "score": 92,
                "tag_string": "artist_one series_x char_y highres",
                "tag_string_artist": "artist_one",
                "tag_string_copyright": "series_x",
                "tag_string_character": "char_y",
                "tag_string_meta": "highres"
              }
            ]
        """.trimIndent()

        val client = Rule34ApiClient(OkHttpClient())
        val posts = client.parseDanbooruPostsJson(fixture)
        assertEquals(1, posts.size)
        val p = posts.first()
        assertEquals(500000L, p.id)
        assertEquals(BooruSource.DANBOORU, p.booruSource)
        assertEquals("DANBOORU:500000", p.postKey)
        assertEquals(TagCategory.ARTIST, p.preloadedTagCategories["artist_one"])
        assertEquals(TagCategory.COPYRIGHT, p.preloadedTagCategories["series_x"])
        assertEquals(TagCategory.CHARACTER, p.preloadedTagCategories["char_y"])

        // Same numeric ID on Rule34 produces a distinct Room primary key
        val r34SameId = p.copy(booruSource = BooruSource.RULE34)
        assertEquals("RULE34:500000", r34SameId.postKey)
        assertFalse(p.postKey == r34SameId.postKey)
    }

    @Test
    fun hitomiGgState_computesDeterministicSubdomainAndUrls() {
        val gg = DoujinApiClient.HitomiGgState(
            bPrefix = "1734567890/",
            defaultO = 0,
            altO = 1,
            altCases = setOf(0x312),
            fetchedAtMs = 0L
        )
        // hash ending with "123" -> hex = "3" + "12" = 0x312 -> in altCases -> m = 1 -> w2 / btn
        val altHash = "abcdef0123456789abcdef0123456123"
        assertEquals(0x312, gg.sFromHash(altHash))
        assertEquals("https://w2.gold-usergeneratedcontent.net/1734567890/${0x312}/$altHash.webp", gg.webpPageUrl(altHash))
        assertEquals("https://btn.gold-usergeneratedcontent.net/webpbigtn/3/12/$altHash.webp", gg.coverThumbUrl(altHash))

        // hash ending with "004" -> hex = "4" + "00" = 0x400 -> defaultO = 0 -> w1 / atn
        val defHash = "abcdef0123456789abcdef0123456004"
        assertEquals(0x400, gg.sFromHash(defHash))
        assertEquals("https://w1.gold-usergeneratedcontent.net/1734567890/${0x400}/$defHash.webp", gg.webpPageUrl(defHash))
        assertEquals("https://atn.gold-usergeneratedcontent.net/webpbigtn/4/00/$defHash.webp", gg.coverThumbUrl(defHash))
    }
}
