package org.nsh07.pomodoro.ui

import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.scene.Scene
import javafx.scene.web.WebView
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.JButton
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JTextField
import javax.swing.SwingUtilities
import javax.swing.WindowConstants

/**
 * 桌面端内置浏览器登录窗口（基于 JavaFX WebView）：
 * - 直接在应用内打开 Pixiv OAuth PKCE 登录页
 * - 实时监听 `WebEngine.locationProperty()`，在 Pixiv 重定向至 `pixiv://account/login?code=...`
 *   或 `auth/pixiv/callback?code=...` 的瞬间自动拦截授权码、关闭窗口并完成换票登录
 */
object PtiloEmbeddedLoginBrowser {

    fun open(
        loginUrl: String,
        onCallbackCaptured: (String) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        return runCatching {
            // 确保在关闭登录窗口后 JavaFX 平台线程不被永久退出，方便下次再次打开登录窗
            Platform.setImplicitExit(false)

            SwingUtilities.invokeLater {
                val handled = AtomicBoolean(false)
                val frame = JFrame("Ptilo — Pixiv 内置登录浏览器").apply {
                    defaultCloseOperation = WindowConstants.DISPOSE_ON_CLOSE
                    preferredSize = Dimension(520, 760)
                    layout = BorderLayout()
                }

                val urlField = JTextField(loginUrl).apply { isEditable = false }
                val statusLabel = JLabel("正在加载 Pixiv 登录页...")
                val jfxPanel = JFXPanel()

                val reloadBtn = JButton("刷新")
                val copyBtn = JButton("复制当前链接").apply {
                    addActionListener {
                        runCatching {
                            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(urlField.text), null)
                            statusLabel.text = "已复制当前链接"
                        }
                    }
                }

                val topBar = JPanel(BorderLayout(6, 4)).apply {
                    val actions = JPanel(FlowLayout(FlowLayout.RIGHT, 4, 0)).apply {
                        add(reloadBtn)
                        add(copyBtn)
                    }
                    add(urlField, BorderLayout.CENTER)
                    add(actions, BorderLayout.EAST)
                }

                frame.add(topBar, BorderLayout.NORTH)
                frame.add(jfxPanel, BorderLayout.CENTER)
                frame.add(statusLabel, BorderLayout.SOUTH)
                frame.pack()
                frame.setLocationRelativeTo(null)
                frame.isVisible = true

                Platform.runLater {
                    runCatching {
                        val webView = WebView()
                        val engine = webView.engine
                        engine.userAgent =
                            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15"

                        fun tryIntercept(rawUrl: String?): Boolean {
                            val u = rawUrl?.trim().orEmpty()
                            if (u.isBlank()) return false
                            if (PtiloOAuthCallbackBus.isPixivCallback(u) && handled.compareAndSet(false, true)) {
                                SwingUtilities.invokeLater {
                                    statusLabel.text = "已捕获 Pixiv 回调，正在完成登录..."
                                    frame.dispose()
                                }
                                PtiloOAuthCallbackBus.emit(u)
                                onCallbackCaptured(u)
                                return true
                            }
                            return false
                        }

                        engine.locationProperty().addListener { _, _, newLocation ->
                            if (!tryIntercept(newLocation) && !newLocation.isNullOrBlank()) {
                                SwingUtilities.invokeLater {
                                    urlField.text = newLocation
                                    statusLabel.text = "请在页面中完成 Pixiv 账号登录"
                                }
                            }
                        }

                        // 部分情况下 pixiv:// 自定义协议会在 WebEngine 触发 loadWorker 失败，提前从 message/location 兜底捕获
                        engine.loadWorker.exceptionProperty().addListener { _, _, ex ->
                            val loc = engine.location
                            if (!tryIntercept(loc) && ex != null) {
                                val msg = ex.message.orEmpty()
                                if (!tryIntercept(msg)) {
                                    SwingUtilities.invokeLater {
                                        statusLabel.text = "页面提示: ${msg.take(80)}"
                                    }
                                }
                            }
                        }

                        SwingUtilities.invokeLater {
                            reloadBtn.addActionListener {
                                Platform.runLater { engine.reload() }
                            }
                        }

                        jfxPanel.scene = Scene(webView)
                        engine.load(loginUrl)
                    }.onFailure { err ->
                        SwingUtilities.invokeLater {
                            frame.dispose()
                            onError("内置浏览器初始化失败: ${err.message}")
                        }
                    }
                }
            }
            true
        }.getOrElse { err ->
            onError("无法启动内置浏览器: ${err.message}")
            false
        }
    }
}
