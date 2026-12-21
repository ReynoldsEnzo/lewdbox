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
                onMessage("Clé non détectée sur cette page. Connecte-toi puis va dans Account → Options tout en bas.")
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
                Icon(Icons.Default.Close, contentDescription = "Fermer")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        apiHelperMode -> "Récupération clé API (gratuit)"
                        cloudflareVerifyMode -> "Vérification session"
                        else -> "Navigateur intégré"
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
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Précédent", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { webViewRef?.goForward() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Suivant", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { webViewRef?.reload() }) {
                Icon(Icons.Default.Refresh, contentDescription = "Recharger", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = { webViewRef?.loadUrl(startUrl) }) {
                Icon(Icons.Default.Home, contentDescription = "Accueil", modifier = Modifier.size(20.dp))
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
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Connecte-toi puis touche Détecter sur la page Options (en bas : API Access Credentials).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { scanPageForApiCredentials() },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Détecter", fontSize = 12.sp)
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
                        text = "Une fois la page chargée, touche « Terminé » pour revenir au lecteur natif.",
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
                        Text("Terminé", fontSize = 12.sp)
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
                                    host.endsWith("e-hentai.org") ||
                                    host.endsWith("gelbooru.com") ||
                                    host.endsWith("danbooru.donmai.us") ||
                                    host.endsWith("e621.net") ||
                                    host.endsWith("realbooru.com") ||
                                    host.contains("cloudflare") ||
                                    host.contains("hcaptcha") ||
                                    host.contains("turnstile") ||
                                    host.contains("challenges.")
                                return !allowed
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                currentUrl = url.orEmpty()
                                runCatching { CookieManager.getInstance().flush() }
                                if (!cloudflareVerifyMode) {
                                    view?.evaluateJavascript(
                                        """
                                        (function(){
                                            var style = document.createElement('style');
                                            style.innerHTML = 'iframe, .exo-native-widget, [id*="ad"], [class*="ad-"], #notice { display: none !important; }';
                                            document.head.appendChild(style);
                                        })();
                                        """.trimIndent(),
                                        null
                                    )
                                }
                                if (apiHelperMode && url.orEmpty().contains("s=options")) {
                                    scanPageForApiCredentials()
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
