package org.nsh07.pomodoro.ui

import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor

@Volatile
private var desktopUriHandlerInstalled = false

/**
 * 桌面端 OAuth 回调扩展（复用 `shared` 中统一的 `PtiloOAuthCallbackBus`）：
 * 1. 通过 macOS/JVM `Desktop.setOpenURIHandler` 捕获系统级 `pixiv://account/login?code=...` 回调；
 * 2. 提供剪贴板读取辅助方法供开发模式自动识别。
 */
fun PtiloOAuthCallbackBus.installDesktopUriHandler() {
    if (desktopUriHandlerInstalled) return
    desktopUriHandlerInstalled = true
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

fun PtiloOAuthCallbackBus.readClipboardText(): String? = runCatching {
    val clipboard = Toolkit.getDefaultToolkit().systemClipboard
    if (clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
        clipboard.getData(DataFlavor.stringFlavor) as? String
    } else null
}.getOrNull()
