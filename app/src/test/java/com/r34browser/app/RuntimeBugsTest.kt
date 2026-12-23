package com.r34browser.app

import com.r34browser.app.data.api.NetworkConfig
import com.r34browser.app.data.api.RedGifsApiClient
import com.r34browser.app.data.api.RedditApiClient
import com.r34browser.app.data.download.MediaDownloader
import com.r34browser.app.data.local.DownloadedMediaEntity
import com.r34browser.app.data.local.toPost
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.MediaType
import com.r34browser.app.data.security.WebViewHostPolicy
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class RuntimeBugsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun captureRequest(
        client: OkHttpClient,
        request: Request
    ): Request {
        var captured: Request? = null
        val offlineClient = client.newBuilder()
            .addInterceptor { chain ->
                captured = chain.request()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        offlineClient.newCall(request).execute().use { }
        return requireNotNull(captured)
    }

    @Test
    fun okHttpInterceptor_preservesCallerAcceptRefererUserAgentAndOrigin() {
        val cookieHits = AtomicInteger(0)
        val client = NetworkConfig.createOkHttpClient {
            cookieHits.incrementAndGet()
            "cf_clearance=abc"
        }

        val kemonoReq = Request.Builder()
            .url("https://kemono.su/api/v1/posts")
            .header("Accept", "application/json, text/css")
            .header("Referer", "https://kemono.su/")
            .build()
        val capturedKemono = captureRequest(client, kemonoReq)
        assertEquals("application/json, text/css", capturedKemono.header("Accept"))
        assertEquals("https://kemono.su/", capturedKemono.header("Referer"))
        assertNull(capturedKemono.header("Cookie"))
        assertEquals(0, cookieHits.get())

        val githubReq = Request.Builder()
            .url("https://api.github.com/repos/foo/bar/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .build()
        val capturedGithub = captureRequest(client, githubReq)
        assertEquals("application/vnd.github+json", capturedGithub.header("Accept"))
        assertNull(capturedGithub.header("Referer"))
        assertEquals(0, cookieHits.get())
    }

    @Test
    fun okHttpInterceptor_onlyQueriesCookiesForCloudflareDoujinHosts() {
        val cookieHits = AtomicInteger(0)
        val client = NetworkConfig.createOkHttpClient {
            cookieHits.incrementAndGet()
            "cf_clearance=valid_token"
        }

        // Regular booru/API requests must not trigger CookieManager overhead
        captureRequest(client, Request.Builder().url("https://api.rule34.xxx/index.php").build())
        captureRequest(client, Request.Builder().url("https://danbooru.donmai.us/posts.json").build())
        captureRequest(client, Request.Builder().url("https://api.redgifs.com/v2/feeds").build())
        assertEquals(0, cookieHits.get())

        // Cloudflare-protected doujin host should attach WebView cookies
        val nhCaptured = captureRequest(client, Request.Builder().url("https://nhentai.net/api/galleries/all").build())
        assertEquals("cf_clearance=valid_token", nhCaptured.header("Cookie"))
        assertEquals(1, cookieHits.get())
    }

    @Test
    fun okHttpInterceptor_domainMatchingDoesNotSpoofOnSubstring() {
        assertFalse(NetworkConfig.needsWebViewCookies("evil-nhentai.net"))
        assertTrue(NetworkConfig.needsWebViewCookies("t.nhentai.net"))
        assertEquals(NetworkConfig.USER_AGENT, NetworkConfig.defaultUserAgentForHost("fake-reddit.com"))
        assertEquals(NetworkConfig.REDDIT_USER_AGENT, NetworkConfig.defaultUserAgentForHost("www.reddit.com"))
    }

    @Test
    fun mediaDownloader_resolveFileExtension_handlesExtensionlessUrlsAndFragments() {
        // Must NEVER slice host TLD ".it/abc" as extension!
        assertEquals(
            "mp4",
            MediaDownloader.resolveFileExtension(
                url = "https://v.redd.it/abc123/DASH_720",
                contentType = "video/mp4; charset=binary",
                fallbackMediaType = MediaType.VIDEO
            )
        )
        assertEquals(
            "webp",
            MediaDownloader.resolveFileExtension(
                url = "https://cdn.example.com/media/12345?token=xyz#section",
                contentType = "image/webp",
                fallbackMediaType = MediaType.IMAGE
            )
        )
        assertEquals(
            "png",
            MediaDownloader.resolveFileExtension(
                url = "https://img.example.org/files/image.PNG?size=orig#top",
                contentType = null,
                fallbackMediaType = MediaType.IMAGE
            )
        )
        // Non-media extensions like .php fall back to Content-Type / MediaType
        assertEquals(
            "gif",
            MediaDownloader.resolveFileExtension(
                url = "https://example.org/serve.php?id=99",
                contentType = null,
                fallbackMediaType = MediaType.GIF
            )
        )
        // Host-only URL with no path must not treat ".com" as extension
        assertEquals(
            "jpg",
            MediaDownloader.resolveFileExtension(
                url = "https://example.com",
                contentType = null,
                fallbackMediaType = MediaType.IMAGE
            )
        )
    }

    @Test
    fun mediaDownloader_snapshotKeysNeverCollideWithVideosOrRapidSnapshots() {
        val (id1, key1, file1) = MediaDownloader.generateSnapshotIdentity(BooruSource.RULE34, 12345L, 10_100L, nowMs = 1_700_000_000_000L)
        val (id2, key2, file2) = MediaDownloader.generateSnapshotIdentity(BooruSource.RULE34, 12345L, 10_800L, nowMs = 1_700_000_000_000L)

        assertNotEquals(id1, id2)
        assertNotEquals(key1, key2)
        assertNotEquals(file1, file2)
        assertTrue(key1.startsWith("SNAPSHOT:RULE34:12345:"))
        assertNotEquals("RULE34:12345", key1)

        // Discovery must keep snapshots separate from parent video downloads
        val (videoKey, videoId) = MediaDownloader.discoveredPostKeyAndId("r34_12345.mp4", BooruSource.RULE34, 999L)
        val (discSnapKey1, _) = MediaDownloader.discoveredPostKeyAndId(file1, BooruSource.RULE34, 999L)
        val (discSnapKey2, _) = MediaDownloader.discoveredPostKeyAndId(file2, BooruSource.RULE34, 999L)
        assertEquals("RULE34:12345", videoKey)
        assertEquals(12345L, videoId)
        assertNotEquals(videoKey, discSnapKey1)
        assertNotEquals(discSnapKey1, discSnapKey2)
        assertTrue(discSnapKey1.startsWith("SNAPSHOT:RULE34:"))

        // Converting a snapshot entity to Post must preserve its customPostKey for deletion/lookups
        val entity = DownloadedMediaEntity(
            postKey = key1,
            id = id1,
            booruSource = BooruSource.RULE34.name,
            fileName = file1,
            localUri = "file:///tmp/$file1",
            localPath = "/tmp/$file1",
            mediaType = MediaType.IMAGE.name,
            width = 1920,
            height = 1080,
            score = 10,
            tags = "snapshot",
            isPrivate = true,
            fileSizeBytes = 1024L
        )
        assertEquals(key1, entity.toPost().postKey)
    }

    @Test
    fun webViewHostPolicy_tightensBridgeAllowlist() {
        assertTrue(WebViewHostPolicy.isBridgeHostAllowed("nhentai.net"))
        assertTrue(WebViewHostPolicy.isBridgeHostAllowed("i.nhentai.net"))
        assertTrue(WebViewHostPolicy.isBridgeHostAllowed("hentaifox.com"))
        assertTrue(WebViewHostPolicy.isBridgeHostAllowed("imhentai.xxx"))

        // Interactive challenge / third-party hosts MUST be blocked on the privileged JS bridge
        assertFalse(WebViewHostPolicy.isBridgeHostAllowed("google.com"))
        assertFalse(WebViewHostPolicy.isBridgeHostAllowed("www.google.com"))
        assertFalse(WebViewHostPolicy.isBridgeHostAllowed("gstatic.com"))
        assertFalse(WebViewHostPolicy.isBridgeHostAllowed("challenges.cloudflare.com"))
        assertFalse(WebViewHostPolicy.isBridgeHostAllowed("hcaptcha.com"))
        assertFalse(WebViewHostPolicy.isBridgeHostAllowed("recaptcha.net"))
        assertFalse(WebViewHostPolicy.isBridgeHostAllowed("rule34.xxx"))
        assertFalse(WebViewHostPolicy.isBridgeHostAllowed("evil-nhentai.net"))
        assertFalse(WebViewHostPolicy.isBridgeHostAllowed(""))
    }

    @Test
    fun redditApiClient_unescapesArcticShiftHtmlEntitiesInUrlsAndMetadata() = runBlocking {
        assertEquals(
            "https://preview.redd.it/abc.jpg?width=1080&format=pjpg&auto=webp&s=deadbeef",
            RedditApiClient.unescapeHtmlUrl(
                "https://preview.redd.it/abc.jpg?width=1080&amp;format=pjpg&amp;auto=webp&amp;s=deadbeef"
            )
        )
        assertEquals(
            "Cats & Dogs <HD> \"Best\" 'Art'",
            RedditApiClient.unescapeHtmlText("Cats &amp; Dogs &lt;HD&gt; &quot;Best&quot; &#39;Art&#39;")
        )

        val okHttp = OkHttpClient()
        val redditClient = RedditApiClient(okHttp, RedGifsApiClient(okHttp))
        val arcticGalleryPayload = """
            {
              "id": "abc123",
              "title": "Art &amp; Sketch",
              "permalink": "/r/testsub/comments/abc123/art/?ref=share&amp;utm=1",
              "score": 420,
              "author": "artist1",
              "is_gallery": true,
              "gallery_data": {
                "items": [
                  { "media_id": "m1" },
                  { "media_id": "m2" }
                ]
              },
              "media_metadata": {
                "m1": { "s": { "u": "https://preview.redd.it/m1.png?width=900&amp;format=png&amp;s=sig1", "x": 900, "y": 1200 } },
                "m2": { "s": { "u": "https://preview.redd.it/m2.png?width=900&amp;format=png&amp;s=sig2", "x": 900, "y": 1200 } }
              }
            }
        """.trimIndent()

        val post = redditClient.parseRedditPost(
            obj = json.parseToJsonElement(arcticGalleryPayload).jsonObject,
            subreddit = "testsub",
            videosOnly = false
        )
        assertNotNull(post)
        assertEquals("https://preview.redd.it/m1.png?width=900&format=png&s=sig1", post!!.fileUrl)
        assertEquals(
            listOf(
                "https://preview.redd.it/m1.png?width=900&format=png&s=sig1",
                "https://preview.redd.it/m2.png?width=900&format=png&s=sig2"
            ),
            post.galleryUrls
        )
        assertFalse(post.fileUrl.contains("&amp;"))
        assertFalse(post.source.contains("&amp;"))
    }
}
