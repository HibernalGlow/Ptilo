import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// Resolves the storage namespace a preset publishes into (mirroring Rust).
String ptiloPresetNamespace(PtiloDictionaryPreset preset) =>
    preset.id == 'deepghs_danbooru_wiki' ? 'danbooru_wiki' : preset.site;

/// Finds the locally installed version entry corresponding to [preset], if any.
PtiloDictionaryVersionEntry? ptiloFindInstalledPresetVersion(
  PtiloDictionaryStatus? status,
  PtiloDictionaryPreset preset,
) {
  if (status == null) return null;
  final ns = ptiloPresetNamespace(preset);
  for (final site in status.sites) {
    if (site.siteNamespace != ns) continue;
    for (final v in site.versions) {
      if (v.sourceId == preset.id || v.format == preset.inputFormat) {
        return v;
      }
    }
  }
  return null;
}

/// Counts how many presets from [presets] are currently downloaded locally.
int ptiloCountInstalledPresets(
  PtiloDictionaryStatus? status,
  List<PtiloDictionaryPreset> presets,
) {
  var count = 0;
  for (final p in presets) {
    if (ptiloFindInstalledPresetVersion(status, p) != null) {
      count += 1;
    }
  }
  return count;
}

String ptiloFormatCompactTagCount(BuildContext context, int count) {
  if (count >= 10000) {
    final wan = (count / 10000).toStringAsFixed(1);
    return ptiloL10n(context, '$wan万条', '${(count / 1000).toStringAsFixed(1)}k');
  }
  return ptiloL10n(context, '$count 条', '$count');
}

String ptiloFormatBytesMb(int bytes) =>
    '${(bytes / (1024 * 1024)).toStringAsFixed(1)} MB';

/// Compact M3E status badge pill for dictionary metrics and preset states.
class PtiloDictStatusPill extends StatelessWidget {
  const PtiloDictStatusPill({
    super.key,
    required this.label,
    required this.backgroundColor,
    required this.foregroundColor,
    this.icon,
  });

  final String label;
  final Color backgroundColor;
  final Color foregroundColor;
  final IconData? icon;

  @override
  Widget build(BuildContext context) {
    final tt = Theme.of(context).textTheme;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
      decoration: BoxDecoration(
        color: backgroundColor,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (icon != null) ...[
            Icon(icon, size: 12, color: foregroundColor),
            const SizedBox(width: 4),
          ],
          Text(
            label,
            style: tt.labelSmall?.copyWith(
              color: foregroundColor,
              fontWeight: FontWeight.w700,
              fontSize: 11,
            ),
          ),
        ],
      ),
    );
  }
}

/// Expressive preset card showing download state, upstream update state,
/// live download/import progress bar, and contextual sync action.
class PtiloTagDictionaryPresetCard extends StatelessWidget {
  const PtiloTagDictionaryPresetCard({
    super.key,
    required this.preset,
    required this.installedVersion,
    required this.upstreamCheck,
    required this.syncProgress,
    required this.isSyncingThis,
    required this.anySyncing,
    required this.onSync,
  });

  final PtiloDictionaryPreset preset;
  final PtiloDictionaryVersionEntry? installedVersion;
  final PtiloDictionaryUpstreamCheckItem? upstreamCheck;
  final PtiloDictionarySyncProgress? syncProgress;
  final bool isSyncingThis;
  final bool anySyncing;
  final VoidCallback onSync;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final tokens = context.venireTokens;
    final installed = installedVersion != null;
    final hasUpdate = upstreamCheck?.status == 'update_available';
    final isUpToDate = installed && upstreamCheck?.status == 'up_to_date';
    final checkFailed = upstreamCheck?.status == 'check_failed';
    final activeProgress =
        isSyncingThis || (syncProgress != null && syncProgress!.isActive);

    final (
      Color badgeBg,
      Color badgeFg,
      IconData badgeIcon,
      String badgeText,
    ) = activeProgress
        ? (
            scheme.primaryContainer,
            scheme.onPrimaryContainer,
            Icons.downloading_rounded,
            _progressBadgeText(context, syncProgress),
          )
        : hasUpdate
        ? (
            scheme.tertiaryContainer,
            scheme.onTertiaryContainer,
            Icons.system_update_alt_rounded,
            ptiloL10n(context, '有上游更新', 'Update Ready'),
          )
        : isUpToDate
        ? (
            scheme.primaryContainer,
            scheme.onPrimaryContainer,
            Icons.check_circle_rounded,
            ptiloL10n(context, '已下载 · 最新', 'Up to Date'),
          )
        : installed
        ? (
            scheme.primaryContainer.withValues(alpha: 0.78),
            scheme.onPrimaryContainer,
            Icons.check_circle_outline_rounded,
            ptiloL10n(context, '已下载', 'Downloaded'),
          )
        : (
            scheme.surfaceContainerHighest,
            scheme.onSurfaceVariant,
            Icons.cloud_download_outlined,
            ptiloL10n(context, '未下载', 'Not Downloaded'),
          );

    final sizeLabel = upstreamCheck?.remoteSizeBytes != null
        ? ptiloFormatBytesMb(upstreamCheck!.remoteSizeBytes!)
        : '~${preset.approxSizeMb} MB';

    final surfaceColor = hasUpdate
        ? scheme.tertiaryContainer.withValues(alpha: 0.16)
        : activeProgress
        ? scheme.primaryContainer.withValues(alpha: 0.18)
        : installed
        ? scheme.surfaceContainerHigh
        : scheme.surfaceContainerLow;

    final borderColor = hasUpdate
        ? scheme.tertiary.withValues(alpha: 0.45)
        : activeProgress
        ? scheme.primary.withValues(alpha: 0.55)
        : scheme.outlineVariant.withValues(alpha: 0.45);

    final actionLabel = activeProgress
        ? ptiloL10n(context, '同步中…', 'Syncing…')
        : hasUpdate
        ? ptiloL10n(context, '更新词典', 'Update')
        : installed
        ? ptiloL10n(context, '重新同步', 'Re-sync')
        : ptiloL10n(context, '下载词典', 'Download');

    final actionIcon = activeProgress
        ? Icons.hourglass_top_rounded
        : hasUpdate
        ? Icons.upgrade_rounded
        : installed
        ? Icons.sync_rounded
        : Icons.download_rounded;

    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: surfaceColor,
        borderRadius: tokens.cardRadius,
        border: Border.all(color: borderColor),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisSize: MainAxisSize.min,
        children: [
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Expanded(
                child: Wrap(
                  spacing: 6,
                  runSpacing: 4,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    Text(
                      preset.title,
                      style: tt.labelLarge?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    if (preset.recommended)
                      PtiloDictStatusPill(
                        label: ptiloL10n(context, '推荐', 'Rec'),
                        backgroundColor: scheme.secondaryContainer,
                        foregroundColor: scheme.onSecondaryContainer,
                      ),
                  ],
                ),
              ),
              const SizedBox(width: 8),
              PtiloDictStatusPill(
                key: ValueKey('ptilo_dict_status_badge_${preset.id}'),
                label: badgeText,
                backgroundColor: badgeBg,
                foregroundColor: badgeFg,
                icon: badgeIcon,
              ),
            ],
          ),
          const SizedBox(height: 6),
          Wrap(
            spacing: 8,
            runSpacing: 4,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              Text(
                '${preset.site} · $sizeLabel',
                style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
              if (installedVersion != null)
                Text(
                  '${ptiloFormatCompactTagCount(context, installedVersion!.rowCount)} · ${installedVersion!.revision}',
                  style: tt.bodySmall?.copyWith(
                    color: scheme.primary,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              if (checkFailed)
                Text(
                  ptiloL10n(context, '上游探测失败', 'Upstream probe failed'),
                  style: tt.bodySmall?.copyWith(
                    color: scheme.error,
                    fontWeight: FontWeight.w600,
                  ),
                ),
            ],
          ),
          if (activeProgress) ...[
            const SizedBox(height: 8),
            _LiveSyncProgressBar(progress: syncProgress),
          ],
          const SizedBox(height: 10),
          Row(
            children: [
              Expanded(
                child: Text(
                  preset.description,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: tt.bodySmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                    fontSize: 11.5,
                  ),
                ),
              ),
              const SizedBox(width: 10),
              if (hasUpdate)
                FilledButton.icon(
                  key: ValueKey('ptilo_dict_sync_preset_${preset.id}'),
                  style: FilledButton.styleFrom(
                    visualDensity: VisualDensity.compact,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 8,
                    ),
                  ),
                  onPressed: anySyncing ? null : onSync,
                  icon: Icon(actionIcon, size: 15),
                  label: Text(actionLabel),
                )
              else
                FilledButton.tonalIcon(
                  key: ValueKey('ptilo_dict_sync_preset_${preset.id}'),
                  style: FilledButton.styleFrom(
                    visualDensity: VisualDensity.compact,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 8,
                    ),
                  ),
                  onPressed: anySyncing ? null : onSync,
                  icon: Icon(actionIcon, size: 15),
                  label: Text(actionLabel),
                ),
            ],
          ),
        ],
      ),
    );
  }

  String _progressBadgeText(
    BuildContext context,
    PtiloDictionarySyncProgress? prog,
  ) {
    if (prog == null) return ptiloL10n(context, '准备中', 'Starting');
    final pct = (prog.progress * 100).round();
    return switch (prog.phase) {
      'importing' => ptiloL10n(context, '写入索引 $pct%', 'Importing $pct%'),
      'downloading' => ptiloL10n(context, '下载中 $pct%', 'Downloading $pct%'),
      _ => ptiloL10n(context, '连接中…', 'Connecting…'),
    };
  }
}

class _LiveSyncProgressBar extends StatelessWidget {
  const _LiveSyncProgressBar({required this.progress});

  final PtiloDictionarySyncProgress? progress;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final prog = progress;
    final value = prog != null && prog.progress > 0 ? prog.progress : null;
    final pct = prog == null ? 0 : (prog.progress * 100).round();

    String detail;
    if (prog == null) {
      detail = ptiloL10n(context, '正在连接上游服务器…', 'Connecting to upstream…');
    } else if (prog.phase == 'importing') {
      detail =
          prog.message ??
          ptiloL10n(context, '下载完成，正在写入本地 SQLite 索引…', 'Indexing SQLite…');
    } else if (prog.downloadedBytes > 0) {
      final dl = ptiloFormatBytesMb(prog.downloadedBytes);
      final total = prog.totalBytes != null
          ? ' / ${ptiloFormatBytesMb(prog.totalBytes!)}'
          : '';
      detail = ptiloL10n(context, '已下载 $dl$total', 'Downloaded $dl$total');
    } else {
      detail = ptiloL10n(context, '正在握手下载通道…', 'Opening download stream…');
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        ClipRRect(
          borderRadius: BorderRadius.circular(999),
          child: LinearProgressIndicator(
            value: value,
            minHeight: 6,
            backgroundColor: scheme.surfaceContainerHighest,
          ),
        ),
        const SizedBox(height: 4),
        Row(
          children: [
            Expanded(
              child: Text(
                detail,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: tt.labelSmall?.copyWith(
                  color: scheme.onSurfaceVariant,
                  fontSize: 11,
                ),
              ),
            ),
            const SizedBox(width: 8),
            Text(
              '$pct%',
              style: tt.labelSmall?.copyWith(
                color: scheme.primary,
                fontWeight: FontWeight.w800,
              ),
            ),
          ],
        ),
      ],
    );
  }
}
