part of 'ptilo_library_and_following_views.dart';

/// 资料库尾部分区（历史/屏蔽/官方收藏/小说推荐/推荐历史/R18）；历史经统一筛选，每次 build 只筛一次。
extension _PtiloLibrarySections on _PtiloLibraryViewState {
  List<Widget> _buildTrailingSlivers(PtiloWorkspaceController c, double padH) {
    final history = _sectionIndex == 3
        ? _filteredHistory(c)
        : const <PtiloBrowseHistoryItem>[];
    return [
      if (_sectionIndex == 3)
        SliverPadding(
          padding: EdgeInsets.fromLTRB(padH, 0, padH, 96),
          sliver: history.isEmpty
              ? SliverToBoxAdapter(
                  child: PtiloExpressiveEmptyCard(
                    title: t.ptilo.no_browse_history_yet,
                    subtitle: t.ptilo.record_browse_footprint_history,
                  ),
                )
              : SliverList.builder(
                  itemCount: history.length,
                  itemBuilder: (context, index) {
                    final item = history[index];
                    return Card(
                      margin: const EdgeInsets.only(bottom: 8),
                      child: ListTile(
                        leading: ClipRRect(
                          borderRadius: BorderRadius.circular(10),
                          child: SizedBox(
                            width: 48,
                            height: 48,
                            child: PtiloAsyncImage(
                              url: item.coverUrl,
                              client: c.client,
                              fit: BoxFit.cover,
                              isThumbnail: true,
                              decodeLogicalWidth: 56,
                              fallbackIcon: Icons.history_rounded,
                            ),
                          ),
                        ),
                        title: Text(item.title),
                        subtitle: Text(
                          '${item.authorName} · ${item.pageCount}P · ID ${item.workId}',
                        ),
                      ),
                    );
                  },
                ),
        ),
      if (_sectionIndex == 4)
        SliverPadding(
          padding: EdgeInsets.fromLTRB(padH, 0, padH, 96),
          sliver: SliverToBoxAdapter(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: TextField(
                        key: const ValueKey('ptilo_mute_tag_input'),
                        controller: _muteTagController,
                        decoration: InputDecoration(
                          isDense: true,
                          hintText: t
                              .ptilo
                              .enter_tags_to_mute_auto_synced_to_the_kotlin_backend,
                          border: const OutlineInputBorder(),
                        ),
                      ),
                    ),
                    const SizedBox(width: 8),
                    FilledButton(
                      key: const ValueKey('ptilo_mute_tag_add_btn'),
                      onPressed: () async {
                        await c.addMuteTag(_muteTagController.text);
                        _muteTagController.clear();
                      },
                      child: Text(t.ptilo.add_mute),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    for (final tag in c.mutedTags)
                      InputChip(
                        label: Text(t.ptilo.muted_tag(ph1: tag)),
                        onDeleted: () => c.removeMuteTag(tag),
                      ),
                  ],
                ),
              ],
            ),
          ),
        ),
      if (_sectionIndex == 5)
        SliverFillRemaining(
          child: PtiloOfficialFavoritesPane(
            controller: c,
            onOpenArtist: (id, name) {
              if (widget.onOpenArtist != null) {
                widget.onOpenArtist!(id, name);
              } else {
                c.openArtistBubble(id, name);
              }
            },
          ),
        ),
      if (_sectionIndex == 6)
        SliverFillRemaining(
          child: PtiloNovelRecommendationView(
            controller: c,
            onOpenDetail: widget.onOpenDetail,
          ),
        ),
      if (_sectionIndex == 7)
        SliverFillRemaining(
          child: PtiloRecommendationHistoryView(
            settingsStore: widget.settingsStore,
            controller: c,
            onOpenDetail: widget.onOpenDetail,
          ),
        ),
      if (_sectionIndex == 8)
        SliverFillRemaining(
          child: PtiloR18View(
            controller: c,
            onBack: widget.hideSectionHeader ? null : _closeR18,
            settingsStore:
                widget.settingsStore ?? PtiloSettingsStore(client: c.client),
            onOpenDetail: widget.onOpenDetail,
            onOpenArtist: (id, name) {
              if (widget.onOpenArtist != null) {
                widget.onOpenArtist!(id, name);
              } else {
                c.openArtistBubble(id, name);
              }
            },
          ),
        ),
    ];
  }
}
