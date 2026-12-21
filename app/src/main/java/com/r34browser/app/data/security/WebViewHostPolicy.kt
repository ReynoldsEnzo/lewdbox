package com.r34browser.app.data.security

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
