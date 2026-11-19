package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.CustomColors.topBarColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.NovelReadDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.query_stats

/**
 * 桌面端双栏小说阅读工作区（Material 3 Expressive 规范）：
 * - 左栏：胶囊式搜索栏 + Tomato `SegmentedListItem` 目录列表
 * - 右栏：Expressive `extraLargeIncreased` 纸感阅读卡片 + 悬浮胶囊工具栏 + TXT / Markdown 导出
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloNovelScreen(
    pixivUseCases: PixivUseCases,
    settings: PtiloSettings,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenLogin: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var novels by remember { mutableStateOf<List<NovelSummaryDto>>(emptyList()) }
    var selectedNovelId by remember { mutableStateOf<Long?>(null) }
    var readingContent by remember { mutableStateOf<NovelReadDto?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var isReading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun loadNovel(id: Long) {
        selectedNovelId = id
        isReading = true
        scope.launch {
            val res = pixivUseCases.readNovel(id)
            if (res.ok) {
                readingContent = res.data
            } else {
                onShowMessage(res.error?.message ?: "读取小说失败")
            }
            isReading = false
        }
    }

    fun doSearch() {
        if (query.isBlank()) return
        isSearching = true
        errorMsg = null
        scope.launch {
            val res = pixivUseCases.searchNovels(query, limit = 30)
            if (res.ok) {
                novels = res.data?.items.orEmpty()
            } else {
                errorMsg = res.error?.message ?: "搜索小说失败"
            }
            isSearching = false
        }
    }

    Row(modifier = Modifier.fillMaxSize().background(topBarColors.containerColor)) {
        // 左栏：Expressive 胶囊搜索 + 分段目录
        Column(
            modifier = Modifier
                .width(360.dp)
                .fillMaxHeight()
                .padding(start = 20.dp, end = 12.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(painterResource(Res.drawable.query_stats), contentDescription = null, tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("搜索 Pixiv 小说...", style = typography.bodyMedium) },
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = colorScheme.surfaceContainerHigh,
                            focusedIndicatorColor = colorScheme.surfaceContainerHigh,
                            unfocusedIndicatorColor = colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { doSearch() },
                        enabled = !isSearching && query.isNotBlank(),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) { Text("搜索") }
                }
            }

            when {
                isSearching -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在搜索小说" })
                }
                errorMsg != null -> ExpressiveEmptyCard(
                    title = "搜索失败",
                    subtitle = errorMsg!!,
                    actionLabel = "登录 Pixiv 账号",
                    onAction = onOpenLogin
                )
                novels.isEmpty() -> ExpressiveEmptyCard(
                    title = "探索 Pixiv 小说",
                    subtitle = "输入作品名、角色名或标签关键词即可开始搜索与沉浸阅读。",
                    actionLabel = null,
                    onAction = {}
                )
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(novels, key = { _, n -> n.id }) { index, novel ->
                        SegmentedListItem(
                            onClick = { loadNovel(novel.id) },
                            selected = selectedNovelId == novel.id,
                            leadingContent = { Icon(painterResource(Res.drawable.mobile_text), contentDescription = null) },
                            content = { Text(novel.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Text(
                                    "${novel.authorName} • ${novel.textLength}字 • ♥${novel.totalBookmarks}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = listItemColors,
                            shapes = segmentedListItemShapes(index, novels.size)
                        )
                    }
                }
            }
        }

        // 右栏：Expressive 大屏沉浸阅读器
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(detailPaneTopBarColors.containerColor)
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                isReading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载正文" })
                }
                readingContent == null -> ExpressiveEmptyCard(
                    title = "大屏小说阅读器",
                    subtitle = "在左侧选择任意一篇小说，支持自定义字号、上下章跳转以及导出 TXT / Markdown。",
                    actionLabel = null,
                    onAction = {}
                )
                else -> {
                    val content = readingContent!!
                    Column(
                        modifier = Modifier
                            .widthIn(max = 780.dp)
                            .fillMaxSize()
                    ) {
                        // 悬浮胶囊阅读工具栏
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.surfaceBright,
                            tonalElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    FilledTonalButton(
                                        onClick = { onUpdateSettings(settings.copy(novelFontSize = (settings.novelFontSize - 2).coerceAtLeast(14))) },
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) { Text("A-") }
                                    Text("${settings.novelFontSize} sp", style = typography.labelLargeEmphasized, color = colorScheme.primary)
                                    FilledTonalButton(
                                        onClick = { onUpdateSettings(settings.copy(novelFontSize = (settings.novelFontSize + 2).coerceAtMost(30))) },
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) { Text("A+") }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = {
                                            scope.launch {
                                                val res = pixivUseCases.exportNovel(content.id, "txt")
                                                onShowMessage(if (res.ok) "已导出 TXT: ${res.data?.path}" else (res.error?.message ?: "导出失败"))
                                            }
                                        },
                                        shape = CircleShape
                                    ) {
                                        Icon(painterResource(Res.drawable.arrow_down), contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("导出 TXT")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                val res = pixivUseCases.exportNovel(content.id, "md")
                                                onShowMessage(if (res.ok) "已导出 MD: ${res.data?.path}" else (res.error?.message ?: "导出失败"))
                                            }
                                        },
                                        shape = CircleShape
                                    ) { Text("导出 MD") }
                                }
                            }
                        }

                        // 纸感 Expressive 正文卡片
                        Surface(
                            shape = shapes.extraLargeIncreased,
                            color = colorScheme.surfaceBright,
                            modifier = Modifier.weight(1f).fillMaxWidth().padding(bottom = bottomPadding)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 32.dp, vertical = 28.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text(content.title, style = typography.headlineMediumEmphasized, color = colorScheme.onSurface)
                                Surface(shape = CircleShape, color = colorScheme.surfaceContainerHigh) {
                                    Text(
                                        "作者：${content.authorName} · ID #${content.id}",
                                        style = typography.labelMedium,
                                        color = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                                HorizontalDivider()
                                Text(
                                    text = content.text,
                                    fontSize = settings.novelFontSize.sp,
                                    lineHeight = (settings.novelFontSize * settings.novelLineSpacing).sp,
                                    color = colorScheme.onSurface
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    if (content.prevNovelId != null) {
                                        FilledTonalButton(onClick = { loadNovel(content.prevNovelId!!) }, shape = CircleShape) {
                                            Text("← 上一章")
                                        }
                                    } else Spacer(Modifier.width(1.dp))

                                    if (content.nextNovelId != null) {
                                        Button(onClick = { loadNovel(content.nextNovelId!!) }, shape = CircleShape) {
                                            Text("下一章 →")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
