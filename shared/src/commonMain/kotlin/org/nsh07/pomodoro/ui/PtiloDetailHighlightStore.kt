package org.nsh07.pomodoro.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 跨平台详情页返回定位高亮状态中心：
 * 记录最近一次进入详情页的作品 ID。
 * 当用户从详情页返回时，无论在瀑布流（Masonry）还是信息流（Social Feed），
 * 都能以符合 Material 3 Expressive 规范的主题色高亮边框和容器微调快速定位该图片。
 */
object PtiloDetailHighlightStore {
    private val _highlightedIllustId = MutableStateFlow<Long?>(null)
    val highlightedIllustId: StateFlow<Long?> = _highlightedIllustId.asStateFlow()

    fun markDetailEntered(illustId: Long?) {
        if (illustId != null && illustId > 0L) {
            _highlightedIllustId.value = illustId
        }
    }

    fun isHighlighted(illustId: Long): Boolean =
        _highlightedIllustId.value == illustId

    fun clear() {
        _highlightedIllustId.value = null
    }
}
