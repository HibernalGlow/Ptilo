package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.settingsScreen.components.LicenseBottomSheet
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.gavel
import tomato.shared.generated.resources.github
import tomato.shared.generated.resources.info
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer

/**
 * 独立关于界面（仿 Tomato `AboutScreen.kt` Expressive 风格 + i18n）：
 * - 顶部大号 `PtiloExpressiveLogo`（12 瓣波浪徽章 + 羽毛笔尖 + 星芒）
 * - 上游 `nsh07/Tomato` 与 `CeuiLiSA/Pixiv-Shaft` 跳转卡片
 * - 复用 Tomato 原版 `LicenseBottomSheet` 展示完整 GPLv3 协议
 */
@Composable
internal fun AboutPtiloDetailPane(
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null
) {
    val s = LocalPtiloStrings.current
    val uriHandler = LocalUriHandler.current
    var showLicense by remember { mutableStateOf(false) }

    DetailPaneScaffold(title = s.catAboutTitle, subtitle = s.aboutPaneSub, bottomPadding = bottomPadding, onBack = onBack) {
        item {
            Surface(
                shape = shapes.extraLargeIncreased,
                color = colorScheme.surfaceBright,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    PtiloDisableSelection {
                        PtiloExpressiveLogo(size = 76.dp)
                    }
                    PtiloSelectionContainer(modifier = Modifier.weight(1f)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Ptilo",
                                style = typography.headlineMediumEmphasized,
                                color = colorScheme.primary
                            )
                            Surface(shape = CircleShape, color = colorScheme.primaryContainer) {
                                Text(
                                    text = s.versionLabel,
                                    style = typography.labelMedium,
                                    color = colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = s.aboutTagline,
                                style = typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            SegmentedListItem(
                onClick = { uriHandler.openUri("https://github.com/nsh07/Tomato") },
                leadingContent = {
                    PtiloDisableSelection {
                        Icon(painterResource(Res.drawable.github), contentDescription = null)
                    }
                },
                content = { Text(s.upstreamTomatoTitle) },
                supportingContent = { Text(s.upstreamTomatoDesc) },
                trailingContent = {
                    PtiloDisableSelection {
                        Text(s.openRepoBtn, style = typography.labelMedium, color = colorScheme.primary)
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 4)
            )
        }
        item {
            SegmentedListItem(
                onClick = { uriHandler.openUri("https://github.com/CeuiLiSA/Pixiv-Shaft") },
                leadingContent = {
                    PtiloDisableSelection {
                        Icon(painterResource(Res.drawable.github), contentDescription = null)
                    }
                },
                content = { Text(s.upstreamShaftTitle) },
                supportingContent = { Text(s.upstreamShaftDesc) },
                trailingContent = {
                    PtiloDisableSelection {
                        Text(s.openRepoBtn, style = typography.labelMedium, color = colorScheme.primary)
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 4)
            )
        }
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = {
                    PtiloDisableSelection {
                        Icon(painterResource(Res.drawable.info), contentDescription = null)
                    }
                },
                content = { Text(s.cliIntegrationTitle) },
                supportingContent = {
                    PtiloSelectionContainer {
                        Text(s.cliIntegrationDesc)
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(2, 4)
            )
        }
        item {
            SegmentedListItem(
                onClick = { showLicense = true },
                leadingContent = {
                    PtiloDisableSelection {
                        Icon(painterResource(Res.drawable.gavel), contentDescription = null)
                    }
                },
                content = { Text(s.licenseTitle) },
                supportingContent = { Text(s.licenseDesc) },
                trailingContent = {
                    PtiloDisableSelection {
                        Text(s.viewLicenseBtn, style = typography.labelMedium, color = colorScheme.primary)
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(3, 4)
            )
        }
    }

    if (showLicense) {
        LicenseBottomSheet(setShowSheet = { showLicense = it })
    }
}
