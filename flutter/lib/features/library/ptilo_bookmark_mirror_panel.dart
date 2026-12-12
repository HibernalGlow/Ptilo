import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_video_metadata.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 复刻 CMP `PtiloBookmarkMirrorView.kt` + 跨源本地书签书架：
/// - 直连 Rust `mirror.state` / `mirror.facets` / `mirror.query` 检索本地书签镜像与标签分面；
/// - 直连 Rust `source_bookmark.list` / `source_bookmark.remove` 管理 Danbooru/Gelbooru/Yandere 等跨源本地收藏。
Future<void> showPtiloBookmarkMirrorSheet(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required ValueChanged<PtiloArtworkItem> onOpenDetail,
}) {
  return VenireAdaptiveSheet.show<void>(
    context: context,
    detents: const [0.72, 0.94],
    builder: (_, _) => PtiloBookmarkMirrorSheet(
      controller: controller,
      onOpenDetail: onOpenDetail,
    ),
  );
}

class PtiloBookmarkMirrorSheet extends StatefulWidget {
  const PtiloBookmarkMirrorSheet({
    super.key,
    required this.controller,
    required this.onOpenDetail,
  });

  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;

  @override
  State<PtiloBookmarkMirrorSheet> createState() =>
      _PtiloBookmarkMirrorSheetState();
}

class _PtiloBookmarkMirrorSheetState extends State<PtiloBookmarkMirrorSheet> {
  final TextEditingController _queryCtrl = TextEditingController();
  int _tab = 0; // 0: Pixiv 书签镜像, 1: 跨源本地书签
  bool _loading = false;
  String? _activeFacetTag;
  int _mirrorCount = 0;
  List<({String tag, int count})> _facets = const [];
  List<Map<String, Object?>> _mirrorItems = const [];
  List<Map<String, Object?>> _sourceBookmarks = const [];

  @override
  void initState() {
    super.initState();
    _loadAll();
  }

  @override
  void dispose() {
    _queryCtrl.dispose();
    super.dispose();
  }

  Future<void> _loadAll() async {
    if (_loading) return;
    setState(() => _loading = true);
    final client = widget.controller.client;
    final query = _queryCtrl.text.trim();
    final filter = <String, Object?>{
      if (query.isNotEmpty) 'query': query,
      if (_activeFacetTag != null && _activeFacetTag!.isNotEmpty)
        'tag': _activeFacetTag,
    };
    try {
      final results = await Future.wait([
        client.getBookmarkMirrorState().catchError(
          (_) => const <String, Object?>{},
        ),
        client
            .getBookmarkMirrorFacets(filter: filter, limit: 20)
            .catchError((_) => const <String, Object?>{}),
        client
            .queryBookmarkMirror(filter: filter, limit: 60)
            .catchError((_) => const <String, Object?>{}),
        client
            .listLocalSourceBookmarks(query: query.isEmpty ? null : query)
            .catchError((_) => const <String, Object?>{}),
      ]);
      final state = results[0];
      final facetsData = results[1];
      final queryData = results[2];
      final srcData = results[3];

      final rawFacets = facetsData['tags'] ?? facetsData['facets'];
      final parsedFacets = <({String tag, int count})>[
        if (rawFacets is List)
          for (final e in rawFacets.whereType<Map>())
            if ((e['tag'] ?? e['name']) != null)
              (
                tag: (e['tag'] ?? e['name']).toString(),
                count: (e['count'] as num?)?.toInt() ?? 1,
              ),
      ];
      final rawMirror = queryData['items'];
      final rawSrc = srcData['items'];
      if (!mounted) return;
      setState(() {
        _mirrorCount =
            (state['totalCount'] as num?)?.toInt() ??
            (state['count'] as num?)?.toInt() ??
            (rawMirror is List ? rawMirror.length : 0);
        _facets = parsedFacets;
        _mirrorItems = rawMirror is List
            ? [
                for (final e in rawMirror.whereType<Map>())
                  Map<String, Object?>.from(e),
              ]
            : const [];
        _sourceBookmarks = rawSrc is List
            ? [
                for (final e in rawSrc.whereType<Map>())
                  Map<String, Object?>.from(e),
              ]
            : const [];
      });
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  PtiloArtworkItem _mapRowToArtwork(
    Map<String, Object?> row,
    ColorScheme scheme,
  ) {
    final id = (row['workId'] ?? row['nativeId'] ?? row['id'] ?? '0')
        .toString();
    final title = (row['title'] ?? 'Artwork #$id').toString();
    final artistId =
        (row['authorId'] ?? row['artistId'] ?? row['authorTag'] ?? '0')
            .toString();
    final artistName = (row['authorName'] ?? row['artistName'] ?? '')
        .toString();
    final sourceId = (row['sourceId'] ?? (_tab == 0 ? 'pixiv' : '')).toString();
    final preview = (row['previewUrl'] ?? row['coverUrl'] ?? '').toString();
    final rawTags = row['tags'];
    final tags = rawTags is List
        ? rawTags.map((e) => e.toString()).toList(growable: false)
        : const <String>[];
    final urls =
        (row['pageUrls'] as List?)?.whereType<String>().toList() ??
        const <String>[];
    final headers = row['mediaHeaders'];
    return PtiloArtworkItem(
      id: id,
      title: title,
      translatedTitle: title,
      artistId: artistId.startsWith('artist:') ? artistId : 'artist:$artistId',
      artistName: artistName,
      translatedArtistName: artistName,
      artistStatus: const ArtistStatusSnapshot(
        state: ArtistRelationshipState.neutral,
      ),
      sourceId: sourceId,
      previewUrl: preview,
      pageUrls: urls,
      mediaHeaders: {
        if (headers is Map)
          for (final entry in headers.entries)
            if (entry.key is String && entry.value is String)
              entry.key as String: entry.value as String,
      },
      videoUrls: {
        for (final url in urls)
          if (ptiloIsExternalVideoUrl(url)) url,
      },
      tags: tags,
      width: (row['width'] as num?)?.toInt() ?? 900,
      height: (row['height'] as num?)?.toInt() ?? 1200,
      pageCount: (row['pageCount'] as num?)?.toInt() ?? 1,
      bookmarkCount:
          ((row['totalBookmarks'] ?? row['favoriteCount']) as num?)?.toInt() ??
          0,
      topColor: scheme.primaryContainer,
      bottomColor: scheme.secondaryContainer,
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return ListenableBuilder(
      listenable: widget.controller,
      builder: (context, _) {
        final activeList = _tab == 0 ? _mirrorItems : _sourceBookmarks;
        final mirrorScopeKey = 'mirror:${_tab == 0 ? 'pixiv' : 'cross_source'}';
        final mappedRows = [
          for (final row in activeList)
            (row: row, art: _mapRowToArtwork(row, scheme)),
        ];
        final filteredArtworks = widget.controller.filterCollectionWithUnified(
          scope: 'mirror',
          scopeKey: mirrorScopeKey,
          items: [for (final e in mappedRows) e.art],
        );
        final rowById = {for (final e in mappedRows) e.art.id: e};
        final filteredRows = [
          for (final art in filteredArtworks)
            if (rowById[art.id] != null) rowById[art.id]!,
        ];

        return SafeArea(
          child: Padding(
            key: const ValueKey('ptilo_bookmark_mirror_sheet'),
            padding: const EdgeInsets.fromLTRB(20, 8, 20, 20),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Row(
                  children: [
                    GlyphIcon(
                      AppGlyphs.bookmark,
                      fill: 1.0,
                      color: scheme.primary,
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            '本地书签镜像 & 跨源书签书架',
                            style: Theme.of(context).textTheme.titleMedium
                                ?.copyWith(fontWeight: FontWeight.w800),
                          ),
                          Text(
                            '镜像索引 $_mirrorCount 件 · 跨源本地书签 ${_sourceBookmarks.length} 件',
                            style: Theme.of(context).textTheme.labelSmall
                                ?.copyWith(color: scheme.onSurfaceVariant),
                          ),
                        ],
                      ),
                    ),
                    PtiloCollectionFilterButton(
                      controller: widget.controller,
                      scopeKey: mirrorScopeKey,
                      title: _tab == 0 ? '书签镜像筛选' : '跨源书签筛选',
                      subtitle: '共享搜索筛选全部能力，在本地书签中即时过滤',
                      totalCount: mappedRows.length,
                      compact: true,
                    ),
                    const SizedBox(width: 4),
                    IconButton(
                      onPressed: _loading ? null : _loadAll,
                      icon: const GlyphIcon(AppGlyphs.refresh),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                ConnectedButtonGroup.singleSelect<int>(
                  size: ConnectedButtonSize.s,
                  equalWidth: true,
                  selected: _tab,
                  onChanged: (idx) => setState(() => _tab = idx),
                  options: [
                    ConnectedButtonOption<int>(
                      value: 0,
                      label: Text('Pixiv 书签镜像 ($_mirrorCount)'),
                    ),
                    ConnectedButtonOption<int>(
                      value: 1,
                      label: Text('跨源本地书签 (${_sourceBookmarks.length})'),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                TextField(
                  controller: _queryCtrl,
                  decoration: InputDecoration(
                    prefixIcon: const GlyphIcon(AppGlyphs.search),
                    hintText: '在本地书签镜像中按标题 / 标签秒搜...',
                    suffixIcon: IconButton(
                      onPressed: _loadAll,
                      icon: const GlyphIcon(AppGlyphs.arrowForward),
                    ),
                  ),
                  onSubmitted: (_) => _loadAll(),
                ),
                if (_tab == 0 && _facets.isNotEmpty) ...[
                  const SizedBox(height: 10),
                  SizedBox(
                    height: 36,
                    child: ListView.separated(
                      scrollDirection: Axis.horizontal,
                      itemCount: _facets.length,
                      separatorBuilder: (_, _) => const SizedBox(width: 6),
                      itemBuilder: (context, idx) {
                        final f = _facets[idx];
                        final selected = _activeFacetTag == f.tag;
                        return VenireAnimatedPill(
                          label: '#${f.tag} (${f.count})',
                          selected: selected,
                          onTap: () {
                            setState(() {
                              _activeFacetTag = selected ? null : f.tag;
                            });
                            _loadAll();
                          },
                        );
                      },
                    ),
                  ),
                ],
                if (widget.controller
                    .collectionFilterFor(mirrorScopeKey)
                    .isActive) ...[
                  const SizedBox(height: 8),
                  PtiloCollectionActiveFilterChips(
                    controller: widget.controller,
                    scopeKey: mirrorScopeKey,
                    totalCount: mappedRows.length,
                    filteredCount: filteredRows.length,
                  ),
                ],
                const SizedBox(height: 10),
                Expanded(
                  child: _loading
                      ? const Center(
                          child: SizedBox(
                            width: 28,
                            height: 28,
                            child: LoadingIndicatorM3E(),
                          ),
                        )
                      : filteredRows.isEmpty
                      ? Center(
                          child: Text(
                            _tab == 0
                                ? '当前本地书签镜像为空或无匹配项'
                                : '暂无跨源（Booru / Prisma）本地收藏',
                            style: TextStyle(color: scheme.onSurfaceVariant),
                          ),
                        )
                      : ListView.separated(
                          itemCount: filteredRows.length,
                          separatorBuilder: (_, _) => const SizedBox(height: 6),
                          itemBuilder: (context, idx) {
                            final entry = filteredRows[idx];
                            final row = entry.row;
                            final art = entry.art;
                            return ListTile(
                              shape: RoundedRectangleBorder(
                                borderRadius: BorderRadius.circular(14),
                              ),
                              tileColor: scheme.surfaceContainerHigh,
                              title: Text(
                                art.title,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                              ),
                              subtitle: Text(
                                '${art.artistName} · ${art.sourceId.toUpperCase()}',
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                              ),
                              trailing: _tab == 1
                                  ? IconButton(
                                      tooltip: '移除本地书签',
                                      icon: const GlyphIcon(AppGlyphs.delete),
                                      onPressed: () async {
                                        await widget.controller.client
                                            .removeLocalSourceBookmark(
                                              canonicalKey: row['canonicalKey']
                                                  ?.toString(),
                                              sourceId: art.sourceId,
                                              nativeId: art.id,
                                            );
                                        _loadAll();
                                      },
                                    )
                                  : const GlyphIcon(AppGlyphs.chevronForward),
                              onTap: () {
                                Navigator.of(context).pop();
                                widget.onOpenDetail(art);
                              },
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
  }
}
