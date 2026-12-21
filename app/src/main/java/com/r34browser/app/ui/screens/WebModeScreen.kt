package com.r34browser.app.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.r34browser.app.data.prefs.SettingsRepository

private const val API_LOGIN_URL = "https://rule34.xxx/index.php?page=account&s=login"
private const val API_OPTIONS_URL = "https://rule34.xxx/index.php?page=account&s=options"
private const val HOME_URL = "https://rule34.xxx/index.php?page=post&s=list"

private fun isLoggedInToRule34(): Boolean {
    val cookies = runCatching { CookieManager.getInstance().getCookie("https://rule34.xxx/") }.getOrNull().orEmpty()
    return cookies.contains("user_id=") && !cookies.contains("user_id=;")
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebModeScreen(
    apiHelperMode: Boolean,
    initialUrl: String? = null,
    cloudflareVerifyMode: Boolean = false,
    onCredentialsDetected: (userId: String, apiKey: String) -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    val startUrl = when {
        !initialUrl.isNullOrBlank() -> initialUrl
        apiHelperMode -> if (isLoggedInToRule34()) API_OPTIONS_URL else API_LOGIN_URL
        else -> HOME_URL
    }
    var currentUrl by remember { mutableStateOf(startUrl) }
    var progress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var sslBlockError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { CookieManager.getInstance().flush() }
        }
    }

    fun scanPageForApiCredentials(autoTriggered: Boolean = false) {
        val wv = webViewRef ?: return
        val js = """
            (function() {
                var txt = document.body ? document.body.innerText : '';
                var inputs = Array.from(document.querySelectorAll('input, textarea')).map(e => e.value || '').join(' ');
                return txt + ' ' + inputs;
            })();
        """.trimIndent()
        wv.evaluateJavascript(js) { rawResult ->
            val unescaped = rawResult.orEmpty()
                .replace("\\u0026", "&")
                .replace("\\n", " ")
                .replace("\\\"", "\"")
            val parsed = SettingsRepository.parseCredentialsString(unescaped)
            if (parsed != null) {
                onCredentialsDetected(parsed.first, parsed.second)
            } else if (!autoTriggered) {
                if (!isLoggedInToRule34()) {
                    onMessage("You must sign in first! Tap \"1. Login\" to sign in, then \"2. Options\".")
                } else {
                    onMessage("No key generated yet: scroll to bottom of Options → API Access Credentials → Generate New Key & Save, then tap Detect.")
                }
            } else if (isLoggedInToRule34()) {
                // Logged in on Options page, key not generated yet — scroll directly to bottom where API Access Credentials lives!
                wv.evaluateJavascript("window.scrollTo(0, document.body.scrollHeight);", null)
                onMessage("Scroll bottom → API Access Credentials → check 'Generate New Key' & Save, then tap Detect.")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                runCatching { CookieManager.getInstance().flush() }
                onBack()
            }) {
                Icon(Icons.Default.Close, contentDescription = "Close")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        apiHelperMode -> "Get Free API Key"
                        cloudflareVerifyMode -> "Session Verification"
                        else -> "Built-in Browser"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = currentUrl,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { webViewRef?.goBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { webViewRef?.goForward() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { webViewRef?.reload() }) {
                Icon(Icons.Default.Refresh, contentDescription = "Reload", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { webViewRef?.loadUrl(startUrl) }) {
                Icon(Icons.Default.Home, contentDescription = "Home", modifier = Modifier.size(20.dp))
            }
        }

        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (apiHelperMode) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Step 1: Sign in to your free rule34.xxx account (API key only appears when logged in). Step 2: Open Options → bottom (API Access Credentials) → Generate Key & Save. Step 3: Tap Detect.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { webViewRef?.loadUrl(API_LOGIN_URL) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("1. Login", fontSize = 11.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { webViewRef?.loadUrl(API_OPTIONS_URL) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("2. Options", fontSize = 11.sp, maxLines = 1)
                        }
                        Button(
                            onClick = { scanPageForApiCredentials(autoTriggered = false) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("3. Detect", fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
        } else if (cloudflareVerifyMode) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Once the page loads, tap \"Done\" to return natively.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            webViewRef?.evaluateJavascript(
                                """
                                (function(){
                                    var st = document.createElement('style');
                                    st.innerHTML = '* { filter: none !important; -webkit-filter: none !important; backdrop-filter: none !important; } body, html { overflow: auto !important; pointer-events: auto !important; }';
                                    document.head.appendChild(st);
                                    document.querySelectorAll('div, section').forEach(function(el) {
                                        var cs = window.getComputedStyle(el);
                                        if ((cs.position === 'fixed' || cs.position === 'absolute') && parseInt(cs.zIndex || '0', 10) >= 999 && el.innerText.trim().length < 220 && !el.querySelector('iframe[src*="cloudflare"], iframe[src*="turnstile"]')) {
                                            el.style.display = 'none';
                                        }
                                    });
                                })();
                                """.trimIndent(),
                                null
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Unblur", fontSize = 11.sp)
                    }
                    Button(
                        onClick = {
                            runCatching { CookieManager.getInstance().flush() }
                            onBack()
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Done", fontSize = 11.sp)
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.javaScriptCanOpenWindowsAutomatically = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.setSupportMultipleWindows(false)
                        // Keep native WebView User-Agent so Sec-Ch-Ua, JA4 TLS fingerprint, and WebViewHttpBridge match 100%!

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val scheme = request?.url?.scheme.orEmpty().lowercase()
                                if (cloudflareVerifyMode && scheme == "https") {
                                    return false
                                }
                                val host = request?.url?.host.orEmpty().lowercase()
                                val allowed = host.endsWith("rule34.xxx") ||
                                    host.endsWith("redgifs.com") ||
                                    host.endsWith("reddit.com") ||
                                    host.endsWith("hitomi.la") ||
                                    host.endsWith("gold-usergeneratedcontent.net") ||
                                    host.endsWith("nhentai.net") ||
                                    host.endsWith("hentaifox.com") ||
                                    host.endsWith("imhentai.xxx") ||
                                    host.endsWith("e-hentai.org") ||
                                    host.endsWith("gelbooru.com") ||
                                    host.endsWith("danbooru.donmai.us") ||
                                    host.endsWith("yande.re") ||
                                    host.endsWith("konachan.com") ||
                                    host.endsWith("e621.net") ||
                                    host.endsWith("xbooru.com") ||
                                    host.endsWith("kemono.cr") ||
                                    host.endsWith("kemono.su") ||
                                    host.endsWith("coomer.st") ||
                                    host.endsWith("coomer.su") ||
                                    host.contains("cloudflare") ||
                                    host.contains("hcaptcha") ||
                                    host.contains("turnstile") ||
                                    host.contains("recaptcha") ||
                                    host.endsWith("google.com") ||
                                    host.endsWith("gstatic.com") ||
                                    host.contains("challenges.")
                                return !allowed
                            }

                            override fun onPageStarted(
                                view: WebView?,
                                url: String?,
                                favicon: android.graphics.Bitmap?
                            ) {
                                sslBlockError = null
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    val desc = error?.description?.toString().orEmpty()
                                    if (desc.contains("SSL", ignoreCase = true) ||
                                        desc.contains("RESET", ignoreCase = true) ||
                                        desc.contains("REFUSED", ignoreCase = true)
                                    ) {
                                        sslBlockError = desc
                                    }
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                val loadedUrl = url.orEmpty()
                                currentUrl = loadedUrl
                                if (loadedUrl.startsWith("http")) {
                                    runCatching { CookieManager.getInstance().flush() }
                                }
                                // Only hide ad widgets in regular Web Mode (never hide #header or iframes during login/verification!)
                                if (!cloudflareVerifyMode && !apiHelperMode) {
                                    view?.evaluateJavascript(
                                        """
                                        (function(){
                                            var style = document.createElement('style');
                                            style.innerHTML = '.exo-native-widget, .ad-banner, .advert { display: none !important; }';
                                            document.head.appendChild(style);
                                        })();
                                        """.trimIndent(),
                                        null
                                    )
                                }
                                if (apiHelperMode) {
                                    when {
                                        // After logging in on rule34.xxx, it lands on Account Home — jump straight to Options!
                                        loadedUrl.contains("page=account") && loadedUrl.contains("s=home") -> {
                                            view?.loadUrl(API_OPTIONS_URL)
                                        }
                                        loadedUrl.contains("s=options") -> {
                                            if (!isLoggedInToRule34()) {
                                                onMessage("Please sign in first — API Access Credentials only appear when logged in.")
                                                view?.loadUrl(API_LOGIN_URL)
                                            } else {
                                                scanPageForApiCredentials(autoTriggered = true)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        loadUrl(startUrl)
                        webViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            sslBlockError?.let { err ->
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Blocked by System DNS / VPN ($err)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = "Android WebView uses your phone's System DNS/VPN (not in-app DoH). To unblock this site in WebView, set Android Settings → Connections → Private DNS → one.one.one.one, or switch to Hitomi / E-Hentai which work natively without Cloudflare!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    sslBlockError = null
                                    webViewRef?.reload()
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Retry") }
                            OutlinedButton(
                                onClick = onBack,
                                modifier = Modifier.weight(1f)
                            ) { Text("Go Back") }
                        }
                    }
                }
            }
        }
    }
}
