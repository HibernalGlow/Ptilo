package org.ptilo.core.domain.workspace

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

/**
 * 统一来源作用域：Feature 根据 SourceScope 决定单源还是多源协同，而非写死 Workspace 模式。
 */
@Serializable
sealed interface SourceScope {
    @Serializable
    data class Single(val providerInstanceId: String) : SourceScope

    @Serializable
    data class Multiple(val providerInstanceIds: Set<String>) : SourceScope

    @Serializable
    data object AllEnabled : SourceScope

    /**
     * 将当前作用域解析为实际可执行的有序 Provider 实例 ID 列表；
     * 若绑定实例已被移除，自动优雅降级到剩余可用实例而不崩溃。
     */
    fun resolve(enabledInstanceIds: List<String>): List<String> {
        if (enabledInstanceIds.isEmpty()) return emptyList()
        return when (this) {
            is AllEnabled -> enabledInstanceIds
            is Single -> if (providerInstanceId in enabledInstanceIds) {
                listOf(providerInstanceId)
            } else {
                listOf(enabledInstanceIds.first())
            }
            is Multiple -> {
                val valid = enabledInstanceIds.filter { it in providerInstanceIds }
                valid.ifEmpty { enabledInstanceIds }
            }
        }
    }

    fun scopeId(): String = when (this) {
        is AllEnabled -> "all"
        is Single -> providerInstanceId
        is Multiple -> providerInstanceIds.sorted().joinToString("+")
    }
}

@Serializable
data class FeatureStateKey(
    val workspaceId: String,
    val featureId: FeatureId,
    val scopeId: String = "default"
)

/**
 * 单个 Workspace 的导航与功能恢复快照：切换空间时不重置导航、搜索条件、来源作用域与详情上下文。
 */
@Serializable
data class WorkspaceSessionSnapshot(
    val activeTabName: String? = null,
    val activeSearchInstanceId: String? = null,
    val searchQuery: String = "",
    val galleryScope: SourceScope = SourceScope.AllEnabled,
    val scrollIndex: Int = 0,
    val scrollOffset: Int = 0,
    val selectedDetailKey: String? = null
)

/**
 * 四层状态隔离中的 Workspace & Feature 级状态存储：
 * - 每个 Workspace 拥有独立的 [WorkspaceSessionSnapshot]；
 * - 每个 `(workspaceId, featureId, scopeId)` 拥有独立的查询/过滤键值状态；
 * - 切换 Workspace 时完整保留旧空间状态并立即恢复目标空间状态。
 */
class WorkspaceStateStore {
    private val _sessions = MutableStateFlow<Map<String, WorkspaceSessionSnapshot>>(emptyMap())
    val sessions: StateFlow<Map<String, WorkspaceSessionSnapshot>> = _sessions.asStateFlow()

    private val _featureStates = MutableStateFlow<Map<FeatureStateKey, Map<String, String>>>(emptyMap())
    val featureStates: StateFlow<Map<FeatureStateKey, Map<String, String>>> = _featureStates.asStateFlow()

    fun snapshotFor(workspace: WorkspaceDefinition): WorkspaceSessionSnapshot {
        return _sessions.value[workspace.id] ?: WorkspaceSessionSnapshot(
            activeTabName = workspace.navigation.homeTabName,
            activeSearchInstanceId = workspace.resolveDefaultSearchInstanceId(),
            galleryScope = when (workspace.preferences.defaultGalleryScope) {
                "SINGLE" -> workspace.enabledInstanceIds().firstOrNull()?.let { SourceScope.Single(it) }
                    ?: SourceScope.AllEnabled
                else -> SourceScope.AllEnabled
            }
        )
    }

    fun updateSession(
        workspace: WorkspaceDefinition,
        transform: (WorkspaceSessionSnapshot) -> WorkspaceSessionSnapshot
    ): WorkspaceSessionSnapshot {
        val current = snapshotFor(workspace)
        val next = transform(current)
        _sessions.update { it + (workspace.id to next) }
        return next
    }

    fun readFeatureState(key: FeatureStateKey): Map<String, String> =
        _featureStates.value[key].orEmpty()

    fun writeFeatureState(key: FeatureStateKey, values: Map<String, String>) {
        _featureStates.update { it + (key to values) }
    }

    fun clearWorkspace(workspaceId: String) {
        _sessions.update { it - workspaceId }
        _featureStates.update { map -> map.filterKeys { it.workspaceId != workspaceId } }
    }
}
