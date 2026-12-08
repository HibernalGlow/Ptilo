import 'package:flutter/material.dart';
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
          FilterChip(
            key: const ValueKey('ptilo_artist_tag_filter_all'),
            label: Text(t.ptilo.artist_filter_all),
            selected: activeLower == null || activeLower.isEmpty,
            shape: const StadiumBorder(),
            visualDensity: VisualDensity.compact,
            onSelected: (_) => onSelectTag(null),
          ),
          for (final facet in facets.take(18)) ...[
            const SizedBox(width: 6),
            FilterChip(
              key: ValueKey('ptilo_artist_tag_filter_${facet.name}'),
              label: Text(
                facet.translatedName != null &&
                        facet.translatedName!.isNotEmpty
                    ? '#${facet.translatedName} (${facet.count})'
                    : '#${facet.name} (${facet.count})',
              ),
              selected: activeLower == facet.name.toLowerCase(),
              shape: const StadiumBorder(),
              visualDensity: VisualDensity.compact,
              onSelected: (selected) =>
                  onSelectTag(selected ? facet.name : null),
            ),
          ],
        ],
      ),
    );
  }
}

/// PixEz-style Related Artists modal bottom sheet backed by Rust `user.related`.
Future<void> showPtiloRelatedArtistsSheet(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required String artistId,
  required String artistName,
}) async {
  controller.loadArtistRelated(artistId);
  await showModalBottomSheet<void>(
    context: context,
    isScrollControlled: true,
    showDragHandle: true,
    useSafeArea: true,
    builder: (sheetCtx) {
      return ListenableBuilder(
        listenable: controller,
        builder: (context, _) {
          final scheme = Theme.of(context).colorScheme;
          final textTheme = Theme.of(context).textTheme;
          final items = controller.artistRelatedCache[artistId] ?? const [];
          final loading = controller.loadingArtistRelatedIds.contains(artistId);
          return ConstrainedBox(
            constraints: const BoxConstraints(maxHeight: 520),
            child: Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 20),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      Expanded(
                        child: Text(
                          '${t.ptilo.artist_related_title} · $artistName',
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: textTheme.titleMedium?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                      IconButton.filledTonal(
                        key: const ValueKey('ptilo_related_artists_refresh'),
                        tooltip: t.ptilo.refresh_retry,
                        onPressed: loading
                            ? null
                            : () => controller.loadArtistRelated(
                                artistId,
                                forceRefresh: true,
                              ),
                        icon: const Icon(Icons.refresh_rounded, size: 18),
                      ),
                    ],
                  ),
                  const SizedBox(height: 10),
                  if (loading && items.isEmpty)
                    Padding(
                      padding: const EdgeInsets.symmetric(vertical: 32),
                      child: Center(
                        child: Column(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            const M3EProgressIndicator.linear(),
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
                    Padding(
                      padding: const EdgeInsets.symmetric(vertical: 32),
                      child: Center(
                        child: Text(
                          t.ptilo.artist_related_empty,
                          style: textTheme.bodyMedium?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ),
                    )
                  else
                    Flexible(
                      child: ListView.separated(
                        shrinkWrap: true,
                        itemCount: items.length,
                        separatorBuilder: (_, _) => const SizedBox(height: 6),
                        itemBuilder: (context, index) {
                          final user = items[index];
                          final targetId = 'artist:${user.id}';
                          final followed =
                              user.isFollowed ||
                              controller.followedArtistIds.contains(targetId);
                          return Material(
                            color: scheme.surfaceContainerLow,
                            borderRadius: BorderRadius.circular(18),
                            clipBehavior: Clip.antiAlias,
                            child: ListTile(
                              key: ValueKey('ptilo_related_artist_${user.id}'),
                              leading: PtiloAvatarImage(
                                url: user.avatarUrl,
                                name: user.name,
                                client: controller.client,
                                size: 38,
                              ),
                              title: Text(
                                user.name,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                              ),
                              subtitle: user.account.isNotEmpty
                                  ? Text(
                                      '@${user.account}',
                                      maxLines: 1,
                                      overflow: TextOverflow.ellipsis,
                                    )
                                  : null,
                              trailing: FilledButton.tonal(
                                style: FilledButton.styleFrom(
                                  shape: const StadiumBorder(),
                                  visualDensity: VisualDensity.compact,
                                ),
                                onPressed: () =>
                                    controller.toggleFollowArtist(targetId),
                                child: Text(
                                  followed
                                      ? t.ptilo.following
                                      : t.ptilo.followed_artists,
                                ),
                              ),
                              onTap: () {
                                Navigator.of(sheetCtx).pop();
                                controller.openArtistBubble(
                                  targetId,
                                  user.name,
                                );
                              },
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
      );
    },
  );
}
