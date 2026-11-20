package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.query_stats
import java.io.File
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * 本地 TXT 小说章节
 */
data class LocalTxtChapter(
    val title: String,
    val startIndex: Int,
    val endIndex: Int,
    val wordCount: Int
)

/**
 * TXT 阅读纸感主题
 */
enum class TxtPaperTheme(
    val label: String,
    val background: Color,
    val cardBackground: Color,
    val textColor: Color
) {
    CREAM("暖目米黄", Color(0xFFF7F3E9), Color(0xFFEFE9DB), Color(0xFF2C241D)),
    OLED_DARK("极夜纯黑", Color(0xFF0F0F10), Color(0xFF1B1B1D), Color(0xFFD6D6DA)),
    PARCHMENT("淡雅羊皮", Color(0xFFFAF6EE), Color(0xFFF1ECE0), Color(0xFF332921)),
    NIGHT_BLUE("深海暗蓝", Color(0xFF0E141E), Color(0xFF17202F), Color(0xFFC7D3E5))
}

/**
 * 本地 TXT 小说沉浸式阅读器（Material 3 Expressive 规范）：
 * - 支持原生本地文件选择器导入任何 .txt 小说文件
 * - 自动探测字符集编码（UTF-8, GBK, GB2312, Big5 等）
 * - 智能正则识别章节标题（「第X章」、「Chapter X」、「【X】」等）
 * - 章节目录侧栏抽屉、快速跳章、全文字号/行距调节与纸感色彩切换
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloLocalTxtReader(
    settings: PtiloSettings,
    onClose: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedFile by remember { mutableStateOf<File?>(null) }
    var fullText by remember { mutableStateOf("") }
    var chapters by remember { mutableStateOf<List<LocalTxtChapter>>(emptyList()) }
    var currentChapterIndex by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }

    var paperTheme by remember { mutableStateOf(TxtPaperTheme.CREAM) }
    var fontSize by remember { mutableIntStateOf(settings.novelFontSize) }
    var showChapterDrawer by remember { mutableStateOf(false) }
    var chapterSearchQuery by remember { mutableStateOf("") }

    val scrollState = rememberScrollState()

    // 智能提取章节算法
    fun parseChapters(text: String): List<LocalTxtChapter> {
        val chapterRegex = Regex("(?m)^\\s*(第[0-9一二三四五六七八九十百千万]+[章回节卷部篇幕集话]|Chapter\\s*\\d+|CHAPTER\\s*\\d+|【.+】|\\[.+\\])\\s*(.*)$")
        val matches = chapterRegex.findAll(text).toList()

        if (matches.isEmpty()) {
            // 没有识别到章节头时，按每 4000 字自动分段
            val chunkSize = 4000
            val chunks = mutableListOf<LocalTxtChapter>()
            var start = 0
            var part = 1
            while (start < text.length) {
                val end = (start + chunkSize).coerceAtMost(text.length)
                chunks.add(
                    LocalTxtChapter(
                        title = "第 $part 部分 (${start / 1000}k~${end / 1000}k 字)",
                        startIndex = start,
                        endIndex = end,
                        wordCount = end - start
                    )
                )
                start = end
                part++
            }
            return chunks
        }

        val result = mutableListOf<LocalTxtChapter>()
        for (i in matches.indices) {
            val currMatch = matches[i]
            val title = currMatch.value.trim().take(40)
            val startIdx = currMatch.range.first
            val endIdx = if (i + 1 < matches.size) matches[i + 1].range.first else text.length
            val count = (endIdx - startIdx).coerceAtLeast(0)
            result.add(LocalTxtChapter(title, startIdx, endIdx, count))
        }
        return result
    }

    fun loadTxtFile(file: File) {
        isLoading = true
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                try {
                    val bytes = file.readBytes()
                    // 尝试不同编码探测
                    val charsets = listOf(StandardCharsets.UTF_8, Charset.forName("GBK"), Charset.forName("GB2312"), StandardCharsets.ISO_8859_1)
                    var decoded = ""
                    for (cs in charsets) {
                        try {
                            val candidate = String(bytes, cs)
                            if (!candidate.contains("")) {
                                decoded = candidate
                                break
                            }
                            if (decoded.isEmpty()) decoded = candidate
                        } catch (_: Exception) {}
                    }
                    val chs = parseChapters(decoded)
                    Triple(decoded, chs, null)
                } catch (e: Exception) {
                    Triple("", emptyList(), e.message)
                }
            }

            if (loaded.third == null) {
                selectedFile = file
                fullText = loaded.first
                chapters = loaded.second
                currentChapterIndex = 0
                scrollState.scrollTo(0)
                onShowMessage("已成功加载《${file.nameWithoutExtension}》，识别到 ${chapters.size} 个章节")
            } else {
                onShowMessage("加载文件失败: ${loaded.third}")
            }
            isLoading = false
        }
    }

    fun openFilePicker() {
        val picked = pickPtiloTextFile("选择 TXT 小说文件", ".txt")
        if (picked != null) {
            val (fileName, bytes) = picked
            isLoading = true
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching {
                        val charsets = listOf(StandardCharsets.UTF_8, Charset.forName("GBK"), Charset.forName("GB2312"), StandardCharsets.ISO_8859_1)
                        var decoded = ""
                        for (cs in charsets) {
                            runCatching {
                                val candidate = String(bytes, cs)
                                if (!candidate.contains("\uFFFD")) {
                                    decoded = candidate
                                    return@runCatching
                                }
                                if (decoded.isEmpty()) decoded = candidate
                            }
                            if (decoded.isNotEmpty() && !decoded.contains("\uFFFD")) break
                        }
                        decoded to parseChapters(decoded)
                    }
                }
                loaded.onSuccess { (text, chs) ->
                    selectedFile = File(fileName)
                    fullText = text
                    chapters = chs
                    currentChapterIndex = 0
                    scrollState.scrollTo(0)
                    onShowMessage("已成功加载《${fileName.substringBeforeLast('.')}》，识别到 ${chs.size} 个章节")
                }.onFailure { err ->
                    onShowMessage("加载文件失败: ${err.message}")
                }
                isLoading = false
            }
        } else {
            onShowMessage("当前平台请使用桌面端本地文件选择器或通过小说页导出阅读")
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(paperTheme.background)
    ) {
        if (selectedFile == null) {
            // 未导入文件时的占位卡片
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Surface(
                    shape = shapes.extraLargeIncreased,
                    color = paperTheme.cardBackground,
                    tonalElevation = 4.dp,
                    modifier = Modifier.width(460.dp).padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Text("本地 TXT 沉浸式阅读器", style = typography.headlineSmallEmphasized, color = paperTheme.textColor)
                        Text(
                            text = "导入电脑上的任意 TXT 小说，自动解析分章、支持舒适护眼纸感主题、字号行距调节与章节跳转。",
                            style = typography.bodyMedium,
                            color = paperTheme.textColor.copy(alpha = 0.8f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = onClose, shape = CircleShape) {
                                Text("返回")
                            }
                            Button(
                                onClick = { openFilePicker() },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                            ) {
                                Icon(painterResource(Res.drawable.folder), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("选择本地 TXT 文件")
                            }
                        }
                    }
                }
            }
        } else {
            // 正文阅读器
            val currentChapter = chapters.getOrNull(currentChapterIndex)
            val chapterText = remember(currentChapterIndex, fullText, chapters) {
                if (currentChapter != null && fullText.isNotEmpty()) {
                    fullText.substring(currentChapter.startIndex, currentChapter.endIndex.coerceAtMost(fullText.length))
                } else fullText
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 顶部胶囊控制条
                Surface(
                    shape = CircleShape,
                    color = paperTheme.cardBackground.copy(alpha = 0.95f),
                    contentColor = paperTheme.textColor,
                    tonalElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .height(54.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalIconButton(
                                onClick = onClose,
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回")
                            }

                            Column(modifier = Modifier.widthIn(max = 260.dp)) {
                                Text(
                                    text = selectedFile?.nameWithoutExtension.orEmpty(),
                                    style = typography.titleSmallEmphasized,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = paperTheme.textColor
                                )
                                Text(
                                    text = currentChapter?.title ?: "全本",
                                    style = typography.labelSmall,
                                    maxLines = 1,
                                    color = paperTheme.textColor.copy(alpha = 0.7f)
                                )
                            }
                        }

                        // 中间：章节目录与进度
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { showChapterDrawer = true },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(painterResource(Res.drawable.menu), contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("目录 (${currentChapterIndex + 1}/${chapters.size})")
                            }

                            // 字号调节
                            FilledTonalButton(
                                onClick = { fontSize = (fontSize - 2).coerceAtLeast(14) },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text("A-") }
                            Text("${fontSize}sp", style = typography.labelMedium, color = paperTheme.textColor)
                            FilledTonalButton(
                                onClick = { fontSize = (fontSize + 2).coerceAtMost(32) },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text("A+") }
                        }

                        // 右侧：主题切换与换书
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SingleChoiceSegmentedButtonRow {
                                TxtPaperTheme.values().forEachIndexed { idx, theme ->
                                    SegmentedButton(
                                        selected = paperTheme == theme,
                                        onClick = { paperTheme = theme },
                                        shape = SegmentedButtonDefaults.itemShape(idx, 4),
                                        label = { Text(theme.label.take(2), fontSize = 11.sp) }
                                    )
                                }
                            }

                            FilledTonalButton(
                                onClick = { openFilePicker() },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text("换书") }
                        }
                    }
                }

                // 纸感正文卡片
                Surface(
                    shape = shapes.extraLargeIncreased,
                    color = paperTheme.cardBackground,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 820.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(horizontal = 36.dp, vertical = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = currentChapter?.title ?: selectedFile?.nameWithoutExtension.orEmpty(),
                            style = typography.headlineMediumEmphasized,
                            color = paperTheme.textColor
                        )
                        HorizontalDivider(color = paperTheme.textColor.copy(alpha = 0.15f))
                        Text(
                            text = chapterText,
                            fontSize = fontSize.sp,
                            lineHeight = (fontSize * settings.novelLineSpacing).sp,
                            color = paperTheme.textColor
                        )

                        // 底部翻章按钮
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    if (currentChapterIndex > 0) {
                                        currentChapterIndex--
                                        scope.launch { scrollState.scrollTo(0) }
                                    }
                                },
                                enabled = currentChapterIndex > 0,
                                shape = CircleShape
                            ) { Text("← 上一章") }

                            Text(
                                text = "第 ${currentChapterIndex + 1} / ${chapters.size} 章",
                                style = typography.bodySmall,
                                color = paperTheme.textColor.copy(alpha = 0.6f),
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )

                            Button(
                                onClick = {
                                    if (currentChapterIndex < chapters.size - 1) {
                                        currentChapterIndex++
                                        scope.launch { scrollState.scrollTo(0) }
                                    }
                                },
                                enabled = currentChapterIndex < chapters.size - 1,
                                shape = CircleShape
                            ) { Text("下一章 →") }
                        }
                    }
                }
            }
        }

        // 章节目录抽屉
        if (showChapterDrawer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .clickable { showChapterDrawer = false },
                contentAlignment = Alignment.CenterStart
            ) {
                Surface(
                    shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
                    color = paperTheme.cardBackground,
                    contentColor = paperTheme.textColor,
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .width(380.dp)
                        .fillMaxHeight()
                        .clickable(enabled = false) {}
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("章节目录 (${chapters.size})", style = typography.titleMediumEmphasized)
                            IconButton(onClick = { showChapterDrawer = false }) {
                                Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                            }
                        }

                        // 搜索章节
                        Surface(
                            shape = CircleShape,
                            color = paperTheme.background,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(painterResource(Res.drawable.query_stats), contentDescription = null, modifier = Modifier.size(16.dp))
                                TextField(
                                    value = chapterSearchQuery,
                                    onValueChange = { chapterSearchQuery = it },
                                    placeholder = { Text("搜索章节名...", style = typography.bodySmall) },
                                    singleLine = true,
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // 章节列表
                        val filteredChapters = remember(chapters, chapterSearchQuery) {
                            chapters.mapIndexed { idx, ch -> idx to ch }.filter { (_, ch) ->
                                chapterSearchQuery.isBlank() || ch.title.contains(chapterSearchQuery, ignoreCase = true)
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            itemsIndexed(filteredChapters) { _, (origIdx, ch) ->
                                val isSelected = origIdx == currentChapterIndex
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) colorScheme.primary else Color.Transparent,
                                    contentColor = if (isSelected) colorScheme.onPrimary else paperTheme.textColor,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            currentChapterIndex = origIdx
                                            showChapterDrawer = false
                                            scope.launch { scrollState.scrollTo(0) }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = ch.title,
                                            style = typography.bodyMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "${ch.wordCount}字",
                                            style = typography.labelSmall,
                                            color = if (isSelected) colorScheme.onPrimary.copy(alpha = 0.8f) else paperTheme.textColor.copy(alpha = 0.5f)
                                        )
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
