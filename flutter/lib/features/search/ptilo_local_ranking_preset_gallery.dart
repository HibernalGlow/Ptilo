import 'package:flutter/material.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_preset_fields.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_translation_scope.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_local_site_picker.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_engine_resolver.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// Shared Yoin-style cover thumb: artwork cover when available, otherwise a
/// deterministic soft-tinted monogram tile with a multi-site indicator.
class PtiloPresetCoverThumb extends StatelessWidget {
  const PtiloPresetCoverThumb({
    super.key,
    required this.controller,
    required this.preset,
    required this.displayName,
    this.artwork,
    this.compact = false,
    this.onTintedSurface = false,
  });

  final PtiloWorkspaceController controller;
  final PtiloSearchPreset preset;
  final String displayName;
  final PtiloArtworkItem? artwork;
  final bool compact;
  final bool onTintedSurface;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final text = Theme.of(context).textTheme;
    final art = artwork;
    final multiSite = preset.providerIds.length > 1;
    final glyph = displayName.trim().isEmpty
        ? '#'
        : displayName.trim().characters.first.toUpperCase();
    Widget base;
    if (art != null && art.previewUrl.trim().isNotEmpty) {
      base = PtiloAsyncImage(
        url: art.previewUrl,
        client: controller.client,
        isThumbnail: true,
        fallbackTopColor: art.topColor,
        fallbackBottomColor: art.bottomColor,
      );
    } else if (art != null) {
      final fg = ThemeData.estimateBrightnessForColor(art.topColor) ==
              Brightness.dark
          ? Colors.white
          : Colors.black87;
      base = DecoratedBox(
        decoration: BoxDecoration(
          gradient: LinearGradient(
            begin: Alignment.topLeft,
            end: Alignment.bottomRight,
            colors: [art.topColor, art.bottomColor],
          ),
        ),
        child: Center(
          child: Text(
            glyph,
            style: (compact ? text.titleMedium : text.headlineSmall)?.copyWith(
              color: fg,
              fontWeight: FontWeight.w800,
            ),
          ),
        ),
      );
    } else {
      final primaryId = ptiloCanonicalSiteKey(preset.providerId);
      final accentHex = controller.sourceRegistry
          .byId(primaryId)
          ?.descriptor
          .accentColorHex;
      final bucket = preset.id.codeUnits.fold(0, (a, b) => a + b) % 3;
      final (fallbackBg, fallbackFg) = switch (bucket) {
        0 => (scheme.primaryContainer, scheme.onPrimaryContainer),
        1 when !onTintedSurface => (
          scheme.secondaryContainer,
          scheme.onSecondaryContainer,
        ),
        1 => (scheme.primaryContainer, scheme.onPrimaryContainer),
        _ => (scheme.tertiaryContainer, scheme.onTertiaryContainer),
      };
      final bg = accentHex != null && primaryId != 'pixiv'
          ? Color.lerp(scheme.surfaceContainerHighest, Color(accentHex), 0.24)!
          : fallbackBg;
      final fg = accentHex != null && primaryId != 'pixiv'
          ? (ThemeData.estimateBrightnessForColor(bg) == Brightness.dark
                ? Colors.white
                : Colors.black87)
          : fallbackFg;
      base = DecoratedBox(
        decoration: ShapeDecoration(
          color: bg,
          shape: RoundedSuperellipseBorder(
            borderRadius: BorderRadius.circular(compact ? VenireShapes.medium : 0),
            side: onTintedSurface
                ? BorderSide(
                    color: scheme.outlineVariant.withValues(alpha: 0.45),
                  )
                : BorderSide.none,
          ),
        ),
        child: Center(
          child: Text(
            glyph,
            style: (compact ? text.titleMedium : text.headlineSmall)?.copyWith(
              color: fg,
              fontWeight: FontWeight.w800,
            ),
          ),
        ),
      );
    }
    if (!multiSite) return base;
    return Stack(
      fit: StackFit.expand,
      children: [
        base,
        Positioned(
          right: compact ? 3 : 6,
          bottom: compact ? 3 : 6,
          child: DecoratedBox(
            decoration: ShapeDecoration(
              color: scheme.surface.withValues(alpha: 0.9),
              shape: RoundedSuperellipseBorder(
                borderRadius: BorderRadius.circular(compact ? 5 : 7),
              ),
            ),
            child: Padding(
              padding: EdgeInsets.all(compact ? 2 : 3),
              child: Icon(
                Icons.layers_rounded,
                size: compact ? 10 : 13,
                color: scheme.onSurface,
              ),
            ),
          ),
        ),
      ],
    );
  }
}

/// Compact superellipse site tags matching Yoin's `AlbumVersionTag` rhythm.
class PtiloPresetSiteMetaRow extends StatelessWidget {
  const PtiloPresetSiteMetaRow({
    super.key,
    required this.controller,
    required this.preset,
    required this.collectedCount,
    this.foregroundColor,
  });

  final PtiloWorkspaceController controller;
  final PtiloSearchPreset preset;
  final int collectedCount;
  final Color? foregroundColor;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final text = Theme.of(context).textTheme;
    final s = siteStrings(context);
    final ids = preset.providerIds;
    final visible = ids.take(2).toList(growable: false);
    final extra = ids.length - visible.length;
    final muted = foregroundColor ?? scheme.onSurfaceVariant;
    final pillBg = scheme.surfaceContainerHighest.withValues(alpha: 0.72);
    return Wrap(
      spacing: 6,
      runSpacing: 4,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        for (final id in visible)
          DecoratedBox(
            decoration: ShapeDecoration(
              color: pillBg,
              shape: RoundedSuperellipseBorder(
                borderRadius: BorderRadius.circular(6),
              ),
            ),
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 1.5),
              child: Text(
                ptiloSiteLabel(controller, id),
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: text.labelSmall?.copyWith(
                  color: scheme.onSurface,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ),
          ),
        if (extra > 0)
          DecoratedBox(
            decoration: ShapeDecoration(
              color: pillBg,
              shape: RoundedSuperellipseBorder(
                borderRadius: BorderRadius.circular(6),
              ),
            ),
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 1.5),
              child: Text(
                '+$extra',
                style: text.labelSmall?.copyWith(
                  color: scheme.onSurfaceVariant,
                  fontWeight: FontWeight.w600,
                  fontFeatures: const [FontFeature.tabularFigures()],
                ),
              ),
            ),
          ),
        Text(
          collectedCount > 0 ? s.rankCount(count: collectedCount) : s.rankIdle,
          style: text.labelSmall?.copyWith(
            color: muted,
            fontFeatures: const [FontFeature.tabularFigures()],
          ),
        ),
      ],
    );
  }
}

class PtiloPresetGalleryHeader extends StatelessWidget {
  const PtiloPresetGalleryHeader({
    super.key,
    required this.controller,
    required this.searchField,
    required this.items,
    this.onOpenDetail,
  });

  final PtiloWorkspaceController controller;
  final Widget searchField;
  final List<PtiloArtworkItem> items;
  final ValueChanged<PtiloArtworkItem>? onOpenDetail;

  @override
  Widget build(BuildContext context) {
    final c = controller;
    final tr = t.ptilo;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          spacing: 6,
          children: [
            Expanded(child: searchField),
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
            VenireMoreMenuButton(
              key: const ValueKey('preset_gallery_display_menu'),
              tooltip: siteStrings(context).presetDisplay,
              size: 44,
              itemsBuilder: (_) => [
                for (
                  var n = kPtiloPresetCarouselMinCount;
                  n <= kPtiloPresetCarouselMaxCount;
                  n++
                )
                  VenireMoreMenuItem(
                    key: ValueKey('preset_gallery_count_$n'),
                    label: tr.preset_gallery_carousel_count(ph1: n),
                    checked: n == c.presetCarouselCount,
                    icon: Icons.view_carousel_outlined,
                    onPressed: () => c.setPresetCarouselCount(n),
                  ),
              ],
            ),
          ],
        ),
        if (items.isNotEmpty) ...[
          const SizedBox(height: 12),
          Semantics(
            label: tr.preset_gallery_carousel_title,
            child: SizedBox(
              key: const ValueKey('preset_gallery_carousel'),
              height: 144,
              child: VenireExpressiveCarousel.hero(
                onTap: onOpenDetail == null
                    ? null
                    : (i) => onOpenDetail!(items[i]),
                children: [
                  for (final art in items)
                    _CarouselSlide(controller: c, art: art),
                ],
              ),
            ),
          ),
        ],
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
          child: Row(
            spacing: 6,
            children: [
              Flexible(
                child: Text(
                  art.title,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: text.labelLarge?.copyWith(color: Colors.white),
                ),
              ),
              const Icon(Icons.favorite_rounded, size: 13, color: Colors.white),
              Text(
                '${art.bookmarkCount}',
                style: text.labelMedium?.copyWith(
                  color: Colors.white,
                  fontFeatures: const [FontFeature.tabularFigures()],
                ),
              ),
            ],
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
    required this.covers,
    required this.menu,
  });

  final PtiloWorkspaceController controller;
  final List<PtiloSearchPreset> presets;
  final PtiloPresetGalleryLayout layout;
  final ValueChanged<String> onSelect;
  final Map<String, PtiloArtworkItem> covers;
  final Widget Function(PtiloSearchPreset) menu;

  @override
  State<PtiloPresetGalleryGrid> createState() => _PtiloPresetGalleryGridState();
}

class _PtiloPresetGalleryGridState extends State<PtiloPresetGalleryGrid> {
  Widget _tile(
    BuildContext context,
    PtiloSearchPreset p, {
    required bool feed,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final text = Theme.of(context).textTheme;
    final art = widget.covers[p.id];
    final displayName = ptiloSearchDisplayTerm(context, p.name);
    final tags = presetTerms(p.query);
    final showTagPreview =
        feed && (tags.length > 1 || p.query.trim() != p.name.trim());
    return VenireSurfaceCard(
      padding: EdgeInsets.zero,
      key: ValueKey('preset_gallery_tile_${p.id}'),
      margin: EdgeInsets.zero,
      child: InkWell(
        onTap: () => widget.onSelect(p.id),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Builder(
              builder: (context) {
                final ratio = feed
                    ? 16 / 9
                    : art == null
                    ? 0.95
                    : computeVenireMasonryAspectRatio(
                        width: art.width,
                        height: art.height,
                        mode: VenireCardAspectMode.masonry,
                      );
                return AspectRatio(
                  aspectRatio: ratio,
                  child: PtiloPresetCoverThumb(
                    controller: widget.controller,
                    preset: p,
                    displayName: displayName,
                    artwork: art,
                  ),
                );
              },
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(10, 6, 4, 10),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                spacing: 4,
                children: [
                  Row(
                    children: [
                      Expanded(
                        child: Text(
                          displayName,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: text.labelLarge?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                      widget.menu(p),
                    ],
                  ),
                  Padding(
                    padding: const EdgeInsets.only(right: 6),
                    child: PtiloPresetSiteMetaRow(
                      controller: widget.controller,
                      preset: p,
                      collectedCount: p.collectedCount ?? 0,
                    ),
                  ),
                  if (showTagPreview)
                    Padding(
                      padding: const EdgeInsets.only(right: 6),
                      child: Text(
                        tags.take(4).map((tag) => '#$tag').join('  '),
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: text.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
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
