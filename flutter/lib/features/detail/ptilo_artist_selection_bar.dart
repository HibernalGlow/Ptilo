import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 复刻 CMP `PtiloWorkspaceSelectionControls.kt`：
/// 在画师气泡工作空间内提供批量多选操作条（全选 / 批量收藏 / 批量 Keep / 批量下载 / 退出多选）。
class PtiloArtistSelectionBar extends StatelessWidget {
  const PtiloArtistSelectionBar({
    super.key,
    required this.selectedCount,
    required this.totalCount,
    required this.onSelectAll,
    required this.onBatchBookmark,
    required this.onBatchKeep,
    required this.onBatchDownload,
    required this.onExitSelection,
  });

  final int selectedCount;
  final int totalCount;
  final VoidCallback onSelectAll;
  final VoidCallback onBatchBookmark;
  final VoidCallback onBatchKeep;
  final VoidCallback onBatchDownload;
  final VoidCallback onExitSelection;

  @override
  Widget build(BuildContext context) {
    final labels = context.t.ptilo;
    final scheme = Theme.of(context).colorScheme;
    // 与气泡底栏同一胶囊语言：surfaceContainerHigh + outlineVariant 描边。
    return Material(
      key: const ValueKey('ptilo_artist_selection_bar'),
      color: scheme.surfaceContainerHigh,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(VenireShapes.full),
        side: BorderSide(color: scheme.outlineVariant),
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
        child: Wrap(
          spacing: 8,
          runSpacing: 6,
          crossAxisAlignment: WrapCrossAlignment.center,
          children: [
            Text(
              labels.selected_ratio
                  .replaceAll('{selected}', '$selectedCount')
                  .replaceAll('{total}', '$totalCount'),
              style: Theme.of(context).textTheme.labelLarge?.copyWith(
                color: scheme.onSurface,
                fontWeight: FontWeight.w800,
              ),
            ),
            TextButton(
              onPressed: onSelectAll,
              child: Text(
                selectedCount >= totalCount
                    ? labels.deselect_all
                    : labels.select_all,
              ),
            ),
            ConnectedButtonGroup(
              size: ConnectedButtonSize.s,
              items: [
                ConnectedButtonItem(
                  key: const ValueKey('artist_batch_bookmark_btn'),
                  enabled: selectedCount > 0,
                  onPressed: selectedCount == 0 ? null : onBatchBookmark,
                  icon: const Icon(Icons.favorite_rounded),
                  label: Text(labels.bookmark),
                ),
                ConnectedButtonItem(
                  key: const ValueKey('artist_batch_keep_btn'),
                  enabled: selectedCount > 0,
                  onPressed: selectedCount == 0 ? null : onBatchKeep,
                  icon: const Icon(Icons.bookmark_added_rounded),
                  label: Text(labels.keep),
                ),
                ConnectedButtonItem(
                  key: const ValueKey('artist_batch_download_btn'),
                  enabled: selectedCount > 0,
                  onPressed: selectedCount == 0 ? null : onBatchDownload,
                  icon: const Icon(Icons.download_rounded),
                  label: Text(labels.artist_workspace_download),
                ),
              ],
            ),
            IconButton.filledTonal(
              tooltip: labels.artist_workspace_finish_selection,
              constraints: const BoxConstraints.tightFor(width: 38, height: 38),
              padding: EdgeInsets.zero,
              iconSize: 18,
              style: IconButton.styleFrom(
                backgroundColor: scheme.errorContainer,
                foregroundColor: scheme.onErrorContainer,
              ),
              onPressed: onExitSelection,
              icon: const Icon(Icons.close_rounded),
            ),
          ],
        ),
      ),
    );
  }
}

/// 桌面/平板画师气泡内多作品 Tab 条（对齐 CMP `PtiloArtistWorkspaceHost.kt` 的 `artworkTabs`）。
class PtiloArtistArtworkTabStrip extends StatelessWidget {
  const PtiloArtistArtworkTabStrip({
    super.key,
    required this.openArtworks,
    required this.activeArtworkId,
    required this.onSelectArtwork,
    required this.onBackToGrid,
  });

  final List<PtiloArtworkItem> openArtworks;
  final String? activeArtworkId;
  final ValueChanged<String> onSelectArtwork;
  final VoidCallback onBackToGrid;

  @override
  Widget build(BuildContext context) {
    if (openArtworks.isEmpty) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    return Material(
      key: const ValueKey('ptilo_artist_artwork_tab_strip'),
      color: scheme.surfaceContainerLow,
      child: SizedBox(
        height: 44,
        child: ListView(
          scrollDirection: Axis.horizontal,
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
          children: [
            ActionChip(
              avatar: const Icon(Icons.grid_view_rounded, size: 15),
              label: const Text('作品墙'),
              onPressed: onBackToGrid,
            ),
            const SizedBox(width: 6),
            for (final art in openArtworks) ...[
              ChoiceChip(
                key: ValueKey('artist_artwork_tab_${art.id}'),
                selected: art.id == activeArtworkId,
                label: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 180),
                  child: Text(
                    art.title,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                  ),
                ),
                onSelected: (_) => onSelectArtwork(art.id),
              ),
              const SizedBox(width: 6),
            ],
          ],
        ),
      ),
    );
  }
}
