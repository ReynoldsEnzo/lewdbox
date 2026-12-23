package com.r34browser.app

import com.r34browser.app.data.model.AccentTheme
import com.r34browser.app.data.model.BooruSource
import com.r34browser.app.data.model.LayoutMode
import com.r34browser.app.data.model.SearchPreset
import com.r34browser.app.data.prefs.AppSettings
import com.r34browser.app.data.security.PinLockoutPolicy
import com.r34browser.app.data.security.SecretCipher
import com.r34browser.app.data.security.SecretCipherException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.security.KeyStoreException
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class SecurityInvariantsTest {

    private class InMemoryKeyProvider : SecretCipher.KeyProvider {
        private val lock = Any()
        @Volatile
        private var key: SecretKey? = null

        override fun getOrCreateKey(): SecretKey {
            key?.let { return it }
            return synchronized(lock) {
                key?.let { return@synchronized it }
                val gen = KeyGenerator.getInstance("AES").apply { init(256) }
                gen.generateKey().also { key = it }
            }
        }

        override fun invalidateCachedKey() {
            // Keep same in-memory AES key unless explicitly replaced
        }
    }

    @After
    fun tearDown() {
        SecretCipher.resetKeyProviderForTests()
    }

    @Test
    fun secretCipher_encryptsDecryptsRoundTripWithUniqueIvs() {
        SecretCipher.keyProvider = InMemoryKeyProvider()

        val enc1 = SecretCipher.encrypt("my_secret_api_key_123")
        val enc2 = SecretCipher.encrypt("my_secret_api_key_123")

        assertTrue(SecretCipher.isEncrypted(enc1))
        assertTrue(SecretCipher.isEncrypted(enc2))
        assertNotEquals("Each encryption must use a fresh random IV", enc1, enc2)
        assertFalse(enc1.contains("my_secret_api_key_123"))

        assertEquals("my_secret_api_key_123", SecretCipher.decrypt(enc1))
        assertEquals("my_secret_api_key_123", SecretCipher.decrypt(enc2))
        assertEquals("", SecretCipher.encrypt("   "))
        assertEquals("", SecretCipher.decrypt("   "))
    }

    @Test
    fun secretCipher_failsClosedOnEncryptionError_neverReturnsPlaintext() {
        SecretCipher.keyProvider = object : SecretCipher.KeyProvider {
            override fun getOrCreateKey(): SecretKey {
                throw KeyStoreException("Simulated AndroidKeyStore failure")
            }
            override fun invalidateCachedKey() = Unit
        }

        try {
            SecretCipher.encrypt("super_sensitive_api_key")
            fail("Expected SecretCipherException when Keystore fails")
        } catch (expected: SecretCipherException) {
            assertFalse(expected.message.orEmpty().contains("super_sensitive_api_key"))
        }
    }

    @Test
    fun secretCipher_rejectsTamperedOrMalformedPayloadsAndSupportsLegacyPlaintext() {
        SecretCipher.keyProvider = InMemoryKeyProvider()

        // Legacy plaintext values without enc:v1: prefix remain readable for seamless upgrade
        assertEquals("legacy_plain_key", SecretCipher.decrypt("legacy_plain_key"))
        assertFalse(SecretCipher.isEncrypted("legacy_plain_key"))

        // Malformed / truncated / tampered encrypted values fail closed to empty string
        assertEquals("", SecretCipher.decrypt("enc:v1:"))
        assertEquals("", SecretCipher.decrypt("enc:v1:missing_colon"))
        assertEquals("", SecretCipher.decrypt("enc:v1:!!!:!!!"))

        val valid = SecretCipher.encrypt("real_secret")
        val tampered = valid.dropLast(2) + if (valid.endsWith("AA")) "BB" else "AA"
        assertEquals("", SecretCipher.decrypt(tampered))
    }

    @Test
    fun secretCipher_isThreadSafeUnderConcurrentEncryptDecrypt() {
        SecretCipher.keyProvider = InMemoryKeyProvider()
        val pool = Executors.newFixedThreadPool(8)
        try {
            val tasks = (1..40).map { idx ->
                Callable {
                    val secret = "api_key_thread_$idx"
                    val enc = SecretCipher.encrypt(secret)
                    assertTrue(SecretCipher.isEncrypted(enc))
                    assertEquals(secret, SecretCipher.decrypt(enc))
                }
            }
            pool.invokeAll(tasks).forEach { it.get() }
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun pinLockoutPolicy_enforcesMonotonicLockoutAgainstClockTampering() {
        val nowWall = 1_700_000_000_000L
        val nowElapsed = 500_000L
        val lockoutWall = nowWall + 30_000L
        val lockoutElapsed = nowElapsed + 30_000L

        assertTrue(PinLockoutPolicy.isLockedOut(lockoutWall, lockoutElapsed, nowWall, nowElapsed))
        assertEquals(30, PinLockoutPolicy.remainingLockoutSeconds(lockoutWall, lockoutElapsed, nowWall, nowElapsed))

        // Forward wall-clock tampering (user moves clock ahead +1 hour): monotonic clock still locks out
        assertTrue(
            PinLockoutPolicy.isLockedOut(
                lockoutUntilWallMs = lockoutWall,
                lockoutUntilElapsedMs = lockoutElapsed,
                nowWallMs = nowWall + 3_600_000L,
                nowElapsedMs = nowElapsed + 5_000L
            )
        )
        assertEquals(
            25,
            PinLockoutPolicy.remainingLockoutSeconds(
                lockoutUntilWallMs = lockoutWall,
                lockoutUntilElapsedMs = lockoutElapsed,
                nowWallMs = nowWall + 3_600_000L,
                nowElapsedMs = nowElapsed + 5_000L
            )
        )

        // Backward wall-clock tampering is clamped to MAX_LOCKOUT_CLAMP_MS (60s)
        assertEquals(
            60,
            PinLockoutPolicy.remainingLockoutSeconds(
                lockoutUntilWallMs = lockoutWall,
                lockoutUntilElapsedMs = lockoutElapsed,
                nowWallMs = nowWall - 86_400_000L,
                nowElapsedMs = nowElapsed
            )
        )

        // Once both deadlines pass, lockout clears cleanly
        assertFalse(
            PinLockoutPolicy.isLockedOut(
                lockoutUntilWallMs = lockoutWall,
                lockoutUntilElapsedMs = lockoutElapsed,
                nowWallMs = nowWall + 31_000L,
                nowElapsedMs = nowElapsed + 31_000L
            )
        )
        assertEquals(
            0,
            PinLockoutPolicy.remainingLockoutSeconds(
                lockoutUntilWallMs = lockoutWall,
                lockoutUntilElapsedMs = lockoutElapsed,
                nowWallMs = nowWall + 31_000L,
                nowElapsedMs = nowElapsed + 31_000L
            )
        )
    }

    @Test
    fun decoySettings_stripsAllSecretsPrivateListsAndUnsafeSources() {
        val realSettings = AppSettings(
            userId = "99999",
            apiKey = "secret_r34_key",
            gelbooruUserId = "88888",
            gelbooruApiKey = "secret_gel_key",
            activeBooru = BooruSource.REDGIFS,
            activeSubreddit = "private_sub",
            savedSubreddits = listOf("private_sub_1", "private_sub_2"),
            blacklist = listOf("very_private_tag_1", "very_private_tag_2"),
            gridColumns = 3,
            layoutMode = LayoutMode.FEED,
            recordHistory = true,
            biometricLock = true,
            privacyScreen = true,
            hideFromGallery = true,
            discreetIcon = true,
            showWebMode = true,
            panicShakeEnabled = true,
            customPin = "pbkdf2\$100000\$00\$11",
            decoyPin = "pbkdf2\$100000\$22\$33",
            failedPinAttempts = 3,
            pinLockoutUntilMs = 123456L,
            pinLockoutElapsedMs = 654321L,
            accentTheme = AccentTheme.PURPLE,
            pureAmoledBlack = true,
            defaultMinScore = 50,
            searchPresets = listOf(SearchPreset("priv_1", "Secret Preset", "secret_tag"))
        )

        val decoyWithCreds = AppSettings.decoyFrom(realSettings)
        assertEquals("", decoyWithCreds.userId)
        assertEquals("", decoyWithCreds.apiKey)
        assertEquals("", decoyWithCreds.gelbooruUserId)
        assertEquals("", decoyWithCreds.gelbooruApiKey)
        assertEquals("", decoyWithCreds.customPin)
        assertEquals("", decoyWithCreds.decoyPin)
        assertEquals(0, decoyWithCreds.failedPinAttempts)
        assertEquals(0L, decoyWithCreds.pinLockoutUntilMs)
        assertEquals(0L, decoyWithCreds.pinLockoutElapsedMs)
        assertEquals(BooruSource.RULE34, decoyWithCreds.activeBooru)
        assertEquals(AppSettings.DEFAULT_BLACKLIST, decoyWithCreds.blacklist)
        assertEquals(AppSettings.DEFAULT_SAVED_SUBREDDITS, decoyWithCreds.savedSubreddits)
        assertEquals(AppSettings.DEFAULT_SEARCH_PRESETS, decoyWithCreds.searchPresets)
        assertFalse(decoyWithCreds.showWebMode)
        assertFalse(decoyWithCreds.biometricLock)
        assertFalse(decoyWithCreds.discreetIcon)
        assertFalse(decoyWithCreds.recordHistory)
        assertFalse(decoyWithCreds.hideFromGallery)
        assertEquals(0, decoyWithCreds.defaultMinScore)
        // Benign visual/UX preferences preserved
        assertEquals(AccentTheme.PURPLE, decoyWithCreds.accentTheme)
        assertTrue(decoyWithCreds.pureAmoledBlack)
        assertEquals(3, decoyWithCreds.gridColumns)
        assertEquals(LayoutMode.FEED, decoyWithCreds.layoutMode)
        assertTrue(decoyWithCreds.privacyScreen)
        assertTrue(decoyWithCreds.panicShakeEnabled)

        // Without Rule34 creds, Decoy falls back to Danbooru (no API key needed) instead of prompting for login
        val decoyWithoutCreds = AppSettings.decoyFrom(realSettings.copy(userId = "", apiKey = ""))
        assertEquals(BooruSource.DANBOORU, decoyWithoutCreds.activeBooru)
    }
}
