import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/library/ptilo_bookmark_row.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 本地书签镜像 & 跨源书签书架（全面接入 VenireDesignSystem）：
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
    builder: (_, _) => VenireEnergyScope(
      family: VenireEnergyAccentFamily.blue,
      child: PtiloBookmarkMirrorSheet(
        controller: controller,
        onOpenDetail: onOpenDetail,
      ),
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
      if (query.isNotEmpty) 'keyword': query,
      if (_activeFacetTag != null && _activeFacetTag!.isNotEmpty)
        'tagNames': [_activeFacetTag],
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
            if ((e['tagName'] ?? e['tag'] ?? e['name']) != null)
              (
                tag: (e['tagName'] ?? e['tag'] ?? e['name']).toString(),
                count: ((e['hitCount'] ?? e['count']) as num?)?.toInt() ?? 1,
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

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final isEnergy = Theme.of(context).extension<VenireEnergyTheme>() != null;

    return ListenableBuilder(
      listenable: widget.controller,
      builder: (context, _) {
        final activeList = _tab == 0 ? _mirrorItems : _sourceBookmarks;
        final mirrorScopeKey = 'mirror:${_tab == 0 ? 'pixiv' : 'cross_source'}';
        final mappedRows = [
          for (final row in activeList)
            (
              row: row,
              art: ptiloBookmarkRowToArtwork(
                row,
                scheme,
                fallbackSourceId: _tab == 0 ? 'pixiv' : '',
              ),
            ),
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
                    if (isEnergy)
                      const VenireEnergyOverlapBadge(
                        icon: Icons.bookmarks_outlined,
                        family: VenireEnergyAccentFamily.blue,
                        size: 36,
                      )
                    else
                      M3EShapeContainer(
                        kind: M3EShapeKind.clover4Leaf,
                        width: 36,
                        height: 36,
                        color: scheme.primaryContainer,
                        child: Center(
                          child: GlyphIcon(
                            AppGlyphs.bookmark,
                            fill: 1.0,
                            size: 18,
                            color: scheme.onPrimaryContainer,
                          ),
                        ),
                      ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            '本地书签镜像 & 跨源书签书架',
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: textTheme.titleMedium?.copyWith(
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                          Text(
                            '镜像索引 $_mirrorCount 件 · 跨源本地书签 ${_sourceBookmarks.length} 件',
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: textTheme.labelSmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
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
                    const SizedBox(width: 6),
                    IconButton.filledTonal(
                      constraints: const BoxConstraints.tightFor(
                        width: 36,
                        height: 36,
                      ),
                      padding: EdgeInsets.zero,
                      onPressed: _loading ? null : _loadAll,
                      icon: _loading
                          ? const SizedBox(
                              width: 16,
                              height: 16,
                              child: LoadingIndicatorM3E(),
                            )
                          : const GlyphIcon(AppGlyphs.refresh, size: 18),
                    ),
                  ],
                ),
                const SizedBox(height: 12),
                ConnectedButtonGroup.singleSelect<int>(
                  size: ConnectedButtonSize.s,
                  equalWidth: true,
                  selected: _tab,
                  onChanged: (idx) => setState(() => _tab = idx),
                  options: [
                    ConnectedButtonOption<int>(
                      value: 0,
                      icon: const GlyphIcon(AppGlyphs.bookmark, size: 15),
                      label: Text('Pixiv 书签镜像 ($_mirrorCount)'),
                    ),
                    ConnectedButtonOption<int>(
                      value: 1,
                      icon: const GlyphIcon(AppGlyphs.globe, size: 15),
                      label: Text('跨源本地书签 (${_sourceBookmarks.length})'),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                VenireSearchField(
                  controller: _queryCtrl,
                  compact: true,
                  hintText: '在本地书签镜像中按标题 / 标签秒搜...',
                  onSubmit: _loadAll,
                  onClear: _loadAll,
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
                  child: _loading && filteredRows.isEmpty
                      ? const Center(
                          child: SizedBox(
                            width: 28,
                            height: 28,
                            child: LoadingIndicatorM3E(),
                          ),
                        )
                      : filteredRows.isEmpty
                      ? VenireEmptyState(
                          icon: Icons.bookmarks_outlined,
                          energyFamily: VenireEnergyAccentFamily.blue,
                          title: _tab == 0
                              ? '当前本地书签镜像为空或无匹配项'
                              : '暂无跨源（Booru / Prisma）本地收藏',
                        )
                      : ListView.separated(
                          itemCount: filteredRows.length,
                          separatorBuilder: (_, _) => const SizedBox(height: 8),
                          itemBuilder: (context, idx) {
                            final entry = filteredRows[idx];
                            final row = entry.row;
                            final art = entry.art;
                            return VenireListTileSurface(
                              onTap: () {
                                Navigator.of(context).pop();
                                widget.onOpenDetail(art);
                              },
                              child: Row(
                                children: [
                                  Expanded(
                                    child: Column(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.start,
                                      mainAxisSize: MainAxisSize.min,
                                      children: [
                                        Text(
                                          art.title,
                                          maxLines: 1,
                                          overflow: TextOverflow.ellipsis,
                                          style: textTheme.titleSmall?.copyWith(
                                            fontWeight: FontWeight.w700,
                                          ),
                                        ),
                                        const SizedBox(height: 3),
                                        Row(
                                          children: [
                                            Flexible(
                                              child: Text(
                                                art.artistName,
                                                maxLines: 1,
                                                overflow: TextOverflow.ellipsis,
                                                style: textTheme.bodySmall
                                                    ?.copyWith(
                                                      color: scheme
                                                          .onSurfaceVariant,
                                                    ),
                                              ),
                                            ),
                                            const SizedBox(width: 6),
                                            VenireBadge(
                                              label: art.sourceId.toUpperCase(),
                                              tone: VenireTone.neutral,
                                              compact: true,
                                            ),
                                          ],
                                        ),
                                      ],
                                    ),
                                  ),
                                  const SizedBox(width: 8),
                                  if (_tab == 1)
                                    IconButton.filledTonal(
                                      tooltip: '移除本地书签',
                                      constraints:
                                          const BoxConstraints.tightFor(
                                            width: 34,
                                            height: 34,
                                          ),
                                      padding: EdgeInsets.zero,
                                      icon: const GlyphIcon(
                                        AppGlyphs.delete,
                                        size: 16,
                                      ),
                                      onPressed: () async {
                                        await widget.controller.client
                                            .removeLocalSourceBookmark(
                                              canonicalKey: row['canonicalKey']
                                                  ?.toString(),
                                              sourceId: art.sourceId,
                                              nativeId: art.id,
                                            );
                                        widget.controller.similarity.change(art, remove: true);
                                        _loadAll();
                                      },
                                    )
                                  else
                                    GlyphIcon(
                                      AppGlyphs.chevronForward,
                                      size: 16,
                                      color: scheme.onSurfaceVariant,
                                    ),
                                ],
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
  }
}
