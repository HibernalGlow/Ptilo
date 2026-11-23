package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme

@Preview(name = "Search tag input · light 412dp", widthDp = 412, heightDp = 460)
@Composable
private fun SearchTagInputLightPreview() {
    SearchTagInputPreview(dark = false)
}

@Preview(name = "Search tag input · dark 360dp (narrow baseline)", widthDp = 360, heightDp = 460)
@Composable
private fun SearchTagInputDarkPreview() {
    SearchTagInputPreview(dark = true)
}

@Composable
private fun SearchTagInputPreview(dark: Boolean) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface {
            Column(Modifier.padding(16.dp)) {
                Text("单行搜索条（24dp Pill 药丸胶囊）")
                Spacer(Modifier.height(6.dp))
                SearchBarSample(initialQuery = "风景", searchType = PtiloSearchType.SMART)

                Spacer(Modifier.height(16.dp))
                Text("多行搜索条（自适应 18dp 圆角卡片，底部对齐操作）")
                Spacer(Modifier.height(6.dp))
                SearchBarSample(
                    initialQuery = "初音ミク 镜音リン 巡音ルカ VOCALOID KAITO",
                    searchType = PtiloSearchType.KEYWORD
                )

                Spacer(Modifier.height(16.dp))
                Text("数字 ID 智能直达建议胶囊")
                Spacer(Modifier.height(6.dp))
                PtiloSearchSmartSuggestionsBar(
                    suggestions = resolveSmartSuggestions("12345678", null),
                    onSelectSuggestion = {},
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun SearchBarSample(initialQuery: String, searchType: PtiloSearchType) {
    var query by remember { mutableStateOf(initialQuery) }
    var draft by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(searchType) }
    val chips = remember(query) { chipsFromSearchQuery(query) }
    val scope = rememberCoroutineScope()
    val autocompleteState = remember(scope) {
        PtiloSearchAutocompleteState(null, 300L, scope)
    }

    PtiloSearchBar(
        query = query,
        searchDraft = draft,
        searchChips = chips,
        searchType = type,
        mode = 0,
        isCompact = true,
        isLoading = false,
        autocompleteState = autocompleteState,
        onSearchTypeChange = { type = it },
        onDraftChange = { draft = it },
        onChipsChange = { next -> query = next.joinToString(" ") },
        onClear = { draft = ""; query = "" },
        onSavePreset = null,
        onSearch = { _, _ -> },
        modifier = Modifier.fillMaxWidth()
    )
}
