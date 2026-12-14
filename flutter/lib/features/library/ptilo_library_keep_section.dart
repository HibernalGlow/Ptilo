part of 'ptilo_library_and_following_views.dart';

/// 本地收藏仓分区（scopeKey `library:keep`）。
extension _PtiloLibraryKeepSection on _PtiloLibraryViewState {
  List<Widget> _buildKeepSlivers({
    required PtiloWorkspaceController c,
    required ColorScheme scheme,
    required TextTheme textTheme,
    required bool isPhone,
    required double padH,
    required List<PtiloArtworkItem> filteredKeep,
    required List<PtiloArtworkItem> keptWorks,
  }) {
    return [
      SliverPadding(
        padding: EdgeInsets.fromLTRB(padH, 0, padH, 10),
        sliver: SliverToBoxAdapter(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  M3EShapeContainer(
                    kind: M3EShapeKind.sunny,
                    width: 14,
                    height: 14,
                    color: scheme.primary,
                    child: const SizedBox.shrink(),
                  ),
                  const SizedBox(width: 8),
                  Text(
                    t.ptilo.local_keep,
                    style: textTheme.titleLarge?.copyWith(
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  const SizedBox(width: 8),
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 8,
                      vertical: 2,
                    ),
                    decoration: BoxDecoration(
                      color: scheme.secondaryContainer,
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(
                      '${filteredKeep.length}',
                      style: textTheme.labelSmall?.copyWith(
                        color: scheme.onSecondaryContainer,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                  const Spacer(),
                  PtiloCollectionFilterButton(
                    controller: c,
                    scopeKey: 'library:keep',
                    title: t.ptilo.local_keep,
                    totalCount: keptWorks.length,
                    compact: isPhone,
                  ),
                  const SizedBox(width: 6),
                  ConnectedButtonGroup.singleSelect<String>(
                    size: ConnectedButtonSize.s,
                    selected: _keepSort,
                    onChanged: (next) => setState(() {
                      _keepSort = next;
                      _rustMatchedIds = null;
                    }),
                    options: const [
                      ConnectedButtonOption<String>(
                        value: 'recent',
                        label: Text('最新留存'),
                      ),
                      ConnectedButtonOption<String>(
                        value: 'oldest',
                        label: Text('最早留存'),
                      ),
                    ],
                  ),
                  if (widget.hideSectionHeader) ...[
                    const SizedBox(width: 6),
                    _buildLayoutButton('library'),
                  ],
                ],
              ),
              if (c.collectionFilterFor('library:keep').isActive) ...[
                const SizedBox(height: 8),
                PtiloCollectionActiveFilterChips(
                  controller: c,
                  scopeKey: 'library:keep',
                  totalCount: keptWorks.length,
                  filteredCount: filteredKeep.length,
                ),
              ],
              if (PtiloReactionScope.maybeOf(context) != null) ...[
                const SizedBox(height: 8),
                Wrap(
                  spacing: 8,
                  runSpacing: 6,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    _buildLibrarySelectToggleButton(
                      context,
                      hasItems: filteredKeep.isNotEmpty,
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                PtiloKeepVaultQuickFilterBar(
                  controller: c,
                  scopeKey: 'library:keep',
                ),
                const SizedBox(height: 6),
                PtiloSavedViewsStrip(
                  controller: c,
                  scopeKey: 'library:keep',
                ),
                if (_selecting && filteredKeep.isNotEmpty) ...[
                  const SizedBox(height: 8),
                  _buildLibrarySelectionBar(context, filteredKeep),
                ],
              ],
              const SizedBox(height: 8),
              M3ECard(
                variant: M3ECardVariant.filled,
                padding: EdgeInsets.zero,
                color: scheme.secondaryContainer.withValues(alpha: 0.45),
                child: ListTile(
                  dense: true,
                  leading: const GlyphIcon(AppGlyphs.box),
                  title: Text(
                    t
                        .ptilo
                        .local_keep_is_fully_independent_of_pixiv_bookmarks_and_watch_later_has_no_rating_field_and_is_persisted_by_pure_kotlin,
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
      SliverPadding(
        padding: EdgeInsets.fromLTRB(padH, 0, padH, 96),
        sliver: _buildMasonrySliverSection(
          context,
          filteredKeep,
          'keep',
          t.ptilo.no_kept_artworks_yet_click_keep_on_any_artwork_detail,
          t
              .ptilo
              .local_keep_is_fully_independent_of_pixiv_bookmarks_and_watch_later_has_no_rating_field_and_is_persisted_by_pure_kotlin,
          destination: 'library',
          onRemoveBadgeTap: PtiloReactionScope.maybeOf(context) != null
              ? null
              : (art) => c.toggleKeep(art),
          removeTooltip: t.ptilo.cancel_keep,
        ),
      ),
    ];
  }
}
