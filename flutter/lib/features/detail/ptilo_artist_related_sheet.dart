import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// Parfait-style horizontal tag filter pill strip for the artist workspace.
class PtiloArtistTagFilterBar extends StatelessWidget {
  const PtiloArtistTagFilterBar({
    super.key,
    required this.facets,
    required this.activeTag,
    required this.onSelectTag,
  });

  final List<({String name, String? translatedName, int count})> facets;
  final String? activeTag;
  final ValueChanged<String?> onSelectTag;

  @override
  Widget build(BuildContext context) {
    if (facets.isEmpty) return const SizedBox.shrink();
    final activeLower = activeTag?.trim().toLowerCase();
    return SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      child: Row(
        children: [
          VenireAnimatedPill(
            key: const ValueKey('ptilo_artist_tag_filter_all'),
            label: t.ptilo.artist_filter_all,
            selected: activeLower == null || activeLower.isEmpty,
            onTap: () => onSelectTag(null),
          ),
          for (final facet in facets.take(18)) ...[
            const SizedBox(width: 6),
            VenireAnimatedPill(
              key: ValueKey('ptilo_artist_tag_filter_${facet.name}'),
              label: facet.translatedName != null &&
                      facet.translatedName!.isNotEmpty
                  ? '#${facet.translatedName} (${facet.count})'
                  : '#${facet.name} (${facet.count})',
              selected: activeLower == facet.name.toLowerCase(),
              onTap: () {
                final selected = activeLower == facet.name.toLowerCase();
                onSelectTag(selected ? null : facet.name);
              },
            ),
          ],
        ],
      ),
    );
  }
}

/// Related Artists modal sheet backed by Rust `user.related`,
/// built with VenireRecommendedCreatorCard preview cards.
Future<void> showPtiloRelatedArtistsSheet(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required String artistId,
  required String artistName,
}) async {
  controller.loadArtistRelated(artistId);
  await VenireAdaptiveSheet.show<void>(
    context: context,
    fitsContent: true,
    builder: (sheetCtx, _) {
      return VenireEnergyScope(
        family: VenireEnergyAccentFamily.violet,
        child: ListenableBuilder(
          listenable: controller,
          builder: (context, _) {
            final scheme = Theme.of(context).colorScheme;
            final textTheme = Theme.of(context).textTheme;
            final isEnergy =
                Theme.of(context).extension<VenireEnergyTheme>() != null;
            final items = controller.artistRelatedCache[artistId] ?? const [];
            final loading =
                controller.loadingArtistRelatedIds.contains(artistId);
            return ConstrainedBox(
              constraints: const BoxConstraints(maxHeight: 640),
              child: Padding(
                padding: const EdgeInsets.fromLTRB(16, 4, 16, 20),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Row(
                      children: [
                        if (isEnergy)
                          const VenireEnergyOverlapBadge(
                            icon: Icons.people_outline_rounded,
                            family: VenireEnergyAccentFamily.violet,
                            size: 34,
                          )
                        else
                          M3EShapeContainer(
                            kind: M3EShapeKind.clover4Leaf,
                            width: 34,
                            height: 34,
                            color: scheme.secondaryContainer,
                            child: Center(
                              child: GlyphIcon(
                                AppGlyphs.account,
                                size: 17,
                                color: scheme.onSecondaryContainer,
                              ),
                            ),
                          ),
                        const SizedBox(width: 10),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Row(
                                children: [
                                  Flexible(
                                    child: Text(
                                      t.ptilo.artist_related_title,
                                      maxLines: 1,
                                      overflow: TextOverflow.ellipsis,
                                      style: textTheme.titleMedium?.copyWith(
                                        fontWeight: FontWeight.w800,
                                      ),
                                    ),
                                  ),
                                  if (items.isNotEmpty) ...[
                                    const SizedBox(width: 8),
                                    VenireBadge(
                                      label: '${items.length}',
                                      tone: VenireTone.secondary,
                                      compact: true,
                                    ),
                                  ],
                                ],
                              ),
                              Text(
                                artistName,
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
                        IconButton.filledTonal(
                          key: const ValueKey('ptilo_related_artists_refresh'),
                          tooltip: t.ptilo.refresh_retry,
                          constraints: const BoxConstraints.tightFor(
                            width: 36,
                            height: 36,
                          ),
                          padding: EdgeInsets.zero,
                          style: IconButton.styleFrom(
                            backgroundColor: scheme.surfaceContainerHigh,
                            foregroundColor: scheme.onSurfaceVariant,
                          ),
                          onPressed: loading
                              ? null
                              : () => controller.loadArtistRelated(
                                  artistId,
                                  forceRefresh: true,
                                ),
                          icon: loading
                              ? const SizedBox(
                                  width: 16,
                                  height: 16,
                                  child: LoadingIndicatorM3E(),
                                )
                              : const GlyphIcon(AppGlyphs.refresh, size: 18),
                        ),
                      ],
                    ),
                    const SizedBox(height: 10),
                    if (loading && items.isNotEmpty)
                      const Padding(
                        padding: EdgeInsets.only(bottom: 8),
                        child: M3EProgressIndicator.linear(),
                      ),
                    if (loading && items.isEmpty)
                      Padding(
                        padding: const EdgeInsets.symmetric(vertical: 32),
                        child: Center(
                          child: Column(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              const SizedBox(
                                width: 28,
                                height: 28,
                                child: LoadingIndicatorM3E(),
                              ),
                              const SizedBox(height: 12),
                              Text(
                                t.ptilo.artist_related_loading,
                                style: textTheme.bodySmall?.copyWith(
                                  color: scheme.onSurfaceVariant,
                                ),
                              ),
                            ],
                          ),
                        ),
                      )
                    else if (items.isEmpty)
                      VenireEmptyState(
                        compact: true,
                        icon: Icons.people_outline_rounded,
                        title: t.ptilo.artist_related_empty,
                        energyFamily: VenireEnergyAccentFamily.violet,
                      )
                    else
                      Flexible(
                        child: LayoutBuilder(
                          builder: (context, constraints) {
                            final useGrid = constraints.maxWidth >= 600;
                            if (useGrid) {
                              return GridView.builder(
                                shrinkWrap: true,
                                gridDelegate:
                                    const SliverGridDelegateWithFixedCrossAxisCount(
                                      crossAxisCount: 2,
                                      mainAxisSpacing: 10,
                                      crossAxisSpacing: 10,
                                      mainAxisExtent: 206,
                                    ),
                                itemCount: items.length,
                                itemBuilder: (context, index) =>
                                    _buildRelatedArtistCard(
                                      context,
                                      sheetCtx: sheetCtx,
                                      controller: controller,
                                      user: items[index],
                                    ),
                              );
                            }
                            return ListView.separated(
                              shrinkWrap: true,
                              itemCount: items.length,
                              separatorBuilder: (_, _) =>
                                  const SizedBox(height: 10),
                              itemBuilder: (context, index) => SizedBox(
                                height: 206,
                                child: _buildRelatedArtistCard(
                                  context,
                                  sheetCtx: sheetCtx,
                                  controller: controller,
                                  user: items[index],
                                ),
                              ),
                            );
                          },
                        ),
                      ),
                  ],
                ),
              ),
            );
          },
        ),
      );
    },
  );
}

Widget _buildRelatedArtistCard(
  BuildContext context, {
  required BuildContext sheetCtx,
  required PtiloWorkspaceController controller,
  required PtiloUserSearchSummary user,
}) {
  final scheme = Theme.of(context).colorScheme;
  final targetId = user.resolvedArtistId;
  final followed =
      user.isFollowed || controller.followedArtistIds.contains(targetId);
  final subtitleText = user.account.isNotEmpty
      ? '@${user.account}'
      : user.sharedTags.isNotEmpty
      ? user.sharedTags.take(4).map((tag) => '#$tag').join(' · ')
      : null;

  // 优先展示接口返回的代表作缩略图，若为空则从本地已知作品池按画师 ID 补充
  final previewEntries = <({String url, Color top, Color bottom})>[
    for (final url in user.sampleIllustUrls.take(6))
      if (url.isNotEmpty)
        (
          url: url,
          top: scheme.surfaceContainerHighest,
          bottom: scheme.surfaceContainer,
        ),
  ];
  if (previewEntries.isEmpty) {
    for (final art in controller.knownArtworksPool) {
      if (art.artistId == targetId) {
        previewEntries.add((
          url: art.previewUrl,
          top: art.topColor,
          bottom: art.bottomColor,
        ));
        if (previewEntries.length >= 6) break;
      }
    }
  }

  void openArtist() {
    Navigator.of(sheetCtx).pop();
    controller.openArtistBubble(targetId, user.name);
  }

  return VenireRecommendedCreatorCard(
    key: ValueKey('ptilo_related_artist_$targetId'),
    name: user.name,
    width: double.infinity,
    serviceLabel: subtitleText,
    avatar: PtiloAvatarImage(
      url: user.avatarUrl,
      name: user.name,
      client: controller.client,
      size: 34,
    ),
    trailing: VenireAnimatedPill(
      selected: followed,
      minHeight: 30,
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      icon: followed ? Icons.check_rounded : Icons.add_rounded,
      label: followed ? t.ptilo.following : t.ptilo.followed_artists,
      onTap: () => controller.toggleFollowArtist(
        targetId,
        artistName: user.name,
        avatarUrl: user.avatarUrl,
      ),
    ),
    onTapArtist: openArtist,
    onTapPreview: (_) => openArtist(),
    emptyPreviewLabel: '点击进入画师主页浏览作品',
    previewChildren: [
      for (final item in previewEntries)
        PtiloAsyncImage(
          url: item.url,
          client: controller.client,
          fit: BoxFit.cover,
          isThumbnail: true,
          decodeLogicalWidth: 220,
          fallbackTopColor: item.top,
          fallbackBottomColor: item.bottom,
        ),
    ],
  );
}
