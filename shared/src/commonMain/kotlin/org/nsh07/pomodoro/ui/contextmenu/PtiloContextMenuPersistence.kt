package org.nsh07.pomodoro.ui.contextmenu

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class MenuCustomizationRecord(
    val pinMap: Map<String, String> = emptyMap(),
    val orderMap: Map<String, List<String>> = emptyMap()
)

/**
 * 跨平台上下文菜单自定义配置持久化中心：
 * 统一管理各业务菜单独立的 Pin 映射与排序记录。
 */
object PtiloContextMenuStore {
    private val json = Json { ignoreUnknownKeys = true }
    private val _records = MutableStateFlow<Map<String, MenuCustomizationRecord>>(emptyMap())
    val records: StateFlow<Map<String, MenuCustomizationRecord>> = _records.asStateFlow()

    fun save(menuKey: String, state: PtiloContextMenuState) {
        val pinStringMap = state.pinOverrides.mapValues { it.value.name }
        val orderStringMap = state.orderOverrides.mapKeys { it.key.name }

        val record = MenuCustomizationRecord(
            pinMap = pinStringMap,
            orderMap = orderStringMap
        )

        _records.update { current ->
            current + (menuKey to record)
        }
    }

    fun restore(menuKey: String, state: PtiloContextMenuState) {
        val record = _records.value[menuKey] ?: return

        state.pinOverrides = record.pinMap.mapNotNull { (id, name) ->
            runCatching { PinLocation.valueOf(name) }.getOrNull()?.let { id to it }
        }.toMap()

        state.orderOverrides = record.orderMap.mapNotNull { (locName, ids) ->
            runCatching { PinLocation.valueOf(locName) }.getOrNull()?.let { it to ids }
        }.toMap()
    }

    fun reset(menuKey: String, state: PtiloContextMenuState) {
        state.pinOverrides = emptyMap()
        state.orderOverrides = emptyMap()
        _records.update { it - menuKey }
    }

    fun exportToJson(menuKey: String): String? {
        val record = _records.value[menuKey] ?: return null
        return runCatching { json.encodeToString(record) }.getOrNull()
    }

    fun importFromJson(menuKey: String, jsonStr: String, state: PtiloContextMenuState? = null) {
        val record = runCatching { json.decodeFromString<MenuCustomizationRecord>(jsonStr) }.getOrNull() ?: return
        _records.update { it + (menuKey to record) }
        if (state != null) {
            restore(menuKey, state)
        }
    }
}
