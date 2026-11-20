package org.ptilo.plugin.api

import kotlinx.serialization.Serializable

/**
 * 通用插件最小化权限声明（与任何宿主业务解耦）。
 */
@Serializable
enum class PluginPermission {
    /** 允许通过宿主受控 HTTP 代理发起外部网络只读请求 */
    NETWORK_READ,
    /** 允许使用分配给本插件的独立键值对存储 */
    STORAGE_KV,
    /** 允许读取宿主提供的只读数据（不含凭据/Token/数据库直连） */
    HOST_READ,
    /** 允许执行宿主写入类操作（需用户显式二次授权） */
    HOST_WRITE,
    /** 允许注册命令扩展点 */
    COMMANDS,
    /** 允许监听宿主生命周期与业务事件 */
    EVENTS,
    /** 允许注册搜索与筛选排序扩展点 */
    SEARCH_EXTENSION,
    /** 允许向宿主 MCP 服务注册可调用工具 */
    MCP_TOOLS
}

/**
 * 通用插件元数据（对应插件包内的 `plugin.json`）。
 */
@Serializable
data class PluginManifest(
    val id: String,
    val name: String,
    val version: String,
    val description: String = "",
    val author: String = "",
    val minHostVersion: String = "1.0.0",
    val entrypoint: String = "main",
    val permissions: List<PluginPermission> = emptyList(),
    val capabilities: List<String> = emptyList(),
    val supportedPlatforms: List<String> = listOf("android", "desktop", "cli", "mcp"),
    val packageExtension: String = ".ptplugin",
    val ziplineManifestPath: String = "manifest.zipline.json",
    val homepage: String = "",
    val updateUrl: String = "",
    val publisherKeyId: String = "",
    val signature: String = ""
)

@Serializable
data class HostCapabilities(
    val hostId: String,
    val hostVersion: String,
    val platform: String,
    val supportsNetwork: Boolean = true,
    val supportsStorage: Boolean = true,
    val supportsCommands: Boolean = true,
    val supportsMcp: Boolean = false,
    val grantedPermissions: List<PluginPermission> = emptyList()
)

@Serializable
enum class PluginLifecycleState {
    INSTALLED,
    ENABLED,
    STARTING,
    ACTIVE,
    DISABLED,
    PENDING_PERMISSION_APPROVAL,
    ERROR,
    STOPPED
}

@Serializable
data class InstalledPluginRecord(
    val manifest: PluginManifest,
    val installDir: String,
    val packageSha256: String,
    val enabled: Boolean,
    val approvedPermissions: List<PluginPermission>,
    val pendingNewPermissions: List<PluginPermission> = emptyList(),
    val state: PluginLifecycleState = if (enabled) PluginLifecycleState.ENABLED else PluginLifecycleState.DISABLED,
    val installedAt: Long = 0L,
    val updatedAt: Long = 0L,
    val lastError: String? = null
)

/**
 * SemVer 版本兼容性校验工具。
 */
object PluginVersionCompat {
    private data class SemVer(val major: Int, val minor: Int, val patch: Int) : Comparable<SemVer> {
        override fun compareTo(other: SemVer): Int {
            if (major != other.major) return major.compareTo(other.major)
            if (minor != other.minor) return minor.compareTo(other.minor)
            return patch.compareTo(other.patch)
        }
    }

    private fun parse(raw: String): SemVer? {
        val core = raw.trim().removePrefix("v").substringBefore('-').substringBefore('+')
        val parts = core.split('.')
        if (parts.isEmpty()) return null
        val major = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val patch = parts.getOrNull(2)?.toIntOrNull() ?: 0
        return SemVer(major, minor, patch)
    }

    fun isHostCompatible(hostVersion: String, minRequiredHostVersion: String): Boolean {
        val host = parse(hostVersion) ?: return true
        val required = parse(minRequiredHostVersion) ?: return true
        return host >= required
    }

    fun isNewerVersion(candidateVersion: String, currentVersion: String): Boolean {
        val candidate = parse(candidateVersion) ?: return candidateVersion != currentVersion
        val current = parse(currentVersion) ?: return candidateVersion != currentVersion
        return candidate > current
    }
}
