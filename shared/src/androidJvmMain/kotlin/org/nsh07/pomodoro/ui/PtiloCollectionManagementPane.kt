package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings

internal val LocalOpenManagedBookmark = staticCompositionLocalOf<((IllustSummaryDto) -> Unit)?> { null }

@Composable
internal fun PtiloCollectionManagementPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)?,
    onUpdateSettings: ((PtiloSettings) -> Unit)? = null
) {
    var showMutes by rememberSaveable { mutableStateOf(false) }
    val header: @Composable () -> Unit = {
        ExplorerNavigation(listOf("收藏", "屏蔽"), if (showMutes) 1 else 0) { showMutes = it == 1 }
    }
    if (showMutes) {
        MuteSettingsDetailPane(settings, bottomPadding, onBack, header, onUpdateSettings = onUpdateSettings)
    } else {
        PtiloOfficialFavoritesPane(bottomPadding, onBack, header)
    }
}
