package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.FeedPresentationSettings
import org.ptilo.core.domain.PtiloSettings

@Preview(name = "Feed switch · compact large text", widthDp = 320, heightDp = 112, fontScale = 1.3f)
@Composable
private fun FeedLayoutSwitchCompactPreview() = FeedLayoutFilterPreview(dark = false)

@Preview(name = "Feed switch · split pane dark", widthDp = 540, heightDp = 112)
@Composable
private fun FeedLayoutSwitchWidePreview() = FeedLayoutFilterPreview(dark = true)

@Composable
private fun FeedLayoutFilterPreview(dark: Boolean) {
    var settings by remember(dark) {
        mutableStateOf(
            PtiloSettings(
                feedPresentation = FeedPresentationSettings(
                    followingFeedLayout = if (dark) FeedLayoutMode.SOCIAL else FeedLayoutMode.MASONRY
                )
            )
        )
    }
    var filter by remember { mutableStateOf("全部") }
    CompositionLocalProvider(
        LocalPtiloUpdateFeedLayout provides { destination, target -> settings = destination.update(settings, target) },
        LocalPtiloUpdateSettings provides { settings = it }
    ) {
        TomatoTheme(darkTheme = dark, dynamicColor = false) {
            Surface {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    PtiloFeedLayoutFilterBar(FeedLayoutDestination.FOLLOWING, settings) {
                        listOf("全部", "公开关注", "悄悄关注").forEach { label ->
                            FilterChip(
                                selected = filter == label,
                                onClick = { filter = label },
                                label = { Text(label, maxLines = 1, softWrap = false) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }
        }
    }
}
