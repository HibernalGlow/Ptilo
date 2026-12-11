import 'package:flutter/material.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_quick_review/venire_quick_review.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import 'package:ptilo_flutter/features/detail/ptilo_detail_live_settings_sheet.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_toolbar_config.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_dock_customization_dialog.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_dialogs.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_pages_and_panes.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_control_dial.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_presentation.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_virtual_top_bar_settings_page.dart';
import 'package:ptilo_flutter/features/settings/ptilo_performance_settings.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_browse_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_bookmark_novel_download_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_danmaku_shape_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_outline_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_pulse_qr_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_reader_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_refresh_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_schema_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_schema_model.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_search_ai_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_spotlight_nav_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/core/ptilo_window_chrome.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_window_chrome.dart';
import 'package:venire_window_chrome/venire_window_chrome.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_topic_dialogs.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

part 'ptilo_settings_panes_visual_reading.dart';
part 'ptilo_settings_panes_visual_quick_review.dart';
part 'ptilo_settings_panes_visual_nav.dart';
part 'ptilo_settings_panes_visual_theme.dart';
part 'ptilo_settings_panes_visual_theme_dock.dart';
part 'ptilo_settings_panes_visual_appearance.dart';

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
  int _navTabIndex = 0;
  String _navTargetPlatform = 'desktop';
  bool _cardsSocialTab = false;
  final List<GlobalKey> _jumpKeys = List.generate(5, (_) => GlobalKey());

  /// 桌面标题栏档位：从设置表读初值，切换时写回并立即应用到窗口。
  late VenireTitleBarStyle _titleBarStyle =
      resolveVenireTitleBarStyle(
        transparent: settingsStore.boolValue(
          ptiloTransparentTitleBarKey,
          false,
        ),
        fused: settingsStore.boolValue(
          ptiloTransparentTitleBarFusedKey,
          false,
        ),
      );

  Future<void> _setTitleBarStyle(VenireTitleBarStyle style) async {
    if (style == _titleBarStyle) return;
    setState(() => _titleBarStyle = style);
    await VenireWindowChrome.apply(style);
    await persistPtiloTitleBarStyle(
      style,
      setValue: (key, value) => settingsStore.setValue(key, value),
    );
  }

  PtiloWorkspaceController get controller => widget.controller;
  PtiloSettingsStore get settingsStore => widget.settingsStore;
  bool get sidebarExpanded => widget.sidebarExpanded;
  VoidCallback get onToggleSidebarExpanded => widget.onToggleSidebarExpanded;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final declaredSections = ptiloSettingSubsectionsFor(context, widget.section);

    final children = switch (widget.section) {
      PtiloSettingSection.cards => _buildCardsPane(context),
      PtiloSettingSection.theme => _buildThemePane(context),
      PtiloSettingSection.appearance => [
        ..._buildAppearancePane(context),
        ...buildPtiloWindowChromeSettings(
          context: context,
          settingsStore: settingsStore,
          current: _titleBarStyle,
          onChanged: _setTitleBarStyle,
        ),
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
      child: PtiloSettingsDetailScrollScaffold(
        section: widget.section,
        scrollViewKey: ValueKey('settings_pane_${widget.section.name}'),
        restorationId: 'section_${widget.section.name}_scroll',
        backgroundColor: ptiloSettingsPaneBackground(scheme),
        anchorKeys: _jumpKeys,
        declaredSections: declaredSections,
        header: PtiloSettingsPaneHeader(
          section: widget.section,
          onBack: widget.onBack,
        ),
        schemaSection: PtiloSchemaSettingsSection(
          title: t.ptilo.section_title_full_advanced_fields(
            ph1: widget.section.titleT,
          ),
          fields: ptiloSettingFieldsForSection(widget.section.name),
          settingsStore: settingsStore,
        ),
        children: children,
      ),
    );
  }

  List<Widget> _buildCardsPane(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final showTitle = settingsStore.boolValue('cards.cardShowTitle', true);
    final showAuthor = settingsStore.boolValue('cards.cardShowAuthor', true);
    final tagDisplayMode = PtiloCardTagDisplayMode.fromStore(settingsStore);
    final showTags = tagDisplayMode != PtiloCardTagDisplayMode.off;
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
          trailing: FilledButton.tonalIcon(
            key: const ValueKey('settings_open_card_customize_dialog'),
            onPressed: () => showPtiloCardCustomizeDialog(
              context,
              controller,
              settingsStore,
            ),
            icon: const GlyphIcon(AppGlyphs.eye, fill: 1.0, size: 16),
            label: Text(
              ptiloL10n(context, '卡片预览弹窗', 'Card Preview'),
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
                  GlyphIcon(AppGlyphs.dashboard, fill: 1.0, size: 16, color: scheme.primary),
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
                tagDisplayMode: tagDisplayMode,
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
          subtitle: ptiloL10n(
            context,
            '自定义卡片信息叠层、画师署名、角标与多图自动轮播',
            'Customize card overlays, artist credits, badges, and multi-image carousel',
          ),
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
        title: ptiloL10n(context, '标签显示与卡片质感', 'Tags & Card Surface'),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              ptiloL10n(context, '瀑布流与信息流标签显示', 'Card Tag Display'),
              style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w700),
            ),
            const SizedBox(height: 6),
            PtiloConnectedPillGroup<PtiloCardTagDisplayMode>(
              keyPrefix: 'cards_tag_display_mode',
              selectedValue: tagDisplayMode,
              onSelected: (mode) =>
                  savePtiloCardTagDisplayMode(settingsStore, mode),
              options: [
                (
                  value: PtiloCardTagDisplayMode.off,
                  label: ptiloL10n(context, '不显示', 'Off'),
                  icon: null,
                ),
                (
                  value: PtiloCardTagDisplayMode.favoritesOnly,
                  label: ptiloL10n(context, '仅已收藏', 'Favorites Only'),
                  icon: null,
                ),
                (
                  value: PtiloCardTagDisplayMode.all,
                  label: ptiloL10n(context, '全部标签', 'All Tags'),
                  icon: null,
                ),
              ],
            ),
            const SizedBox(height: 12),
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
      VenireSettingsWideSlot(child: PtiloSpotlightPreviewStage(settingsStore: settingsStore)),
    ];
  }
}
