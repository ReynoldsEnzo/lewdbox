package com.r34browser.app.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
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
import com.r34browser.app.data.api.NetworkConfig
import com.r34browser.app.data.prefs.SettingsRepository

private const val API_OPTIONS_URL = "https://rule34.xxx/index.php?page=account&s=options"
private const val HOME_URL = "https://rule34.xxx/index.php?page=post&s=list"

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
        apiHelperMode -> API_OPTIONS_URL
        else -> HOME_URL
    }
    var currentUrl by remember { mutableStateOf(startUrl) }
    var progress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { CookieManager.getInstance().flush() }
        }
    }

    fun scanPageForApiCredentials() {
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
            } else {
                onMessage("API key not detected on this page. Sign in, then scroll to the bottom of Account → Options.")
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Sign in, then open Options (bottom: API Access Credentials) and tap Detect.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { webViewRef?.loadUrl(API_OPTIONS_URL) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Options", fontSize = 11.sp)
                    }
                    Button(
                        onClick = { scanPageForApiCredentials() },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Detect", fontSize = 11.sp)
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
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Once the page loads, tap \"Done\" to return to the native reader.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            runCatching { CookieManager.getInstance().flush() }
                            onBack()
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Done", fontSize = 12.sp)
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
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.setSupportMultipleWindows(false)
                        settings.userAgentString = NetworkConfig.USER_AGENT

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
                                val host = request?.url?.host.orEmpty().lowercase()
                                val allowed = host.endsWith("rule34.xxx") ||
                                    host.endsWith("redgifs.com") ||
                                    host.endsWith("reddit.com") ||
                                    host.endsWith("nhentai.net") ||
                                    host.endsWith("hentaifox.com") ||
                                    host.endsWith("imhentai.xxx") ||
                                    host.endsWith("e-hentai.org") ||
                                    host.endsWith("gelbooru.com") ||
                                    host.endsWith("danbooru.donmai.us") ||
                                    host.endsWith("yande.re") ||
                                    host.endsWith("e621.net") ||
                                    host.endsWith("realbooru.com") ||
                                    host.endsWith("rule34.paheal.net") ||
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

                            override fun onPageFinished(view: WebView?, url: String?) {
                                val loadedUrl = url.orEmpty()
                                currentUrl = loadedUrl
                                runCatching { CookieManager.getInstance().flush() }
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
                                            scanPageForApiCredentials()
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
        }
    }
}
