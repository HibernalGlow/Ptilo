package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.novelfeed.NOVEL_SEARCH_MODE
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear

/**
 * Material 3 Expressive 风格的搜索输入栏：
 * 1. 响应式 Expressive 圆角：单行时为 24dp 药丸胶囊 (Pill)，标签换行多行时自适应形变为 18dp 圆角卡片，
 *    解决标签过多时变形为臃肿大椭圆的问题；
 * 2. 搜索、清空与保存预设按钮在多行时始终贴合底部对齐，左侧模式切换器对齐首行；
 * 3. 集成 Shaft 6 种搜索模式切换器与官方标签自动补全下拉弹层。
 */
@Composable
internal fun PtiloSearchBar(
    query: String,
    searchDraft: String,
    searchChips: List<String>,
    searchType: PtiloSearchType,
    mode: Int,
    isCompact: Boolean,
    isLoading: Boolean,
    autocompleteState: PtiloSearchAutocompleteState,
    onSearchTypeChange: (PtiloSearchType) -> Unit,
    onDraftChange: (String) -> Unit,
    onChipsChange: (List<String>) -> Unit,
    onClear: () -> Unit,
    onSavePreset: (() -> Unit)?,
    onSearch: (PtiloSearchType, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchBarWidthPx by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    val searchBarWidthDp = remember(searchBarWidthPx, density) {
        with(density) { searchBarWidthPx.toDp() }
    }
    var isMultiLine by remember { mutableStateOf(false) }
    val cornerRadius by animateDpAsState(
        targetValue = if (isMultiLine) 18.dp else 24.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "searchBarCorner"
    )

    fun triggerSearch() {
        val nextChips = commitDraftIntoChips(searchChips, searchDraft)
        val target = if (searchDraft.isNotBlank() || searchChips.isNotEmpty()) {
            if (searchType == PtiloSearchType.KEYWORD || searchType == PtiloSearchType.SMART) {
                nextChips.joinToString(" ")
            } else {
                searchDraft.ifBlank { query }
            }
        } else query
        onSearch(searchType, target)
    }

    Box(
        modifier = modifier.onGloballyPositioned { coords ->
            searchBarWidthPx = coords.size.width
        }
    ) {
        Surface(
            shape = RoundedCornerShape(cornerRadius),
            color = colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (isCompact) 44.dp else 46.dp)
                .animateContentSize(animationSpec = motionScheme.fastSpatialSpec())
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .padding(start = 8.dp, end = 5.dp)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PtiloSearchTypeSwitcher(
                    selectedType = searchType,
                    onSelectType = onSearchTypeChange,
                    modifier = Modifier
                        .align(if (isMultiLine) Alignment.Top else Alignment.CenterVertically)
                        .then(if (isMultiLine) Modifier.padding(top = 2.dp) else Modifier)
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .align(if (isMultiLine) Alignment.Top else Alignment.CenterVertically)
                        .onSizeChanged { size ->
                            val multiLineThresholdPx = with(density) { 40.dp.roundToPx() }
                            val wrapped = size.height > multiLineThresholdPx
                            if (isMultiLine != wrapped) {
                                isMultiLine = wrapped
                            }
                        },
                    contentAlignment = Alignment.CenterStart
                ) {
                    SearchTagInputField(
                        chips = if (searchType == PtiloSearchType.KEYWORD || searchType == PtiloSearchType.SMART) searchChips else emptyList(),
                        draft = if (searchType == PtiloSearchType.KEYWORD || searchType == PtiloSearchType.SMART) searchDraft else (if (searchDraft.isNotEmpty()) searchDraft else query),
                        onDraftChange = onDraftChange,
                        onChipsChange = onChipsChange,
                        placeholder = when (searchType) {
                            PtiloSearchType.SMART -> when (mode) {
                                NOVEL_SEARCH_MODE -> "搜索小说标题/标签，或粘贴作品ID与链接…"
                                1 -> "搜索画师昵称/账号，或输入画师UID与链接…"
                                else -> "搜索标签、作品名或角色，或输入ID与网址…"
                            }
                            PtiloSearchType.KEYWORD -> when (mode) {
                                NOVEL_SEARCH_MODE -> "搜索小说标题或标签…"
                                1 -> "搜索画师昵称或账号…"
                                else -> "搜索标签、作品名或角色…"
                            }
                            PtiloSearchType.ILLUST_ID -> "输入插画/漫画作品 ID (纯数字)…"
                            PtiloSearchType.ARTIST_ID -> "输入画师 UID (纯数字)…"
                            PtiloSearchType.NOVEL_ID -> "输入小说作品 ID (纯数字)…"
                            PtiloSearchType.URL_JUMP -> "输入或粘贴 Pixiv 网页链接…"
                        },
                        onSearch = { triggerSearch() },
                        enableChips = (searchType == PtiloSearchType.KEYWORD || searchType == PtiloSearchType.SMART),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .align(if (isMultiLine) Alignment.Bottom else Alignment.CenterVertically)
                        .then(if (isMultiLine) Modifier.padding(bottom = 1.dp) else Modifier)
                ) {
                    if (query.isNotEmpty() || searchDraft.isNotEmpty()) {
                        IconButton(
                            onClick = onClear,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                painterResource(Res.drawable.clear),
                                contentDescription = "清空",
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    if (onSavePreset != null) {
                        FilledTonalButton(
                            onClick = onSavePreset,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text("存为预设", style = typography.labelMedium)
                        }
                    }
                    Button(
                        onClick = { triggerSearch() },
                        enabled = !isLoading && (query.isNotBlank() || searchDraft.isNotBlank()),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = if (isCompact) 14.dp else 16.dp, vertical = 0.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text(if (searchType == PtiloSearchType.URL_JUMP) "前往" else "搜索", style = typography.labelLarge)
                    }
                }
            }
        }

        if (autocompleteState.isVisible && autocompleteState.candidates.isNotEmpty()) {
            Popup(
                popupPositionProvider = remember(density) {
                    SearchAutocompletePositionProvider(density, verticalMargin = 6.dp)
                },
                onDismissRequest = { autocompleteState.dismiss() },
                properties = PopupProperties(
                    focusable = false,
                    dismissOnClickOutside = true,
                    dismissOnBackPress = true
                )
            ) {
                PtiloSearchAutocompleteDropdown(
                    candidates = autocompleteState.candidates,
                    keyword = searchDraft,
                    onSelect = { tag ->
                        val nextChips = if (tag.name in searchChips) searchChips else searchChips + tag.name
                        val nextQuery = nextChips.joinToString(" ")
                        onDraftChange("")
                        onChipsChange(nextChips)
                        onSearch(searchType, nextQuery)
                        autocompleteState.dismiss()
                    },
                    onAppend = { tag ->
                        val nextChips = if (tag.name in searchChips) searchChips else searchChips + tag.name
                        onDraftChange("")
                        onChipsChange(nextChips)
                        autocompleteState.dismiss()
                    },
                    modifier = Modifier.width(searchBarWidthDp)
                )
            }
        }
    }
}
