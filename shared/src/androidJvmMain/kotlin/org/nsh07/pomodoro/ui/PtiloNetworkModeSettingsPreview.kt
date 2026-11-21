package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.network.PixivNetworkMode
import org.ptilo.core.domain.network.PixivNetworkTarget

@Preview(name = "Network modes · light", widthDp = 412, heightDp = 640)
@Composable
private fun NetworkModesLightPreview() {
    NetworkModesPreview(dark = false)
}

@Preview(name = "Network modes · dark", widthDp = 412, heightDp = 640)
@Composable
private fun NetworkModesDarkPreview() {
    NetworkModesPreview(dark = true)
}

@Composable
private fun NetworkModesPreview(dark: Boolean) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface {
            Box(Modifier.padding(16.dp)) {
                PtiloNetworkModeSettings(settings = PtiloSettings(), onUpdate = {})
            }
        }
    }
}

@Preview(name = "Image connection picker · unavailable modes", widthDp = 360, heightDp = 640, fontScale = 1.3f)
@Composable
private fun ImageTransportPickerPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            PixivTransportPickerContent(
                target = PixivNetworkTarget.IMAGE,
                selected = PixivNetworkMode.AUTO,
                directConnect = true,
                enhancedAvailable = false,
                onSelect = {}
            )
        }
    }
}
