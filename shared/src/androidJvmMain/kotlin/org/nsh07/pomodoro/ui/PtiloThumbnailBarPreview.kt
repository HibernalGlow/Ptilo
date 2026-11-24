package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.DetailThumbnailBarSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ThumbnailItemShape
import org.ptilo.core.domain.ThumbnailPageIndicatorPosition
import org.ptilo.core.domain.ThumbnailStripContainerStyle

@Preview(name = "Thumbnail Bar · default capsule right · light", widthDp = 400, heightDp = 100)
@Composable
private fun ThumbnailBarDefaultRightLightPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface(
            color = colorScheme.surface,
            modifier = Modifier.fillMaxSize().padding(12.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                PtiloThumbnailBarPreview(
                    config = DetailThumbnailBarSettings(
                        indicatorPosition = ThumbnailPageIndicatorPosition.RIGHT,
                        containerStyle = ThumbnailStripContainerStyle.CAPSULE,
                        itemShape = ThumbnailItemShape.EXPRESSIVE_MORPH,
                        thumbnailSizeDp = 40
                    )
                )
            }
        }
    }
}

@Preview(name = "Thumbnail Bar · default capsule right · dark", widthDp = 400, heightDp = 100)
@Composable
private fun ThumbnailBarDefaultRightDarkPreview() {
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        Surface(
            color = colorScheme.surface,
            modifier = Modifier.fillMaxSize().padding(12.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                PtiloThumbnailBarPreview(
                    config = DetailThumbnailBarSettings(
                        indicatorPosition = ThumbnailPageIndicatorPosition.RIGHT,
                        containerStyle = ThumbnailStripContainerStyle.CAPSULE,
                        itemShape = ThumbnailItemShape.EXPRESSIVE_MORPH,
                        thumbnailSizeDp = 40
                    )
                )
            }
        }
    }
}

@Preview(name = "Thumbnail Bar · left indicator · narrow 360dp", widthDp = 360, heightDp = 100)
@Composable
private fun ThumbnailBarLeftNarrowPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface(
            color = colorScheme.surface,
            modifier = Modifier.fillMaxSize().padding(8.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                PtiloThumbnailBarPreview(
                    config = DetailThumbnailBarSettings(
                        indicatorPosition = ThumbnailPageIndicatorPosition.LEFT,
                        containerStyle = ThumbnailStripContainerStyle.ROUNDED_CARD,
                        itemShape = ThumbnailItemShape.CIRCLE,
                        thumbnailSizeDp = 36,
                        maxVisibleThumbnails = 5
                    )
                )
            }
        }
    }
}

@Preview(name = "Thumbnail Bar · glass style · circle items", widthDp = 400, heightDp = 100)
@Composable
private fun ThumbnailBarGlassCirclePreview() {
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        Surface(
            color = colorScheme.surfaceContainerLowest,
            modifier = Modifier.fillMaxSize().padding(12.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                PtiloThumbnailBarPreview(
                    config = DetailThumbnailBarSettings(
                        indicatorPosition = ThumbnailPageIndicatorPosition.RIGHT,
                        containerStyle = ThumbnailStripContainerStyle.TRANSLUCENT_GLASS,
                        itemShape = ThumbnailItemShape.CIRCLE,
                        thumbnailSizeDp = 44,
                        maxVisibleThumbnails = 7
                    )
                )
            }
        }
    }
}

@Preview(name = "Thumbnail Bar · customize editor · 400x890 mobile baseline", widthDp = 400, heightDp = 890)
@Composable
private fun ThumbnailBarEditorMobileBaselinePreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface(
            color = colorScheme.surface,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                PtiloThumbnailBarSettingsEditor(
                    settings = PtiloSettings(),
                    onUpdateSettings = {}
                )
            }
        }
    }
}
