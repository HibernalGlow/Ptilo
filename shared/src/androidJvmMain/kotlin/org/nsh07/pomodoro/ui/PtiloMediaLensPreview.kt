package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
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
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLens
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLensSelector
import org.nsh07.pomodoro.ui.theme.TomatoTheme

@Preview(name = "Media filter · narrow pane / large text", widthDp = 184, heightDp = 72, fontScale = 1.5f)
@Composable
private fun MediaLensNarrowPreview() = MediaLensPreview(dark = false, initial = PtiloMediaLens.ALL)

@Preview(name = "Media filter · expanded / dark", widthDp = 360, heightDp = 72)
@Composable
private fun MediaLensWidePreview() = MediaLensPreview(dark = true, initial = PtiloMediaLens.NOVELS)

@Composable
private fun MediaLensPreview(dark: Boolean, initial: PtiloMediaLens) {
    var selected by remember(initial) { mutableStateOf(initial) }
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface {
            Box(Modifier.fillMaxWidth().padding(8.dp)) {
                PtiloMediaLensSelector(
                    selected = selected,
                    onSelect = { selected = it },
                    counts = mapOf(PtiloMediaLens.ALL to 42, PtiloMediaLens.PICTURES to 35, PtiloMediaLens.NOVELS to 7)
                )
            }
        }
    }
}
