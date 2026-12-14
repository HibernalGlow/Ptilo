import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_side_detail/venire_side_detail.dart';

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
    this.onBatchAddReactions,
    this.onBatchRemoveReactions,
  });

  final int selectedCount;
  final int totalCount;
  final VoidCallback onSelectAll;
  final VoidCallback onBatchBookmark;
  final VoidCallback onBatchKeep;
  final VoidCallback onBatchDownload;
  final VoidCallback onExitSelection;
  final VoidCallback? onBatchAddReactions;
  final VoidCallback? onBatchRemoveReactions;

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
                  icon: const GlyphIcon(AppGlyphs.heart, fill: 1.0),
                  label: Text(labels.bookmark),
                ),
                ConnectedButtonItem(
                  key: const ValueKey('artist_batch_keep_btn'),
                  enabled: selectedCount > 0,
                  onPressed: selectedCount == 0 ? null : onBatchKeep,
                  icon: const GlyphIcon(AppGlyphs.bookmark, fill: 1.0),
                  label: Text(labels.keep),
                ),
                ConnectedButtonItem(
                  key: const ValueKey('artist_batch_download_btn'),
                  enabled: selectedCount > 0,
                  onPressed: selectedCount == 0 ? null : onBatchDownload,
                  icon: const GlyphIcon(AppGlyphs.download),
                  label: Text(labels.artist_workspace_download),
                ),
              ],
            ),
            if (onBatchAddReactions != null || onBatchRemoveReactions != null)
              ConnectedButtonGroup(
                size: ConnectedButtonSize.s,
                items: [
                  if (onBatchAddReactions != null)
                    ConnectedButtonItem(
                      key: const ValueKey('artist_batch_add_reactions_btn'),
                      enabled: selectedCount > 0,
                      onPressed: selectedCount == 0
                          ? null
                          : onBatchAddReactions,
                      icon: const Icon(Icons.add_reaction_outlined, size: 17),
                      label: Text(labels.reaction_batch_add),
                    ),
                  if (onBatchRemoveReactions != null)
                    ConnectedButtonItem(
                      key: const ValueKey('artist_batch_remove_reactions_btn'),
                      enabled: selectedCount > 0,
                      onPressed: selectedCount == 0
                          ? null
                          : onBatchRemoveReactions,
                      icon: const Icon(
                        Icons.remove_circle_outline_rounded,
                        size: 17,
                      ),
                      label: Text(labels.reaction_batch_remove),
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
              icon: const GlyphIcon(AppGlyphs.close),
            ),
          ],
        ),
      ),
    );
  }
}

/// 桌面/平板画师气泡内多作品 Tab 条（复用 `venire_side_detail` 内嵌标签条）。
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
    return VenireSideDetailTabStrip(
      stripKey: const ValueKey('ptilo_artist_artwork_tab_strip'),
      maxTabWidth: 180,
      leading: VenireAnimatedPill(
        icon: Icons.grid_view_rounded,
        label: '作品墙',
        selected: false,
        onTap: onBackToGrid,
      ),
      tabs: [
        for (final art in openArtworks)
          VenireSideDetailTab(
            id: art.id,
            label: art.title,
            itemKey: ValueKey('artist_artwork_tab_${art.id}'),
          ),
      ],
      activeTabId: activeArtworkId,
      onSelectTab: onSelectArtwork,
    );
  }
}
