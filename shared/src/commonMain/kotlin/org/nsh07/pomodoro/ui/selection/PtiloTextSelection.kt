/*
 * Copyright (c) 2026 Ptilo Authors
 *
 * This file is part of Ptilo.
 *
 * Ptilo is free software: you can redistribute it and/or modify it under the terms of the GNU
 * General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * Ptilo is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even
 * the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General
 * Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along with Ptilo.
 * If not, see <https://www.gnu.org/licenses/>.
 */

package org.nsh07.pomodoro.ui.selection

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme

/**
 * Remembers and returns [TextSelectionColors] tailored to Ptilo's Material 3 Expressive theme.
 *
 * - Handle color: [MaterialTheme.colorScheme.primary]
 * - Selection background: [MaterialTheme.colorScheme.primary] with 40% alpha (0.4f)
 */
@Composable
public fun rememberPtiloTextSelectionColors(): TextSelectionColors {
    val primary = MaterialTheme.colorScheme.primary
    return remember(primary) {
        TextSelectionColors(
            handleColor = primary,
            backgroundColor = primary.copy(alpha = 0.4f)
        )
    }
}

/**
 * Top-level text selection container for Ptilo.
 *
 * Wraps Compose Foundation's [SelectionContainer] and configures [LocalTextSelectionColors]
 * using Ptilo's Material 3 Expressive theme tokens ([MaterialTheme.colorScheme.primary]
 * for selection handles and primary with 0.4 alpha for selection background).
 *
 * All text composables within [content] become selectable and copyable by default.
 *
 * > [!IMPORTANT]
 * > Never wrap an entire [androidx.compose.foundation.lazy.LazyColumn] or
 * > [androidx.compose.foundation.lazy.grid.LazyVerticalGrid] in a single selection container.
 * > Doing so causes gesture conflicts, virtualized measurement issues, and memory leaks.
 * > Instead, wrap individual cards, metadata sections, or information panels.
 *
 * Interactive child widgets (buttons, icon toggles, navigation chips) should be wrapped
 * in [PtiloDisableSelection] so click/tap gestures are not intercepted by text selection gestures.
 *
 * @param modifier The modifier to be applied to the selection container.
 * @param content The composable content containing selectable text.
 */
@Composable
public fun PtiloSelectionContainer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val selectionColors = rememberPtiloTextSelectionColors()
    CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
        SelectionContainer(
            modifier = modifier,
            content = content
        )
    }
}

/**
 * Disables text selection for interactive child composables inside a [PtiloSelectionContainer].
 *
 * Wraps Compose Foundation's [DisableSelection]. Use this wrapper around buttons, icon toggles,
 * counters, tags, chips, or any touchable controls embedded within selectable text areas so that
 * user taps/clicks are not swallowed by text selection gestures.
 *
 * @param content The composable content to exclude from text selection.
 */
@Composable
public fun PtiloDisableSelection(
    content: @Composable () -> Unit
) {
    DisableSelection(content = content)
}

/**
 * Convenience wrapper for grouping multiple Text elements vertically in an information
 * card or container with selectable text enabled.
 *
 * Wraps a [Column] inside a [PtiloSelectionContainer], automatically applying
 * Material 3 Expressive theme selection colors.
 *
 * @param modifier The modifier to be applied to the outer selection container.
 * @param verticalArrangement The vertical arrangement of children within the group.
 * @param horizontalAlignment The horizontal alignment of children within the group.
 * @param content The composables (e.g. [Text]) inside this vertical group.
 */
@Composable
public fun PtiloSelectableTextGroup(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit
) {
    PtiloSelectionContainer(modifier = modifier) {
        Column(
            verticalArrangement = verticalArrangement,
            horizontalAlignment = horizontalAlignment,
            content = content
        )
    }
}

/**
 * Convenience wrapper for grouping multiple Text elements horizontally in an information
 * card or container with selectable text enabled.
 *
 * Wraps a [Row] inside a [PtiloSelectionContainer], automatically applying
 * Material 3 Expressive theme selection colors.
 *
 * @param modifier The modifier to be applied to the outer selection container.
 * @param horizontalArrangement The horizontal arrangement of children within the group.
 * @param verticalAlignment The vertical alignment of children within the group.
 * @param content The composables inside this horizontal group.
 */
@Composable
public fun PtiloSelectableTextRowGroup(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    content: @Composable RowScope.() -> Unit
) {
    PtiloSelectionContainer(modifier = modifier) {
        Row(
            horizontalArrangement = horizontalArrangement,
            verticalAlignment = verticalAlignment,
            content = content
        )
    }
}

// -----------------------------------------------------------------------------
// Offline Previews (Material 3 Expressive / TomatoTheme)
// -----------------------------------------------------------------------------

@Preview(name = "Ptilo Text Selection · Light", widthDp = 380, heightDp = 480)
@Composable
private fun PtiloTextSelectionLightPreview() {
    PtiloTextSelectionPreview(dark = false)
}

@Preview(name = "Ptilo Text Selection · Dark", widthDp = 380, heightDp = 480)
@Composable
private fun PtiloTextSelectionDarkPreview() {
    PtiloTextSelectionPreview(dark = true)
}

@Composable
private fun PtiloTextSelectionPreview(dark: Boolean) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Card 1: Artwork Metadata with PtiloSelectableTextGroup and PtiloDisableSelection
                OutlinedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.outlinedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PtiloSelectableTextGroup(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "星空下的少女 (Artwork #12345678)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "画师: 星野光 (ID: 98765432)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "这是一段长篇说明文字，用于测试在 Ptilo 界面中全局选择与高亮复制功能的效果。可自由划选复制。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Interactive controls wrapped in PtiloDisableSelection
                        PtiloDisableSelection {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(onClick = {}) {
                                    Text("下载原图")
                                }
                                FilledTonalButton(onClick = {}) {
                                    Text("收藏")
                                }
                            }
                        }
                    }
                }

                // Card 2: Settings / Diagnostic Info with PtiloSelectionContainer
                OutlinedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.outlinedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PtiloSelectionContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "诊断信息 / Diagnostic Info",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "API 端点: https://app-api.pixiv.net/v1/illust/detail",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "缓存路径: /data/user/0/org.ptilo/cache/images",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "版本: 2.0.1 (Build 40)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
            }
        }
    }
}
