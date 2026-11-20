package org.ptilo.infrastructure.network

import org.ptilo.core.domain.defaultPlatformFileSystem
import java.io.File
import java.util.Properties

/**
 * 读取与持久化 Pixiv OAuth 客户端参数（供 Android / Desktop GUI 与 CLI 共用）。
 * 优先级：
 * 1. 环境变量 PTILO_OAUTH_APP_ID / PTILO_OAUTH_APP_KEY
 * 2. JVM 属性 ptilo.oauth.appId / ptilo.oauth.appKey
 * 3. 本地配置目录下的 oauth.properties
 * 4. 自动复用 Shaft 官方依赖 `com.github.SoxiaLiSA:pixiv-login` 中的 `PixivOAuthConfig.PIXIV_ANDROID`
 */
object OAuthConfigStore {

    private val configFile: File
        get() {
            val fs = defaultPlatformFileSystem()
            return File(fs.joinPath(fs.defaultConfigDir(), "oauth.properties"))
        }

    private val shaftDefaultPair: Pair<String, String> by lazy {
        runCatching {
            val clazz = Class.forName("ceui.pixiv.login.PixivOAuthConfig")
            val androidConfig = clazz.getField("PIXIV_ANDROID").get(null)
            val id = clazz.getMethod("getClientId").invoke(androidConfig) as? String ?: ""
            val secret = clazz.getMethod("getClientSecret").invoke(androidConfig) as? String ?: ""
            id.trim() to secret.trim()
        }.getOrDefault("" to "")
    }

    fun loadAppId(): String =
        resolve("PTILO_OAUTH_APP_ID", "ptilo.oauth.appId", "appId").ifBlank { shaftDefaultPair.first }

    fun loadAppKey(): String =
        resolve("PTILO_OAUTH_APP_KEY", "ptilo.oauth.appKey", "appKey").ifBlank { shaftDefaultPair.second }

    fun isConfigured(): Boolean = loadAppId().isNotBlank() && loadAppKey().isNotBlank()

    fun save(appId: String, appKey: String) {
        val file = configFile
        file.parentFile?.mkdirs()
        val props = Properties().apply {
            setProperty("appId", appId.trim())
            setProperty("appKey", appKey.trim())
        }
        file.outputStream().use { props.store(it, "Ptilo Pixiv OAuth Client Config") }
    }

    private fun resolve(envKey: String, sysPropKey: String, fileKey: String): String {
        System.getenv(envKey)?.takeIf { it.isNotBlank() }?.let { return it.trim() }
        System.getProperty(sysPropKey)?.takeIf { it.isNotBlank() }?.let { return it.trim() }
        val file = configFile
        if (file.exists()) {
            runCatching {
                val props = Properties().apply { file.inputStream().use(::load) }
                props.getProperty(fileKey)?.takeIf { it.isNotBlank() }?.let { return it.trim() }
            }
        }
        return ""
    }
}
