package org.nsh07.pomodoro.ui.booru

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.ptilo.core.domain.source.BooruSiteConfig

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal actual fun PtiloBooruWebVerifyDialog(
    site: BooruSiteConfig,
    onDismiss: () -> Unit,
    onApplyCredentials: (cookieHeader: String, userAgent: String) -> Unit
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember(site.id) { mutableStateOf(site.normalizedBaseUrl()) }
    var loadProgress by remember(site.id) { mutableFloatStateOf(0f) }
    var cookieCount by remember(site.id) { mutableIntStateOf(0) }

    fun refreshCookieCount(url: String) {
        val raw = CookieManager.getInstance().getCookie(url).orEmpty()
        cookieCount = raw.split(';').count { it.contains('=') }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text("网页过盾与 Cookie 同步：${site.displayName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHighest,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = currentUrl,
                            style = typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (cookieCount > 0) colorScheme.secondaryContainer else colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = "Cookie $cookieCount",
                            style = typography.labelSmall,
                            color = if (cookieCount > 0) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                    FilledTonalButton(
                        onClick = { webViewRef?.reload() },
                        shape = CircleShape,
                        modifier = Modifier.height(32.dp)
                    ) { Text("刷新", style = typography.labelSmall) }
                }

                if (loadProgress in 0.01f..0.99f) {
                    LinearWavyProgressIndicator(
                        progress = { loadProgress },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = (newProgress / 100f).coerceIn(0f, 1f)
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                        refreshCookieCount(url)
                                    }
                                }
                            }
                            loadUrl(site.normalizedBaseUrl())
                            webViewRef = this
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                        .clip(RoundedCornerShape(18.dp))
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
        confirmButton = {
            Button(
                shape = CircleShape,
                onClick = {
                    val cm = CookieManager.getInstance()
                    cm.flush()
                    val cookie = cm.getCookie(currentUrl)
                        ?: cm.getCookie(site.normalizedBaseUrl())
                        ?: ""
                    val ua = webViewRef?.settings?.userAgentString.orEmpty()
                    onApplyCredentials(cookie.trim(), ua.trim())
                }
            ) {
                Text("提取 Cookie 并保存")
            }
        }
    )
}
