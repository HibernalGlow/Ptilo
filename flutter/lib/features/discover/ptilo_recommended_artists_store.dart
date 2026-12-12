import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommend_history_controller.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommendation_history_page.dart';
import 'package:ptilo_flutter/workspace/ptilo_special_panel_bubble_actions.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// The account-scoped feed in PtiloRecommendHistoryController also retains
/// artist preview works across visits. Entering this sheet never discards it.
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
    builder: (sheetContext, _) => VenireEnergyScope(
      family: VenireEnergyAccentFamily.violet,
      child: SafeArea(
        child: FractionallySizedBox(
          heightFactor: 0.88,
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
                controller.openSpecialPanelBubble(
                  SpecialPanelKind.recommendedArtists,
                  initialWindowMode: WorkspaceWindowMode.floating,
                );
              }
            },
          ),
        ),
      ),
    ),
  );
}

/// 推荐画师面板（支持模态抽屉与气泡工作区双形态，全面接入 VenireDesignSystem）。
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
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: controller,
      builder: (context, _) {
        final feed = controller.recommendHistory.feed(
          PtiloRecommendationType.artist,
        );
        final texts = context.t.ptilo;
        final scheme = Theme.of(context).colorScheme;
        final textTheme = Theme.of(context).textTheme;
        final isEnergy =
            Theme.of(context).extension<VenireEnergyTheme>() != null;

        return Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 12, 12, 10),
              child: Row(
                children: [
                  if (isEnergy)
                    const VenireEnergyOverlapBadge(
                      icon: Icons.people_outline_rounded,
                      family: VenireEnergyAccentFamily.violet,
                      size: 36,
                    )
                  else
                    M3EShapeContainer(
                      kind: M3EShapeKind.clover4Leaf,
                      width: 36,
                      height: 36,
                      color: scheme.secondaryContainer,
                      child: Center(
                        child: GlyphIcon(
                          AppGlyphs.account,
                          size: 18,
                          color: scheme.onSecondaryContainer,
                        ),
                      ),
                    ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Row(
                          children: [
                            Flexible(
                              child: Text(
                                texts.recommend_artists,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: textTheme.titleLarge?.copyWith(
                                  fontWeight: FontWeight.w800,
                                ),
                              ),
                            ),
                            if (feed.items.isNotEmpty) ...[
                              const SizedBox(width: 8),
                              VenireBadge(
                                label: '${feed.items.length}',
                                tone: VenireTone.secondary,
                                compact: true,
                              ),
                            ],
                          ],
                        ),
                        const SizedBox(height: 2),
                        Text(
                          feed.items.isNotEmpty
                              ? '${feed.items.length} 位推荐创作者 · 点击头像或代表作直达'
                              : '为你发现风格相近的新画师',
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: textTheme.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(width: 8),
                  Wrap(
                    spacing: 6,
                    crossAxisAlignment: WrapCrossAlignment.center,
                    children: [
                      IconButton.filledTonal(
                        tooltip: texts.recommend_history,
                        constraints: const BoxConstraints.tightFor(
                          width: 36,
                          height: 36,
                        ),
                        padding: EdgeInsets.zero,
                        style: IconButton.styleFrom(
                          backgroundColor: scheme.surfaceContainerHigh,
                          foregroundColor: scheme.onSurfaceVariant,
                        ),
                        icon: const GlyphIcon(AppGlyphs.history, size: 18),
                        onPressed: () => openPtiloRecommendationHistory(
                          context,
                          controller,
                          onOpenDetail,
                          filter: 2,
                        ),
                      ),
                      IconButton.filledTonal(
                        tooltip: texts.refresh,
                        constraints: const BoxConstraints.tightFor(
                          width: 36,
                          height: 36,
                        ),
                        padding: EdgeInsets.zero,
                        style: IconButton.styleFrom(
                          backgroundColor: scheme.surfaceContainerHigh,
                          foregroundColor: scheme.onSurfaceVariant,
                        ),
                        onPressed: feed.loading
                            ? null
                            : () => controller.loadAuxiliaryRecommendations(
                                PtiloRecommendationType.artist,
                                refresh: true,
                              ),
                        icon: feed.loading
                            ? const SizedBox(
                                width: 16,
                                height: 16,
                                child: LoadingIndicatorM3E(),
                              )
                            : const GlyphIcon(AppGlyphs.refresh, size: 18),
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
                ],
              ),
            ),
            if (feed.loading && feed.items.isNotEmpty)
              const M3EProgressIndicator.linear()
            else
              const VenireDivider(height: 1),
            Expanded(
              child: _buildBody(context, feed, texts),
            ),
          ],
        );
      },
    );
  }

  Widget _buildBody(
    BuildContext context,
    PtiloRecommendationFeed feed,
    dynamic texts,
  ) {
    if (controller.recommendHistory.accountId == 0) {
      return VenireEmptyState(
        icon: Icons.person_outline_rounded,
        title: texts.recommend_history_sign_in as String,
        energyFamily: VenireEnergyAccentFamily.violet,
      );
    }

    if (feed.loading && feed.items.isEmpty) {
      return const _RecommendedArtistsSkeletonList();
    }

    if (feed.items.isEmpty) {
      return VenireEmptyState(
        icon: Icons.people_outline_rounded,
        title: texts.recommend_history_empty as String,
        energyFamily: VenireEnergyAccentFamily.violet,
        action: FilledButton.tonalIcon(
          style: FilledButton.styleFrom(shape: const StadiumBorder()),
          onPressed: () => controller.loadAuxiliaryRecommendations(
            PtiloRecommendationType.artist,
            refresh: true,
          ),
          icon: const GlyphIcon(AppGlyphs.refresh, size: 16),
          label: Text(texts.refresh as String),
        ),
      );
    }

    return LayoutBuilder(
      builder: (context, constraints) {
        final width = constraints.maxWidth;
        final columns = width >= 1040 ? 3 : (width >= 660 ? 2 : 1);
        final hasMore = feed.nextOffset != null;

        return CustomScrollView(
          slivers: [
            SliverPadding(
              padding: const EdgeInsets.fromLTRB(16, 14, 16, 12),
              sliver: columns == 1
                  ? SliverList.separated(
                      itemCount: feed.items.length,
                      separatorBuilder: (_, _) => const SizedBox(height: 12),
                      itemBuilder: (context, index) => SizedBox(
                        height: 220,
                        child: _buildCreatorCard(context, feed.items[index]),
                      ),
                    )
                  : SliverGrid(
                      gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                        crossAxisCount: columns,
                        mainAxisSpacing: 12,
                        crossAxisSpacing: 12,
                        mainAxisExtent: 224,
                      ),
                      delegate: SliverChildBuilderDelegate(
                        (context, index) =>
                            _buildCreatorCard(context, feed.items[index]),
                        childCount: feed.items.length,
                      ),
                    ),
            ),
            if (hasMore)
              SliverToBoxAdapter(
                child: Padding(
                  padding: const EdgeInsets.fromLTRB(16, 4, 16, 28),
                  child: Center(
                    child: FilledButton.tonalIcon(
                      style: FilledButton.styleFrom(
                        shape: const StadiumBorder(),
                        padding: const EdgeInsets.symmetric(
                          horizontal: 20,
                          vertical: 10,
                        ),
                      ),
                      onPressed: feed.loading
                          ? null
                          : () => controller.loadAuxiliaryRecommendations(
                              PtiloRecommendationType.artist,
                              more: true,
                            ),
                      icon: feed.loading
                          ? const SizedBox(
                              width: 15,
                              height: 15,
                              child: LoadingIndicatorM3E(),
                            )
                          : const GlyphIcon(AppGlyphs.refresh, size: 16),
                      label: Text(texts.loading_more as String),
                    ),
                  ),
                ),
              )
            else
              const SliverToBoxAdapter(child: SizedBox(height: 20)),
          ],
        );
      },
    );
  }

  Widget _buildCreatorCard(
    BuildContext context,
    PtiloRecommendationSnapshot artist,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final texts = context.t.ptilo;
    final rawId = '${artist['id'] ?? ''}';
    final artistId = rawId.startsWith('artist:') ? rawId : 'artist:$rawId';
    final rawTitle = (artist['title'] as String?)?.trim() ?? '';
    final artistName = rawTitle.isNotEmpty ? rawTitle : '#$rawId';
    final avatarUrl = artist['previewUrl'] as String? ?? '';
    final works = (artist['works'] as List<Object?>? ?? const [])
        .whereType<PtiloRecommendationSnapshot>()
        .toList(growable: false);
    final isFollowed = controller.followedArtistIds.contains(artistId);

    void handleOpenArtist() {
      if (onOpenArtist != null) {
        onOpenArtist!(artistId, artistName);
      } else {
        controller.openArtistBubble(artistId, artistName);
      }
    }

    return VenireRecommendedCreatorCard(
      name: artistName,
      width: double.infinity,
      serviceLabel: works.isNotEmpty
          ? 'UID $rawId · ${works.length} 件代表作'
          : 'UID $rawId',
      avatar: PtiloAvatarImage(
        url: avatarUrl,
        name: artistName,
        client: controller.client,
        size: 34,
      ),
      trailing: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (isFollowed) ...[
            VenireBadge(
              label: texts.following,
              tone: VenireTone.primary,
              compact: true,
            ),
            const SizedBox(width: 4),
          ],
          GlyphIcon(
            AppGlyphs.chevronForward,
            size: 16,
            color: scheme.onSurfaceVariant,
          ),
        ],
      ),
      onTapArtist: handleOpenArtist,
      onTapPreview: (workIdx) {
        if (workIdx < 0 || workIdx >= works.length) return;
        onOpenDetail(
          controller.recommendationSnapshotArtwork(
            works[workIdx],
            PtiloRecommendationType.illust,
          ),
        );
      },
      previewChildren: [
        for (final work in works.take(6))
          PtiloAsyncImage(
            url: work['previewUrl'] as String? ?? '',
            client: controller.client,
            fit: BoxFit.cover,
            isThumbnail: true,
            decodeLogicalWidth: 240,
            fallbackTopColor: scheme.surfaceContainerHighest,
            fallbackBottomColor: scheme.surfaceContainer,
          ),
      ],
    );
  }
}

class _RecommendedArtistsSkeletonList extends StatelessWidget {
  const _RecommendedArtistsSkeletonList();

  @override
  Widget build(BuildContext context) {
    return ListView.separated(
      padding: const EdgeInsets.fromLTRB(16, 14, 16, 24),
      itemCount: 3,
      separatorBuilder: (_, _) => const SizedBox(height: 12),
      itemBuilder: (_, _) => const VenireSurfaceCard(
        variant: VenireSurfaceVariant.tonal,
        padding: EdgeInsets.all(12),
        pressFeedback: false,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                VenireSkeletonBox(
                  width: 34,
                  height: 34,
                  borderRadius: BorderRadius.all(Radius.circular(999)),
                ),
                SizedBox(width: 10),
                Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    VenireSkeletonBox(width: 120, height: 13),
                    SizedBox(height: 6),
                    VenireSkeletonBox(width: 84, height: 10),
                  ],
                ),
              ],
            ),
            SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  flex: 7,
                  child: VenireSkeletonBox(height: 142),
                ),
                SizedBox(width: 6),
                Expanded(
                  flex: 3,
                  child: VenireSkeletonBox(height: 142),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
