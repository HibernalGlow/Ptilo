package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.ptilo.core.application.SettingsUseCases
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SettingsRepository

@Composable
internal fun PtiloSettingsPage(
    settings: PtiloSettings,
    diagnostics: DiagnosticReportDto?,
    diagLoading: Boolean,
    appTheme: String,
    seedColor: Color,
    blackTheme: Boolean,
    appLanguage: String,
    windowTier: PtiloWindowTier,
    bottomPadding: Dp,
    onBack: (() -> Unit)?,
    onThemeChange: (String) -> Unit,
    onSeedColorChange: (Color) -> Unit,
    onBlackThemeChange: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenDockCustomize: () -> Unit,
    onOpenCardCustomize: () -> Unit,
    settingsUseCases: SettingsUseCases,
    settingsRepository: SettingsRepository,
    scope: CoroutineScope,
    strings: PtiloStrings,
    onDiagLoadingChange: (Boolean) -> Unit,
    onDiagnosticsChange: (DiagnosticReportDto?) -> Unit,
    onShowMessage: (String) -> Unit,
    onSyncPersistedAppearance: (PtiloSettings) -> Unit,
) {
    PtiloSettingsScreen(
        settings = settings,
        diagnostics = diagnostics,
        diagLoading = diagLoading,
        appTheme = appTheme,
        seedColor = seedColor,
        blackTheme = blackTheme,
        appLanguage = appLanguage,
        windowTier = windowTier,
        bottomPadding = bottomPadding,
        onBack = onBack,
        onThemeChange = onThemeChange,
        onSeedColorChange = onSeedColorChange,
        onBlackThemeChange = onBlackThemeChange,
        onLanguageChange = onLanguageChange,
        onUpdateSettings = { updated ->
            onUpdateSettings(updated)
            settingsRepository.save(updated)
            onSyncPersistedAppearance(updated)
            onShowMessage(strings.settingsSaved)
        },
        onOpenDockCustomize = onOpenDockCustomize,
        onOpenCardCustomize = onOpenCardCustomize,
        onRunDiagnostics = {
            onDiagLoadingChange(true)
            scope.launch {
                onDiagnosticsChange(settingsUseCases.runDiagnostics().data)
                onDiagLoadingChange(false)
            }
        },
        onExportJson = { settingsUseCases.exportJson(includeAccount = settings.syncIncludeAccount).data?.get("json").orEmpty() },
        onImportJson = { raw ->
            val res = settingsUseCases.importJson(raw)
            if (res.ok) {
                val reloaded = settingsRepository.load()
                onUpdateSettings(reloaded)
                onSyncPersistedAppearance(reloaded)
                onShowMessage(strings.restoreFileSuccess)
            }
            res.ok
        }
    )
}
