package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme

@Preview(name = "Search tag input · light", widthDp = 412, heightDp = 260)
@Composable
private fun SearchTagInputLightPreview() {
    SearchTagInputPreview(dark = false)
}

@Preview(name = "Search tag input · dark", widthDp = 412, heightDp = 260)
@Composable
private fun SearchTagInputDarkPreview() {
    SearchTagInputPreview(dark = true)
}

@Composable
private fun SearchTagInputPreview(dark: Boolean) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface {
            Column(Modifier.padding(16.dp)) {
                SearchTagInputSample("")
                Spacer(Modifier.height(12.dp))
                SearchTagInputSample("风景")
                Spacer(Modifier.height(12.dp))
                SearchTagInputSample("初音ミク 镜音リン 巡音ルカ VOCALOID")
            }
        }
    }
}

@Composable
private fun SearchTagInputSample(initialQuery: String) {
    var query by remember { mutableStateOf(initialQuery) }
    var draft by remember { mutableStateOf("") }
    val chips = chipsFromSearchQuery(query)
    SearchTagInputField(
        chips = chips,
        draft = draft,
        onDraftChange = { draft = it },
        onChipsChange = { next -> query = next.joinToString(" ") },
        placeholder = "搜索标签、作品名或角色…",
        modifier = Modifier.padding(12.dp),
    )
}
