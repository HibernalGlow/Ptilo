package org.nsh07.pomodoro.ui.extended

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.PtiloFeatureIsolator
import org.nsh07.pomodoro.ui.rememberPtiloSafeScope
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.application.PixivExtendedUseCases
import org.ptilo.core.contracts.IllustLikerDto
import org.ptilo.core.contracts.PixivisionArticleDetailDto
import org.ptilo.core.contracts.ReportTargetType
import org.ptilo.core.contracts.ReportTopicDto
import org.ptilo.core.contracts.RequestPlanDetailDto
import org.ptilo.core.contracts.RequestPlanDto
import org.ptilo.core.contracts.UserWorkTagDto
import org.ptilo.core.domain.buildUniqueLazyKeys

/**
 * 画师主页全量标签筛选条（P0：直接复用 Shaft `PixivWebApi.getUserWorkTags` 能力）。
 */
@Composable
fun PtiloUserWorkTagFilterBar(
    tags: List<UserWorkTagDto>,
    selectedTag: String?,
    onSelectTag: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    if (tags.isEmpty()) return
    val keyed = remember(tags) { buildUniqueLazyKeys(tags) { "uwt_${it.tag}" }.zip(tags) }
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
    ) {
        item(key = "uwt_all") {
            FilterChip(
                selected = selectedTag == null,
                onClick = { onSelectTag(null) },
                label = { Text("全部") },
                shape = CircleShape
            )
        }
        items(keyed, key = { it.first }) { (_, tagDto) ->
            val label = if (tagDto.count > 0) "${tagDto.displayName} (${tagDto.count})" else tagDto.displayName
            FilterChip(
                selected = selectedTag == tagDto.tag,
                onClick = { onSelectTag(if (selectedTag == tagDto.tag) null else tagDto.tag) },
                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                shape = CircleShape
            )
        }
    }
}

/**
 * 作品/小说点赞用户列表弹窗（带故障隔离）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloLikersDialog(
    targetId: Long,
    isNovel: Boolean,
    useCases: PixivExtendedUseCases,
    onOpenUser: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberPtiloSafeScope("p0:likers", "点赞用户列表", targetId, isNovel)
    var likers by remember(targetId, isNovel) { mutableStateOf<List<IllustLikerDto>>(emptyList()) }
    var nextCursor by remember(targetId, isNovel) { mutableStateOf<String?>(null) }
    var loading by remember(targetId, isNovel) { mutableStateOf(true) }
    var errorMsg by remember(targetId, isNovel) { mutableStateOf<String?>(null) }

    fun load(cursor: String?) {
        scope.launch {
            loading = true
            errorMsg = null
            val res = if (isNovel) useCases.getNovelLikers(targetId, cursor) else useCases.getIllustLikers(targetId, cursor)
            if (res.ok && res.data != null) {
                val merged = if (cursor == null) res.data!!.items else (likers + res.data!!.items)
                likers = merged.distinctBy { it.userId }
                nextCursor = res.data!!.nextCursor
            } else {
                errorMsg = res.error?.message ?: "加载点赞用户失败"
            }
            loading = false
        }
    }

    LaunchedEffect(targetId, isNovel) { load(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(
                text = if (isNovel) "点赞这篇小说的用户" else "点赞这幅作品的用户",
                style = typography.titleLargeEmphasized
            )
        },
        text = {
            PtiloFeatureIsolator(
                featureId = "p0:likers",
                featureTitle = "点赞用户列表",
                trackAsActive = false,
                onRetry = { load(null) }
            ) {
                Box(Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 420.dp)) {
                    when {
                        loading && likers.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        errorMsg != null && likers.isEmpty() -> Column(
                            Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(errorMsg!!, color = colorScheme.error, style = typography.bodyMedium)
                            OutlinedButton(onClick = { load(null) }, shape = CircleShape) { Text("重试") }
                        }
                        likers.isEmpty() -> Text("暂无公开点赞用户", Modifier.align(Alignment.Center), color = colorScheme.onSurfaceVariant)
                        else -> {
                            val keyed = remember(likers) { buildUniqueLazyKeys(likers) { "liker_${it.userId}" }.zip(likers) }
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(keyed, key = { it.first }) { (_, user) ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth().clickable { onOpenUser(user.userId) }
                                    ) {
                                        Row(
                                            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(user.userName.ifBlank { "用户 #${user.userId}" }, style = typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                if (user.userAccount.isNotBlank()) {
                                                    Text("@${user.userAccount}", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                                                }
                                            }
                                            if (user.isFollowed) {
                                                AssistChip(onClick = { onOpenUser(user.userId) }, label = { Text("已关注") }, shape = CircleShape)
                                            }
                                        }
                                    }
                                }
                                if (!nextCursor.isNullOrBlank()) {
                                    item(key = "liker_more") {
                                        TextButton(
                                            onClick = { if (!loading) load(nextCursor) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(if (loading) "加载中..." else "加载更多")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

/**
 * 画师约稿方案弹窗（P0：复用 Shaft `API.getUserRequestPlans`）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloRequestPlansDialog(
    userId: Long,
    useCases: PixivExtendedUseCases,
    onDismiss: () -> Unit
) {
    val scope = rememberPtiloSafeScope("p0:request_plans", "约稿方案", userId)
    var plans by remember(userId) { mutableStateOf<List<RequestPlanDetailDto>>(emptyList()) }
    var loading by remember(userId) { mutableStateOf(true) }
    var errorMsg by remember(userId) { mutableStateOf<String?>(null) }

    fun load() {
        scope.launch {
            loading = true
            errorMsg = null
            val res = useCases.getUserRequestPlans(userId)
            if (res.ok && res.data != null) plans = res.data!!
            else errorMsg = res.error?.message ?: "获取约稿方案失败"
            loading = false
        }
    }

    LaunchedEffect(userId) { load() }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text("画师约稿方案", style = typography.titleLargeEmphasized) },
        text = {
            PtiloFeatureIsolator("p0:request_plans", "约稿方案", trackAsActive = false, onRetry = ::load) {
                Box(Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 420.dp)) {
                    when {
                        loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        errorMsg != null -> Text(errorMsg!!, color = colorScheme.error, modifier = Modifier.align(Alignment.Center))
                        plans.isEmpty() -> Text("该画师当前未开放公开约稿方案", color = colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Center))
                        else -> RequestPlansListContent(plans)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Composable
internal fun RequestPlansListContent(plans: List<RequestPlanDetailDto>) {
    val keyed = remember(plans) { buildUniqueLazyKeys(plans) { "plan_${it.plan.id}" }.zip(plans) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(keyed, key = { it.first }) { (_, detail) ->
            val plan = detail.plan
            val acceptTypes = buildList {
                if (plan.acceptIllust) add("插画")
                if (plan.acceptManga) add("漫画")
                if (plan.acceptUgoira) add("动图")
                if (plan.acceptNovel) add("小说")
            }
            val desc = plan.descriptionTranslation?.takeIf { it.isNotBlank() } ?: plan.descriptionOriginal.orEmpty()
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(plan.displayTitle.ifBlank { "约稿方案 #${plan.id}" }, style = typography.titleSmall, modifier = Modifier.weight(1f))
                        if (acceptTypes.isNotEmpty()) {
                            Surface(shape = CircleShape, color = colorScheme.primaryContainer) {
                                Text(
                                    text = acceptTypes.joinToString("/"),
                                    style = typography.labelSmall,
                                    color = colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    if (plan.standardPrice > 0) {
                        Text("参考价格：¥${plan.standardPrice} JPY", style = typography.labelLarge, color = colorScheme.primary)
                    }
                    if (desc.isNotBlank()) {
                        Text(desc, style = typography.bodySmall, color = colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/**
 * 通用小说/用户举报弹窗（P0）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloExtendedReportDialog(
    targetType: ReportTargetType,
    targetId: Long,
    useCases: PixivExtendedUseCases,
    onSubmitted: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberPtiloSafeScope("p0:report", "举报面板", targetType, targetId)
    var topics by remember(targetType) { mutableStateOf<List<ReportTopicDto>>(emptyList()) }
    var selectedTopicId by remember(targetType, targetId) { mutableStateOf<Int?>(null) }
    var description by remember(targetType, targetId) { mutableStateOf("") }
    var loading by remember(targetType) { mutableStateOf(true) }
    var submitting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(targetType) {
        loading = true
        val res = if (targetType == ReportTargetType.NOVEL) useCases.getNovelReportTopics() else useCases.getUserReportTopics()
        if (res.ok && res.data != null) {
            topics = res.data!!
            selectedTopicId = topics.firstOrNull()?.topicId
        } else {
            errorMsg = res.error?.message ?: "无法加载举报原因"
        }
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(
                text = if (targetType == ReportTargetType.NOVEL) "举报小说 #$targetId" else "举报用户 #$targetId",
                style = typography.titleLargeEmphasized
            )
        },
        text = {
            PtiloFeatureIsolator("p0:report", "举报面板", trackAsActive = false) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (loading) {
                        CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                    } else {
                        val keyed = remember(topics) { buildUniqueLazyKeys(topics) { "topic_${it.topicId}" }.zip(topics) }
                        LazyColumn(Modifier.heightIn(max = 200.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(keyed, key = { it.first }) { (_, topic) ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { selectedTopicId = topic.topicId }.padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = selectedTopicId == topic.topicId, onClick = { selectedTopicId = topic.topicId })
                                    Text(topic.name, style = typography.bodyMedium, modifier = Modifier.padding(start = 6.dp))
                                }
                            }
                        }
                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("补充说明（选填）") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    errorMsg?.let { Text(it, color = colorScheme.error, style = typography.bodySmall) }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !loading && !submitting && selectedTopicId != null,
                shape = CircleShape,
                onClick = {
                    val tid = selectedTopicId ?: return@Button
                    scope.launch {
                        submitting = true
                        errorMsg = null
                        val res = if (targetType == ReportTargetType.NOVEL) {
                            useCases.submitNovelReport(targetId, tid, description)
                        } else {
                            useCases.submitUserReport(targetId, tid, description)
                        }
                        submitting = false
                        if (res.ok) {
                            onSubmitted(res.data?.message ?: "举报已提交")
                            onDismiss()
                        } else {
                            errorMsg = res.error?.message ?: "提交举报失败"
                        }
                    }
                }
            ) { Text(if (submitting) "提交中..." else "提交举报") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

/**
 * Pixivision 特辑文章详情弹窗（P0）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloPixivisionDetailDialog(
    articleId: Long,
    useCases: PixivExtendedUseCases,
    onOpenIllust: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberPtiloSafeScope("p0:pixivision", "Pixivision 特辑", articleId)
    var detail by remember(articleId) { mutableStateOf<PixivisionArticleDetailDto?>(null) }
    var loading by remember(articleId) { mutableStateOf(true) }
    var errorMsg by remember(articleId) { mutableStateOf<String?>(null) }

    fun load() {
        scope.launch {
            loading = true
            errorMsg = null
            val res = useCases.getPixivisionArticleDetail(articleId)
            if (res.ok && res.data != null) detail = res.data
            else errorMsg = res.error?.message ?: "加载特辑文章失败"
            loading = false
        }
    }

    LaunchedEffect(articleId) { load() }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text(detail?.pureTitle?.ifBlank { "Pixivision 特辑 #$articleId" } ?: "Pixivision 特辑", style = typography.titleLargeEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            PtiloFeatureIsolator("p0:pixivision", "Pixivision 特辑", trackAsActive = false, onRetry = ::load) {
                Box(Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 440.dp)) {
                    when {
                        loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        errorMsg != null -> Text(errorMsg!!, color = colorScheme.error, modifier = Modifier.align(Alignment.Center))
                        detail != null -> {
                            val d = detail!!
                            val keyedWorks = remember(d.works) { buildUniqueLazyKeys(d.works) { "pv_work_${it.workId}" }.zip(d.works) }
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (d.description.isNotBlank()) {
                                    item(key = "pv_desc") {
                                        Text(d.description, style = typography.bodyMedium, color = colorScheme.onSurfaceVariant)
                                    }
                                }
                                items(keyedWorks, key = { it.first }) { (_, work) ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth().clickable { onOpenIllust(work.workId) }
                                    ) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(work.title.ifBlank { "作品 #${work.workId}" }, style = typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (work.authorName.isNotBlank()) {
                                                Text("by ${work.authorName}", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Preview(name = "约稿方案卡片 · 360dp", widthDp = 360, heightDp = 260)
@Composable
private fun RequestPlansListPreview() {
    TomatoTheme {
        Surface(Modifier.fillMaxSize().padding(12.dp)) {
            RequestPlansListContent(
                listOf(
                    RequestPlanDetailDto(
                        plan = RequestPlanDto(id = 1L, standardPrice = 12000, titleOriginal = "半身彩插方案", descriptionOriginal = "含简单背景与 2 次草图修改", acceptIllust = true)
                    ),
                    RequestPlanDetailDto(
                        plan = RequestPlanDto(id = 2L, standardPrice = 4500, titleOriginal = "Q版头像方案", descriptionOriginal = "适合社交平台头像", acceptIllust = true, acceptManga = true)
                    )
                )
            )
        }
    }
}
