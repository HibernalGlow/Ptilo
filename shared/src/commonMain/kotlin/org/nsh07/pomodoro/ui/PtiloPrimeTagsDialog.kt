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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.PrimeTagIndexItem
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.search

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

    PtiloExpressiveDialog(onDismissRequest = onDismiss) { entrance ->
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 760.dp)
                .fillMaxHeight(0.86f)
                .then(entrance),
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "热度标签目录",
                            style = typography.titleLargeEmphasized,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "精选 ${allTags.size} 个离线策展主题标签",
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilledTonalIconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                    }
                }

                // M3E 填充型胶囊搜索框
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            painterResource(Res.drawable.search),
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        TextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("搜索标签或译名...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                Icon(painterResource(Res.drawable.clear), contentDescription = "清除", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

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
                                    onSelectTag(item.tag.name)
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
