package org.nsh07.pomodoro.ui.booru

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import org.ptilo.core.domain.source.BooruSiteConfig

/**
 * 桌面端内置浏览器过盾启动器端口（由 `desktopApp` 注入基于 JavaFX WebView 的实现，保持 `shared` 零耦合）。
 */
fun interface PtiloDesktopWebVerifyLauncher {
    fun open(
        siteName: String,
        targetUrl: String,
        onExtracted: (cookieHeader: String, userAgent: String) -> Unit,
        onError: (String) -> Unit
    ): Boolean
}

val LocalPtiloDesktopWebVerifyLauncher = staticCompositionLocalOf<PtiloDesktopWebVerifyLauncher?> { null }

/**
 * 跨平台网页过盾（Cloudflare / 登录验证）与 Cookie/UA 同步弹窗：
 * - Android 端使用原生 WebView + CookieManager 自动提取 Cookie 与 User-Agent；
 * - Desktop JVM 端优先调用内置 JavaFX WebView 自动捕获完整 Cookie（含 HttpOnly），并保留系统浏览器 + 手动粘贴降级与即时连通性诊断。
 */
@Composable
internal expect fun PtiloBooruWebVerifyDialog(
    site: BooruSiteConfig,
    onDismiss: () -> Unit,
    onApplyCredentials: (cookieHeader: String, userAgent: String) -> Unit
)
