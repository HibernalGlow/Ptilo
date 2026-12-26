part of 'ptilo_settings_sections.dart';

/// 1:1 对齐原版 `SettingSearchEntry` 的全局设置搜索条目。
class PtiloSettingSearchEntry {
  const PtiloSettingSearchEntry({
    required this.title,
    required this.description,
    required this.keywords,
    required this.section,
  });

  final String title;
  final String description;
  final String keywords;
  final PtiloSettingSection section;

  bool matches(String query) {
    final q = query.trim().toLowerCase();
    if (q.isEmpty) return false;
    return title.toLowerCase().contains(q) ||
        description.toLowerCase().contains(q) ||
        keywords.toLowerCase().contains(q) ||
        section.titleT.toLowerCase().contains(q);
  }
}

List<PtiloSettingSearchEntry> get kPtiloSettingSearchIndex => [
  ..._settingsEntries,
  PtiloSettingSearchEntry(
    title: t.ptilo.about_ptilo,
    description: t.ptilo.credits_open_source_license,
    keywords: 'about version license gpl github tomato pixiv-shaft 版本 协议 许可证',
    section: PtiloSettingSection.about,
  ),
];

const _settingsEntries = <PtiloSettingSearchEntry>[
  PtiloSettingSearchEntry(
    title: '实时主题预览与色板预设',
    description: '切换白面鸮/薰衣草/樱花/抹茶等色板预设与明暗模式',
    keywords: 'theme preview preset 主题 预览 预设 色板 深色 浅色',
    section: PtiloSettingSection.theme,
  ),
  PtiloSettingSearchEntry(
    title: 'AMOLED 纯黑与自定义种子色',
    description: 'OLED 纯黑背景、Material 对比度与动态取色',
    keywords: 'amoled oled black hex seed contrast 纯黑 种子色 对比度',
    section: PtiloSettingSection.theme,
  ),
  PtiloSettingSearchEntry(
    title: '画框比例与插画卡片叠层',
    description: '瀑布流/网格比例、信息叠层、多图轮播、密度偏移与悬停磁力放大镜',
    keywords: 'frame card tag overlay magnifier lens hover wave 画框 卡片 瀑布流 比例 叠层 密度 轮播 悬停 放大镜 磁力 引力 波浪',
    section: PtiloSettingSection.cards,
  ),
  PtiloSettingSearchEntry(
    title: '三形态侧栏与 Dock 布局',
    description: 'Fushi 侧栏、双悬浮岛、经典左侧轨、展开标签与触感停靠积木底栏开关',
    keywords: 'dock sidebar rail topbar tactile cluster 导航 侧栏 悬浮岛 顶栏 触感 停靠 积木 底栏',
    section: PtiloSettingSection.navigation,
  ),
  PtiloSettingSearchEntry(
    title: '统一站点 Glyph 图标',
    description: '默认按各站点原图标轮廓重绘为统一 Glyph 风格，关闭后恢复网站原始图标',
    keywords: 'glyph site icon logo 站点 图标 统一 重绘 svg 原图标 切换器',
    section: PtiloSettingSection.navigation,
  ),
  PtiloSettingSearchEntry(
    title: '后台保活站点上限',
    description: '控制同时保持活跃的站点数量（1-8），超出后按 LRU 与内存水位自动墓碑回收并保留快照',
    keywords: 'live site retention lru tombstone cache memory 后台 保活 站点 上限 墓碑 缓存 内存',
    section: PtiloSettingSection.navigation,
  ),
  PtiloSettingSearchEntry(
    title: '单气泡全屏',
    description: '多气泡减少到单个气泡时默认切换为独占全屏，可改为保持悬浮台',
    keywords: 'single bubble fullscreen floating workspace 单气泡 全屏 悬浮 窗口模式',
    section: PtiloSettingSection.navigation,
  ),
  PtiloSettingSearchEntry(
    title: '工作区气泡条展示',
    description: '全屏时点彩色分段切换气泡，点当前段管理，也可常显完整气泡',
    keywords: 'workspace bubble island pill handle full 气泡 白条 灵动岛 展示 数量',
    section: PtiloSettingSection.navigation,
  ),
  PtiloSettingSearchEntry(
    title: '第三种气泡（特殊界面）',
    description: '推荐画师、快速回顾、搜索与设置以悬浮气泡打开',
    keywords: 'bubble special panel 气泡 第三种气泡 特殊界面 悬浮',
    section: PtiloSettingSection.navigation,
  ),
  PtiloSettingSearchEntry(
    title: '通知与脉搏中枢（Pulse Hub）',
    description: '侧栏通知、轮播间隔时间与启用组件开关',
    keywords: 'pulse hub carousel interval widget 通知 轮播 间隔 脉搏',
    section: PtiloSettingSection.pulseHub,
  ),
  PtiloSettingSearchEntry(
    title: '界面语言与作品详情展开方式',
    description: '简体中文/English/日本語、详情停靠与悬浮居中、多图缩略图底栏',
    keywords: 'language detail inspector thumbnail 语言 详情 悬浮 缩略图',
    section: PtiloSettingSection.appearance,
  ),
  PtiloSettingSearchEntry(
    title: '详情页图片加载边框动画',
    description: '开关图片加载边框动效、切换能量流光/M3E波浪/静态描边及中心加载指示器',
    keywords:
        'image load frame border animation loading sweep wavy energy 图片 加载 边框 动画 动效 流光 波浪 指示器 详情页',
    section: PtiloSettingSection.appearance,
  ),
  PtiloSettingSearchEntry(
    title: '作品弹幕数据源与垃圾过滤',
    description: '评论/标签/作者图/推荐图弹幕源开关与 Shaft 垃圾过滤',
    keywords: 'danmaku spam comment 弹幕 评论 垃圾过滤',
    section: PtiloSettingSection.appearance,
  ),
  PtiloSettingSearchEntry(
    title: '网络直连、DoH 与图床镜像',
    description: 'Rust rhttp 直连、Kotlin JVM 回退、安全 DNS 与系统诊断',
    keywords: 'network doh ech quic proxy image host 直连 代理 图床 诊断',
    section: PtiloSettingSection.network,
  ),
  PtiloSettingSearchEntry(
    title: '多图源与 Booru / Prisma 站点管理',
    description: '管理 Danbooru / Gelbooru / Moebooru / e621 与 Prisma 继承站点',
    keywords: 'booru prisma danbooru gelbooru moebooru e621 多图源 图源',
    section: PtiloSettingSection.booruSources,
  ),
  PtiloSettingSearchEntry(
    title: '多图阅读器与小说阅读器排版',
    description: '分页/自适应阅读引擎、左开右开方向、小说的字号行距与导出',
    keywords: 'reader manga novel font spacing epub 阅读器 漫画 小说 字号 行距',
    section: PtiloSettingSection.reader,
  ),
  PtiloSettingSearchEntry(
    title: '浏览历史、私密收藏与已收藏过滤',
    description: '足迹开关、默认私密收藏、榜单/推荐过滤已收藏与瀑布流断点记忆',
    keywords: 'history bookmark private filter checkpoint 足迹 历史 私密 过滤 断点',
    section: PtiloSettingSection.browse,
  ),
  PtiloSettingSearchEntry(
    title: '快速回顾与批次数量',
    description: '回顾来源、已读过滤、自动下一批与重置已读记录',
    keywords: 'quick review batch unread 快速回顾 批次 未读 重置',
    section: PtiloSettingSection.quickReview,
  ),
  PtiloSettingSearchEntry(
    title: '卡片栈回顾物理参数',
    description: '卡片栈空间模式开关、切换/展开双阈值与临界阻尼弹簧参数',
    keywords: 'stack review spring damping threshold 卡片栈 物理 阻尼 阈值',
    section: PtiloSettingSection.stackReview,
  ),
  PtiloSettingSearchEntry(
    title: '单笔手势命令与识别测试',
    description: '○ 收藏、> 回顶、V 稍后再看、← 返回，纯血 Kotlin 引擎实时测试',
    keywords: 'gesture command protractor 手势 命令 轨迹 画圈 测试 录制',
    section: PtiloSettingSection.gestureCommands,
  ),
  PtiloSettingSearchEntry(
    title: '端侧翻译与 AI 标签过滤',
    description: '直接替换/双语对照样式、标题与标签翻译、AI 作品过滤规则',
    keywords: 'translate ai tag model 翻译 对照 替换 端侧 模型',
    section: PtiloSettingSection.aiTranslate,
  ),
  PtiloSettingSearchEntry(
    title: 'Multi-Site Tag Dictionary & Overrides',
    description: 'ffdkj/deepghs preset sync, rollback, locked overrides, aliases, Pawchive tags',
    keywords: 'tag dictionary override alias pawchive 标签 词典 覆写 别名 同步 回滚',
    section: PtiloSettingSection.aiTranslate,
  ),
  PtiloSettingSearchEntry(
    title: '收藏标签与屏蔽规则管理',
    description: '同步至 Kotlin 后端的标签屏蔽列表与收藏管理',
    keywords: 'mute block blacklist tag 屏蔽 黑名单 标签',
    section: PtiloSettingSection.mute,
  ),
  PtiloSettingSearchEntry(
    title: 'WebDAV / GitHub 云同步与 JSON 导入导出',
    description: '云同步目标配置、完整 PtiloSettings JSON 导出与恢复',
    keywords: 'webdav github sync export import backup 云同步 备份 导出 导入',
    section: PtiloSettingSection.backup,
  ),
  PtiloSettingSearchEntry(
    title: '下载目录、命名模板可逆迁移与并发线程',
    description: 'DownloadPathPlanner 模板应用与回滚、并发数、动图格式与 R18/AI 分流',
    keywords: 'download path template rollback ugoira 下载 目录 模板 回滚 并发 动图',
    section: PtiloSettingSection.download,
  ),
  PtiloSettingSearchEntry(
    title: '权限中心与所有文件访问权限',
    description: '检查并主动重新申请 All Files Access、存储、通知与电池优化等系统权限',
    keywords:
        'permission center all file access manage external storage notification battery 权限 权限中心 所有文件访问 存储 通知 电池优化',
    section: PtiloSettingSection.permissions,
  ),
  PtiloSettingSearchEntry(
    title: 'Fushi 播放器测试台（流媒体与本地视频）',
    description: '接入 Fushi 独立播放器内核，支持 HLS/DASH/MP4/RTSP 流媒体与本地视频测试、硬解与后端切换',
    keywords:
        'fushi video player media_kit mpv stream hls dash m3u8 rtsp local 播放器 流媒体 本地视频 视频测试 硬解',
    section: PtiloSettingSection.fushiMedia,
  ),
  PtiloSettingSearchEntry(
    title: '调试与性能监控中心（Rust + Flutter 日志）',
    description: '实时 FPS、进程 RSS、Rust/Flutter 统一日志检索、截屏与一键复制 Bug 反馈包',
    keywords:
        'debug log rust flutter performance fps memory rss screenshot feedback 调试 日志 性能监控 帧率 内存 截图 反馈',
    section: PtiloSettingSection.diagnostics,
  ),
];
