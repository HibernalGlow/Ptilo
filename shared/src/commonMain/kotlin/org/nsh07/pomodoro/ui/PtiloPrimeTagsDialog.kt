package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.PrimeTagIndexItem
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.query_stats

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PtiloPrimeTagsDialog(
    allTags: List<PrimeTagIndexItem>,
    settings: PtiloSettings,
    onDismiss: () -> Unit,
    onSelectTag: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

    val filteredTags = remember(allTags, searchQuery) {
        if (searchQuery.isBlank()) allTags
        else {
            val q = searchQuery.trim().lowercase()
            allTags.filter {
                it.tag.name.lowercase().contains(q) ||
                    (it.tag.translated_name?.lowercase()?.contains(q) == true)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.88f),
            shape = shapes.extraLarge,
            color = colorScheme.surfaceContainer,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "热度标签目录",
                            style = typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = colorScheme.onSurface
                        )
                        Text(
                            text = "精选 ${allTags.size} 个离线策展主题标签",
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(onClick = onDismiss, shape = CircleShape) {
                        Text("关闭")
                    }
                }

                // Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("搜索标签或译名...") },
                    leadingIcon = {
                        Icon(painterResource(Res.drawable.query_stats), contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(painterResource(Res.drawable.clear), contentDescription = "清除", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape
                )

                // Grid of tags
                if (filteredTags.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("未找到匹配的标签", style = typography.bodyMedium, color = colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 145.dp),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        items(filteredTags, key = { it.tag.name }) { item ->
                            Surface(
                                onClick = {
                                    onSelectTag(item.displayName)
                                    onDismiss()
                                },
                                shape = shapes.medium,
                                color = colorScheme.surfaceContainerHigh,
                                tonalElevation = 1.dp
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().height(56.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        val urls = item.previewSquareUrls.take(3)
                                        for (i in 0 until 3) {
                                            val url = urls.getOrNull(i).orEmpty()
                                            Box(
                                                modifier = Modifier.weight(1f).fillMaxHeight()
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(colorScheme.surfaceContainerHighest)
                                            ) {
                                                if (url.isNotBlank()) {
                                                    PtiloAsyncImage(
                                                        url = url,
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        settings = settings,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Column {
                                        Text(
                                            text = item.displayName,
                                            style = typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!item.tag.translated_name.isNullOrBlank() && item.tag.translated_name != item.tag.name) {
                                            Text(
                                                text = item.tag.name,
                                                style = typography.labelSmall.copy(fontSize = 10.sp),
                                                color = colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
