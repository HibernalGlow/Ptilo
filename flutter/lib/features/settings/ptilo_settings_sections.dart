import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

part 'ptilo_settings_search_index.dart';
part 'ptilo_expressive_dialog_shell.dart';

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
