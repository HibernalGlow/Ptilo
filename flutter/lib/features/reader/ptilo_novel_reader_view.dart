import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 小说合并工作室候选章节条目（支持跨系列合并与自定义/智能排序）。
class PtiloNovelMergeItem {
  const PtiloNovelMergeItem({
    required this.id,
    required this.title,
    required this.authorName,
    required this.content,
    this.seriesTitle,
  });

  final String id;
  final String title;
  final String authorName;
  final String content;
  final String? seriesTitle;
}

/// 1:1 复刻原版 `NovelReaderV3`：
/// - 详情头部将「标签与评论」置于简介/正文上方；
/// - 内置字号/行距调节与静默自动恢复进度开关（真实写入 `PtiloSettingsStore`）；
/// - 集成一键打开 `showPtiloNovelMergeStudioSheet` 批量合并多篇小说。
class PtiloNovelReaderView extends StatefulWidget {
  const PtiloNovelReaderView({
    super.key,
    required this.title,
    required this.authorName,
    required this.contentText,
    required this.settingsStore,
    this.stateStore,
    this.workKey,
    this.accountId = 0,
    this.tags = const [],
    this.description = '',
    this.comments = const [],
    this.onClose,
    this.onOpenMergeStudio,
  });

  final String title;
  final String authorName;
  final String contentText;
  final PtiloSettingsStore settingsStore;
  final VenireStateStore? stateStore;
  final String? workKey;
  final int accountId;
  final List<String> tags;
  final String description;
  final List<String> comments;
  final VoidCallback? onClose;
  final VoidCallback? onOpenMergeStudio;

  @override
  State<PtiloNovelReaderView> createState() => _PtiloNovelReaderViewState();
}

class _PtiloNovelReaderViewState extends State<PtiloNovelReaderView> {
  final ScrollController _scrollController = ScrollController();
  double _progress = 0.0;
  double _lastPersistedProgress = -1.0;

  String get _resolvedWorkKey =>
      widget.workKey ?? 'novel:${widget.title.hashCode}';

  @override
  void initState() {
    super.initState();
    _scrollController.addListener(_onScroll);
    _restoreProgressIfEnabled();
  }

  Future<void> _restoreProgressIfEnabled() async {
    final autoRestore = widget.settingsStore.boolValue(
      'novelReader.autoRestoreProgress',
      true,
    );
    if (!autoRestore) return;
    try {
      final saved = await widget.settingsStore.client.getReaderProgress(
        accountId: widget.accountId,
        workKey: _resolvedWorkKey,
      );
      if (!mounted || saved == null) return;
      final ratio = (saved['scrollRatio'] as num?)?.toDouble() ?? 0.0;
      if (ratio <= 0.0) return;
      final clamped = ratio.clamp(0.0, 1.0);
      setState(() {
        _progress = clamped;
        _lastPersistedProgress = clamped;
      });
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (!mounted || !_scrollController.hasClients) return;
        final max = _scrollController.position.maxScrollExtent;
        if (max > 0) {
          _scrollController.jumpTo(max * clamped);
        }
      });
    } catch (_) {
      // 离线/测试环境无 Rust 传输层时静默忽略。
    }
  }

  void _persistProgress(double ratio) {
    final clamped = ratio.clamp(0.0, 1.0);
    _lastPersistedProgress = clamped;
    widget.settingsStore.client
        .saveReaderProgress(
          accountId: widget.accountId,
          workKey: _resolvedWorkKey,
          workType: 'novel',
          position: (clamped * 1000).round(),
          total: 1000,
          scrollRatio: clamped,
        )
        .catchError((_) {});
    widget.stateStore
        ?.updateNovelProgress(
          novelId: _resolvedWorkKey,
          chapterIndex: 0,
          charOffset: (clamped * 1000).round(),
          totalChars: 1000,
          progress: clamped,
        )
        .catchError((_) => widget.stateStore!.current);
  }

  void _onScroll() {
    if (!_scrollController.hasClients) return;
    final max = _scrollController.position.maxScrollExtent;
    final next = max <= 0
        ? 0.0
        : (_scrollController.offset / max).clamp(0.0, 1.0);
    if ((next - _progress).abs() >= 0.02) {
      setState(() => _progress = next);
    }
    if ((next - _lastPersistedProgress).abs() >= 0.05) {
      _persistProgress(next);
    }
  }

  @override
  void dispose() {
    if ((_progress - _lastPersistedProgress).abs() >= 0.005 && _progress > 0) {
      _persistProgress(_progress);
    }
    _scrollController.removeListener(_onScroll);
    _scrollController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final shell = VenireShellScope.maybeOf(context);
    final hasEmbeddedFushi =
        shell != null &&
        shell.registeredModules.any(
          (m) => m is VenireEmbeddedNovelReaderProvider,
        ) &&
        widget.contentText.trim().isNotEmpty;
    if (hasEmbeddedFushi) {
      return VenireNovelReaderHost(
        request: OpenNovelRequest(
          sourceId: 'pixiv',
          uri: 'ptilo://novel/${widget.title.hashCode}',
          title: widget.title,
          contentText: widget.contentText,
          authorName: widget.authorName,
          sessionDelegate: const ReaderSessionDelegate(
            persistInHostHistory: false,
          ),
        ),
        fallback: _buildFallbackReader,
      );
    }
    return _buildFallbackReader(context);
  }

  Widget _buildFallbackReader(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final fontSize = widget.settingsStore
        .intValue(
          'novelReader.fontSizeSp',
          widget.settingsStore.intValue('novelReader.novelFontSize', 17),
        )
        .toDouble()
        .clamp(13.0, 28.0);
    final lineHeight = widget.settingsStore
        .doubleValue(
          'novelReader.lineHeightMultiplier',
          widget.settingsStore.doubleValue('novelReader.novelLineSpacing', 1.75),
        )
        .clamp(1.2, 2.4);
    final autoRestore = widget.settingsStore.boolValue(
      'novelReader.autoRestoreProgress',
      true,
    );

    return Scaffold(
      key: const ValueKey('ptilo_novel_reader_view'),
      appBar: AppBar(
        leading: widget.onClose == null
            ? null
            : IconButton(
                onPressed: widget.onClose,
                icon: const Icon(Icons.arrow_back_rounded),
              ),
        title: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(widget.title, maxLines: 1, overflow: TextOverflow.ellipsis),
            Text(
              t.ptilo.widget_authorname_progress_progress_100_round(
                ph1: widget.authorName,
                ph2: (_progress * 100).round(),
              ),
              style: Theme.of(context).textTheme.labelSmall
                  ?.copyWith(color: scheme.onSurfaceVariant),
            ),
          ],
        ),
        actions: [
          if (widget.onOpenMergeStudio != null)
            IconButton(
              key: const ValueKey('novel_reader_merge_btn'),
              tooltip: t.ptilo.batch_novel_merge_studio,
              onPressed: widget.onOpenMergeStudio,
              icon: const Icon(Icons.merge_type_rounded),
            ),
          IconButton(
            tooltip: t.ptilo.decrease_font_size,
            onPressed: () => widget.settingsStore.setValue(
              'novelReader.fontSizeSp',
              (fontSize - 1).round().clamp(13, 28),
            ),
            icon: const Icon(Icons.text_decrease_rounded),
          ),
          IconButton(
            tooltip: t.ptilo.increase_font_size,
            onPressed: () => widget.settingsStore.setValue(
              'novelReader.fontSizeSp',
              (fontSize + 1).round().clamp(13, 28),
            ),
            icon: const Icon(Icons.text_increase_rounded),
          ),
        ],
      ),
      body: Column(
        children: [
          M3EProgressIndicator.linear(value: _progress),
          Expanded(
            child: ListView(
              controller: _scrollController,
              padding: const EdgeInsets.fromLTRB(22, 16, 22, 96),
              children: [
                if (widget.tags.isNotEmpty) ...[
                  Wrap(
                    key: const ValueKey('novel_reader_tags_above_intro'),
                    spacing: 6,
                    runSpacing: 6,
                    children: [
                      for (final tag in widget.tags)
                        Chip(
                          visualDensity: VisualDensity.compact,
                          label: Text('#$tag'),
                        ),
                    ],
                  ),
                  const SizedBox(height: 10),
                ],
                if (widget.comments.isNotEmpty) ...[
                  Card(
                    key: const ValueKey('novel_reader_comments_above_intro'),
                    child: Padding(
                      padding: const EdgeInsets.all(12),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            t.ptilo.featured_comments_widget_comments_length(
                              ph1: widget.comments.length,
                            ),
                            style: Theme.of(context).textTheme.labelLarge
                                ?.copyWith(fontWeight: FontWeight.w700),
                          ),
                          const SizedBox(height: 6),
                          for (final c in widget.comments.take(3))
                            Padding(
                              padding: const EdgeInsets.only(bottom: 4),
                              child: Text(
                                c,
                                style: Theme.of(context).textTheme.bodySmall,
                              ),
                            ),
                        ],
                      ),
                    ),
                  ),
                  const SizedBox(height: 10),
                ],
                if (widget.description.isNotEmpty) ...[
                  Container(
                    padding: const EdgeInsets.all(12),
                    decoration: BoxDecoration(
                      color: scheme.surfaceContainerLow,
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: Text(
                      widget.description,
                      style: Theme.of(context).textTheme.bodySmall
                          ?.copyWith(color: scheme.onSurfaceVariant),
                    ),
                  ),
                  const SizedBox(height: 16),
                ],
                SelectableText(
                  widget.contentText,
                  style: TextStyle(fontSize: fontSize, height: lineHeight),
                ),
                const SizedBox(height: 24),
                VenireSwitchListTile(
                  contentPadding: EdgeInsets.zero,
                  title: Text(
                    t
                        .ptilo
                        .silently_restore_the_last_reading_progress_each_time,
                  ),
                  value: autoRestore,
                  onChanged: (v) => widget.settingsStore.setValue(
                    'novelReader.autoRestoreProgress',
                    v,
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

/// 1:1 复刻原版 `PtiloNovelMergeStudioSheet.kt`：跨系列批量合并多篇小说、智能排序与一键导出文本。
Future<String?> showPtiloNovelMergeStudioSheet(
  BuildContext context, {
  required List<PtiloNovelMergeItem> items,
  PtiloCoreClient? client,
}) {
  return VenireAdaptiveSheet.show<String>(
    context: context,
    detents: const [0.65, 0.9],
    builder: (_, _) =>
        _PtiloNovelMergeStudioSheet(initialItems: items, client: client),
  );
}

class _PtiloNovelMergeStudioSheet extends StatefulWidget {
  const _PtiloNovelMergeStudioSheet({required this.initialItems, this.client});

  final List<PtiloNovelMergeItem> initialItems;
  final PtiloCoreClient? client;

  @override
  State<_PtiloNovelMergeStudioSheet> createState() =>
      _PtiloNovelMergeStudioSheetState();
}

class _PtiloNovelMergeStudioSheetState
    extends State<_PtiloNovelMergeStudioSheet> {
  late List<PtiloNovelMergeItem> _ordered;
  bool _smartSortRequested = false;

  @override
  void initState() {
    super.initState();
    _ordered = List.of(widget.initialItems);
  }

  Future<String> _mergeViaRustOrFallback() async {
    final client = widget.client;
    if (client != null && client.isLiveKotlinDaemon) {
      try {
        final res = await client.mergeNovels(
          items: [
            for (final item in _ordered)
              {
                'id': item.id,
                'title': item.title,
                'authorName': item.authorName,
                'content': item.content,
                if (item.seriesTitle != null) 'seriesTitle': item.seriesTitle,
              },
          ],
          smartSort: _smartSortRequested,
        );
        if (res.text.isNotEmpty) return res.text;
      } catch (_) {}
    }
    return _buildMergedText();
  }

  String _buildMergedText() {
    final buf = StringBuffer();
    for (var i = 0; i < _ordered.length; i++) {
      final item = _ordered[i];
      buf.writeln(
        t.ptilo.chapter_i_1_item_title_item_authorname(
          ph1: i + 1,
          ph2: item.title,
          ph3: item.authorName,
        ),
      );
      if (item.seriesTitle != null && item.seriesTitle!.isNotEmpty) {
        buf.writeln(t.ptilo.series_item_seriestitle(ph1: item.seriesTitle ?? '',));
      }
      buf.writeln();
      buf.writeln(item.content);
      buf.writeln('\n');
    }
    return buf.toString().trim();
  }

  @override
  Widget build(BuildContext context) {
    return SafeArea(
      child: Padding(
        key: const ValueKey('ptilo_novel_merge_studio_sheet'),
        padding: const EdgeInsets.all(20),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                const Icon(Icons.merge_type_rounded),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    t.ptilo.batch_novel_merge_studio_ordered_length_works(
                      ph1: _ordered.length,
                    ),
                    style: Theme.of(context).textTheme.titleMedium
                        ?.copyWith(fontWeight: FontWeight.w800),
                  ),
                ),
                OutlinedButton(
                  key: const ValueKey('novel_merge_smart_sort_btn'),
                  onPressed: () async {
                    _smartSortRequested = true;
                    final client = widget.client;
                    if (client != null) {
                      try {
                        final res = await client.sortNovelsForMerge(
                          sortMode: 'smart_auto',
                          items: [
                            for (final item in _ordered)
                              {
                                'id': item.id,
                                'title': item.title,
                                'authorName': item.authorName,
                                'content': item.content,
                                if (item.seriesTitle != null)
                                  'seriesTitle': item.seriesTitle,
                              },
                          ],
                        );
                        final rawItems = (res['items'] as List<Object?>? ??
                                const [])
                            .whereType<Map<String, Object?>>();
                        if (rawItems.isNotEmpty) {
                          final byId = {
                            for (final item in _ordered) item.id: item,
                          };
                          final sorted = <PtiloNovelMergeItem>[
                            for (final row in rawItems)
                              if (byId[row['id']?.toString()] case final found?)
                                found,
                          ];
                          if (sorted.length == _ordered.length && mounted) {
                            setState(() => _ordered = sorted);
                            return;
                          }
                        }
                      } catch (_) {}
                    }
                    if (!mounted) return;
                    setState(() {
                      _ordered.sort(
                        (a, b) => _naturalCompareTitle(a.title, b.title),
                      );
                    });
                  },
                  child: Text(t.ptilo.smart_sort),
                ),
              ],
            ),
            const SizedBox(height: 12),
            SizedBox(
              height: 220,
              child: ReorderableListView.builder(
                itemCount: _ordered.length,
                onReorder: (oldIdx, newIdx) {
                  setState(() {
                    if (newIdx > oldIdx) newIdx -= 1;
                    final moved = _ordered.removeAt(oldIdx);
                    _ordered.insert(newIdx, moved);
                  });
                },
                itemBuilder: (context, idx) {
                  final item = _ordered[idx];
                  return ListTile(
                    key: ValueKey('merge_novel_${item.id}'),
                    dense: true,
                    leading: CircleAvatar(
                      radius: 13,
                      child: Text('${idx + 1}'),
                    ),
                    title: Text(item.title),
                    subtitle: Text(
                      '${item.authorName}${item.seriesTitle != null ? ' · ${item.seriesTitle}' : ''}',
                    ),
                    trailing: const Icon(Icons.drag_handle_rounded),
                  );
                },
              ),
            ),
            const SizedBox(height: 12),
            Row(
              mainAxisAlignment: MainAxisAlignment.end,
              children: [
                TextButton(
                  onPressed: () => Navigator.of(context).pop(),
                  child: Text(t.ptilo.cancel),
                ),
                const SizedBox(width: 8),
                FilledButton.icon(
                  key: const ValueKey('novel_merge_confirm_btn'),
                  onPressed: () async {
                    final merged = await _mergeViaRustOrFallback();
                    await Clipboard.setData(ClipboardData(text: merged));
                    if (!context.mounted) return;
                    Navigator.of(context).pop(merged);
                  },
                  icon: const Icon(Icons.done_all_rounded, size: 16),
                  label: Text(t.ptilo.merge_and_copy),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

int _naturalCompareTitle(String a, String b) {
  final re = RegExp(r'\d+|\D+');
  final ta = [for (final m in re.allMatches(a)) m.group(0)!];
  final tb = [for (final m in re.allMatches(b)) m.group(0)!];
  final len = ta.length < tb.length ? ta.length : tb.length;
  for (var i = 0; i < len; i++) {
    final na = int.tryParse(ta[i]);
    final nb = int.tryParse(tb[i]);
    final cmp = (na != null && nb != null)
        ? na.compareTo(nb)
        : ta[i].compareTo(tb[i]);
    if (cmp != 0) return cmp;
  }
  return ta.length.compareTo(tb.length);
}
