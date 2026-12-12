import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_dialogs.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 对齐原版 `PtiloPersonalProfileDialog`（`57_dialog_personal_profile.png`）。
Future<void> showPtiloPersonalProfileDialog(
  BuildContext context,
  PtiloWorkspaceController controller, {
  required VoidCallback onOpenLibrary,
  required VoidCallback onOpenFollowing,
}) {
  return showVenireOverlay<void>(
    context: context,
    builder: (_) => _PtiloPersonalProfileDialog(
      controller: controller,
      onOpenLibrary: onOpenLibrary,
      onOpenFollowing: onOpenFollowing,
    ),
  );
}

class _PtiloPersonalProfileDialog extends StatefulWidget {
  const _PtiloPersonalProfileDialog({
    required this.controller,
    required this.onOpenLibrary,
    required this.onOpenFollowing,
  });

  final PtiloWorkspaceController controller;
  final VoidCallback onOpenLibrary;
  final VoidCallback onOpenFollowing;

  @override
  State<_PtiloPersonalProfileDialog> createState() =>
      _PtiloPersonalProfileDialogState();
}

class _PtiloPersonalProfileDialogState
    extends State<_PtiloPersonalProfileDialog> {
  int _activeTab = 0;

  PtiloArtworkItem _synthArtwork(
    PtiloWorkspaceController c,
    String id,
    String title,
    String author,
    String cover,
    int pages,
  ) {
    return c.knownArtworksPool.firstWhere(
      (a) => a.id == id,
      orElse: () => PtiloArtworkItem(
        id: id,
        title: title,
        translatedTitle: title,
        artistId: 'artist:$author',
        artistName: author,
        translatedArtistName: author,
        width: 900,
        height: 1200,
        pageCount: pages,
        bookmarkCount: 0,
        tags: const [],
        topColor: const Color(0xFFB4E3EA),
        bottomColor: const Color(0xFF6DA6B0),
        artistStatus: const ArtistStatusSnapshot(
          state: ArtistRelationshipState.neutral,
        ),
        previewUrl: cover,
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final c = widget.controller;
    return ListenableBuilder(
      listenable: c,
      builder: (context, _) {
    final width = VenireViewportScope.widthOf(context);
    final isPhone = width < 600;
    final dlgWidth = isPhone ? width * 0.96 : math.min(width * 0.86, 1020.0);
    final dlgHeight =
        MediaQuery.sizeOf(context).height * (isPhone ? 0.92 : 0.88);

    final bookmarks = c.activeBookmarkList;
    final ownWorks = c.knownArtworksPool;
    final watchLater = [
      for (final wl in c.watchLaterItems)
        _synthArtwork(
          c,
          wl.workId.toString(),
          wl.title,
          wl.authorName,
          wl.coverUrl,
          1,
        ),
    ];
    final history = [
      for (final h in c.browseHistory)
        _synthArtwork(
          c,
          h.workId.toString(),
          h.title,
          h.authorName,
          h.coverUrl,
          h.pageCount,
        ),
    ];

    final profileScopeKey = 'profile:$_activeTab';
    final rawActiveItems = switch (_activeTab) {
      0 => bookmarks,
      1 => ownWorks,
      2 => watchLater,
      _ => history,
    };
    final activeItems = c.filterCollectionWithUnified(
      scope: 'profile',
      scopeKey: profileScopeKey,
      items: rawActiveItems,
    );

    return Dialog(
      key: const ValueKey('ptilo_personal_profile_dialog'),
      insetPadding: EdgeInsets.symmetric(
        horizontal: isPhone ? 8 : 24,
        vertical: isPhone ? 16 : 24,
      ),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(28)),
      backgroundColor: scheme.surface,
      child: SizedBox(
        width: dlgWidth,
        height: dlgHeight,
        child: Padding(
          padding: EdgeInsets.all(isPhone ? 14 : 22),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Material(
                color: scheme.surfaceContainerLow,
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(24),
                ),
                child: Padding(
                  padding: EdgeInsets.all(isPhone ? 14 : 18),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          PtiloAvatarImage(
                            url: c.resolvedActiveAccountProfile.avatarUrl,
                            name: c.resolvedActiveAccountProfile.authenticated
                                ? c.resolvedActiveAccountProfile.displayName
                                : t.ptilo.guest,
                            client: c.client,
                            size: isPhone ? 52 : 64,
                          ),
                          const SizedBox(width: 14),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Row(
                                  children: [
                                    Flexible(
                                      child: Text(
                                        c.resolvedActiveAccountProfile
                                                .authenticated
                                            ? c
                                                  .resolvedActiveAccountProfile
                                                  .displayName
                                            : t.ptilo.not_signed_in_guest,
                                        maxLines: 1,
                                        overflow: TextOverflow.ellipsis,
                                        style:
                                            (isPhone
                                                    ? textTheme.titleLarge
                                                    : textTheme.headlineSmall)
                                                ?.copyWith(
                                                  fontWeight: FontWeight.w800,
                                                ),
                                      ),
                                    ),
                                    if (c
                                            .resolvedActiveAccountProfile
                                            .authenticated &&
                                        c
                                            .resolvedActiveAccountProfile
                                            .isPremium) ...[
                                      const SizedBox(width: 8),
                                      Container(
                                        padding: const EdgeInsets.symmetric(
                                          horizontal: 8,
                                          vertical: 2,
                                        ),
                                        decoration: BoxDecoration(
                                          color: scheme.tertiaryContainer,
                                          borderRadius: BorderRadius.circular(
                                            999,
                                          ),
                                        ),
                                        child: Text(
                                          'Premium',
                                          style: textTheme.labelSmall?.copyWith(
                                            color: scheme.onTertiaryContainer,
                                            fontWeight: FontWeight.w700,
                                          ),
                                        ),
                                      ),
                                    ],
                                  ],
                                ),
                                const SizedBox(height: 2),
                                Text(
                                  c.resolvedActiveAccountProfile.authenticated
                                      ? (c
                                                .resolvedActiveAccountProfile
                                                .accountHandle
                                                .isNotEmpty
                                            ? '@${c.resolvedActiveAccountProfile.accountHandle} · UID ${c.resolvedActiveAccountProfile.userId ?? ''}'
                                            : 'UID ${c.resolvedActiveAccountProfile.userId ?? ''}')
                                      : t.ptilo.browsing_the_public_tour_feed,
                                  style: textTheme.bodySmall?.copyWith(
                                    color: scheme.onSurfaceVariant,
                                  ),
                                ),
                              ],
                            ),
                          ),
                          if (!isPhone) ...[
                            FilledButton.tonal(
                              onPressed: () {
                                Navigator.of(context).pop();
                                widget.onOpenFollowing();
                              },
                              style: FilledButton.styleFrom(
                                shape: const StadiumBorder(),
                              ),
                              child: Text(
                                '${t.ptilo.followed_artists} (${c.followedArtistIds.length})',
                              ),
                            ),
                            const SizedBox(width: 8),
                            OutlinedButton(
                              onPressed: () {
                                Navigator.of(context).pop();
                                showPtiloAuthManageDialog(context, c);
                              },
                              style: OutlinedButton.styleFrom(
                                shape: const StadiumBorder(),
                              ),
                              child: Text(t.ptilo.switch_account),
                            ),
                            const SizedBox(width: 6),
                          ],
                          IconButton.filledTonal(
                            onPressed: c.hydrateFromBackend,
                            icon: const GlyphIcon(AppGlyphs.refresh, size: 18),
                            tooltip: t.ptilo.refresh,
                          ),
                          const SizedBox(width: 4),
                          IconButton.filledTonal(
                            onPressed: () => Navigator.of(context).pop(),
                            icon: const GlyphIcon(AppGlyphs.close, size: 18),
                            tooltip: t.ptilo.close,
                          ),
                        ],
                      ),
                      if (isPhone) ...[
                        const SizedBox(height: 10),
                        Row(
                          children: [
                            Expanded(
                              child: FilledButton.tonal(
                                onPressed: () {
                                  Navigator.of(context).pop();
                                  widget.onOpenFollowing();
                                },
                                style: FilledButton.styleFrom(
                                  shape: const StadiumBorder(),
                                ),
                                child: Text(
                                  '${t.ptilo.followed_artists} (${c.followedArtistIds.length})',
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                ),
                              ),
                            ),
                            const SizedBox(width: 8),
                            Expanded(
                              child: OutlinedButton(
                                onPressed: () {
                                  Navigator.of(context).pop();
                                  showPtiloAuthManageDialog(context, c);
                                },
                                style: OutlinedButton.styleFrom(
                                  shape: const StadiumBorder(),
                                ),
                                child: Text(
                                  t.ptilo.switch_account,
                                  maxLines: 1,
                                ),
                              ),
                            ),
                          ],
                        ),
                      ],
                      const SizedBox(height: 10),
                      Wrap(
                        spacing: 8,
                        runSpacing: 6,
                        children: [
                          _ProfileStatPill(
                            value: '${bookmarks.length}',
                            label: t.ptilo.cloud_bookmark,
                            onTap: () => setState(() => _activeTab = 0),
                          ),
                          _ProfileStatPill(
                            value: '${ownWorks.length}',
                            label: t.ptilo.illustrations,
                            onTap: () => setState(() => _activeTab = 1),
                          ),
                          _ProfileStatPill(
                            value: '${c.followedArtistIds.length}',
                            label: t.ptilo.followed_artists,
                            onTap: () {
                              Navigator.of(context).pop();
                              widget.onOpenFollowing();
                            },
                          ),
                          _ProfileStatPill(
                            value: '${c.watchLaterItems.length}',
                            label: t.ptilo.watch_later,
                            onTap: () => setState(() => _activeTab = 2),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              ),
              const SizedBox(height: 12),
              Row(
                children: [
                  Expanded(
                    child: SingleChildScrollView(
                      scrollDirection: Axis.horizontal,
                      child: ConnectedButtonGroup.singleSelect<int>(
                        size: ConnectedButtonSize.s,
                        selected: _activeTab,
                        onChanged: (idx) => setState(() => _activeTab = idx),
                        options: [
                          ConnectedButtonOption<int>(
                            value: 0,
                            label: Text(
                              '${t.ptilo.cloud_bookmark} (${bookmarks.length})',
                            ),
                          ),
                          ConnectedButtonOption<int>(
                            value: 1,
                            label: Text(
                              '${t.ptilo.illustrations} (${ownWorks.length})',
                            ),
                          ),
                          ConnectedButtonOption<int>(
                            value: 2,
                            label: Text(t.ptilo.watch_later),
                          ),
                          ConnectedButtonOption<int>(
                            value: 3,
                            label: Text(
                              '${t.ptilo.browse_history} (${history.length})',
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  PtiloCollectionFilterButton(
                    controller: c,
                    scopeKey: profileScopeKey,
                    title: '个人收藏与历史筛选',
                    subtitle: '共享搜索筛选全部能力，在当前列表内即时过滤',
                    totalCount: rawActiveItems.length,
                    compact: isPhone,
                  ),
                ],
              ),
              if (c.collectionFilterFor(profileScopeKey).isActive) ...[
                const SizedBox(height: 8),
                PtiloCollectionActiveFilterChips(
                  controller: c,
                  scopeKey: profileScopeKey,
                  totalCount: rawActiveItems.length,
                  filteredCount: activeItems.length,
                ),
              ],
              const SizedBox(height: 12),
              Expanded(
                child: activeItems.isEmpty
                    ? Center(
                        child: Text(
                          t.ptilo.no_artworks_in_this_category_yet_bubble_workspace_keep_alive_running,
                          style: textTheme.bodyMedium?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      )
                    : CustomScrollView(
                        slivers: [
                          SliverLayoutBuilder(
                            builder: (context, constraints) {
                              final layout = c.layoutMode;
                              final spacing = resolvePtiloGridSpacing(context);
                              if (layout == PtiloFeedLayoutMode.stream) {
                                return buildPtiloStandardSocialFeedSliver(
                                  context,
                                  items: activeItems,
                                  width: constraints.crossAxisExtent,
                                  spacing: spacing,
                                  client: c.client,
                                  sourcePrefix: 'profile',
                                  bookmarkCue: c.bookmarkCue,
                                  isBookmarked: (art) =>
                                      c.bookmarkedIds.contains(art.id),
                                  isKept: (art) =>
                                      c.keptIds.contains(art.numericId),
                                  favoriteTags: c.favoriteTags,
                                  blockedTags: c.mutedTags.toSet(),
                                  onOpenDetail: (_) {
                                    Navigator.of(context).pop();
                                    widget.onOpenLibrary();
                                  },
                                  onToggleBookmark: c.toggleBookmark,
                                  onToggleKeep: c.toggleKeep,
                                  onOpenArtist: (artistId, artistName) {
                                    Navigator.of(context).pop();
                                    c.openArtistBubble(artistId, artistName);
                                  },
                                  onQuickDownload: c.enqueueDownload,
                                  onToggleFavoriteTag: c.toggleFavoriteTag,
                                  onToggleMuteTag: (tag) =>
                                      c.mutedTags.contains(tag)
                                      ? c.removeMuteTag(tag)
                                      : c.addMuteTag(tag),
                                  onOpenInBubble: c.pinArtworkToBubble,
                                );
                              }
                              final cols = resolvePtiloWaterfallColumns(
                                context,
                                width: constraints.crossAxisExtent,
                                layoutMode: layout,
                                densityOffset: c.densityOffset,
                              );
                              return PtiloSliverMasonryGrid<PtiloArtworkItem>(
                                items: activeItems,
                                columnCount: cols,
                                mainAxisSpacing: spacing,
                                crossAxisSpacing: spacing,
                                itemBuilder: (context, art, _) =>
                                    PtiloOverlayArtworkCard(
                                      artwork: art,
                                      onOpenInBubble: () => c.pinArtworkToBubble(art),
                                      client: c.client,
                                      sourcePrefix: 'profile',
                                      bookmarkCue: c.bookmarkCue,
                                      bookmarked: c.bookmarkedIds.contains(
                                        art.id,
                                      ),
                                      isKept: c.keptIds.contains(art.numericId),
                                      infoStyle: c.cardInfoStyle,
                                      enableDragFollow: c.cardDragFollow,
                                      aspectRatio: computePtiloAspectRatio(
                                        width: art.width,
                                        height: art.height,
                                        mode: layout == PtiloFeedLayoutMode.grid
                                            ? PtiloCardAspectMode.square
                                            : c.cardAspectMode,
                                      ),
                                      favoriteTags: c.favoriteTags,
                                      blockedTags: c.mutedTags.toSet(),
                                      onOpenDetail: () {
                                        Navigator.of(context).pop();
                                        widget.onOpenLibrary();
                                      },
                                      onToggleBookmark: () =>
                                          c.toggleBookmark(art),
                                      onOpenArtist: () {
                                        Navigator.of(context).pop();
                                        c.openArtistBubble(
                                          art.artistId,
                                          art.artistName,
                                        );
                                      },
                                      onQuickDownload: () =>
                                          c.enqueueDownload(art),
                                    ),
                              );
                            },
                          ),
                        ],
                      ),
              ),
            ],
          ),
        ),
      ),
    );
      },
    );
  }
}

class _ProfileStatPill extends StatelessWidget {
  const _ProfileStatPill({
    required this.value,
    required this.label,
    required this.onTap,
  });

  final String value;
  final String label;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return ActionChip(
      onPressed: onTap,
      shape: const StadiumBorder(),
      backgroundColor: scheme.surfaceContainerHigh,
      side: BorderSide.none,
      label: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(
            value,
            style: textTheme.labelLarge?.copyWith(
              color: scheme.primary,
              fontWeight: FontWeight.w800,
            ),
          ),
          const SizedBox(width: 5),
          Text(
            label,
            style: textTheme.labelMedium?.copyWith(
              color: scheme.onSurfaceVariant,
            ),
          ),
        ],
      ),
    );
  }
}
