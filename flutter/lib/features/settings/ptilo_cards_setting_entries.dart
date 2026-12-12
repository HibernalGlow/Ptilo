import 'dart:async';

import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';
import 'package:venire_widget_board/venire_widget_board.dart';

export 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart'
    show PtiloCardAspectMode, PtiloCardInfoStyle;

/// 设置预览专用的离线示例作品（不触发网络请求，渐变底色 + 多页/标签/收藏数完整呈现）。
const PtiloArtworkItem ptiloSamplePreviewArtwork = PtiloArtworkItem(
  id: 'preview_sample_1',
  title: '夏夜星轨与海风',
  translatedTitle: 'Summer Starlight & Sea Breeze',
  artistId: 'artist:preview_sample',
  artistName: '纸风车工作室',
  translatedArtistName: 'Pinwheel Studio',
  width: 900,
  height: 1120,
  pageCount: 3,
  bookmarkCount: 4820,
  tags: ['夜空', '风景', '原创'],
  topColor: Color(0xFF4A6648),
  bottomColor: Color(0xFF222E21),
  artistStatus: ArtistStatusSnapshot(
    state: ArtistRelationshipState.followed,
    isFollowed: true,
  ),
  mediaType: PtiloMediaLens.illust,
  initialBookmarked: true,
);

/// 设置预览专用的第二张离线示例作品（供多卡对比、卡片栈与屏蔽过滤舞台复用真实卡片）。
const PtiloArtworkItem ptiloSamplePreviewArtworkAlt = PtiloArtworkItem(
  id: 'preview_sample_2',
  title: '雨后车站与青柠苏打',
  translatedTitle: 'Rainy Station & Lime Soda',
  artistId: 'artist:preview_sample_2',
  artistName: '街子まき',
  translatedArtistName: 'Machi Maki',
  width: 960,
  height: 1180,
  pageCount: 2,
  bookmarkCount: 6140,
  tags: ['R-18', 'AI', '风景'],
  topColor: Color(0xFF2E5462),
  bottomColor: Color(0xFF1A2830),
  artistStatus: ArtistStatusSnapshot(
    state: ArtistRelationshipState.neutral,
    isFollowed: false,
  ),
  mediaType: PtiloMediaLens.illust,
  isAi: true,
  isR18: true,
  initialBookmarked: false,
);

/// 设置预览专用的洁净第二张离线示例作品（不含 AI / R-18 角标，供阅读器、导航与快审双卡预览避免角标拥挤）。
const PtiloArtworkItem ptiloSamplePreviewArtworkClean = PtiloArtworkItem(
  id: 'preview_sample_clean_2',
  title: '雨后车站与青柠苏打',
  translatedTitle: 'Rainy Station & Lime Soda',
  artistId: 'artist:preview_sample_2',
  artistName: '街子まき',
  translatedArtistName: 'Machi Maki',
  width: 960,
  height: 1180,
  pageCount: 2,
  bookmarkCount: 6140,
  tags: ['雨景', '风景', '日常'],
  topColor: Color(0xFF2E5462),
  bottomColor: Color(0xFF1A2830),
  artistStatus: ArtistStatusSnapshot(
    state: ArtistRelationshipState.neutral,
    isFollowed: false,
  ),
  mediaType: PtiloMediaLens.illust,
  initialBookmarked: false,
);

/// 使用真实信息流组件 [PtiloOverlayArtworkCard] 渲染的卡片预览容器（ADR-0029），
/// 供画框与卡片设置页、各实时交互舞台与画框精细自定义弹窗共用，替代独立仿制卡片。
class PtiloRealArtworkPreviewCard extends StatefulWidget {
  const PtiloRealArtworkPreviewCard({
    super.key,
    required this.store,
    required this.infoStyle,
    required this.aspectMode,
    this.artwork = ptiloSamplePreviewArtwork,
    this.favoriteTags = const {'夜空'},
    this.blockedTags = const {},
    this.maxWidth = 260,
    this.height = 196,
    this.minWidth = 148,
    this.aspectRatioOverride,
    this.metaBadge,
    this.bookmarked = true,
    this.centered = true,
    this.enableMultiCarousel = false,
    this.enableDragFollow = false,
    this.enableHoverMagnifier = false,
  });

  final PtiloSettingsStore store;
  final PtiloCardInfoStyle infoStyle;
  final PtiloCardAspectMode aspectMode;
  final PtiloArtworkItem artwork;
  final Set<String> favoriteTags;
  final Set<String> blockedTags;
  final double maxWidth;
  final double height;
  final double minWidth;
  final double? aspectRatioOverride;
  final String? metaBadge;
  final bool bookmarked;
  final bool centered;
  final bool enableMultiCarousel;
  final bool enableDragFollow;
  final bool enableHoverMagnifier;

  @override
  State<PtiloRealArtworkPreviewCard> createState() =>
      _PtiloRealArtworkPreviewCardState();
}

class _PtiloRealArtworkPreviewCardState
    extends State<PtiloRealArtworkPreviewCard> {
  final BookmarkArtistCueStore _cueStore = BookmarkArtistCueStore();

  @override
  void dispose() {
    _cueStore.dispose();
    super.dispose();
  }

  double _resolvedAspectRatio() {
    if (widget.aspectRatioOverride != null) return widget.aspectRatioOverride!;
    return switch (widget.aspectMode) {
      PtiloCardAspectMode.masonry => 0.86,
      PtiloCardAspectMode.square => 1.0,
      PtiloCardAspectMode.portrait => 0.75,
      PtiloCardAspectMode.landscape => 1.33,
    };
  }

  @override
  Widget build(BuildContext context) {
    final ratio = _resolvedAspectRatio();
    final width = (widget.height * ratio).clamp(
      widget.minWidth,
      widget.maxWidth,
    );
    void noop() {}

    final card = PtiloCardSettingsScope(
      store: widget.store,
      child: PtiloOverlayArtworkCard(
        artwork: widget.artwork,
        sourcePrefix: 'settings_preview',
        bookmarkCue: _cueStore,
        bookmarked: widget.bookmarked,
        favoriteTags: widget.favoriteTags,
        blockedTags: widget.blockedTags,
        infoStyle: widget.infoStyle,
        aspectRatio: ratio,
        metaBadge: widget.metaBadge,
        enableMultiCarousel: widget.enableMultiCarousel,
        enableDragFollow: widget.enableDragFollow,
        enableHoverMagnifier: widget.enableHoverMagnifier,
        onOpenDetail: noop,
        onToggleBookmark: noop,
        onOpenArtist: noop,
        onQuickDownload: noop,
      ),
    );

    if (!widget.centered) {
      return SizedBox(width: width, child: card);
    }
    return Center(
      child: SizedBox(width: width, child: card),
    );
  }
}

/// 卡片与画框分区的所有可组合设置条目真源（ADR-0029）。
///
/// 供 [PtiloCardsLiveStage]、Ptilo「我的」看板、子页面顶部看板以及
/// `settings:recent` / `settings:frequent` 动态小组件共同消费。
List<VenireSettingEntry> ptiloCardsSettingEntries(
  BuildContext context, {
  required PtiloSettingsStore store,
  required PtiloWorkspaceController controller,
  VoidCallback? onOpenCardsSettings,
}) {
  final scheme = Theme.of(context).colorScheme;
  final tt = Theme.of(context).textTheme;
  final sectionLabel = ptiloL10n(context, '画框与卡片', 'Cards');

  final showTitle = store.boolValue('cards.cardShowTitle', true);
  final showAuthor = store.boolValue('cards.cardShowAuthor', true);
  final showAvatar = store.boolValue('cards.cardShowAuthorAvatar', true);
  final showBadges = store.boolValue('cards.cardShowBadges', true);
  final showQuickDl = store.boolValue('cards.cardShowQuickDownload', true);
  final showBookmarks = store.boolValue('cards.cardShowBookmarks', true);
  final compactBookmarks = store.boolValue(
    'cards.cardCompactBookmarkCount',
    false,
  );
  final showRankBadge = store.boolValue('cards.cardShowRankBadge', true);
  final showPageBadge = store.boolValue('cards.cardShowPageBadge', true);
  final showAiBadge = store.boolValue('cards.cardShowAiBadge', true);
  final showR18Badge = store.boolValue('cards.cardShowR18Badge', true);
  final tagMode = PtiloCardTagDisplayMode.fromStore(store);
  final showTags = tagMode != PtiloCardTagDisplayMode.off;
  final cornerRadius = store.intValue('cards.cardCornerRadiusDp', 18);
  final minWidthDp = store.intValue('cards.cardMinWidthDp', 210);
  final maxTags = store.intValue('cards.cardMaxVisibleTags', 3);
  final borderDp = store.intValue('cards.cardBorderWidthDp', 0);
  final elevationDp = store.intValue('cards.cardElevationDp', 1);
  final artistPreviewCount = store.intValue(
    'cards.recommendedArtistPreviewCount',
    6,
  );
  final carousel = store.boolValue(
    'cards.multiImageCarousel',
    controller.masonryMultiImageCarousel,
  );
  final dragFollow = store.boolValue(
    'cards.cardDragFollow',
    controller.cardDragFollow,
  );
  final hoverMagnifier = store.boolValue('cards.masonryHoverMagnifier', false);
  final spotlightDefault = store.boolValue(
    'cards.detailMediaSpotlightDefault',
    false,
  );
  final spotlightOverflow = store.boolValue(
    'cards.detailMediaSpotlightOverflowSidebar',
    false,
  );
  final spotlightDock = store.stringValue(
    'cards.detailMediaSpotlightToolbarDock',
    'ABOVE_RESTORE',
  );
  final masonryHorizontal = store.boolValue(
    'cards.masonryHorizontalMode',
    false,
  );
  final socialHorizontal = store.boolValue('cards.socialHorizontalMode', false);

  void setBool(String key, bool v) => unawaited(store.setValue(key, v));

  /// Material 3 Expressive 紧凑视觉切换胶囊（替代冗长的垂直 SwitchListTile）。
  Widget expressiveToggleChip({
    required String label,
    required bool selected,
    required VoidCallback onTap,
    Widget? leading,
    Color? activeColor,
  }) {
    final accent = activeColor ?? scheme.primary;
    final bg = selected
        ? accent.withValues(alpha: 0.20)
        : scheme.surfaceContainerHighest.withValues(alpha: 0.55);
    final border = selected
        ? accent.withValues(alpha: 0.72)
        : scheme.outlineVariant.withValues(alpha: 0.45);
    return Material(
      type: MaterialType.transparency,
      child: InkWell(
        borderRadius: BorderRadius.circular(selected ? 14 : 999),
        onTap: onTap,
        child: AnimatedContainer(
          duration: VenireMotion.defaultEffects,
          padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 5),
          decoration: BoxDecoration(
            color: bg,
            borderRadius: BorderRadius.circular(selected ? 14 : 999),
            border: Border.all(color: border, width: selected ? 1.3 : 1),
          ),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (leading != null) ...[leading, const SizedBox(width: 5)],
              Text(
                label,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: tt.labelSmall?.copyWith(
                  fontWeight: selected ? FontWeight.w700 : FontWeight.w600,
                  color: selected ? scheme.onSurface : scheme.onSurfaceVariant,
                ),
              ),
              if (selected) ...[
                const SizedBox(width: 4),
                Icon(Icons.check_rounded, size: 12, color: accent),
              ],
            ],
          ),
        ),
      ),
    );
  }

  /// 紧凑微缩数值滑块（标题 + Expressive 数值胶囊 + 26dp 精简轨道，支持双列并排）。
  Widget compactSlider({
    required String label,
    required String valueText,
    required double value,
    required double min,
    required double max,
    required int divisions,
    required ValueChanged<double> onChanged,
  }) {
    return Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            Expanded(
              child: Text(
                label,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: tt.labelSmall?.copyWith(
                  color: scheme.onSurfaceVariant,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ),
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 1),
              decoration: BoxDecoration(
                color: scheme.secondaryContainer.withValues(alpha: 0.72),
                borderRadius: BorderRadius.circular(999),
              ),
              child: Text(
                valueText,
                style: tt.labelSmall?.copyWith(
                  fontSize: 10,
                  fontWeight: FontWeight.w800,
                  color: scheme.onSecondaryContainer,
                ),
              ),
            ),
          ],
        ),
        SizedBox(
          height: 26,
          child: SliderTheme(
            data: SliderTheme.of(context).copyWith(
              trackHeight: 5,
              thumbShape: const RoundSliderThumbShape(enabledThumbRadius: 7),
              overlayShape: const RoundSliderOverlayShape(overlayRadius: 12),
            ),
            child: VenireSlider(
              value: value.clamp(min, max),
              min: min,
              max: max,
              divisions: divisions,
              onChanged: onChanged,
            ),
          ),
        ),
      ],
    );
  }

  /// 真实微缩角标徽章（用于在「角标显示」卡片中替代 4 行 SwitchListTile）。
  Widget miniBadgePill(String text, {required Color bg, required Color fg}) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 1.5),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(6),
      ),
      child: Text(
        text,
        style: tt.labelSmall?.copyWith(
          fontSize: 9.5,
          fontWeight: FontWeight.w800,
          color: fg,
          height: 1.1,
        ),
      ),
    );
  }

  return [
    // ---- Ring 0 (importance: 3)：最核心画框与视觉元素，全部锚定在中心真实卡片上 ----
    VenireSettingEntry(
      id: 'cards.surface',
      keys: const [
        'cards.cardAspectMode',
        'cards.cardInfoStyle',
        'cards.cardCornerRadiusDp',
        'cards.cardMinWidthDp',
        'cards.cardBorderWidthDp',
        'cards.cardElevationDp',
      ],
      label: ptiloL10n(context, '画框比例、质感与密度', 'Frame Aspect, Surface & Density'),
      sectionLabel: sectionLabel,
      icon: Icons.rounded_corner_rounded,
      importance: 3,
      visible: true,
      supportedSpans: const [
        WidgetSpan(cols: 2, rows: 1),
        WidgetSpan(cols: 2, rows: 2),
      ],
      onOpenInSettings: onOpenCardsSettings,
      choiceSpec: VenireSettingChoiceSpec(
        value: controller.cardAspectMode.name,
        options: [
          VenireSettingChoiceOption(
            value: PtiloCardAspectMode.masonry.name,
            label: ptiloL10n(context, '原比例', 'Masonry'),
          ),
          const VenireSettingChoiceOption(value: 'square', label: '1:1'),
          const VenireSettingChoiceOption(value: 'portrait', label: '3:4'),
          const VenireSettingChoiceOption(value: 'landscape', label: '4:3'),
        ],
        onChanged: (raw) {
          final mode = PtiloCardAspectMode.values.firstWhere(
            (e) => e.name == raw,
            orElse: () => PtiloCardAspectMode.masonry,
          );
          controller.setCardAspectMode(mode);
          unawaited(store.setValue('cards.cardAspectMode', mode.name));
        },
      ),
      editorBuilder: (_) => Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const SizedBox(height: 6),
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: [
              PtiloConnectedPillGroup<PtiloCardAspectMode>(
                expand: false,
                selectedValue: controller.cardAspectMode,
                onSelected: (aspect) {
                  controller.setCardAspectMode(aspect);
                  unawaited(store.setValue('cards.cardAspectMode', aspect.name));
                },
                options: [
                  (
                    value: PtiloCardAspectMode.masonry,
                    label: ptiloL10n(context, '原比例', 'Masonry'),
                    icon: null,
                  ),
                  (value: PtiloCardAspectMode.square, label: '1:1', icon: null),
                  (
                    value: PtiloCardAspectMode.portrait,
                    label: '3:4',
                    icon: null,
                  ),
                  (
                    value: PtiloCardAspectMode.landscape,
                    label: '4:3',
                    icon: null,
                  ),
                ],
              ),
              PtiloConnectedPillGroup<PtiloCardInfoStyle>(
                expand: false,
                selectedValue: controller.cardInfoStyle,
                onSelected: (style) {
                  controller.setCardInfoStyle(style);
                  unawaited(store.setValue('cards.cardInfoStyle', style.name));
                },
                options: [
                  (
                    value: PtiloCardInfoStyle.below,
                    label: ptiloL10n(context, '图下栏', 'Below'),
                    icon: null,
                  ),
                  (
                    value: PtiloCardInfoStyle.overlay,
                    label: ptiloL10n(context, '叠层', 'Overlay'),
                    icon: null,
                  ),
                  (
                    value: PtiloCardInfoStyle.minimal,
                    label: ptiloL10n(context, '纯图', 'Pure'),
                    icon: null,
                  ),
                ],
              ),
            ],
          ),
          const SizedBox(height: 8),
          Row(
            children: [
              Expanded(
                child: compactSlider(
                  label: ptiloL10n(context, '圆角', 'Radius'),
                  valueText: '${cornerRadius}dp',
                  value: cornerRadius.toDouble(),
                  min: 4,
                  max: 32,
                  divisions: 14,
                  onChanged: (v) => unawaited(
                    store.setValue('cards.cardCornerRadiusDp', v.round()),
                  ),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: compactSlider(
                  label: ptiloL10n(context, '列宽', 'Width'),
                  valueText: '${minWidthDp}dp',
                  value: minWidthDp.toDouble(),
                  min: 140,
                  max: 320,
                  divisions: 18,
                  onChanged: (v) {
                    final next = v.round();
                    unawaited(store.setValue('cards.cardMinWidthDp', next));
                    final offset = next <= 170
                        ? 2
                        : (next <= 200 ? 1 : (next <= 240 ? 0 : -1));
                    controller.setDensityOffset(offset);
                    unawaited(store.setValue('cards.densityOffset', offset));
                  },
                ),
              ),
            ],
          ),
          const SizedBox(height: 4),
          Row(
            children: [
              Expanded(
                child: compactSlider(
                  label: ptiloL10n(context, '边框', 'Border'),
                  valueText: '${borderDp}dp',
                  value: borderDp.toDouble(),
                  min: 0,
                  max: 4,
                  divisions: 4,
                  onChanged: (v) => unawaited(
                    store.setValue('cards.cardBorderWidthDp', v.round()),
                  ),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: compactSlider(
                  label: ptiloL10n(context, '阴影', 'Elev'),
                  valueText: '${elevationDp}dp',
                  value: elevationDp.toDouble(),
                  min: 0,
                  max: 12,
                  divisions: 12,
                  onChanged: (v) => unawaited(
                    store.setValue('cards.cardElevationDp', v.round()),
                  ),
                ),
              ),
            ],
          ),
        ],
      ),
    ),
    VenireSettingEntry(
      id: 'cards.title',
      keys: const [
        'cards.cardShowTitle',
        'cards.cardShowBookmarks',
        'cards.cardCompactBookmarkCount',
      ],
      label: t.ptilo.show_artwork_title,
      sectionLabel: sectionLabel,
      icon: Icons.title_rounded,
      importance: 3,
      visible: showTitle,
      onVisibleChanged: (v) => setBool('cards.cardShowTitle', v),
      onOpenInSettings: onOpenCardsSettings,
      editorBuilder: (_) => Padding(
        padding: const EdgeInsets.only(top: 6),
        child: Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            expressiveToggleChip(
              label: ptiloL10n(context, '收藏数', 'Bookmarks'),
              selected: showBookmarks,
              activeColor: scheme.error,
              leading: Icon(
                Icons.favorite_rounded,
                size: 12,
                color: showBookmarks ? scheme.error : scheme.onSurfaceVariant,
              ),
              onTap: () => setBool('cards.cardShowBookmarks', !showBookmarks),
            ),
            expressiveToggleChip(
              label: ptiloL10n(context, '缩写 1.2k', 'Compact 1.2k'),
              selected: compactBookmarks,
              activeColor: scheme.tertiary,
              leading: miniBadgePill(
                '4.8k',
                bg: scheme.tertiaryContainer,
                fg: scheme.onTertiaryContainer,
              ),
              onTap: () =>
                  setBool('cards.cardCompactBookmarkCount', !compactBookmarks),
            ),
          ],
        ),
      ),
    ),
    VenireSettingEntry(
      id: 'cards.author',
      keys: const ['cards.cardShowAuthor', 'cards.cardShowAuthorAvatar'],
      label: t.ptilo.show_artist_name,
      sectionLabel: sectionLabel,
      icon: Icons.person_outline_rounded,
      importance: 3,
      visible: showAuthor,
      onVisibleChanged: (v) => setBool('cards.cardShowAuthor', v),
      onOpenInSettings: onOpenCardsSettings,
      editorBuilder: (_) => Padding(
        padding: const EdgeInsets.only(top: 6),
        child: Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            expressiveToggleChip(
              label: ptiloL10n(context, '画师头像', 'Artist Avatar'),
              selected: showAvatar,
              leading: VenireCreatorAvatar(
                name: ptiloSamplePreviewArtwork.artistName,
                size: 16,
              ),
              onTap: () => setBool('cards.cardShowAuthorAvatar', !showAvatar),
            ),
          ],
        ),
      ),
    ),
    VenireSettingEntry(
      id: 'cards.tags',
      keys: const [
        'cards.cardTagDisplayMode',
        'cards.cardShowTags',
        'cards.cardMaxVisibleTags',
      ],
      label: ptiloL10n(context, '卡片标签显示', 'Card Tags'),
      description: ptiloL10n(
        context,
        '单击在「关闭 → 仅收藏 → 全部」间顺次切换；长按可调节最多显示标签数，实时反映在卡片标签上。',
        'Tap to cycle Off → Favorites → All; hold to tune max visible tags directly on the card.',
      ),
      sectionLabel: sectionLabel,
      icon: Icons.label_outline_rounded,
      importance: 3,
      visible: showTags,
      previewInteraction: VenireLivePreviewInteraction.cycle,
      onCycle: () {
        final next = switch (tagMode) {
          PtiloCardTagDisplayMode.off => PtiloCardTagDisplayMode.favoritesOnly,
          PtiloCardTagDisplayMode.favoritesOnly => PtiloCardTagDisplayMode.all,
          PtiloCardTagDisplayMode.all => PtiloCardTagDisplayMode.off,
        };
        savePtiloCardTagDisplayMode(store, next);
      },
      onVisibleChanged: (v) => savePtiloCardTagDisplayMode(
        store,
        v ? PtiloCardTagDisplayMode.all : PtiloCardTagDisplayMode.off,
      ),
      onOpenInSettings: onOpenCardsSettings,
      choiceSpec: VenireSettingChoiceSpec(
        value: tagMode.storageValue,
        options: [
          VenireSettingChoiceOption(
            value: PtiloCardTagDisplayMode.off.storageValue,
            label: ptiloL10n(context, '关闭', 'Off'),
          ),
          VenireSettingChoiceOption(
            value: PtiloCardTagDisplayMode.favoritesOnly.storageValue,
            label: ptiloL10n(context, '仅收藏', 'Fav'),
          ),
          VenireSettingChoiceOption(
            value: PtiloCardTagDisplayMode.all.storageValue,
            label: ptiloL10n(context, '全部', 'All'),
          ),
        ],
        onChanged: (raw) {
          final mode = PtiloCardTagDisplayMode.fromStorage(
            raw,
            legacyShowTags: false,
          );
          savePtiloCardTagDisplayMode(store, mode);
        },
      ),
      editorBuilder: (_) => Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const SizedBox(height: 6),
          PtiloConnectedPillGroup<PtiloCardTagDisplayMode>(
            expand: false,
            selectedValue: tagMode,
            onSelected: (m) => savePtiloCardTagDisplayMode(store, m),
            options: [
              (
                value: PtiloCardTagDisplayMode.off,
                label: ptiloL10n(context, '关闭', 'Off'),
                icon: null,
              ),
              (
                value: PtiloCardTagDisplayMode.favoritesOnly,
                label: ptiloL10n(context, '仅收藏', 'Fav'),
                icon: null,
              ),
              (
                value: PtiloCardTagDisplayMode.all,
                label: ptiloL10n(context, '全部', 'All'),
                icon: null,
              ),
            ],
          ),
          const SizedBox(height: 6),
          compactSlider(
            label: ptiloL10n(context, '最多显示标签数', 'Max Visible Tags'),
            valueText: '$maxTags',
            value: maxTags.toDouble(),
            min: 1,
            max: 8,
            divisions: 7,
            onChanged: (v) =>
                unawaited(store.setValue('cards.cardMaxVisibleTags', v.round())),
          ),
        ],
      ),
    ),
    VenireSettingEntry(
      id: 'cards.badges',
      keys: const [
        'cards.cardShowBadges',
        'cards.cardShowPageBadge',
        'cards.cardShowAiBadge',
        'cards.cardShowRankBadge',
        'cards.cardShowR18Badge',
      ],
      label: ptiloL10n(context, '角标显示', 'Card Badges'),
      sectionLabel: sectionLabel,
      icon: Icons.auto_awesome_outlined,
      importance: 3,
      visible: showBadges,
      onVisibleChanged: (v) => setBool('cards.cardShowBadges', v),
      onOpenInSettings: onOpenCardsSettings,
      editorBuilder: (_) => Padding(
        padding: const EdgeInsets.only(top: 6),
        child: Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            expressiveToggleChip(
              label: ptiloL10n(context, '页数', 'Pages'),
              selected: showPageBadge,
              leading: miniBadgePill(
                '3P',
                bg: scheme.inverseSurface,
                fg: scheme.onInverseSurface,
              ),
              onTap: () => setBool('cards.cardShowPageBadge', !showPageBadge),
            ),
            expressiveToggleChip(
              label: 'AI',
              selected: showAiBadge,
              activeColor: scheme.tertiary,
              leading: miniBadgePill(
                'AI',
                bg: scheme.tertiaryContainer,
                fg: scheme.onTertiaryContainer,
              ),
              onTap: () => setBool('cards.cardShowAiBadge', !showAiBadge),
            ),
            expressiveToggleChip(
              label: ptiloL10n(context, '排名', 'Rank'),
              selected: showRankBadge,
              activeColor: scheme.secondary,
              leading: miniBadgePill(
                '#1',
                bg: scheme.secondaryContainer,
                fg: scheme.onSecondaryContainer,
              ),
              onTap: () => setBool('cards.cardShowRankBadge', !showRankBadge),
            ),
            expressiveToggleChip(
              label: 'R-18',
              selected: showR18Badge,
              activeColor: scheme.error,
              leading: miniBadgePill(
                'R-18',
                bg: scheme.errorContainer,
                fg: scheme.onErrorContainer,
              ),
              onTap: () => setBool('cards.cardShowR18Badge', !showR18Badge),
            ),
          ],
        ),
      ),
    ),
    VenireSettingEntry(
      id: 'cards.quick_dl',
      keys: const ['cards.cardShowQuickDownload'],
      label: t.ptilo.quick_download_button_at_the_card_s_top_right,
      sectionLabel: sectionLabel,
      icon: Icons.download_rounded,
      importance: 3,
      visible: showQuickDl,
      previewInteraction: VenireLivePreviewInteraction.toggle,
      onVisibleChanged: (v) => setBool('cards.cardShowQuickDownload', v),
      onOpenInSettings: onOpenCardsSettings,
      editorBuilder: (_) => const SizedBox.shrink(),
    ),
    // ---- Ring 1 (importance: 2)：高频交互动效 Glyph 触控按钮 ----
    VenireSettingEntry(
      id: 'cards.carousel',
      keys: const ['cards.multiImageCarousel'],
      label: t.ptilo.waterfall_multi_image_carousel_espresso_carousel,
      sectionLabel: sectionLabel,
      icon: Icons.view_carousel_rounded,
      importance: 2,
      visible: carousel,
      previewPlacement: VenireLivePreviewPlacement.callout,
      onVisibleChanged: (v) {
        controller.setMasonryMultiImageCarousel(v);
        setBool('cards.multiImageCarousel', v);
      },
      onOpenInSettings: onOpenCardsSettings,
      editorBuilder: (_) => const SizedBox.shrink(),
    ),
    VenireSettingEntry(
      id: 'cards.drag_follow',
      keys: const ['cards.cardDragFollow'],
      label: ptiloL10n(context, '卡片拖动跟随动效', 'Card Drag Follow Motion'),
      sectionLabel: sectionLabel,
      icon: Icons.touch_app_rounded,
      importance: 2,
      visible: dragFollow,
      previewPlacement: VenireLivePreviewPlacement.callout,
      onVisibleChanged: (v) {
        controller.setCardDragFollow(v);
        setBool('cards.cardDragFollow', v);
      },
      onOpenInSettings: onOpenCardsSettings,
      editorBuilder: (_) => const SizedBox.shrink(),
    ),
    if (isVenireDesktopPlatform)
      VenireSettingEntry(
        id: 'cards.hover_magnifier',
        keys: const ['cards.masonryHoverMagnifier'],
        label: ptiloL10n(context, '瀑布流悬停磁力放大镜', 'Masonry Hover Magnetic Lens'),
        sectionLabel: sectionLabel,
        icon: Icons.zoom_in_rounded,
        importance: 2,
        visible: hoverMagnifier,
        previewPlacement: VenireLivePreviewPlacement.callout,
        onVisibleChanged: (v) => setBool('cards.masonryHoverMagnifier', v),
        onOpenInSettings: onOpenCardsSettings,
        editorBuilder: (_) => const SizedBox.shrink(),
      ),
    // ---- Ring 2 (importance: 1)：Expressive 紧凑控件卡，直连主舞台原生组件 ----
    VenireSettingEntry(
      id: 'cards.spotlight',
      keys: const [
        'cards.detailMediaSpotlightDefault',
        'cards.detailMediaSpotlightOverflowSidebar',
        'cards.detailMediaSpotlightToolbarDock',
      ],
      label: ptiloL10n(context, '默认媒体聚光灯', 'Default Media Spotlight'),
      sectionLabel: sectionLabel,
      icon: Icons.flare_rounded,
      importance: 1,
      visible: spotlightDefault,
      onVisibleChanged: (v) => setBool('cards.detailMediaSpotlightDefault', v),
      onOpenInSettings: onOpenCardsSettings,
      editorBuilder: (_) => Padding(
        padding: const EdgeInsets.only(top: 6),
        child: Wrap(
          spacing: 6,
          runSpacing: 6,
          crossAxisAlignment: WrapCrossAlignment.center,
          children: [
            PtiloConnectedPillGroup<String>(
              expand: false,
              selectedValue: spotlightDock,
              onSelected: (v) => unawaited(
                store.setValue('cards.detailMediaSpotlightToolbarDock', v),
              ),
              options: [
                (
                  value: 'ABOVE_RESTORE',
                  label: ptiloL10n(context, '底部', 'Bottom'),
                  icon: null,
                ),
                (
                  value: 'LEFT',
                  label: ptiloL10n(context, '左侧', 'Left'),
                  icon: null,
                ),
                (
                  value: 'RIGHT',
                  label: ptiloL10n(context, '右侧', 'Right'),
                  icon: null,
                ),
              ],
            ),
            expressiveToggleChip(
              label: ptiloL10n(context, '越栏铺满', 'Overflow Sidebar'),
              selected: spotlightOverflow,
              leading: Icon(
                Icons.open_in_full_rounded,
                size: 12,
                color: spotlightOverflow
                    ? scheme.primary
                    : scheme.onSurfaceVariant,
              ),
              onTap: () => setBool(
                'cards.detailMediaSpotlightOverflowSidebar',
                !spotlightOverflow,
              ),
            ),
          ],
        ),
      ),
    ),
    VenireSettingEntry(
      id: 'cards.paging_direction',
      keys: const ['cards.masonryHorizontalMode', 'cards.socialHorizontalMode'],
      label: ptiloL10n(context, '横向翻页模式', 'Horizontal Paging'),
      sectionLabel: sectionLabel,
      icon: Icons.view_week_rounded,
      importance: 1,
      visible: masonryHorizontal || socialHorizontal,
      onOpenInSettings: onOpenCardsSettings,
      editorBuilder: (_) => Padding(
        padding: const EdgeInsets.only(top: 6),
        child: Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            expressiveToggleChip(
              label: ptiloL10n(context, '瀑布流横向', 'Masonry'),
              selected: masonryHorizontal,
              leading: Icon(
                Icons.view_week_rounded,
                size: 12,
                color: masonryHorizontal
                    ? scheme.primary
                    : scheme.onSurfaceVariant,
              ),
              onTap: () =>
                  setBool('cards.masonryHorizontalMode', !masonryHorizontal),
            ),
            expressiveToggleChip(
              label: ptiloL10n(context, '信息流横向', 'Feed'),
              selected: socialHorizontal,
              leading: Icon(
                Icons.view_carousel_outlined,
                size: 12,
                color: socialHorizontal
                    ? scheme.primary
                    : scheme.onSurfaceVariant,
              ),
              onTap: () =>
                  setBool('cards.socialHorizontalMode', !socialHorizontal),
            ),
          ],
        ),
      ),
    ),
    // ---- Ring 3 (importance: 0)：外圈推荐画师数量滑块，直接连线主舞台推荐画师组件 ----
    VenireSettingEntry(
      id: 'cards.recommended_artists',
      keys: const ['cards.recommendedArtistPreviewCount'],
      label: ptiloL10n(context, '推荐画师作品数', 'Artist Previews'),
      sectionLabel: sectionLabel,
      icon: Icons.people_outline_rounded,
      importance: 0,
      visible: true,
      onOpenInSettings: onOpenCardsSettings,
      editorBuilder: (_) => Padding(
        padding: const EdgeInsets.only(top: 6),
        child: compactSlider(
          label: ptiloL10n(context, '每位画师展示', 'Per artist'),
          valueText: ptiloL10n(
            context,
            '$artistPreviewCount 件',
            '$artistPreviewCount',
          ),
          value: artistPreviewCount.toDouble(),
          min: 1,
          max: 12,
          divisions: 11,
          onChanged: (v) => unawaited(
            store.setValue('cards.recommendedArtistPreviewCount', v.round()),
          ),
        ),
      ),
    ),
  ];
}
