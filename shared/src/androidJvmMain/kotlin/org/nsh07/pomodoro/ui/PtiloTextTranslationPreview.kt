package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme

@Preview(name = "Translate toggle · states light", widthDp = 360, heightDp = 300)
@Composable
private fun TranslateToggleStatesLightPreview() = TranslateToggleStatesPreview(dark = false)

@Preview(name = "Translate toggle · states dark", widthDp = 360, heightDp = 300)
@Composable
private fun TranslateToggleStatesDarkPreview() = TranslateToggleStatesPreview(dark = true)

@Preview(name = "Translate toggle · long text", widthDp = 320, heightDp = 180, fontScale = 1.3f)
@Composable
private fun TranslateToggleLongTextPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PtiloTranslateToggleButton(
                        state = TranslationDisplayState.Translated,
                        onToggle = {},
                        onRetry = {},
                    )
                    Text(
                        text = "这是一个非常非常长的译标题，用来验证截断与换行",
                        style = typography.titleMediumEmphasized,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun TranslateToggleStatesPreview(dark: Boolean) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TranslationDisplayState.entries.forEach { state ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PtiloTranslateToggleButton(state = state, onToggle = {}, onRetry = {})
                        Text(
                            text = when (state) {
                                TranslationDisplayState.Hidden -> "点按翻译 · 原文"
                                TranslationDisplayState.Translating -> "翻译中"
                                TranslationDisplayState.Translated -> "译文 · 再按显示原文"
                                TranslationDisplayState.Failed -> "失败 · 点按重试"
                            },
                            style = typography.bodyMedium,
                            color = colorScheme.onSurface,
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text("译标题", style = typography.titleSmallEmphasized, color = colorScheme.onSurface)
                Text("译作者", style = typography.labelMedium, color = colorScheme.primary)
                Text("#译标签", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                Text("译评论内容", style = typography.bodyMedium, color = colorScheme.onSurface)
            }
        }
    }
}
