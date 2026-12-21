import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/dialogs/ptilo_dock_customization_dialog.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/settings/ptilo_settings_extra_dialog_parts.dart' show showPtiloThumbnailBarCustomizeDialog;

/// 1:1 对齐 `61_dialog_card_customize` (`PtiloCardCustomizeDialog.kt`)：
/// 卡片信息样式、实时样张、叠层不透明度滑块、标题行数与元素开关。
Future<void> showPtiloCardCustomizeDialog(
  BuildContext context,
  PtiloWorkspaceController controller,
  PtiloSettingsStore store,
) {
  return showVenireOverlay<void>(
    context: context,
    builder: (context) => ListenableBuilder(
      listenable: Listenable.merge([controller, store]),
      builder: (context, _) {
        final scheme = Theme.of(context).colorScheme;
        final tt = Theme.of(context).textTheme;
        final isSocial = controller.layoutMode == PtiloFeedLayoutMode.stream;
        final opacity = store.doubleValue('cards.cardOverlayOpacity', 0.62);
        final showTitle = store.boolValue('cards.cardShowTitle', true);
        final booruTitleMode = PtiloBooruTitleMode.fromStore(store);
        final preferSampleThumbnail = store.boolValue(
          'cards.preferSampleThumbnail',
          false,
        );
        final titleMaxLines = store.intValue('cards.cardTitleMaxLines', 2);
        final tagDisplayMode = PtiloCardTagDisplayMode.fromStore(store);
        final showAuthor = store.boolValue('cards.cardShowAuthor', true);
        final showBadges = store.boolValue('cards.cardShowBadges', true);
        final showBookmarks = store.boolValue('cards.cardShowBookmarks', true);
        final horizontalMode = store.boolValue(
          isSocial
              ? 'cards.socialHorizontalMode'
              : 'cards.masonryHorizontalMode',
          false,
        );

        return PtiloExpressiveDialogShell(
          key: const ValueKey('ptilo_card_customize_dialog'),
          title: ptiloL10n(
            context,
            '画框与插画卡片精细自定义',
            'Frame & Card Customization',
          ),
          showCloseButton: false,
          maxWidth: 560,
          footer: Row(
            mainAxisAlignment: MainAxisAlignment.end,
            children: [
              TextButton(
                onPressed: () {
                  controller.setCardAspectMode(PtiloCardAspectMode.masonry);
                  controller.setCardInfoStyle(PtiloCardInfoStyle.overlay);
                  controller.setLayoutMode(PtiloFeedLayoutMode.masonry);
                  store.setValue('cards.cardOverlayOpacity', 0.62);
                  store.setValue('cards.cardShowTitle', true);
                  store.setValue(
                    'cards.booruTitleMode',
                    PtiloBooruTitleMode.semantic.storageValue,
                  );
                  store.setValue('cards.preferSampleThumbnail', false);
                  store.setValue('cards.cardTitleMaxLines', 2);
                  savePtiloCardTagDisplayMode(
                    store,
                    PtiloCardTagDisplayMode.off,
                  );
                  store.setValue('cards.cardShowAuthor', true);
                  store.setValue('cards.cardShowBadges', true);
                  store.setValue('cards.cardShowBookmarks', true);
                  store.setValue('cards.cardCornerRadiusDp', 18);
                  store.setValue('cards.masonryHorizontalMode', false);
                  store.setValue('cards.socialHorizontalMode', false);
                },
                child: Text(
                  ptiloSettingTranslations(context).ptilo.restore_defaults,
                ),
              ),
              const SizedBox(width: 8),
              FilledButton(
                onPressed: () => Navigator.of(context).pop(),
                child: Text(t.ptilo.done),
              ),
            ],
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                ptiloL10n(context, '卡片信息样式', 'Card Info Style'),
                style: tt.labelLarge?.copyWith(
                  color: scheme.primary,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 2),
              Text(
                ptiloL10n(
                  context,
                  '两种布局使用同一套样式，分别保存设置。',
                  'Both layouts support the same styles, saved independently.',
                ),
                style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
              const SizedBox(height: 10),
              PtiloConnectedPillGroup<bool>(
                keyPrefix: 'dlg_card_layout',
                selectedValue: isSocial,
                onSelected: (v) {
                  final mode = v
                      ? PtiloFeedLayoutMode.stream
                      : PtiloFeedLayoutMode.masonry;
                  controller.setLayoutMode(mode);
                  store.setValue('cards.feedLayoutMode', mode.name);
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
                keyPrefix: 'dlg_card_info_style',
                selectedValue: controller.cardInfoStyle,
                onSelected: (s) {
                  controller.setCardInfoStyle(s);
                  store.setValue('cards.cardInfoStyle', s.name);
                },
                options: [
                  (
                    value: PtiloCardInfoStyle.below,
                    label: ptiloL10n(context, '图下信息栏', 'Below Image'),
                    icon: null,
                  ),
                  (
                    value: PtiloCardInfoStyle.overlay,
                    label: ptiloL10n(context, '图片叠层', 'Overlay'),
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
              PtiloRealArtworkPreviewCard(
                store: store,
                infoStyle: controller.cardInfoStyle,
                aspectMode: controller.cardAspectMode,
                maxWidth: 300,
                height: 196,
              ),
              const SizedBox(height: 14),
              PtiloLabeledSliderRow(
                label:
                    '${ptiloL10n(context, '叠层不透明度', 'Overlay Opacity')} · ${(opacity * 100).round()}%',
                valueText: '',
                value: opacity,
                min: 0.25,
                max: 0.90,
                divisions: 13,
                onChanged: (v) => store.setValue('cards.cardOverlayOpacity', v),
              ),
              const SizedBox(height: 8),
              PtiloSegmentedSwitchTile(
                index: 0,
                count: 8,
                title: ptiloL10n(context, '作品标题', 'Artwork Title'),
                value: showTitle,
                onChanged: (v) => store.setValue('cards.cardShowTitle', v),
              ),
              PtiloSegmentedTile(
                index: 1,
                count: 8,
                child: Row(
                  children: [
                    Expanded(
                      child: Text(
                        ptiloL10n(context, 'Booru 标题', 'Booru Title'),
                        style: tt.titleSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                    for (final opt in [
                      (
                        mode: PtiloBooruTitleMode.semantic,
                        key: const ValueKey('dlg_booru_title_semantic'),
                        label: ptiloL10n(context, '角色 / 原作', 'Character'),
                      ),
                      (
                        mode: PtiloBooruTitleMode.hidden,
                        key: const ValueKey('dlg_booru_title_hidden'),
                        label: ptiloL10n(context, '不显示', 'Hide'),
                      ),
                    ])
                      Padding(
                        padding: const EdgeInsets.only(left: 6),
                        child: InkWell(
                          key: opt.key,
                          borderRadius: BorderRadius.circular(999),
                          onTap: () => store.setValue(
                            'cards.booruTitleMode',
                            opt.mode.storageValue,
                          ),
                          child: Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 10,
                              vertical: 6,
                            ),
                            decoration: BoxDecoration(
                              color: booruTitleMode == opt.mode
                                  ? scheme.primaryContainer
                                  : Colors.transparent,
                              borderRadius: BorderRadius.circular(999),
                            ),
                            child: Text(
                              opt.label,
                              style: tt.labelMedium?.copyWith(
                                fontWeight: booruTitleMode == opt.mode
                                    ? FontWeight.w800
                                    : FontWeight.w600,
                                color: booruTitleMode == opt.mode
                                    ? scheme.onPrimaryContainer
                                    : scheme.onSurface,
                              ),
                            ),
                          ),
                        ),
                      ),
                  ],
                ),
              ),
              PtiloSegmentedSwitchTile(
                index: 2,
                count: 8,
                title: ptiloL10n(context, '高清缩略图 (Sample)', 'HD Thumbnails (Sample)'),
                subtitle: ptiloL10n(
                  context,
                  '默认加载轻量预览图（Danbooru 自动取 720p WebP）；开启后优先加载 Sample 大图',
                  'Defaults to fast previews (720p WebP on Danbooru); enable for larger Sample thumbnails',
                ),
                value: preferSampleThumbnail,
                onChanged: (v) =>
                    store.setValue('cards.preferSampleThumbnail', v),
              ),
              PtiloSegmentedTile(
                index: 3,
                count: 8,
                child: Row(
                  children: [
                    Expanded(
                      child: Text(
                        ptiloL10n(context, '标题最大行数', 'Title Max Lines'),
                        style: tt.titleSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                    for (final lines in const [1, 2, 3])
                      Padding(
                        padding: const EdgeInsets.only(left: 6),
                        child: InkWell(
                          borderRadius: BorderRadius.circular(999),
                          onTap: () =>
                              store.setValue('cards.cardTitleMaxLines', lines),
                          child: Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 12,
                              vertical: 6,
                            ),
                            decoration: BoxDecoration(
                              color: titleMaxLines == lines
                                  ? scheme.primaryContainer
                                  : Colors.transparent,
                              borderRadius: BorderRadius.circular(999),
                            ),
                            child: Text(
                              '$lines ${ptiloL10n(context, '行', 'L')}',
                              style: tt.labelMedium?.copyWith(
                                fontWeight: titleMaxLines == lines
                                    ? FontWeight.w800
                                    : FontWeight.w600,
                                color: titleMaxLines == lines
                                    ? scheme.onPrimaryContainer
                                    : scheme.onSurface,
                              ),
                            ),
                          ),
                        ),
                      ),
                  ],
                ),
              ),
              PtiloSegmentedTile(
                index: 4,
                count: 8,
                child: Row(
                  children: [
                    Expanded(
                      child: Text(
                        ptiloL10n(context, '作品标签', 'Artwork Tags'),
                        style: tt.titleSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                    for (final opt in [
                      (
                        mode: PtiloCardTagDisplayMode.off,
                        label: ptiloL10n(context, '不显示', 'Off'),
                      ),
                      (
                        mode: PtiloCardTagDisplayMode.favoritesOnly,
                        label: ptiloL10n(context, '仅已收藏', 'Favorites'),
                      ),
                      (
                        mode: PtiloCardTagDisplayMode.all,
                        label: ptiloL10n(context, '全部', 'All'),
                      ),
                    ])
                      Padding(
                        padding: const EdgeInsets.only(left: 6),
                        child: InkWell(
                          borderRadius: BorderRadius.circular(999),
                          onTap: () =>
                              savePtiloCardTagDisplayMode(store, opt.mode),
                          child: Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 10,
                              vertical: 6,
                            ),
                            decoration: BoxDecoration(
                              color: tagDisplayMode == opt.mode
                                  ? scheme.primaryContainer
                                  : Colors.transparent,
                              borderRadius: BorderRadius.circular(999),
                            ),
                            child: Text(
                              opt.label,
                              style: tt.labelMedium?.copyWith(
                                fontWeight: tagDisplayMode == opt.mode
                                    ? FontWeight.w800
                                    : FontWeight.w600,
                                color: tagDisplayMode == opt.mode
                                    ? scheme.onPrimaryContainer
                                    : scheme.onSurface,
                              ),
                            ),
                          ),
                        ),
                      ),
                  ],
                ),
              ),
              PtiloSegmentedSwitchTile(
                index: 5,
                count: 8,
                title: ptiloL10n(context, '画师名称', 'Artist Name'),
                value: showAuthor,
                onChanged: (v) => store.setValue('cards.cardShowAuthor', v),
              ),
              PtiloSegmentedSwitchTile(
                index: 6,
                count: 8,
                title: ptiloL10n(context, '角标与收藏数', 'Badges & Bookmarks'),
                value: showBadges && showBookmarks,
                onChanged: (v) {
                  store.setValue('cards.cardShowBadges', v);
                  store.setValue('cards.cardShowBookmarks', v);
                },
              ),
              PtiloSegmentedSwitchTile(
                index: 7,
                count: 8,
                title: ptiloL10n(
                  context,
                  isSocial ? '信息流横向翻页模式' : '瀑布流横向翻页模式',
                  isSocial
                      ? 'Social Horizontal Paging'
                      : 'Masonry Horizontal Paging',
                ),
                subtitle: ptiloL10n(
                  context,
                  '移动端左右滑动，桌面端滚轮上下翻页',
                  'Swipe horizontally on mobile; vertical wheel on desktop',
                ),
                value: horizontalMode,
                onChanged: (v) => store.setValue(
                  isSocial
                      ? 'cards.socialHorizontalMode'
                      : 'cards.masonryHorizontalMode',
                  v,
                ),
              ),
            ],
          ),
        );
      },
    ),
  );
}

/// 1:1 对齐 `62_dialog_dock_customize` (`PtiloDockCustomizeDialog.kt`)：
/// 顶部 `Dock 与侧栏 / 页面内 Tab` 连通切换 + 目标平台 + 移动端 Dock 风格 / 桌面端 Venire 侧栏展开与标签策略。
Future<void> showPtiloDockCustomizeDialog(
  BuildContext context, {
  required bool expanded,
  required VoidCallback onToggleExpanded,
  PtiloSettingsStore? settingsStore,
}) {
  var showPageTabs = false;
  var platform = 'desktop';
  var labelMode =
      settingsStore?.stringValue('navigation.labelDisplayMode', 'selected') ??
      'selected';
  var mobileDockStyle = PtiloDockStyle.fromStorage(
    settingsStore?.stringValue('navigation.dock.style', 'FLOATING_BOTTOM') ??
        'FLOATING_BOTTOM',
  );
  var localExpanded = expanded;

  return showVenireOverlay<void>(
    context: context,
    builder: (context) => StatefulBuilder(
      builder: (context, setState) {
        final tt = Theme.of(context).textTheme;
        final scheme = Theme.of(context).colorScheme;
        var desktopRailStyle = 'floating_island';
        return PtiloExpressiveDialogShell(
          key: const ValueKey('ptilo_dock_customize_dialog'),
          title: ptiloL10n(
            context,
            '自定义 Dock 与 Tab 顺序',
            'Customize Dock & Tab Order',
          ),
          showCloseButton: false,
          maxWidth: 560,
          footer: Row(
            mainAxisAlignment: MainAxisAlignment.end,
            children: [
              TextButton(
                onPressed: () {
                  setState(() {
                    mobileDockStyle = PtiloDockStyle.floatingBottom;
                    labelMode = 'selected';
                  });
                  settingsStore?.setValue(
                    'navigation.dock.style',
                    PtiloDockStyle.floatingBottom.storageValue,
                  );
                  settingsStore?.setValue(
                    'navigation.labelDisplayMode',
                    'selected',
                  );
                },
                child: Text(
                  showPageTabs
                      ? ptiloL10n(context, '重置页面顺序', 'Reset Page Tabs')
                      : (platform == 'mobile'
                            ? ptiloL10n(context, '重置移动端', 'Reset Mobile')
                            : ptiloL10n(context, '重置桌面端', 'Reset Desktop')),
                ),
              ),
              const SizedBox(width: 8),
              FilledButton(
                onPressed: () => Navigator.of(context).pop(),
                child: Text(t.ptilo.done),
              ),
            ],
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              PtiloConnectedPillGroup<bool>(
                keyPrefix: 'dlg_dock_tab',
                selectedValue: showPageTabs,
                onSelected: (v) => setState(() => showPageTabs = v),
                options: [
                  (
                    value: false,
                    label: ptiloL10n(context, 'Dock 与侧栏', 'Dock & Rail'),
                    icon: null,
                  ),
                  (
                    value: true,
                    label: ptiloL10n(context, '页面内 Tab', 'In-Page Tabs'),
                    icon: null,
                  ),
                ],
              ),
              const SizedBox(height: 12),
              if (!showPageTabs) ...[
                PtiloConnectedPillGroup<String>(
                  keyPrefix: 'dlg_dock_platform',
                  selectedValue: platform,
                  onSelected: (v) => setState(() => platform = v),
                  options: [
                    (
                      value: 'mobile',
                      label: ptiloL10n(context, '移动端', 'Mobile'),
                      icon: null,
                    ),
                    (
                      value: 'desktop',
                      label: ptiloL10n(context, '桌面端', 'Desktop'),
                      icon: null,
                    ),
                  ],
                ),
                const SizedBox(height: 6),
                Text(
                  ptiloL10n(
                    context,
                    '两端独立保存。此设备使用桌面端配置。',
                    'Saved independently per platform.',
                  ),
                  style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
                ),
                const SizedBox(height: 10),
                Container(
                  width: double.infinity,
                  padding: const EdgeInsets.all(14),
                  decoration: BoxDecoration(
                    color: scheme.surfaceBright,
                    borderRadius: BorderRadius.circular(18),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        ptiloL10n(context, '启动页', 'Launch Page'),
                        style: tt.titleSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        ptiloL10n(
                          context,
                          '下次打开应用时生效，不影响 Dock 的排列。',
                          'Applies on next launch without affecting Dock order.',
                        ),
                        style: tt.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                      const SizedBox(height: 8),
                      OutlinedButton(
                        onPressed: () {},
                        style: OutlinedButton.styleFrom(
                          shape: const StadiumBorder(),
                          visualDensity: VisualDensity.compact,
                        ),
                        child: Text(
                          ptiloL10n(
                            context,
                            '跟随 Dock 首项 · 推荐',
                            'Follow First Dock Item · Recommend',
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 12),
                Text(
                  ptiloL10n(context, 'Dock 形态', 'Dock Style'),
                  style: tt.labelLarge?.copyWith(
                    color: scheme.primary,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 8),
                PtiloConnectedPillGroup<PtiloDockStyle>(
                  keyPrefix: 'dlg_dock_style',
                  selectedValue: mobileDockStyle,
                  onSelected: (st) {
                    setState(() => mobileDockStyle = st);
                    settingsStore?.setValue(
                      'navigation.dock.style',
                      st.storageValue,
                    );
                  },
                  options: [
                    (
                      value: PtiloDockStyle.floatingBottom,
                      label: ptiloL10n(context, '底部悬浮', 'Floating'),
                      icon: null,
                    ),
                    (
                      value: PtiloDockStyle.dockedBottom,
                      label: ptiloL10n(context, '底部通栏', 'Docked'),
                      icon: null,
                    ),
                    (
                      value: PtiloDockStyle.sideRail,
                      label: ptiloL10n(context, '悬浮导航岛', 'Floating Island'),
                      icon: null,
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                PtiloConnectedPillGroup<String>(
                  keyPrefix: 'dlg_desktop_rail_style',
                  selectedValue: desktopRailStyle,
                  onSelected: (v) => setState(() => desktopRailStyle = v),
                  options: [
                    (
                      value: 'floating_island',
                      label: ptiloL10n(context, '悬浮导航岛', 'Floating Island'),
                      icon: null,
                    ),
                    (
                      value: 'classic_rail',
                      label: ptiloL10n(context, '经典侧栏', 'Classic Rail'),
                      icon: null,
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                Row(
                  children: [
                    Expanded(
                      child: Text(
                        ptiloL10n(context, '展开导航岛', 'Expand Navigation Island'),
                        style: tt.titleSmall?.copyWith(
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ),
                    VenireSwitch(
                      value: localExpanded,
                      onChanged: (_) {
                        setState(() => localExpanded = !localExpanded);
                        onToggleExpanded();
                      },
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                Text(
                  ptiloL10n(context, '标签文字', 'Label Text'),
                  style: tt.labelLarge?.copyWith(
                    color: scheme.primary,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 6),
                PtiloConnectedPillGroup<String>(
                  keyPrefix: 'dlg_dock_labels',
                  selectedValue: labelMode,
                  onSelected: (v) {
                    setState(() => labelMode = v);
                    settingsStore?.setValue('navigation.labelDisplayMode', v);
                  },
                  options: [
                    (
                      value: 'selected',
                      label: ptiloL10n(context, '仅选中', 'Selected Only'),
                      icon: null,
                    ),
                    (
                      value: 'always',
                      label: ptiloL10n(context, '始终显示', 'Always Show'),
                      icon: null,
                    ),
                    (
                      value: 'none',
                      label: ptiloL10n(context, '纯图标', 'Icons Only'),
                      icon: null,
                    ),
                  ],
                ),
                if (settingsStore != null) ...[
                  const SizedBox(height: 12),
                  FilledButton.tonalIcon(
                    key: const ValueKey('dlg_dock_reorder_tabs_btn'),
                    onPressed: () => showPtiloDockCustomizationDialog(
                      context,
                      settingsStore: settingsStore,
                    ),
                    icon: const GlyphIcon(AppGlyphs.dragHandle, size: 16),
                    label: Text(
                      ptiloL10n(
                        context,
                        '调整侧栏导航项顺序与显隐',
                        'Reorder & Hide Navigation Items',
                      ),
                    ),
                  ),
                ],
              ] else ...[
                Text(
                  ptiloL10n(
                    context,
                    '页面内顺序由两端共用。排在第一位的 Tab 将作为该页面的默认选项。',
                    'In-page tab order is shared. First tab is default.',
                  ),
                  style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
                ),
                const SizedBox(height: 10),
                for (var i = 0; i < 3; i++)
                  PtiloSegmentedTile(
                    index: i,
                    count: 3,
                    child: Row(
                      children: [
                        GlyphIcon(AppGlyphs.dragHandle, size: 18, color: scheme.onSurfaceVariant),
                        const SizedBox(width: 10),
                        Expanded(
                          child: Text(
                            const ['推荐页 · 推荐 / 热门标签 / R-18', '排行榜 · 日榜 / 周榜 / 月榜', '屏蔽管理 · 标签 / 画师 / 作品'][i],
                            style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w700),
                          ),
                        ),
                      ],
                    ),
                  ),
              ],
            ],
          ),
        );
      },
    ),
  );
}

/// 1:1 对齐 `SearchProviderVisibilityDialog.kt`：3 态图源搜索入口/历史可见性策略。
Future<void> showSearchProviderVisibilityDialog(
  BuildContext context,
  PtiloSettingsStore store,
  List<String> providerIds,
) {
  final states = [
    ('follow', t.ptilo.auto_follow_workspace),
    ('force_show', t.ptilo.force_show),
    ('force_hide', t.ptilo.force_hide),
  ];
  return showVenireOverlay<void>(
    context: context,
    builder: (context) => PtiloExpressiveDialogShell(
      key: const ValueKey('search_provider_visibility_dialog'),
      title: t.ptilo.source_search_entry_history_visibility,
      maxWidth: 480,
      footer: Align(
        alignment: Alignment.centerRight,
        child: FilledButton(
          onPressed: () => Navigator.of(context).pop(),
          child: Text(t.ptilo.close),
        ),
      ),
      child: ListenableBuilder(
        listenable: store,
        builder: (context, _) => Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            for (final pid in providerIds)
              Padding(
                padding: const EdgeInsets.only(bottom: 12),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      pid,
                      style: const TextStyle(fontWeight: FontWeight.w700),
                    ),
                    const SizedBox(height: 6),
                    PtiloConnectedPillGroup<String>(
                      selectedValue: store.stringValue(
                        'search.providerEntry.$pid',
                        'follow',
                      ),
                      onSelected: (v) =>
                          store.setValue('search.providerEntry.$pid', v),
                      options: [
                        for (final st in states)
                          (value: st.$1, label: st.$2, icon: null),
                      ],
                    ),
                  ],
                ),
              ),
          ],
        ),
      ),
    ),
  );
}

/// 1:1 对齐 `PtiloDanmakuControlSheet.kt`：弹幕数据源与垃圾过滤控制抽屉
/// （升级为 VenireAdaptiveSheet：手机端 FlClash SnapSheet / 桌面端 FlClash SideSheet）。
Future<void> showPtiloDanmakuControlSheet(
  BuildContext context,
  PtiloWorkspaceController controller,
) {
  return VenireAdaptiveSheet.show<void>(
    context: context,
    title: t.ptilo.danmaku_sources_filter_controls,
    fitsContent: true,
    builder: (context, scrollController) => SingleChildScrollView(
      controller: scrollController,
      key: const ValueKey('ptilo_danmaku_control_sheet'),
      padding: const EdgeInsets.fromLTRB(20, 4, 20, 24),
      child: ListenableBuilder(
        listenable: controller,
        builder: (context, _) => Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            PtiloSegmentedSwitchTile(
              index: 0,
              count: 1,
              title: t.ptilo.enable_shaft_spam_comment_filter,
              value: controller.danmakuSpamFilterEnabled,
              onChanged: controller.toggleDanmakuSpamFilter,
            ),
            const SizedBox(height: 8),
            Wrap(
              spacing: 8,
              runSpacing: 6,
              children: [
                for (final src in DanmakuSource.values)
                  VenireAnimatedPill(
                    label: src.label,
                    selected: controller.danmakuSources.contains(src),
                    onTap: () => controller.toggleDanmakuSource(
                      src,
                      !controller.danmakuSources.contains(src),
                    ),
                  ),
              ],
            ),
          ],
        ),
      ),
    ),
  );
}

/// 1:1 对齐 `PtiloTopNotificationOverlay.kt` & `PtiloGlobalHubOverlay.kt`：顶部微胶囊与脉搏中枢浮层。
class PtiloTopNotificationOverlay extends StatelessWidget {
  const PtiloTopNotificationOverlay({
    super.key,
    required this.message,
    this.onDismiss,
  });

  final String? message;
  final VoidCallback? onDismiss;

  @override
  Widget build(BuildContext context) {
    if (message == null || message!.trim().isEmpty) {
      return const SizedBox.shrink();
    }
    final scheme = Theme.of(context).colorScheme;
    return Material(
      key: const ValueKey('ptilo_top_notification_overlay'),
      color: scheme.primaryContainer,
      borderRadius: BorderRadius.circular(999),
      elevation: 3,
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 8),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            GlyphIcon(AppGlyphs.bell, fill: 1.0, size: 16, color: scheme.onPrimaryContainer),
            const SizedBox(width: 8),
            Flexible(
              child: Text(
                message!,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  color: scheme.onPrimaryContainer,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ),
            if (onDismiss != null) ...[
              const SizedBox(width: 6),
              GestureDetector(
                onTap: onDismiss,
                child: GlyphIcon(AppGlyphs.close, size: 16, color: scheme.onPrimaryContainer),
              ),
            ],
          ],
        ),
      ),
    );
  }
}

/// 1:1 对齐 `PtiloGlobalHubOverlay.kt`：桌面/平板侧栏中部脉搏中枢卡片。
class PtiloGlobalHubOverlay extends StatelessWidget {
  const PtiloGlobalHubOverlay({
    super.key,
    required this.activeTasks,
    required this.syncStatus,
    required this.onOpenDownloads,
  });

  final int activeTasks;
  final String? syncStatus;
  final VoidCallback onOpenDownloads;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Material(
      key: const ValueKey('ptilo_global_hub_overlay'),
      color: scheme.secondaryContainer.withValues(alpha: 0.72),
      borderRadius: BorderRadius.circular(18),
      child: InkWell(
        onTap: onOpenDownloads,
        borderRadius: BorderRadius.circular(18),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
          child: Row(
            children: [
              GlyphIcon(AppGlyphs.bolt, size: 18, color: scheme.onSecondaryContainer),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  syncStatus ??
                      t.ptilo.queue_tasks_activetasks(ph1: activeTasks),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelSmall?.copyWith(
                    color: scheme.onSecondaryContainer,
                    fontWeight: FontWeight.w700,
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
