package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.*
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.query_stats

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FollowingUserPreviewCard(
    user: PtiloFollowedUser,
    settings: PtiloSettings,
    isPhone: Boolean,
    onSelectUser: () -> Unit,
    onTogglePrivate: () -> Unit,
    onRequestUnfollow: () -> Unit,
    onRefollow: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colorScheme.surfaceContainerHighest,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onSelectUser)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 对齐 Shaft UserFeedFragment：顶部 3 张 1:1 作品预览图（不足 3 张用柔和占位面填充）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (slotIndex in 0 until 3) {
                    val thumb = user.previewThumbs.getOrNull(slotIndex)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                    ) {
                        if (thumb != null && thumb.imageUrl.isNotBlank()) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                PtiloAsyncImage(
                                    url = thumb.imageUrl,
                                    settings = settings,
                                    contentDescription = thumb.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (thumb.isNovel) {
                                    Surface(
                                        shape = CircleShape,
                                        color = colorScheme.scrim.copy(alpha = 0.62f),
                                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                                    ) {
                                        Text(
                                            text = "小说",
                                            style = typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize().background(colorScheme.surfaceContainerLow),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (slotIndex == 0 && user.previewThumbs.isEmpty()) "暂无预览" else "",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.surfaceVariant,
                        modifier = Modifier.size(44.dp)
                    ) {
                        if (user.avatarUrl.isNotBlank()) {
                            PtiloAsyncImage(
                                url = user.avatarUrl,
                                settings = settings,
                                contentDescription = user.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = user.name,
                                style = typography.titleSmallEmphasized,
                                color = colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                shape = CircleShape,
                                color = if (user.isPrivate) colorScheme.tertiaryContainer else colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = if (user.isPrivate) "私密" else "公开",
                                    style = typography.labelSmall,
                                    color = if (user.isPrivate) colorScheme.onTertiaryContainer else colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "@${user.account.ifBlank { "id_${user.id}" }} · UID #${user.id}",
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onTogglePrivate,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = if (isPhone) 10.dp else 12.dp, vertical = 6.dp)
                    ) {
                        Text(if (user.isPrivate) "转公开" else "转私密", style = typography.labelMedium)
                    }

                    if (user.isFollowed) {
                        OutlinedButton(
                            onClick = onRequestUnfollow,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = if (isPhone) 10.dp else 12.dp, vertical = 6.dp)
                        ) {
                            Text("取关", style = typography.labelMedium)
                        }
                    } else {
                        Button(
                            onClick = onRefollow,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = if (isPhone) 10.dp else 12.dp, vertical = 6.dp)
                        ) {
                            Text("关注", style = typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FollowingFilterRow(selectedTab: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        listOf("全部", "公开关注", "私密关注").forEachIndexed { idx, label ->
            SegmentedButton(
                selected = selectedTab == idx,
                onClick = { onSelect(idx) },
                shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            )
        }
    }
}

@Composable
internal fun FollowingSearchCapsule(searchQuery: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Surface(shape = CircleShape, color = colorScheme.surfaceContainerHighest, modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(painterResource(Res.drawable.query_stats), contentDescription = null, tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            TextField(
                value = searchQuery,
                onValueChange = onQueryChange,
                placeholder = { Text("搜索昵称、账号或 ID...", style = typography.bodyMedium) },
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
                IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(24.dp)) {
                    Icon(painterResource(Res.drawable.clear), contentDescription = "清除搜索", modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FollowingPaginationBar(
    currentPage: Int,
    totalPagesEstimate: Int?,
    hasNextPage: Boolean,
    isLoading: Boolean,
    isPhone: Boolean,
    pageJumpInput: String,
    onPageJumpInputChange: (String) -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onFirstPage: () -> Unit,
    onJumpSubmit: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (currentPage > 2 && !isPhone) {
                    TextButton(
                        onClick = onFirstPage,
                        enabled = !isLoading,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("首页", style = typography.labelMedium)
                    }
                }
                FilledTonalButton(
                    onClick = onPrevPage,
                    enabled = !isLoading && currentPage > 1,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = if (isPhone) 10.dp else 14.dp, vertical = 6.dp)
                ) {
                    Icon(painterResource(Res.drawable.arrow_back), contentDescription = null, modifier = Modifier.size(16.dp))
                    if (!isPhone) {
                        Spacer(Modifier.width(4.dp))
                        Text("上一页", style = typography.labelMedium)
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (totalPagesEstimate != null) "第 $currentPage / $totalPagesEstimate 页" else "第 $currentPage 页",
                    style = typography.labelLargeEmphasized,
                    color = colorScheme.onSurface
                )

                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier.width(52.dp).height(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
                        BasicTextField(
                            value = pageJumpInput,
                            onValueChange = onPageJumpInputChange,
                            singleLine = true,
                            textStyle = typography.labelLarge.copy(color = colorScheme.onSurface, textAlign = TextAlign.Center),
                            cursorBrush = SolidColor(colorScheme.primary),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { onJumpSubmit() }),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onJumpSubmit,
                    enabled = !isLoading && pageJumpInput.isNotBlank(),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("跳页", style = typography.labelMedium)
                }
            }

            Button(
                onClick = onNextPage,
                enabled = !isLoading && hasNextPage,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = if (isPhone) 12.dp else 16.dp, vertical = 6.dp)
            ) {
                Text("下一页", style = typography.labelMedium)
            }
        }
    }
}

internal fun parseUserPreviewThumbs(previewObj: JsonObject): List<PtiloUserPreviewThumb> {
    val result = mutableListOf<PtiloUserPreviewThumb>()
    val illusts = previewObj["illusts"]?.jsonArray
    if (illusts != null) {
        for (el in illusts) {
            if (result.size >= 3) break
            val obj = el.jsonObject
            val imgObj = obj["image_urls"]?.jsonObject
            val url = imgObj?.get("square_medium")?.jsonPrimitive?.contentOrNull
                ?: imgObj?.get("medium")?.jsonPrimitive?.contentOrNull
                ?: imgObj?.get("large")?.jsonPrimitive?.contentOrNull
                ?: continue
            result.add(
                PtiloUserPreviewThumb(
                    id = obj["id"]?.jsonPrimitive?.longOrNull ?: 0L,
                    title = obj["title"]?.jsonPrimitive?.content.orEmpty(),
                    imageUrl = url,
                    isNovel = false
                )
            )
        }
    }
    if (result.size < 3) {
        val novels = previewObj["novels"]?.jsonArray
        if (novels != null) {
            for (el in novels) {
                if (result.size >= 3) break
                val obj = el.jsonObject
                val imgObj = obj["image_urls"]?.jsonObject
                val url = imgObj?.get("medium")?.jsonPrimitive?.contentOrNull
                    ?: imgObj?.get("square_medium")?.jsonPrimitive?.contentOrNull
                    ?: continue
                result.add(
                    PtiloUserPreviewThumb(
                        id = obj["id"]?.jsonPrimitive?.longOrNull ?: 0L,
                        title = obj["title"]?.jsonPrimitive?.content.orEmpty(),
                        imageUrl = url,
                        isNovel = true
                    )
                )
            }
        }
    }
    return result
}
