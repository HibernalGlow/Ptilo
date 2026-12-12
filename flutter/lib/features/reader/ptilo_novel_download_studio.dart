import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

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
        id: item['id'] as String,
        title: item['title'] as String? ?? '',
        authorName: item['authorName'] as String? ?? '',
        authorId: item['authorId'] as int? ?? 0,
        seriesId: item['seriesId'] as int?,
        seriesTitle: item['seriesTitle'] as String?,
        seriesOrderHint: item['seriesOrderHint'] as int?,
        textLength: item['textLength'] as int? ?? 0,
        totalBookmarks: item['totalBookmarks'] as int? ?? 0,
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
  bool startWithMerge = true,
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
      startWithMerge: startWithMerge,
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
    required this.startWithMerge,
    required this.onDownloadsChanged,
    required this.scrollController,
  });

  final PtiloCoreClient client;
  final List<PtiloNovelMergeItem> items;
  final int? seriesId;
  final bool startWithMerge;
  final Future<void> Function()? onDownloadsChanged;
  final ScrollController? scrollController;

  @override
  State<_NovelDownloadStudio> createState() => _NovelDownloadStudioState();
}

class _NovelDownloadStudioState extends State<_NovelDownloadStudio> {
  final _title = TextEditingController();
  final _selected = <String>{};
  List<PtiloNovelMergeItem> _items = [];
  late bool _merge = widget.startWithMerge;
  bool _loading = true, _working = false;
  String? _suggestedTitle;
  bool _loadFailed = false;
  String _sort = 'smart_auto', _format = 'epub', _query = '';
  String? _error;

  @override
  void initState() {
    super.initState();
    _sort = widget.seriesId == null ? 'smart_auto' : 'custom';
    _load();
  }

  @override
  void dispose() {
    _title.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _loadFailed = false;
      _error = null;
    });
    try {
      final seriesId = widget.seriesId;
      final items = seriesId == null
          ? widget.items
          : (await widget.client.loadNovelSeriesForDownload(seriesId))
                .map(PtiloNovelMergeItem.fromSeries);
      if (!mounted) return;
      _items = {for (final item in items) item.key: item}.values.toList();
      _selected.addAll(_items.map((item) => item.key));
    } catch (error) {
      if (!mounted) return;
      setState(() {
        _loadFailed = true;
        _loading = false;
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
      if (mounted) setState(() => _loading = false);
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
    setState(() {
      _working = true;
      _error = null;
    });
    try {
      final result = await widget.client.downloadNovels(
        items: [
          for (final item in selected) item.toRpc(includeContent: _merge),
        ],
        merge: _merge,
        format: _format,
        bookTitle: _merge ? _title.text : null,
      );
      await widget.onDownloadsChanged?.call();
      if (!mounted) return;
      final completed = result['completedCount'] as int;
      final summary = labels.completed(done: completed, total: selected.length);
      final failures = (result['failed'] as List<Object?>? ?? const [])
          .cast<Map<String, Object?>>();
      if (failures.isNotEmpty) {
        final failedIds = {for (final row in failures) row['id']};
        _selected.removeWhere((key) => !failedIds.contains(key));
        final first = failures.first;
        _error = '$summary\n#${first['id']}: ${first['message']}';
      } else {
        final path = result['outputPath'] as String?;
        Navigator.of(context).pop(path == null ? summary : '$summary\n$path');
      }
    } catch (error) {
      if (mounted) _error = '$error';
    } finally {
      if (mounted) setState(() => _working = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final labels = context.t.novelDownloadStudio;
    final t = context.t.ptilo;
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
    return PopScope(
      canPop: !_working,
      child: Column(
        key: const ValueKey('ptilo_novel_merge_studio_sheet'),
        children: [
          ListTile(
            title: Text(t.batch_novel_merge_studio),
            trailing: IconButton(
              tooltip: t.close,
              onPressed: _working ? null : () => Navigator.of(context).pop(),
              icon: const GlyphIcon(AppGlyphs.close),
            ),
          ),
          if (_loading || _working) const M3EProgressIndicator.linear(),
          Expanded(
            child: ListView(
              controller: widget.scrollController,
              padding: const EdgeInsets.symmetric(horizontal: 16),
              children: [
                if (_error case final error?)
                  Text(
                    labels.failed(error: error),
                    style: TextStyle(
                      color: Theme.of(context).colorScheme.error,
                    ),
                  ),
                if (_loadFailed)
                  TextButton(onPressed: _load, child: Text(labels.retry)),
                if (!_loading && !_loadFailed && _items.isEmpty)
                  Text(labels.empty),
                if (_items.isNotEmpty) ...[
                  Wrap(
                    spacing: 8,
                    runSpacing: 4,
                    children: [
                      ChoiceChip(
                        label: Text(labels.merge),
                        selected: _merge,
                        onSelected: canEdit
                            ? (_) => setState(() => _merge = true)
                            : null,
                      ),
                      ChoiceChip(
                        key: const ValueKey('novel_download_individual'),
                        label: Text(labels.individual),
                        selected: !_merge,
                        onSelected: canEdit && canDownloadIndividually
                            ? (_) => setState(() => _merge = false)
                            : null,
                      ),
                    ],
                  ),
                  Wrap(
                    spacing: 8,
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
                    ],
                  ),
                  if (_merge)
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
                  TextButton(
                    onPressed: canEdit
                        ? () => setState(() {
                            final all = _selected.length == _items.length;
                            _selected.clear();
                            if (!all)
                              _selected.addAll(_items.map((item) => item.key));
                          })
                        : null,
                    child: Text(
                      _selected.length == _items.length
                          ? labels.selectNone
                          : labels.selectAll,
                    ),
                  ),
                  for (final (index, item) in visible)
                    Row(
                      children: [
                        Expanded(
                          child: ListTile(
                            key: ValueKey('merge_novel_${item.key}'),
                            onTap: canEdit
                                ? () => setState(() {
                                    if (_selected.contains(item.key)) {
                                      _selected.remove(item.key);
                                    } else {
                                      _selected.add(item.key);
                                    }
                                  })
                                : null,
                            leading: VenireCheckbox(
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
                            title: Text(
                              item.title,
                              maxLines: 2,
                              overflow: TextOverflow.ellipsis,
                            ),
                            subtitle: Text(
                              [
                                item.authorName,
                                item.seriesTitle ?? '',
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
                          (_merge || canDownloadIndividually)
                      ? _submit
                      : null,
                  icon: const GlyphIcon(AppGlyphs.download),
                  label: Text(
                    _merge ? labels.mergeDownload : labels.batchDownload,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
