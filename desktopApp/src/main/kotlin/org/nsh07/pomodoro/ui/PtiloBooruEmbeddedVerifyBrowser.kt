package org.nsh07.pomodoro.ui

import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.scene.Scene
import javafx.scene.web.WebView
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.FlowLayout
import java.net.CookieHandler
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.JButton
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JTextField
import javax.swing.SwingUtilities
import javax.swing.WindowConstants

/**
 * 桌面端内置浏览器过盾与 Cookie 同步窗口（基于 JavaFX WebView）：
 * - 直接在应用内打开受 Cloudflare / 登录保护的 Booru 站点
 * - 通过全局 `CookieManager` 捕获完整站点 Cookie（含 `HttpOnly` 的 `cf_clearance`）与真实 `User-Agent`
 * - 用户点击「提取 Cookie 并保存」后自动回填至站点配置并关闭窗口
 */
object PtiloBooruEmbeddedVerifyBrowser {

    private val cookieManager: CookieManager by lazy {
        val existing = CookieHandler.getDefault() as? CookieManager
        existing ?: CookieManager(null, CookiePolicy.ACCEPT_ALL).also {
            CookieHandler.setDefault(it)
        }
    }

    fun open(
        siteName: String,
        targetUrl: String,
        onExtracted: (cookieHeader: String, userAgent: String) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        return runCatching {
            cookieManager
            Platform.setImplicitExit(false)

            SwingUtilities.invokeLater {
                val finished = AtomicBoolean(false)
                val frame = JFrame("Ptilo — 网页过盾与 Cookie 同步 ($siteName)").apply {
                    defaultCloseOperation = WindowConstants.DISPOSE_ON_CLOSE
                    preferredSize = Dimension(960, 720)
                    layout = BorderLayout()
                }

                val urlField = JTextField(targetUrl).apply { isEditable = false }
                val statusLabel = JLabel("正在加载 $targetUrl ...")
                val jfxPanel = JFXPanel()

                val reloadBtn = JButton("刷新")
                val extractBtn = JButton("提取 Cookie 并保存")

                val topBar = JPanel(BorderLayout(6, 4)).apply {
                    val actions = JPanel(FlowLayout(FlowLayout.RIGHT, 6, 0)).apply {
                        add(reloadBtn)
                        add(extractBtn)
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
                        val defaultUa =
                            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15"
                        engine.userAgent = defaultUa

                        engine.locationProperty().addListener { _, _, newLoc ->
                            if (!newLoc.isNullOrBlank()) {
                                SwingUtilities.invokeLater {
                                    urlField.text = newLoc
                                    statusLabel.text = "完成人机验证或登录后点击右上角「提取 Cookie 并保存」"
                                }
                            }
                        }

                        SwingUtilities.invokeLater {
                            reloadBtn.addActionListener {
                                Platform.runLater { engine.reload() }
                            }
                            extractBtn.addActionListener {
                                Platform.runLater {
                                    val currentLoc = engine.location?.takeIf { it.isNotBlank() } ?: targetUrl
                                    val ua = engine.userAgent?.takeIf { it.isNotBlank() } ?: defaultUa
                                    val storeHeader = buildCookieHeader(currentLoc, targetUrl)
                                    val jsCookie = runCatching {
                                        engine.executeScript("document.cookie")?.toString().orEmpty()
                                    }.getOrDefault("")
                                    val merged = mergeCookies(storeHeader, jsCookie)
                                    if (finished.compareAndSet(false, true)) {
                                        SwingUtilities.invokeLater {
                                            frame.dispose()
                                        }
                                        onExtracted(merged, ua)
                                    }
                                }
                            }
                        }

                        jfxPanel.scene = Scene(webView)
                        engine.load(targetUrl)
                    }.onFailure { err ->
                        SwingUtilities.invokeLater {
                            frame.dispose()
                            onError("内置浏览器初始化失败：${err.message}")
                        }
                    }
                }
            }
            true
        }.getOrElse { err ->
            onError("无法启动内置过盾浏览器：${err.message}")
            false
        }
    }

    private fun buildCookieHeader(vararg urls: String): String {
        val pairs = LinkedHashMap<String, String>()
        val store = cookieManager.cookieStore
        val hosts = urls.mapNotNull { runCatching { URI(it).host?.lowercase() }.getOrNull() }.toSet()
        for (url in urls) {
            val uri = runCatching { URI(url) }.getOrNull() ?: continue
            store.get(uri).forEach { c ->
                if (!c.hasExpired()) pairs[c.name] = c.value
            }
        }
        store.cookies.forEach { c ->
            val domain = c.domain?.trimStart('.')?.lowercase().orEmpty()
            if (!c.hasExpired() && hosts.any { h -> h == domain || h.endsWith(".$domain") }) {
                pairs.putIfAbsent(c.name, c.value)
            }
        }
        return pairs.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun mergeCookies(primary: String, secondary: String): String {
        val map = LinkedHashMap<String, String>()
        fun ingest(raw: String) {
            raw.split(';').forEach { part ->
                val idx = part.indexOf('=')
                if (idx > 0) {
                    val k = part.substring(0, idx).trim()
                    val v = part.substring(idx + 1).trim()
                    if (k.isNotEmpty()) map[k] = v
                }
            }
        }
        ingest(secondary)
        ingest(primary)
        return map.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }
}
