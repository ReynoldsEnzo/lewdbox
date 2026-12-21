package com.r34browser.app

import com.r34browser.app.data.api.NetworkConfig
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.FormatFilter
import com.r34browser.app.data.model.MediaType
import com.r34browser.app.data.model.Post
import com.r34browser.app.data.prefs.SettingsRepository
import com.r34browser.app.data.security.PinHasher
import com.r34browser.app.data.security.WebViewHostPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreLogicTest {

    @Test
    fun pinHasher_saltedPbkdf2_verifiesCorrectAndRejectsWrong() {
        val hash1 = PinHasher.hashPin("1337")
        val hash2 = PinHasher.hashPin("1337")
        assertTrue(hash1.startsWith("pbkdf2$"))
        assertNotEquals("Salts must be random per hash", hash1, hash2)
        assertTrue(PinHasher.verifyPin("1337", hash1))
        assertTrue(PinHasher.verifyPin("1337", hash2))
        assertFalse(PinHasher.verifyPin("1338", hash1))
        assertFalse(PinHasher.verifyPin("", hash1))
    }

    @Test
    fun pinHasher_legacyPlaintextFallback_worksUntilUpgraded() {
        assertTrue(PinHasher.isLegacyPlaintext("4242"))
        assertFalse(PinHasher.isLegacyPlaintext(PinHasher.hashPin("4242")))
        assertFalse(PinHasher.isLegacyPlaintext(""))
        assertTrue(PinHasher.verifyPin("4242", "4242"))
        assertFalse(PinHasher.verifyPin("0000", "4242"))
        assertEquals("", PinHasher.hashPin("   "))
    }

    @Test
    fun pinHasher_rejectsOutOfBoundsIterations() {
        // Reject downgrade (< 10_000 iterations) and DoS (> 1_000_000 iterations)
        assertFalse(PinHasher.verifyPin("1234", "pbkdf2\$1\$00112233445566778899aabbccddeeff\$0011223344556677"))
        assertFalse(PinHasher.verifyPin("1234", "pbkdf2\$99999999\$00112233445566778899aabbccddeeff\$0011223344556677"))
    }

    @Test
    fun webViewHostPolicy_blocksLookalikeDomains() {
        assertTrue(WebViewHostPolicy.isHostAllowed("rule34.xxx"))
        assertTrue(WebViewHostPolicy.isHostAllowed("api.rule34.xxx"))
        assertTrue(WebViewHostPolicy.isHostAllowed("challenges.cloudflare.com"))
        assertTrue(WebViewHostPolicy.isHostAllowed("w1.gold-usergeneratedcontent.net"))

        assertFalse(WebViewHostPolicy.isHostAllowed("evilrule34.xxx"))
        assertFalse(WebViewHostPolicy.isHostAllowed("cloudflare.evil.com"))
        assertFalse(WebViewHostPolicy.isHostAllowed("example.com"))
        assertFalse(WebViewHostPolicy.isHostAllowed(""))
    }

    @Test
    fun networkConfig_doesNotLeakRule34RefererToThirdPartyHosts() {
        assertNull(NetworkConfig.refererForHost("api.github.com"))
        assertNull(NetworkConfig.refererForHost("example.org"))
        // Reject lookalike / substring spoofed domains
        assertNull(NetworkConfig.refererForHost("evil-danbooru.com"))
        assertNull(NetworkConfig.refererForHost("redgifs.com.evil.org"))
        assertNull(NetworkConfig.refererForHost("mye621.net"))
        assertNull(NetworkConfig.refererForHost("fake-rule34.xxx"))

        assertEquals("https://rule34.xxx/", NetworkConfig.refererForHost("rule34.xxx"))
        assertEquals("https://rule34.xxx/", NetworkConfig.refererForHost("wimg.rule34.xxx"))
        assertEquals("https://danbooru.donmai.us/", NetworkConfig.refererForHost("cdn.donmai.us"))
        assertEquals("https://hitomi.la/", NetworkConfig.refererForHost("ltn.gold-usergeneratedcontent.net"))
    }

    @Test
    fun settingsRepository_parsesRule34CredentialsQueryString() {
        val parsed = SettingsRepository.parseCredentialsString(
            "&api_key=abc123XYZ_99&user_id=987654"
        )
        assertEquals("987654" to "abc123XYZ_99", parsed)
        assertNull(SettingsRepository.parseCredentialsString("user_id=12345"))
        assertNull(SettingsRepository.parseCredentialsString("invalid"))
    }

    @Test
    fun booruSource_mapsLegacySourcesGracefully() {
        assertEquals(BooruSource.XBOORU, BooruSource.fromName("REALBOORU"))
        assertEquals(BooruSource.KONACHAN, BooruSource.fromName("PAHEAL"))
        assertEquals(BooruSource.DANBOORU, BooruSource.fromName("danbooru"))
        assertEquals(BooruSource.RULE34, BooruSource.fromName("UNKNOWN_SOURCE"))
    }

    @Test
    fun post_formatFiltersAndMediaTypes() {
        val comic = Post(
            id = 1L,
            previewUrl = "https://cdn.example/p.jpg",
            sampleUrl = "https://cdn.example/s.jpg",
            fileUrl = "https://cdn.example/comic.png",
            width = 1000,
            height = 4500,
            owner = "artist",
            rating = "explicit",
            score = 120,
            tags = listOf("comic", "highres"),
            source = ""
        )
        assertEquals(MediaType.IMAGE, comic.mediaType)
        assertTrue(comic.isLongStripComic)
        assertTrue(comic.matchesFormatFilter(FormatFilter.LONG_COMIC))
        assertTrue(comic.matchesFormatFilter(FormatFilter.VERTICAL))
        assertFalse(comic.matchesFormatFilter(FormatFilter.LANDSCAPE))
        assertTrue(comic.matchesFormatFilter(FormatFilter.HD))

        val video = comic.copy(
            id = 2L,
            fileUrl = "https://cdn.example/clip.mp4",
            width = 1920,
            height = 1080,
            tags = listOf("sound", "animation"),
            booruSource = BooruSource.REDGIFS
        )
        assertEquals(MediaType.VIDEO, video.mediaType)
        assertFalse(video.isLongStripComic)
        assertTrue(video.matchesFormatFilter(FormatFilter.LANDSCAPE))
        assertTrue(video.matchesFormatFilter(FormatFilter.SOUND_VIDEO))
    }
}
