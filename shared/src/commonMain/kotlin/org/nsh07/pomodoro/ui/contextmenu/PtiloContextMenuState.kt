package org.nsh07.pomodoro.ui.contextmenu

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntRect

/**
 * 上下文菜单集中式统一状态管理：
 * - 菜单可见性与触发锚点坐标；
 * - 原地多级垂直展开状态集合（[expandedItemIds]）；
 * - 独立编辑模式开关（[isEditMode]，防止日常长按拖拽误触）；
 * - 双端 Pin 映射与各区域独立自定义排序；
 * - 菜单项单选/多选状态维护。
 */
@Stable
class PtiloContextMenuState(
    val menuKey: String = "default"
) {
    /** 菜单是否显示 */
    var isExpanded by mutableStateOf(false)
        private set

    /** 触发长按/右键时的局部坐标点（相对于菜单宿主容器） */
    var anchorOffset by mutableStateOf(Offset.Zero)
        private set

    /** 可选避让区域（如被右键的作品卡片外框），菜单将优先贴靠其左右两侧避免遮挡图片 */
    var anchorAvoidRect by mutableStateOf<IntRect?>(null)
        private set

    /** 原地展开的子菜单 ID 集合（支持多级嵌套展开） */
    var expandedItemIds by mutableStateOf<Set<String>>(emptySet())
        private set

    /** 是否处于排序与 Pin 调整的编辑模式 */
    var isEditMode by mutableStateOf(false)

    /** 用户自定义覆盖的 Pin 位置 */
    var pinOverrides by mutableStateOf<Map<String, PinLocation>>(emptyMap())

    /** 顶部、普通、底部三个区域独立维护的排序列表（存储 item ID） */
    var orderOverrides by mutableStateOf<Map<PinLocation, List<String>>>(emptyMap())

    /** 选中态缓存（用于单选/多选项） */
    var selectionMap by mutableStateOf<Map<String, Boolean>>(emptyMap())

    fun show(offset: Offset, avoidRect: IntRect? = null) {
        anchorOffset = offset
        anchorAvoidRect = avoidRect
        isExpanded = true
    }

    fun dismiss() {
        isExpanded = false
        anchorAvoidRect = null
        // 退出时退出编辑模式，保留折叠状态或根据需要重置
        isEditMode = false
    }

    fun toggleExpand(itemId: String) {
        expandedItemIds = if (itemId in expandedItemIds) {
            expandedItemIds - itemId
        } else {
            expandedItemIds + itemId
        }
    }

    fun isItemExpanded(itemId: String): Boolean = itemId in expandedItemIds

    fun collapseAll() {
        expandedItemIds = emptySet()
    }

    fun getPinLocation(item: PtiloContextMenuItem): PinLocation {
        return pinOverrides[item.id] ?: item.defaultPinLocation
    }

    fun setPinLocation(itemId: String, location: PinLocation) {
        pinOverrides = pinOverrides + (itemId to location)
        PtiloContextMenuStore.save(menuKey, this)
    }

    fun moveItem(location: PinLocation, fromIndex: Int, toIndex: Int, currentIds: List<String>) {
        if (fromIndex == toIndex || fromIndex !in currentIds.indices || toIndex !in currentIds.indices) return
        val list = currentIds.toMutableList()
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        orderOverrides = orderOverrides + (location to list)
        PtiloContextMenuStore.save(menuKey, this)
    }

    fun toggleSelection(itemId: String, isRadio: Boolean = false, siblingIds: List<String> = emptyList()) {
        if (isRadio) {
            val updated = selectionMap.toMutableMap()
            siblingIds.forEach { updated[it] = false }
            updated[itemId] = true
            selectionMap = updated
        } else {
            val current = selectionMap[itemId] ?: false
            selectionMap = selectionMap + (itemId to !current)
        }
    }

    fun isSelected(item: PtiloContextMenuItem): Boolean {
        return selectionMap[item.id] ?: item.isSelected
    }

    /**
     * 将原始菜单项列表按照 Pin 与自定义排序整理为 Top、Normal、Bottom 三段结构。
     */
    fun resolveStructuredItems(
        rawItems: List<PtiloContextMenuItem>
    ): Triple<List<PtiloContextMenuItem>, List<PtiloContextMenuItem>, List<PtiloContextMenuItem>> {
        val topList = mutableListOf<PtiloContextMenuItem>()
        val normalList = mutableListOf<PtiloContextMenuItem>()
        val bottomList = mutableListOf<PtiloContextMenuItem>()

        // 1. 根据 Pin 状态归类
        rawItems.filter { it.isVisible }.forEach { item ->
            when (getPinLocation(item)) {
                PinLocation.TOP -> topList.add(item)
                PinLocation.NONE -> normalList.add(item)
                PinLocation.BOTTOM -> bottomList.add(item)
            }
        }

        // 2. 根据各自的排序映射排序
        fun sortSection(list: List<PtiloContextMenuItem>, location: PinLocation): List<PtiloContextMenuItem> {
            val order = orderOverrides[location] ?: return list
            val orderMap = order.withIndex().associate { it.value to it.index }
            return list.sortedBy { orderMap[it.id] ?: Int.MAX_VALUE }
        }

        return Triple(
            sortSection(topList, PinLocation.TOP),
            sortSection(normalList, PinLocation.NONE),
            sortSection(bottomList, PinLocation.BOTTOM)
        )
    }
}

@Composable
fun rememberPtiloContextMenuState(
    menuKey: String = "default"
): PtiloContextMenuState {
    return remember(menuKey) {
        PtiloContextMenuState(menuKey).also { state ->
            PtiloContextMenuStore.restore(menuKey, state)
        }
    }
}
