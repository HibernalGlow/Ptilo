import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_quick_review/venire_quick_review.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/dialogs/ptilo_dock_customization_dialog.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_dialogs.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_pages_and_panes.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/features/settings/ptilo_performance_settings.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_browse_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_bookmark_novel_download_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_danmaku_shape_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_pulse_qr_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_reader_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_schema_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_schema_model.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_search_ai_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_spotlight_nav_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_topic_dialogs.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

part 'ptilo_settings_panes_visual_reading.dart';
part 'ptilo_settings_panes_visual_quick_review.dart';
part 'ptilo_settings_panes_visual_nav.dart';
part 'ptilo_settings_panes_visual_theme.dart';

/// 视觉、交互与阅读类 9 个设置详情面板（1:1 复刻原版 CMP 基线 + 全部写入 `PtiloSettingsStore` → 后端）：
/// `cards` / `theme` / `appearance` / `navigation` / `pulseHub` / `reader` / `browse` / `quickReview` / `stackReview`。
class PtiloVisualSettingsDetailPane extends StatefulWidget {
  const PtiloVisualSettingsDetailPane({
    super.key,
    required this.section,
    required this.controller,
    required this.settingsStore,
    required this.sidebarExpanded,
    required this.onToggleSidebarExpanded,
    this.onBack,
  });

  final PtiloSettingSection section;
  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final bool sidebarExpanded;
  final VoidCallback onToggleSidebarExpanded;
  final VoidCallback? onBack;

  @override
  State<PtiloVisualSettingsDetailPane> createState() =>
      _PtiloVisualSettingsDetailPaneState();
}

class _PtiloVisualSettingsDetailPaneState
    extends State<PtiloVisualSettingsDetailPane> {
  int _activeJumpIdx = 0;
  int _navTabIndex = 0;
  String _navTargetPlatform = 'desktop';
  bool _cardsSocialTab = false;
  final List<GlobalKey> _jumpKeys = List.generate(5, (_) => GlobalKey());

  PtiloWorkspaceController get controller => widget.controller;
  PtiloSettingsStore get settingsStore => widget.settingsStore;
  bool get sidebarExpanded => widget.sidebarExpanded;
  VoidCallback get onToggleSidebarExpanded => widget.onToggleSidebarExpanded;

  @override
  void didUpdateWidget(covariant PtiloVisualSettingsDetailPane oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.section != widget.section) {
      _activeJumpIdx = 0;
    }
  }

  void _jumpTo(int idx, List<PtiloSettingJumpSection> sections) {
    setState(() => _activeJumpIdx = idx);
    final ctx = sections[idx].key.currentContext;
    if (ctx != null) {
      Scrollable.ensureVisible(
        ctx,
        duration: VenireMotion.defaultEffects,
        curve: VenireMotion.standardSpatialCurve,
      );
    }
  }

  List<PtiloSettingJumpSection> _jumpSectionsFor(BuildContext context) {
    return switch (widget.section) {
      PtiloSettingSection.cards => [
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '裁剪比例与密度', 'Aspect & Density'),
          icon: Icons.grid_view_rounded,
          key: _jumpKeys[0],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '信息叠层与轮播', 'Overlay & Carousel'),
          icon: Icons.layers_rounded,
          key: _jumpKeys[1],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '推荐画师展示', 'Recommended Artists'),
          icon: Icons.people_rounded,
          key: _jumpKeys[2],
        ),
      ],
      PtiloSettingSection.theme => [
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '实时主题预览', 'Live Theme Preview'),
          icon: Icons.palette_rounded,
          key: _jumpKeys[0],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '主题预设管理', 'Theme Presets'),
          icon: Icons.auto_awesome_rounded,
          key: _jumpKeys[1],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '明暗与基础色彩', 'Light/Dark & Contrast'),
          icon: Icons.contrast_rounded,
          key: _jumpKeys[2],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '动态配色引擎', 'Palette Engine'),
          icon: Icons.tune_rounded,
          key: _jumpKeys[3],
        ),
      ],
      PtiloSettingSection.appearance => [
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '界面语言', 'Language'),
          icon: Icons.language_rounded,
          key: _jumpKeys[0],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '作品详情展开方式', 'Detail Presentation'),
          icon: Icons.view_sidebar_rounded,
          key: _jumpKeys[1],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '缩略图底栏外观', 'Thumbnail Bar'),
          icon: Icons.view_carousel_rounded,
          key: _jumpKeys[2],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '弹幕数据源', 'Danmaku Sources'),
          icon: Icons.subtitles_rounded,
          key: _jumpKeys[3],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, 'Expressive 形状', 'Expressive Shapes'),
          icon: Icons.interests_rounded,
          key: _jumpKeys[4],
        ),
      ],
      PtiloSettingSection.pulseHub => [
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '应用内通知', 'In-App Notifications'),
          icon: Icons.bolt_rounded,
          key: _jumpKeys[0],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '脉搏信息中枢', 'Pulse Hub'),
          icon: Icons.monitor_heart_rounded,
          key: _jumpKeys[1],
        ),
      ],
      PtiloSettingSection.reader => [
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '多图阅读与翻页', 'Image & Comic Reader'),
          icon: Icons.menu_book_rounded,
          key: _jumpKeys[0],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '小说阅读器', 'Novel Reader'),
          icon: Icons.article_rounded,
          key: _jumpKeys[1],
        ),
      ],
      PtiloSettingSection.browse => [
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '足迹、收藏与关注', 'History & Bookmarks'),
          icon: Icons.favorite_rounded,
          key: _jumpKeys[0],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '已收藏作品过滤', 'Bookmarked Filter'),
          icon: Icons.filter_alt_rounded,
          key: _jumpKeys[1],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '瀑布流断点记忆', 'Feed Checkpoint'),
          icon: Icons.bookmark_added_rounded,
          key: _jumpKeys[2],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '小说与评论过滤', 'Novel & Comments'),
          icon: Icons.forum_rounded,
          key: _jumpKeys[3],
        ),
      ],
      PtiloSettingSection.quickReview => [
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '浏览与交互', 'Layout & Interaction'),
          icon: Icons.grid_view_rounded,
          key: _jumpKeys[0],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '作品来源与已读过滤', 'Source & Read Filter'),
          icon: Icons.bolt_rounded,
          key: _jumpKeys[1],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '批次数量', 'Batch Size'),
          icon: Icons.refresh_rounded,
          key: _jumpKeys[2],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '修复已读记录', 'Reset Read Records'),
          icon: Icons.restore_rounded,
          key: _jumpKeys[3],
        ),
      ],
      _ => const <PtiloSettingJumpSection>[],
    };
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final jumpSections = _jumpSectionsFor(context);

    final children = switch (widget.section) {
      PtiloSettingSection.cards => _buildCardsPane(context),
      PtiloSettingSection.theme => _buildThemePane(context),
      PtiloSettingSection.appearance => [
        ..._buildAppearancePane(context),
        PtiloPerformanceSettings(store: settingsStore),
      ],
      PtiloSettingSection.navigation => _buildNavigationPane(
        context,
        navTabIndex: _navTabIndex,
        onNavTabChanged: (v) => setState(() => _navTabIndex = v),
        targetPlatform: _navTargetPlatform,
        onTargetPlatformChanged: (v) => setState(() => _navTargetPlatform = v),
      ),
      PtiloSettingSection.pulseHub => _buildPulseHubPane(context),
      PtiloSettingSection.reader => _buildReaderPane(context),
      PtiloSettingSection.browse => _buildBrowsePane(context),
      PtiloSettingSection.quickReview => _buildQuickReviewPane(context),
      PtiloSettingSection.stackReview => _buildStackReviewPane(context),
      _ => const <Widget>[],
    };

    return VenireExpressiveThemeBridge(
      child: Material(
        color: ptiloSettingsPaneBackground(scheme),
        child: ListView(
          key: ValueKey('settings_pane_${widget.section.name}'),
          restorationId: 'section_${widget.section.name}_scroll',
          padding: const EdgeInsets.fromLTRB(22, 20, 22, 110),
          children: [
            PtiloSettingsPaneHeader(
              section: widget.section,
              onBack: widget.onBack,
            ),
            if (jumpSections.isNotEmpty) ...[
              PtiloSettingSectionJumpPill(
                sections: jumpSections,
                activeIndex: _activeJumpIdx.clamp(0, jumpSections.length - 1),
                onSelect: (idx) => _jumpTo(idx, jumpSections),
              ),
              const SizedBox(height: 14),
            ],
            for (final w in children) ...[w, const SizedBox(height: 14)],
            PtiloSchemaSettingsSection(
              title: t.ptilo.section_title_full_advanced_fields(
                ph1: widget.section.titleT,
              ),
              fields: ptiloSettingFieldsForSection(widget.section.name),
              settingsStore: settingsStore,
            ),
          ],
        ),
      ),
    );
  }

  List<Widget> _buildCardsPane(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final showTitle = settingsStore.boolValue('cards.cardShowTitle', true);
    final showAuthor = settingsStore.boolValue('cards.cardShowAuthor', true);
    final showTags = settingsStore.boolValue('cards.cardShowTags', false);
    final showQuickDl = settingsStore.boolValue(
      'cards.cardShowQuickDownload',
      true,
    );
    final minWidthDp = settingsStore.intValue('cards.cardMinWidthDp', 210);
    final cornerRadiusDp = settingsStore.intValue(
      'cards.cardCornerRadiusDp',
      18,
    );
    final overlayOpacity = settingsStore.doubleValue(
      'cards.cardOverlayOpacity',
      0.62,
    );
    final titleMaxLines = settingsStore.intValue('cards.cardTitleMaxLines', 1);
    final artistPreviewCount = settingsStore.intValue(
      'cards.recommendedArtistPreviewCount',
      6,
    );
    bool flag(String k, bool d) => settingsStore.boolValue('cards.$k', d);
    final maxTags = settingsStore.intValue('cards.cardMaxVisibleTags', 3);
    final borderDp = settingsStore.intValue('cards.cardBorderWidthDp', 0);
    final elevationDp = settingsStore.intValue('cards.cardElevationDp', 1);
    final extraToggles = <(String, IconData, String, String, bool)>[
      (
        'cardShowAuthorAvatar',
        Icons.account_circle_outlined,
        '显示画师头像',
        'Show Artist Avatar',
        true,
      ),
      (
        'cardShowBookmarks',
        Icons.favorite_border_rounded,
        '显示收藏数',
        'Show Bookmark Count',
        true,
      ),
      (
        'cardCompactBookmarkCount',
        Icons.short_text_rounded,
        '收藏数缩写（1.2k）',
        'Compact Bookmark Count (1.2k)',
        false,
      ),
      (
        'cardShowRankBadge',
        Icons.emoji_events_outlined,
        '排名角标',
        'Rank Badge',
        true,
      ),
      (
        'cardShowPageBadge',
        Icons.collections_outlined,
        '页数角标',
        'Page Count Badge',
        true,
      ),
      (
        'cardShowAiBadge',
        Icons.auto_awesome_outlined,
        'AI 角标',
        'AI Badge',
        true,
      ),
      (
        'cardShowR18Badge',
        Icons.no_adult_content_outlined,
        'R-18 角标',
        'R-18 Badge',
        true,
      ),
    ];

    return [
      KeyedSubtree(
        key: _jumpKeys[0],
        child: PtiloSettingsSectionHeading(
          title: ptiloL10n(context, '插画卡片显示自定义', 'Illustration Card Display'),
          trailing: TextButton(
            key: const ValueKey('settings_open_card_customize_dialog'),
            onPressed: () => showPtiloCardCustomizeDialog(
              context,
              controller,
              settingsStore,
            ),
            child: Text(
              ptiloL10n(context, '打开卡片预览弹窗', 'Open Card Preview Dialog'),
            ),
          ),
        ),
      ),
      M3ECard(
        variant: M3ECardVariant.filled,
        color: ptiloSettingsCardBackground(scheme),
        borderRadius: BorderRadius.circular(24),
        elevation: 0,
        padding: const EdgeInsets.all(16),
        child: Material(
          type: MaterialType.transparency,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Icon(
                    Icons.grid_view_rounded,
                    size: 16,
                    color: scheme.primary,
                  ),
                  const SizedBox(width: 6),
                  Text(
                    ptiloL10n(context, '图片裁剪比例', 'Image Aspect Ratio'),
                    style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
                  ),
                ],
              ),
              const SizedBox(height: 8),
              PtiloConnectedPillGroup<PtiloCardAspectMode>(
                keyPrefix: 'cards_aspect',
                selectedValue: controller.cardAspectMode,
                onSelected: (aspect) {
                  controller.setCardAspectMode(aspect);
                  settingsStore.setValue('cards.cardAspectMode', aspect.name);
                },
                options: [
                  (
                    value: PtiloCardAspectMode.masonry,
                    label: ptiloL10n(context, '瀑布流原比例', 'Masonry'),
                    icon: null,
                  ),
                  (
                    value: PtiloCardAspectMode.square,
                    label: ptiloL10n(context, '1:1 方形', '1:1 Square'),
                    icon: null,
                  ),
                  (
                    value: PtiloCardAspectMode.portrait,
                    label: ptiloL10n(context, '3:4 竖图', '3:4 Portrait'),
                    icon: null,
                  ),
                  (
                    value: PtiloCardAspectMode.landscape,
                    label: ptiloL10n(context, '4:3 横图', '4:3 Landscape'),
                    icon: null,
                  ),
                ],
              ),
              const SizedBox(height: 14),
              PtiloLabeledSliderRow(
                label: ptiloL10n(
                  context,
                  '卡片最小列宽（密度）',
                  'Min Column Width (Density)',
                ),
                valueText: '$minWidthDp dp',
                value: minWidthDp.toDouble(),
                min: 140,
                max: 320,
                divisions: 18,
                trailingIcon: Icons.grid_view_rounded,
                onChanged: (v) {
                  final next = v.round();
                  settingsStore.setValue('cards.cardMinWidthDp', next);
                  final offset = next <= 170
                      ? 2
                      : (next <= 200 ? 1 : (next <= 240 ? 0 : -1));
                  controller.setDensityOffset(offset);
                  settingsStore.setValue('cards.densityOffset', offset);
                },
              ),
              const SizedBox(height: 12),
              Text(
                ptiloL10n(context, '卡片信息样式', 'Card Information Style'),
                style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 2),
              Text(
                ptiloL10n(
                  context,
                  '两种布局使用同一样式，分别保存设置。',
                  'Both layouts support the same styles, saved independently.',
                ),
                style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
              const SizedBox(height: 8),
              PtiloConnectedPillGroup<bool>(
                keyPrefix: 'cards_layout_kind',
                selectedValue: _cardsSocialTab,
                onSelected: (v) {
                  setState(() => _cardsSocialTab = v);
                  final mode = v
                      ? PtiloFeedLayoutMode.stream
                      : PtiloFeedLayoutMode.masonry;
                  controller.setLayoutMode(mode);
                  settingsStore.setValue('cards.feedLayoutMode', mode.name);
                },
                options: [
                  (value: false, label: t.ptilo.waterfall, icon: null),
                  (
                    value: true,
                    label: ptiloL10n(context, '社交信息流', 'Social Feed'),
                    icon: null,
                  ),
                ],
              ),
              const SizedBox(height: 8),
              PtiloConnectedPillGroup<PtiloCardInfoStyle>(
                keyPrefix: 'cards_info_style',
                selectedValue: controller.cardInfoStyle,
                onSelected: (style) {
                  controller.setCardInfoStyle(style);
                  settingsStore.setValue('cards.cardInfoStyle', style.name);
                },
                options: [
                  (
                    value: PtiloCardInfoStyle.below,
                    label: ptiloL10n(context, '图下信息栏', 'Below Image'),
                    icon: null,
                  ),
                  (
                    value: PtiloCardInfoStyle.overlay,
                    label: ptiloL10n(context, '图片叠层', 'Image Overlay'),
                    icon: null,
                  ),
                  (
                    value: PtiloCardInfoStyle.minimal,
                    label: ptiloL10n(context, '纯图', 'Pure Image'),
                    icon: null,
                  ),
                ],
              ),
              const SizedBox(height: 14),
              PtiloLiveArtworkPreviewCard(
                infoStyle: controller.cardInfoStyle,
                aspectMode: controller.cardAspectMode,
                cornerRadius: cornerRadiusDp.toDouble(),
                overlayOpacity: overlayOpacity,
                showTitle: showTitle,
                titleMaxLines: titleMaxLines,
                showTags: showTags,
                showAuthor: showAuthor,
                showBadges: true,
                showBookmarks: true,
                height: 162,
              ),
            ],
          ),
        ),
      ),
      KeyedSubtree(
        key: _jumpKeys[1],
        child: PtiloSettingsSectionHeading(
          title: t.ptilo.card_info_overlay_multi_image_carousel,
          subtitle: t
              .ptilo
              .aligned_with_original_ptilocardssettingspane_overlay_bottom_bar_pure_image,
        ),
      ),
      Column(
        children: [
          PtiloSegmentedSwitchTile(
            index: 0,
            count: 5,
            icon: Icons.view_carousel_rounded,
            title: t.ptilo.waterfall_multi_image_carousel_espresso_carousel,
            value: controller.masonryMultiImageCarousel,
            onChanged: (v) {
              controller.setMasonryMultiImageCarousel(v);
              settingsStore.setValue('cards.multiImageCarousel', v);
            },
          ),
          PtiloSegmentedSwitchTile(
            index: 1,
            count: 5,
            icon: Icons.touch_app_rounded,
            title: ptiloL10n(context, '卡片拖动跟随动效', 'Card Drag Follow Motion'),
            subtitle: ptiloL10n(
              context,
              '关闭后卡片不再随指针拖动缩放位移，点击进详情不受影响',
              'Off: cards stop swelling and following the pointer; tap still opens detail',
            ),
            value: controller.cardDragFollow,
            onChanged: (v) {
              controller.setCardDragFollow(v);
              settingsStore.setValue('cards.cardDragFollow', v);
            },
          ),
          PtiloSegmentedSwitchTile(
            index: 2,
            count: 5,
            icon: Icons.title_rounded,
            title: t.ptilo.show_artwork_title,
            value: showTitle,
            onChanged: (v) => settingsStore.setValue('cards.cardShowTitle', v),
          ),
          PtiloSegmentedSwitchTile(
            index: 3,
            count: 5,
            icon: Icons.person_outline_rounded,
            title: t.ptilo.show_artist_name,
            value: showAuthor,
            onChanged: (v) => settingsStore.setValue('cards.cardShowAuthor', v),
          ),
          PtiloSegmentedSwitchTile(
            index: 4,
            count: 5,
            icon: Icons.download_rounded,
            title: t.ptilo.quick_download_button_at_the_card_s_top_right,
            value: showQuickDl,
            onChanged: (v) =>
                settingsStore.setValue('cards.cardShowQuickDownload', v),
          ),
        ],
      ),
      PtiloSettingsSectionHeading(
        title: ptiloL10n(context, '信息与角标细项', 'Info & Badge Details'),
      ),
      Column(
        children: [
          for (final (i, e) in extraToggles.indexed)
            PtiloSegmentedSwitchTile(
              index: i,
              count: extraToggles.length,
              icon: e.$2,
              title: ptiloL10n(context, e.$3, e.$4),
              value: flag(e.$1, e.$5),
              onChanged: (v) => settingsStore.setValue('cards.${e.$1}', v),
            ),
        ],
      ),
      PtiloSettingsGroupCard(
        title: ptiloL10n(context, '标签数量与卡片质感', 'Tags & Card Surface'),
        child: Column(
          children: [
            PtiloLabeledSliderRow(
              label: ptiloL10n(context, '最多显示标签数', 'Max Visible Tags'),
              valueText: '$maxTags',
              value: maxTags.clamp(1, 8).toDouble(),
              min: 1,
              max: 8,
              divisions: 7,
              onChanged: (v) =>
                  settingsStore.setValue('cards.cardMaxVisibleTags', v.round()),
            ),
            const SizedBox(height: 8),
            PtiloLabeledSliderRow(
              label: ptiloL10n(context, '边框宽度', 'Border Width'),
              valueText: '$borderDp dp',
              value: borderDp.clamp(0, 4).toDouble(),
              min: 0,
              max: 4,
              divisions: 4,
              onChanged: (v) =>
                  settingsStore.setValue('cards.cardBorderWidthDp', v.round()),
            ),
            const SizedBox(height: 8),
            PtiloLabeledSliderRow(
              label: ptiloL10n(context, '阴影高度', 'Elevation'),
              valueText: '$elevationDp dp',
              value: elevationDp.clamp(0, 12).toDouble(),
              min: 0,
              max: 12,
              divisions: 12,
              onChanged: (v) =>
                  settingsStore.setValue('cards.cardElevationDp', v.round()),
            ),
          ],
        ),
      ),
      KeyedSubtree(
        key: _jumpKeys[2],
        child: PtiloSettingsGroupCard(
          title: ptiloL10n(
            context,
            '推荐画师预览数量与画框圆角',
            'Recommended Artists & Corner Radius',
          ),
          child: Column(
            children: [
              PtiloLabeledSliderRow(
                label: ptiloL10n(
                  context,
                  '每位推荐画师展示作品数',
                  'Preview Artworks per Artist',
                ),
                valueText: '$artistPreviewCount',
                value: artistPreviewCount.toDouble(),
                min: 1,
                max: 12,
                divisions: 11,
                onChanged: (v) => settingsStore.setValue(
                  'cards.recommendedArtistPreviewCount',
                  v.round(),
                ),
              ),
              const SizedBox(height: 8),
              PtiloLabeledSliderRow(
                label: ptiloL10n(context, '画框圆角半径', 'Card Corner Radius'),
                valueText: '$cornerRadiusDp dp',
                value: cornerRadiusDp.toDouble(),
                min: 4,
                max: 32,
                divisions: 14,
                onChanged: (v) => settingsStore.setValue(
                  'cards.cardCornerRadiusDp',
                  v.round(),
                ),
              ),
            ],
          ),
        ),
      ),
      PtiloSpotlightPreviewStage(settingsStore: settingsStore),
    ];
  }
}
