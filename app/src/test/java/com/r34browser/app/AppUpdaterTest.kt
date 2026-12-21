package com.r34browser.app

import com.r34browser.app.data.update.AppUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun sanitizeApkFileName_stripsPathTraversalAndUnsafeChars() {
        assertEquals(
            "LewdBox-v2.5.0.apk",
            AppUpdater.sanitizeApkFileName("LewdBox-v2.5.0.apk", "v2.5.0")
        )
        assertEquals(
            "evil.apk",
            AppUpdater.sanitizeApkFileName("../../etc/evil.apk", "v2.5.0")
        )
        assertEquals(
            "LewdBox-v2.5.0.apk",
            AppUpdater.sanitizeApkFileName("not_an_apk.txt", "v2.5.0")
        )
        assertEquals(
            "LewdBox-v2.5.0.apk",
            AppUpdater.sanitizeApkFileName("..apk", "v2.5.0")
        )
    }

    @Test
    fun parseExpectedSha256_requiresExactFilenameMatchAndValidHex() {
        val validHash = "984286a09beee75edb615e9571bcb83ba68369705fbd43ab4de6aa4d0fdc1b40"
        val otherHash = "b154be1a40050dffb4b0d98298973088d304de1d68ee7179f557d24cb59f5d42"
        val body = """
            $otherHash  OtherApp-v1.0.0.apk
            $validHash *LewdBox-v2.5.0.apk
        """.trimIndent()

        assertEquals(validHash, AppUpdater.parseExpectedSha256(body, "LewdBox-v2.5.0.apk"))
        // Must NOT fall back to matching OtherApp-v1.0.0.apk when target filename is absent
        assertNull(AppUpdater.parseExpectedSha256(body, "LewdBox-v9.9.9.apk"))
        // Rejects malformed / short hashes
        assertNull(AppUpdater.parseExpectedSha256("not_a_valid_hash  LewdBox-v2.5.0.apk", "LewdBox-v2.5.0.apk"))
    }

    @Test
    fun isRemoteVersionNewer_handlesSemverAndPreReleaseSuffixes() {
        assertTrue(AppUpdater.isRemoteVersionNewer("2.4.0", "2.5.0"))
        assertTrue(AppUpdater.isRemoteVersionNewer("2.4.0-debug", "2.4.1"))
        assertTrue(AppUpdater.isRemoteVersionNewer("2.4.9", "2.10.0"))
        assertFalse(AppUpdater.isRemoteVersionNewer("2.5.0", "2.5.0"))
        assertFalse(AppUpdater.isRemoteVersionNewer("2.5.0", "2.4.9"))
    }
}
