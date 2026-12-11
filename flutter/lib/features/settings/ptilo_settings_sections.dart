import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 1:1 对齐原版 `PtiloSettingsScreen.kt` 的全部 17 个设置一级分区。
// Compose TomatoShapeDefaults.PANE_MAX_WIDTH; categories retain their own width.
const ptiloSettingsPaneMaxWidth = 600.0;

enum PtiloSettingSection {
  network('网络与直连', '免代理直连、ECH/QUIC、DoH、图床镜像与网络诊断', Icons.public_rounded),
  booruSources(
    '多图源与 Booru',
    'Danbooru / Gelbooru / Moebooru / e621 / Prisma 站点适配与黑名单',
    Icons.hub_rounded,
  ),
  theme('主题与配色', '实时主题预览、6 套色板预设、AMOLED 纯黑与对比度', Icons.palette_rounded),
  appearance('外观与详情', '界面语言、作品详情展开方式、多图缩略图底栏与弹幕样式', Icons.view_day_rounded),
  navigation('导航与气泡', '三形态侧栏、Dock 布局、顶栏策略、第三种气泡与返回手势', Icons.menu_rounded),
  pulseHub(
    '通知与脉搏中枢',
    '桌面侧栏中部通知、移动端顶栏微胶囊、轮播间隔与启用组件',
    Icons.notifications_active_rounded,
  ),
  cards('画框与卡片', '画框比例、信息叠层、密度、多图轮播与推荐画师配置', Icons.grid_view_rounded),
  reader('阅读器与操作', '多图查看引擎、阅读方向、操作绑定与小说阅读器排版', Icons.bolt_rounded),
  browse('浏览与过滤', '足迹历史、私密收藏、已收藏过滤、瀑布流断点记忆与小说评论过滤', Icons.bookmark_rounded),
  quickReview('快速回顾', '浏览布局、作品来源、未读过滤、批次数量与已读记录重置', Icons.refresh_rounded),
  stackReview('卡片栈回顾', '卡片栈空间回顾开关、双阈值展开与弹簧物理阻尼参数', Icons.layers_rounded),
  gestureCommands(
    '手势命令',
    '纯血 Kotlin 单笔轨迹手势、右键无冲突触发、实时测试与绑定',
    Icons.gesture_rounded,
  ),
  aiTranslate(
    '翻译与 AI',
    '端侧/云端翻译引擎、直接替换/对照风格与 AI 标签识别规则',
    Icons.translate_rounded,
  ),
  mute('收藏与屏蔽', '收藏标签、关注画师、屏蔽标签/画师/作品规则管理', Icons.gavel_rounded),
  backup('同步与备份', 'WebDAV / GitHub 仓库云同步、JSON 导出与导入恢复', Icons.backup_rounded),
  download('下载配置', '下载目录、命名模板可逆迁移、并发线程、动图格式与分类分流', Icons.folder_rounded),
  permissions('权限中心', '所有文件访问权限、存储、通知与系统权限状态检查及主动重新申请', Icons.verified_user_rounded),
  fushiMedia('Fushi 播放器', 'Fushi 独立播放器测试台：流媒体直链、本地视频播放、解码后端与画质诊断', Icons.smart_display_rounded),
  diagnostics('调试与性能中心', 'Rust + Flutter 统一日志、实时帧率/内存监控与 Release 一键截屏反馈', Icons.bug_report_rounded),
  about('关于 Ptilo', '版本号、Venire 工作区切换、致谢与 GPL-3.0 开源协议', Icons.info_rounded);

  const PtiloSettingSection(this.title, this.subtitle, this.icon);

  final String title;
  final String subtitle;
  final IconData icon;

  /// 本地化标题（运行时解析，供 UI 显示；enum 常量本身不能是翻译）。
  String get titleT => switch (this) {
    PtiloSettingSection.network => t.ptilo.network_direct_2,
    PtiloSettingSection.booruSources => t.ptilo.multi_source_booru_2,
    PtiloSettingSection.theme => t.ptilo.theme_colors_2,
    PtiloSettingSection.appearance => t.ptilo.appearance_details_2,
    PtiloSettingSection.navigation => t.ptilo.navigation_bubbles_2,
    PtiloSettingSection.pulseHub => t.ptilo.notifications_pulse_hub_2,
    PtiloSettingSection.cards => t.ptilo.frame_cards_2,
    PtiloSettingSection.reader => t.ptilo.reader_controls,
    PtiloSettingSection.browse => t.ptilo.browse_filter_2,
    PtiloSettingSection.quickReview => t.ptilo.quick_review_2,
    PtiloSettingSection.stackReview => t.ptilo.card_stack_review_2,
    PtiloSettingSection.gestureCommands => t.ptilo.gesture_commands_2,
    PtiloSettingSection.aiTranslate => t.ptilo.translation_ai_2,
    PtiloSettingSection.mute => t.ptilo.bookmarks_mutes_2,
    PtiloSettingSection.backup => t.ptilo.sync_backup_2,
    PtiloSettingSection.download => t.ptilo.download_config_2,
    PtiloSettingSection.permissions =>
      LocaleSettings.currentLocale == AppLocale.enUs
          ? 'Permission Center'
          : '权限中心',
    PtiloSettingSection.fushiMedia =>
      LocaleSettings.currentLocale == AppLocale.enUs
          ? 'Fushi Player'
          : 'Fushi 播放器',
    PtiloSettingSection.diagnostics =>
      LocaleSettings.currentLocale == AppLocale.enUs
          ? 'Debug & Performance'
          : '调试与性能中心',
    PtiloSettingSection.about => t.ptilo.about_ptilo_2,
  };

  /// 本地化副标题（运行时解析）。
  String get subtitleT => switch (this) {
    PtiloSettingSection.network =>
      t
          .ptilo
          .proxy_free_direct_ech_quic_doh_image_host_mirrors_and_network_diagnostics,
    PtiloSettingSection.booruSources =>
      t
          .ptilo
          .danbooru_gelbooru_moebooru_e621_prisma_site_adapters_and_blacklists,
    PtiloSettingSection.theme =>
      t
          .ptilo
          .real_time_theme_preview_6_palette_presets_amoled_pure_black_and_contrast,
    PtiloSettingSection.appearance =>
      t
          .ptilo
          .interface_language_artwork_detail_expansion_multi_image_thumbnail_bar_and_danmaku_style,
    PtiloSettingSection.navigation =>
      t
          .ptilo
          .three_form_sidebar_dock_layout_top_bar_policy_third_bubble_and_back_gesture,
    PtiloSettingSection.pulseHub =>
      t
          .ptilo
          .desktop_sidebar_middle_notifications_mobile_top_bar_micro_capsules_carousel_interval_and_enabled_components,
    PtiloSettingSection.cards =>
      t
          .ptilo
          .frame_ratio_info_overlay_density_multi_image_carousel_and_recommended_artist_config,
    PtiloSettingSection.reader =>
      t
          .ptilo
          .multi_image_viewer_engine_reading_direction_action_bindings_and_novel_reader_typography,
    PtiloSettingSection.browse =>
      t
          .ptilo
          .footprint_history_private_bookmarks_bookmarked_filter_waterfall_checkpoint_memory_and_novel_comment_filter,
    PtiloSettingSection.quickReview =>
      t
          .ptilo
          .browse_layout_artwork_source_unread_filter_batch_size_and_read_record_reset,
    PtiloSettingSection.stackReview =>
      t
          .ptilo
          .card_stack_spatial_review_switch_dual_threshold_expand_and_spring_damping_parameters,
    PtiloSettingSection.gestureCommands =>
      t
          .ptilo
          .pure_kotlin_single_stroke_trajectory_gestures_conflict_free_right_click_trigger_real_time_test_and_binding,
    PtiloSettingSection.aiTranslate =>
      t
          .ptilo
          .on_device_cloud_translation_engine_replace_compare_style_and_ai_tag_recognition_rules,
    PtiloSettingSection.mute =>
      t
          .ptilo
          .favorite_tags_followed_artists_muted_tag_artist_artwork_rule_management,
    PtiloSettingSection.backup =>
      t.ptilo.webdav_github_repo_cloud_sync_json_export_and_import_restore,
    PtiloSettingSection.download =>
      t
          .ptilo
          .download_directory_naming_template_reversible_migration_concurrent_threads_animated_format_and_category_routing,
    PtiloSettingSection.permissions =>
      LocaleSettings.currentLocale == AppLocale.enUs
          ? 'All Files Access, storage, notifications, and system permission re-request'
          : '所有文件访问权限、存储、通知与系统权限状态检查及主动重新申请',
    PtiloSettingSection.fushiMedia =>
      LocaleSettings.currentLocale == AppLocale.enUs
          ? 'Fushi video engine playground: stream URLs, local files, hardware decode & controls'
          : 'Fushi 独立播放器测试台：流媒体直链、本地视频播放、解码后端与画质诊断',
    PtiloSettingSection.diagnostics =>
      LocaleSettings.currentLocale == AppLocale.enUs
          ? 'Unified Rust + Flutter logs, live FPS/memory monitor & one-click bug feedback'
          : 'Rust + Flutter 统一日志、实时帧率/内存监控与 Release 一键截屏反馈',
    PtiloSettingSection.about =>
      t.ptilo.version_venire_workspace_switch_credits_and_gpl_3_0_license,
  };
}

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

const List<PtiloSettingSearchEntry> kPtiloSettingSearchIndex = [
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
    description: '瀑布流/网格比例、信息叠层、多图轮播与密度偏移',
    keywords: 'frame card tag overlay 画框 卡片 瀑布流 比例 叠层 密度 轮播',
    section: PtiloSettingSection.cards,
  ),
  PtiloSettingSearchEntry(
    title: '三形态侧栏与 Dock 布局',
    description: 'Fushi 侧栏、双悬浮岛、经典左侧轨与展开标签',
    keywords: 'dock sidebar rail topbar 导航 侧栏 悬浮岛 顶栏',
    section: PtiloSettingSection.navigation,
  ),
  PtiloSettingSearchEntry(
    title: '工作空间切换与恢复预设',
    description: '切换 Ptilo / BooruFlow / 统一工作空间，管理或恢复默认预设',
    keywords:
        'workspace switch reset restore 工作空间 切换 恢复 默认 预设 推荐页 ptilo booruflow',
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
  PtiloSettingSearchEntry(
    title: '关于 Ptilo 与 Venire 工作区切换',
    description: '在 Venire 聚合壳中切换 Rossi / Ptilo、版本信息与 GPL-3.0 致谢',
    keywords: 'about version license gpl venire rossi 关于 协议 工作区 切换',
    section: PtiloSettingSection.about,
  ),
];

/// 设置详情页内快速跳转分区锚点（1:1 对齐原版 `SettingJumpSection`）。
class PtiloSettingJumpSection {
  const PtiloSettingJumpSection({
    required this.title,
    required this.icon,
    required this.key,
  });

  final String title;
  final IconData icon;
  final GlobalKey key;
}

/// 1:1 复刻原版 `SettingSectionJumpPill`：
/// 折叠态：`1/4` primaryContainer 计数胶囊 + 图标 + `· 导出` + 下拉箭头；
/// 展开态：22dp 圆角浮层菜单，带编号圆标与选中圆点指示。
class PtiloSettingSectionJumpPill extends StatelessWidget {
  const PtiloSettingSectionJumpPill({
    super.key,
    required this.sections,
    required this.activeIndex,
    required this.onSelect,
  });

  final List<PtiloSettingJumpSection> sections;
  final int activeIndex;
  final ValueChanged<int> onSelect;

  @override
  Widget build(BuildContext context) {
    if (sections.isEmpty) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    final idx = activeIndex.clamp(0, sections.length - 1);
    final current = sections[idx];

    return VenireMoreMenuButton(
      key: const ValueKey('ptilo_settings_jump_pill'),
      minWidth: 210,
      itemsBuilder: (context) => [
        for (var i = 0; i < sections.length; i++)
          VenireMoreMenuItem(
            icon: sections[i].icon,
            label: sections[i].title,
            detail: '${i + 1}',
            checked: i == idx,
            onPressed: () => onSelect(i),
          ),
      ],
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 7),
        decoration: BoxDecoration(
          color: scheme.surfaceContainerHigh,
          borderRadius: BorderRadius.circular(999),
          border: Border.all(
            color: scheme.outlineVariant.withValues(alpha: 0.65),
          ),
        ),
        child: Row(
          children: [
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 3),
              decoration: BoxDecoration(
                color: scheme.primaryContainer,
                borderRadius: BorderRadius.circular(999),
              ),
              child: Text(
                '${idx + 1}/${sections.length}',
                style: Theme.of(context).textTheme.labelMedium?.copyWith(
                  color: scheme.onPrimaryContainer,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
            const SizedBox(width: 8),
            VenireAutoGlyphIcon.fromIconData(current.icon, size: 16, color: scheme.onSurfaceVariant),
            const SizedBox(width: 6),
            Expanded(
              child: Text(
                '· ${current.title}',
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: Theme.of(context).textTheme.labelLarge
                    ?.copyWith(fontWeight: FontWeight.w700),
              ),
            ),
            GlyphIcon(AppGlyphs.chevronDown, size: 18, color: scheme.onSurfaceVariant),
          ],
        ),
      ),
    );
  }
}

/// 1:1 复刻原版 Tomato/Ptilo `SegmentedListItem`（容器色跟随原版 `listItemColors`：
/// 昼间 `surfaceBright` / 夜间 `surfaceContainerHigh`，首尾 24dp / 中间 6dp 圆角，2dp 间距）。
class PtiloSegmentedTile extends StatelessWidget {
  const PtiloSegmentedTile({
    super.key,
    required this.index,
    required this.count,
    required this.child,
    this.onTap,
    this.padding = const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
    this.semanticLabel,
  });

  final int index;
  final int count;
  final Widget child;
  final VoidCallback? onTap;
  final EdgeInsetsGeometry padding;
  final String? semanticLabel;

  BorderRadius _radius() {
    if (count <= 1) return BorderRadius.circular(24);
    if (index == 0) {
      return const BorderRadius.vertical(
        top: Radius.circular(24),
        bottom: Radius.circular(6),
      );
    }
    if (index == count - 1) {
      return const BorderRadius.vertical(
        top: Radius.circular(6),
        bottom: Radius.circular(24),
      );
    }
    return BorderRadius.circular(6);
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final isEnergy = Theme.of(context).extension<VenireEnergyTheme>() != null;
    final isDark = scheme.brightness == Brightness.dark;
    final radius = _radius();
    return Padding(
      padding: EdgeInsets.only(bottom: index < count - 1 ? 2 : 0),
      child: M3ECard(
        variant: M3ECardVariant.filled,
        // 原版 `CustomColors.listItemColors`：非黑昼模式用 `surfaceBright`，
        // 黑昼模式才回落 `surfaceContainerHigh`；EnergyUI 下改用中性发丝边框壳体。
        color: isEnergy
            ? (isDark ? const Color(0xFF0D0E10) : Colors.white)
            : (isDark ? scheme.surfaceContainerHigh : scheme.surfaceBright),
        border: isEnergy ? BorderSide(color: scheme.outlineVariant) : null,
        borderRadius: radius,
        elevation: 0,
        padding: padding,
        onPressed: onTap,
        semanticLabel: semanticLabel,
        child: Material(type: MaterialType.transparency, child: child),
      ),
    );
  }
}

/// 统一设置分区详情页头部（支持窄屏返回按钮，对齐原版 `LargeFlexibleTopAppBar` 视觉层次）。
class PtiloSettingsPaneHeader extends StatelessWidget {
  const PtiloSettingsPaneHeader({
    super.key,
    required this.section,
    this.onBack,
    this.trailing,
  });

  final PtiloSettingSection section;
  final VoidCallback? onBack;
  final Widget? trailing;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Padding(
      padding: const EdgeInsets.only(bottom: 14),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (onBack != null) ...[
            IconButton.filledTonal(
              key: const ValueKey('ptilo_settings_detail_back'),
              onPressed: onBack,
              icon: const GlyphIcon(AppGlyphs.arrowBack, size: 18),
              tooltip: '返回分类',
            ),
            const SizedBox(height: 10),
          ],
          Row(
            crossAxisAlignment: CrossAxisAlignment.center,
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      section.titleT,
                      style: Theme.of(context).textTheme.headlineMedium
                          ?.copyWith(fontWeight: FontWeight.w700),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      section.subtitleT,
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: Theme.of(context).textTheme.bodySmall
                          ?.copyWith(color: scheme.onSurfaceVariant),
                    ),
                  ],
                ),
              ),
              if (trailing != null) ...[const SizedBox(width: 8), trailing!],
            ],
          ),
        ],
      ),
    );
  }
}

/// 统一设置卡片容器（1:1 对齐原版 MD3E 无边框 24dp `surfaceContainerHigh` 纯色调容器）。
class PtiloSettingsGroupCard extends StatelessWidget {
  const PtiloSettingsGroupCard({
    super.key,
    required this.title,
    this.subtitle,
    required this.child,
  });

  final String title;
  final String? subtitle;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final isEnergy = Theme.of(context).extension<VenireEnergyTheme>() != null;
    final isDark = scheme.brightness == Brightness.dark;
    return M3ECard(
      variant: M3ECardVariant.filled,
      color: isEnergy
          ? (isDark ? const Color(0xFF0D0E10) : Colors.white)
          : (isDark ? scheme.surfaceContainerHigh : scheme.surfaceBright),
      border: isEnergy ? BorderSide(color: scheme.outlineVariant) : null,
      borderRadius: BorderRadius.circular(24),
      elevation: 0,
      padding: const EdgeInsets.all(16),
      child: Material(
        type: MaterialType.transparency,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              title,
              style: Theme.of(context).textTheme.titleSmall?.copyWith(
                fontWeight: FontWeight.w800,
                color: scheme.primary,
              ),
            ),
            if (subtitle != null && subtitle!.isNotEmpty) ...[
              const SizedBox(height: 2),
              Text(
                subtitle!,
                style: Theme.of(context).textTheme.bodySmall
                    ?.copyWith(color: scheme.onSurfaceVariant),
              ),
            ],
            const SizedBox(height: 12),
            child,
          ],
        ),
      ),
    );
  }
}

/// 原版设置详情页分段标题行（左侧主色加粗标题 + 可选副标题/右侧操作或状态胶囊）。
class PtiloSettingsSectionHeading extends StatelessWidget {
  const PtiloSettingsSectionHeading({
    super.key,
    required this.title,
    this.subtitle,
    this.trailing,
  });

  final String title;
  final String? subtitle;
  final Widget? trailing;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Padding(
      padding: const EdgeInsets.fromLTRB(4, 6, 4, 8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Expanded(
                child: Text(
                  title,
                  style: Theme.of(context).textTheme.titleSmall?.copyWith(
                    color: scheme.primary,
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ),
              if (trailing != null) ...[const SizedBox(width: 8), trailing!],
            ],
          ),
          if (subtitle != null && subtitle!.isNotEmpty) ...[
            const SizedBox(height: 2),
            Text(
              subtitle!,
              style: Theme.of(context).textTheme.bodySmall
                  ?.copyWith(color: scheme.onSurfaceVariant),
            ),
          ],
        ],
      ),
    );
  }
}

/// 1:1 复刻原版 MD3E 连接式胶囊选项组（无边框纯色调，选中态 `primaryContainer` 胶囊，
/// 未选中态 `surfaceContainerHigh`，支持等宽单行或自适应换行）。
class PtiloConnectedPillGroup<T> extends StatelessWidget {
  const PtiloConnectedPillGroup({
    super.key,
    required this.options,
    required this.selectedValue,
    required this.onSelected,
    this.expand = true,
    this.keyPrefix,
  });

  final List<({T value, String label, IconData? icon})> options;
  final T selectedValue;
  final ValueChanged<T> onSelected;
  final bool expand;
  final String? keyPrefix;

  BorderRadius _itemRadius(int index, int count, bool selected) {
    if (selected || count <= 1) return BorderRadius.circular(999);
    if (index == 0) {
      return const BorderRadius.horizontal(
        left: Radius.circular(20),
        right: Radius.circular(8),
      );
    }
    if (index == count - 1) {
      return const BorderRadius.horizontal(
        left: Radius.circular(8),
        right: Radius.circular(20),
      );
    }
    return BorderRadius.circular(8);
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final isEnergy = Theme.of(context).extension<VenireEnergyTheme>() != null;
    if (expand) {
      return ConnectedButtonGroup.singleSelect<T>(
        size: ConnectedButtonSize.s,
        equalWidth: true,
        selected: selectedValue,
        onChanged: onSelected,
        options: [
          for (final opt in options)
            ConnectedButtonOption<T>(
              value: opt.value,
              key: keyPrefix == null
                  ? null
                  : ValueKey('${keyPrefix}_${opt.value}'),
              icon: opt.icon == null ? null : VenireAutoGlyphIcon.fromIconData(opt.icon),
              label: Text(opt.label),
            ),
        ],
      );
    }

    return Wrap(
      spacing: 6,
      runSpacing: 6,
      children: [
        for (var i = 0; i < options.length; i++)
          _PtiloWrapPillItem(
            key: keyPrefix == null
                ? null
                : ValueKey('${keyPrefix}_${options[i].value}'),
            label: options[i].label,
            icon: options[i].icon,
            selected: options[i].value == selectedValue,
            restingRadius: _itemRadius(i, options.length, false),
            isEnergy: isEnergy,
            scheme: scheme,
            onTap: () => onSelected(options[i].value),
          ),
      ],
    );
  }
}

class _PtiloWrapPillItem extends StatefulWidget {
  const _PtiloWrapPillItem({
    super.key,
    required this.label,
    required this.icon,
    required this.selected,
    required this.restingRadius,
    required this.isEnergy,
    required this.scheme,
    required this.onTap,
  });

  final String label;
  final IconData? icon;
  final bool selected;
  final BorderRadius restingRadius;
  final bool isEnergy;
  final ColorScheme scheme;
  final VoidCallback onTap;

  @override
  State<_PtiloWrapPillItem> createState() => _PtiloWrapPillItemState();
}

class _PtiloWrapPillItemState extends State<_PtiloWrapPillItem> {
  bool _hovered = false;
  bool _pressed = false;

  @override
  Widget build(BuildContext context) {
    final scheme = widget.scheme;
    final selected = widget.selected;
    final radius = _pressed
        ? BorderRadius.circular(10)
        : (selected || _hovered)
        ? BorderRadius.circular(999)
        : widget.restingRadius;
    final baseBg = selected
        ? scheme.secondaryContainer
        : (widget.isEnergy
              ? scheme.surfaceContainer
              : scheme.surfaceContainerHigh);
    final fg = selected ? scheme.onSecondaryContainer : scheme.onSurfaceVariant;
    final bg = _hovered
        ? Color.alphaBlend(fg.withValues(alpha: 0.08), baseBg)
        : baseBg;
    final reduceMotion = MediaQuery.disableAnimationsOf(context);

    return MouseRegion(
      cursor: SystemMouseCursors.click,
      onEnter: (_) => setState(() => _hovered = true),
      onExit: (_) => setState(() => _hovered = false),
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTapDown: (_) => setState(() => _pressed = true),
        onTapUp: (_) => setState(() => _pressed = false),
        onTapCancel: () => setState(() => _pressed = false),
        onTap: widget.onTap,
        child: AnimatedContainer(
          duration: reduceMotion ? Duration.zero : VenireMotion.fastEffects,
          curve: VenireMotion.fastSpatialCurve,
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 9),
          decoration: ShapeDecoration(
            color: bg,
            shape: RoundedRectangleBorder(
              borderRadius: radius,
              side: (widget.isEnergy && !selected)
                  ? BorderSide(color: scheme.outlineVariant)
                  : BorderSide.none,
            ),
          ),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              if (widget.icon != null) ...[
                VenireAutoGlyphIcon.fromIconData(widget.icon, size: 15, color: fg),
                const SizedBox(width: 5),
              ],
              Flexible(
                child: Text(
                  widget.label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelMedium?.copyWith(
                    color: fg,
                    fontWeight: selected ? FontWeight.w800 : FontWeight.w600,
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// 1:1 复刻原版 `SegmentedListItem` 开关行（可选左侧图标 + 标题/副标题 + `VenireSwitch`）。
class PtiloSegmentedSwitchTile extends StatelessWidget {
  const PtiloSegmentedSwitchTile({
    super.key,
    required this.index,
    required this.count,
    required this.title,
    this.subtitle,
    this.icon,
    required this.value,
    required this.onChanged,
    this.tileKey,
  });

  final int index;
  final int count;
  final String title;
  final String? subtitle;
  final IconData? icon;
  final bool value;
  final ValueChanged<bool> onChanged;
  final Key? tileKey;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return PtiloSegmentedTile(
      index: index,
      count: count,
      onTap: () => onChanged(!value),
      child: Row(
        key: tileKey,
        children: [
          if (icon != null) ...[
            VenireAutoGlyphIcon.fromIconData(icon, size: 20, color: scheme.onSurfaceVariant),
            const SizedBox(width: 14),
          ],
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  title,
                  style: Theme.of(context).textTheme.titleSmall
                      ?.copyWith(fontWeight: FontWeight.w700),
                ),
                if (subtitle != null && subtitle!.isNotEmpty) ...[
                  const SizedBox(height: 2),
                  Text(
                    subtitle!,
                    style: Theme.of(context).textTheme.bodySmall
                        ?.copyWith(color: scheme.onSurfaceVariant),
                  ),
                ],
              ],
            ),
          ),
          const SizedBox(width: 12),
          VenireSwitch(value: value, onChanged: onChanged, semanticLabel: title),
        ],
      ),
    );
  }
}

/// 1:1 复刻原版 `PtiloExpressiveDialog` 28dp 无边框纯色调弹窗外壳。
class PtiloExpressiveDialogShell extends StatelessWidget {
  const PtiloExpressiveDialogShell({
    super.key,
    required this.title,
    this.subtitle,
    this.badgeText,
    this.leading,
    this.showCloseButton = true,
    this.showHeaderDivider = false,
    this.showFooterDivider = false,
    this.maxWidth = 540,
    this.minHeight = 0,
    required this.child,
    this.footer,
  });

  final String title;
  final String? subtitle;
  final String? badgeText;
  final Widget? leading;
  final bool showCloseButton;
  final bool showHeaderDivider;
  final bool showFooterDivider;
  final double maxWidth;
  final double minHeight;
  final Widget child;
  final Widget? footer;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final energy = Theme.of(context).extension<VenireEnergyTheme>();
    final isEnergy = energy != null;
    final isDark = scheme.brightness == Brightness.dark;
    final energyFamily = VenireEnergyScope.of(context);
    final viewport = MediaQuery.sizeOf(context);
    final effectiveMinHeight =
        minHeight > 0 ? minHeight.clamp(0.0, viewport.height - 96) : 0.0;
    return VenireExpressiveThemeBridge(
      child: Dialog(
        backgroundColor: isEnergy
            ? (isDark ? const Color(0xFF101216) : Colors.white)
            : scheme.surfaceContainerLow,
        surfaceTintColor: Colors.transparent,
        clipBehavior: Clip.antiAlias,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(28),
          side: isEnergy
              ? BorderSide(color: scheme.outlineVariant)
              : BorderSide.none,
        ),
        insetPadding: const EdgeInsets.symmetric(horizontal: 20, vertical: 24),
        child: ConstrainedBox(
          constraints: BoxConstraints(
            maxWidth: maxWidth,
            minHeight: effectiveMinHeight,
            maxHeight: (viewport.height - 48).clamp(480.0, 780.0),
          ),
          child: Column(
            mainAxisSize: effectiveMinHeight > 0
                ? MainAxisSize.max
                : MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (isEnergy)
                Container(
                  height: 2.5,
                  decoration: BoxDecoration(
                    gradient: LinearGradient(
                      colors: [
                        Colors.transparent,
                        energyFamily.topColor,
                        energyFamily.midColor,
                        energyFamily.highlightColor,
                        Colors.transparent,
                      ],
                      stops: const [0.0, 0.18, 0.5, 0.82, 1.0],
                    ),
                  ),
                ),
              Flexible(
                fit: effectiveMinHeight > 0 ? FlexFit.tight : FlexFit.loose,
                child: Padding(
                  padding: EdgeInsets.fromLTRB(
                    22,
                    isEnergy ? 18 : 20,
                    22,
                    18,
                  ),
                  child: Column(
                    mainAxisSize: effectiveMinHeight > 0
                        ? MainAxisSize.max
                        : MainAxisSize.min,
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                Row(
                  crossAxisAlignment: CrossAxisAlignment.center,
                  children: [
                    if (leading != null) ...[
                      leading!,
                      const SizedBox(width: 12),
                    ],
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Wrap(
                            spacing: 8,
                            runSpacing: 4,
                            crossAxisAlignment: WrapCrossAlignment.center,
                            children: [
                              Text(
                                title,
                                style: Theme.of(context).textTheme.titleLarge
                                    ?.copyWith(fontWeight: FontWeight.w800),
                              ),
                              if (badgeText != null && badgeText!.isNotEmpty)
                                Container(
                                  padding: const EdgeInsets.symmetric(
                                    horizontal: 9,
                                    vertical: 3,
                                  ),
                                  decoration: BoxDecoration(
                                    color: scheme.surfaceContainerHighest,
                                    borderRadius: BorderRadius.circular(999),
                                  ),
                                  child: Text(
                                    badgeText!,
                                    style: Theme.of(context)
                                        .textTheme
                                        .labelSmall
                                        ?.copyWith(
                                          color: scheme.onSurfaceVariant,
                                          fontWeight: FontWeight.w700,
                                        ),
                                  ),
                                ),
                            ],
                          ),
                          if (subtitle != null && subtitle!.isNotEmpty) ...[
                            const SizedBox(height: 3),
                            Text(
                              subtitle!,
                              style: Theme.of(context).textTheme.bodySmall
                                  ?.copyWith(color: scheme.onSurfaceVariant),
                            ),
                          ],
                        ],
                      ),
                    ),
                    if (showCloseButton) ...[
                      const SizedBox(width: 8),
                      IconButton.filledTonal(
                        onPressed: () => Navigator.of(context).pop(),
                        icon: const GlyphIcon(AppGlyphs.close, size: 18),
                        tooltip: t.ptilo.close,
                      ),
                    ],
                  ],
                ),
                if (showHeaderDivider) ...[
                  const SizedBox(height: 12),
                  Divider(
                    height: 1,
                    color: scheme.outlineVariant.withValues(alpha: 0.45),
                  ),
                ],
                const SizedBox(height: 14),
                effectiveMinHeight > 0
                    ? Expanded(child: child)
                    : Flexible(child: SingleChildScrollView(child: child)),
                if (footer != null) ...[
                  if (showFooterDivider) ...[
                    const SizedBox(height: 12),
                    Divider(
                      height: 1,
                      color: scheme.outlineVariant.withValues(alpha: 0.45),
                    ),
                  ],
                  const SizedBox(height: 12),
                  footer!,
                ],
              ],
            ),
          ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
