package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.novelfeed.NovelNavigation
import org.ptilo.core.application.PixivExtendedUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.UserSummaryDto

/**
 * Shaft 风格「智能搜索 / 按 ID 搜索 / 智能网址跳转」统一路由器。
 */
@Stable
internal class PtiloSearchSmartRouter(
    private val scope: CoroutineScope,
    private val pixivUseCases: PixivUseCases?,
    private val onKeywordSearch: (String) -> Unit,
    private val onOpenIllust: (IllustSummaryDto) -> Unit,
    private val onOpenArtist: (UserSummaryDto) -> Unit,
    private val onOpenExternalUrl: (String) -> Unit,
    private val novelNavigation: NovelNavigation?
) {
    var resolvingMessage by mutableStateOf<String?>(null)
        private set
    var statusMessage by mutableStateOf<String?>(null)
        private set
    var isStatusError by mutableStateOf(false)
        private set
    var activePixivisionArticleId by mutableStateOf<Long?>(null)
        private set

    private var activeJob: Job? = null

    fun clearStatus() {
        statusMessage = null
        isStatusError = false
    }

    fun dismissPixivision() {
        activePixivisionArticleId = null
    }

    fun dispatch(type: PtiloSearchType, rawInput: String) {
        val trimmed = rawInput.trim()
        clearStatus()
        if (trimmed.isEmpty()) {
            showError("请输入关键词、数字 ID 或 Pixiv 链接")
            return
        }

        when (type) {
            PtiloSearchType.KEYWORD -> onKeywordSearch(trimmed)
            PtiloSearchType.ILLUST_ID -> {
                val id = extractNumericId(trimmed)
                if (id != null) openIllustById(id, fallbackToArtist = false)
                else showError("请输入有效的纯数字作品 ID")
            }
            PtiloSearchType.ARTIST_ID -> {
                val id = extractNumericId(trimmed)
                if (id != null) openArtistById(id)
                else showError("请输入有效的纯数字画师 UID")
            }
            PtiloSearchType.NOVEL_ID -> {
                val id = extractNumericId(trimmed)
                if (id != null) openNovelById(id)
                else showError("请输入有效的纯数字小说 ID")
            }
            PtiloSearchType.URL_JUMP -> {
                val target = parsePixivUrl(trimmed)
                if (target != null) openUrlTarget(target)
                else showError("无法识别该网址，请粘贴完整的 Pixiv 或网页链接")
            }
            PtiloSearchType.SMART -> {
                val urlTarget = parsePixivUrl(trimmed)
                if (urlTarget != null) {
                    openUrlTarget(urlTarget)
                    return
                }
                if (isPureNumericId(trimmed)) {
                    val id = extractNumericId(trimmed)
                    if (id != null) {
                        openIllustById(id, fallbackToArtist = true)
                        return
                    }
                }
                onKeywordSearch(trimmed)
            }
        }
    }

    fun dispatchSuggestion(suggestion: SearchSmartSuggestion) {
        clearStatus()
        when (suggestion) {
            is SearchSmartSuggestion.JumpIllust -> openIllustById(suggestion.illustId, fallbackToArtist = false)
            is SearchSmartSuggestion.JumpArtist -> openArtistById(suggestion.artistId)
            is SearchSmartSuggestion.JumpNovel -> openNovelById(suggestion.novelId)
            is SearchSmartSuggestion.JumpNovelSeries -> openNovelSeriesById(suggestion.seriesId)
            is SearchSmartSuggestion.OpenPixivision -> openPixivisionArticle(suggestion.articleId, suggestion.url)
            is SearchSmartSuggestion.OpenWeb -> onOpenExternalUrl(suggestion.url)
            is SearchSmartSuggestion.SearchKeyword -> onKeywordSearch(suggestion.keyword)
        }
    }

    fun openUrlTarget(target: PixivUrlTarget) {
        when (target) {
            is PixivUrlTarget.Illust -> openIllustById(target.id, fallbackToArtist = false)
            is PixivUrlTarget.Artist -> openArtistById(target.id)
            is PixivUrlTarget.Novel -> openNovelById(target.id)
            is PixivUrlTarget.NovelSeries -> openNovelSeriesById(target.id)
            is PixivUrlTarget.Pixivision -> openPixivisionArticle(target.articleId, target.url)
            is PixivUrlTarget.TagSearch -> onKeywordSearch(target.keyword)
            is PixivUrlTarget.ExternalWeb -> onOpenExternalUrl(target.url)
        }
    }

    fun openIllustDirectly(illustId: Long) = openIllustById(illustId, fallbackToArtist = false)

    private fun openIllustById(illustId: Long, fallbackToArtist: Boolean) {
        val pixiv = pixivUseCases
        if (pixiv == null) {
            showError("当前未连接 Pixiv 服务，请先登录后重试")
            return
        }
        activeJob?.cancel()
        activeJob = scope.launch {
            resolvingMessage = if (fallbackToArtist) "正在识别 ID #$illustId…" else "正在获取作品 #$illustId…"
            try {
                val res = pixiv.getIllustrationInfo(illustId)
                val data = res.data
                if (res.ok && data != null) {
                    resolvingMessage = null
                    onOpenIllust(data)
                } else if (fallbackToArtist) {
                    resolvingMessage = null
                    showInfo("未找到作品 #$illustId，已自动前往画师 #$illustId")
                    openArtistById(illustId)
                } else {
                    resolvingMessage = null
                    showError(res.error?.message ?: "未找到插画 #$illustId")
                }
            } catch (t: Throwable) {
                resolvingMessage = null
                if (fallbackToArtist) {
                    showInfo("作品查询失败，已尝试前往画师 #$illustId")
                    openArtistById(illustId)
                } else {
                    showError(t.message ?: "获取作品 #$illustId 失败")
                }
            }
        }
    }

    private fun openArtistById(artistId: Long) {
        onOpenArtist(
            UserSummaryDto(
                id = artistId,
                name = "画师 #$artistId",
                account = "",
                avatarUrl = "",
                isFollowed = false
            )
        )
    }

    private fun openNovelById(novelId: Long) {
        val pixiv = pixivUseCases
        val nav = novelNavigation
        if (pixiv == null || nav == null) {
            showError("当前上下文暂不支持直接打开小说 #$novelId")
            return
        }
        activeJob?.cancel()
        activeJob = scope.launch {
            resolvingMessage = "正在获取小说 #$novelId…"
            try {
                val res = pixiv.getNovelDetail(novelId)
                val data = res.data
                resolvingMessage = null
                if (res.ok && data != null) {
                    nav.selectNovel(data)
                } else {
                    showError(res.error?.message ?: "未找到小说 #$novelId")
                }
            } catch (t: Throwable) {
                resolvingMessage = null
                showError(t.message ?: "获取小说 #$novelId 失败")
            }
        }
    }

    private fun openNovelSeriesById(seriesId: Long) {
        val nav = novelNavigation
        if (nav != null) {
            nav.openNovelSeries(seriesId, "小说系列 #$seriesId")
        } else {
            showError("当前上下文暂不支持直接打开小说系列 #$seriesId")
        }
    }

    private fun openPixivisionArticle(articleId: Long, fallbackUrl: String) {
        val extended = ptiloSafeKoinGet<PixivExtendedUseCases>("search:pixivision", "Pixivision 特辑")
        if (extended != null) {
            activePixivisionArticleId = articleId
        } else {
            onOpenExternalUrl(fallbackUrl)
        }
    }

    private fun showError(msg: String) {
        statusMessage = msg
        isStatusError = true
    }

    private fun showInfo(msg: String) {
        statusMessage = msg
        isStatusError = false
    }
}
