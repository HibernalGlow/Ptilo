import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_batch_actions.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_thumbnail.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

enum PtiloDownloadHistoryFileFilter { all, exists, missing }

/// 统一「清理已完成」二次确认弹窗：明确数量、承诺保留本地文件并说明归档至下载记录。
Future<bool> confirmPtiloClearCompletedDownloads(
  BuildContext context, {
  required int completedCount,
  required Future<int> Function() onConfirmed,
}) async {
  if (completedCount <= 0) return false;
  final ok = await showVenireDialog<bool>(
    context: context,
    title: t.ptilo.download_center_clear_completed_confirm_title,
    icon: Icons.cleaning_services_outlined,
    maxWidth: 420,
    builder: (dialogContext) => Text(
      t.ptilo.download_center_clear_completed_confirm_body(
        count: completedCount,
      ),
      style: Theme.of(dialogContext).textTheme.bodyMedium?.copyWith(
        color: Theme.of(dialogContext).colorScheme.onSurfaceVariant,
      ),
    ),
    actionsBuilder: (dialogContext) => [
      TextButton(
        key: const ValueKey('ptilo_download_cancel_clear_completed'),
        onPressed: () => Navigator.of(dialogContext).pop(false),
        child: Text(t.ptilo.download_center_cancel),
      ),
      FilledButton(
        key: const ValueKey('ptilo_download_confirm_clear_completed'),
        onPressed: () => Navigator.of(dialogContext).pop(true),
        child: Text(t.ptilo.download_center_clear_completed_confirm_action),
      ),
    ],
  );
  if (ok == true) {
    await onConfirmed();
    return true;
  }
  return false;
}

/// 统一「清空下载记录」二次确认弹窗：说明不删本地文件，但无法再从此查找或重下。
Future<bool> confirmPtiloClearDownloadHistory(
  BuildContext context, {
  required int recordCount,
  required Future<int> Function() onConfirmed,
}) async {
  if (recordCount <= 0) return false;
  final ok = await showVenireDialog<bool>(
    context: context,
    title: t.ptilo.download_history_clear_confirm_title,
    icon: Icons.delete_sweep_outlined,
    maxWidth: 420,
    builder: (dialogContext) => Text(
      t.ptilo.download_history_clear_confirm_body(count: recordCount),
      style: Theme.of(dialogContext).textTheme.bodyMedium?.copyWith(
        color: Theme.of(dialogContext).colorScheme.onSurfaceVariant,
      ),
    ),
    actionsBuilder: (dialogContext) {
      final scheme = Theme.of(dialogContext).colorScheme;
      return [
        TextButton(
          onPressed: () => Navigator.of(dialogContext).pop(false),
          child: Text(t.ptilo.download_center_cancel),
        ),
        FilledButton(
          key: const ValueKey('ptilo_download_confirm_clear_history'),
          style: FilledButton.styleFrom(
            backgroundColor: scheme.error,
            foregroundColor: scheme.onError,
          ),
          onPressed: () => Navigator.of(dialogContext).pop(true),
          child: Text(t.ptilo.download_history_clear_confirm_action),
        ),
      ];
    },
  );
  if (ok == true) {
    await onConfirmed();
    return true;
  }
  return false;
}

String formatDownloadHistoryTimestamp(int rawMs) {
  if (rawMs <= 0) return '';
  final ms = rawMs > 1000000000000 ? rawMs : rawMs * 1000;
  final dt = DateTime.fromMillisecondsSinceEpoch(ms);
  final now = DateTime.now();
  final diff = now.difference(dt);
  if (diff.inMinutes < 1) return t.ptilo.download_history_just_now;
  if (diff.inMinutes < 60) {
    return t.ptilo.download_history_minutes_ago(count: diff.inMinutes);
  }
  if (diff.inHours < 24 && dt.day == now.day) {
    return t.ptilo.download_history_hours_ago(count: diff.inHours);
  }
  final hh = dt.hour.toString().padLeft(2, '0');
  final mm = dt.minute.toString().padLeft(2, '0');
  final yesterday = now.subtract(const Duration(days: 1));
  if (dt.year == yesterday.year &&
      dt.month == yesterday.month &&
      dt.day == yesterday.day) {
    return t.ptilo.download_history_yesterday(time: '$hh:$mm');
  }
  if (dt.year == now.year) {
    return '${dt.month}/${dt.day} $hh:$mm';
  }
  return '${dt.year}-${dt.month.toString().padLeft(2, '0')}-${dt.day.toString().padLeft(2, '0')}';
}

class PtiloDownloadHistoryControls extends StatelessWidget {
  const PtiloDownloadHistoryControls({
    super.key,
    required this.searchController,
    required this.query,
    required this.onSearchChanged,
    required this.fileFilter,
    required this.onFileFilterChanged,
    required this.totalCount,
    required this.existingCount,
    required this.missingCount,
    required this.onClearHistory,
  });

  final TextEditingController searchController;
  final String query;
  final ValueChanged<String> onSearchChanged;
  final PtiloDownloadHistoryFileFilter fileFilter;
  final ValueChanged<PtiloDownloadHistoryFileFilter> onFileFilterChanged;
  final int totalCount;
  final int existingCount;
  final int missingCount;
  final VoidCallback onClearHistory;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final isCompact = MediaQuery.sizeOf(context).width < 640;

    final searchField = TextField(
      key: const ValueKey('downloads_history_search_field'),
      controller: searchController,
      onChanged: onSearchChanged,
      decoration: InputDecoration(
        isDense: true,
        hintText: t.ptilo.download_history_search_hint,
        prefixIcon: const GlyphIcon(AppGlyphs.search, size: 18),
        suffixIcon: query.isNotEmpty
            ? IconButton(
                tooltip: t.ptilo.download_center_cancel,
                onPressed: () {
                  searchController.clear();
                  onSearchChanged('');
                },
                icon: const GlyphIcon(AppGlyphs.close, size: 16),
              )
            : null,
        border: OutlineInputBorder(borderRadius: BorderRadius.circular(14)),
      ),
    );

    final filterGroup = SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      child: ConnectedButtonGroup.singleSelect<PtiloDownloadHistoryFileFilter>(
        key: const ValueKey('downloads_history_file_filter_group'),
        size: ConnectedButtonSize.xs,
        height: 32,
        selected: fileFilter,
        onChanged: onFileFilterChanged,
        options: [
          ConnectedButtonOption(
            value: PtiloDownloadHistoryFileFilter.all,
            label: Text('${t.ptilo.download_history_filter_all} ($totalCount)'),
          ),
          ConnectedButtonOption(
            value: PtiloDownloadHistoryFileFilter.exists,
            label: Text(
              '${t.ptilo.download_history_filter_exists} ($existingCount)',
            ),
          ),
          ConnectedButtonOption(
            value: PtiloDownloadHistoryFileFilter.missing,
            label: Text(
              '${t.ptilo.download_history_filter_missing} ($missingCount)',
            ),
          ),
        ],
      ),
    );

    final clearBtn = OutlinedButton.icon(
      key: const ValueKey('downloads_history_clear_btn'),
      style: OutlinedButton.styleFrom(
        foregroundColor: totalCount > 0 ? scheme.error : null,
        visualDensity: VisualDensity.compact,
      ),
      onPressed: totalCount > 0 ? onClearHistory : null,
      icon: const GlyphIcon(AppGlyphs.delete, size: 16),
      label: Text(t.ptilo.download_history_clear_action),
    );

    if (isCompact) {
      return Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          searchField,
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            runSpacing: 6,
            alignment: WrapAlignment.spaceBetween,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [filterGroup, clearBtn],
          ),
        ],
      );
    }

    return Row(
      children: [
        Expanded(child: searchField),
        const SizedBox(width: 10),
        filterGroup,
        const SizedBox(width: 8),
        clearBtn,
      ],
    );
  }
}

Future<void> showPtiloDownloadHistoryMenu(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required PtiloDownloadHistoryItem item,
  VoidCallback? onOpenDetail,
  Offset? anchorPosition,
}) async {
  final hasPath = item.destFilePath.trim().isNotEmpty;
  final canOpen = hasPath && item.fileExists;

  Future<void> copyPath() async {
    if (!hasPath) return;
    await Clipboard.setData(ClipboardData(text: item.destFilePath));
    if (context.mounted) {
      CalmToast.show(
        context,
        title: t.ptilo.download_center_copied,
        tone: CalmTone.success,
      );
    }
  }

  if (anchorPosition != null) {
    final anchorRect = Rect.fromLTWH(
      anchorPosition.dx,
      anchorPosition.dy,
      1,
      1,
    );
    await showVenireAnchoredMenu(
      context: context,
      anchorOf: () => anchorRect,
      items: [
        if (onOpenDetail != null)
          VenireMoreMenuItem(
            label: t.ptilo.download_history_view_detail,
            icon: Icons.image_outlined,
            onPressed: onOpenDetail,
          ),
        VenireMoreMenuItem(
          label: t.ptilo.download_center_redownload,
          leading: const GlyphIcon(AppGlyphs.download, size: 18),
          onPressed: item.canRedownload
              ? () => controller.redownloadFromHistory(item, context: context)
              : null,
        ),
        VenireMoreMenuItem(
          label: t.ptilo.download_center_open,
          leading: const GlyphIcon(AppGlyphs.openExternal, size: 18),
          onPressed: canOpen
              ? () => controller.openDownloadedFile(item.destFilePath)
              : null,
        ),
        VenireMoreMenuItem(
          label: t.ptilo.download_center_open_folder,
          leading: const GlyphIcon(AppGlyphs.folder, size: 18),
          onPressed: hasPath
              ? () => controller.openDownloadDirectory(
                  specificPath: item.destFilePath,
                )
              : null,
        ),
        VenireMoreMenuItem(
          label: t.ptilo.download_center_copy_path,
          leading: const GlyphIcon(AppGlyphs.copy, size: 18),
          onPressed: hasPath ? copyPath : null,
        ),
        VenireMoreMenuItem(
          label: t.ptilo.download_history_delete_entry,
          icon: Icons.playlist_remove_rounded,
          danger: true,
          dividerBefore: true,
          onPressed: () => controller.deleteDownloadHistoryItem(item.taskId),
        ),
      ],
    );
    return;
  }

  await VenireAdaptiveSheet.show<void>(
    context: context,
    fitsContent: true,
    builder: (sheet, scrollController) {
      void run(Future<Object?> Function() action) {
        Navigator.of(sheet).pop();
        action();
      }

      return SingleChildScrollView(
        controller: scrollController,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            if (onOpenDetail != null)
              ListTile(
                leading: const VenireAutoGlyphIcon.fromIconData(
                  Icons.image_outlined,
                ),
                title: Text(t.ptilo.download_history_view_detail),
                onTap: () {
                  Navigator.of(sheet).pop();
                  onOpenDetail();
                },
              ),
            ListTile(
              leading: const GlyphIcon(AppGlyphs.download),
              title: Text(t.ptilo.download_center_redownload),
              enabled: item.canRedownload,
              onTap: () => run(
                () => controller.redownloadFromHistory(item, context: context),
              ),
            ),
            ListTile(
              leading: const GlyphIcon(AppGlyphs.openExternal),
              title: Text(t.ptilo.download_center_open),
              enabled: canOpen,
              onTap: () =>
                  run(() => controller.openDownloadedFile(item.destFilePath)),
            ),
            ListTile(
              leading: const GlyphIcon(AppGlyphs.folder),
              title: Text(t.ptilo.download_center_open_folder),
              enabled: hasPath,
              onTap: () => run(
                () => controller.openDownloadDirectory(
                  specificPath: item.destFilePath,
                ),
              ),
            ),
            ListTile(
              leading: const GlyphIcon(AppGlyphs.copy),
              title: Text(t.ptilo.download_center_copy_path),
              enabled: hasPath,
              onTap: () => run(copyPath),
            ),
            ListTile(
              leading: VenireAutoGlyphIcon.fromIconData(
                Icons.playlist_remove_rounded,
                color: Theme.of(sheet).colorScheme.error,
              ),
              title: Text(t.ptilo.download_history_delete_entry),
              onTap: () => run(
                () => controller.deleteDownloadHistoryItem(item.taskId),
              ),
            ),
          ],
        ),
      );
    },
  );
}

class PtiloDownloadHistorySliver extends StatelessWidget {
  const PtiloDownloadHistorySliver({
    super.key,
    required this.controller,
    required this.items,
    this.onOpenDetail,
  });

  final PtiloWorkspaceController controller;
  final List<PtiloDownloadHistoryItem> items;
  final ValueChanged<PtiloDownloadHistoryItem>? onOpenDetail;

  @override
  Widget build(BuildContext context) {
    if (items.isEmpty) {
      return SliverToBoxAdapter(
        child: VenireSurfaceCard(
          padding: EdgeInsets.zero,
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Center(child: Text(t.ptilo.download_history_empty)),
          ),
        ),
      );
    }

    return SliverList.separated(
      itemCount: items.length,
      separatorBuilder: (_, _) => const SizedBox(height: 8),
      itemBuilder: (context, idx) {
        final item = items[idx];
        return PtiloDownloadHistoryTile(
          key: ValueKey('downloads_history_item_${item.taskId}'),
          controller: controller,
          item: item,
          onOpenDetail: onOpenDetail == null ? null : () => onOpenDetail!(item),
        );
      },
    );
  }
}

class PtiloDownloadHistoryTile extends StatelessWidget {
  const PtiloDownloadHistoryTile({
    super.key,
    required this.controller,
    required this.item,
    this.onOpenDetail,
  });

  final PtiloWorkspaceController controller;
  final PtiloDownloadHistoryItem item;
  final VoidCallback? onOpenDetail;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final isWide = MediaQuery.sizeOf(context).width >= 560;
    final displayTitle = item.title.trim().isNotEmpty
        ? item.title.trim()
        : item.canonicalKey;
    final sourceLabel = item.sourceDisplayName.isNotEmpty
        ? item.sourceDisplayName
        : item.sourceId;
    final timeLabel = formatDownloadHistoryTimestamp(item.lastDownloadedAt);
    final sizeBytes = item.totalBytes > 0
        ? item.totalBytes
        : item.downloadedBytes;

    final (statusLabel, statusBg, statusFg) = switch (item.status) {
      'failed' => (
        t.ptilo.download_history_status_failed,
        scheme.errorContainer,
        scheme.onErrorContainer,
      ),
      'cancelled' => (
        t.ptilo.download_history_status_cancelled,
        scheme.surfaceContainerHighest,
        scheme.onSurfaceVariant,
      ),
      _ =>
        item.fileExists
            ? (
                t.ptilo.download_history_status_exists,
                scheme.secondaryContainer,
                scheme.onSecondaryContainer,
              )
            : (
                t.ptilo.download_history_status_missing,
                scheme.tertiaryContainer,
                scheme.onTertiaryContainer,
              ),
    };

    Widget badge(String text, {Color? bg, Color? fg}) => Container(
      padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2),
      decoration: BoxDecoration(
        color: bg ?? scheme.surfaceContainerHigh,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        text,
        style: textTheme.labelSmall?.copyWith(
          color: fg ?? scheme.onSurfaceVariant,
          fontWeight: FontWeight.w600,
        ),
      ),
    );

    Future<void> openMenu(Offset? anchor) => showPtiloDownloadHistoryMenu(
      context,
      controller: controller,
      item: item,
      onOpenDetail: onOpenDetail,
      anchorPosition: anchor,
    );

    final actionButtons = <Widget>[
      if (item.fileExists && item.destFilePath.trim().isNotEmpty)
        OutlinedButton.icon(
          style: OutlinedButton.styleFrom(
            visualDensity: VisualDensity.compact,
          ),
          onPressed: () => controller.openDownloadedFile(item.destFilePath),
          icon: const GlyphIcon(AppGlyphs.openExternal, size: 15),
          label: Text(t.ptilo.download_center_open),
        ),
      FilledButton.tonalIcon(
        key: ValueKey('downloads_history_redownload_${item.taskId}'),
        style: FilledButton.styleFrom(visualDensity: VisualDensity.compact),
        onPressed: () =>
            controller.redownloadFromHistory(item, context: context),
        icon: const GlyphIcon(AppGlyphs.download, size: 15),
        label: Text(t.ptilo.download_center_redownload),
      ),
      IconButton(
        tooltip: t.ptilo.download_history_delete_entry,
        visualDensity: VisualDensity.compact,
        onPressed: () => openMenu(null),
        icon: const Icon(Icons.more_horiz_rounded, size: 18),
      ),
    ];

    final contentColumn = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          displayTitle,
          maxLines: 2,
          overflow: TextOverflow.ellipsis,
          style: textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700),
        ),
        const SizedBox(height: 5),
        Wrap(
          spacing: 6,
          runSpacing: 4,
          children: [
            badge(sourceLabel),
            if (item.nativeId.isNotEmpty) badge('#${item.nativeId}'),
            if (sizeBytes > 0) badge(ptiloFormatBytes(sizeBytes)),
            if (timeLabel.isNotEmpty) badge(timeLabel),
            if (item.downloadCount > 1)
              badge(
                t.ptilo.download_history_count_badge(count: item.downloadCount),
                bg: scheme.primaryContainer,
                fg: scheme.onPrimaryContainer,
              ),
            badge(statusLabel, bg: statusBg, fg: statusFg),
            if (item.clearedFromQueueAt != null)
              badge(t.ptilo.download_history_cleared_from_queue),
          ],
        ),
      ],
    );

    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onSecondaryTapUp: (details) => openMenu(details.globalPosition),
      child: M3ECard(
        variant: M3ECardVariant.filled,
        color: scheme.surfaceContainerLow,
        padding: EdgeInsets.zero,
        child: InkWell(
          borderRadius: BorderRadius.circular(16),
          onTap: onOpenDetail,
          onLongPress: () => openMenu(null),
          child: Padding(
            padding: const EdgeInsets.all(12),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    ClipRRect(
                      borderRadius: BorderRadius.circular(12),
                      child: SizedBox(
                        width: 60,
                        height: 60,
                        child: ColoredBox(
                          color: scheme.surfaceContainerHighest,
                          child: PtiloDownloadThumbnail(
                            task: item.toTaskSummary(),
                            client: controller.client,
                            cacheWidth: 240,
                            placeholder: const Center(
                              child: Icon(Icons.image_outlined, size: 22),
                            ),
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(child: contentColumn),
                    if (isWide) ...[
                      const SizedBox(width: 8),
                      Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          for (var i = 0; i < actionButtons.length; i++) ...[
                            if (i > 0) const SizedBox(width: 6),
                            actionButtons[i],
                          ],
                        ],
                      ),
                    ],
                  ],
                ),
                if (!isWide) ...[
                  const SizedBox(height: 8),
                  Wrap(
                    spacing: 6,
                    runSpacing: 6,
                    alignment: WrapAlignment.end,
                    crossAxisAlignment: WrapCrossAlignment.center,
                    children: actionButtons,
                  ),
                ],
              ],
            ),
          ),
        ),
      ),
    );
  }
}
