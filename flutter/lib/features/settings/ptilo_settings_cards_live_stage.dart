import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

/// 画框与卡片实时交互舞台（ADR-0029）：
/// 统一主舞台承载真实信息流卡片 [PtiloOverlayArtworkCard]、横向/纵向信息流容器、
/// 聚光灯悬浮工具条与真实推荐画师组件 [VenireRecommendedCreatorCard]，
/// 所有外部设置卡片只保留纯控件，通过彩色引线直接连向主舞台对应原生组件。
class PtiloCardsLiveStage extends StatefulWidget {
  const PtiloCardsLiveStage({
    super.key,
    required this.controller,
    required this.settingsStore,
    this.onPinEntry,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final ValueChanged<VenireSettingEntry>? onPinEntry;

  @override
  State<PtiloCardsLiveStage> createState() => _PtiloCardsLiveStageState();
}

class _PtiloCardsLiveStageState extends State<PtiloCardsLiveStage> {
  PtiloSettingsStore get _store => widget.settingsStore;

  void _onChanged() {
    if (mounted) setState(() {});
  }

  @override
  void initState() {
    super.initState();
    _store.addListener(_onChanged);
    widget.controller.addListener(_onChanged);
  }

  @override
  void didUpdateWidget(PtiloCardsLiveStage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!identical(oldWidget.settingsStore, widget.settingsStore)) {
      oldWidget.settingsStore.removeListener(_onChanged);
      widget.settingsStore.addListener(_onChanged);
    }
    if (!identical(oldWidget.controller, widget.controller)) {
      oldWidget.controller.removeListener(_onChanged);
      widget.controller.addListener(_onChanged);
    }
  }

  @override
  void dispose() {
    _store.removeListener(_onChanged);
    widget.controller.removeListener(_onChanged);
    super.dispose();
  }

  static String _anchorIdFor(VenireSettingEntry entry) {
    final idx = entry.id.indexOf('.');
    return idx >= 0 ? entry.id.substring(idx + 1) : entry.id;
  }

  Widget _buildMainFeedStage(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    final carousel = _store.boolValue(
      'cards.multiImageCarousel',
      widget.controller.masonryMultiImageCarousel,
    );
    final dragFollow = _store.boolValue(
      'cards.cardDragFollow',
      widget.controller.cardDragFollow,
    );
    final hoverMagnifier = _store.boolValue(
      'cards.masonryHoverMagnifier',
      false,
    );
    final masonryHorizontal = _store.boolValue(
      'cards.masonryHorizontalMode',
      false,
    );
    final socialHorizontal = _store.boolValue(
      'cards.socialHorizontalMode',
      false,
    );
    final isHorizontal = masonryHorizontal || socialHorizontal;
    final spotlightDefault = _store.boolValue(
      'cards.detailMediaSpotlightDefault',
      false,
    );
    final spotlightOverflow = _store.boolValue(
      'cards.detailMediaSpotlightOverflowSidebar',
      false,
    );
    final spotlightDock = _store.stringValue(
      'cards.detailMediaSpotlightToolbarDock',
      'ABOVE_RESTORE',
    );
    final artistPreviewCount = _store.intValue(
      'cards.recommendedArtistPreviewCount',
      6,
    );

    final primaryCard = PtiloRealArtworkPreviewCard(
      store: _store,
      infoStyle: widget.controller.cardInfoStyle,
      aspectMode: widget.controller.cardAspectMode,
      maxWidth: isHorizontal ? 216 : 264,
      minWidth: 152,
      height: 204,
      centered: false,
      enableMultiCarousel: carousel,
      enableDragFollow: dragFollow,
      enableHoverMagnifier: hoverMagnifier,
    );

    // 1) 主信息流卡片带：横向翻页开启时真实切换为横向双卡滑动带，关闭时保持标准单列主卡
    final Widget feedArea = VenirePreviewTarget(
      id: 'paging_direction',
      child: Padding(
        padding: const EdgeInsets.all(4),
        child: isHorizontal
            ? SizedBox(
                height: 214,
                child: SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  physics: const BouncingScrollPhysics(),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      primaryCard,
                      const SizedBox(width: 8),
                      Opacity(
                        opacity: 0.76,
                        child: IgnorePointer(
                          child: PtiloRealArtworkPreviewCard(
                            store: _store,
                            artwork: ptiloSamplePreviewArtworkClean,
                            infoStyle: PtiloCardInfoStyle.minimal,
                            aspectMode: widget.controller.cardAspectMode,
                            maxWidth: 124,
                            minWidth: 104,
                            height: 196,
                            centered: false,
                            bookmarked: false,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              )
            : Center(child: primaryCard),
      ),
    );

    // 2) 主舞台聚光灯悬浮工具条 + 详情侧栏状态条（直接附着在主舞台上，由 cards.spotlight 引线控制）
    final spotlightDockAlignment = switch (spotlightDock) {
      'LEFT' => Alignment.centerLeft,
      'RIGHT' => Alignment.centerRight,
      _ => Alignment.center,
    };
    final Widget spotlightBar = VenirePreviewTarget(
      id: 'spotlight',
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 4, vertical: 2),
        child: Row(
          children: [
            Expanded(
              child: Align(
                alignment: spotlightDockAlignment,
                child: Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 10,
                    vertical: 5,
                  ),
                  decoration: ShapeDecoration(
                    color: spotlightDefault
                        ? scheme.inverseSurface.withValues(alpha: 0.90)
                        : scheme.surfaceContainerHigh,
                    shape: VenireShapes.pillShape,
                  ),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      GlyphIcon(
                        AppGlyphs.heart,
                        fill: spotlightDefault ? 1.0 : 0.0,
                        size: 13,
                        color: spotlightDefault
                            ? scheme.onInverseSurface
                            : scheme.onSurfaceVariant,
                      ),
                      const SizedBox(width: 7),
                      GlyphIcon(
                        AppGlyphs.download,
                        size: 13,
                        color: spotlightDefault
                            ? scheme.onInverseSurface
                            : scheme.onSurfaceVariant,
                      ),
                      const SizedBox(width: 7),
                      GlyphIcon(
                        AppGlyphs.fullscreenExit,
                        size: 13,
                        color: spotlightDefault
                            ? scheme.onInverseSurface
                            : scheme.onSurfaceVariant,
                      ),
                    ],
                  ),
                ),
              ),
            ),
            if (!(spotlightDefault && spotlightOverflow)) ...[
              const SizedBox(width: 8),
              AnimatedContainer(
                duration: VenireMotion.defaultEffects,
                padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
                decoration: BoxDecoration(
                  color: scheme.surfaceContainerHighest,
                  borderRadius: BorderRadius.circular(10),
                ),
                child: Text(
                  spotlightDefault
                      ? ptiloL10n(context, '侧栏收窄', 'Slim Bar')
                      : ptiloL10n(context, '详情侧栏', 'Sidebar'),
                  style: tt.labelSmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                    fontSize: 10,
                  ),
                ),
              ),
            ],
          ],
        ),
      ),
    );

    // 3) 主舞台真实推荐画师组件（由 cards.recommended_artists 引线直连控制作品预览数）
    final Widget recommendedArtistStrip = VenirePreviewTarget(
      id: 'recommended_artists',
      child: SizedBox(
        height: 142,
        child: VenireRecommendedCreatorCard(
          name: ptiloSamplePreviewArtwork.artistName,
          serviceLabel: ptiloL10n(
            context,
            '展示 $artistPreviewCount 件代表作',
            '$artistPreviewCount preview artworks',
          ),
          width: double.infinity,
          avatar: VenireCreatorAvatar(
            name: ptiloSamplePreviewArtwork.artistName,
            size: 26,
          ),
          onTapArtist: () {},
          previewChildren: [
            for (var i = 0; i < artistPreviewCount.clamp(1, 12); i++)
              VenireStageArtworkTile(seed: i + 1, radius: 12),
          ],
        ),
      ),
    );

    return Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        feedArea,
        const SizedBox(height: 8),
        spotlightBar,
        const SizedBox(height: 10),
        recommendedArtistStrip,
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    final entries = ptiloCardsSettingEntries(
      context,
      store: _store,
      controller: widget.controller,
    );
    final entryByAnchor = {
      for (final e in entries) _anchorIdFor(e): e,
    };

    return VenireSettingsLivePreview(
      overflow: VenireLivePreviewOverflow.callout,
      minStageWidth: 300,
      key: const ValueKey('cards_live_preview'),
      strings: VenireLivePreviewStrings(
        show: ptiloL10n(context, '启用', 'Enable'),
        hidden: ptiloL10n(context, '已隐藏', 'Hidden'),
        close: ptiloL10n(context, '关闭', 'Close'),
        tapToToggle: ptiloL10n(context, '点击开关', 'Tap to toggle'),
        tapToCycleHoldDetails: ptiloL10n(
          context,
          '点击切换 · 长按查看说明',
          'Tap to cycle · Hold for details',
        ),
        pin: ptiloL10n(context, '固定到…', 'Pin to…'),
      ),
      onPinItem: widget.onPinEntry == null
          ? null
          : (item) {
              final entry = entryByAnchor[item.id];
              if (entry != null) {
                widget.onPinEntry!(entry);
              }
            },
      items: [
        for (final entry in entries)
          entry.toLivePreviewItem(anchorId: _anchorIdFor(entry)),
      ],
      stageBuilder: (stageContext) => VenirePreviewStage(
        key: const ValueKey('cards_live_stage'),
        title: ptiloL10n(context, '插画卡片实时预览台', 'Illustration Card Live Stage'),
        subtitle: ptiloL10n(
          context,
          '主舞台直接呈现真实卡片、横纵翻页带、聚光灯与推荐画师组件；所有设置项通过彩色引线直连',
          'Main stage renders real cards, paging strip, spotlight bar and recommended artists directly wired to settings',
        ),
        icon: Icons.grid_view_rounded,
        stage: _buildMainFeedStage(stageContext),
      ),
    );
  }
}
