import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_dialogs.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 个人资料弹窗（全面接入 VenireDesignSystem，兼容 M3E 与 EnergyUI）。
Future<void> showPtiloPersonalProfileDialog(
  BuildContext context,
  PtiloWorkspaceController controller, {
  required VoidCallback onOpenLibrary,
  required VoidCallback onOpenFollowing,
}) {
  return showVenireOverlay<void>(
    context: context,
    energyFamily: VenireEnergyAccentFamily.blue,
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
        width: 0,
        height: 0,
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
    final energy = Theme.of(context).extension<VenireEnergyTheme>();
    final isEnergy = energy != null;
    final isDark = scheme.brightness == Brightness.dark;
    final c = widget.controller;

    return ListenableBuilder(
      listenable: c,
      builder: (context, _) {
        final width = VenireViewportScope.widthOf(context);
        final isPhone = width < 600;
        final dlgWidth = isPhone
            ? width * 0.96
            : math.min(width * 0.86, 1020.0);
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
        final profile = c.resolvedActiveAccountProfile;

        return VenirePrismThemeBridge(
          child: Dialog(
            key: const ValueKey('ptilo_personal_profile_dialog'),
            insetPadding: EdgeInsets.symmetric(
              horizontal: isPhone ? 8 : 24,
              vertical: isPhone ? 16 : 24,
            ),
            elevation: isEnergy ? 0 : 6,
            surfaceTintColor: Colors.transparent,
            clipBehavior: Clip.antiAlias,
            shape: isEnergy
                ? RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(
                      VenireShapes.extraLargeIncreased,
                    ),
                    side: BorderSide(color: scheme.outlineVariant),
                  )
                : VenireShapes.allShape(VenireShapes.extraLargeIncreased),
            backgroundColor: isEnergy
                ? (isDark ? const Color(0xFF101216) : Colors.white)
                : scheme.surfaceContainerHigh,
            child: SizedBox(
              width: dlgWidth,
              height: dlgHeight,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  if (isEnergy) const VenireEnergyHeaderHorizon(height: 2.2),
                  Expanded(
                    child: Padding(
                      padding: EdgeInsets.all(isPhone ? 14 : 22),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          VenireSurfaceCard(
                            variant: VenireSurfaceVariant.tonal,
                            borderRadius: BorderRadius.circular(
                              VenireShapes.extraLarge,
                            ),
                            padding: EdgeInsets.all(isPhone ? 14 : 18),
                            pressFeedback: false,
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Row(
                                  children: [
                                    PtiloAvatarImage(
                                      url: profile.avatarUrl,
                                      name: profile.authenticated
                                          ? profile.displayName
                                          : t.ptilo.guest,
                                      client: c.client,
                                      size: isPhone ? 52 : 64,
                                    ),
                                    const SizedBox(width: 14),
                                    Expanded(
                                      child: Column(
                                        crossAxisAlignment:
                                            CrossAxisAlignment.start,
                                        children: [
                                          Row(
                                            children: [
                                              Flexible(
                                                child: Text(
                                                  profile.authenticated
                                                      ? profile.displayName
                                                      : t
                                                            .ptilo
                                                            .not_signed_in_guest,
                                                  maxLines: 1,
                                                  overflow:
                                                      TextOverflow.ellipsis,
                                                  style:
                                                      (isPhone
                                                              ? textTheme
                                                                    .titleLarge
                                                              : textTheme
                                                                    .headlineSmall)
                                                          ?.copyWith(
                                                            fontWeight:
                                                                FontWeight.w800,
                                                          ),
                                                ),
                                              ),
                                              if (profile.authenticated &&
                                                  profile.isPremium) ...[
                                                const SizedBox(width: 8),
                                                const VenireBadge(
                                                  label: 'Premium',
                                                  tone: VenireTone.tertiary,
                                                  compact: true,
                                                ),
                                              ],
                                            ],
                                          ),
                                          const SizedBox(height: 2),
                                          Text(
                                            profile.authenticated
                                                ? (profile
                                                          .accountHandle
                                                          .isNotEmpty
                                                      ? '@${profile.accountHandle} · UID ${profile.userId ?? ''}'
                                                      : 'UID ${profile.userId ?? ''}')
                                                : t
                                                      .ptilo
                                                      .browsing_the_public_tour_feed,
                                            style: textTheme.bodySmall
                                                ?.copyWith(
                                                  color:
                                                      scheme.onSurfaceVariant,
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
                                      constraints:
                                          const BoxConstraints.tightFor(
                                            width: 36,
                                            height: 36,
                                          ),
                                      padding: EdgeInsets.zero,
                                      onPressed: c.hydrateFromBackend,
                                      icon: const GlyphIcon(
                                        AppGlyphs.refresh,
                                        size: 18,
                                      ),
                                      tooltip: t.ptilo.refresh,
                                    ),
                                    const SizedBox(width: 4),
                                    IconButton.filledTonal(
                                      constraints:
                                          const BoxConstraints.tightFor(
                                            width: 36,
                                            height: 36,
                                          ),
                                      padding: EdgeInsets.zero,
                                      onPressed: () =>
                                          Navigator.of(context).pop(),
                                      icon: const GlyphIcon(
                                        AppGlyphs.close,
                                        size: 18,
                                      ),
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
                                            showPtiloAuthManageDialog(
                                              context,
                                              c,
                                            );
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
                                const SizedBox(height: 12),
                                Wrap(
                                  spacing: 8,
                                  runSpacing: 6,
                                  children: [
                                    _ProfileStatPill(
                                      value: '${bookmarks.length}',
                                      label: t.ptilo.cloud_bookmark,
                                      selected: _activeTab == 0,
                                      onTap: () =>
                                          setState(() => _activeTab = 0),
                                    ),
                                    _ProfileStatPill(
                                      value: '${ownWorks.length}',
                                      label: t.ptilo.illustrations,
                                      selected: _activeTab == 1,
                                      onTap: () =>
                                          setState(() => _activeTab = 1),
                                    ),
                                    _ProfileStatPill(
                                      value: '${c.followedArtistIds.length}',
                                      label: t.ptilo.followed_artists,
                                      selected: false,
                                      onTap: () {
                                        Navigator.of(context).pop();
                                        widget.onOpenFollowing();
                                      },
                                    ),
                                    _ProfileStatPill(
                                      value: '${c.watchLaterItems.length}',
                                      label: t.ptilo.watch_later,
                                      selected: _activeTab == 2,
                                      onTap: () =>
                                          setState(() => _activeTab = 2),
                                    ),
                                  ],
                                ),
                              ],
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
                                    onChanged: (idx) =>
                                        setState(() => _activeTab = idx),
                                    options: [
                                      ConnectedButtonOption<int>(
                                        value: 0,
                                        icon: const GlyphIcon(
                                          AppGlyphs.bookmark,
                                          size: 15,
                                        ),
                                        label: Text(
                                          '${t.ptilo.cloud_bookmark} (${bookmarks.length})',
                                        ),
                                      ),
                                      ConnectedButtonOption<int>(
                                        value: 1,
                                        icon: const GlyphIcon(
                                          AppGlyphs.photos,
                                          size: 15,
                                        ),
                                        label: Text(
                                          '${t.ptilo.illustrations} (${ownWorks.length})',
                                        ),
                                      ),
                                      ConnectedButtonOption<int>(
                                        value: 2,
                                        icon: const GlyphIcon(
                                          AppGlyphs.clock,
                                          size: 15,
                                        ),
                                        label: Text(t.ptilo.watch_later),
                                      ),
                                      ConnectedButtonOption<int>(
                                        value: 3,
                                        icon: const GlyphIcon(
                                          AppGlyphs.history,
                                          size: 15,
                                        ),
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
                          if (c
                              .collectionFilterFor(profileScopeKey)
                              .isActive) ...[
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
                                    child: SingleChildScrollView(
                                      child: VenireEmptyState(
                                        icon:
                                            Icons.collections_bookmark_outlined,
                                        energyFamily:
                                            VenireEnergyAccentFamily.blue,
                                        compact: isPhone,
                                        title: t
                                            .ptilo
                                            .no_artworks_in_this_category_yet_bubble_workspace_keep_alive_running,
                                      ),
                                    ),
                                  )
                                : CustomScrollView(
                                    slivers: [
                                      SliverLayoutBuilder(
                                        builder: (context, constraints) {
                                          final layout =
                                              c.layoutMode.normalized;
                                          final spacing =
                                              resolvePtiloGridSpacing(context);
                                          if (layout ==
                                              PtiloFeedLayoutMode.stream) {
                                            return buildPtiloStandardSocialFeedSliver(
                                              context,
                                              items: activeItems,
                                              width:
                                                  constraints.crossAxisExtent,
                                              spacing: spacing,
                                              client: c.client,
                                              sourcePrefix: 'profile',
                                              bookmarkCue: c.bookmarkCue,
                                              isBookmarked: (art) => c
                                                  .bookmarkedIds
                                                  .contains(art.id),
                                              isKept: (art) => c.keptIds
                                                  .contains(art.numericId),
                                              favoriteTags: c.favoriteTags,
                                              blockedTags: c.mutedTags.toSet(),
                                              onOpenDetail: (_) {
                                                Navigator.of(context).pop();
                                                widget.onOpenLibrary();
                                              },
                                              onToggleBookmark:
                                                  c.toggleBookmark,
                                              onToggleKeep: c.toggleKeep,
                                              onOpenArtist:
                                                  (artistId, artistName) {
                                                    Navigator.of(context).pop();
                                                    c.openArtistBubble(
                                                      artistId,
                                                      artistName,
                                                    );
                                                  },
                                              onQuickDownload:
                                                  c.enqueueDownload,
                                              onToggleFavoriteTag:
                                                  c.toggleFavoriteTag,
                                              onToggleMuteTag: (tag) =>
                                                  c.mutedTags.contains(tag)
                                                  ? c.removeMuteTag(tag)
                                                  : c.addMuteTag(tag),
                                              onOpenInBubble:
                                                  c.pinArtworkToBubble,
                                            );
                                          }
                                          final cols =
                                              resolvePtiloWaterfallColumns(
                                                context,
                                                width:
                                                    constraints.crossAxisExtent,
                                                layoutMode: layout,
                                                densityOffset: c.densityOffset,
                                              );
                                          return PtiloSliverMasonryGrid<
                                            PtiloArtworkItem
                                          >(
                                            items: activeItems,
                                            columnCount: cols,
                                            mainAxisSpacing: spacing,
                                            crossAxisSpacing: spacing,
                                            itemBuilder: (context, art, _) =>
                                                PtiloOverlayArtworkCard(
                                                  artwork: art,
                                                  onOpenInBubble: () =>
                                                      c.pinArtworkToBubble(art),
                                                  client: c.client,
                                                  sourcePrefix: 'profile',
                                                  bookmarkCue: c.bookmarkCue,
                                                  bookmarked: c.bookmarkedIds
                                                      .contains(art.id),
                                                  isKept: c.keptIds.contains(
                                                    art.numericId,
                                                  ),
                                                  infoStyle: c.cardInfoStyle,
                                                  enableDragFollow:
                                                      c.cardDragFollow,
                                                  aspectRatio:
                                                      computePtiloAspectRatioOrNull(
                                                        width: art.width,
                                                        height: art.height,
                                                        mode:
                                                            layout ==
                                                                PtiloFeedLayoutMode
                                                                    .grid
                                                            ? PtiloCardAspectMode
                                                                  .square
                                                            : c.cardAspectMode,
                                                      ),
                                                  favoriteTags: c.favoriteTags,
                                                  blockedTags: c.mutedTags
                                                      .toSet(),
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
    required this.selected,
    required this.onTap,
  });

  final String value;
  final String label;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final isEnergy = Theme.of(context).extension<VenireEnergyTheme>() != null;

    return VenireInteractiveSurface(
      onTap: onTap,
      radius: VenireShapes.full,
      pressedRadius: VenireShapes.medium,
      color: selected
          ? scheme.secondaryContainer
          : (isEnergy ? scheme.surfaceContainer : scheme.surfaceContainerHigh),
      side: isEnergy
          ? BorderSide(color: scheme.outlineVariant)
          : BorderSide.none,
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(
            value,
            style: textTheme.labelLarge?.copyWith(
              color: selected ? scheme.onSecondaryContainer : scheme.primary,
              fontWeight: FontWeight.w800,
            ),
          ),
          const SizedBox(width: 5),
          Text(
            label,
            style: textTheme.labelMedium?.copyWith(
              color: selected
                  ? scheme.onSecondaryContainer
                  : scheme.onSurfaceVariant,
            ),
          ),
        ],
      ),
    );
  }
}
