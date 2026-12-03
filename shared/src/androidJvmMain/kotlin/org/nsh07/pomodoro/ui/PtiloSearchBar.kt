package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.novelfeed.NOVEL_SEARCH_MODE
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.search

/**
 * Material 3 Expressive 搜索栏（SearchBar + InputChip FlowRow + SearchView 联想弹层）：
 * 1. 搜索框与标签分离：顶部始终保持紧凑单行 Pill（46dp / 48dp）专注文本输入，不再因多标签换行撑成臃肿椭圆；
 * 2. 下方独立 FlowRow 承载「存为预设」AssistChip（固定在最左侧）与已选搜索标签 InputChip，自动换行且在竖屏下永不被遮挡；
 * 3. 官方标签自动补全通过独立 [Popup] 严格锚定在搜索框正下方展开，且 `focusable = false` 不抢占输入焦点，绝不盖住搜索框。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloSearchBar(
    query: String,
    searchDraft: String,
    searchChips: List<String>,
    searchType: PtiloSearchType = PtiloSearchType.KEYWORD,
    mode: Int,
    isCompact: Boolean,
    isLoading: Boolean,
    autocompleteState: PtiloSearchAutocompleteState?,
    onSearchTypeChange: ((PtiloSearchType) -> Unit)? = null,
    onDraftChange: (String) -> Unit,
    onChipsChange: (List<String>) -> Unit,
    onClear: () -> Unit,
    onSavePreset: (() -> Unit)?,
    onSearch: (PtiloSearchType, String) -> Unit,
    showTypeSwitcher: Boolean = onSearchTypeChange != null,
    showChipTray: Boolean = true,
    trailingAccessory: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var searchBarWidthPx by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    val searchBarWidthDp = remember(searchBarWidthPx, density) {
        with(density) { searchBarWidthPx.toDp() }
    }
    val chipsEnabled = searchType == PtiloSearchType.KEYWORD || searchType == PtiloSearchType.SMART
    val visibleChips = if (chipsEnabled) searchChips else emptyList()
    val shouldShowChipTray = showChipTray && (visibleChips.isNotEmpty() || onSavePreset != null)

    fun triggerSearch() {
        val nextChips = commitDraftIntoChips(searchChips, searchDraft)
        val target = if (searchDraft.isNotBlank() || searchChips.isNotEmpty()) {
            if (chipsEnabled) {
                nextChips.joinToString(" ")
            } else {
                searchDraft.ifBlank { query }
            }
        } else query
        onSearch(searchType, target)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .onGloballyPositioned { coords -> searchBarWidthPx = coords.size.width }
            ) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHigh,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isCompact) 46.dp else 48.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = if (showTypeSwitcher) 8.dp else 14.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (showTypeSwitcher && onSearchTypeChange != null) {
                            PtiloSearchTypeSwitcher(
                                selectedType = searchType,
                                onSelectType = onSearchTypeChange
                            )
                        } else {
                            Icon(
                                painter = painterResource(Res.drawable.search),
                                contentDescription = null,
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            SearchTagInputField(
                                chips = visibleChips,
                                draft = if (chipsEnabled) searchDraft else (if (searchDraft.isNotEmpty()) searchDraft else query),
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
                                enableChips = chipsEnabled,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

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

                        Button(
                            onClick = { triggerSearch() },
                            enabled = !isLoading && (query.isNotBlank() || searchDraft.isNotBlank()),
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = if (isCompact) 14.dp else 16.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text(
                                text = if (searchType == PtiloSearchType.URL_JUMP) "前往" else "搜索",
                                style = typography.labelLarge
                            )
                        }
                    }
                }

                // SearchView 联想下拉弹层：严格锚定在搜索条正下方，绝不覆盖输入框
                if (autocompleteState != null && autocompleteState.isVisible && autocompleteState.candidates.isNotEmpty() && searchBarWidthDp > 0.dp) {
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
                            maxHeight = if (isCompact) 220.dp else 280.dp,
                            modifier = Modifier.width(searchBarWidthDp)
                        )
                    }
                }
            }

            if (trailingAccessory != null) {
                trailingAccessory()
            }
        }

        AnimatedVisibility(
            visible = shouldShowChipTray,
            enter = fadeIn(motionScheme.fastEffectsSpec()) + expandVertically(motionScheme.fastSpatialSpec()),
            exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.fastSpatialSpec())
        ) {
            SearchTagChipsFlowRow(
                chips = visibleChips,
                onRemoveChip = { chip -> onChipsChange(searchChips.filterNot { it == chip }) },
                onSavePreset = onSavePreset,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
