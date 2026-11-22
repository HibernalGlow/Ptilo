package org.nsh07.pomodoro.ui.settingsScreen.readerBindings

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.PtiloSettings

@Preview(showBackground = true, widthDp = 420, heightDp = 900)
@Composable
private fun ReaderBindingsEditorContentPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        ReaderBindingsEditorContent(
            settings = PtiloSettings(),
            onSave = { _, _ -> },
            onCancel = {},
        )
    }
}
