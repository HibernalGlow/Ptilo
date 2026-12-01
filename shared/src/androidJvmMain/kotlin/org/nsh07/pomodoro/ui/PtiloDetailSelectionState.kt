package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.nsh07.pomodoro.ui.source.PtiloArtworkItem
import org.nsh07.pomodoro.ui.source.toPtiloArtworkItem
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto

/**
 * 主界面详情选中状态与站内跳转返回栈：
 * - 从外部信息流打开新作品时重置返回栈；
 * - 在详情页内点击「相关作品推荐」或「画师更多作品」时，将当前作品压入历史栈；
 * - 触发返回时优先弹出上一部作品，栈空时才退出整个详情页。
 */
@Stable
internal class PtiloDetailSelectionState {
    var selectedArtwork by mutableStateOf<PtiloArtworkItem?>(null)
        private set
    var selectedIllust by mutableStateOf<IllustSummaryDto?>(null)
        private set
    var selectedNovel by mutableStateOf<NovelSummaryDto?>(null)
        private set

    private val illustHistory = mutableStateListOf<PtiloArtworkItem>()
    private val novelHistory = mutableStateListOf<NovelSummaryDto>()

    val hasSelection: Boolean
        get() = selectedIllust != null || selectedNovel != null

    val canNavigateBackInDetail: Boolean
        get() = illustHistory.isNotEmpty() || novelHistory.isNotEmpty()

    /** 当前返回栈内所有存活的插画详情条目（历史 + 当前，按 MediaKey 去重并保留最新对象）。 */
    val liveArtworkStack: List<PtiloArtworkItem>
        get() {
            val result = mutableListOf<PtiloArtworkItem>()
            fun append(item: PtiloArtworkItem) {
                val idx = result.indexOfFirst { it.key == item.key }
                if (idx >= 0) result[idx] = item else result.add(item)
            }
            illustHistory.forEach(::append)
            (selectedArtwork ?: selectedIllust?.toPtiloArtworkItem())?.let(::append)
            return result
        }

    /** 当前返回栈内所有存活的小说详情条目（历史 + 当前，按 id 去重并保留最新对象）。 */
    val liveNovelStack: List<NovelSummaryDto>
        get() {
            val result = mutableListOf<NovelSummaryDto>()
            fun append(novel: NovelSummaryDto) {
                val idx = result.indexOfFirst { it.id == novel.id }
                if (idx >= 0) result[idx] = novel else result.add(novel)
            }
            novelHistory.forEach(::append)
            selectedNovel?.let(::append)
            return result
        }

    fun openIllust(dto: IllustSummaryDto?) {
        illustHistory.clear()
        novelHistory.clear()
        selectedIllust = dto
        selectedArtwork = dto?.toPtiloArtworkItem()
        if (dto != null) selectedNovel = null
    }

    fun openArtwork(item: PtiloArtworkItem?) {
        illustHistory.clear()
        novelHistory.clear()
        selectedArtwork = item
        selectedIllust = item?.toIllustSummaryDto()
        if (item != null) selectedNovel = null
    }

    fun openNovel(novel: NovelSummaryDto?) {
        illustHistory.clear()
        novelHistory.clear()
        selectedNovel = novel
        if (novel != null) {
            selectedArtwork = null
            selectedIllust = null
        }
    }

    fun pushRelatedIllust(dto: IllustSummaryDto) {
        pushRelatedArtwork(dto.toPtiloArtworkItem())
    }

    fun pushRelatedArtwork(item: PtiloArtworkItem) {
        val current = selectedArtwork ?: selectedIllust?.toPtiloArtworkItem()
        if (current != null && current.key != item.key) {
            illustHistory.add(current)
        }
        selectedArtwork = item
        selectedIllust = item.toIllustSummaryDto()
        selectedNovel = null
    }

    fun pushRelatedNovel(novel: NovelSummaryDto) {
        val current = selectedNovel
        if (current != null && current.id != novel.id) {
            novelHistory.add(current)
        }
        selectedNovel = novel
        selectedArtwork = null
        selectedIllust = null
    }

    fun updateCurrentIllust(dto: IllustSummaryDto) {
        if (selectedIllust?.id == dto.id) {
            selectedIllust = dto
            selectedArtwork = dto.toPtiloArtworkItem()
        }
    }

    fun updateCurrentNovel(novel: NovelSummaryDto) {
        if (selectedNovel?.id == novel.id) {
            selectedNovel = novel
        }
    }

    /** 逐级回退：有历史记录时回到上一部作品，无历史记录时关闭详情页。 */
    fun navigateBack(): Boolean {
        if (selectedNovel != null && novelHistory.isNotEmpty()) {
            selectedNovel = novelHistory.removeAt(novelHistory.lastIndex)
            return true
        }
        if ((selectedIllust != null || selectedArtwork != null) && illustHistory.isNotEmpty()) {
            val previous = illustHistory.removeAt(illustHistory.lastIndex)
            selectedArtwork = previous
            selectedIllust = previous.toIllustSummaryDto()
            return true
        }
        if (hasSelection) {
            clearAll()
            return true
        }
        return false
    }

    fun clearAll() {
        illustHistory.clear()
        novelHistory.clear()
        selectedArtwork = null
        selectedIllust = null
        selectedNovel = null
    }

    fun clearNovelOnly() {
        novelHistory.clear()
        selectedNovel = null
    }
}

@Composable
internal fun rememberPtiloDetailSelectionState(): PtiloDetailSelectionState =
    remember { PtiloDetailSelectionState() }
