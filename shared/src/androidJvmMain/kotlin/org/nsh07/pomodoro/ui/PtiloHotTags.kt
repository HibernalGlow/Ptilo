package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.domain.PtiloSettings

internal data class PtiloHotTagsState(
    val items: List<TrendingTagDto> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null
)

internal data class PtiloHotTagsBinding(val state: PtiloHotTagsState, val refresh: () -> Unit)

@Composable
internal fun rememberPtiloHotTags(
    pixiv: PixivUseCases,
    accountId: Long?,
    settings: PtiloSettings
): PtiloHotTagsBinding {
    var state by remember(pixiv, accountId) { mutableStateOf(PtiloHotTagsState(loading = accountId != null)) }
    var revision by remember(pixiv, accountId) { mutableStateOf(0) }
    LaunchedEffect(pixiv, accountId, revision) {
        if (accountId == null) {
            PtiloTagRepresentativeStore.rememberTrending(emptyList())
            return@LaunchedEffect
        }
        state = PtiloHotTagsState(loading = true)
        val response = pixiv.getTrendingTags()
        if (pixiv.accountRepository.getActiveAccount()?.userId != accountId) return@LaunchedEffect
        val tags = response.data.orEmpty().distinctBy { it.tag }
        state = if (response.ok) PtiloHotTagsState(items = tags)
        else PtiloHotTagsState(error = response.error?.message ?: "获取热门标签失败")
        PtiloTagRepresentativeStore.rememberTrending(tags)
        PtiloDesktopImageCache.prefetch(tags.map { it.previewUrl }, settings, maxCount = 16)
    }
    return PtiloHotTagsBinding(state) { revision++ }
}
