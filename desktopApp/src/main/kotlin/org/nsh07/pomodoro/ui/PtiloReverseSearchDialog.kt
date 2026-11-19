package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.window.Dialog
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import java.awt.Desktop
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.open_in_browser

/**
 * 反向识图引擎配置
 */
data class ReverseSearchEngine(
    val id: String,
    val name: String,
    val description: String,
    val tag: String,
    val buildUrl: (encodedUrl: String) -> String
)

val reverseSearchEngines = listOf(
    ReverseSearchEngine(
        id = "saucenao",
        name = "SauceNAO",
        description = "二次元插画与 Pixiv/Danbooru 综合高精度索引",
        tag = "二次元首选",
        buildUrl = { "https://saucenao.com/search.php?db=999&url=$it" }
    ),
    ReverseSearchEngine(
        id = "ascii2d",
        name = "Ascii2D (二次元画像)",
        description = "专攻 Pixiv 与 Twitter(X) 的色调/特征回溯比对",
        tag = "推特/P站",
        buildUrl = { "https://ascii2d.net/search/url/$it" }
    ),
    ReverseSearchEngine(
        id = "iqdb",
        name = "IQDB",
        description = "Danbooru / Konachan / yande.re 动漫图库多合一比对",
        tag = "Booru图库",
        buildUrl = { "https://iqdb.org/?url=$it" }
    ),
    ReverseSearchEngine(
        id = "tineye",
        name = "TinEye",
        description = "全球精准图像指纹比对原图与改图出处",
        tag = "指纹比对",
        buildUrl = { "https://tineye.com/search?url=$it" }
    ),
    ReverseSearchEngine(
        id = "google_lens",
        name = "Google 智慧镜头 (Lens)",
        description = "谷歌多模态视觉识别与全网源网页追溯",
        tag = "全网检索",
        buildUrl = { "https://lens.google.com/uploadbyurl?url=$it" }
    ),
    ReverseSearchEngine(
        id = "yandex",
        name = "Yandex Visual",
        description = "Yandex 高灵敏度相似图像与插画比对",
        tag = "视觉比对",
        buildUrl = { "https://yandex.com/images/search?rpt=imageview&url=$it" }
    )
)

/**
 * 以图搜图模态对话框：
 * - 针对当前作品一键生成主流逆向搜图引擎检索链接
 * - 支持调用系统默认浏览器一键打开各引擎或全引擎并发检索
 */
@Composable
fun PtiloReverseSearchDialog(
    illust: IllustSummaryDto,
    settings: org.ptilo.core.domain.PtiloSettings = org.ptilo.core.domain.PtiloSettings(),
    onDismiss: () -> Unit
) {
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    val rawImageUrl = illust.previewUrl
    val encodedUrl = remember(rawImageUrl) {
        try {
            URLEncoder.encode(rawImageUrl, StandardCharsets.UTF_8.toString())
        } catch (e: Exception) {
            rawImageUrl
        }
    }

    fun openBrowser(url: String) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI(url))
            }
        } catch (e: Exception) {
            feedbackMessage = "无法打开浏览器: ${e.message}"
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = shapes.extraLarge,
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .widthIn(min = 420.dp, max = 560.dp)
                .wrapContentHeight()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 顶栏
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.primaryContainer,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(Res.drawable.globe),
                                    contentDescription = null,
                                    tint = colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "以图搜图 (Reverse Search)",
                                style = typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "跨 6 大主流引擎一键反向溯源",
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                    }
                }

                // 目标作品卡片
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colorScheme.surfaceContainer)
                        ) {
                            PtiloAsyncImage(
                                url = illust.previewUrl,
                                settings = settings,
                                contentDescription = illust.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = illust.title.ifBlank { "无题 (ID: ${illust.id})" },
                                style = typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "作者: ${illust.authorName} · ${illust.width}x${illust.height}",
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // 快捷操作：一键全搜
                FilledTonalButton(
                    onClick = {
                        reverseSearchEngines.forEach { engine ->
                            val url = engine.buildUrl(encodedUrl)
                            openBrowser(url)
                        }
                        feedbackMessage = "已在浏览器中打开全网 6 大引擎检索页面"
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.open_in_browser),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("一键全搜 (打开全部 6 大引擎)")
                }

                if (feedbackMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = feedbackMessage!!,
                            style = typography.bodySmall,
                            color = colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

                // 各大引擎独立卡片
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("独立引擎检索", style = typography.labelLarge, color = colorScheme.primary)
                    reverseSearchEngines.forEach { engine ->
                        val targetUrl = engine.buildUrl(encodedUrl)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colorScheme.surfaceContainer,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(engine.name, style = typography.bodyMedium, fontWeight = FontWeight.Bold)
                                        Surface(
                                            shape = CircleShape,
                                            color = colorScheme.tertiaryContainer
                                        ) {
                                            Text(
                                                text = engine.tag,
                                                style = typography.labelSmall,
                                                color = colorScheme.onTertiaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = engine.description,
                                        style = typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilledTonalIconButton(
                                        onClick = {
                                            try {
                                                java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(
                                                    java.awt.datatransfer.StringSelection(targetUrl),
                                                    null
                                                )
                                                feedbackMessage = "已复制 ${engine.name} 检索链接"
                                            } catch (e: Exception) {
                                                feedbackMessage = "复制失败: ${e.message}"
                                            }
                                        },
                                        shapes = IconButtonDefaults.shapes(),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(painterResource(Res.drawable.clear), contentDescription = "复制", modifier = Modifier.size(16.dp))
                                    }
                                    Button(
                                        onClick = { openBrowser(targetUrl) },
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Icon(painterResource(Res.drawable.open_in_browser), contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("搜图", style = typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                // 底部关闭
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape
                ) {
                    Text("关闭")
                }
            }
        }
    }
}
