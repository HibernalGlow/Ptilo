package org.nsh07.pomodoro.ui.contextmenu

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.*

/**
 * 演示用菜单项树形构造器：
 * 覆盖普通项、原地多级子菜单、单选 Radio、多选 Checkbox、Top/Bottom Pin、禁用与危险项。
 */
fun buildSampleContextMenuItems(
    onActionNotice: (String) -> Unit
): List<PtiloContextMenuItem> {
    return listOf(
        // 1. 初始 Top Pin 项
        PtiloContextMenuItem(
            id = "quick_favorite",
            title = "快速加入收藏",
            subtitle = "同步保存到云端书签",
            icon = Res.drawable.favorite,
            defaultPinLocation = PinLocation.TOP,
            isEmphasized = true,
            badgeText = "常用",
            onClick = { onActionNotice("已收藏作品") }
        ),

        // 2. 普通项：复制
        PtiloContextMenuItem(
            id = "copy_share_url",
            title = "复制分享链接",
            subtitle = "https://pixiv.net/artworks/...",
            icon = Res.drawable.mobile_text,
            onClick = { onActionNotice("已复制链接") }
        ),

        // 3. 原地展开子菜单：画质切换（包含 Radio 单选项）
        PtiloContextMenuItem(
            id = "quality_group",
            title = "下载画质与格式",
            subtitle = "原地展开选择画质规格",
            icon = Res.drawable.download,
            dismissPolicy = MenuDismissPolicy.KEEP_OPEN,
            children = listOf(
                PtiloContextMenuItem(
                    id = "quality_original",
                    title = "原始无损原图 (PNG)",
                    selectionType = MenuItemSelectionType.RADIO,
                    isSelected = true,
                    onClick = { onActionNotice("切换为：原始无损原图") }
                ),
                PtiloContextMenuItem(
                    id = "quality_compressed",
                    title = "高效压缩大图 (WebP)",
                    selectionType = MenuItemSelectionType.RADIO,
                    onClick = { onActionNotice("切换为：高效压缩大图") }
                ),
                PtiloContextMenuItem(
                    id = "quality_thumb",
                    title = "缩略图 (JPG)",
                    selectionType = MenuItemSelectionType.RADIO,
                    onClick = { onActionNotice("切换为：缩略图") }
                )
            )
        ),

        // 4. 多级嵌套原地展开子菜单：分享（二级与三级嵌套）
        PtiloContextMenuItem(
            id = "share_nested",
            title = "分享至第三方平台",
            subtitle = "支持多级深度原地展开",
            icon = Res.drawable.open_in_browser,
            dismissPolicy = MenuDismissPolicy.KEEP_OPEN,
            children = listOf(
                PtiloContextMenuItem(
                    id = "share_overseas",
                    title = "海外社交媒体",
                    subtitle = "点击原地展开子项",
                    dismissPolicy = MenuDismissPolicy.KEEP_OPEN,
                    children = listOf(
                        PtiloContextMenuItem(
                            id = "share_x",
                            title = "X (原 Twitter)",
                            icon = Res.drawable.globe,
                            onClick = { onActionNotice("已唤起 X 分享") }
                        ),
                        PtiloContextMenuItem(
                            id = "share_discord",
                            title = "Discord 频道",
                            icon = Res.drawable.discord,
                            onClick = { onActionNotice("已发送到 Discord") }
                        )
                    )
                ),
                PtiloContextMenuItem(
                    id = "share_domestic",
                    title = "国内与本地通讯",
                    dismissPolicy = MenuDismissPolicy.KEEP_OPEN,
                    children = listOf(
                        PtiloContextMenuItem(
                            id = "share_weibo",
                            title = "新浪微博",
                            onClick = { onActionNotice("已唤起微博") }
                        ),
                        PtiloContextMenuItem(
                            id = "share_system",
                            title = "系统原生分享面板",
                            onClick = { onActionNotice("打开系统分享") }
                        )
                    )
                )
            )
        ),

        // 5. 多选项 Checkbox 区域
        PtiloContextMenuItem(
            id = "settings_toggles",
            title = "偏好配置选项",
            subtitle = "原地展开复选框多选",
            icon = Res.drawable.settings,
            dismissPolicy = MenuDismissPolicy.KEEP_OPEN,
            children = listOf(
                PtiloContextMenuItem(
                    id = "cfg_exif",
                    title = "写入 EXIF 拍摄与元数据",
                    selectionType = MenuItemSelectionType.CHECKBOX,
                    isSelected = true,
                    dismissPolicy = MenuDismissPolicy.KEEP_OPEN,
                    onClick = { onActionNotice("切换 EXIF 写入") }
                ),
                PtiloContextMenuItem(
                    id = "cfg_author_dir",
                    title = "按画师名建立子文件夹",
                    selectionType = MenuItemSelectionType.CHECKBOX,
                    isSelected = false,
                    dismissPolicy = MenuDismissPolicy.KEEP_OPEN,
                    onClick = { onActionNotice("切换画师子目录") }
                )
            )
        ),

        // 6. 禁用项示例
        PtiloContextMenuItem(
            id = "disabled_action",
            title = "导出作品图层 (暂未开启)",
            subtitle = "当前格式不支持图层分离",
            icon = Res.drawable.clear,
            isEnabled = false,
            onClick = {}
        ),

        // 7. 初始 Bottom Pin 项：危险屏蔽操作
        PtiloContextMenuItem(
            id = "block_artist",
            title = "屏蔽此画师所有作品",
            subtitle = "加入全局屏蔽过滤库",
            icon = Res.drawable.dnd,
            defaultPinLocation = PinLocation.BOTTOM,
            isDestructive = true,
            onClick = { onActionNotice("已加入屏蔽黑名单") }
        )
    )
}

/**
 * 上下文菜单综合演示展示面板
 */
@Composable
fun PtiloContextMenuShowcasePage(
    modifier: Modifier = Modifier
) {
    val menuState = rememberPtiloContextMenuState(menuKey = "showcase_menu")
    var lastNotice by remember { mutableStateOf("请长按下方卡片（或右键）触发菜单") }

    val sampleItems = remember {
        buildSampleContextMenuItems(onActionNotice = { lastNotice = it })
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 状态指示条
        Surface(
            shape = shapes.medium,
            color = colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "CMP 通用上下文菜单系统演示",
                    style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onSecondaryContainer
                )
                Text(
                    text = "最新动作反馈：$lastNotice",
                    style = typography.bodySmall,
                    color = colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                )
            }
        }

        // 触发演示卡片（支持长按与鼠标右键）
        PtiloContextMenuArea(
            state = menuState,
            items = sampleItems,
            headerTitle = "作品快捷操作",
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                shape = shapes.largeIncreased,
                color = colorScheme.surfaceContainerHighest,
                border = BorderStroke(1.5.dp, colorScheme.primary.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.primaryContainer,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(Res.drawable.menu),
                                    contentDescription = null,
                                    tint = colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Text(
                            text = "【触控长按】或【鼠标右键】此区域",
                            style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = colorScheme.onSurface
                        )
                        Text(
                            text = "自动感知屏幕边界 · 原地多级展开 · 双端 Pin 与拖拽重排",
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // 快捷手动唤醒与配置重置按钮行
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = { menuState.show(Offset(100f, 300f)) },
                modifier = Modifier.weight(1f)
            ) {
                Text("直接弹出菜单")
            }

            OutlinedButton(
                onClick = {
                    PtiloContextMenuStore.reset("showcase_menu", menuState)
                    lastNotice = "已恢复默认 Pin 与排序"
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("重置自定义")
            }
        }
    }
}
