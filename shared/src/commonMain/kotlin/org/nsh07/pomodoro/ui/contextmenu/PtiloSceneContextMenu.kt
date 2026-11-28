package org.nsh07.pomodoro.ui.contextmenu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.DrawableResource
import org.ptilo.core.contracts.IllustSummaryDto
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.archive_filled
import tomato.shared.generated.resources.archive_outline
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.bookmark_border
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.clocks
import tomato.shared.generated.resources.dnd
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.list_view
import tomato.shared.generated.resources.open_in_browser
import tomato.shared.generated.resources.person
import tomato.shared.generated.resources.restore
import tomato.shared.generated.resources.search
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.style

/**
 * 场景上下文注入贡献器：
 * 允许外层容器（如发现页、排行榜、画师空间、详情宿主、阅读器宿主）按当前场景动态追加或覆盖菜单项，
 * 避免向底层卡片/画布逐层透传大量回调。
 */
typealias PtiloContextMenuContributor = (PtiloMenuSceneContext) -> List<PtiloContextMenuItem>

val LocalPtiloContextMenuContributors = compositionLocalOf<List<PtiloContextMenuContributor>> { emptyList() }

/**
 * 在子树中注入额外的上下文菜单贡献器（与父级已有贡献器叠加生效）。
 */
@Composable
fun ProvidePtiloContextMenuContributors(
    vararg contributors: PtiloContextMenuContributor,
    content: @Composable () -> Unit
) {
    val parent = LocalPtiloContextMenuContributors.current
    val merged = remember(parent, contributors.toList()) { parent + contributors.toList() }
    CompositionLocalProvider(LocalPtiloContextMenuContributors provides merged, content = content)
}

/**
 * 统一长按/右键更多菜单的场景上下文模型：
 * 复用通用 [PtiloContextMenuContainer]（含双端 Pin、原地子菜单、独立编辑排序与持久化），
 * 按不同业务场景注入专属动作集合。
 */
@Immutable
sealed interface PtiloMenuSceneContext {
    val menuKey: String
    val headerTitle: String
    val headerSubtitle: String? get() = null
    val headerIcon: DrawableResource? get() = null
    val extraItems: List<PtiloContextMenuItem>

    /** 瀑布流 / 信息流作品卡片上下文 */
    @Immutable
    data class FeedIllust(
        val illust: IllustSummaryDto,
        val bookmarked: Boolean,
        val isKept: Boolean,
        val isWatchLater: Boolean,
        val isMuted: Boolean,
        val onOpenDetail: () -> Unit,
        val onToggleBookmark: () -> Unit,
        val onToggleKeep: () -> Unit,
        val onToggleWatchLater: () -> Unit,
        val onDownload: () -> Unit,
        val onOpenArtist: (() -> Unit)? = null,
        val onScrollToTop: (() -> Unit)? = null,
        val onEnterMultiSelect: (() -> Unit)? = null,
        val onToggleMuteWork: () -> Unit,
        val onCopyLink: () -> Unit,
        val onOpenInBrowser: () -> Unit,
        override val extraItems: List<PtiloContextMenuItem> = emptyList()
    ) : PtiloMenuSceneContext {
        override val menuKey: String = MENU_KEY_FEED_ILLUST
        override val headerTitle: String = illust.title.ifBlank { "作品 #${illust.id}" }
        override val headerSubtitle: String? = listOfNotNull(
            illust.authorName.takeIf { it.isNotBlank() },
            "收藏 ${illust.totalBookmarks}"
        ).joinToString(" · ").ifBlank { null }
        override val headerIcon: DrawableResource = Res.drawable.grid_view
    }

    /** 图片阅读器上下文（同时覆盖 ComicReaderV3 与 Native PtiloImageViewer） */
    @Immutable
    data class ImageReader(
        val illust: IllustSummaryDto,
        val pageIndex: Int,
        val pageCount: Int,
        val isV3Reader: Boolean,
        val bookmarked: Boolean,
        val isKept: Boolean,
        val isWatchLater: Boolean,
        val showChrome: Boolean,
        val onToggleChrome: () -> Unit,
        val onToggleBookmark: () -> Unit,
        val onToggleKeep: () -> Unit,
        val onToggleWatchLater: () -> Unit,
        val onDownload: () -> Unit,
        val onJumpFirstPage: (() -> Unit)? = null,
        val onOpenThumbs: (() -> Unit)? = null,
        val onOpenBookmarks: (() -> Unit)? = null,
        val onOpenSettings: (() -> Unit)? = null,
        val onOpenAiEnhance: (() -> Unit)? = null,
        val onOpenReverseSearch: (() -> Unit)? = null,
        val onOpenInfo: (() -> Unit)? = null,
        val onOpenArtist: (() -> Unit)? = null,
        val onSwitchReaderMode: (() -> Unit)? = null,
        val onCopyLink: () -> Unit,
        val onOpenInBrowser: () -> Unit,
        val onOpenMute: (() -> Unit)? = null,
        val onCloseReader: () -> Unit,
        override val extraItems: List<PtiloContextMenuItem> = emptyList()
    ) : PtiloMenuSceneContext {
        override val menuKey: String = MENU_KEY_IMAGE_READER
        override val headerTitle: String =
            if (pageCount > 1) "${illust.title.ifBlank { "#${illust.id}" }} · ${pageIndex + 1}/$pageCount"
            else illust.title.ifBlank { "作品 #${illust.id}" }
        override val headerSubtitle: String? = illust.authorName.takeIf { it.isNotBlank() } ?: "图片阅读器"
        override val headerIcon: DrawableResource = Res.drawable.style
    }

    /** 作品详情页上下文（SpatialAdaptiveInspector 等详情宿主） */
    @Immutable
    data class ArtworkDetail(
        val illust: IllustSummaryDto,
        val activePageIndex: Int,
        val pageCount: Int,
        val bookmarked: Boolean,
        val isKept: Boolean,
        val isWatchLater: Boolean,
        val isMuted: Boolean,
        val onOpenViewer: () -> Unit,
        val onToggleBookmark: () -> Unit,
        val onToggleKeep: () -> Unit,
        val onToggleWatchLater: () -> Unit,
        val onDownload: () -> Unit,
        val onOpenArtist: () -> Unit,
        val onOpenComments: () -> Unit,
        val onOpenSeries: (() -> Unit)? = null,
        val onScrollToTop: (() -> Unit)? = null,
        val onRestoreLayout: (() -> Unit)? = null,
        val onCopyLink: () -> Unit,
        val onOpenInBrowser: () -> Unit,
        val onToggleMuteWork: () -> Unit,
        val onCloseDetail: () -> Unit,
        override val extraItems: List<PtiloContextMenuItem> = emptyList()
    ) : PtiloMenuSceneContext {
        override val menuKey: String = MENU_KEY_ARTWORK_DETAIL
        override val headerTitle: String = illust.title.ifBlank { "作品 #${illust.id}" }
        override val headerSubtitle: String? = illust.authorName.takeIf { it.isNotBlank() }
        override val headerIcon: DrawableResource = Res.drawable.info
    }

    /** 通用扩展场景：任意业务模块可零样板复用同一菜单体系 */
    @Immutable
    data class Custom(
        override val menuKey: String,
        override val headerTitle: String,
        val items: List<PtiloContextMenuItem>,
        override val extraItems: List<PtiloContextMenuItem> = emptyList()
    ) : PtiloMenuSceneContext

    companion object {
        const val MENU_KEY_FEED_ILLUST = "scene_feed_illust"
        const val MENU_KEY_IMAGE_READER = "scene_image_reader"
        const val MENU_KEY_ARTWORK_DETAIL = "scene_artwork_detail"
    }
}

/**
 * 纯函数场景菜单构建器：根据上下文类型拼装树形菜单项，并合并所有注入的 [contributors] 与 [PtiloMenuSceneContext.extraItems]。
 * 若存在相同 `id` 的菜单项，后注入的项会覆盖先前定义，便于外层页面按需定制。
 */
fun buildSceneContextMenuItems(
    context: PtiloMenuSceneContext,
    contributors: List<PtiloContextMenuContributor> = emptyList()
): List<PtiloContextMenuItem> {
    val baseItems = when (context) {
        is PtiloMenuSceneContext.FeedIllust -> buildFeedIllustItems(context)
        is PtiloMenuSceneContext.ImageReader -> buildImageReaderItems(context)
        is PtiloMenuSceneContext.ArtworkDetail -> buildArtworkDetailItems(context)
        is PtiloMenuSceneContext.Custom -> context.items
    }
    val injected = contributors.flatMap { it(context) } + context.extraItems
    if (injected.isEmpty()) return baseItems

    val byId = LinkedHashMap<String, PtiloContextMenuItem>()
    baseItems.forEach { byId[it.id] = it }
    injected.forEach { byId[it.id] = it }
    return byId.values.toList()
}

private fun buildFeedIllustItems(ctx: PtiloMenuSceneContext.FeedIllust): List<PtiloContextMenuItem> = buildList {
    if (ctx.onScrollToTop != null) {
        add(
            PtiloContextMenuItem(
                id = "feed_scroll_to_top",
                title = "回到顶部",
                subtitle = "平滑返回信息流最上方",
                icon = Res.drawable.restore,
                defaultPinLocation = PinLocation.TOP,
                onClick = ctx.onScrollToTop
            )
        )
    }
    add(
        PtiloContextMenuItem(
            id = "feed_open_detail",
            title = "查看作品详情",
            subtitle = if (ctx.illust.pageCount > 1) "共 ${ctx.illust.pageCount} 页" else "打开作品详情页",
            icon = Res.drawable.info,
            onClick = ctx.onOpenDetail
        )
    )
    add(
        PtiloContextMenuItem(
            id = "feed_bookmark",
            title = if (ctx.bookmarked) "取消收藏" else "收藏作品",
            subtitle = "收藏数 ${ctx.illust.totalBookmarks}",
            icon = if (ctx.bookmarked) Res.drawable.favorite else Res.drawable.favorite_border,
            isEmphasized = ctx.bookmarked,
            onClick = ctx.onToggleBookmark
        )
    )
    add(
        PtiloContextMenuItem(
            id = "feed_keep",
            title = if (ctx.isKept) "移出本地留存" else "加入本地留存",
            subtitle = "独立本地留存队列，不影响 Pixiv 收藏",
            icon = if (ctx.isKept) Res.drawable.archive_filled else Res.drawable.archive_outline,
            isSelected = ctx.isKept,
            onClick = ctx.onToggleKeep
        )
    )
    add(
        PtiloContextMenuItem(
            id = "feed_watch_later",
            title = if (ctx.isWatchLater) "移出稍后再看" else "加入稍后再看",
            icon = Res.drawable.clocks,
            isSelected = ctx.isWatchLater,
            onClick = ctx.onToggleWatchLater
        )
    )
    add(
        PtiloContextMenuItem(
            id = "feed_download",
            title = "下载原图",
            icon = Res.drawable.download,
            onClick = ctx.onDownload
        )
    )
    if (ctx.onOpenArtist != null && ctx.illust.authorName.isNotBlank()) {
        add(
            PtiloContextMenuItem(
                id = "feed_open_artist",
                title = "查看画师主页",
                subtitle = ctx.illust.authorName,
                icon = Res.drawable.person,
                onClick = ctx.onOpenArtist
            )
        )
    }
    if (ctx.onEnterMultiSelect != null) {
        add(
            PtiloContextMenuItem(
                id = "feed_multi_select",
                title = "进入批量多选",
                subtitle = "批量收藏、下载或留存",
                icon = Res.drawable.check,
                onClick = ctx.onEnterMultiSelect
            )
        )
    }
    add(
        PtiloContextMenuItem(
            id = "feed_links_group",
            title = "链接与外部查看",
            subtitle = "复制作品链接或在浏览器打开",
            icon = Res.drawable.open_in_browser,
            children = listOf(
                PtiloContextMenuItem(
                    id = "feed_copy_link",
                    title = "复制 Pixiv 作品链接",
                    subtitle = "pixiv.net/artworks/${ctx.illust.id}",
                    icon = Res.drawable.open_in_browser,
                    onClick = ctx.onCopyLink
                ),
                PtiloContextMenuItem(
                    id = "feed_open_browser",
                    title = "在浏览器中打开",
                    icon = Res.drawable.open_in_browser,
                    onClick = ctx.onOpenInBrowser
                )
            )
        )
    )
    add(
        PtiloContextMenuItem(
            id = "feed_mute_work",
            title = if (ctx.isMuted) "解除作品屏蔽" else "屏蔽此作品",
            icon = if (ctx.isMuted) Res.drawable.check else Res.drawable.dnd,
            isDestructive = !ctx.isMuted,
            defaultPinLocation = PinLocation.BOTTOM,
            onClick = ctx.onToggleMuteWork
        )
    )
}

private fun buildImageReaderItems(ctx: PtiloMenuSceneContext.ImageReader): List<PtiloContextMenuItem> = buildList {
    add(
        PtiloContextMenuItem(
            id = "reader_toggle_chrome",
            title = if (ctx.showChrome) "隐藏阅读工具栏" else "显示阅读工具栏",
            subtitle = if (ctx.showChrome) "进入沉浸阅读" else "唤出顶部与底部控制栏",
            icon = Res.drawable.style,
            defaultPinLocation = PinLocation.TOP,
            onClick = ctx.onToggleChrome
        )
    )
    if (ctx.pageCount > 1 && ctx.pageIndex > 0 && ctx.onJumpFirstPage != null) {
        add(
            PtiloContextMenuItem(
                id = "reader_jump_first",
                title = "回到第 1 页",
                subtitle = "当前第 ${ctx.pageIndex + 1} / ${ctx.pageCount} 页",
                icon = Res.drawable.restore,
                onClick = ctx.onJumpFirstPage
            )
        )
    }
    add(
        PtiloContextMenuItem(
            id = "reader_bookmark",
            title = if (ctx.bookmarked) "取消收藏" else "收藏作品",
            icon = if (ctx.bookmarked) Res.drawable.favorite else Res.drawable.favorite_border,
            isEmphasized = ctx.bookmarked,
            onClick = ctx.onToggleBookmark
        )
    )
    add(
        PtiloContextMenuItem(
            id = "reader_keep",
            title = if (ctx.isKept) "移出本地留存" else "加入本地留存",
            icon = if (ctx.isKept) Res.drawable.archive_filled else Res.drawable.archive_outline,
            isSelected = ctx.isKept,
            onClick = ctx.onToggleKeep
        )
    )
    add(
        PtiloContextMenuItem(
            id = "reader_watch_later",
            title = if (ctx.isWatchLater) "移出稍后再看" else "加入稍后再看",
            icon = Res.drawable.clocks,
            isSelected = ctx.isWatchLater,
            onClick = ctx.onToggleWatchLater
        )
    )
    add(
        PtiloContextMenuItem(
            id = "reader_download",
            title = "下载原图",
            icon = Res.drawable.download,
            onClick = ctx.onDownload
        )
    )
    if (ctx.onOpenThumbs != null && ctx.pageCount > 1) {
        add(
            PtiloContextMenuItem(
                id = "reader_thumbs",
                title = "缩略图网格快跳",
                subtitle = "共 ${ctx.pageCount} 页",
                icon = Res.drawable.grid_view,
                onClick = ctx.onOpenThumbs
            )
        )
    }
    if (ctx.onOpenBookmarks != null) {
        add(
            PtiloContextMenuItem(
                id = "reader_page_bookmarks",
                title = "页内书签",
                subtitle = "记录或跳转阅读书签",
                icon = Res.drawable.bookmark,
                onClick = ctx.onOpenBookmarks
            )
        )
    }
    if (ctx.onOpenSettings != null) {
        add(
            PtiloContextMenuItem(
                id = "reader_settings",
                title = "阅读设置与外观",
                icon = Res.drawable.settings,
                onClick = ctx.onOpenSettings
            )
        )
    }
    val toolChildren = buildList {
        if (ctx.onOpenAiEnhance != null) {
            add(PtiloContextMenuItem(id = "reader_ai_enhance", title = "AI 超分 / 增强", icon = Res.drawable.bolt, onClick = ctx.onOpenAiEnhance))
        }
        if (ctx.onOpenReverseSearch != null) {
            add(PtiloContextMenuItem(id = "reader_reverse_search", title = "以图搜图", icon = Res.drawable.search, onClick = ctx.onOpenReverseSearch))
        }
        if (ctx.onOpenInfo != null) {
            add(PtiloContextMenuItem(id = "reader_info", title = "作品信息", icon = Res.drawable.info, onClick = ctx.onOpenInfo))
        }
        if (ctx.onOpenArtist != null && ctx.illust.authorName.isNotBlank()) {
            add(PtiloContextMenuItem(id = "reader_artist", title = "画师：${ctx.illust.authorName}", icon = Res.drawable.person, onClick = ctx.onOpenArtist))
        }
        if (ctx.onSwitchReaderMode != null) {
            add(
                PtiloContextMenuItem(
                    id = "reader_switch_mode",
                    title = if (ctx.isV3Reader) "切换至原生查看器" else "切换至 V3 阅读器",
                    icon = Res.drawable.list_view,
                    onClick = ctx.onSwitchReaderMode
                )
            )
        }
        add(PtiloContextMenuItem(id = "reader_copy_link", title = "复制 Pixiv 链接", icon = Res.drawable.open_in_browser, onClick = ctx.onCopyLink))
        add(PtiloContextMenuItem(id = "reader_open_browser", title = "在浏览器打开", icon = Res.drawable.open_in_browser, onClick = ctx.onOpenInBrowser))
        if (ctx.onOpenMute != null) {
            add(PtiloContextMenuItem(id = "reader_mute", title = "屏蔽设置", icon = Res.drawable.dnd, isDestructive = true, onClick = ctx.onOpenMute))
        }
    }
    if (toolChildren.isNotEmpty()) {
        add(
            PtiloContextMenuItem(
                id = "reader_more_tools",
                title = "更多工具与链接",
                subtitle = "AI 增强、搜图、信息与外链",
                icon = Res.drawable.arrow_down,
                children = toolChildren
            )
        )
    }
    add(
        PtiloContextMenuItem(
            id = "reader_close",
            title = "退出阅读器",
            icon = Res.drawable.arrow_back,
            defaultPinLocation = PinLocation.BOTTOM,
            onClick = ctx.onCloseReader
        )
    )
}

private fun buildArtworkDetailItems(ctx: PtiloMenuSceneContext.ArtworkDetail): List<PtiloContextMenuItem> = buildList {
    add(
        PtiloContextMenuItem(
            id = "detail_open_viewer",
            title = "全屏阅读器查看",
            subtitle = if (ctx.pageCount > 1) "从第 ${ctx.activePageIndex + 1}/${ctx.pageCount} 页打开" else "打开全屏大图",
            icon = Res.drawable.grid_view,
            defaultPinLocation = PinLocation.TOP,
            onClick = ctx.onOpenViewer
        )
    )
    if (ctx.onScrollToTop != null || ctx.onRestoreLayout != null) {
        add(
            PtiloContextMenuItem(
                id = "detail_scroll_top_and_restore",
                title = "回到顶部 / 复位画布",
                subtitle = "信息栏回顶并恢复默认视图",
                icon = Res.drawable.restore,
                onClick = {
                    ctx.onScrollToTop?.invoke()
                    ctx.onRestoreLayout?.invoke()
                }
            )
        )
    }
    add(
        PtiloContextMenuItem(
            id = "detail_bookmark",
            title = if (ctx.bookmarked) "取消收藏" else "收藏作品",
            icon = if (ctx.bookmarked) Res.drawable.favorite else Res.drawable.favorite_border,
            isEmphasized = ctx.bookmarked,
            onClick = ctx.onToggleBookmark
        )
    )
    add(
        PtiloContextMenuItem(
            id = "detail_keep",
            title = if (ctx.isKept) "移出本地留存" else "加入本地留存",
            icon = if (ctx.isKept) Res.drawable.archive_filled else Res.drawable.archive_outline,
            isSelected = ctx.isKept,
            onClick = ctx.onToggleKeep
        )
    )
    add(
        PtiloContextMenuItem(
            id = "detail_watch_later",
            title = if (ctx.isWatchLater) "移出稍后再看" else "加入稍后再看",
            icon = Res.drawable.clocks,
            isSelected = ctx.isWatchLater,
            onClick = ctx.onToggleWatchLater
        )
    )
    add(
        PtiloContextMenuItem(
            id = "detail_download",
            title = "下载原图",
            icon = Res.drawable.download,
            onClick = ctx.onDownload
        )
    )
    add(
        PtiloContextMenuItem(
            id = "detail_open_artist",
            title = "查看画师主页",
            subtitle = ctx.illust.authorName.ifBlank { null },
            icon = Res.drawable.person,
            onClick = ctx.onOpenArtist
        )
    )
    add(
        PtiloContextMenuItem(
            id = "detail_open_comments",
            title = "查看评论区",
            icon = Res.drawable.list_view,
            onClick = ctx.onOpenComments
        )
    )
    if (ctx.onOpenSeries != null) {
        add(
            PtiloContextMenuItem(
                id = "detail_open_series",
                title = "查看所属系列",
                subtitle = ctx.illust.seriesTitle?.takeIf(String::isNotBlank),
                icon = Res.drawable.bookmark_border,
                onClick = ctx.onOpenSeries
            )
        )
    }
    add(
        PtiloContextMenuItem(
            id = "detail_links_group",
            title = "链接与外部查看",
            icon = Res.drawable.open_in_browser,
            children = listOf(
                PtiloContextMenuItem(
                    id = "detail_copy_link",
                    title = "复制 Pixiv 作品链接",
                    subtitle = "pixiv.net/artworks/${ctx.illust.id}",
                    icon = Res.drawable.open_in_browser,
                    onClick = ctx.onCopyLink
                ),
                PtiloContextMenuItem(
                    id = "detail_open_browser",
                    title = "在浏览器中打开",
                    icon = Res.drawable.open_in_browser,
                    onClick = ctx.onOpenInBrowser
                )
            )
        )
    )
    add(
        PtiloContextMenuItem(
            id = "detail_mute_work",
            title = if (ctx.isMuted) "解除作品屏蔽" else "屏蔽此作品",
            icon = if (ctx.isMuted) Res.drawable.check else Res.drawable.dnd,
            isDestructive = !ctx.isMuted,
            onClick = ctx.onToggleMuteWork
        )
    )
    add(
        PtiloContextMenuItem(
            id = "detail_close",
            title = "关闭详情页",
            icon = Res.drawable.clear,
            defaultPinLocation = PinLocation.BOTTOM,
            onClick = ctx.onCloseDetail
        )
    )
}

/**
 * 统一场景上下文菜单渲染宿主：自动读取 [LocalPtiloContextMenuContributors] 注入项并托管至 [PtiloContextMenuContainer]。
 */
@Composable
fun PtiloSceneContextMenuHost(
    state: PtiloContextMenuState,
    context: PtiloMenuSceneContext?,
    modifier: Modifier = Modifier,
    onDismissRequest: () -> Unit = { state.dismiss() }
) {
    if (!state.isExpanded || context == null) return
    val contributors = LocalPtiloContextMenuContributors.current
    val items = remember(context, contributors) {
        buildSceneContextMenuItems(context, contributors)
    }
    PtiloContextMenuContainer(
        state = state,
        items = items,
        headerTitle = context.headerTitle,
        headerSubtitle = context.headerSubtitle,
        headerIcon = context.headerIcon,
        modifier = modifier,
        onDismissRequest = onDismissRequest
    )
}
