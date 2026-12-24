import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 下载模式（对齐上游 Shaft `SeriesDownloadOptionsSheet` 与 `CrossSeriesDownloadTask`）。
enum PtiloNovelDownloadMode {
  /// 全部选中章节合并为一个文件（支持跨系列）。
  merge('merge'),

  /// 按系列分组，每个系列各自合并为一个独立文件；无系列单篇逐篇下载。
  mergePerSeries('merge_per_series'),

  /// 全部选中章节逐篇独立下载。
  individual('individual');

  const PtiloNovelDownloadMode(this.rpcValue);
  final String rpcValue;
}

class PtiloNovelMergeItem {
  const PtiloNovelMergeItem({
    required this.id,
    required this.title,
    required this.authorName,
    this.content = '',
    this.seriesId,
    this.seriesTitle,
    this.authorId = 0,
    this.textLength = 0,
    this.totalBookmarks = 0,
    this.createDate = '',
    this.seriesOrderHint,
    this.tags = const [],
  });

  factory PtiloNovelMergeItem.fromSeries(Map<String, Object?> item) =>
      PtiloNovelMergeItem(
        id: '${item['id']}',
        title: item['title'] as String? ?? '',
        authorName: item['authorName'] as String? ?? '',
        authorId: (item['authorId'] as num?)?.toInt() ?? 0,
        seriesId: (item['seriesId'] as num?)?.toInt(),
        seriesTitle: item['seriesTitle'] as String?,
        seriesOrderHint: (item['seriesOrderHint'] as num?)?.toInt(),
        textLength: (item['textLength'] as num?)?.toInt() ?? 0,
        totalBookmarks: (item['totalBookmarks'] as num?)?.toInt() ?? 0,
        createDate: item['createDate'] as String? ?? '',
        tags: (item['tags'] as List<Object?>? ?? const [])
            .whereType<String>()
            .toList(),
      );

  final String id, title, authorName, content, createDate;
  final int authorId, textLength, totalBookmarks;
  final int? seriesId, seriesOrderHint;
  final String? seriesTitle;
  final List<String> tags;

  String get key => id.trim().replaceFirst(RegExp(r'^novel:'), '');

  String? get seriesGroupKey {
    if (seriesId != null && seriesId! > 0) return 'sid:$seriesId';
    final t = seriesTitle?.trim() ?? '';
    return t.isNotEmpty ? 'stitle:${t.toLowerCase()}' : null;
  }

  Map<String, Object?> toRpc({bool includeContent = false}) => {
    'id': key,
    'title': title,
    'authorName': authorName,
    'authorId': authorId,
    'seriesId': seriesId,
    'seriesTitle': seriesTitle,
    'seriesOrderHint': seriesOrderHint,
    'textLength': textLength,
    'totalBookmarks': totalBookmarks,
    'createDate': createDate,
    if (includeContent && content.isNotEmpty) 'content': content,
    if (tags.isNotEmpty) 'tags': tags,
  };
}

Future<void> showPtiloNovelMergeStudioSheet(
  BuildContext context, {
  required PtiloCoreClient client,
  List<PtiloNovelMergeItem> items = const [],
  int? seriesId,
  List<int> seriesIds = const [],
  bool preloadedSeries = false,
  bool startWithMerge = true,
  PtiloNovelDownloadMode? initialMode,
  Future<void> Function()? onDownloadsChanged,
}) async {
  final result = await VenireAdaptiveSheet.show<String>(
    context: context,
    detents: const [0.9, 0.96],
    fitsContent: false,
    builder: (_, scrollController) => _NovelDownloadStudio(
      client: client,
      items: items,
      seriesId: seriesId,
      seriesIds: seriesIds,
      preloadedSeries: preloadedSeries,
      startWithMerge: startWithMerge,
      initialMode: initialMode,
      onDownloadsChanged: onDownloadsChanged,
      scrollController: scrollController,
    ),
  );
  if (result != null && context.mounted) {
    CalmToast.show(context, title: result, tone: CalmTone.success);
  }
}

class _NovelDownloadStudio extends StatefulWidget {
  const _NovelDownloadStudio({
    required this.client,
    required this.items,
    required this.seriesId,
    required this.seriesIds,
    required this.preloadedSeries,
    required this.startWithMerge,
    required this.initialMode,
    required this.onDownloadsChanged,
    required this.scrollController,
  });

  final PtiloCoreClient client;
  final List<PtiloNovelMergeItem> items;
  final int? seriesId;
  final List<int> seriesIds;
  final bool preloadedSeries;
  final bool startWithMerge;
  final PtiloNovelDownloadMode? initialMode;
  final Future<void> Function()? onDownloadsChanged;
  final ScrollController? scrollController;

  @override
  State<_NovelDownloadStudio> createState() => _NovelDownloadStudioState();
}

class _NovelDownloadStudioState extends State<_NovelDownloadStudio> {
  final _title = TextEditingController();
  final _selected = <String>{};
  List<PtiloNovelMergeItem> _items = [];
  late PtiloNovelDownloadMode _mode =
      widget.initialMode ??
      (widget.startWithMerge
          ? PtiloNovelDownloadMode.merge
          : PtiloNovelDownloadMode.individual);
  bool _loading = true, _working = false;
  bool _skipFailed = true;
  String? _suggestedTitle;
  bool _loadFailed = false;
  String _sort = 'smart_auto', _format = 'epub', _query = '';
  String? _error;
  String? _statusMessage;

  bool get _isSingleSeriesContext =>
      widget.seriesId != null && widget.seriesIds.length <= 1;

  int get _distinctSeriesCount => _items
      .map((item) => item.seriesGroupKey)
      .whereType<String>()
      .toSet()
      .length;

  @override
  void initState() {
    super.initState();
    _sort = _isSingleSeriesContext ? 'custom' : 'smart_auto';
    _load();
  }

  @override
  void dispose() {
    _title.dispose();
    super.dispose();
  }

  Future<void> _load({bool forceRefresh = false}) async {
    setState(() {
      _loading = true;
      _loadFailed = false;
      _error = null;
      _statusMessage = '正在加载章节列表…';
    });
    try {
      final Iterable<PtiloNovelMergeItem> loaded;
      final multiIds = widget.seriesIds.where((id) => id > 0).toSet().toList();
      if (multiIds.isNotEmpty && (!widget.preloadedSeries || forceRefresh)) {
        final pages = await Future.wait([
          for (final sid in multiIds)
            widget.client.loadNovelSeriesForDownload(
              sid,
              forceRefresh: forceRefresh,
            ),
        ]);
        loaded = [
          for (final page in pages)
            for (final raw in page) PtiloNovelMergeItem.fromSeries(raw),
          ...widget.items,
        ];
      } else if (widget.seriesId != null &&
          (!widget.preloadedSeries || forceRefresh || widget.items.isEmpty)) {
        final rawItems = await widget.client.loadNovelSeriesForDownload(
          widget.seriesId!,
          forceRefresh: forceRefresh,
        );
        // Preserve any local cached content from widget.items when refreshing.
        final localTextByKey = {
          for (final item in widget.items)
            if (item.content.isNotEmpty) item.key: item.content,
        };
        loaded = [
          for (final raw in rawItems)
            () {
              final parsed = PtiloNovelMergeItem.fromSeries(raw);
              final localText = localTextByKey[parsed.key];
              if (localText == null || localText.isEmpty) return parsed;
              return PtiloNovelMergeItem(
                id: parsed.id,
                title: parsed.title,
                authorName: parsed.authorName,
                content: localText,
                seriesId: parsed.seriesId,
                seriesTitle: parsed.seriesTitle,
                authorId: parsed.authorId,
                textLength: parsed.textLength > 0
                    ? parsed.textLength
                    : localText.length,
                totalBookmarks: parsed.totalBookmarks,
                createDate: parsed.createDate,
                seriesOrderHint: parsed.seriesOrderHint,
                tags: parsed.tags,
              );
            }(),
        ];
      } else {
        loaded = widget.items;
      }
      if (!mounted) return;
      final dedup = <String, PtiloNovelMergeItem>{};
      for (final item in loaded) {
        final existing = dedup[item.key];
        if (existing == null ||
            (item.content.isNotEmpty && existing.content.isEmpty) ||
            (item.textLength > existing.textLength)) {
          dedup[item.key] = item;
        }
      }
      _items = dedup.values.toList();
      _selected
        ..clear()
        ..addAll(_items.map((item) => item.key));
    } catch (error) {
      if (!mounted) return;
      setState(() {
        _loadFailed = true;
        _loading = false;
        _statusMessage = null;
        _error = '$error';
      });
      return;
    }
    await _sortItems(_sort);
  }

  Future<void> _sortItems(String mode) async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      if (_items.isEmpty) return;
      final result = await widget.client.sortNovelsForMerge(
        items: _items.map((item) => item.toRpc()).toList(),
        sortMode: mode,
      );
      if (!mounted) return;
      final byId = {for (final item in _items) item.key: item};
      final items = (result['items'] as List<Object?>)
          .cast<Map<String, Object?>>();
      final sorted = [
        for (final item in items) byId.remove(item['id'] as String),
      ];
      if (byId.isNotEmpty || sorted.any((item) => item == null)) {
        throw StateError('Novel sort did not return all candidates');
      }
      _items = sorted.cast<PtiloNovelMergeItem>();
      _sort = mode;
      _suggestedTitle = result['suggestedTitle'] as String?;
    } catch (error) {
      if (mounted) _error = '$error';
    } finally {
      if (mounted) {
        setState(() {
          _loading = false;
          _statusMessage = null;
        });
      }
    }
  }

  void _move(int from, int to) => setState(() {
    _sort = 'custom';
    _items.insert(to, _items.removeAt(from));
  });

  Future<void> _submit() async {
    final labels = context.t.novelDownloadStudio;
    final selected = _items
        .where((item) => _selected.contains(item.key))
        .toList();
    if (_working || selected.isEmpty) return;
    final isMerge = _mode != PtiloNovelDownloadMode.individual;
    setState(() {
      _working = true;
      _error = null;
      _statusMessage = switch (_mode) {
        PtiloNovelDownloadMode.merge =>
          '正在并发抓取并合并 ${selected.length} 篇小说…',
        PtiloNovelDownloadMode.mergePerSeries =>
          '正在按系列合并 ${selected.length} 篇小说…',
        PtiloNovelDownloadMode.individual =>
          '正在批量下载 ${selected.length} 篇小说…',
      };
    });
    try {
      final result = await widget.client.downloadNovels(
        items: [
          for (final item in selected) item.toRpc(includeContent: isMerge),
        ],
        merge: isMerge,
        mode: _mode.rpcValue,
        format: _format,
        bookTitle: _mode == PtiloNovelDownloadMode.merge ? _title.text : null,
        skipFailed: isMerge && _skipFailed,
        fastTextOnly: true,
        concurrency: 3,
      );
      await widget.onDownloadsChanged?.call();
      if (!mounted) return;
      final completed = (result['completedCount'] as num?)?.toInt() ?? 0;
      final mergedBooks = (result['mergedBooks'] as num?)?.toInt();
      final summary = mergedBooks != null && mergedBooks > 0
          ? '已完成 $completed / ${selected.length} 篇（生成 $mergedBooks 个合集文件）'
          : labels.completed(done: completed, total: selected.length);
      final failures = (result['failed'] as List<Object?>? ?? const [])
          .cast<Map<String, Object?>>();
      final path = result['outputPath'] as String?;
      if (failures.isNotEmpty) {
        final failedIds = {for (final row in failures) '${row['id']}'};
        _selected.removeWhere((key) => !failedIds.contains(key));
        final first = failures.first;
        final savedHint = path != null && path.isNotEmpty ? '\n已保存：$path' : '';
        _error =
            '$summary$savedHint\n跳过 ${failures.length} 篇（已保留勾选以便重试）\n#${first['id']}: ${first['message']}';
      } else {
        Navigator.of(context).pop(path == null ? summary : '$summary\n$path');
      }
    } catch (error) {
      if (mounted) _error = '$error';
    } finally {
      if (mounted) {
        setState(() {
          _working = false;
          _statusMessage = null;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final labels = context.t.novelDownloadStudio;
    final t = context.t.ptilo;
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final sortLabels = <String, String>{
      'smart_auto': labels.smartOrder,
      'series_group_then_chapter': labels.seriesOrder,
      'author_group_then_series': labels.authorOrder,
      'title_natural_asc': labels.titleAscending,
      'title_natural_desc': labels.titleDescending,
      'publish_time_asc': labels.oldestFirst,
      'publish_time_desc': labels.newestFirst,
      'bookmarks_desc': labels.mostBookmarked,
      'word_count_asc': labels.shortestFirst,
      'word_count_desc': labels.longestFirst,
      'custom': labels.manualOrder,
    };
    final canEdit = !_loading && !_working && !_loadFailed;
    final canDownloadIndividually =
        _items.isNotEmpty &&
        _items.every((item) => (int.tryParse(item.key) ?? 0) > 0);
    final showPerSeriesOption =
        _distinctSeriesCount >= 2 || widget.seriesIds.length >= 2;
    final visible = _items.indexed.where((entry) {
      final item = entry.$2;
      return _query.isEmpty ||
          [
            item.title,
            item.authorName,
            item.seriesTitle ?? '',
            item.key,
          ].any((field) => field.toLowerCase().contains(_query));
    });
    final totalSelectedChars = _items
        .where((item) => _selected.contains(item.key))
        .fold<int>(0, (sum, item) => sum + item.textLength);

    return PopScope(
      canPop: !_working,
      child: Column(
        key: const ValueKey('ptilo_novel_merge_studio_sheet'),
        children: [
          ListTile(
            title: Text(t.batch_novel_merge_studio),
            subtitle: _statusMessage != null
                ? Text(
                    _statusMessage!,
                    style: textTheme.labelSmall?.copyWith(
                      color: scheme.primary,
                      fontWeight: FontWeight.w600,
                    ),
                  )
                : (_items.isNotEmpty
                      ? Text(
                          [
                            '共 ${_items.length} 篇',
                            if (_distinctSeriesCount > 0)
                              '$_distinctSeriesCount 个系列',
                            if (totalSelectedChars > 0)
                              '已选约 ${(totalSelectedChars / 1000).toStringAsFixed(1)}k 字',
                          ].join(' · '),
                          style: textTheme.labelSmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        )
                      : null),
            trailing: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                if (widget.seriesId != null || widget.seriesIds.isNotEmpty)
                  IconButton(
                    key: const ValueKey('novel_studio_refresh_btn'),
                    tooltip: '强制刷新远程章节目录',
                    onPressed: canEdit ? () => _load(forceRefresh: true) : null,
                    icon: const GlyphIcon(AppGlyphs.refresh),
                  ),
                IconButton(
                  tooltip: t.close,
                  onPressed: _working ? null : () => Navigator.of(context).pop(),
                  icon: const GlyphIcon(AppGlyphs.close),
                ),
              ],
            ),
          ),
          if (_loading || _working) const M3EProgressIndicator.linear(),
          Expanded(
            child: ListView(
              controller: widget.scrollController,
              padding: const EdgeInsets.symmetric(horizontal: 16),
              children: [
                if (_error case final error?)
                  Padding(
                    padding: const EdgeInsets.only(bottom: 8),
                    child: Material(
                      color: scheme.errorContainer,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(14),
                      ),
                      child: Padding(
                        padding: const EdgeInsets.all(12),
                        child: Text(
                          labels.failed(error: error),
                          style: textTheme.bodySmall?.copyWith(
                            color: scheme.onErrorContainer,
                          ),
                        ),
                      ),
                    ),
                  ),
                if (_loadFailed)
                  TextButton(
                    onPressed: () => _load(forceRefresh: true),
                    child: Text(labels.retry),
                  ),
                if (!_loading && !_loadFailed && _items.isEmpty)
                  Padding(
                    padding: const EdgeInsets.symmetric(vertical: 24),
                    child: Center(child: Text(labels.empty)),
                  ),
                if (_items.isNotEmpty) ...[
                  Wrap(
                    spacing: 8,
                    runSpacing: 6,
                    children: [
                      ChoiceChip(
                        key: const ValueKey('novel_download_merge'),
                        label: Text(labels.merge),
                        selected: _mode == PtiloNovelDownloadMode.merge,
                        onSelected: canEdit
                            ? (_) => setState(
                                () => _mode = PtiloNovelDownloadMode.merge,
                              )
                            : null,
                      ),
                      if (showPerSeriesOption)
                        ChoiceChip(
                          key: const ValueKey('novel_download_merge_per_series'),
                          label: const Text('按系列各自合并'),
                          selected:
                              _mode == PtiloNovelDownloadMode.mergePerSeries,
                          onSelected: canEdit
                              ? (_) => setState(
                                  () => _mode =
                                      PtiloNovelDownloadMode.mergePerSeries,
                                )
                              : null,
                        ),
                      ChoiceChip(
                        key: const ValueKey('novel_download_individual'),
                        label: Text(labels.individual),
                        selected: _mode == PtiloNovelDownloadMode.individual,
                        onSelected: canEdit && canDownloadIndividually
                            ? (_) => setState(
                                () => _mode = PtiloNovelDownloadMode.individual,
                              )
                            : null,
                      ),
                    ],
                  ),
                  const SizedBox(height: 6),
                  Wrap(
                    spacing: 8,
                    runSpacing: 6,
                    crossAxisAlignment: WrapCrossAlignment.center,
                    children: [
                      VenireMoreMenuButton(
                        key: const ValueKey('novel_download_format'),
                        enabled: canEdit,
                        child: Text(_format.toUpperCase()),
                        itemsBuilder: (_) => [
                          for (final format in const [
                            'epub',
                            'txt',
                            'md',
                            'html',
                          ])
                            VenireMoreMenuItem(
                              label: format.toUpperCase(),
                              checked: _format == format,
                              onPressed: () => setState(() => _format = format),
                            ),
                        ],
                      ),
                      VenireMoreMenuButton(
                        enabled: canEdit,
                        child: Text(sortLabels[_sort] ?? _sort),
                        itemsBuilder: (_) => [
                          for (final entry in sortLabels.entries)
                            VenireMoreMenuItem(
                              label: entry.value,
                              checked: _sort == entry.key,
                              onPressed: () => _sortItems(entry.key),
                            ),
                        ],
                      ),
                      if (_mode != PtiloNovelDownloadMode.individual)
                        FilterChip(
                          key: const ValueKey('novel_merge_skip_failed_chip'),
                          label: const Text('跳过失败章节'),
                          selected: _skipFailed,
                          onSelected: canEdit
                              ? (v) => setState(() => _skipFailed = v)
                              : null,
                        ),
                    ],
                  ),
                  if (_mode == PtiloNovelDownloadMode.merge)
                    TextField(
                      controller: _title,
                      enabled: canEdit,
                      decoration: InputDecoration(
                        labelText: labels.bookTitle,
                        hintText: _selected.length == _items.length
                            ? _suggestedTitle
                            : null,
                      ),
                    ),
                  TextField(
                    enabled: canEdit,
                    onChanged: (value) =>
                        setState(() => _query = value.trim().toLowerCase()),
                    decoration: InputDecoration(labelText: labels.search),
                  ),
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      TextButton(
                        onPressed: canEdit
                            ? () => setState(() {
                                final all = _selected.length == _items.length;
                                _selected.clear();
                                if (!all) {
                                  _selected.addAll(
                                    _items.map((item) => item.key),
                                  );
                                }
                              })
                            : null,
                        child: Text(
                          _selected.length == _items.length
                              ? labels.selectNone
                              : labels.selectAll,
                        ),
                      ),
                      if (_query.isNotEmpty)
                        Text(
                          '匹配 ${visible.length} 篇',
                          style: textTheme.labelSmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                    ],
                  ),
                  for (final (index, item) in visible)
                    Row(
                      children: [
                        Expanded(
                          child: ListTile(
                            key: ValueKey('merge_novel_${item.key}'),
                            dense: true,
                            contentPadding: EdgeInsets.zero,
                            onTap: canEdit
                                ? () => setState(() {
                                    if (_selected.contains(item.key)) {
                                      _selected.remove(item.key);
                                    } else {
                                      _selected.add(item.key);
                                    }
                                  })
                                : null,
                            leading: Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                VenireCheckbox(
                                  value: _selected.contains(item.key),
                                  onChanged: canEdit
                                      ? (value) => setState(() {
                                          if (value == true) {
                                            _selected.add(item.key);
                                          } else {
                                            _selected.remove(item.key);
                                          }
                                        })
                                      : null,
                                ),
                                SizedBox(
                                  width: 24,
                                  child: Text(
                                    '${index + 1}',
                                    textAlign: TextAlign.center,
                                    style: textTheme.labelSmall?.copyWith(
                                      color: scheme.onSurfaceVariant,
                                      fontWeight: FontWeight.w700,
                                    ),
                                  ),
                                ),
                              ],
                            ),
                            title: Text(
                              item.title,
                              maxLines: 2,
                              overflow: TextOverflow.ellipsis,
                            ),
                            subtitle: Text(
                              [
                                item.authorName,
                                item.seriesTitle ?? '',
                                if (item.textLength > 0)
                                  '${item.textLength} 字',
                                if (item.content.isNotEmpty) '已缓存正文',
                              ].where((s) => s.isNotEmpty).join(' · '),
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                            ),
                          ),
                        ),
                        IconButton(
                          tooltip: labels.moveUp,
                          onPressed: canEdit && index > 0
                              ? () => _move(index, index - 1)
                              : null,
                          icon: const VenireAutoGlyphIcon.fromIconData(
                            Icons.arrow_upward_rounded,
                          ),
                        ),
                        IconButton(
                          tooltip: labels.moveDown,
                          onPressed: canEdit && index < _items.length - 1
                              ? () => _move(index, index + 1)
                              : null,
                          icon: const VenireAutoGlyphIcon.fromIconData(
                            Icons.arrow_downward_rounded,
                          ),
                        ),
                      ],
                    ),
                ],
              ],
            ),
          ),
          Padding(
            padding: const EdgeInsets.all(12),
            child: OverflowBar(
              spacing: 12,
              overflowSpacing: 4,
              alignment: MainAxisAlignment.end,
              children: [
                Text(
                  labels.selected(
                    count: _selected.length,
                    total: _items.length,
                  ),
                ),
                FilledButton.icon(
                  key: const ValueKey('novel_merge_confirm_btn'),
                  onPressed:
                      canEdit &&
                          _selected.isNotEmpty &&
                          (_mode != PtiloNovelDownloadMode.individual ||
                              canDownloadIndividually)
                      ? _submit
                      : null,
                  icon: const GlyphIcon(AppGlyphs.download),
                  label: Text(switch (_mode) {
                    PtiloNovelDownloadMode.merge => labels.mergeDownload,
                    PtiloNovelDownloadMode.mergePerSeries => '按系列合并下载',
                    PtiloNovelDownloadMode.individual => labels.batchDownload,
                  }),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
