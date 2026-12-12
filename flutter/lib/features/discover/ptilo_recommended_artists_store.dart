import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommendation_history_page.dart';
import 'package:ptilo_flutter/workspace/ptilo_special_panel_bubble_actions.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// The account-scoped feed in PtiloRecommendHistoryController also retains
/// artist preview works across visits. Entering this dialog never discards it.
Future<void> showPtiloArtistRecommendations(
  BuildContext context,
  PtiloWorkspaceController controller,
  ValueChanged<PtiloArtworkItem> onOpenDetail, {
  VoidCallback? onPopOutToBubble,
}) async {
  controller.loadAuxiliaryRecommendations(PtiloRecommendationType.artist);
  await VenireAdaptiveSheet.show<void>(
    context: context,
    fitsContent: false,
    builder: (sheetContext, _) => SafeArea(
      child: FractionallySizedBox(
        heightFactor: 0.86,
        child: PtiloArtistRecommendationsPanel(
          controller: controller,
          onOpenDetail: (art) {
            Navigator.pop(sheetContext);
            onOpenDetail(art);
          },
          onOpenArtist: (artistId, artistName) {
            Navigator.pop(sheetContext);
            controller.openArtistBubble(artistId, artistName);
          },
          onPopOutToBubble: () {
            Navigator.pop(sheetContext);
            if (onPopOutToBubble != null) {
              onPopOutToBubble();
            } else {
              controller.bubbles.openSpecialPanel(
                SpecialPanelKind.recommendedArtists,
                initialWindowMode: WorkspaceWindowMode.floating,
              );
            }
          },
        ),
      ),
    ),
  );
}

/// 1:1 对齐原版 `PtiloRecommendedArtistsDialog.kt`（支持模态弹窗与气泡宿主双形态）。
class PtiloArtistRecommendationsPanel extends StatelessWidget {
  const PtiloArtistRecommendationsPanel({
    super.key,
    required this.controller,
    required this.onOpenDetail,
    this.onOpenArtist,
    this.onPopOutToBubble,
    this.onMinimizeBubble,
    this.onCloseBubble,
    this.onToggleFloating,
    this.isFloatingWindow = false,
  });

  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final void Function(String artistId, String artistName)? onOpenArtist;
  final VoidCallback? onPopOutToBubble;
  final VoidCallback? onMinimizeBubble;
  final VoidCallback? onCloseBubble;
  final VoidCallback? onToggleFloating;
  final bool isFloatingWindow;

  @override
  Widget build(BuildContext context) => ListenableBuilder(
    listenable: controller,
    builder: (context, _) {
      final feed = controller.recommendHistory.feed(
        PtiloRecommendationType.artist,
      );
      final texts = context.t.ptilo;
      final color = Theme.of(context).colorScheme.surfaceContainerHighest;
      return Column(
        children: [
          ListTile(
            title: Text(texts.recommend_artists),
            trailing: Wrap(
              spacing: 4,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                IconButton(
                  tooltip: texts.recommend_history,
                  icon: const GlyphIcon(AppGlyphs.history),
                  onPressed: () => openPtiloRecommendationHistory(
                    context,
                    controller,
                    onOpenDetail,
                    filter: 2,
                  ),
                ),
                IconButton(
                  tooltip: texts.refresh,
                  icon: const GlyphIcon(AppGlyphs.refresh),
                  onPressed: feed.loading
                      ? null
                      : () => controller.loadAuxiliaryRecommendations(
                          PtiloRecommendationType.artist,
                          refresh: true,
                        ),
                ),
                PtiloSpecialPanelBubbleActions(
                  onPopOutToBubble: onPopOutToBubble,
                  onMinimizeBubble: onMinimizeBubble,
                  onCloseBubble: onCloseBubble,
                  onToggleFloating: onToggleFloating,
                  isFloating: isFloatingWindow,
                ),
              ],
            ),
          ),
          if (feed.loading) const M3EProgressIndicator.linear(),
          Expanded(
            child: ListView(
              padding: const EdgeInsets.all(12),
              children: [
                if (controller.recommendHistory.accountId == 0)
                  Text(texts.recommend_history_sign_in),
                if (feed.items.isEmpty && !feed.loading)
                  Text(texts.recommend_history_empty),
                for (final artist in feed.items)
                  M3ECard(
                    variant: M3ECardVariant.filled,
                    child: Column(
                      children: [
                        ListTile(
                          leading: SizedBox(
                            width: 40,
                            height: 40,
                            child: ClipOval(
                              child: PtiloAsyncImage(
                                url: artist['previewUrl'] as String? ?? '',
                                client: controller.client,
                                fit: BoxFit.cover,
                                isThumbnail: true,
                                decodeLogicalWidth: 48,
                                fallbackTopColor: color,
                                fallbackBottomColor: color,
                              ),
                            ),
                          ),
                          title: Text(
                            artist['title'] as String? ?? '#${artist['id']}',
                          ),
                          onTap: () {
                            final artistId = 'artist:${artist['id']}';
                            final artistName =
                                artist['title'] as String? ?? '';
                            if (onOpenArtist != null) {
                              onOpenArtist!(artistId, artistName);
                            } else {
                              controller.openArtistBubble(artistId, artistName);
                            }
                          },
                        ),
                        Padding(
                          padding: const EdgeInsets.all(8),
                          child: Row(
                            children: [
                              for (final work
                                  in (artist['works'] as List<Object?>? ??
                                          const [])
                                      .whereType<PtiloRecommendationSnapshot>()
                                      .take(3))
                                Expanded(
                                  child: Padding(
                                    padding: const EdgeInsets.all(3),
                                    child: AspectRatio(
                                      aspectRatio: 1,
                                      child: InkWell(
                                        onTap: () => onOpenDetail(
                                          controller
                                              .recommendationSnapshotArtwork(
                                                work,
                                                PtiloRecommendationType.illust,
                                              ),
                                        ),
                                        child: PtiloAsyncImage(
                                          url:
                                              work['previewUrl'] as String? ??
                                              '',
                                          client: controller.client,
                                          fit: BoxFit.cover,
                                          isThumbnail: true,
                                          decodeLogicalWidth: 180,
                                          fallbackTopColor: color,
                                          fallbackBottomColor: color,
                                        ),
                                      ),
                                    ),
                                  ),
                                ),
                            ],
                          ),
                        ),
                      ],
                    ),
                  ),
                if (feed.nextOffset != null)
                  Center(
                    child: FilledButton.tonal(
                      onPressed: feed.loading
                          ? null
                          : () => controller.loadAuxiliaryRecommendations(
                              PtiloRecommendationType.artist,
                              more: true,
                            ),
                      child: Text(texts.loading_more),
                    ),
                  ),
              ],
            ),
          ),
        ],
      );
    },
  );
}
