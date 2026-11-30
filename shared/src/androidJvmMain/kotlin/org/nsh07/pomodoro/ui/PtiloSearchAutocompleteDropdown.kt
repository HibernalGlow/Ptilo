package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.SearchAutocompleteTagDto
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.label
import kotlin.math.max

/**
 * 构建高亮搜索词匹配的 [AnnotatedString]：
 * 匹配的用户输入子串使用主题 [matchColor] 与加粗展示，其余文本使用 [normalColor] 正常显示。
 */
internal fun buildHighlightedTagText(
    name: String,
    keyword: String,
    matchColor: Color,
    normalColor: Color,
    matchFontWeight: FontWeight = FontWeight.Bold,
    normalFontWeight: FontWeight = FontWeight.Normal,
): AnnotatedString {
    val trimmedKey = keyword.trim()
    if (trimmedKey.isEmpty() || !name.contains(trimmedKey, ignoreCase = true)) {
        return AnnotatedString(name, SpanStyle(color = normalColor, fontWeight = normalFontWeight))
    }
    return buildAnnotatedString {
        var current = 0
        val lowerName = name.lowercase()
        val lowerKey = trimmedKey.lowercase()
        while (current < name.length) {
            val idx = lowerName.indexOf(lowerKey, current)
            if (idx == -1) {
                withStyle(SpanStyle(color = normalColor, fontWeight = normalFontWeight)) {
                    append(name.substring(current))
                }
                break
            }
            if (idx > current) {
                withStyle(SpanStyle(color = normalColor, fontWeight = normalFontWeight)) {
                    append(name.substring(current, idx))
                }
            }
            val matchEnd = idx + lowerKey.length
            withStyle(SpanStyle(color = matchColor, fontWeight = matchFontWeight)) {
                append(name.substring(idx, matchEnd))
            }
            current = matchEnd
        }
    }
}

/**
 * 搜索框下拉候选菜单锚点定位器：
 * - 始终贴合搜索框正下方 [verticalMargin] 处；
 * - 水平方向严格约束在窗口可视范围内，避免窄屏或靠边时截断。
 */
internal class SearchAutocompletePositionProvider(
    private val density: Density,
    private val verticalMargin: Dp = 6.dp
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val marginPx = with(density) { verticalMargin.roundToPx() }
        val x = anchorBounds.left.coerceIn(0, max(0, windowSize.width - popupContentSize.width))
        val y = anchorBounds.bottom + marginPx
        return IntOffset(x, y)
    }
}

/**
 * 搜索联想候选词状态控制器：
 * - 防抖 (默认 300ms) 查询 Pixiv 官方标签自动补全接口；
 * - 纯数字输入或空白输入自动跳过补全；
 * - 离开搜索或按下回车时支持静默清理。
 */
internal class PtiloSearchAutocompleteState(
    private val pixivUseCases: PixivUseCases?,
    private val debounceMs: Long,
    private val scope: CoroutineScope,
    private val customAutocomplete: (suspend (String) -> List<SearchAutocompleteTagDto>)? = null
) {
    var candidates by mutableStateOf<List<SearchAutocompleteTagDto>>(emptyList())
        private set

    var isVisible by mutableStateOf(false)
        private set

    var isLoading by mutableStateOf(false)
        private set

    private var searchJob: Job? = null
    var lastQueriedWord: String = ""
        private set

    fun onDraftChanged(draft: String, isSupportedMode: Boolean) {
        searchJob?.cancel()
        val word = draft.trim()
        if (word.isBlank() || !isSupportedMode || word.all { it.isDigit() }) {
            candidates = emptyList()
            isVisible = false
            lastQueriedWord = ""
            return
        }
        searchJob = scope.launch {
            delay(debounceMs)
            isLoading = true
            val data: List<SearchAutocompleteTagDto>? = try {
                if (customAutocomplete != null) {
                    customAutocomplete.invoke(word)
                } else {
                    val response = pixivUseCases?.searchAutocomplete(word)
                    if (response != null && response.ok) response.data else null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            isLoading = false
            if (data != null && data.isNotEmpty()) {
                candidates = data
                lastQueriedWord = word
                isVisible = true
            } else {
                candidates = emptyList()
                isVisible = false
            }
        }
    }

    fun dismiss() {
        isVisible = false
    }

    fun clear() {
        searchJob?.cancel()
        candidates = emptyList()
        isVisible = false
        lastQueriedWord = ""
    }
}

@Composable
internal fun rememberPtiloSearchAutocompleteState(
    pixivUseCases: PixivUseCases?,
    debounceMs: Long = 300L,
    scope: CoroutineScope = rememberCoroutineScope(),
    customAutocomplete: (suspend (String) -> List<SearchAutocompleteTagDto>)? = null
): PtiloSearchAutocompleteState {
    return remember(pixivUseCases, debounceMs, scope, customAutocomplete) {
        PtiloSearchAutocompleteState(pixivUseCases, debounceMs, scope, customAutocomplete)
    }
}

/**
 * 符合 Material 3 Expressive 规范的搜索下拉联想候选框：
 * - 遵循 Expressive 容器圆角 ([TomatoShapeDefaults.cardShape]) 与 Tonal Elevation 层次；
 * - 使用物理弹簧动效过渡展开/收拢；
 * - 支持直接单点触发即搜，或点击右侧快捷添加 ("+") 填入搜索标签，极低摩擦。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloSearchAutocompleteDropdown(
    candidates: List<SearchAutocompleteTagDto>,
    keyword: String,
    onSelect: (SearchAutocompleteTagDto) -> Unit,
    onAppend: (SearchAutocompleteTagDto) -> Unit,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 280.dp,
) {
    val motion = MaterialTheme.motionScheme
    val shape = TomatoShapeDefaults.cardShape

    Surface(
        shape = shape,
        color = colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.clip(shape)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .animateContentSize(animationSpec = motion.fastSpatialSpec()),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            itemsIndexed(
                items = candidates,
                key = { _, tag -> tag.name }
            ) { index, tag ->
                AutocompleteCandidateRow(
                    tag = tag,
                    keyword = keyword,
                    onSelect = { onSelect(tag) },
                    onAppend = { onAppend(tag) },
                    modifier = Modifier.fillMaxWidth()
                )
                if (index < candidates.size - 1) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        thickness = 0.5.dp,
                        color = colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AutocompleteCandidateRow(
    tag: SearchAutocompleteTagDto,
    keyword: String,
    onSelect: () -> Unit,
    onAppend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primaryColor = colorScheme.primary
    val onSurfaceColor = colorScheme.onSurface
    val highlightedTitle = remember(tag.name, keyword, primaryColor, onSurfaceColor) {
        buildHighlightedTagText(
            name = tag.name,
            keyword = keyword,
            matchColor = primaryColor,
            normalColor = onSurfaceColor
        )
    }
    val hasTranslation = !tag.translatedName.isNullOrBlank() && tag.translatedName != tag.name

    Row(
        modifier = modifier
            .combinedClickable(
                onClick = onSelect,
                onLongClick = onAppend,
                role = Role.Button
            )
            .padding(start = 14.dp, end = 6.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            painter = painterResource(Res.drawable.label),
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = highlightedTitle,
                style = typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (hasTranslation) {
                Text(
                    text = "译：${tag.translatedName}",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(
            onClick = onAppend,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                painter = painterResource(Res.drawable.add),
                contentDescription = "添加到输入框",
                tint = colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

// ── Compose Previews ─────────────────────────────────────────────────────────

private val previewSampleCandidates = listOf(
    SearchAutocompleteTagDto(name = "初音ミク", translatedName = "初音未来"),
    SearchAutocompleteTagDto(name = "初音ミク10000users入り", translatedName = "初音未来10000人收藏"),
    SearchAutocompleteTagDto(name = "初音ミクAppend", translatedName = null),
    SearchAutocompleteTagDto(name = "VOCALOID", translatedName = null),
    SearchAutocompleteTagDto(name = "鏡音リン", translatedName = "镜音铃"),
)

@Preview(name = "Search Autocomplete · Light 412dp", widthDp = 412, heightDp = 320)
@Composable
private fun SearchAutocompleteLightPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface(color = colorScheme.surface) {
            PtiloSearchAutocompleteDropdown(
                candidates = previewSampleCandidates,
                keyword = "初音",
                onSelect = {},
                onAppend = {},
                modifier = Modifier.padding(16.dp).fillMaxWidth()
            )
        }
    }
}

@Preview(name = "Search Autocomplete · Dark 412dp", widthDp = 412, heightDp = 320)
@Composable
private fun SearchAutocompleteDarkPreview() {
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        Surface(color = colorScheme.surface) {
            PtiloSearchAutocompleteDropdown(
                candidates = previewSampleCandidates,
                keyword = "初音",
                onSelect = {},
                onAppend = {},
                modifier = Modifier.padding(16.dp).fillMaxWidth()
            )
        }
    }
}

@Preview(name = "Search Autocomplete · Narrow 360dp", widthDp = 360, heightDp = 320)
@Composable
private fun SearchAutocompleteNarrowPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface(color = colorScheme.surface) {
            PtiloSearchAutocompleteDropdown(
                candidates = previewSampleCandidates,
                keyword = "初音ミク",
                onSelect = {},
                onAppend = {},
                modifier = Modifier.padding(12.dp).fillMaxWidth()
            )
        }
    }
}
