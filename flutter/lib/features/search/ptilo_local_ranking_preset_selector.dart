import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/search/ptilo_local_ranking_preset_gallery.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_preset_edit_dialog.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_preset_fields.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_translation_scope.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/shell/ptilo_local_site_picker.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

class PtiloLocalRankingPresetSelector extends StatefulWidget {
  const PtiloLocalRankingPresetSelector({
    super.key,
    required this.controller,
    required this.heroPreset,
    this.onSelected,
    this.onOpenDetail,
    this.initialSite,
    this.siteMenu,
  });

  final PtiloWorkspaceController controller;
  final PtiloSearchPreset heroPreset;
  final ValueChanged<PtiloArtworkItem>? onOpenDetail;
  final String? initialSite;

  /// The local tab owns the picker across list / board transitions.
  /// Standalone selectors (e.g. a bottom sheet) own their own picker.
  final Widget? siteMenu;

  /// 选中预设后回调（宿主据此收起列表并切换到榜单界面）。
  final ValueChanged<String>? onSelected;

  @override
  State<PtiloLocalRankingPresetSelector> createState() =>
      _PtiloLocalRankingPresetSelectorState();
}

class _PtiloLocalRankingPresetSelectorState
    extends State<PtiloLocalRankingPresetSelector> {
  final TextEditingController _filter = TextEditingController();

  int? _signature;
  List<PtiloArtworkItem> _featured = const [];
  Map<String, PtiloArtworkItem> _covers = const {};

  @override
  void initState() {
    super.initState();
    widget.controller.hydratePresetGallerySettings();
  }

  // One scoped query per preset, shared by the carousel and all three layouts.
  void _loadPreviews(String site, List<PtiloSearchPreset> presets) {
    final c = widget.controller;
    final count = c.presetCarouselCount;
    final signature = Object.hash(c, site, count, Object.hashAll(presets));
    if (_signature == signature) return;
    _signature = signature;
    _covers = const {};
    _featured = const [];
    Future.wait([
      for (final p in presets)
        if (!c.isLiveBackend || (p.collectedCount ?? 0) > 0)
          c
              .loadPresetTopArtworks(p.id, count: count, sourceId: site)
              .then((items) => MapEntry(p.id, items)),
    ]).then((results) {
      if (!mounted || _signature != signature) return;
      final seen = <String>{};
      final all = [
        for (final entry in results)
          for (final art in entry.value)
            if (seen.add('${art.sourceId}:${art.id}')) art,
      ]..sort((a, b) => b.bookmarkCount.compareTo(a.bookmarkCount));
      setState(() {
        _featured = all.take(count).toList();
        _covers = {
          for (final entry in results)
            if (entry.value.isNotEmpty) entry.key: entry.value.first,
        };
      });
    });
  }

  void _select(String id, String site) {
    final c = widget.controller;
    final preset = c.searchPresets.firstWhere((p) => p.id == id);
    c.loadLocalRankingForPreset(
      id,
      sourceId: site == ptiloCombinedSite ? preset.providerId : site,
    );
    widget.onSelected?.call(id);
  }

  @override
  void dispose() {
    _filter.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final controller = widget.controller;
    final menu = widget.siteMenu;
    if (menu != null) {
      return _buildPresets(
        context,
        PtiloActiveSiteScope.of(context).sourceId,
        menu,
      );
    }
    return ListenableBuilder(
      listenable: controller,
      builder: (context, _) => PtiloLocalSitePicker(
        controller: controller,
        menuKey: const ValueKey('local_ranking_site_menu'),
        initialSite: widget.initialSite,
        extraSites: controller.searchPresets.expand((p) => p.providerIds),
        builder: (context, site, menu) =>
            _buildPresets(context, site.sourceId, menu),
      ),
    );
  }

  Widget _actions(BuildContext context, PtiloSearchPreset p) {
    final c = widget.controller;
    final s = siteStrings(context);
    return VenireMoreMenuButton(
      key: ValueKey('preset_menu_${p.id}'),
      size: 44,
      tooltip: s.presetMore,
      itemsBuilder: (_) => [
        VenireMoreMenuItem(
          key: ValueKey('preset_edit_${p.id}'),
          icon: Icons.edit_outlined,
          label: s.editPreset,
          onPressed: () => showPtiloSearchPresetEditDialog(context, c, p),
        ),
        if (c.searchQuery.trim().isNotEmpty)
          VenireMoreMenuItem(
            icon: Icons.sync_rounded,
            label: s.saveCurrent,
            onPressed: () => c.saveSearchPreset(
              name: p.name,
              query: c.searchQuery,
              autoCheck: p.autoCheckEnabled,
              updatePresetId: p.id,
            ),
          ),
        VenireMoreMenuItem(
          icon: p.autoCheckEnabled
              ? Icons.notifications_off_outlined
              : Icons.notifications_active_outlined,
          label: p.autoCheckEnabled ? s.presetAutoCheckOff : s.presetAutoCheckOn,
          onPressed: () => c.toggleSearchPresetAutoCheck(p.id),
        ),
        VenireMoreMenuItem(
          key: ValueKey('preset_delete_${p.id}'),
          icon: Icons.delete_outline_rounded,
          label: s.presetDelete,
          danger: true,
          dividerBefore: true,
          onPressed: () => c.deleteSearchPreset(p.id),
        ),
      ],
    );
  }

  Widget _buildPresets(BuildContext context, String site, Widget menu) {
    final c = widget.controller;
    final s = siteStrings(context);
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    final presets = c.presetsForSite(site);
    _loadPreviews(site, presets);
    final words = presetTerms(_filter.text.toLowerCase());
    final filtered = presets.where((p) {
      if (words.isEmpty) return true;
      final hay = [
        p.name,
        p.query,
        ptiloSearchDisplayTerm(context, p.name),
        ...p.providerIds.map((id) => ptiloSiteLabel(c, id)),
      ].join(' ').toLowerCase();
      return words.every(hay.contains);
    }).toList();
    final hero = words.isEmpty
        ? filtered.where((p) => p.id == widget.heroPreset.id).firstOrNull
        : null;
    final isList = c.presetGalleryLayout == PtiloPresetGalleryLayout.list;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: 10,
      children: [
        LayoutBuilder(
          builder: (context, constraints) {
            final wide = constraints.maxWidth >= 520;
            return Row(
              spacing: 8,
              children: [
                Expanded(
                  child: Row(
                    spacing: 8,
                    children: [
                      Flexible(
                        child: Text(
                          s.presetHeading,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: theme.textTheme.titleMedium?.copyWith(
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                      ),
                      Text(
                        s.presetCount(count: filtered.length),
                        style: theme.textTheme.labelMedium?.copyWith(
                          color: colors.onSurfaceVariant,
                          fontFeatures: const [FontFeature.tabularFigures()],
                        ),
                      ),
                    ],
                  ),
                ),
                if (wide)
                  FilledButton.tonalIcon(
                    key: const ValueKey('preset_selector_new_btn'),
                    style: FilledButton.styleFrom(
                      minimumSize: const Size(0, 38),
                      padding: const EdgeInsets.symmetric(horizontal: 12),
                    ),
                    onPressed: () =>
                        showPtiloPresetComposer(context, c, _filter.text.trim()),
                    icon: const Icon(Icons.add_rounded, size: 17),
                    label: Text(s.presetNew),
                  )
                else
                  IconButton.filledTonal(
                    key: const ValueKey('preset_selector_new_btn'),
                    tooltip: s.presetNew,
                    visualDensity: VisualDensity.compact,
                    onPressed: () =>
                        showPtiloPresetComposer(context, c, _filter.text.trim()),
                    icon: const Icon(Icons.add_rounded, size: 19),
                  ),
                Flexible(flex: wide ? 0 : 1, child: menu),
              ],
            );
          },
        ),
        PtiloPresetGalleryHeader(
          controller: c,
          items: words.isEmpty ? _featured : const [],
          onOpenDetail: widget.onOpenDetail,
          searchField: Material(
            color: colors.surfaceContainerHigh,
            shape: const StadiumBorder(),
            clipBehavior: Clip.antiAlias,
            child: ConstrainedBox(
              constraints: const BoxConstraints(minHeight: 44),
              child: Padding(
                padding: const EdgeInsets.only(left: 14, right: 4),
                child: Row(
                  children: [
                    GlyphIcon(
                      AppGlyphs.search,
                      size: 18,
                      color: colors.onSurfaceVariant,
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Theme(
                        data: theme.copyWith(
                          inputDecorationTheme: const InputDecorationTheme(
                            filled: false,
                            border: InputBorder.none,
                            enabledBorder: InputBorder.none,
                            focusedBorder: InputBorder.none,
                            disabledBorder: InputBorder.none,
                            isDense: true,
                            contentPadding: EdgeInsets.zero,
                          ),
                        ),
                        child: TextField(
                          key: const ValueKey(
                            'local_ranking_preset_filter_box',
                          ),
                          controller: _filter,
                          onChanged: (_) => setState(() {}),
                          textInputAction: TextInputAction.search,
                          style: theme.textTheme.bodyMedium?.copyWith(
                            color: colors.onSurface,
                          ),
                          decoration: InputDecoration.collapsed(
                            hintText: s.presetSearch,
                            hintStyle: theme.textTheme.bodyMedium?.copyWith(
                              color: colors.onSurfaceVariant,
                            ),
                          ),
                        ),
                      ),
                    ),
                    if (_filter.text.isNotEmpty)
                      IconButton(
                        tooltip: s.presetClear,
                        visualDensity: VisualDensity.compact,
                        icon: const GlyphIcon(AppGlyphs.close, size: 16),
                        onPressed: () => setState(_filter.clear),
                      )
                    else
                      const SizedBox(width: 10),
                  ],
                ),
              ),
            ),
          ),
        ),
        if (hero != null) _row(context, hero, site, resume: true),
        if (filtered.isEmpty)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 28),
            child: Text(
              presets.isEmpty ? s.emptySitePresets : s.presetNothing,
              textAlign: TextAlign.center,
              style: theme.textTheme.bodyMedium?.copyWith(
                color: colors.onSurfaceVariant,
              ),
            ),
          ),
        if (!isList && filtered.isNotEmpty)
          PtiloPresetGalleryGrid(
            controller: c,
            presets: filtered,
            layout: c.presetGalleryLayout,
            onSelect: (id) => _select(id, site),
            covers: _covers,
            menu: (p) => _actions(context, p),
          ),
        if (isList)
          for (final p in filtered)
            if (p.id != hero?.id) _row(context, p, site),
      ],
    );
  }

  Widget _row(
    BuildContext context,
    PtiloSearchPreset p,
    String site, {
    bool resume = false,
  }) {
    final c = widget.controller;
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    final s = siteStrings(context);
    final art = _covers[p.id];
    final count = p.collectedCount ?? 0;
    final displayName = ptiloSearchDisplayTerm(context, p.name);
    final tags = presetTerms(p.query);
    final showTagPreview = tags.length > 1 || p.query.trim() != p.name.trim();
    final foreground = resume ? colors.onSecondaryContainer : colors.onSurface;
    final secondary = resume
        ? foreground.withValues(alpha: 0.78)
        : colors.onSurfaceVariant;

    return Material(
      key: ValueKey('local_ranking_preset_item_${p.id}'),
      color: resume ? colors.secondaryContainer : colors.surfaceContainerLow,
      shape: VenireShapes.allShape(
        resume ? VenireShapes.extraLarge : VenireShapes.large,
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        key: resume ? const ValueKey('local_ranking_continue_last_card') : null,
        onTap: () => _select(p.id, site),
        child: Padding(
          padding: const EdgeInsets.fromLTRB(12, 10, 4, 10),
          child: Row(
            spacing: 12,
            children: [
              Material(
                color: Colors.transparent,
                shape: VenireShapes.allShape(VenireShapes.medium),
                clipBehavior: Clip.antiAlias,
                child: SizedBox.square(
                  dimension: 52,
                  child: PtiloPresetCoverThumb(
                    controller: c,
                    preset: p,
                    displayName: displayName,
                    artwork: art,
                    compact: true,
                    onTintedSurface: resume,
                  ),
                ),
              ),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  spacing: 3,
                  children: [
                    if (resume)
                      Row(
                        mainAxisSize: MainAxisSize.min,
                        spacing: 2,
                        children: [
                          Icon(
                            Icons.play_arrow_rounded,
                            size: 14,
                            color: secondary,
                          ),
                          Text(
                            s.presetContinue,
                            style: theme.textTheme.labelSmall?.copyWith(
                              color: secondary,
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                        ],
                      ),
                    Row(
                      children: [
                        Flexible(
                          child: Text(
                            displayName,
                            style: theme.textTheme.titleSmall?.copyWith(
                              color: foreground,
                              fontWeight: FontWeight.w700,
                            ),
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                          ),
                        ),
                        PtiloSearchTagMetaIcons(
                          rawTerm: p.name,
                          color: secondary,
                        ),
                        if (p.unreadNewCount > 0) ...[
                          const SizedBox(width: 6),
                          DecoratedBox(
                            decoration: ShapeDecoration(
                              color: colors.primary,
                              shape: const StadiumBorder(),
                            ),
                            child: Padding(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 6,
                                vertical: 1,
                              ),
                              child: Text(
                                '+${p.unreadNewCount}',
                                style: theme.textTheme.labelSmall?.copyWith(
                                  color: colors.onPrimary,
                                  fontWeight: FontWeight.w700,
                                  fontFeatures: const [
                                    FontFeature.tabularFigures(),
                                  ],
                                ),
                              ),
                            ),
                          ),
                        ],
                      ],
                    ),
                    PtiloPresetSiteMetaRow(
                      controller: c,
                      preset: p,
                      collectedCount: count,
                      foregroundColor: secondary,
                    ),
                    if (showTagPreview)
                      Text(
                        tags.take(4).map((tag) => '#$tag').join('  '),
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: theme.textTheme.bodySmall?.copyWith(
                          color: secondary,
                        ),
                      ),
                  ],
                ),
              ),
              _actions(context, p),
            ],
          ),
        ),
      ),
    );
  }
}
