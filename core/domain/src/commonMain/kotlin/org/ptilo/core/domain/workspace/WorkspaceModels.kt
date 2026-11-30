package org.ptilo.core.domain.workspace

import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruPresetSites
import org.ptilo.core.domain.source.BooruSiteConfig

object ProviderIds {
    const val PIXIV = "pixiv"
    const val DANBOORU_V2 = "danbooru_v2"
    const val GELBOORU_DAPI = "gelbooru_dapi"
    const val MOEBOORU = "moebooru"
    const val E621 = "e621"
    const val WALLHAVEN = "wallhaven"
    const val ANIME_PICTURES = "anime_pictures"
    const val ZIPLINE_PLUGIN = "zipline_plugin"

    fun fromBooruEngine(engineType: BooruEngineType): String = when (engineType) {
        BooruEngineType.DANBOORU_V2 -> DANBOORU_V2
        BooruEngineType.GELBOORU_DAPI -> GELBOORU_DAPI
        BooruEngineType.MOEBOORU -> MOEBOORU
        BooruEngineType.E621 -> E621
        BooruEngineType.WALLHAVEN -> WALLHAVEN
        BooruEngineType.ANIME_PICTURES -> ANIME_PICTURES
    }
}

@Serializable
enum class FeatureId(val displayName: String) {
    GALLERY("图库浏览"),
    DETAIL("作品详情"),
    SEARCH("搜索"),
    TAG_EXPLORER("标签探索"),
    COLLECTION("收藏与留存"),
    DOWNLOAD("下载中心"),
    HISTORY("浏览历史"),
    PIXIV_FOLLOWING("画师关注"),
    PIXIV_RANKING("Pixiv 榜单"),
    PIXIV_NOVEL("轻小说"),
    BOORU_SITE_MANAGER("Booru 站点管理"),
    BOORU_POOLS("Booru 图集池")
}

/**
 * Workspace 与全局注册 Provider 实例之间的绑定关系：
 * - [providerId] 表示适配器协议族（如 `pixiv` / `danbooru_v2` / `wallhaven`）；
 * - [instanceId] 指向全局注册的具体实例 ID（如 `pixiv` / `booru.safebooru_donmai` / 自定义站点 ID）。
 */
@Serializable
data class ProviderBinding(
    val providerId: String,
    val instanceId: String,
    val enabled: Boolean = true,
    val options: Map<String, String> = emptyMap()
)

@Serializable
data class WorkspaceNavigationConfig(
    /** 空列表表示沿用用户全局 Dock 配置；非空时按顺序过滤并渲染当前空间的主导航 Tab。 */
    val visibleTabNames: List<String> = emptyList(),
    val homeTabName: String = "RECOMMEND"
)

@Serializable
data class WorkspacePreferences(
    val defaultGalleryScope: String = "ALL_ENABLED",
    val defaultSearchInstanceId: String? = null,
    val accentColorArgb: Long = 0L
)

/**
 * 动态工作空间定义（无硬编码模式枚举）：
 * 任何空间都是 `一组 ProviderBinding + 一组 FeatureId + 一套 NavigationConfig`。
 */
@Serializable
data class WorkspaceDefinition(
    val id: String,
    val name: String,
    val icon: String = "PT",
    val subtitle: String = "",
    val providers: List<ProviderBinding> = emptyList(),
    val features: Set<FeatureId> = setOf(
        FeatureId.GALLERY,
        FeatureId.DETAIL,
        FeatureId.SEARCH,
        FeatureId.COLLECTION,
        FeatureId.DOWNLOAD,
        FeatureId.HISTORY
    ),
    val navigation: WorkspaceNavigationConfig = WorkspaceNavigationConfig(),
    val preferences: WorkspacePreferences = WorkspacePreferences(),
    val builtIn: Boolean = false,
    val pinned: Boolean = false,
    val lastUsedAt: Long = 0L
) {
    fun enabledBindings(): List<ProviderBinding> = providers.filter { it.enabled && it.instanceId.isNotBlank() }

    fun enabledInstanceIds(): List<String> = enabledBindings().map { it.instanceId }.distinct()

    fun hasProvider(providerId: String): Boolean = enabledBindings().any { it.providerId == providerId }

    fun hasInstance(instanceId: String): Boolean = enabledBindings().any { it.instanceId == instanceId }

    fun withRemovedInstance(instanceId: String): WorkspaceDefinition {
        val remaining = providers.filterNot { it.instanceId == instanceId }
        val nextDefaultSearch = preferences.defaultSearchInstanceId
            ?.takeUnless { it == instanceId }
            ?: remaining.firstOrNull { it.enabled }?.instanceId
        return copy(
            providers = remaining,
            preferences = preferences.copy(defaultSearchInstanceId = nextDefaultSearch)
        )
    }

    fun resolveDefaultSearchInstanceId(): String? {
        val enabledIds = enabledInstanceIds()
        val preferred = preferences.defaultSearchInstanceId
        if (preferred != null && preferred in enabledIds) return preferred
        return enabledIds.firstOrNull()
    }
}

@Serializable
data class WorkspaceSettings(
    val activeWorkspaceId: String = WorkspacePresets.ID_PTILO,
    val workspaces: List<WorkspaceDefinition> = WorkspacePresets.defaults()
) {
    fun activeWorkspace(): WorkspaceDefinition =
        workspaces.firstOrNull { it.id == activeWorkspaceId }
            ?: workspaces.firstOrNull()
            ?: WorkspacePresets.ptiloWorkspace()

    fun orderedWorkspaces(): List<WorkspaceDefinition> =
        workspaces.sortedWith(
            compareByDescending<WorkspaceDefinition> { it.pinned }
                .thenByDescending { it.id == activeWorkspaceId }
                .thenByDescending { it.lastUsedAt }
        )

    fun switchTo(workspaceId: String, nowMs: Long = currentTimeMillis()): WorkspaceSettings {
        if (workspaces.none { it.id == workspaceId }) return this
        return copy(
            activeWorkspaceId = workspaceId,
            workspaces = workspaces.map { ws ->
                if (ws.id == workspaceId) ws.copy(lastUsedAt = nowMs) else ws
            }
        )
    }

    fun upsertWorkspace(definition: WorkspaceDefinition): WorkspaceSettings {
        val exists = workspaces.any { it.id == definition.id }
        val nextList = if (exists) {
            workspaces.map { if (it.id == definition.id) definition else it }
        } else {
            workspaces + definition
        }
        return copy(workspaces = nextList)
    }

    fun deleteWorkspace(workspaceId: String): WorkspaceSettings {
        val remaining = workspaces.filterNot { it.id == workspaceId }
        if (remaining.isEmpty()) return this
        val nextActive = if (activeWorkspaceId == workspaceId) remaining.first().id else activeWorkspaceId
        return copy(activeWorkspaceId = nextActive, workspaces = remaining)
    }

    fun moveWorkspace(fromIndex: Int, toIndex: Int): WorkspaceSettings {
        if (fromIndex !in workspaces.indices || toIndex !in workspaces.indices || fromIndex == toIndex) return this
        val mutable = workspaces.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        return copy(workspaces = mutable)
    }
}

object WorkspacePresets {
    const val ID_PTILO = "ptilo"
    const val ID_BOORUFLOW = "booruflow"
    const val ID_UNIFIED = "unified"

    fun ptiloWorkspace(): WorkspaceDefinition = WorkspaceDefinition(
        id = ID_PTILO,
        name = "Ptilo",
        icon = "PT",
        subtitle = "Pixiv 独立空间",
        providers = listOf(ProviderBinding(ProviderIds.PIXIV, SourceIds.PIXIV, enabled = true)),
        features = setOf(
            FeatureId.GALLERY,
            FeatureId.DETAIL,
            FeatureId.SEARCH,
            FeatureId.TAG_EXPLORER,
            FeatureId.COLLECTION,
            FeatureId.DOWNLOAD,
            FeatureId.HISTORY,
            FeatureId.PIXIV_FOLLOWING,
            FeatureId.PIXIV_RANKING,
            FeatureId.PIXIV_NOVEL
        ),
        navigation = WorkspaceNavigationConfig(
            visibleTabNames = emptyList(),
            homeTabName = "RECOMMEND"
        ),
        preferences = WorkspacePreferences(
            defaultGalleryScope = "SINGLE",
            defaultSearchInstanceId = SourceIds.PIXIV
        ),
        builtIn = true,
        pinned = true
    )

    fun booruFlowWorkspace(booruSites: List<BooruSiteConfig> = BooruPresetSites.defaults()): WorkspaceDefinition {
        val bindings = booruSites.filter { it.enabled }.map { site ->
            ProviderBinding(
                providerId = ProviderIds.fromBooruEngine(site.engineType),
                instanceId = site.id,
                enabled = true
            )
        }
        return WorkspaceDefinition(
            id = ID_BOORUFLOW,
            name = "BooruFlow",
            icon = "BF",
            subtitle = "Booru 多图源空间",
            providers = bindings,
            features = setOf(
                FeatureId.GALLERY,
                FeatureId.DETAIL,
                FeatureId.SEARCH,
                FeatureId.TAG_EXPLORER,
                FeatureId.COLLECTION,
                FeatureId.DOWNLOAD,
                FeatureId.HISTORY,
                FeatureId.BOORU_SITE_MANAGER,
                FeatureId.BOORU_POOLS
            ),
            navigation = WorkspaceNavigationConfig(
                visibleTabNames = listOf("DISCOVER", "FOLLOWING", "SEARCH", "LIBRARY", "DOWNLOADS", "SETTINGS"),
                homeTabName = "DISCOVER"
            ),
            preferences = WorkspacePreferences(
                defaultGalleryScope = "ALL_ENABLED",
                defaultSearchInstanceId = bindings.firstOrNull()?.instanceId
            ),
            builtIn = true
        )
    }

    fun unifiedWorkspace(booruSites: List<BooruSiteConfig> = BooruPresetSites.defaults()): WorkspaceDefinition {
        val booruBindings = booruSites.filter { it.enabled }.map { site ->
            ProviderBinding(
                providerId = ProviderIds.fromBooruEngine(site.engineType),
                instanceId = site.id,
                enabled = true
            )
        }
        return WorkspaceDefinition(
            id = ID_UNIFIED,
            name = "Unified",
            icon = "UN",
            subtitle = "Pixiv + Booru 混合空间",
            providers = listOf(ProviderBinding(ProviderIds.PIXIV, SourceIds.PIXIV, enabled = true)) + booruBindings,
            features = FeatureId.entries.toSet(),
            navigation = WorkspaceNavigationConfig(
                visibleTabNames = emptyList(),
                homeTabName = "DISCOVER"
            ),
            preferences = WorkspacePreferences(
                defaultGalleryScope = "ALL_ENABLED",
                defaultSearchInstanceId = SourceIds.PIXIV
            ),
            builtIn = true
        )
    }

    fun defaults(booruSites: List<BooruSiteConfig> = BooruPresetSites.defaults()): List<WorkspaceDefinition> = listOf(
        ptiloWorkspace(),
        booruFlowWorkspace(booruSites),
        unifiedWorkspace(booruSites)
    )
}
