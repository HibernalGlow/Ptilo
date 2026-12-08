import 'dart:io';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/reader/ptilo_novel_reader_view.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 构造用于打开小说气泡或章节的轻量占位作品项。
PtiloArtworkItem ptiloNovelPlaceholderArtwork(
  String id, {
  String? title,
  String authorName = 'Pixiv',
  String artistId = 'artist:0',
}) {
  final resolvedTitle = (title != null && title.isNotEmpty)
      ? title
      : 'Novel #$id';
  return PtiloArtworkItem(
    id: id,
    title: resolvedTitle,
    translatedTitle: resolvedTitle,
    artistId: artistId,
    artistName: authorName,
    translatedArtistName: authorName,
    artistStatus: const ArtistStatusSnapshot(
      state: ArtistRelationshipState.neutral,
    ),
    mediaType: PtiloMediaLens.novel,
    tags: const [],
    width: 600,
    height: 800,
    pageCount: 1,
    bookmarkCount: 0,
    topColor: const Color(0xFF3A4A3A),
    bottomColor: const Color(0xFF1F2B20),
  );
}

/// 小说系列章节模型。
final class PtiloNovelSeriesChapter {
  const PtiloNovelSeriesChapter({
    required this.novelId,
    required this.title,
    required this.authorName,
    this.text = '',
    this.textLength = 0,
    this.seriesTitle,
  });

  final String novelId;
  final String title;
  final String authorName;
  final String text;
  final int textLength;
  final String? seriesTitle;
}

/// 1:1 复刻 CMP `PtiloNovelSeriesWorkspaceHost.kt`：
/// - 展示小说系列全部章节与当前阅读进度（从 Rust `reader_progress.get` 读取）；
/// - 点击章节直接切入 Fushi 嵌入式小说阅读器或小说气泡；
/// - 支持一键打开「批量合并工坊」与经 Rust `novel.export_txt` 导出整套系列 TXT，以及 `novel.import_txt` 导入本地小说 TXT。
Future<void> showPtiloNovelSeriesWorkspaceSheet(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required String seriesTitle,
  String? seriesId,
  String authorName = '',
  List<PtiloNovelSeriesChapter> initialChapters = const [],
  String? currentNovelId,
  ValueChanged<PtiloNovelSeriesChapter>? onOpenChapter,
}) {
  return VenireAdaptiveSheet.show<void>(
    context: context,
    detents: const [0.7, 0.92],
    builder: (_, _) => PtiloNovelSeriesWorkspaceHost(
      controller: controller,
      seriesTitle: seriesTitle,
      seriesId: seriesId,
      authorName: authorName,
      initialChapters: initialChapters,
      currentNovelId: currentNovelId,
      onOpenChapter: onOpenChapter,
    ),
  );
}

class PtiloNovelSeriesWorkspaceHost extends StatefulWidget {
  const PtiloNovelSeriesWorkspaceHost({
    super.key,
    required this.controller,
    required this.seriesTitle,
    this.seriesId,
    this.authorName = '',
    this.initialChapters = const [],
    this.currentNovelId,
    this.onOpenChapter,
  });

  final PtiloWorkspaceController controller;
  final String seriesTitle;
  final String? seriesId;
  final String authorName;
  final List<PtiloNovelSeriesChapter> initialChapters;
  final String? currentNovelId;
  final ValueChanged<PtiloNovelSeriesChapter>? onOpenChapter;

  @override
  State<PtiloNovelSeriesWorkspaceHost> createState() =>
      _PtiloNovelSeriesWorkspaceHostState();
}

class _PtiloNovelSeriesWorkspaceHostState
    extends State<PtiloNovelSeriesWorkspaceHost> {
  final Map<String, ({int position, int total})> _progressByNovelId = {};
  late List<PtiloNovelSeriesChapter> _chapters;
  bool _exporting = false;

  @override
  void initState() {
    super.initState();
    _chapters = _collectChapters();
    _loadChapterProgress();
  }

  List<PtiloNovelSeriesChapter> _collectChapters() {
    final byId = <String, PtiloNovelSeriesChapter>{};
    for (final ch in widget.initialChapters) {
      byId[ch.novelId] = ch;
    }
    // 合并控制器缓存中同系列的已加载小说与推荐/关注池小说
    for (final entry in widget.controller.novelReadCache.entries) {
      final read = entry.value;
      final sameSeries =
          (widget.seriesId != null &&
              read.seriesId?.toString() == widget.seriesId) ||
          (widget.seriesTitle.isNotEmpty &&
              read.seriesTitle == widget.seriesTitle);
      if (sameSeries) {
        final nid = read.id.toString();
        byId[nid] = PtiloNovelSeriesChapter(
          novelId: nid,
          title: read.title,
          authorName: read.authorName,
          text: read.text,
          textLength: read.text.length,
          seriesTitle: read.seriesTitle ?? widget.seriesTitle,
        );
      }
    }
    for (final art in widget.controller.knownArtworksPool) {
      if (art.mediaType != PtiloMediaLens.novel) continue;
      final sameAuthorAndSeries =
          widget.authorName.isNotEmpty &&
          art.artistName == widget.authorName &&
          (art.title.contains(widget.seriesTitle) ||
              (widget.seriesId != null && art.id == widget.seriesId));
      if (sameAuthorAndSeries && !byId.containsKey(art.id)) {
        byId[art.id] = PtiloNovelSeriesChapter(
          novelId: art.id,
          title: art.title,
          authorName: art.artistName,
          seriesTitle: widget.seriesTitle,
        );
      }
    }
    return byId.values.toList(growable: false);
  }

  Future<void> _loadChapterProgress() async {
    final c = widget.controller;
    if (!c.isLiveBackend) return;
    final aid = c.activeAccountId;
    for (final ch in _chapters) {
      try {
        final data = await c.client.getReaderProgress(
          accountId: aid,
          workKey: 'novel:${ch.novelId}',
        );
        if (data != null && mounted) {
          final pos = (data['position'] as num?)?.toInt() ?? 0;
          final total = (data['total'] as num?)?.toInt() ?? 0;
          setState(() {
            _progressByNovelId[ch.novelId] = (position: pos, total: total);
          });
        }
      } catch (_) {}
    }
  }

  Future<void> _exportSeriesTxt() async {
    if (_exporting || _chapters.isEmpty) return;
    setState(() => _exporting = true);
    try {
      final buf = StringBuffer();
      for (var i = 0; i < _chapters.length; i++) {
        final ch = _chapters[i];
        var body = ch.text;
        if (body.isEmpty) {
          final nid = int.tryParse(ch.novelId);
          if (nid != null && nid > 0 && widget.controller.isLiveBackend) {
            try {
              final loaded = await widget.controller.client.readNovel(nid);
              body = loaded.text;
            } catch (_) {}
          }
        }
        buf.writeln('第 ${i + 1} 章 ${ch.title}');
        buf.writeln();
        buf.writeln(body);
        buf.writeln('\n');
      }
      final safeName = widget.seriesTitle
          .replaceAll(RegExp(r'[^\w\u4e00-\u9fff-]+'), '_')
          .trim();
      final dir = Directory('${Directory.systemTemp.path}/ptilo_novels');
      if (!dir.existsSync()) dir.createSync(recursive: true);
      final dest =
          '${dir.path}/${safeName.isEmpty ? 'novel_series' : safeName}.txt';
      await widget.controller.client.exportNovelTxtRust(
        destPath: dest,
        title: widget.seriesTitle,
        authorName: widget.authorName,
        novelId: int.tryParse(widget.seriesId ?? '') ?? 0,
        text: buf.toString(),
      );
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('已导出系列 TXT：$dest')),
      );
    } catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('导出系列 TXT 失败：$e')),
      );
    } finally {
      if (mounted) setState(() => _exporting = false);
    }
  }

  Future<void> _importLocalTxtDialog() async {
    final pathCtrl = TextEditingController();
    final path = await showDialog<String>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('导入本地小说 TXT 到 Fushi 阅读器'),
        content: TextField(
          controller: pathCtrl,
          decoration: const InputDecoration(
            labelText: '本地 TXT 文件路径',
            hintText: '/path/to/novel.txt',
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(),
            child: const Text('取消'),
          ),
          FilledButton(
            onPressed: () => Navigator.of(ctx).pop(pathCtrl.text.trim()),
            child: const Text('导入并阅读'),
          ),
        ],
      ),
    );
    pathCtrl.dispose();
    if (path == null || path.isEmpty || !mounted) return;
    try {
      final res = await widget.controller.client.importNovelTxtRust(path);
      final title = (res['title'] as String?)?.trim();
      final author = (res['authorName'] as String?)?.trim() ?? '';
      final text = (res['text'] as String?) ?? '';
      if (text.trim().isEmpty || !mounted) return;
      final localId = 'local_${DateTime.now().millisecondsSinceEpoch}';
      final chapter = PtiloNovelSeriesChapter(
        novelId: localId,
        title: (title != null && title.isNotEmpty) ? title : '本地导入小说',
        authorName: author,
        text: text,
        textLength: text.length,
        seriesTitle: widget.seriesTitle,
      );
      setState(() => _chapters = [..._chapters, chapter]);
      widget.onOpenChapter?.call(chapter);
    } catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('导入 TXT 失败：$e')),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return SafeArea(
      child: Padding(
        key: const ValueKey('ptilo_novel_series_workspace_host'),
        padding: const EdgeInsets.fromLTRB(20, 8, 20, 20),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                M3EShapeContainer(
                  kind: M3EShapeKind.clover4Leaf,
                  width: 38,
                  height: 38,
                  color: scheme.primaryContainer,
                  child: Icon(
                    Icons.collections_bookmark_rounded,
                    size: 20,
                    color: scheme.onPrimaryContainer,
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        widget.seriesTitle.isNotEmpty
                            ? widget.seriesTitle
                            : '小说系列工作空间',
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: Theme.of(context).textTheme.titleMedium
                            ?.copyWith(fontWeight: FontWeight.w800),
                      ),
                      Text(
                        [
                          if (widget.authorName.isNotEmpty) widget.authorName,
                          '共 ${_chapters.length} 章',
                          if (widget.seriesId != null)
                            'Series #${widget.seriesId}',
                        ].join(' · '),
                        style: Theme.of(context).textTheme.labelSmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
            const SizedBox(height: 12),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                FilledButton.tonalIcon(
                  key: const ValueKey('novel_series_merge_btn'),
                  onPressed: _chapters.isEmpty
                      ? null
                      : () => showPtiloNovelMergeStudioSheet(
                          context,
                          client: widget.controller.client,
                          items: [
                            for (final ch in _chapters)
                              PtiloNovelMergeItem(
                                id: ch.novelId,
                                title: ch.title,
                                authorName: ch.authorName.isEmpty
                                    ? widget.authorName
                                    : ch.authorName,
                                content: ch.text,
                                seriesTitle: widget.seriesTitle,
                              ),
                          ],
                        ),
                  icon: const Icon(Icons.merge_type_rounded, size: 17),
                  label: const Text('批量合并工坊'),
                ),
                OutlinedButton.icon(
                  key: const ValueKey('novel_series_export_txt_btn'),
                  onPressed: _exporting ? null : _exportSeriesTxt,
                  icon: _exporting
                      ? const SizedBox(
                          width: 14,
                          height: 14,
                          child: CircularProgressIndicator(strokeWidth: 2),
                        )
                      : const Icon(Icons.save_alt_rounded, size: 17),
                  label: const Text('导出系列 TXT'),
                ),
                OutlinedButton.icon(
                  key: const ValueKey('novel_series_import_txt_btn'),
                  onPressed: _importLocalTxtDialog,
                  icon: const Icon(Icons.file_open_outlined, size: 17),
                  label: const Text('导入本地 TXT'),
                ),
              ],
            ),
            const SizedBox(height: 12),
            Flexible(
              child: _chapters.isEmpty
                  ? Center(
                      child: Padding(
                        padding: const EdgeInsets.all(24),
                        child: Text(
                          '暂无章节记录，打开系列任一章节后将自动收录至此工作空间。',
                          style: TextStyle(color: scheme.onSurfaceVariant),
                        ),
                      ),
                    )
                  : ListView.separated(
                      shrinkWrap: true,
                      itemCount: _chapters.length,
                      separatorBuilder: (_, _) => const SizedBox(height: 6),
                      itemBuilder: (context, index) {
                        final ch = _chapters[index];
                        final isCurrent = ch.novelId == widget.currentNovelId;
                        final prog = _progressByNovelId[ch.novelId];
                        final progText = prog != null && prog.total > 0
                            ? '已读 ${prog.position + 1}/${prog.total} 页'
                            : (ch.textLength > 0 ? '${ch.textLength} 字' : '点击打开');
                        return ListTile(
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(16),
                          ),
                          tileColor: isCurrent
                              ? scheme.primaryContainer.withValues(alpha: 0.55)
                              : scheme.surfaceContainerHigh,
                          leading: CircleAvatar(
                            radius: 15,
                            backgroundColor: isCurrent
                                ? scheme.primary
                                : scheme.secondaryContainer,
                            foregroundColor: isCurrent
                                ? scheme.onPrimary
                                : scheme.onSecondaryContainer,
                            child: Text(
                              '${index + 1}',
                              style: const TextStyle(fontSize: 12),
                            ),
                          ),
                          title: Text(
                            ch.title,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: TextStyle(
                              fontWeight: isCurrent
                                  ? FontWeight.w800
                                  : FontWeight.w600,
                            ),
                          ),
                          subtitle: Text(progText),
                          trailing: const Icon(Icons.auto_stories_rounded),
                          onTap: () {
                            Navigator.of(context).pop();
                            if (widget.onOpenChapter != null) {
                              widget.onOpenChapter!(ch);
                            } else {
                              widget.controller.openNovelBubble(
                                PtiloArtworkItem(
                                  id: ch.novelId,
                                  title: ch.title,
                                  translatedTitle: ch.title,
                                  artistId: 'artist:0',
                                  artistName: ch.authorName.isEmpty
                                      ? widget.authorName
                                      : ch.authorName,
                                  translatedArtistName: ch.authorName.isEmpty
                                      ? widget.authorName
                                      : ch.authorName,
                                  artistStatus: const ArtistStatusSnapshot(
                                    state: ArtistRelationshipState.neutral,
                                  ),
                                  mediaType: PtiloMediaLens.novel,
                                  tags: const [],
                                  width: 600,
                                  height: 800,
                                  pageCount: 1,
                                  bookmarkCount: 0,
                                  topColor: scheme.primaryContainer,
                                  bottomColor: scheme.secondaryContainer,
                                ),
                              );
                            }
                          },
                        );
                      },
                    ),
            ),
          ],
        ),
      ),
    );
  }
}
