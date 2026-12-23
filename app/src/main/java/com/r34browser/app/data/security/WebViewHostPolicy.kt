package com.r34browser.app.data.security

object WebViewHostPolicy {
    /**
     * Interactive browser allowlist for WebModeScreen (includes auth/CAPTCHA challenge hosts
     * required for interactive sign-in and Cloudflare verification).
     */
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

    /**
     * Strict allowlist for WebViewHttpBridge, which exposes a @JavascriptInterface.
     * Restricted exclusively to the Cloudflare-fronted doujin origins actually fetched via bridge.
     */
    private val bridgeAllowedDomains = setOf(
        "nhentai.net",
        "hentaifox.com",
        "imhentai.xxx"
    )

    private fun matchesAny(host: String, domains: Set<String>): Boolean {
        val clean = host.trim().lowercase().trimEnd('.')
        if (clean.isEmpty()) return false
        return domains.any { domain ->
            clean == domain || clean.endsWith(".$domain")
        }
    }

    fun isHostAllowed(host: String): Boolean = matchesAny(host, allowedDomains)

    fun isBridgeHostAllowed(host: String): Boolean = matchesAny(host, bridgeAllowedDomains)
}
