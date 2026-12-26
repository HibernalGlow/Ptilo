import '../../shell/ptilo_local_site_picker.dart';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/dialogs/ptilo_expressive_datetime_range_dialog.dart';
import 'package:ptilo_flutter/features/discover/ptilo_local_ranking_config_sheet.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

import 'package:ptilo_flutter/features/search/ptilo_local_ranking_preset_strip.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_preset_edit_dialog.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';

class PtiloLocalRankingRunControls extends StatelessWidget {
  const PtiloLocalRankingRunControls({
    super.key,
    required this.controller,
    required this.preset,
    required this.total,
    this.onBackToList,
    this.rawCount,
    this.filteredCount,
  });

  final PtiloWorkspaceController controller;
  final PtiloSearchPreset preset;
  final int total;
  final VoidCallback? onBackToList;
  final int? rawCount;
  final int? filteredCount;

  static String _fmtDate(DateTime d) =>
      '${d.year}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';

  void _notice(BuildContext context, String text) =>
      CalmToast.show(context, title: text, tone: CalmTone.info);

  Future<void> _openBackfill(BuildContext context) async {
    final s = siteStrings(context);
    final result = await showPtiloExpressiveDateTimeRangeDialog(
      context,
      title: s.rankRange,
      subtitle: preset.name,
      includeTime: false,
      allowUnrestricted: true,
      initialUnrestricted: false,
      initialStart: DateTime.now().subtract(const Duration(days: 30)),
      initialEnd: DateTime.now(),
      confirmLabel: s.rankConfirm,
    );
    if (result == null || !context.mounted) return;
    if (result.unrestricted) {
      await controller.backfillLocalRankingForPreset(
        preset.id,
        unrestricted: true,
      );
    } else {
      await controller.backfillLocalRankingForPreset(
        preset.id,
        fromDate: result.startIsoDate,
        toDate: result.endIsoDate,
      );
    }
  }

  Future<void> _openVersions(BuildContext context) async {
    final s = siteStrings(context);
    final items = await controller.listLocalRankingRevisions(preset.id);
    if (!context.mounted) return;
    String day(Object? ms) => ms is num
        ? _fmtDate(DateTime.fromMillisecondsSinceEpoch(ms.toInt()))
        : '—';
    await showVenireDialog<void>(
      context: context,
      title: s.rankRevisions,
      icon: Icons.history_rounded,
      maxWidth: 420,
      builder: (_) => items.isEmpty
          ? Text(s.rankNone)
          : Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                for (final v in items)
                  ListTile(
                    dense: true,
                    leading: VenireAutoGlyphIcon.fromIconData(
                      v['archivedAt'] == null
                          ? Icons.check_circle_rounded
                          : Icons.history_rounded,
                      size: 18,
                    ),
                    title: Text(
                      v['archivedAt'] == null
                          ? s.rankCurrent
                          : s.rankArchived(day: day(v['archivedAt'])),
                    ),
                    subtitle: Text(s.rankCreated(day: day(v['createdAt']))),
                  ),
              ],
            ),
      actionsBuilder: (c) => [
        TextButton(onPressed: () => Navigator.pop(c), child: Text(s.rankClose)),
      ],
    );
  }

  Future<void> _openStats(BuildContext context) async {
    final s = siteStrings(context);
    final items = controller.localRankingItems;
    if (items.isEmpty) return;
    final bookmarks = [for (final art in items) art.bookmarkCount]..sort();
    var views = 0;
    var rates = 0.0;
    var samples = 0;
    for (final art in items) {
      views += art.totalViews;
      if (art.totalViews > 0) {
        rates += art.bookmarkCount / art.totalViews;
        samples++;
      }
    }
    final average = samples == 0
        ? '—'
        : '${(100 * rates / samples).toStringAsFixed(1)}%';
    final updated = (controller.localRankingRun?['updatedAt'] as num?)?.toInt();
    await showVenireDialog<void>(
      context: context,
      title: s.rankStats,
      icon: Icons.bar_chart_rounded,
      maxWidth: 380,
      builder: (_) => Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          for (final (label, value) in [
            (s.rankAvailable(count: items.length), ''),
            (s.median, '${bookmarks[items.length ~/ 2]}'),
            (s.viewsTotal, '$views'),
            (s.avgRate, average),
            if (updated != null && updated > 0)
              (
                s.rankUpdated(
                  day: _fmtDate(DateTime.fromMillisecondsSinceEpoch(updated)),
                ),
                '',
              ),
          ])
            ListTile(dense: true, title: Text(label), trailing: Text(value)),
        ],
      ),
      actionsBuilder: (c) => [
        TextButton(onPressed: () => Navigator.pop(c), child: Text(s.rankClose)),
      ],
    );
  }

  bool get mixed => controller.rankingSiteFor(preset.id) == ptiloCombinedSite;

  Widget _menu(BuildContext context) {
    final s = siteStrings(context);
    return VenireMoreMenuButton(
      key: const ValueKey('ptilo_local_ranking_actions'),
      tooltip: s.rankMore,
      size: 44,
      itemsBuilder: (_) => [
        if (!mixed && !controller.collectingLocalRanking)
          VenireMoreMenuItem(
            key: const ValueKey('ptilo_local_ranking_backfill_btn'),
            icon: Icons.calendar_month_rounded,
            label: s.rankBackfill,
            onPressed: () => _openBackfill(context),
          ),
        VenireMoreMenuItem(
          key: const ValueKey('ptilo_local_ranking_settings_btn'),
          icon: Icons.tune_rounded,
          label: s.rankConfig,
          onPressed: () => showPtiloLocalRankingConfigSheet(
            context,
            controller: controller,
            preset: preset,
          ),
        ),
        if (controller.collectingVisibleRanking(preset.id) ||
            controller.localRankingRunControllable)
          VenireMoreMenuItem(
            key: const ValueKey('ptilo_local_ranking_cancel_btn'),
            icon: Icons.stop_circle_outlined,
            label: s.rankStop,
            danger: true,
            onPressed: () =>
                controller.controlLocalRankingRun(preset.id, 'cancel'),
          ),
        VenireMoreMenuItem(
          dividerBefore: true,
          icon: Icons.edit_outlined,
          label: s.editPreset,
          onPressed: () =>
              showPtiloSearchPresetEditDialog(context, controller, preset),
        ),
        if (controller.searchQuery.trim().isNotEmpty)
          VenireMoreMenuItem(
            icon: Icons.sync_rounded,
            label: s.saveCurrent,
            onPressed: () => controller.saveSearchPreset(
              name: preset.name,
              query: controller.searchQuery,
              autoCheck: preset.autoCheckEnabled,
              updatePresetId: preset.id,
            ),
          ),
        if (onBackToList != null)
          VenireMoreMenuItem(
            key: const ValueKey('ptilo_local_ranking_all_presets'),
            icon: Icons.dashboard_outlined,
            label: s.presetList,
            onPressed: onBackToList,
          ),
        if (controller.localRankingItems.isNotEmpty) ...[
          VenireMoreMenuItem(
            dividerBefore: true,
            key: const ValueKey('ptilo_local_ranking_stats'),
            icon: Icons.bar_chart_rounded,
            label: s.rankStats,
            onPressed: () => _openStats(context),
          ),
          for (final format in ['CSV', 'JSON'])
            VenireMoreMenuItem(
              icon: format == 'CSV'
                  ? Icons.table_chart_outlined
                  : Icons.data_object_rounded,
              label: s.rankCopy(format: format),
              onPressed: () async {
                final count = controller.localRankingItems.length;
                await Clipboard.setData(
                  ClipboardData(
                    text: format == 'CSV'
                        ? controller.exportLocalRankingCsv()
                        : controller.exportLocalRankingJson(),
                  ),
                );
                if (context.mounted) {
                  _notice(context, s.rankCopied(count: count));
                }
              },
            ),
        ],
        VenireMoreMenuItem(
          icon: Icons.history_rounded,
          label: s.rankRevisions,
          onPressed: () => _openVersions(context),
        ),
        if (!mixed &&
            total > 0 &&
            !controller.collectingVisibleRanking(preset.id))
          VenireMoreMenuItem(
            dividerBefore: true,
            danger: true,
            icon: Icons.delete_sweep_outlined,
            label: s.rankClear,
            onPressed: () => controller.clearLocalRankingForPreset(preset.id),
          ),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    final s = siteStrings(context);
    final scheme = Theme.of(context).colorScheme;
    final busy = controller.collectingVisibleRanking(preset.id);
    final other = !busy && controller.collectingLocalRanking;
    final run = controller.localRankingRun;
    final status = controller.localRankingRunStatus;
    final retryAt = (run?['retryAt'] as num?)?.toInt();
    final retrying = busy && status == 'PAUSED' && retryAt != null;
    final resume = controller.localRankingRunControllable;
    final label = busy
        ? s.rankPause
        : resume
        ? s.rankResume
        : total > 0
        ? s.rankRefresh
        : s.rankStart;
    final icon = busy
        ? Icons.pause_rounded
        : resume
        ? Icons.play_arrow_rounded
        : total > 0
        ? Icons.refresh_rounded
        : Icons.download_rounded;
    final statusText = switch (status) {
      _ when retrying =>
        '${s.retry} · ${TimeOfDay.fromDateTime(DateTime.fromMillisecondsSinceEpoch(retryAt)).format(context)}',
      'PAUSED' when !busy =>
        run?['reason'] == 'check_account' ? t.ptilo.sign_in_now : s.rankPaused,
      'UPDATING' => s.rankUpdating,
      'QUEUED' => s.rankWaiting,
      _ when busy || status == 'DISCOVERING' => s.rankScanning,
      'FAILED' => s.rankFailed,
      'PARTIAL' => s.rankPartial,
      _ => null,
    };
    final pages = (run?['pages'] as num?)?.toInt() ?? 0;
    final added = (run?['newWorks'] as num?)?.toInt() ?? 0;
    final changed = (run?['updatedWorks'] as num?)?.toInt() ?? 0;
    final error = controller.lastLocalRankingError;
    final details = [
      if (mixed) s.presetMixHint,
      if (other) s.rankOther,
      if (statusText != null && error == null) statusText,
      if (busy || resume) ...[
        if (pages > 0) s.rankScanned(pages: pages),
        if (added > 0) s.rankAdded(count: added),
        if (changed > 0) s.rankChanged(count: changed),
      ],
      if (filteredCount != null && filteredCount != rawCount)
        s.rankShown(count: filteredCount!),
    ];
    void primaryAction() {
      if (busy) {
        controller.controlLocalRankingRun(preset.id, 'pause');
      } else {
        controller.collectLocalRankingForPreset(preset.id);
      }
    }

    return Column(
      key: const ValueKey('ptilo_local_ranking_run_controls'),
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        LayoutBuilder(
          builder: (context, constraints) {
            final compact =
                constraints.maxWidth <
                420 * MediaQuery.textScalerOf(context).scale(1);
            final key = ValueKey(
              busy
                  ? 'ptilo_local_ranking_pause_btn'
                  : 'ptilo_local_ranking_collect_btn',
            );
            return Row(
              spacing: 8,
              children: [
                Expanded(
                  child: PtiloLocalRankingPresetStrip(
                    controller: controller,
                    selected: preset,
                    total: total,
                  ),
                ),
                if (preset.providerIds.length > 1)
                  ConstrainedBox(
                    constraints: BoxConstraints(
                      maxWidth: constraints.maxWidth * 0.34,
                    ),
                    child: PtiloSiteMenu(
                      key: const ValueKey('preset_ranking_site'),
                      controller: controller,
                      value: controller.rankingSiteFor(preset.id),
                      allowedSites: preset.providerIds,
                      includeCombined: true,
                      onChanged: (site) => controller.loadLocalRankingForPreset(
                        preset.id,
                        sourceId: site,
                      ),
                    ),
                  ),
                if (!other && !mixed)
                  if (compact)
                    IconButton.filled(
                      key: key,
                      tooltip: label,
                      onPressed: primaryAction,
                      icon: VenireAutoGlyphIcon.fromIconData(icon, size: 21),
                    )
                  else
                    FilledButton.icon(
                      key: key,
                      onPressed: primaryAction,
                      icon: VenireAutoGlyphIcon.fromIconData(icon, size: 18),
                      label: Text(label),
                    ),
                _menu(context),
              ],
            );
          },
        ),
        if (details.isNotEmpty)
          Padding(
            padding: const EdgeInsets.fromLTRB(6, 4, 6, 2),
            child: Text(
              details.join(' · '),
              key: const ValueKey('ptilo_local_ranking_status'),
              style: Theme.of(context).textTheme.bodySmall?.copyWith(
                color: busy ? scheme.primary : scheme.onSurfaceVariant,
              ),
            ),
          ),
        if (busy && !retrying)
          const Padding(
            padding: EdgeInsets.only(top: 4),
            child: M3EProgressIndicator.linear(strokeWidth: 3),
          ),
        if (error != null)
          Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Text(
              error,
              style: Theme.of(context).textTheme.bodySmall
                  ?.copyWith(color: scheme.error),
            ),
          ),
      ],
    );
  }
}
