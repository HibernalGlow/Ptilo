import '../../shell/ptilo_active_site_scope.dart';
import '../../shell/ptilo_local_site_picker.dart';

import 'package:flutter/material.dart';

import 'package:ptilo_flutter/features/search/ptilo_local_ranking_preset_selector.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

import 'package:venire_design_system/venire_design_system.dart';

class PtiloLocalRankingPresetStrip extends StatelessWidget {
  const PtiloLocalRankingPresetStrip({
    super.key,
    required this.controller,
    required this.selected,
    required this.total,
  });

  final PtiloWorkspaceController controller;
  final PtiloSearchPreset selected;
  final int total;

  Future<void> _openPicker(BuildContext context) {
    final activeSite = PtiloActiveSiteScope.maybeOf(context)?.sourceId;
    final initialSite = (activeSite != null && activeSite.isNotEmpty)
        ? activeSite
        : selected.providerId;
    return VenireAdaptiveSheet.show<void>(
      context: context,
      fitsContent: true,
      builder: (sheetContext, scrollController) => SingleChildScrollView(
        controller: scrollController,
        padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
        child: PtiloLocalRankingPresetSelector(
          controller: controller,
          heroPreset: selected,
          initialSite: initialSite,
          onSelected: (_) => Navigator.of(sheetContext).pop(),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final text = Theme.of(context).textTheme;
    final s = siteStrings(context);
    final meta = [
      if (selected.providerIds.length == 1)
        ptiloSiteLabel(controller, selected.providerId),
      s.rankCount(count: total),
      if (selected.unreadNewCount > 0) '+${selected.unreadNewCount}',
    ].join(' · ');
    return Tooltip(
      key: const ValueKey('local_ranking_preset_strip'),
      message: '${s.pickPreset} · ${selected.name} · $meta',
      child: FilledButton.tonal(
        key: const ValueKey('local_ranking_preset_strip_switch'),
        onPressed: () => _openPicker(context),
        style: FilledButton.styleFrom(
          minimumSize: const Size(0, 44),
          padding: const EdgeInsets.symmetric(horizontal: 12),
          backgroundColor: scheme.surfaceContainerHigh,
          foregroundColor: scheme.onSurface,
        ),
        child: Row(
          children: [
            GlyphIcon(
              AppGlyphs.bookmark,
              fill: 1,
              size: 16,
              color: scheme.primary,
            ),
            const SizedBox(width: 8),
            Expanded(
              flex: 3,
              child: Text(
                selected.name,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: text.titleSmall?.copyWith(fontWeight: FontWeight.w700),
              ),
            ),
            const SizedBox(width: 6),
            Flexible(
              flex: 2,
              child: Text(
                meta,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: text.labelMedium?.copyWith(
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ),
            const SizedBox(width: 4),
            const GlyphIcon(AppGlyphs.chevronDown, size: 18),
          ],
        ),
      ),
    );
  }
}
