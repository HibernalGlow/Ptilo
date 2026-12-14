part of 'ptilo_detail_and_workspace_views.dart';

class _PtiloArtistWorkspaceProfile extends StatefulWidget {
  const _PtiloArtistWorkspaceProfile({
    super.key,
    required this.profile,
    required this.controller,
    this.showHeaderCard = true,
    this.artistId = '',
    this.displayName = '',
    this.identity,
    this.identityLoading = false,
    this.resolvedPixivUserId,
    this.onOpenPixiv,
  });

  final PtiloUserDetail? profile;
  final PtiloWorkspaceController controller;
  final bool showHeaderCard;
  final String artistId;
  final String displayName;
  final PtiloArtistIdentitySnapshot? identity;
  final bool identityLoading;
  final String? resolvedPixivUserId;
  final VoidCallback? onOpenPixiv;

  @override
  State<_PtiloArtistWorkspaceProfile> createState() =>
      _PtiloArtistWorkspaceProfileState();
}

class _PtiloArtistWorkspaceProfileState
    extends State<_PtiloArtistWorkspaceProfile> {
  bool _bioExpanded = false;

  @override
  Widget build(BuildContext context) {
    final p = widget.profile;
    final c = widget.controller;
    if (p == null) {
      return PtiloExternalArtistBioDetail(
        controller: c,
        artistId: widget.artistId,
        displayName: widget.displayName,
        identity: widget.identity,
        loading: widget.identityLoading,
        resolvedPixivUserId: widget.resolvedPixivUserId,
        onOpenPixiv: widget.onOpenPixiv ??
            () => c.openPixivForExternalArtist(
                  widget.artistId,
                  displayName: widget.displayName,
                ),
      );
    }
    final labels = context.t.ptilo;
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final bio = p.comment.trim();
    final fields = <(String, String)>[
      ('UID', '${p.id}'),
      if (p.account.trim().isNotEmpty)
        (labels.artist_workspace_account, '@${p.account}'),
      if (p.region.trim().isNotEmpty)
        (labels.artist_workspace_region, p.region),
      if (p.twitterAccount.trim().isNotEmpty)
        ('X', '@${p.twitterAccount.replaceFirst(RegExp(r'^@'), '')}'),
      if (p.webpage.trim().isNotEmpty)
        (labels.artist_workspace_website, p.webpage),
    ];
    final metrics = <(String, int)>[
      (labels.illustrations, p.totalIllusts),
      if (p.totalManga > 0) (labels.manga, p.totalManga),
      if (p.totalNovels > 0) (labels.novels, p.totalNovels),
      (labels.artist_workspace_following, p.totalFollowUsers),
      (labels.artist_workspace_bookmarks, p.totalIllustBookmarksPublic),
    ];
    return Center(
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 880),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            spacing: 10,
            children: [
              if (widget.showHeaderCard)
                VenireCreatorHeaderCard(
                  name: p.name,
                  subtitle: p.account.trim().isEmpty
                      ? 'UID ${p.id}'
                      : 'UID ${p.id} · @${p.account}',
                  banner: p.backgroundImageUrl.trim().isEmpty
                      ? null
                      : GestureDetector(
                          onTap: () => _showPtiloArtistImageViewer(
                            context,
                            imageUrl: p.backgroundImageUrl,
                            title: '${p.name} · 背景图',
                            client: c.client,
                          ),
                          child: PtiloAsyncImage(
                            url: p.backgroundImageUrl,
                            client: c.client,
                            isThumbnail: true,
                            decodeLogicalWidth: 640,
                          ),
                        ),
                avatar: PtiloAvatarImage(
                  url: p.avatarUrl,
                  name: p.name,
                  client: c.client,
                  size: 60,
                ),
                badgeLabel: p.isPremium ? 'Premium' : null,
                badgeIcon: p.isPremium ? Icons.star_rounded : null,
                metrics: [
                  for (final (label, count) in metrics)
                    (
                      label: labels.artist_workspace_count(
                        label: label,
                        count: count,
                      ),
                      highlighted: label == labels.illustrations,
                    ),
                ],
              ),
              if (widget.showHeaderCard &&
                  PtiloReactionScope.maybeOf(context) != null)
                PtiloReactionInlineRow.artist(
                  artistId: widget.artistId.isNotEmpty
                      ? widget.artistId
                      : 'artist:${p.id}',
                  identity: widget.identity,
                ),
              if (bio.isNotEmpty)
                DetailBentoSurface(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    spacing: 8,
                    children: [
                      DetailBentoSectionHeader(
                        title: labels.artist_workspace_bio,
                      ),
                      LayoutBuilder(
                        builder: (context, constraints) {
                          final text = Text(
                            bio,
                            style: theme.textTheme.bodyMedium,
                            maxLines: _bioExpanded ? null : 6,
                            overflow: _bioExpanded
                                ? TextOverflow.visible
                                : TextOverflow.ellipsis,
                          );
                          final painter = TextPainter(
                            text: TextSpan(
                              text: bio,
                              style: theme.textTheme.bodyMedium,
                            ),
                            textDirection: Directionality.of(context),
                            textScaler: MediaQuery.textScalerOf(context),
                            maxLines: 6,
                          )..layout(maxWidth: constraints.maxWidth);
                          final canExpand = painter.didExceedMaxLines;
                          painter.dispose();
                          return Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              SelectionArea(child: text),
                              if (canExpand || _bioExpanded)
                                TextButton(
                                  onPressed: () => setState(
                                    () => _bioExpanded = !_bioExpanded,
                                  ),
                                  child: Text(
                                    _bioExpanded
                                        ? labels.artist_workspace_bio_collapse
                                        : labels.artist_workspace_bio_expand,
                                  ),
                                ),
                            ],
                          );
                        },
                      ),
                    ],
                  ),
                ),
              DetailBentoSurface(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  spacing: 8,
                  children: [
                    DetailBentoSectionHeader(
                      title: labels.artist_workspace_basics,
                      countText: '${fields.length}',
                    ),
                    SelectionArea(
                      child: Wrap(
                        spacing: 8,
                        runSpacing: 8,
                        children: [
                          for (final (label, value) in fields)
                            VenireSurfaceCard(
                              padding: EdgeInsets.zero,
                              margin: EdgeInsets.zero,
                              child: Padding(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 12,
                                  vertical: 8,
                                ),
                                child: Column(
                                  mainAxisSize: MainAxisSize.min,
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  spacing: 2,
                                  children: [
                                    Text(
                                      label,
                                      style: theme.textTheme.labelSmall
                                          ?.copyWith(
                                            color: scheme.onSurfaceVariant,
                                          ),
                                    ),
                                    Text(
                                      value,
                                      style: theme.textTheme.bodyMedium,
                                    ),
                                  ],
                                ),
                              ),
                            ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
              if (c.isLiveBackend && p.id > 0)
                DetailBentoSurface(
                  padding: EdgeInsets.zero,
                  child: VenireSwitchListTile(
                    key: const ValueKey('ptilo_artist_mute_switch'),
                    title: Text(labels.artist_workspace_mute),
                    subtitle: Text(labels.artist_workspace_mute_description),
                    value: c.mutedUserIds.contains(p.id),
                    onChanged: (mute) => mute
                        ? c.muteUser(p.id, userName: p.name)
                        : c.unmuteUser(p.id),
                  ),
                ),
              if (widget.identity != null &&
                  widget.identity!.platformIds.isNotEmpty)
                PtiloArtistPlatformIdentitiesCard(
                  controller: c,
                  platformIds: widget.identity!.platformIds,
                  resolvedPixivUserId: widget.resolvedPixivUserId,
                  onOpenPixiv: widget.onOpenPixiv,
                  loading: widget.identityLoading,
                  showEmptyHint: false,
                ),
            ],
          ),
        ),
      ),
    );
  }
}
