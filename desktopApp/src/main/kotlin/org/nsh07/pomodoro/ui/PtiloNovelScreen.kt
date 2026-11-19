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
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

/**
 * 桌面端双栏小说阅读工作区（复用 Tomato 分组列表与版心设计，直接调用共享 PixivUseCases）：
 * - 左栏：小说搜索与列表（SegmentedListItem）
 * - 右栏：大屏阅读排版（可调字号、行距、上下章跳转、一键导出 TXT / Markdown）
 */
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
        // 左栏：搜索 + 小说目录列表
        Column(
            modifier = Modifier
                .width(360.dp)
                .fillMaxHeight()
                .padding(start = 16.dp, end = 12.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("搜索 Pixiv 小说关键词") },
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { doSearch() },
                    enabled = !isSearching && query.isNotBlank(),
                    shape = CircleShape
                ) {
                    Text("搜")
                }
            }

            when {
                isSearching -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                errorMsg != null -> Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(errorMsg!!, color = colorScheme.error, style = typography.bodySmall)
                    FilledTonalButton(onClick = onOpenLogin, shape = CircleShape) { Text("登录 Pixiv 账号") }
                }
                novels.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("输入关键词搜索 Pixiv 小说", color = colorScheme.onSurfaceVariant, style = typography.bodyMedium)
                }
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

        // 右栏：大屏阅读器
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(detailPaneTopBarColors.containerColor),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                isReading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                readingContent == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("在左侧选择一篇小说开始大屏阅读", color = colorScheme.onSurfaceVariant)
                }
                else -> {
                    val content = readingContent!!
                    Column(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxSize()
                            .padding(horizontal = 32.dp)
                    ) {
                        // 阅读工具栏：字号 / 行距 / 导出
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(
                                    onClick = { onUpdateSettings(settings.copy(novelFontSize = (settings.novelFontSize - 2).coerceAtLeast(14))) },
                                    shape = CircleShape
                                ) { Text("A-") }
                                Text("${settings.novelFontSize}sp", style = typography.labelMedium)
                                OutlinedButton(
                                    onClick = { onUpdateSettings(settings.copy(novelFontSize = (settings.novelFontSize + 2).coerceAtMost(30))) },
                                    shape = CircleShape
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

                        HorizontalDivider()

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(top = 20.dp, bottom = bottomPadding),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(content.title, style = typography.headlineMedium)
                            Text("作者：${content.authorName} · ID #${content.id}", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                            Text(
                                text = content.text,
                                fontSize = settings.novelFontSize.sp,
                                lineHeight = (settings.novelFontSize * settings.novelLineSpacing).sp,
                                color = colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                if (content.prevNovelId != null) {
                                    OutlinedButton(onClick = { loadNovel(content.prevNovelId!!) }, shape = CircleShape) {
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
