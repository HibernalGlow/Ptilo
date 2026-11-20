package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.ptilo.core.domain.PtiloSettings

/**
 * 跨平台 OAuth 回调总线（Desktop 由 JavaFX WebView / URL Scheme 触发，Android 由 Deep Link 触发）。
 */
object PtiloOAuthCallbackBus {
    private val _callbacks = MutableSharedFlow<String>(replay = 1, extraBufferCapacity = 8)
    val callbacks = _callbacks.asSharedFlow()

    fun emit(urlOrCode: String) = emitCallback(urlOrCode)

    fun emitCallback(urlOrCode: String) {
        if (urlOrCode.isNotBlank()) {
            _callbacks.tryEmit(urlOrCode)
        }
    }

    fun isPixivCallback(raw: String): Boolean {
        val t = raw.trim()
        return (t.startsWith("pixiv://", ignoreCase = true) || t.contains("auth/pixiv/callback", ignoreCase = true)) &&
            t.contains("code=")
    }
}

/**
 * 独立图片 CDN 通道拉取字节（严格走 Shaft `PixivNetworkFactory.createImageClient`，不与 API 通道混用）。
 */
expect suspend fun fetchPtiloImageBytes(url: String, settings: PtiloSettings): ByteArray?

/**
 * 平台原生图片字节解码：Android 保留原生 `BitmapFactory`，Desktop 使用 Skia。
 */
expect fun decodePtiloImageBitmap(bytes: ByteArray): ImageBitmap?

/**
 * Desktop 端 Skia SVGDOM 实时着色渲染（Android 返回 null 并回退矢量资源）。
 */
@Composable
expect fun rememberPtiloBrandBitmap(
    pxSize: Int,
    primaryRgb: Int?,
    tertiaryRgb: Int?,
    starRgb: Int?
): ImageBitmap?

/**
 * 极简 OAuth 登录窗口唤起器：
 * - 常规打开链接 / 剪贴板 / 文件选择统一直接复用 Compose `LocalUriHandler`、`LocalClipboardManager` 与 Tomato 已有 `FileKit`；
 * - 此处仅保留 OAuth 专用登录窗（Desktop 注入 JavaFX WebView，Android 默认走系统浏览器 / Custom Tabs）。
 */
fun interface PtiloOAuthLoginLauncher {
    fun openLogin(loginUrl: String, onCallbackCaptured: (String) -> Unit, onError: (String) -> Unit)
}

val LocalPtiloOAuthLauncher = staticCompositionLocalOf<PtiloOAuthLoginLauncher?> { null }

/**
 * 仅在 macOS 透明标题栏桌面窗口下需要为左上角红绿灯预留边距，Android 与其他平台为 false。
 */
expect val ptiloNeedsMacTrafficLightInset: Boolean

/**
 * 极简平台文件与目录原生调用（Desktop 使用系统文件对话框与 Desktop.open，Android 返回 false 交由页面引导）。
 */
expect fun openPtiloLocalDirectory(path: String): Boolean

expect fun pickPtiloTextFile(
    title: String,
    extensionFilter: String? = null
): Pair<String, ByteArray>?

expect fun savePtiloTextFile(
    title: String,
    defaultFileName: String,
    content: String
): Result<String>?
