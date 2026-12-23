package com.r34browser.app

import com.r34browser.app.data.api.KemonoApiClient
import com.r34browser.app.data.api.MissingAuthException
import com.r34browser.app.data.api.NetworkConfig
import com.r34browser.app.data.api.RedGifsApiClient
import com.r34browser.app.data.api.RedditApiClient
import com.r34browser.app.data.api.Rule34ApiClient
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.MediaFilter
import com.r34browser.app.data.model.SortMode
import com.r34browser.app.data.model.TagCategory
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.data.repository.ApiCredentials
import com.r34browser.app.data.repository.BooruRepository
import com.r34browser.app.ui.ExploreUiState
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class BooruRepositoryMockWebServerTest {

    private lateinit var server: MockWebServer
    private lateinit var okHttpClient: OkHttpClient
    private lateinit var repository: BooruRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()

        // Redirect all outbound HTTPS requests to MockWebServer while keeping NetworkConfig's interceptor active.
        val baseClient = NetworkConfig.createOkHttpClient { null }
        okHttpClient = baseClient.newBuilder()
            .addInterceptor { chain ->
                val orig = chain.request()
                val redirected = orig.url.newBuilder()
                    .scheme(server.url("/").scheme)
                    .host(server.hostName)
                    .port(server.port)
                    .build()
                chain.proceed(
                    orig.newBuilder()
                        .url(redirected)
                        .header("X-Original-Host", orig.url.host)
                        .build()
                )
            }
            .build()

        val rule34 = Rule34ApiClient(okHttpClient)
        val redGifs = RedGifsApiClient(okHttpClient)
        val reddit = RedditApiClient(okHttpClient, redGifs)
        val kemono = KemonoApiClient(okHttpClient)
        repository = BooruRepository(rule34, redGifs, reddit, kemono)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun rule34FetchPosts_sendsCredentialsAndParsesResponse() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    [
                      {
                        "id": 9001,
                        "preview_url": "https://wimg.rule34.xxx/thumbnails/9001.jpg",
                        "sample_url": "https://wimg.rule34.xxx/samples/9001.jpg",
                        "file_url": "https://wimg.rule34.xxx/images/9001.png",
                        "width": 1600,
                        "height": 900,
                        "owner": "tester",
                        "rating": "explicit",
                        "score": 120,
                        "tags": "highres landscape"
                      }
                    ]
                    """.trimIndent()
                )
        )

        val settings = AppSettings(
            activeBooru = BooruSource.RULE34,
            blacklist = listOf("gore")
        )
        val posts = repository.fetchExplorePage(
            state = ExploreUiState(
                queryTags = listOf("landscape"),
                sortMode = SortMode.TOP_SCORE,
                mediaFilter = MediaFilter.ALL
            ),
            effectiveSettings = settings,
            credentials = ApiCredentials(r34UserId = "42", r34ApiKey = "secret_key"),
            isDecoySafeMode = false,
            page = 0
        )

        assertEquals(1, posts.size)
        assertEquals("RULE34:9001", posts.first().postKey)
        assertEquals(120, posts.first().score)

        val recorded = server.takeRequest()
        assertEquals("api.rule34.xxx", recorded.getHeader("X-Original-Host"))
        assertEquals("42", recorded.requestUrl?.queryParameter("user_id"))
        assertEquals("secret_key", recorded.requestUrl?.queryParameter("api_key"))
        val tagsParam = recorded.requestUrl?.queryParameter("tags").orEmpty()
        assertTrue(tagsParam.contains("landscape"))
        assertTrue(tagsParam.contains("-gore"))
        assertTrue(tagsParam.contains("sort:score:desc"))
    }

    @Test
    fun rule34FetchPosts_throwsMissingAuthExceptionWhenApiRequiresCredentials() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("Missing authentication. Go to api.rule34.xxx for more information")
        )

        try {
            repository.fetchExplorePage(
                state = ExploreUiState(
                    queryTags = emptyList(),
                    sortMode = SortMode.RECENT,
                    mediaFilter = MediaFilter.ALL
                ),
                effectiveSettings = AppSettings(activeBooru = BooruSource.RULE34),
                credentials = ApiCredentials(),
                isDecoySafeMode = false,
                page = 0
            )
            fail("Expected MissingAuthException")
        } catch (_: MissingAuthException) {
            // expected
        }
    }

    @Test
    fun redditFetchPosts_fallsBackToArcticShiftOn403AndUnescapesUrls() = runBlocking {
        // 1. Direct Reddit returns 403
        server.enqueue(MockResponse().setResponseCode(403).setBody("Blocked"))
        // 2. Arctic Shift mirror returns HTML-escaped Reddit payload
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "data": [
                        {
                          "id": "rpost1",
                          "title": "Sunset &amp; Clouds",
                          "permalink": "/r/wallpaper/comments/rpost1/sunset/?a=1&amp;b=2",
                          "score": 310,
                          "author": "photographer",
                          "created_utc": 1700000100,
                          "url_overridden_by_dest": "https://i.redd.it/sunset.jpg?width=1080&amp;s=abc",
                          "preview": {
                            "images": [
                              {
                                "source": {
                                  "url": "https://preview.redd.it/sunset.jpg?width=640&amp;auto=webp&amp;s=xyz",
                                  "width": 1920,
                                  "height": 1080
                                }
                              }
                            ]
                          }
                        }
                      ]
                    }
                    """.trimIndent()
                )
        )

        val posts = repository.fetchExplorePage(
            state = ExploreUiState(
                queryTags = emptyList(),
                sortMode = SortMode.TOP_SCORE,
                mediaFilter = MediaFilter.ALL
            ),
            effectiveSettings = AppSettings(activeBooru = BooruSource.REDDIT, activeSubreddit = "wallpaper"),
            credentials = ApiCredentials(),
            isDecoySafeMode = false,
            page = 0
        )

        assertEquals(1, posts.size)
        val post = posts.first()
        assertEquals(BooruSource.REDDIT, post.booruSource)
        assertEquals("https://i.redd.it/sunset.jpg?width=1080&s=abc", post.fileUrl)
        assertEquals("https://preview.redd.it/sunset.jpg?width=640&auto=webp&s=xyz", post.previewUrl)
        assertFalse(post.fileUrl.contains("&amp;"))
        assertFalse(post.previewUrl.contains("&amp;"))

        val firstReq = server.takeRequest()
        val secondReq = server.takeRequest()
        assertEquals("www.reddit.com", firstReq.getHeader("X-Original-Host"))
        assertEquals("arctic-shift.photon-reddit.com", secondReq.getHeader("X-Original-Host"))
    }

    @Test
    fun kemonoFetchPosts_preservesCustomAcceptHeaderAndFallsBackToMirror() = runBlocking {
        // Primary mirror kemono.cr fails with 503
        server.enqueue(MockResponse().setResponseCode(503).setBody("Unavailable"))
        // Secondary mirror kemono.su succeeds
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    [
                      {
                        "id": "k1",
                        "user": "creator_a",
                        "service": "fanbox",
                        "title": "Illustration Pack",
                        "file": { "path": "/ab/cd/art1.png" },
                        "attachments": [
                          { "path": "/ef/gh/art2.png" }
                        ]
                      }
                    ]
                    """.trimIndent()
                )
        )

        val posts = repository.fetchExplorePage(
            state = ExploreUiState(
                queryTags = listOf("illustration"),
                sortMode = SortMode.RECENT,
                mediaFilter = MediaFilter.ALL
            ),
            effectiveSettings = AppSettings(activeBooru = BooruSource.KEMONO),
            credentials = ApiCredentials(),
            isDecoySafeMode = false,
            page = 0
        )

        assertEquals(1, posts.size)
        assertEquals("https://kemono.su/data/ab/cd/art1.png", posts.first().fileUrl)
        assertEquals(2, posts.first().galleryUrls.size)

        val primaryReq = server.takeRequest()
        val mirrorReq = server.takeRequest()
        assertEquals("kemono.cr", primaryReq.getHeader("X-Original-Host"))
        assertEquals("application/json, text/css", primaryReq.getHeader("Accept"))
        assertEquals("https://kemono.cr/", primaryReq.getHeader("Referer"))
        assertEquals("kemono.su", mirrorReq.getHeader("X-Original-Host"))
        assertEquals("application/json, text/css", mirrorReq.getHeader("Accept"))
        assertEquals("https://kemono.su/", mirrorReq.getHeader("Referer"))
    }

    @Test
    fun fetchCommentsTagCategoriesAndMergeCache_parseJsonAndRespectBound() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    [
                      { "id": "11", "post_id": "555", "creator": "alice", "created_at": "2026-01-01", "body": "Great art!" },
                      { "id": "12", "post_id": "555", "creator": "bob", "created_at": "2026-01-02", "body": "   " }
                    ]
                    """.trimIndent()
                )
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    [
                      { "name": "artist_name", "type": 1 },
                      { "name": "series_name", "type": 3 }
                    ]
                    """.trimIndent()
                )
        )

        val comments = repository.fetchComments(555L, ApiCredentials(r34UserId = "42", r34ApiKey = "k"))
        assertEquals(1, comments.size)
        assertEquals(11L, comments.first().id)
        assertEquals("alice", comments.first().creator)
        assertEquals("Great art!", comments.first().body)

        val categories = repository.fetchTagCategories(
            listOf("artist_name", "series_name"),
            ApiCredentials(r34UserId = "42", r34ApiKey = "k")
        )
        assertEquals(TagCategory.ARTIST, categories["artist_name"])
        assertEquals(TagCategory.COPYRIGHT, categories["series_name"])

        val oversized = (1..750).associate { "tag_$it" to TagCategory.GENERAL }
        repository.mergeTagCategories(oversized)
        assertTrue(repository.tagCategoryCache.value.size <= 600)
    }
}
