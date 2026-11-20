package org.nsh07.pomodoro.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatformTools
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto

/**
 * 跨平台「收藏」状态中心（Pixiv 云端收藏）：
 * - 卡片上的收藏按钮统一读写这里，保证同一作品在所有页面、所有卡片实例上的收藏态一致
 * - 乐观更新：点击立即翻转图标，网络失败时自动回滚
 * - 未登录 / 接口失败时静默回滚（详情面板仍保留带提示的收藏开关）
 */
object PtiloBookmarkStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // illustId -> 是否已收藏，仅记录用户在本机操作过的覆盖值；未记录时回落到 DTO 的 isBookmarked
    private val _overrides = MutableStateFlow<Map<Long, Boolean>>(emptyMap())
    val overrides: StateFlow<Map<Long, Boolean>> = _overrides.asStateFlow()

    private fun useCases(): PixivUseCases? =
        runCatching { KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<PixivUseCases>() }.getOrNull()

    fun isBookmarked(illust: IllustSummaryDto): Boolean =
        _overrides.value[illust.id] ?: illust.isBookmarked

    fun toggle(illust: IllustSummaryDto) {
        val target = !isBookmarked(illust)
        // 乐观更新
        _overrides.value = _overrides.value + (illust.id to target)
        scope.launch {
            val useCases = useCases()
            if (useCases == null) {
                _overrides.value = _overrides.value - illust.id
                return@launch
            }
            val res = if (target) useCases.addBookmark(illust.id) else useCases.removeBookmark(illust.id)
            if (!res.ok) {
                // 失败回滚
                _overrides.value = _overrides.value + (illust.id to !target)
            }
        }
    }
}
