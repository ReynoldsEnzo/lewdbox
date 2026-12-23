package com.r34browser.app.data.api

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.r34browser.app.data.security.WebViewHostPolicy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.IOException
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

data class WebViewFetchResult(
    val statusCode: Int,
    val body: String
)

/**
 * Executes same-origin fetch() calls inside an offscreen Chromium WebView.
 * Because Chromium WebView shares the exact TLS JA4 fingerprint, native User-Agent,
 * Sec-Ch-Ua headers, and CookieManager cf_clearance cookie earned during verification,
 * Cloudflare-protected APIs (nhentai, HentaiFox, IMHentai) work seamlessly natively.
 *
 * Security & memory hygiene:
 * - Enforces HTTPS + WebViewHostPolicy allowlist before loading or fetching.
 * - Uses unguessable 128-bit cryptographic request nonces to prevent JS callback spoofing.
 * - Disallows mixed HTTP/HTTPS content.
 * - Automatically destroys the offscreen WebView after 60s of inactivity.
 */
class WebViewHttpBridge(private val appContext: Context) {

    private val mutex = Mutex()
    private val secureRandom = SecureRandom()
    private val pendingFetches = ConcurrentHashMap<String, CompletableDeferred<WebViewFetchResult>>()
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var webView: WebView? = null
    private var loadedOrigin: String? = null
    private var pageLoadDeferred: CompletableDeferred<Boolean>? = null
    private var idleCleanupJob: Job? = null

    private fun generateRequestNonce(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private inner class JsCallbackBridge {
        @JavascriptInterface
        fun onFetchResult(reqToken: String, status: Int, body: String) {
            pendingFetches.remove(reqToken)?.complete(WebViewFetchResult(status, body))
        }

        @JavascriptInterface
        fun onFetchError(reqToken: String, errorMessage: String) {
            pendingFetches.remove(reqToken)?.complete(WebViewFetchResult(0, errorMessage))
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun getOrCreateWebViewOnMain(): WebView {
        webView?.let { return it }
        return WebView(appContext).apply {
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = false
            settings.blockNetworkImage = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            // IMPORTANT: Keep native WebView User-Agent so it matches Sec-Ch-Ua & Chromium TLS JA4!
            addJavascriptInterface(JsCallbackBridge(), "LewdBoxBridge")

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val scheme = request?.url?.scheme.orEmpty().lowercase()
                    val host = request?.url?.host.orEmpty().lowercase()
                    return scheme != "https" || !WebViewHostPolicy.isBridgeHostAllowed(host)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    runCatching { CookieManager.getInstance().flush() }
                    NetworkConfig.invalidateWebViewCookieCache()
                    pageLoadDeferred?.complete(true)
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        pageLoadDeferred?.complete(false)
                    }
                }
            }
            webView = this
        }
    }

    private fun scheduleIdleDestroy() {
        idleCleanupJob?.cancel()
        idleCleanupJob = cleanupScope.launch {
            delay(60_000L)
            resetOrigin()
        }
    }

    /**
     * Resets the cached origin and disposes the offscreen WebView so the next fetch
     * starts cleanly with fresh cookies after verification and avoids Chromium leaks.
     */
    suspend fun resetOrigin() = mutex.withLock {
        idleCleanupJob?.cancel()
        idleCleanupJob = null
        loadedOrigin = null
        pageLoadDeferred?.complete(false)
        pageLoadDeferred = null
        val staleTokens = pendingFetches.keys.toList()
        staleTokens.forEach { token ->
            pendingFetches.remove(token)?.complete(WebViewFetchResult(0, "WebView reset"))
        }
        val oldWebView = webView
        webView = null
        if (oldWebView != null) {
            withContext(Dispatchers.Main) {
                runCatching {
                    oldWebView.stopLoading()
                    oldWebView.removeJavascriptInterface("LewdBoxBridge")
                    oldWebView.loadUrl("about:blank")
                    oldWebView.clearHistory()
                    oldWebView.destroy()
                }
            }
        }
    }

    suspend fun fetch(url: String): WebViewFetchResult = mutex.withLock {
        idleCleanupJob?.cancel()
        val uri = Uri.parse(url)
        val scheme = uri.scheme.orEmpty().lowercase()
        val host = uri.host.orEmpty().lowercase()
        val port = uri.port
        if (scheme != "https" ||
            !uri.userInfo.isNullOrEmpty() ||
            (port != -1 && port != 443) ||
            !WebViewHostPolicy.isBridgeHostAllowed(host)
        ) {
            if (webView != null) scheduleIdleDestroy()
            throw SecurityException("Blocked WebView bridge request to disallowed host: $host")
        }
        val origin = "$scheme://$host"

        try {
            // Ensure the hidden WebView is parked on the same origin so fetch() is same-origin (no CORS)
            val originReady = withContext(Dispatchers.Main) {
                val wv = getOrCreateWebViewOnMain()
                if (loadedOrigin != origin) {
                    val loadWait = CompletableDeferred<Boolean>()
                    pageLoadDeferred = loadWait
                    try {
                        wv.loadUrl("$origin/")
                        val ok = withTimeoutOrNull(12_000L) { loadWait.await() } ?: false
                        if (ok) {
                            loadedOrigin = origin
                        }
                        ok
                    } finally {
                        if (pageLoadDeferred === loadWait) {
                            pageLoadDeferred = null
                        }
                    }
                } else {
                    true
                }
            }

            if (!originReady) {
                throw IOException("WebView could not reach $origin (System DNS / VPN may be blocking this domain)")
            }

            val reqToken = generateRequestNonce()
            val deferred = CompletableDeferred<WebViewFetchResult>()
            pendingFetches[reqToken] = deferred

            try {
                val quotedUrl = JSONObject.quote(url)
                val quotedToken = JSONObject.quote(reqToken)
                val js = """
                    (function() {
                        fetch($quotedUrl, {
                            method: 'GET',
                            credentials: 'include',
                            headers: { 'Accept': 'application/json, text/html, */*' }
                        })
                        .then(function(resp) {
                            return resp.text().then(function(txt) {
                                LewdBoxBridge.onFetchResult($quotedToken, resp.status, txt);
                            });
                        })
                        .catch(function(err) {
                            LewdBoxBridge.onFetchError($quotedToken, String(err));
                        });
                    })();
                """.trimIndent()

                withContext(Dispatchers.Main) {
                    getOrCreateWebViewOnMain().evaluateJavascript(js, null)
                }

                val result = withTimeoutOrNull(15_000L) { deferred.await() }
                result ?: throw IOException("WebView fetch timed out for $origin")
            } finally {
                pendingFetches.remove(reqToken)
            }
        } finally {
            if (webView != null) {
                scheduleIdleDestroy()
            }
        }
    }
}
