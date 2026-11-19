package org.nsh07.pomodoro.ui

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor

/**
 * 桌面端 OAuth 回调总线：
 * 1. 通过 macOS/JVM `Desktop.setOpenURIHandler` 捕获系统级 `pixiv://account/login?code=...` 回调；
 * 2. 提供剪贴板监听辅助方法，在开发模式（未打包 `.app` 时）复制回调链接或 DevTools `callback?code=...` 即自动识别。
 */
object PtiloOAuthCallbackBus {
    private val _callbacks = MutableSharedFlow<String>(replay = 1, extraBufferCapacity = 4)
    val callbacks: SharedFlow<String> = _callbacks.asSharedFlow()

    @Volatile
    private var installed = false

    fun installDesktopUriHandler() {
        if (installed) return
        installed = true
        runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.APP_OPEN_URI)) {
                Desktop.getDesktop().setOpenURIHandler { event ->
                    val uri = event.uri?.toString().orEmpty()
                    if (isPixivCallback(uri)) {
                        emit(uri)
                    }
                }
            }
        }
    }

    fun emit(uri: String) {
        _callbacks.tryEmit(uri)
    }

    fun isPixivCallback(text: String): Boolean {
        val t = text.trim()
        return (t.startsWith("pixiv://", ignoreCase = true) || t.contains("auth/pixiv/callback", ignoreCase = true)) &&
            t.contains("code=")
    }

    fun readClipboardText(): String? = runCatching {
        val clipboard = Toolkit.getDefaultToolkit().systemClipboard
        if (clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
            clipboard.getData(DataFlavor.stringFlavor) as? String
        } else null
    }.getOrNull()
}
