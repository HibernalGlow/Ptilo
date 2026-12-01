package org.nsh07.pomodoro.ui.workspace

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.DetailInspectorHost
import org.nsh07.pomodoro.ui.DetailMetricPill
import org.nsh07.pomodoro.ui.ExpressiveEmptyCard
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.PtiloAuthorAvatar
import org.nsh07.pomodoro.ui.PtiloTranslateToggleButton
import org.nsh07.pomodoro.ui.TranslatableField
import org.nsh07.pomodoro.ui.TranslationDisplayState
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.rememberPtiloTextTranslationState
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.nsh07.pomodoro.ui.translateInspectorTexts
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.NovelSeriesDetailDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.detail_dock_center
import tomato.shared.generated.resources.keyboard_arrow_right
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.refresh

/**
 * 小说系列工作区宿主（默认以悬浮气泡形态打开，支持一键切换全屏）：
 * - MD3E Bento 头部卡片：内嵌系列封面、作者快跳胶囊、总章数/总字数/预计阅读时长统计与一键翻译简介；
 * - 快捷动作条：从第一章开读、最新章直达、正序/倒序形变切换；
 * - 分段式 Expressive 章节列表：点按查看章节详情（工作区内本地叠加，返回逐级关闭），右侧按钮一键进阅读器。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloNovelSeriesWorkspaceHost(
    workspace: ArtistWorkspace,
    manager: WorkspaceManager,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    isPhone: Boolean,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onSearchTag: (String) -> Unit,
    onShowMessage: (String?) -> Unit,
    onRequireAuth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val motion = motionScheme
    val novelNavigation = LocalNovelNavigation.current
    val toggleFloating = LocalToggleWorkspaceFloating.current
    val inFloatingStage = LocalWorkspaceWindowMode.current == WorkspaceWindowMode.FLOATING
    val seriesId = workspace.novelSeriesId ?: 0L

    var series by remember(workspace.workspaceId, seriesId) { mutableStateOf<NovelSeriesDetailDto?>(null) }
    var loading by remember(workspace.workspaceId, seriesId) { mutableStateOf(true) }
    var error by remember(workspace.workspaceId, seriesId) { mutableStateOf<String?>(null) }
    var refreshTick by remember(workspace.workspaceId, seriesId) { mutableIntStateOf(0) }
    var reversedOrder by remember(workspace.workspaceId, seriesId) { mutableStateOf(false) }
    var captionExpanded by remember(workspace.workspaceId, seriesId) { mutableStateOf(false) }

    val translation = rememberPtiloTextTranslationState()
    LaunchedEffect(workspace.workspaceId, seriesId) { translation.restore() }

    LaunchedEffect(workspace.workspaceId, seriesId, refreshTick) {
        if (seriesId <= 0L) {
            loading = false
            error = "无效的小说系列 ID"
            return@LaunchedEffect
        }
        loading = true
        error = null
        val res = pixivUseCases.getNovelSeries(seriesId)
        if (res.ok && res.data != null) {
            val loaded = res.data!!
            series = loaded
            val firstNovel = loaded.novels.firstOrNull()
            manager.updateNovelSeriesMeta(
                workspaceId = workspace.workspaceId,
                title = loaded.title,
                coverUrl = firstNovel?.coverUrl.orEmpty(),
                chapterCount = loaded.total.takeIf { it > 0 } ?: loaded.novels.size,
                artistId = firstNovel?.authorId ?: 0L,
                artistName = loaded.authorName.ifBlank { firstNovel?.authorName.orEmpty() }
            )
            manager.reportWorkspaceUsage(
                workspaceId = workspace.workspaceId,
                estimatedBytes = 256L * 1024L + loaded.novels.size * 4096L,
                itemCount = loaded.novels.size,
                isLoading = false
            )
        } else {
            error = res.error?.message ?: "获取小说系列失败"
        }
        loading = false
    }

    val cleanCaption = remember(series?.caption) {
        series?.caption.orEmpty()
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .trim()
    }
    suspend fun translateSeries() {
        val s = series ?: return
        val fields = buildList {
            if (s.title.isNotBlank()) add(TranslatableField("ns:$seriesId:title", s.title))
            if (cleanCaption.isNotBlank()) add(TranslatableField("ns:$seriesId:caption", cleanCaption))
        }
        if (fields.isEmpty()) return
        val state = translation.translate(fields, settings.translateTargetLang) { translateInspectorTexts(it, settings) }
        if (state == TranslationDisplayState.Failed) onShowMessage(translation.error ?: "翻译失败")
    }

    val chapters = remember(series?.novels, reversedOrder) {
        val raw = series?.novels.orEmpty()
        if (reversedOrder) raw.reversed() else raw
    }
    val rawChapters = series?.novels.orEmpty()
    val firstChapter = rawChapters.firstOrNull()
    val latestChapter = rawChapters.lastOrNull()
    val resolvedTitle = translation.translated(
        "ns:$seriesId:title",
        series?.title?.ifBlank { workspace.novelSeriesTitle } ?: workspace.novelSeriesTitle.ifBlank { "小说系列 #$seriesId" }
    )
    val resolvedCaption = translation.translated("ns:$seriesId:caption", cleanCaption)
    val resolvedCover = firstChapter?.coverUrl?.takeIf { it.isNotBlank() } ?: workspace.novelSeriesCoverUrl
    val resolvedAuthorId = firstChapter?.authorId ?: workspace.artistId
    val resolvedAuthorName = series?.authorName?.ifBlank { firstChapter?.authorName.orEmpty() }
        ?: workspace.artistName
    val resolvedAuthorAvatar = firstChapter?.authorAvatarUrl.orEmpty()
    val totalChars = series?.totalCharacters?.takeIf { it > 0 } ?: rawChapters.sumOf { it.textLength }
    val estimatedMinutes = ((totalChars + 499) / 500).coerceAtLeast(1)

    val useOuterFrame = !isPhone && !inFloatingStage
    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (useOuterFrame) {
                    Modifier
                        .background(Color.Black.copy(alpha = 0.22f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            manager.navigateBackInWorkspace()
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = if (useOuterFrame) shapes.extraLarge else RoundedCornerShape(0.dp),
            color = colorScheme.surfaceContainerLowest,
            tonalElevation = if (useOuterFrame) 4.dp else 0.dp,
            shadowElevation = if (useOuterFrame) 12.dp else 0.dp,
            border = if (useOuterFrame) BorderStroke(1.dp, colorScheme.outlineVariant) else null,
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
        ) {
            Box(Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (isPhone && !inFloatingStage) Modifier.statusBarsPadding() else Modifier)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 顶部工具栏：返回 + 系列徽章 + 刷新 / 悬浮全屏切换 / 关闭气泡
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalIconButton(
                                onClick = { manager.navigateBackInWorkspace() },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回", modifier = Modifier.size(18.dp))
                            }
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.tertiaryContainer,
                                contentColor = colorScheme.onTertiaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(painterResource(Res.drawable.mobile_text), contentDescription = null, modifier = Modifier.size(14.dp))
                                    Text("小说系列", style = typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        val stageHostsWindowActions = inFloatingStage && LocalFloatingStageHostsWindowActions.current
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilledTonalIconButton(
                                onClick = { refreshTick++ },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新系列", modifier = Modifier.size(16.dp))
                            }
                            if (toggleFloating != null && !stageHostsWindowActions) {
                                FilledTonalIconButton(
                                    onClick = toggleFloating,
                                    shapes = IconButtonDefaults.shapes(),
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = if (inFloatingStage) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                                        contentColor = if (inFloatingStage) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        painterResource(Res.drawable.detail_dock_center),
                                        contentDescription = if (inFloatingStage) "切换为全屏" else "切换为悬浮气泡",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            if (!stageHostsWindowActions) {
                                FilledTonalIconButton(
                                    onClick = { manager.dismissWorkspace(workspace.workspaceId) },
                                    shapes = IconButtonDefaults.shapes(),
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = colorScheme.errorContainer.copy(alpha = 0.72f),
                                        contentColor = colorScheme.onErrorContainer
                                    ),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(painterResource(Res.drawable.clear), contentDescription = "关闭系列气泡", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    // 内容列表（Hero Bento 卡片 + 章节分段列表）
                    when {
                        loading && series == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载小说系列" })
                        }
                        error != null && series == null -> ExpressiveEmptyCard(
                            title = "加载小说系列失败",
                            subtitle = error.orEmpty(),
                            actionLabel = "重试",
                            onAction = { refreshTick++ }
                        )
                        else -> LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item(key = "series_hero") {
                                Surface(
                                    shape = shapes.extraLarge,
                                    color = colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
                                    tonalElevation = 2.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                PtiloSelectionContainer {
                                                    Text(
                                                        text = resolvedTitle,
                                                        style = typography.titleLargeEmphasized,
                                                        color = colorScheme.onSurface,
                                                        maxLines = 3,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (resolvedAuthorName.isNotBlank() || resolvedAuthorId > 0L) {
                                                    Surface(
                                                        onClick = {
                                                            if (resolvedAuthorId > 0L) {
                                                                manager.openArtist(
                                                                    artistId = resolvedAuthorId,
                                                                    artistName = resolvedAuthorName,
                                                                    avatarUrl = resolvedAuthorAvatar
                                                                )
                                                            }
                                                        },
                                                        enabled = resolvedAuthorId > 0L,
                                                        shape = CircleShape,
                                                        color = colorScheme.surfaceContainerHigh
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                            modifier = Modifier.padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
                                                        ) {
                                                            PtiloAuthorAvatar(
                                                                avatarUrl = resolvedAuthorAvatar,
                                                                authorName = resolvedAuthorName,
                                                                settings = settings,
                                                                size = 22.dp
                                                            )
                                                            Text(
                                                                text = resolvedAuthorName.ifBlank { "作者 #$resolvedAuthorId" },
                                                                style = typography.labelLarge,
                                                                color = colorScheme.primary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Icon(
                                                                painterResource(Res.drawable.keyboard_arrow_right),
                                                                contentDescription = null,
                                                                tint = colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    DetailMetricPill(
                                                        text = "共 ${series?.total?.takeIf { it > 0 } ?: rawChapters.size} 章",
                                                        containerColor = colorScheme.primaryContainer,
                                                        contentColor = colorScheme.onPrimaryContainer
                                                    )
                                                    if (totalChars > 0) {
                                                        DetailMetricPill(
                                                            text = "$totalChars 字",
                                                            containerColor = colorScheme.secondaryContainer,
                                                            contentColor = colorScheme.onSecondaryContainer
                                                        )
                                                        DetailMetricPill(
                                                            text = "约 $estimatedMinutes 分钟",
                                                            containerColor = colorScheme.tertiaryContainer,
                                                            contentColor = colorScheme.onTertiaryContainer
                                                        )
                                                    }
                                                }
                                            }
                                            if (resolvedCover.isNotBlank()) {
                                                Surface(
                                                    shape = RoundedCornerShape(16.dp),
                                                    color = colorScheme.surfaceContainerHighest,
                                                    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.25f)),
                                                    modifier = Modifier.size(width = 76.dp, height = 104.dp)
                                                ) {
                                                    PtiloAsyncImage(
                                                        url = resolvedCover,
                                                        settings = settings,
                                                        contentDescription = resolvedTitle,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            }
                                        }

                                        if (resolvedCaption.isNotBlank()) {
                                            Surface(
                                                shape = shapes.large,
                                                color = colorScheme.surfaceContainer,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text("系列简介", style = typography.labelLarge, color = colorScheme.primary)
                                                        PtiloTranslateToggleButton(
                                                            state = translation.state,
                                                            onToggle = {
                                                                if (translation.state == TranslationDisplayState.Translated) translation.restore()
                                                                else scope.launch { translateSeries() }
                                                            },
                                                            onRetry = { scope.launch { translateSeries() } }
                                                        )
                                                    }
                                                    PtiloSelectionContainer {
                                                        Text(
                                                            text = resolvedCaption,
                                                            style = typography.bodySmall,
                                                            color = colorScheme.onSurfaceVariant,
                                                            maxLines = if (captionExpanded) Int.MAX_VALUE else 3,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    if (resolvedCaption.length > 90) {
                                                        TextButton(
                                                            onClick = { captionExpanded = !captionExpanded },
                                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                            modifier = Modifier.height(26.dp)
                                                        ) {
                                                            Text(if (captionExpanded) "收起简介" else "展开全部", style = typography.labelSmall)
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (firstChapter != null) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Button(
                                                    onClick = {
                                                        manager.openNovel(
                                                            novelId = firstChapter.id,
                                                            novelTitle = firstChapter.title,
                                                            coverUrl = firstChapter.coverUrl,
                                                            accountId = novelNavigation?.accountId
                                                        )
                                                    },
                                                    shape = CircleShape,
                                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                                    modifier = Modifier.weight(1f).height(40.dp)
                                                ) {
                                                    Text("从第 1 章开读", style = typography.labelLarge, maxLines = 1)
                                                }
                                                if (latestChapter != null && latestChapter.id != firstChapter.id) {
                                                    FilledTonalButton(
                                                        onClick = {
                                                            manager.openNovel(
                                                                novelId = latestChapter.id,
                                                                novelTitle = latestChapter.title,
                                                                coverUrl = latestChapter.coverUrl,
                                                                accountId = novelNavigation?.accountId
                                                            )
                                                        },
                                                        shape = CircleShape,
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                        modifier = Modifier.height(40.dp)
                                                    ) {
                                                        Text("最新章", style = typography.labelLarge, maxLines = 1)
                                                    }
                                                }
                                                ToggleButton(
                                                    checked = reversedOrder,
                                                    onCheckedChange = { reversedOrder = it },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                                    colors = ToggleButtonDefaults.colors(
                                                        containerColor = colorScheme.surfaceContainerHigh,
                                                        contentColor = colorScheme.onSurfaceVariant,
                                                        checkedContainerColor = colorScheme.secondaryContainer,
                                                        checkedContentColor = colorScheme.onSecondaryContainer
                                                    ),
                                                    shapes = ToggleButtonShapes(
                                                        shape = shapes.medium,
                                                        pressedShape = shapes.small,
                                                        checkedShape = CircleShape
                                                    ),
                                                    modifier = Modifier.height(40.dp)
                                                ) {
                                                    Text(if (reversedOrder) "倒序" else "正序", style = typography.labelMedium)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (chapters.isEmpty()) {
                                item(key = "series_empty") {
                                    ExpressiveEmptyCard(
                                        title = "该系列暂无章节",
                                        subtitle = "请稍后重试或刷新。",
                                        actionLabel = "刷新",
                                        onAction = { refreshTick++ }
                                    )
                                }
                            } else {
                                item(key = "chapters_header") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "章节目录 (${chapters.size})",
                                            style = typography.titleSmallEmphasized,
                                            color = colorScheme.onSurface
                                        )
                                        Text(
                                            text = "点章节看详情 · 点阅读直达正文",
                                            style = typography.labelSmall,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                itemsIndexed(chapters, key = { _, n -> n.id }) { idx, chapter ->
                                    val chapterOrder = if (reversedOrder) chapters.size - idx else idx + 1
                                    val chapterMins = ((chapter.textLength + 499) / 500).coerceAtLeast(1)
                                    SegmentedListItem(
                                        onClick = { manager.openNovelInWorkspace(workspace.workspaceId, chapter) },
                                        leadingContent = {
                                            Surface(
                                                shape = shapes.medium,
                                                color = colorScheme.primaryContainer,
                                                contentColor = colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = chapterOrder.toString().padStart(2, '0'),
                                                        style = typography.labelLarge,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        },
                                        content = {
                                            Text(
                                                text = chapter.title.ifBlank { "第 $chapterOrder 章" },
                                                style = typography.titleSmall,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        supportingContent = {
                                            Text(
                                                text = buildString {
                                                    if (chapter.textLength > 0) append("${chapter.textLength} 字 · 约 $chapterMins 分钟 · ")
                                                    append("收藏 ${chapter.totalBookmarks}")
                                                },
                                                style = typography.labelSmall,
                                                color = colorScheme.onSurfaceVariant
                                            )
                                        },
                                        trailingContent = {
                                            Surface(
                                                onClick = {
                                                    manager.openNovel(
                                                        novelId = chapter.id,
                                                        novelTitle = chapter.title,
                                                        coverUrl = chapter.coverUrl,
                                                        accountId = novelNavigation?.accountId
                                                    )
                                                },
                                                shape = CircleShape,
                                                color = colorScheme.secondaryContainer,
                                                contentColor = colorScheme.onSecondaryContainer
                                            ) {
                                                Text(
                                                    text = "阅读",
                                                    style = typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                )
                                            }
                                        },
                                        colors = listItemColors,
                                        shapes = segmentedListItemShapes(idx, chapters.size)
                                    )
                                }
                            }
                        }
                    }
                }

                // 气泡内本地叠加章节详情（返回键先关闭详情，不直接退出系列气泡）
                val activeNovel = workspace.activeNovel
                AnimatedVisibility(
                    visible = activeNovel != null,
                    enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.94f),
                    exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), targetScale = 0.94f),
                    modifier = Modifier.fillMaxSize().zIndex(16f)
                ) {
                    if (activeNovel != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.42f))
                                .clickable { manager.closeNovelInWorkspace(workspace.workspaceId) }
                                .padding(if (isPhone) 6.dp else 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(modifier = Modifier.fillMaxSize().clickable(enabled = false) {}) {
                                DetailInspectorHost(
                                    illust = null,
                                    novel = activeNovel,
                                    settings = settings,
                                    pixivUseCases = pixivUseCases,
                                    presentationStyle = DetailPresentationStyle.FLOATING_CENTER,
                                    isPhone = isPhone,
                                    isWideOverlay = !isPhone,
                                    bottomPadding = bottomPadding + 16.dp,
                                    onChangeStyle = { _, _ -> },
                                    onChangeSidebarWidth = {},
                                    onUpdateSettings = onUpdateSettings,
                                    onClose = { manager.closeNovelInWorkspace(workspace.workspaceId) },
                                    onOpenArtist = {},
                                    onOpenSeries = { sid, stitle -> manager.openNovelSeries(sid, stitle) },
                                    onSelectRelated = {},
                                    onOpenViewer = { _, _, _ -> },
                                    onTagClick = { tag ->
                                        onSearchTag(tag)
                                    },
                                    onBookmarkUpdated = {},
                                    onDownloadRequested = {},
                                    onStartReadingNovel = { target ->
                                        manager.openNovel(
                                            novelId = target.id,
                                            novelTitle = target.title,
                                            coverUrl = target.coverUrl,
                                            accountId = novelNavigation?.accountId
                                        )
                                    },
                                    onPinNovelBubble = { target ->
                                        manager.openNovel(
                                            novelId = target.id,
                                            novelTitle = target.title,
                                            coverUrl = target.coverUrl,
                                            accountId = novelNavigation?.accountId,
                                            focus = false
                                        )
                                        onShowMessage("已将《${target.title.ifBlank { "小说 #${target.id}" }}》挂入气泡栏")
                                    },
                                    onOpenNovelAuthor = { uid, name ->
                                        if (uid > 0L) manager.openArtist(uid, name)
                                    },
                                    onSelectRelatedNovel = { related ->
                                        manager.openNovelInWorkspace(workspace.workspaceId, related)
                                    },
                                    onNovelTagClick = { tag ->
                                        novelNavigation?.search?.invoke(tag)
                                    },
                                    onNovelBookmarkUpdated = { toggled ->
                                        manager.openNovelInWorkspace(workspace.workspaceId, toggled)
                                        novelNavigation?.updateBookmark(toggled)
                                    },
                                    onMessage = onShowMessage,
                                    onRequireAuth = onRequireAuth,
                                    onCollapsePlaceholder = { manager.closeNovelInWorkspace(workspace.workspaceId) },
                                    spotlightContext = DetailSpotlightContext.ARTIST_WORKSPACE
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
