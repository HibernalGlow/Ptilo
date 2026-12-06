package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.CustomColors.topBarColors
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.gavel
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.search
import tomato.shared.generated.resources.view_day
import org.nsh07.pomodoro.ui.booru.BooruSourcesSettingsDetailPane
import org.nsh07.pomodoro.ui.quickreview.stack.StackReviewSettingsPane
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive
import org.nsh07.pomodoro.ui.workspace.PtiloSpecialPanelBubbleActions

internal enum class PtiloSettingSection(
    val icon: DrawableResource
) {
    NETWORK(Res.drawable.globe),
    BOORU_SOURCES(Res.drawable.globe),
    THEME(Res.drawable.palette),
    APPEARANCE(Res.drawable.view_day),
    NAVIGATION(Res.drawable.menu),
    PULSE_HUB(Res.drawable.refresh),
    CARDS(Res.drawable.grid_view),
    READER(Res.drawable.bolt),
    BROWSE(Res.drawable.bookmark),
    QUICK_REVIEW(Res.drawable.refresh),
    STACK_REVIEW(Res.drawable.view_day),
    GESTURE_COMMANDS(Res.drawable.bolt),
    AI_TRANSLATE(Res.drawable.bolt),
    MUTE(Res.drawable.gavel),
    BACKUP(Res.drawable.backup),
    DOWNLOAD(Res.drawable.folder),
    ABOUT(Res.drawable.info);

    fun title(s: PtiloStrings): String = when (this) {
        NETWORK -> s.catNetworkTitle
        BOORU_SOURCES -> "多图源与 Booru"
        THEME -> s.catThemeTitle
        APPEARANCE -> "外观与详情"
        NAVIGATION -> "导航与气泡"
        PULSE_HUB -> "通知与脉搏中枢"
        CARDS -> "画框与卡片"
        READER -> "阅读器与操作"
        BROWSE -> "浏览与过滤"
        QUICK_REVIEW -> "快速回顾"
        STACK_REVIEW -> "卡片栈回顾"
        GESTURE_COMMANDS -> "手势命令"
        AI_TRANSLATE -> "翻译与 AI"
        MUTE -> s.catMuteTitle
        BACKUP -> "同步与备份"
        DOWNLOAD -> s.catDownloadTitle
        ABOUT -> s.catAboutTitle
    }

    fun subtitle(s: PtiloStrings): String = when (this) {
        NETWORK -> s.catNetworkSub
        BOORU_SOURCES -> "Danbooru / Gelbooru / Moebooru / e621 站点、独立代理、凭据与标签黑名单"
        THEME -> s.catThemeSub
        APPEARANCE -> "界面语言、作品详情展开方式与 Expressive 形状动效"
        NAVIGATION -> "Dock 布局、Tab 排序、顶部标题栏、第三种气泡与手势"
        PULSE_HUB -> "桌面侧栏中部通知、移动端顶栏微胶囊、搜索收拢与轮播卡片"
        CARDS -> "画框尺寸、信息元素、裁剪比例与推荐画师配置"
        READER -> "多图查看引擎、阅读方向、九宫格/轮盘操作绑定与小说阅读器"
        BROWSE -> "足迹历史、私密收藏与关注、已收藏过滤、瀑布流进度记忆、小说字数与评论过滤"
        QUICK_REVIEW -> "浏览布局、作品来源、已读过滤、批次数量与已读记录重置"
        STACK_REVIEW -> "卡片栈空间回顾模式、实时手感预览与物理参数自定义"
        GESTURE_COMMANDS -> "通用轨迹手势命令、右键/长按无冲突触发、实时测试与自定义录制"
        AI_TRANSLATE -> "漫画/小说云端翻译、AI 标签识别规则与就地过滤"
        MUTE -> s.catMuteSub
        BACKUP -> "WebDAV / GitHub 仓库云同步、ZIP 打包导出与恢复"
        DOWNLOAD -> s.catDownloadSub
        ABOUT -> s.catAboutSub
    }
}

private data class SettingSearchEntry(
    val title: String,
    val description: String,
    val keywords: String,
    val section: PtiloSettingSection,
    val jumpItemIndex: Int? = null
)

private val SETTING_SEARCH_INDEX = listOf(
    SettingSearchEntry("实时主题预览", "查看当前主题配色、按钮与卡片效果", "theme preview 主题 预览 配色", PtiloSettingSection.THEME, 0),
    SettingSearchEntry("主题预设切换与修改", "切换薰衣草/樱花/抹茶/午夜纯黑或保存自定义预设", "preset 主题 预设 自定义 切换 修改", PtiloSettingSection.THEME, 2),
    SettingSearchEntry("明暗模式与 AMOLED 纯黑", "跟随系统 / 浅色 / 深色与纯黑背景", "dark light amoled 深色 浅色 纯黑", PtiloSettingSection.THEME, 5),
    SettingSearchEntry("自定义种子色 (HEX) 与配色风格", "自定义 HEX、MaterialKolor 风格与对比度", "hex seed color palette contrast 种子色 对比度", PtiloSettingSection.THEME, 9),
    SettingSearchEntry("精细画框与插画卡片设置", "瀑布流和信息流的卡片样式、标题、标签和叠层，以及画框尺寸与推荐画师刷新", "frame card tag overlay 画框 卡片 瀑布流 信息流 标题 标签 叠层 描边 间距 圆角 阴影 密度 推荐画师 刷新 缓存", PtiloSettingSection.CARDS, 0),
    SettingSearchEntry("Dock 与顶栏布局", "底部悬浮 Dock、左侧栏、Tab 排序与顶栏图标", "dock sidebar topbar 导航 侧栏 顶栏", PtiloSettingSection.NAVIGATION, 0),
    SettingSearchEntry("通知与脉搏中枢", "桌面侧栏中部通知、顶栏悬浮弹出位置、停留时长、轮播时间、启用组件与重置本次勿扰", "pulse hub carousel interval widget sidebar topbar dnd mute 通知 轮播 轮播时间 间隔 启用组件 组件 脉搏 侧栏 顶栏 弹出位置 停留时长 勿扰 重置勿扰 恢复进度 堆叠", PtiloSettingSection.PULSE_HUB, 0),
    SettingSearchEntry(
        "第三种气泡（特殊界面）",
        "推荐画师、快速回顾、搜索与设置以特殊气泡打开及单实例复用",
        "bubble special panel search settings 气泡 第三种气泡 特殊界面 推荐画师 快速回顾 搜索 设置 searchInBubble settingsInBubble",
        PtiloSettingSection.NAVIGATION,
        17
    ),
    SettingSearchEntry("作品详情默认展开方式", "左右侧栏停靠、悬浮居中、圆顶展开，侧栏宽度与占位面板", "detail inspector 详情 侧栏 悬浮 圆顶 宽度 占位", PtiloSettingSection.APPEARANCE, 1),
    SettingSearchEntry("详情页多图缩略图底栏", "数字按钮位置（默认居右）、图片数量与大小、底栏容器风格与形变动效", "thumbnail strip bottom bar indicator 缩略图 底栏 页码 数字按钮 图片数量 图片大小 胶囊 形态", PtiloSettingSection.APPEARANCE, 2),
    SettingSearchEntry("作品弹幕数据源与样式", "实时滚动预览条、评论/标签/作者图/推荐图独立开关与外观样式", "danmaku 弹幕 评论 标签 作者图 推荐图 预览 样式 速度 透明度", PtiloSettingSection.APPEARANCE, 4),
    SettingSearchEntry("界面语言 (Language)", "切换简体中文、English、日本語", "language zh en ja 语言 中文 英文 日文", PtiloSettingSection.APPEARANCE, 0),
    SettingSearchEntry("WebDAV 云同步", "配置坚果云 / Nextcloud / Alist 双向同步", "webdav sync cloud 坚果云 同步 云同步", PtiloSettingSection.BACKUP, 7),
    SettingSearchEntry("GitHub 仓库同步", "通过 GitHub PAT 同步至私有仓库", "github repo token sync 仓库 同步", PtiloSettingSection.BACKUP, 7),
    SettingSearchEntry("ZIP 打包导出与导入", "将设置与元数据打包为 zip 或从 zip 恢复", "zip export import backup 导出 导入 备份 恢复", PtiloSettingSection.BACKUP, 0),
    SettingSearchEntry("漫画与小说云端翻译引擎", "免密钥 Google 翻译与 OpenAI 兼容多模态漫画识图", "translate manga novel google openai 翻译 漫画 小说", PtiloSettingSection.AI_TRANSLATE, 0),
    SettingSearchEntry("AI 标签辅助识别规则", "24 条内置 AI 标签与自定义规则管理", "ai tag rules 识别 标签 过滤", PtiloSettingSection.AI_TRANSLATE, 4),
    SettingSearchEntry("就地隐藏已收藏与妨碍搜索过滤", "列表就地生效无需刷新", "bookmarked obstruction 就地 收藏 妨碍搜索", PtiloSettingSection.AI_TRANSLATE, 8),
    SettingSearchEntry(
        "Rust 后端、严格模式与调用日志",
        "关闭 Kotlin 回退的纯 Rust 严格模式开关、精简日志、异步落盘、脱敏参数与实时调用追踪",
        "rust strict fallback log debug bridge 严格模式 回退 日志 桥接 调试 引擎",
        PtiloSettingSection.NETWORK,
        0
    ),
    SettingSearchEntry(
        "连接方式（ECH / QUIC）", "按请求切换 PiPixiv ECH、Shaft QUIC 或兼容直连",
        "pixiv pipixiv shaft ech quic http/3 传输 连接方式", PtiloSettingSection.NETWORK, 0
    ),
    SettingSearchEntry("网络直连、DoH 与图床镜像", "免翻直连、安全 DNS、5 档图床与代理设置", "network doh proxy image host 直连 代理 图床 诊断", PtiloSettingSection.NETWORK, 3),
    SettingSearchEntry("多图源与 Booru 站点管理", "配置 Danbooru / Gelbooru / Moebooru / e621、独立代理、API Key 与全局黑名单", "booru danbooru gelbooru moebooru e621 safebooru 多图源 图源 代理 黑名单", PtiloSettingSection.BOORU_SOURCES, 0),
    SettingSearchEntry("收藏与屏蔽", "Pixiv 收藏标签、已关注画师、已收藏作品与屏蔽规则", "bookmark favorites mute block blacklist 收藏 关注 屏蔽 黑名单", PtiloSettingSection.MUTE, 0),
    SettingSearchEntry("下载目录与并发线程", "下载路径、命名模板与动图格式", "download dir template aria2 下载 目录 并发", PtiloSettingSection.DOWNLOAD, 0),
    SettingSearchEntry("动图保存格式与分类分流", "GIF/WebP/ZIP 格式、R-18 与 AI 分目录保存", "ugoira gif webp r18 ai exif 动图 分流", PtiloSettingSection.DOWNLOAD, 8),
    SettingSearchEntry("多图查看方式与阅读方向", "分页浏览、自适应多图以及左开/右开阅读方向", "reader mode paged adaptive ltr rtl 多图 阅读器 翻页 方向", PtiloSettingSection.READER, 0),
    // SettingSearchEntry("操作绑定与九宫格轮盘", "默认/右手/左手预设、键盘鼠标触摸热区与快捷轮盘编辑", "binding keymap radial wheel 操作绑定 快捷键 九宫格 轮盘 预设", PtiloSettingSection.READER, 4),
    SettingSearchEntry("小说阅读器字号、行距与导出", "正文字号、行距倍数、默认导出格式与直达阅读器", "novel reader font line spacing export epub txt md 小说 阅读器 字号 行距 导出", PtiloSettingSection.READER, 4),
    SettingSearchEntry("快速回顾", "关注动态未看图片、收藏、历史、每批数量与已读记录重置", "quick review following unread 动态 积压 未读 来源 回顾 数量", PtiloSettingSection.QUICK_REVIEW, 0),
    SettingSearchEntry("卡片栈回顾设置", "卡片栈空间浏览开关、实时手感预览、双阈值与弹簧物理参数", "stack review 卡片栈 回顾 空间 拖拽 展开 物理 参数 阻尼 阈值", PtiloSettingSection.STACK_REVIEW, 0),
    SettingSearchEntry("手势命令与自定义录制", "画圈收藏、> 回顶、V 稍后再看、← 返回，以及实时测试与自定义录制画板", "gesture command protractor 手势 命令 轨迹 画圈 回顶 稍后再看 录制 测试", PtiloSettingSection.GESTURE_COMMANDS, 0),
    SettingSearchEntry("足迹记录与私密收藏", "记录足迹历史、默认私密收藏/关注与取消收藏", "history bookmark star private 足迹 历史 收藏 私密 关注 取消", PtiloSettingSection.BROWSE, 0),
    SettingSearchEntry("收藏后自动插入相关推荐", "在推荐流中收藏作品后，自动将相关作品插入到当前卡片下方并同步推荐历史", "showRelatedWhenStar related star bookmark 相关推荐 关联推荐 收藏 插入", PtiloSettingSection.BROWSE, 2),
    SettingSearchEntry("已收藏作品过滤与自动加载", "榜单、推荐流与搜索结果中过滤已收藏作品，及推荐页自动向下加载", "filter bookmark star auto load 过滤 收藏 榜单 推荐 搜索 自动加载", PtiloSettingSection.BROWSE, 8),
    SettingSearchEntry("小说与评论过滤规则", "小说最小/最大字数限制、标签广告过滤与评论反垃圾", "novel comment filter 小说 评论 过滤 字数 垃圾 广告", PtiloSettingSection.BROWSE, 14),
    SettingSearchEntry("瀑布流浏览进度与记忆", "记住瀑布流阅读位置、悬浮继续浏览胶囊恢复方式与清除进度", "feed progress checkpoint resume 瀑布流 浏览 进度 记忆 继续浏览 断点 接力", PtiloSettingSection.BROWSE, 18),
    SettingSearchEntry("关于 Ptilo 与开源协议", "版本号、Tomato / Shaft / NeriPlayer 致谢与 GPL-3.0", "about version license gpl 关于 协议", PtiloSettingSection.ABOUT, 0)
)

/**
 * 原汁原味复用 Tomato & Rhythm 的设置页组件与动效体系：
 * - 独立分离「主题」与「外观与布局」两大一级分区
 * - 顶部内置全局设置搜索框，支持按中英文关键词检索并一键跳转到目标分区及锚点
 * - 集成跨平台「同步与备份」（WebDAV + GitHub 仓库 + ZIP 打包恢复）
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloSettingsScreen(
    settings: PtiloSettings,
    diagnostics: DiagnosticReportDto?,
    diagLoading: Boolean,
    appTheme: String,
    seedColor: Color,
    blackTheme: Boolean,
    appLanguage: String,
    windowTier: PtiloWindowTier,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    onPopOutToBubble: (() -> Unit)? = null,
    onMinimizeBubble: (() -> Unit)? = null,
    onCloseBubble: (() -> Unit)? = null,
    onThemeChange: (String) -> Unit,
    onSeedColorChange: (Color) -> Unit,
    onBlackThemeChange: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenDockCustomize: () -> Unit,
    onOpenCardCustomize: () -> Unit = {},
    onRunDiagnostics: () -> Unit,
    onExportJson: () -> String,
    onImportJson: (String) -> Boolean,
    onAccountRestored: () -> Unit = {},
    onSubPageActiveChange: (Boolean) -> Unit = {}
) {
    val strings = LocalPtiloStrings.current
    val isCompact = windowTier == PtiloWindowTier.PHONE
    val isTablet = windowTier == PtiloWindowTier.TABLET
    var selectedSection by remember { mutableStateOf(PtiloSettingSection.CARDS) }
    var pendingJumpIndex by remember { mutableStateOf<Int?>(null) }
    var showDetailOnCompact by remember { mutableStateOf(false) }
    var nestedSubPageActive by remember { mutableStateOf(false) }
    var settingSearchQuery by remember { mutableStateOf("") }
    val compactBack: (() -> Unit)? = if (isCompact) ({ showDetailOnCompact = false }) else null
    val hasSubPage = (isCompact && showDetailOnCompact) || nestedSubPageActive
    LaunchedEffect(hasSubPage) { onSubPageActiveChange(hasSubPage) }
    DisposableEffect(Unit) { onDispose { onSubPageActiveChange(false) } }

    // 紧凑/手机模式下进入设置二级子项后，拦截系统返回键/手势回到一级分类列表，避免直接退出整个设置页
    PtiloPlatformBackHandler(
        enabled = LocalWorkspaceActive.current && isCompact && showDetailOnCompact && !nestedSubPageActive,
        predictiveEnabled = settings.predictiveBackEnabled,
        onBack = { showDetailOnCompact = false }
    )

    val searchMatches = remember(settingSearchQuery) {
        val q = settingSearchQuery.trim()
        if (q.isBlank()) emptyList()
        else SETTING_SEARCH_INDEX.filter { entry ->
            entry.title.contains(q, ignoreCase = true) ||
                entry.description.contains(q, ignoreCase = true) ||
                entry.keywords.contains(q, ignoreCase = true)
        }
    }

    val categoryPane: @Composable (Modifier) -> Unit = { paneModifier ->
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        if (onBack != null) {
                            PtiloDisableSelection {
                                FilledTonalIconButton(
                                    onClick = onBack,
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier.padding(start = 8.dp, end = 4.dp).size(38.dp)
                                ) {
                                    Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回")
                                }
                            }
                        }
                    },
                    title = {
                        Text(
                            strings.settingsTitle,
                            style = LocalTextStyle.current.copy(
                                fontFamily = LocalAppFonts.current.topBarTitle,
                                fontSize = 32.sp,
                                lineHeight = 32.sp
                            )
                        )
                    },
                    actions = {
                        PtiloDisableSelection {
                            PtiloSpecialPanelBubbleActions(
                                onPopOutToBubble = onPopOutToBubble,
                                onMinimizeBubble = onMinimizeBubble,
                                onCloseBubble = onCloseBubble,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                    },
                    colors = topBarColors
                )
            },
            containerColor = topBarColors.containerColor,
            modifier = paneModifier
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding() + 6.dp)
            ) {
                // 设置项全局搜索框（Expressive 胶囊单行输入）
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .height(42.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painterResource(Res.drawable.search),
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (settingSearchQuery.isEmpty()) {
                                Text(
                                    text = "搜索设置（主题、画框、WebDAV、GitHub...）",
                                    style = typography.bodyMedium,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = settingSearchQuery,
                                onValueChange = { settingSearchQuery = it },
                                singleLine = true,
                                textStyle = typography.bodyMedium.copy(color = colorScheme.onSurface),
                                cursorBrush = SolidColor(colorScheme.primary),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (settingSearchQuery.isNotEmpty()) {
                            PtiloDisableSelection {
                                IconButton(onClick = { settingSearchQuery = "" }, modifier = Modifier.size(26.dp)) {
                                    Icon(painterResource(Res.drawable.clear), contentDescription = "清除搜索", modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }

                if (settingSearchQuery.isNotBlank()) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        contentPadding = PaddingValues(
                            top = 6.dp,
                            bottom = bottomPadding,
                            start = 16.dp,
                            end = 16.dp
                        ),
                        modifier = Modifier.weight(1f).fillMaxSize()
                    ) {
                        if (searchMatches.isEmpty()) {
                            item {
                                PtiloSelectionContainer {
                                    Text(
                                        text = "未找到包含「$settingSearchQuery」的设置项",
                                        style = typography.bodyMedium,
                                        color = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 20.dp, horizontal = 8.dp)
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(searchMatches) { index, match ->
                                SegmentedListItem(
                                    leadingContent = {
                                        PtiloDisableSelection {
                                            Icon(painterResource(match.section.icon), contentDescription = null)
                                        }
                                    },
                                    supportingContent = {
                                        PtiloSelectionContainer {
                                            Text(match.description, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    },
                                    trailingContent = {
                                        PtiloDisableSelection {
                                            Text(match.section.title(strings), style = typography.labelSmall, color = colorScheme.primary)
                                        }
                                    },
                                    shapes = segmentedListItemShapes(index, searchMatches.size),
                                    colors = listItemColors,
                                    onClick = {
                                        selectedSection = match.section
                                        pendingJumpIndex = match.jumpItemIndex
                                        if (isCompact) showDetailOnCompact = true
                                    }
                                ) {
                                    PtiloSelectionContainer {
                                        Text(match.title)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    PtiloSettingsBentoHome(
                        settings = settings,
                        appTheme = appTheme,
                        blackTheme = blackTheme,
                        appLanguage = appLanguage,
                        selectedSection = selectedSection,
                        showSelectionHighlight = !isCompact,
                        bottomPadding = bottomPadding,
                        onSelectSection = { section ->
                            selectedSection = section
                            pendingJumpIndex = null
                            if (isCompact) showDetailOnCompact = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    val detailPane: @Composable (Modifier) -> Unit = { paneModifier ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = paneModifier.background(detailPaneTopBarColors.containerColor)
        ) {
            val motion = motionScheme
            AnimatedContent(
                targetState = selectedSection,
                transitionSpec = {
                    fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.defaultEffectsSpec())
                },
                modifier = Modifier.fillMaxSize()
            ) { section ->
                when (section) {
                    PtiloSettingSection.BOORU_SOURCES -> BooruSourcesSettingsDetailPane(
                        settings = settings,
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        onUpdateSettings = onUpdateSettings
                    )

                    PtiloSettingSection.NETWORK -> NetworkSettingsDetailPane(
                        settings = settings,
                        diagnostics = diagnostics,
                        diagLoading = diagLoading,
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        initialJumpItemIndex = pendingJumpIndex,
                        onUpdateSettings = onUpdateSettings,
                        onRunDiagnostics = onRunDiagnostics,
                        onSubPageActiveChange = { nestedSubPageActive = it },
                        onOpenBooruSources = { selectedSection = PtiloSettingSection.BOORU_SOURCES }
                    )

                    PtiloSettingSection.THEME -> ThemeSettingsDetailPane(
                        settings = settings,
                        appTheme = appTheme,
                        seedColor = seedColor,
                        blackTheme = blackTheme,
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        initialJumpItemIndex = pendingJumpIndex,
                        onThemeChange = onThemeChange,
                        onSeedColorChange = onSeedColorChange,
                        onBlackThemeChange = onBlackThemeChange,
                        onUpdateSettings = onUpdateSettings
                    )

                    PtiloSettingSection.APPEARANCE -> AppearanceSettingsDetailPane(
                        settings = settings,
                        appLanguage = appLanguage,
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        initialJumpItemIndex = pendingJumpIndex,
                        onLanguageChange = onLanguageChange,
                        onUpdateSettings = onUpdateSettings
                    )

                    PtiloSettingSection.NAVIGATION -> NavigationSettingsDetailPane(
                        settings = settings,
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        initialJumpItemIndex = pendingJumpIndex,
                        onUpdateSettings = onUpdateSettings,
                        onOpenDockCustomize = onOpenDockCustomize
                    )

                    PtiloSettingSection.PULSE_HUB -> PulseHubSettingsDetailPane(
                        settings = settings,
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        onUpdateSettings = onUpdateSettings
                    )

                    PtiloSettingSection.CARDS -> CardsSettingsDetailPane(
                        settings = settings,
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        initialJumpItemIndex = pendingJumpIndex,
                        onUpdateSettings = onUpdateSettings,
                        onOpenCardCustomize = onOpenCardCustomize
                    )

                    PtiloSettingSection.READER -> ReaderSettingsDetailPane(
                        settings = settings,
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        initialJumpItemIndex = pendingJumpIndex,
                        onUpdateSettings = onUpdateSettings
                    )

                    PtiloSettingSection.BROWSE -> BrowseSettingsDetailPane(
                        initialJumpItemIndex = pendingJumpIndex,
                        settings = settings,
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        onUpdateSettings = onUpdateSettings
                    )

                    PtiloSettingSection.QUICK_REVIEW -> QuickReviewSettingsDetailPane(
                        initialJumpItemIndex = pendingJumpIndex,
                        settings = settings,
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        onUpdateSettings = onUpdateSettings
                    )

                    PtiloSettingSection.STACK_REVIEW -> StackReviewSettingsPane(
                        settings = settings,
                        onUpdateSettings = onUpdateSettings,
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        initialJumpItemIndex = pendingJumpIndex
                    )

                    PtiloSettingSection.GESTURE_COMMANDS -> org.nsh07.pomodoro.ui.gesture.PtiloGestureSettingsPane(
                        bottomPadding = bottomPadding,
                        onBack = compactBack
                    )

                    PtiloSettingSection.AI_TRANSLATE -> PtiloAiAndTranslateSettingsPane(
                        settings = settings,
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        initialJumpItemIndex = pendingJumpIndex,
                        onUpdateSettings = onUpdateSettings
                    )

                    PtiloSettingSection.MUTE -> PtiloCollectionManagementPane(
                        settings = settings,
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        onUpdateSettings = onUpdateSettings
                    )

                    PtiloSettingSection.BACKUP -> PtiloSyncSettingsPane(
                        settings = settings,
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        initialJumpItemIndex = pendingJumpIndex,
                        onUpdateSettings = onUpdateSettings,
                        onExportJson = onExportJson,
                        onImportJson = onImportJson,
                        onAccountRestored = onAccountRestored
                    )

                    PtiloSettingSection.DOWNLOAD -> DownloadSettingsDetailPane(
                        settings = settings,
                        bottomPadding = bottomPadding,
                        onBack = compactBack,
                        initialJumpItemIndex = pendingJumpIndex,
                        onUpdateSettings = onUpdateSettings
                    )

                    PtiloSettingSection.ABOUT -> AboutPtiloDetailPane(
                        bottomPadding = bottomPadding,
                        onBack = compactBack
                    )
                }
            }
        }
    }

    if (isCompact) {
        Box(modifier = Modifier.fillMaxSize().background(topBarColors.containerColor)) {
            if (showDetailOnCompact) {
                detailPane(Modifier.fillMaxSize())
            } else {
                categoryPane(Modifier.fillMaxSize())
            }
        }
    } else {
        Row(modifier = Modifier.fillMaxSize().background(topBarColors.containerColor)) {
            categoryPane(Modifier.width(if (isTablet) 316.dp else 372.dp).fillMaxHeight())
            detailPane(Modifier.weight(1f).fillMaxHeight())
        }
    }
}
