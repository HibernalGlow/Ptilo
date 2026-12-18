import '../../shell/ptilo_local_site_picker.dart';

import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_translation_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 预设列表顶部：热门轮播（已采集作品按收藏数取前 N）+ 布局切换 + 轮播数量。
class PtiloPresetGalleryHeader extends StatefulWidget {
  const PtiloPresetGalleryHeader({
    super.key,
    required this.controller,
    this.onOpenDetail,
    this.presets,
  });

  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem>? onOpenDetail;
  final List<PtiloSearchPreset>? presets;

  @override
  State<PtiloPresetGalleryHeader> createState() =>
      _PtiloPresetGalleryHeaderState();
}

class _PtiloPresetGalleryHeaderState extends State<PtiloPresetGalleryHeader> {
  List<PtiloArtworkItem> _hottest = const [];
  int? _loadedCount;
  int _presetSignature = -1;

  @override
  void initState() {
    super.initState();
    widget.controller.hydratePresetGallerySettings();
  }

  int _signature() => Object.hashAll([
    for (final p in widget.presets ?? widget.controller.searchPresets)
      '${p.providerId}:${p.id}:${p.collectedCount}',
  ]);

  void _maybeReload() {
    final count = widget.controller.presetCarouselCount;
    final sig = _signature();
    if (count == _loadedCount && sig == _presetSignature) return;
    _loadedCount = count;
    _presetSignature = sig;
    _hottest = const [];
    widget.controller
        .loadHottestCollectedArtworks(count, scopedPresets: widget.presets)
        .then((items) {
          if (mounted && _loadedCount == count && sig == _presetSignature) {
            setState(() => _hottest = items);
          }
        });
  }

  @override
  Widget build(BuildContext context) {
    _maybeReload();
    final c = widget.controller;
    final tr = t.ptilo;
    final scheme = Theme.of(context).colorScheme;
    final text = Theme.of(context).textTheme;
    final count = c.presetCarouselCount;
    final items = _hottest.take(count).toList();

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Wrap(
          spacing: 8,
          runSpacing: 8,
          alignment: WrapAlignment.spaceBetween,
          crossAxisAlignment: WrapCrossAlignment.center,
          children: [
            PtiloCustomizableActionGroup(
              rules: const [],
              autoOverflow: false,
              specs: [
                PtiloHeaderActionSpec(
                  id: 'layout',
                  key: const ValueKey('preset_gallery_layout_button'),
                  label: tr.preset_gallery_layout_switch,
                  tooltip: tr.preset_gallery_layout_switch_tooltip,
                  icon: PtiloVectorIcon(
                    c.presetGalleryFeedMode == PtiloFeedLayoutMode.grid
                        ? PtiloVectorIconData.gridView
                        : PtiloVectorIconData.listView,
                    size: kPtiloActionIconSize,
                  ),
                  buttonLabel: Text(switch (c.presetGalleryLayout) {
                    PtiloPresetGalleryLayout.list =>
                      tr.preset_gallery_layout_list,
                    PtiloPresetGalleryLayout.masonry =>
                      tr.preset_gallery_layout_masonry,
                    PtiloPresetGalleryLayout.feed =>
                      tr.preset_gallery_layout_feed,
                  }),
                  onPressed: c.cyclePresetGalleryLayout,
                  onLongPressAnchored: (anchorOf) =>
                      showPtiloFeedDensityPopover(
                        context: context,
                        anchorOf: anchorOf,
                        controller: c,
                        store:
                            PtiloCardSettingsScope.storeOf(context) ??
                            PtiloSettingsStore(client: c.client),
                        destination: kPtiloPresetGalleryDestination,
                      ),
                ),
              ],
            ),
            Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                IconButton.filledTonal(
                  key: const ValueKey('preset_gallery_count_minus'),
                  tooltip: tr.preset_gallery_carousel_decrease,
                  onPressed: count > kPtiloPresetCarouselMinCount
                      ? () => c.setPresetCarouselCount(count - 1)
                      : null,
                  icon: const GlyphIcon(AppGlyphs.remove, size: 18),
                ),
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 6),
                  child: Text(
                    tr.preset_gallery_carousel_count(ph1: count),
                    key: const ValueKey('preset_gallery_count_label'),
                    style: text.labelLarge,
                  ),
                ),
                IconButton.filledTonal(
                  key: const ValueKey('preset_gallery_count_plus'),
                  tooltip: tr.preset_gallery_carousel_increase,
                  onPressed: count < kPtiloPresetCarouselMaxCount
                      ? () => c.setPresetCarouselCount(count + 1)
                      : null,
                  icon: const GlyphIcon(AppGlyphs.add, size: 18),
                ),
              ],
            ),
          ],
        ),
        const SizedBox(height: 10),
        Text(
          tr.preset_gallery_carousel_title,
          style: text.labelMedium?.copyWith(
            color: scheme.primary,
            fontWeight: FontWeight.w700,
          ),
        ),
        const SizedBox(height: 6),
        if (items.isEmpty)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 16),
            child: Center(
              child: Text(
                tr.preset_gallery_carousel_empty,
                style: text.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
            ),
          )
        else
          SizedBox(
            key: const ValueKey('preset_gallery_carousel'),
            height: 220,
            child: VenireExpressiveCarousel.hero(
              onTap: widget.onOpenDetail == null
                  ? null
                  : (i) => widget.onOpenDetail!(items[i]),
              children: [
                for (final art in items)
                  _CarouselSlide(controller: c, art: art),
              ],
            ),
          ),
      ],
    );
  }
}

class _CarouselSlide extends StatelessWidget {
  const _CarouselSlide({required this.controller, required this.art});

  final PtiloWorkspaceController controller;
  final PtiloArtworkItem art;

  @override
  Widget build(BuildContext context) {
    final text = Theme.of(context).textTheme;
    return Stack(
      fit: StackFit.expand,
      children: [
        PtiloAsyncImage(
          url: art.previewUrl,
          client: controller.client,
          isThumbnail: true,
          fallbackTopColor: art.topColor,
          fallbackBottomColor: art.bottomColor,
        ),
        const DecoratedBox(
          decoration: BoxDecoration(
            gradient: LinearGradient(
              begin: Alignment.topCenter,
              end: Alignment.bottomCenter,
              colors: [Colors.transparent, Colors.black54],
              stops: [0.55, 1],
            ),
          ),
        ),
        Positioned(
          left: 12,
          right: 12,
          bottom: 10,
          child: Text(
            '${art.title} · ♥${art.bookmarkCount}',
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: text.labelLarge?.copyWith(color: Colors.white),
          ),
        ),
      ],
    );
  }
}

/// 预设的瀑布流 / 信息流展示：封面取该预设收藏数最高的已采集作品。
class PtiloPresetGalleryGrid extends StatefulWidget {
  const PtiloPresetGalleryGrid({
    super.key,
    required this.controller,
    required this.presets,
    required this.layout,
    required this.onSelect,
  });

  final PtiloWorkspaceController controller;
  final List<PtiloSearchPreset> presets;
  final PtiloPresetGalleryLayout layout;
  final ValueChanged<String> onSelect;

  @override
  State<PtiloPresetGalleryGrid> createState() => _PtiloPresetGalleryGridState();
}

class _PtiloPresetGalleryGridState extends State<PtiloPresetGalleryGrid> {
  final Map<String, Future<List<PtiloArtworkItem>>> _covers = {};

  Future<List<PtiloArtworkItem>> _cover(PtiloSearchPreset p) =>
      _covers.putIfAbsent(
        '${p.providerId}:${p.id}:${p.collectedCount}',
        () => widget.controller.loadPresetTopArtworks(p.id, count: 1),
      );

  Widget _tile(
    BuildContext context,
    PtiloSearchPreset p, {
    required bool feed,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final text = Theme.of(context).textTheme;
    return VenireSurfaceCard(
      padding: EdgeInsets.zero,
      key: ValueKey('preset_gallery_tile_${p.id}'),
      margin: EdgeInsets.zero,
      child: InkWell(
        onTap: () => widget.onSelect(p.id),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            FutureBuilder<List<PtiloArtworkItem>>(
              future: _cover(p),
              builder: (context, snap) {
                final art = snap.data?.firstOrNull;
                final ratio = feed
                    ? 16 / 9
                    : art == null
                    ? 0.85
                    : computeVenireMasonryAspectRatio(
                        width: art.width,
                        height: art.height,
                        mode: VenireCardAspectMode.masonry,
                      );
                return AspectRatio(
                  aspectRatio: ratio,
                  child: art == null
                      ? ColoredBox(
                          color: scheme.surfaceContainerHighest,
                          child: GlyphIcon(
                            AppGlyphs.bookmark,
                            fill: 1.0,
                            color: scheme.onSurfaceVariant,
                          ),
                        )
                      : PtiloAsyncImage(
                          url: art.previewUrl,
                          client: widget.controller.client,
                          isThumbnail: true,
                          fallbackTopColor: art.topColor,
                          fallbackBottomColor: art.bottomColor,
                        ),
                );
              },
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(10, 8, 10, 10),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      Flexible(
                        child: Text(
                          ptiloSearchDisplayTerm(context, p.name),
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: text.labelLarge?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                      PtiloSearchTagMetaIcons(
                        rawTerm: p.name,
                        color: scheme.onSurfaceVariant,
                      ),
                    ],
                  ),
                  Text(
                    '${ptiloSiteLabel(widget.controller, p.providerId)} · ${t.ptilo.preset_gallery_collected(ph1: p.collectedCount ?? 0)}',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: text.labelSmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    if (widget.layout == PtiloPresetGalleryLayout.feed) {
      return Column(
        key: const ValueKey('preset_gallery_feed'),
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          for (final p in widget.presets)
            Padding(
              padding: const EdgeInsets.only(bottom: 10),
              child: _tile(context, p, feed: true),
            ),
        ],
      );
    }
    final store = PtiloCardSettingsScope.storeOf(context);
    final minWidth =
        (store?.intValue('cards.cardMinWidthDp', kWaterfallMinWidthDefault) ??
                kWaterfallMinWidthDefault)
            .clamp(kWaterfallMinWidthMin, kWaterfallMinWidthMax);
    final spacing =
        (store?.intValue('cards.cardGridSpacingDp', kWaterfallSpacingDefault) ??
                kWaterfallSpacingDefault)
            .clamp(kWaterfallSpacingMin, kWaterfallSpacingMax)
            .toDouble();
    return LayoutBuilder(
      builder: (context, constraints) => VenireMasonryGrid<PtiloSearchPreset>(
        key: const ValueKey('preset_gallery_masonry'),
        items: widget.presets,
        mainAxisSpacing: spacing,
        crossAxisSpacing: spacing,
        columnCount: (constraints.maxWidth / minWidth).floor().clamp(1, 7),
        itemBuilder: (context, p, _) => _tile(context, p, feed: false),
      ),
    );
  }
}
