import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import '../../shell/ptilo_site_strings.dart';
import 'ptilo_search_result_menus.dart';
import '../../workspace/ptilo_site_protocol.dart';
import '../../workspace/ptilo_workspace_controller.dart';
import 'ptilo_search_compact_and_results.dart';
import '../settings/ptilo_settings_store.dart';
import '../settings/ptilo_site_login_dialog.dart';
import 'ptilo_collection_filter_bar.dart';

part 'ptilo_search_external_menus.dart';

/// One shared set of controls for the compact, desktop and bubble layouts.
class PtiloExternalCapabilityControlBar extends StatelessWidget {
  const PtiloExternalCapabilityControlBar({
    super.key,
    required this.controller,
    required this.onCycleLayout,
    this.onOpenLayoutPopover,
    required this.onRefresh,
    this.settingsStore,
    this.collect,
    this.onOpenSourceTools,
    this.onOpenWebCheck,
    this.onOpenSyntaxGuide,
    this.onOpenVisualBuilder,
    this.onSavePreset,
    this.resultActions = const [],
    this.visibleCount,
  });

  final PtiloWorkspaceController controller;
  final VoidCallback onCycleLayout;
  final void Function(Rect? Function() anchorOf)? onOpenLayoutPopover;
  final VoidCallback onRefresh;
  final PtiloSettingsStore? settingsStore;
  final Widget? collect;
  final VoidCallback? onOpenSourceTools;
  final VoidCallback? onOpenWebCheck;
  final VoidCallback? onOpenSyntaxGuide;
  final VoidCallback? onOpenVisualBuilder;
  final VoidCallback? onSavePreset;
  final List<Widget> resultActions;
  final int? visibleCount;

  String get _scope => 'ext_search:${controller.activeSearchSourceId}';

  String _rangeLabel(BuildContext context, String range) {
    final s = siteStrings(context);
    return switch (range) {
      'day' || '1d' => s.day,
      'week' || '1w' => s.week,
      'month' || '1M' => s.month,
      '3d' => s.popularDays(days: 3),
      '3M' || '6M' => s.popularMonths(months: range[0]),
      '1y' => s.yearly,
      _ => range,
    };
  }

  static String _sortLabel(BuildContext context, String sort) => switch (sort) {
    'date_asc' => siteStrings(context).oldest,
    'updated_desc' => siteStrings(context).updated,
    'date_desc' => siteStrings(context).latest,
    'score_desc' => siteStrings(context).highest,
    'popular' => siteStrings(context).popular,
    'fav_desc' || 'favorites_desc' => siteStrings(context).favorites,
    'random' => siteStrings(context).random,
    'relevance' => siteStrings(context).relevance,
    _ => sort,
  };

  static String _ratingLabel(BuildContext context, String rating) =>
      switch (rating) {
        'safe' || 'general' => siteStrings(context).general,
        'sensitive' => siteStrings(context).sensitive,
        'questionable' => siteStrings(context).questionable,
        'explicit' => siteStrings(context).explicit,
        _ => siteStrings(context).allRatings,
      };

  static String _formatYmd(DateTime dt) {
    final y = dt.year.toString().padLeft(4, '0');
    final m = dt.month.toString().padLeft(2, '0');
    final d = dt.day.toString().padLeft(2, '0');
    return '$y-$m-$d';
  }

  Future<void> _pickPopularDate(BuildContext context) async {
    final now = DateTime.now();
    final parsed = controller.activeExternalPopularDate != null
        ? DateTime.tryParse(controller.activeExternalPopularDate!)
        : null;
    final picked = await showDatePicker(
      context: context,
      initialDate: parsed != null && !parsed.isAfter(now) ? parsed : now,
      firstDate: DateTime(2005, 1, 1),
      lastDate: now,
    );
    if (picked != null && context.mounted) {
      controller.updateCollectionFilter(
        _scope,
        (f) => f.clearDimension('sort'),
      );
      await controller.setExternalPopularDate(_formatYmd(picked));
    }
  }

  Future<void> _account(BuildContext context) async {
    final c = controller;
    final sourceId = c.activeSearchSourceId;
    final previous = c.sourceRegistry.credentialsFor(sourceId);
    await showPtiloSiteLoginDialog(
      context,
      siteId: sourceId,
      siteName:
          c.sourceRegistry.byId(sourceId)?.descriptor.displayName ?? sourceId,
      controller: c,
      settingsStore: settingsStore ?? PtiloSettingsStore(client: c.client),
    );
    if (context.mounted &&
        c.activeSearchSourceId == sourceId &&
        previous != c.sourceRegistry.credentialsFor(sourceId)) {
      await c.refreshExternalSearch();
    }
  }

  @override
  Widget build(BuildContext context) {
    final c = controller;
    final s = siteStrings(context);
    final id = c.activeSearchSourceId;
    final caps = c.externalSiteCapabilitiesCache[id];
    final ratings = caps?['supportsRatings'] != false;
    final total = c.activeExternalWorks.length;
    final shown = visibleCount ?? total;
    final theme = Theme.of(context);
    return LayoutBuilder(
      builder: (context, constraints) {
        final width = constraints.maxWidth;
        final compact =
            width < 530 || MediaQuery.textScalerOf(context).scale(14) > 18;
        final filter = PtiloCollectionFilterButton(
          controller: c,
          scopeKey: _scope,
          title: s.filterResults,
          subtitle: s.filterSubtitle,
          label: s.filter,
          compact: compact,
          showQuickSort: false,
          separateSort: true,
          totalCount: total,
        );
        final actions = [
          ?collect,
          ...resultActions,
          PtiloSearchLayoutToggleButton(
            layoutMode: c.layoutModeFor('search'),
            onCycleLayout: onCycleLayout,
            onOpenLayoutPopover: onOpenLayoutPopover,
          ),
          if (!compact)
            VenireActionIconButton(
              key: const ValueKey('ptilo_ext_controls_refresh_btn'),
              tooltip: s.refresh,
              onPressed: onRefresh,
              icon: const Icon(Icons.refresh_rounded),
            ),
        ];
        return Column(
          key: const ValueKey('ptilo_external_capability_controls_bar'),
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              spacing: compact ? 3 : 8,
              children: [
                Flexible(
                  flex: 11,
                  child: buildSearchSourceMenu(
                    context,
                    controller: controller,
                    compact: compact,
                    onOpenSourceTools: onOpenSourceTools,
                  ),
                ),
                Flexible(
                  flex: compact ? 15 : 12,
                  child: _sortMenu(context, filter, compact),
                ),
                if (ratings)
                  Flexible(flex: 8, child: _ratingMenu(context, compact)),
                if (!compact) const Spacer(flex: 2),
                filter,
                _moreMenu(context, compact),
              ],
            ),
            const SizedBox(height: 4),
            Row(
              children: [
                Expanded(
                  child: Text(
                    shown == total
                        ? s.results(count: total)
                        : '$shown / $total',
                    key: const ValueKey('ptilo_external_result_count'),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: theme.textTheme.titleSmall?.copyWith(
                      fontWeight: FontWeight.w700,
                      color: theme.colorScheme.onSurfaceVariant,
                    ),
                  ),
                ),
                if (!compact && onSavePreset != null)
                  VenireActionIconButton(
                    key: const ValueKey('ptilo_search_save_preset_chip'),
                    icon: const Icon(Icons.bookmark_add_outlined),
                    tooltip: s.savePreset,
                    onPressed: onSavePreset,
                  ),
                VenireActionGroup(
                  fill: theme.colorScheme.surfaceContainerLow,
                  children: actions,
                ),
              ],
            ),
          ],
        );
      },
    );
  }
}
