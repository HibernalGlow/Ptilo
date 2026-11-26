package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.DetailMetricPill
import org.nsh07.pomodoro.ui.DetailSectionHeader
import org.nsh07.pomodoro.ui.ExpressiveShapeRole
import org.nsh07.pomodoro.ui.PtiloAuthorAvatar
import org.nsh07.pomodoro.ui.PtiloTranslateToggleButton
import org.nsh07.pomodoro.ui.TranslatableField
import org.nsh07.pomodoro.ui.TranslationDisplayState
import org.nsh07.pomodoro.ui.rememberPtiloTextTranslationState
import org.nsh07.pomodoro.ui.rememberRoleMorphShape
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import org.nsh07.pomodoro.ui.spatial.SpatialBentoCard
import org.nsh07.pomodoro.ui.translateInspectorTexts
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.domain.PtiloSettings

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ArtistInfoTabContent(
    artistId: Long,
    fallbackName: String,
    fallbackAvatar: String,
    profile: UserDetailDto?,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    bottomPadding: Dp,
    onShowMessage: (String?) -> Unit
) {
    val scope = rememberCoroutineScope()
    val muteRepo = pixivUseCases.muteRepository
    var isMuted by remember(artistId) { mutableStateOf(muteRepo?.isUserMuted(artistId) == true) }
    var bioExpanded by remember(artistId) { mutableStateOf(false) }
    var workspaceExpanded by remember(artistId) { mutableStateOf(true) }

    val translation = rememberPtiloTextTranslationState()
    LaunchedEffect(artistId) { translation.restore() }
    val rawBio = profile?.comment.orEmpty().trim()
    suspend fun translateBio() {
        if (rawBio.isBlank()) return
        val res = translation.translate(
            fields = listOf(TranslatableField("artist:$artistId:bio", rawBio)),
            targetLang = settings.translateTargetLang
        ) { texts -> translateInspectorTexts(texts, settings) }
        if (res == TranslationDisplayState.Failed) {
            onShowMessage(translation.error ?: "翻译失败，请重试")
        }
    }
    val displayBio = translation.translated("artist:$artistId:bio", rawBio)
    val avatarShape = rememberRoleMorphShape(
        role = ExpressiveShapeRole.AVATAR,
        groupKey = "artist_info_avatar_$artistId",
        index = 0
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SpatialBentoCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PtiloAuthorAvatar(
                    avatarUrl = profile?.avatarUrl?.ifBlank { fallbackAvatar } ?: fallbackAvatar,
                    authorName = profile?.name?.ifBlank { fallbackName } ?: fallbackName,
                    settings = settings,
                    size = 60.dp,
                    shape = avatarShape
                )
                PtiloSelectionContainer(modifier = Modifier.weight(1f)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = profile?.name?.ifBlank { fallbackName } ?: fallbackName,
                                style = typography.titleLargeEmphasized,
                                color = colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (profile?.isPremium == true) {
                                DetailMetricPill("★ Premium", colorScheme.tertiaryContainer, colorScheme.onTertiaryContainer)
                            }
                        }
                        Text(
                            text = buildString {
                                append("UID $artistId")
                                profile?.account?.takeIf { it.isNotBlank() }?.let { append(" · @$it") }
                            },
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (profile != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetailMetricPill("插画 ${profile.totalIllusts}", colorScheme.primaryContainer.copy(alpha = 0.78f), colorScheme.onPrimaryContainer)
                    if (profile.totalManga > 0) {
                        DetailMetricPill("漫画 ${profile.totalManga}", colorScheme.secondaryContainer, colorScheme.onSecondaryContainer)
                    }
                    if (profile.totalNovels > 0) {
                        DetailMetricPill("小说 ${profile.totalNovels}", colorScheme.tertiaryContainer, colorScheme.onTertiaryContainer)
                    }
                    DetailMetricPill("关注 ${profile.totalFollowUsers}", colorScheme.surfaceContainerHigh, colorScheme.onSurfaceVariant)
                    if (profile.totalMypixivUsers > 0) {
                        DetailMetricPill("好P友 ${profile.totalMypixivUsers}", colorScheme.surfaceContainerHigh, colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        if (rawBio.isNotBlank()) {
            SpatialBentoCard {
                DetailSectionHeader(
                    title = "作者简介",
                    badgeText = "${rawBio.length} 字",
                    accentColor = colorScheme.primary,
                    trailingAction = {
                        PtiloTranslateToggleButton(
                            state = translation.state,
                            onToggle = {
                                if (translation.state == TranslationDisplayState.Translated) translation.restore()
                                else scope.launch { translateBio() }
                            },
                            onRetry = { scope.launch { translateBio() } }
                        )
                    }
                )
                PtiloSelectionContainer {
                    Text(
                        text = displayBio,
                        style = typography.bodyMedium,
                        color = colorScheme.onSurface,
                        maxLines = if (bioExpanded) Int.MAX_VALUE else 6,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (displayBio.length > 180 || displayBio.count { it == '\n' } >= 5) {
                    TextButton(
                        onClick = { bioExpanded = !bioExpanded },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text(if (bioExpanded) "收起简介" else "展开全部简介", style = typography.labelMedium)
                    }
                }
            }
        }

        val infoPairs = remember(profile, artistId) {
            buildList {
                add("UID" to artistId.toString())
                profile?.account?.takeIf { it.isNotBlank() }?.let { add("账号" to "@$it") }
                profile?.job?.takeIf { it.isNotBlank() }?.let { add("职业" to it) }
                profile?.twitterAccount?.takeIf { it.isNotBlank() }?.let { add("X" to "@$it") }
                profile?.webpage?.takeIf { it.isNotBlank() }?.let { add("个人网站" to it) }
            }
        }
        SpatialBentoCard {
            DetailSectionHeader(
                title = "基础资料",
                badgeText = "${infoPairs.size}",
                accentColor = colorScheme.secondary
            )
            PtiloSelectionContainer {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    infoPairs.forEach { (label, value) ->
                        Surface(
                            shape = shapes.large,
                            color = colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.16f))
                        ) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(label, style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                                Text(
                                    text = value,
                                    style = typography.bodySmall,
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        val wsEntries = profile?.workspaceInfo?.entries?.toList().orEmpty()
        if (wsEntries.isNotEmpty()) {
            SpatialBentoCard {
                DetailSectionHeader(
                    title = "创作环境",
                    badgeText = "${wsEntries.size}",
                    accentColor = colorScheme.tertiary,
                    trailingAction = {
                        TextButton(onClick = { workspaceExpanded = !workspaceExpanded }) {
                            Text(if (workspaceExpanded) "收起" else "展开", style = typography.labelSmall)
                        }
                    }
                )
                if (workspaceExpanded) {
                    PtiloSelectionContainer {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            wsEntries.forEach { (k, v) ->
                                Surface(
                                    shape = shapes.large,
                                    color = colorScheme.surfaceContainerHigh
                                ) {
                                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                        Text(k, style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                                        Text(v, style = typography.bodySmall, color = colorScheme.onSurface)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (muteRepo != null) {
            SpatialBentoCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("屏蔽该作者的作品", style = typography.titleSmallEmphasized, color = colorScheme.onSurface)
                        Text("开启后在信息流与搜索结果中隐藏该作者的作品", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = isMuted,
                        onCheckedChange = { checked ->
                            isMuted = checked
                            if (checked) {
                                muteRepo.addMuteUser(artistId, profile?.name?.ifBlank { fallbackName } ?: fallbackName)
                                onShowMessage("已屏蔽该作者的作品")
                            } else {
                                muteRepo.removeMuteUser(artistId)
                                onShowMessage("已取消屏蔽该作者")
                            }
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}
