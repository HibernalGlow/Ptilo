package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.extended.PtiloPixivisionDetailDialog
import org.nsh07.pomodoro.ui.novelfeed.NovelNavigation
import org.ptilo.core.application.PixivExtendedUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.UserSummaryDto
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear

/**
 * Material 3 Expressive 风格的搜索模式切换胶囊：
 * 位于搜索框起始位置，展示当前搜索模式图标、短标题及下拉指示箭头；
 * 点击展开包含 6 种 Shaft 搜索模式的描述菜单。
 */
@Composable
internal fun PtiloSearchTypeSwitcher(
    selectedType: PtiloSearchType,
    onSelectType: (PtiloSearchType) -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Surface(
            shape = CircleShape,
            color = colorScheme.surfaceBright,
            contentColor = colorScheme.onSurface,
            modifier = Modifier
                .height(32.dp)
                .clip(CircleShape)
                .clickable(
                    role = Role.DropdownList,
                    onClick = { menuExpanded = true }
                )
                .semantics {
                    contentDescription = "当前搜索模式: ${selectedType.title}，点击切换模式"
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(start = 8.dp, end = 6.dp)
            ) {
                Icon(
                    painter = painterResource(selectedType.icon),
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = selectedType.shortLabel,
                    style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurface,
                    maxLines = 1
                )
                Icon(
                    painter = painterResource(Res.drawable.arrow_down),
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            modifier = Modifier.background(colorScheme.surfaceContainerHigh)
        ) {
            PtiloSearchType.entries.forEach { type ->
                val isSelected = type == selectedType
                DropdownMenuItem(
                    text = {
                        Column(modifier = Modifier.padding(vertical = 2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = type.title,
                                    style = typography.bodyMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (isSelected) colorScheme.primary else colorScheme.onSurface
                                )
                                if (isSelected) {
                                    Icon(
                                        painter = painterResource(Res.drawable.check),
                                        contentDescription = "已选择",
                                        tint = colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = type.description,
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(type.icon),
                            contentDescription = null,
                            tint = if (isSelected) colorScheme.primary else colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = {
                        onSelectType(type)
                        menuExpanded = false
                    }
                )
            }
        }
    }
}

/**
 * 智能联想建议胶囊流栏：
 * 当用户输入纯数字 ID、Pixiv 链接或剪贴板含有相关内容时，自动浮现直达建议胶囊。
 */
@Composable
internal fun PtiloSearchSmartSuggestionsBar(
    suggestions: List<SearchSmartSuggestion>,
    onSelectSuggestion: (SearchSmartSuggestion) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = suggestions.isNotEmpty(),
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            suggestions.forEach { item ->
                PtiloSuggestionCapsule(
                    suggestion = item,
                    onClick = { onSelectSuggestion(item) }
                )
            }
        }
    }
}

@Composable
private fun PtiloSuggestionCapsule(
    suggestion: SearchSmartSuggestion,
    onClick: () -> Unit
) {
    val containerColor = if (suggestion.isClipboard) {
        colorScheme.tertiaryContainer
    } else {
        colorScheme.secondaryContainer
    }
    val contentColor = if (suggestion.isClipboard) {
        colorScheme.onTertiaryContainer
    } else {
        colorScheme.onSecondaryContainer
    }

    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        modifier = Modifier
            .height(32.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = "建议: ${suggestion.label}"
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 10.dp, end = 12.dp)
        ) {
            Icon(
                painter = painterResource(suggestion.icon),
                contentDescription = null,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = suggestion.label,
                style = typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun rememberPtiloSearchSmartRouter(
    pixivUseCases: PixivUseCases?,
    novelNavigation: NovelNavigation?,
    onKeywordSearch: (String) -> Unit,
    onOpenIllust: (IllustSummaryDto) -> Unit,
    onOpenArtist: (UserSummaryDto) -> Unit
): PtiloSearchSmartRouter {
    val safeScope = rememberPtiloSafeScope("search:smart_dispatch", "智能搜索与跳转")
    val externalOpener = rememberPtiloExternalOpener()
    return remember(safeScope, pixivUseCases, externalOpener, novelNavigation) {
        PtiloSearchSmartRouter(
            scope = safeScope,
            pixivUseCases = pixivUseCases,
            onKeywordSearch = onKeywordSearch,
            onOpenIllust = onOpenIllust,
            onOpenArtist = onOpenArtist,
            onOpenExternalUrl = { url ->
                safeScope.launch {
                    runCatching { externalOpener.openUrl(url) }
                }
            },
            novelNavigation = novelNavigation
        )
    }
}

@Composable
internal fun PtiloSearchDispatchFeedbackHost(
    router: PtiloSearchSmartRouter,
    modifier: Modifier = Modifier
) {
    val resolving = router.resolvingMessage
    val status = router.statusMessage
    val visible = resolving != null || status != null

    AnimatedVisibility(visible = visible, modifier = modifier) {
        val isError = resolving == null && router.isStatusError
        Surface(
            shape = CircleShape,
            color = when {
                resolving != null -> colorScheme.primaryContainer
                isError -> colorScheme.errorContainer
                else -> colorScheme.secondaryContainer
            },
            contentColor = when {
                resolving != null -> colorScheme.onPrimaryContainer
                isError -> colorScheme.onErrorContainer
                else -> colorScheme.onSecondaryContainer
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (resolving != null) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                }
                Text(
                    text = resolving ?: status.orEmpty(),
                    style = typography.labelLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (resolving == null) {
                    IconButton(
                        onClick = { router.clearStatus() },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.clear),
                            contentDescription = "关闭提示",
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }

    val articleId = router.activePixivisionArticleId
    if (articleId != null) {
        val extendedUseCases = remember {
            ptiloSafeKoinGet<PixivExtendedUseCases>("search:pixivision", "Pixivision 特辑")
        }
        if (extendedUseCases != null) {
            PtiloPixivisionDetailDialog(
                articleId = articleId,
                useCases = extendedUseCases,
                onOpenIllust = { workId ->
                    router.dismissPixivision()
                    router.openIllustDirectly(workId)
                },
                onDismiss = { router.dismissPixivision() }
            )
        }
    }
}
