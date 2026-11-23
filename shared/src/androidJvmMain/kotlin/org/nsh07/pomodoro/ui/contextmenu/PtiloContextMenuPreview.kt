package org.nsh07.pomodoro.ui.contextmenu

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.PtiloTomatoTheme

@Preview(name = "CMP Context Menu - Light 400dp", widthDp = 400, heightDp = 890)
@Composable
private fun PtiloContextMenuPreviewLight() {
    PtiloTomatoTheme(darkTheme = false, seedColor = Color.White, blackTheme = false) {
        Surface(color = colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            PtiloContextMenuShowcasePage()
        }
    }
}

@Preview(name = "CMP Context Menu - Dark 360dp", widthDp = 360, heightDp = 780)
@Composable
private fun PtiloContextMenuPreviewDarkNarrow() {
    PtiloTomatoTheme(darkTheme = true, seedColor = Color.White, blackTheme = false) {
        Surface(color = colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            PtiloContextMenuShowcasePage()
        }
    }
}
