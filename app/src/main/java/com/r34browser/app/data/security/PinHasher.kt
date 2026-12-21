package com.r34browser.app.data.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Salted PBKDF2-HMAC-SHA256 PIN hashing with constant-time verification.
 * Format: "pbkdf2$<iterations>$<saltHex>$<hashHex>"
 * Backward-compatible with legacy plaintext PINs so existing installs seamlessly upgrade on next save.
 */
object PinHasher {
    private const val PREFIX = "pbkdf2"
    private const val ITERATIONS = 100_000
    private const val MIN_ITERATIONS = 10_000
    private const val MAX_ITERATIONS = 1_000_000
    private const val KEY_LENGTH_BITS = 256

    fun isLegacyPlaintext(stored: String): Boolean {
        val clean = stored.trim()
        return clean.isNotEmpty() && !clean.startsWith("$PREFIX$")
    }

    fun hashPin(pin: String): String {
        val clean = pin.trim()
        if (clean.isEmpty()) return ""
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val derived = derive(clean, salt, ITERATIONS)
        return "$PREFIX$$ITERATIONS$${salt.toHex()}$${derived.toHex()}"
    }

    fun verifyPin(candidate: String, stored: String): Boolean {
        val cleanStored = stored.trim()
        val cleanCandidate = candidate.trim()
        if (cleanStored.isEmpty() || cleanCandidate.isEmpty()) return false

        if (!cleanStored.startsWith("$PREFIX$")) {
            // Legacy plaintext fallback (constant-time byte compare)
            return MessageDigest.isEqual(
                cleanCandidate.toByteArray(Charsets.UTF_8),
                cleanStored.toByteArray(Charsets.UTF_8)
            )
        }

        val parts = cleanStored.split('$')
        if (parts.size != 4) return false
        val iterations = parts[1].toIntOrNull() ?: return false
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) return false
        val salt = parts[2].hexToBytes() ?: return false
        val expected = parts[3].hexToBytes() ?: return false
        if (salt.isEmpty() || expected.isEmpty()) return false
        val actual = derive(cleanCandidate, salt, iterations)
        return MessageDigest.isEqual(actual, expected)
    }

    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val chars = pin.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_LENGTH_BITS)
        return try {
            val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            skf.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytes(): ByteArray? {
        if (length % 2 != 0) return null
        return runCatching {
            ByteArray(length / 2) { idx ->
                substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }
}

object WebViewHostPolicy {
    private val allowedDomains = setOf(
        "rule34.xxx",
        "redgifs.com",
        "reddit.com",
        "hitomi.la",
        "gold-usergeneratedcontent.net",
        "nhentai.net",
        "hentaifox.com",
        "imhentai.xxx",
        "e-hentai.org",
        "gelbooru.com",
        "danbooru.donmai.us",
        "yande.re",
        "konachan.com",
        "e621.net",
        "xbooru.com",
        "kemono.cr",
        "kemono.su",
        "coomer.st",
        "coomer.su",
        "challenges.cloudflare.com",
        "cloudflare.com",
        "hcaptcha.com",
        "recaptcha.net",
        "google.com",
        "gstatic.com"
    )

    fun isHostAllowed(host: String): Boolean {
        val clean = host.trim().lowercase().trimEnd('.')
        if (clean.isEmpty()) return false
        return allowedDomains.any { domain ->
            clean == domain || clean.endsWith(".$domain")
        }
    }
}
