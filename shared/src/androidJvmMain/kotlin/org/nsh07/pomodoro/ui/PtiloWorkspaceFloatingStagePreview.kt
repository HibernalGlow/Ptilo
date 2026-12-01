package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.nsh07.pomodoro.ui.workspace.LocalToggleWorkspaceFloating
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceWindowMode
import org.nsh07.pomodoro.ui.workspace.PtiloWorkspaceContextBottomBar
import org.nsh07.pomodoro.ui.workspace.PtiloWorkspaceFloatingStage
import org.nsh07.pomodoro.ui.workspace.SpecialPanelKind
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.nsh07.pomodoro.ui.workspace.WorkspaceWindowMode
import org.ptilo.core.domain.FloatingStageStyle
import org.ptilo.core.domain.NavigationSettings
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.query_stats

@Preview(name = "Floating Stage · 360dp Compact · Floating", widthDp = 360, heightDp = 640)
@Composable
private fun WorkspaceFloatingStageCompactLightPreview() {
    WorkspaceFloatingStagePreviewHarness(dark = false, isPhone = true, style = FloatingStageStyle.FLOATING)
}

@Preview(name = "Floating Stage · 360dp Compact · Fused Dark", widthDp = 360, heightDp = 640)
@Composable
private fun WorkspaceFloatingStageCompactDarkPreview() {
    WorkspaceFloatingStagePreviewHarness(dark = true, isPhone = true, style = FloatingStageStyle.FUSED)
}

@Preview(name = "Floating Stage · 840dp Tablet · Left Floating", widthDp = 840, heightDp = 620)
@Composable
private fun WorkspaceFloatingStageTabletLightPreview() {
    WorkspaceFloatingStagePreviewHarness(dark = false, isPhone = false, style = FloatingStageStyle.FLOATING)
}

@Preview(name = "Floating Stage · 840dp Tablet · Left Fused Dark", widthDp = 840, heightDp = 620)
@Composable
private fun WorkspaceFloatingStageTabletFusedDarkPreview() {
    WorkspaceFloatingStagePreviewHarness(dark = true, isPhone = false, style = FloatingStageStyle.FUSED)
}

@Preview(name = "Context Bottom Bar · Search & Local Ranking", widthDp = 360, heightDp = 260)
@Composable
private fun WorkspaceContextBottomBarPreview() {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        TomatoTheme(darkTheme = false, dynamicColor = false) {
            Surface(color = colorScheme.background, modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("全屏气泡底栏（含气泡切换槽）", style = typography.labelMedium)
                    PtiloWorkspaceContextBottomBar(
                        onMinimize = {},
                        onClose = {},
                        onToggleFloating = {},
                        windowMode = WorkspaceWindowMode.FULLSCREEN,
                        trailingBubbleSlot = {
                            Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                                Text(
                                    "3",
                                    style = typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    ) {
                        @OptIn(ExperimentalMaterial3ExpressiveApi::class)
                        FilledTonalIconButton(
                            onClick = {},
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回看板")
                        }
                    }

                    Text("主页面底栏（主动转为悬浮气泡）", style = typography.labelMedium)
                    PtiloWorkspaceContextBottomBar(
                        onPopOutToBubble = {},
                        windowMode = WorkspaceWindowMode.COLLAPSED
                    ) {
                        @OptIn(ExperimentalMaterial3ExpressiveApi::class)
                        FilledTonalIconButton(
                            onClick = {},
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(painterResource(Res.drawable.query_stats), contentDescription = "查看结果")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceFloatingStagePreviewHarness(
    dark: Boolean,
    isPhone: Boolean,
    style: FloatingStageStyle = FloatingStageStyle.FLOATING
) {
    val manager = remember {
        WorkspaceManager().apply {
            openArtist(101L, "Mika Pikazo")
            openSpecialPanel(SpecialPanelKind.SEARCH)
            openSpecialPanel(SpecialPanelKind.LOCAL_RANKING)
            setWindowMode(WorkspaceWindowMode.FLOATING)
        }
    }
    val previewSettings = remember(style) {
        PtiloSettings(navigation = NavigationSettings(floatingStageStyle = style))
    }
    CompositionLocalProvider(
        LocalInspectionMode provides true,
        LocalWorkspaceWindowMode provides manager.windowMode,
        LocalToggleWorkspaceFloating provides { manager.toggleFloatingMode() }
    ) {
        TomatoTheme(darkTheme = dark, dynamicColor = false) {
            PtiloWorkspaceFloatingStage(
                manager = manager,
                settings = previewSettings,
                isPhone = isPhone
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = manager.activeWorkspace?.artistName ?: "悬浮窗",
                            style = typography.titleLarge
                        )
                        Text(
                            text = "顶部工具条与当前悬浮气泡内容共存，点击上方头像即可原位切换不同气泡。",
                            style = typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                    PtiloWorkspaceContextBottomBar(
                        onMinimize = { manager.collapseToFeed() },
                        onClose = {},
                        onToggleFloating = { manager.toggleFloatingMode() },
                        windowMode = manager.windowMode,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }
}
