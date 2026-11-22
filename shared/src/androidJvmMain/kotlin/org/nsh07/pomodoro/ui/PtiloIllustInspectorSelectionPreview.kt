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

package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto

/**
 * Deterministic offline Compose Previews for Ptilo Artwork Inspector selection components,
 * verifying that titles, author names, IDs, tags, metrics, and captions are selectable
 * while action buttons remain protected with [PtiloDisableSelection].
 */
@Preview(name = "Inspector Selection · Light", widthDp = 412, heightDp = 640)
@Composable
private fun InspectorSelectionLightPreview() {
    InspectorSelectionPreview(dark = false)
}

@Preview(name = "Inspector Selection · Dark", widthDp = 412, heightDp = 640)
@Composable
private fun InspectorSelectionDarkPreview() {
    InspectorSelectionPreview(dark = true)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InspectorSelectionPreview(dark: Boolean) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface(color = colorScheme.background, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Card 1: Artwork Hero Card with SelectionContainer
                Surface(
                    shape = shapes.extraLarge,
                    color = colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PtiloSelectionContainer {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "夜空を彩る星たちのパレード / Star Parade",
                                style = typography.titleLargeEmphasized,
                                color = colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Surface(
                                shape = shapes.large,
                                color = colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "星野 茜 (Akane Hoshino)",
                                            style = typography.titleSmallEmphasized,
                                            color = colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "画师 #10482914 · 查看画师主页",
                                            style = typography.labelSmall,
                                            color = colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DetailMetricPill(
                                    text = "收藏 124,580",
                                    containerColor = colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    contentColor = colorScheme.onPrimaryContainer
                                )
                                DetailMetricPill(
                                    text = "4P",
                                    containerColor = colorScheme.secondaryContainer,
                                    contentColor = colorScheme.onSecondaryContainer
                                )
                                DetailMetricPill(
                                    text = "3840×2160",
                                    containerColor = colorScheme.surfaceContainerHigh,
                                    contentColor = colorScheme.onSurfaceVariant
                                )
                                DetailMetricPill(
                                    text = "#115829304",
                                    containerColor = colorScheme.surfaceContainerHigh,
                                    contentColor = colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Interactive action row wrapped in PtiloDisableSelection
                PtiloDisableSelection {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {},
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("下载原图 (4P)")
                        }
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.secondaryContainer,
                            modifier = Modifier.padding(2.dp)
                        ) {
                            Text(
                                "已收藏",
                                style = typography.labelMedium,
                                color = colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                // Card 2: Tags & Caption Section with PtiloSelectionContainer
                OutlinedCard(
                    shape = shapes.large,
                    colors = CardDefaults.outlinedCardColors(
                        containerColor = colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    PtiloSelectionContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DetailSectionHeader(
                                title = "作品标签",
                                badgeText = "3",
                                accentColor = colorScheme.primary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DetailExpressiveTagChip(tag = "オリジナル", onClick = {})
                                DetailExpressiveTagChip(tag = "星空", onClick = {})
                                DetailExpressiveTagChip(tag = "女の子", onClick = {})
                            }
                            Text(
                                text = "夜空に広がる無数の光と、見上げる少女の静かな時間。\n使用CLIP STUDIO PAINT绘制，4K壁纸尺寸可在FANBOX下载。",
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
