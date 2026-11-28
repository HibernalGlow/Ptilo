package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.PANE_MAX_WIDTH
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back

internal val LocalOpenManagedBookmark = staticCompositionLocalOf<((IllustSummaryDto) -> Unit)?> { null }

private enum class CollectionManageSection(val label: String) {
    FAVORITES("收藏管理"),
    MUTE("屏蔽规则")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloCollectionManagementPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)?,
    onUpdateSettings: ((PtiloSettings) -> Unit)? = null
) {
    var section by rememberSaveable { mutableStateOf(CollectionManageSection.FAVORITES) }
    val mutedTags by PtiloMuteStore.mutedTags.collectAsState()
    val mutedUsers by PtiloMuteStore.mutedUsers.collectAsState()
    val mutedWorks by PtiloMuteStore.mutedWorks.collectAsState()
    val muteEnabled = settings.browsing.muteFilter.enabled

    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = LocalPtiloStrings.current.catMuteTitle,
                            fontFamily = LocalAppFonts.current.topBarTitle
                        )
                    },
                    navigationIcon = {
                        if (onBack != null) {
                            PtiloDisableSelection {
                                FilledTonalIconButton(
                                    onClick = onBack,
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier.padding(start = 8.dp)
                                ) {
                                    Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回")
                                }
                            }
                        }
                    },
                    colors = detailPaneTopBarColors
                )
            },
            containerColor = detailPaneTopBarColors.containerColor,
            modifier = Modifier.widthIn(max = PANE_MAX_WIDTH).fillMaxSize()
        ) { innerPadding ->
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .padding(horizontal = 16.dp)
            ) {
                // 与其他精修子页完全一致的顶部状态摘要舞台
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (muteEnabled) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest
                        ) {
                            Text(
                                text = if (muteEnabled) "屏蔽过滤已开" else "屏蔽过滤已关",
                                style = typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (muteEnabled) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                            Text(
                                text = "标签 ${mutedTags.size} · 画师 ${mutedUsers.size} · 作品 ${mutedWorks.size}",
                                style = typography.labelSmall,
                                color = colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // 统一的胶囊切换条
                PtiloDisableSelection {
                    PtiloConnectedTabGroup(
                        items = CollectionManageSection.entries,
                        selectedItem = section,
                        label = { it.label },
                        onSelect = { section = it },
                        fillWidth = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (section == CollectionManageSection.MUTE) {
                        MuteSettingsDetailPane(
                            settings = settings,
                            bottomPadding = bottomPadding,
                            onBack = null,
                            embedded = true,
                            onUpdateSettings = onUpdateSettings
                        )
                    } else {
                        PtiloOfficialFavoritesPane(
                            bottomPadding = bottomPadding,
                            onBack = null,
                            header = {},
                            embedded = true
                        )
                    }
                }
            }
        }
    }
}
