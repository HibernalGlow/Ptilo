import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/reader/ptilo_novel_download_studio.dart';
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
    this.coverUrl = '',
    this.seriesOrderHint,
    this.createDate = '',
  });

  final String novelId;
  final String title;
  final String authorName;
  final String text;
  final int textLength;
  final String? seriesTitle;
  final String coverUrl;
  final int? seriesOrderHint;
  final String createDate;
}

String _normalizeSeriesNovelId(String raw) {
  final trimmed = raw.trim();
  return trimmed.startsWith('novel:') ? trimmed.substring(6) : trimmed;
}

/// 1:1 对齐 CMP `PtiloNovelSeriesWorkspaceHost.kt` 的 Material 3 Expressive 小说系列工作空间：
/// - MD3E Bento 头部卡片（封面、可点击作者胶囊、章数/字数/完结状态/预计阅读时长统计）；
/// - 自动调用 Rust `novel.series`（5 分钟 TTL + singleflight 缓存）补全完整系列目录，
///   并将已加载目录直接透传给下载合并工作室，避免二次全量拉取；
/// - 快捷动作条（从第 1 章开读、最新章、正序/倒序切换）+ `ConnectedButtonGroup` 工具条（批量合并、下载系列、刷新目录、导入 TXT）。
Future<void> showPtiloNovelSeriesWorkspaceSheet(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required String seriesTitle,
  String? seriesId,
  String? artistId,
  String authorName = '',
  String coverUrl = '',
  List<PtiloNovelSeriesChapter> initialChapters = const [],
  String? currentNovelId,
  ValueChanged<PtiloNovelSeriesChapter>? onOpenChapter,
  VoidCallback? onOpenArtist,
}) {
  return VenireAdaptiveSheet.show<void>(
    context: context,
    detents: const [0.74, 0.94],
    builder: (_, _) => PtiloNovelSeriesWorkspaceHost(
      controller: controller,
      seriesTitle: seriesTitle,
      seriesId: seriesId,
      artistId: artistId,
      authorName: authorName,
      coverUrl: coverUrl,
      initialChapters: initialChapters,
      currentNovelId: currentNovelId,
      onOpenChapter: onOpenChapter,
      onOpenArtist: onOpenArtist,
    ),
  );
}

class PtiloNovelSeriesWorkspaceHost extends StatefulWidget {
  const PtiloNovelSeriesWorkspaceHost({
    super.key,
    required this.controller,
    required this.seriesTitle,
    this.seriesId,
    this.artistId,
    this.authorName = '',
    this.coverUrl = '',
    this.initialChapters = const [],
    this.currentNovelId,
    this.onOpenChapter,
    this.onOpenArtist,
  });

  final PtiloWorkspaceController controller;
  final String seriesTitle;
  final String? seriesId;
  final String? artistId;
  final String authorName;
  final String coverUrl;
  final List<PtiloNovelSeriesChapter> initialChapters;
  final String? currentNovelId;
  final ValueChanged<PtiloNovelSeriesChapter>? onOpenChapter;
  final VoidCallback? onOpenArtist;

  @override
  State<PtiloNovelSeriesWorkspaceHost> createState() =>
      _PtiloNovelSeriesWorkspaceHostState();
}

class _PtiloNovelSeriesWorkspaceHostState
    extends State<PtiloNovelSeriesWorkspaceHost> {
  final Map<String, ({int position, int total})> _progressByNovelId = {};
  late List<PtiloNovelSeriesChapter> _chapters;
  List<PtiloNovelSeriesChapter> _remoteChapters = const [];
  bool _isLoadingNovels = false;
  bool _isLoadingRemoteSeries = false;
  bool _remoteSeriesLoaded = false;
  String? _remoteSeriesError;
  String? _remoteSeriesTitle;
  String? _remoteAuthorName;
  String? _remoteCoverUrl;
  int? _remoteContentCount;
  int? _remoteTotalChars;
  bool? _remoteIsConcluded;
  bool _reversedOrder = false;

  int? get _remoteSeriesId {
    final id = int.tryParse(widget.seriesId ?? '');
    return id != null && id > 0 ? id : null;
  }

  String get _effectiveSeriesTitle {
    if ((_remoteSeriesTitle ?? '').trim().isNotEmpty) {
      return _remoteSeriesTitle!.trim();
    }
    return widget.seriesTitle;
  }

  String get _effectiveAuthorName {
    if (widget.authorName.trim().isNotEmpty) return widget.authorName.trim();
    return (_remoteAuthorName ?? '').trim();
  }

  Future<void> _openDownloadStudio({required bool merge}) =>
      showPtiloNovelMergeStudioSheet(
        context,
        client: widget.controller.client,
        seriesId: _remoteSeriesId,
        preloadedSeries: _remoteSeriesLoaded && _chapters.isNotEmpty,
        startWithMerge: merge,
        onDownloadsChanged: widget.controller.refreshDownloadTasks,
        items: [
          for (final chapter in _chapters)
            PtiloNovelMergeItem(
              id: chapter.novelId,
              title: chapter.title,
              authorName: chapter.authorName.isEmpty
                  ? _effectiveAuthorName
                  : chapter.authorName,
              content: chapter.text,
              seriesId: _remoteSeriesId,
              seriesTitle: chapter.seriesTitle ?? _effectiveSeriesTitle,
              seriesOrderHint: chapter.seriesOrderHint,
              textLength: chapter.textLength,
              createDate: chapter.createDate,
            ),
        ],
      );

  bool _readIsLoadingNovels() {
    final aid = widget.artistId?.trim() ?? '';
    return aid.isNotEmpty &&
        widget.controller.isArtistLoading(aid, PtiloArtistContent.novels);
  }

  @override
  void initState() {
    super.initState();
    _chapters = _collectChapters();
    _isLoadingNovels = _readIsLoadingNovels();
    widget.controller.addListener(_onControllerChanged);
    _loadChapterProgress();
    if (_remoteSeriesId != null) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (!mounted) return;
        _loadRemoteSeries();
      });
    } else {
      final aid = widget.artistId?.trim() ?? '';
      if (aid.isNotEmpty &&
          !widget.controller.artistNovelsCache.containsKey(aid)) {
        WidgetsBinding.instance.addPostFrameCallback((_) {
          if (!mounted) return;
          widget.controller.loadArtistContent(aid, PtiloArtistContent.novels);
        });
      }
    }
  }

  Future<void> _loadRemoteSeries({bool forceRefresh = false}) async {
    final sid = _remoteSeriesId;
    if (sid == null) return;
    setState(() {
      _isLoadingRemoteSeries = true;
      _remoteSeriesError = null;
    });
    try {
      final data = await widget.controller.client.loadNovelSeriesDetail(
        sid,
        forceRefresh: forceRefresh,
      );
      if (!mounted) return;
      final rawItems = (data['items'] as List<Object?>? ?? const [])
          .whereType<Map<String, Object?>>()
          .toList(growable: false);
      final title = (data['seriesTitle'] as String?)?.trim();
      final author = (data['authorName'] as String?)?.trim();
      final cover = (data['coverUrl'] as String?)?.trim();
      final parsed = <PtiloNovelSeriesChapter>[
        for (var i = 0; i < rawItems.length; i++)
          PtiloNovelSeriesChapter(
            novelId: '${rawItems[i]['id']}',
            title: (rawItems[i]['title'] as String?)?.trim() ?? '',
            authorName:
                (rawItems[i]['authorName'] as String?)?.trim() ??
                author ??
                widget.authorName,
            textLength: (rawItems[i]['textLength'] as num?)?.toInt() ?? 0,
            seriesTitle:
                (rawItems[i]['seriesTitle'] as String?)?.trim() ??
                title ??
                widget.seriesTitle,
            coverUrl: (rawItems[i]['previewUrl'] as String?)?.trim() ?? '',
            seriesOrderHint:
                (rawItems[i]['seriesOrderHint'] as num?)?.toInt() ?? (i + 1),
            createDate: (rawItems[i]['createDate'] as String?)?.trim() ?? '',
          ),
      ];
      setState(() {
        _remoteChapters = parsed;
        if (title != null && title.isNotEmpty) _remoteSeriesTitle = title;
        if (author != null && author.isNotEmpty) _remoteAuthorName = author;
        if (cover != null && cover.isNotEmpty) _remoteCoverUrl = cover;
        _remoteContentCount = (data['contentCount'] as num?)?.toInt();
        _remoteTotalChars = (data['totalCharacterCount'] as num?)?.toInt();
        _remoteIsConcluded = data['isConcluded'] as bool?;
        _remoteSeriesLoaded = parsed.isNotEmpty;
        _isLoadingRemoteSeries = false;
        _chapters = _collectChapters();
      });
      _loadChapterProgress();
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _isLoadingRemoteSeries = false;
        _remoteSeriesError = '$e';
      });
      final aid = widget.artistId?.trim() ?? '';
      if (aid.isNotEmpty &&
          !widget.controller.artistNovelsCache.containsKey(aid)) {
        widget.controller.loadArtistContent(aid, PtiloArtistContent.novels);
      }
    }
  }

  @override
  void dispose() {
    widget.controller.removeListener(_onControllerChanged);
    super.dispose();
  }

  void _onControllerChanged() {
    if (!mounted) return;
    final next = _collectChapters();
    final loading = _readIsLoadingNovels();
    final chaptersChanged =
        next.length != _chapters.length || !_sameChapterIds(next, _chapters);
    if (chaptersChanged || loading != _isLoadingNovels) {
      setState(() {
        _chapters = next;
        _isLoadingNovels = loading;
      });
      if (chaptersChanged) _loadChapterProgress();
    }
  }

  bool _sameChapterIds(
    List<PtiloNovelSeriesChapter> a,
    List<PtiloNovelSeriesChapter> b,
  ) {
    if (a.length != b.length) return false;
    for (var i = 0; i < a.length; i++) {
      if (a[i].novelId != b[i].novelId ||
          a[i].textLength != b[i].textLength) {
        return false;
      }
    }
    return true;
  }

  List<PtiloNovelSeriesChapter> _collectChapters() {
    final byId = <String, PtiloNovelSeriesChapter>{};

    void put(PtiloNovelSeriesChapter ch) {
      final key = _normalizeSeriesNovelId(ch.novelId);
      final existing = byId[key];
      if (existing == null ||
          (ch.text.isNotEmpty && existing.text.isEmpty) ||
          (ch.textLength > existing.textLength) ||
          (ch.coverUrl.isNotEmpty && existing.coverUrl.isEmpty) ||
          (ch.seriesOrderHint != null && existing.seriesOrderHint == null)) {
        byId[key] = PtiloNovelSeriesChapter(
          novelId: existing?.novelId ?? ch.novelId,
          title: ch.title.isNotEmpty ? ch.title : (existing?.title ?? ''),
          authorName: ch.authorName.isNotEmpty
              ? ch.authorName
              : (existing?.authorName ?? _effectiveAuthorName),
          text: ch.text.isNotEmpty ? ch.text : (existing?.text ?? ''),
          textLength: ch.textLength > (existing?.textLength ?? 0)
              ? ch.textLength
              : (existing?.textLength ?? 0),
          seriesTitle:
              ch.seriesTitle ?? existing?.seriesTitle ?? _effectiveSeriesTitle,
          coverUrl: ch.coverUrl.isNotEmpty
              ? ch.coverUrl
              : (existing?.coverUrl ?? ''),
          seriesOrderHint: ch.seriesOrderHint ?? existing?.seriesOrderHint,
          createDate: ch.createDate.isNotEmpty
              ? ch.createDate
              : (existing?.createDate ?? ''),
        );
      }
    }

    for (final ch in _remoteChapters) {
      put(ch);
    }
    for (final ch in widget.initialChapters) {
      put(ch);
    }

    final normalizedSeriesTitle = _effectiveSeriesTitle.trim();

    for (final entry in widget.controller.novelReadCache.entries) {
      final read = entry.value;
      final sameSeries =
          (widget.seriesId != null &&
              read.seriesId?.toString() == widget.seriesId) ||
          (normalizedSeriesTitle.isNotEmpty &&
              (read.seriesTitle ?? '').trim() == normalizedSeriesTitle);
      if (sameSeries) {
        final nid = read.id.toString();
        put(
          PtiloNovelSeriesChapter(
            novelId: nid,
            title: read.title,
            authorName: read.authorName,
            text: read.text,
            textLength: read.text.length,
            seriesTitle: read.seriesTitle ?? _effectiveSeriesTitle,
          ),
        );
      }
    }

    final aid = widget.artistId?.trim() ?? '';
    final artistNovels = aid.isNotEmpty
        ? widget.controller.artistNovelsCache[aid] ?? const <PtiloArtworkItem>[]
        : const <PtiloArtworkItem>[];
    for (final art in artistNovels) {
      final artSeries = (art.seriesTitle ?? '').trim();
      final matches =
          (widget.seriesId != null &&
              art.seriesId?.toString() == widget.seriesId) ||
          (normalizedSeriesTitle.isNotEmpty &&
              (artSeries == normalizedSeriesTitle ||
                  art.title.contains(normalizedSeriesTitle)));
      if (matches) {
        put(
          PtiloNovelSeriesChapter(
            novelId: art.id,
            title: art.title,
            authorName: art.artistName,
            seriesTitle: artSeries.isNotEmpty
                ? artSeries
                : _effectiveSeriesTitle,
            coverUrl: art.previewUrl,
          ),
        );
      }
    }

    for (final art in widget.controller.knownArtworksPool) {
      if (art.mediaType != PtiloMediaLens.novel) continue;
      final artSeries = (art.seriesTitle ?? '').trim();
      final sameSeries =
          (widget.seriesId != null &&
              art.seriesId?.toString() == widget.seriesId) ||
          (normalizedSeriesTitle.isNotEmpty &&
              (artSeries == normalizedSeriesTitle ||
                  (_effectiveAuthorName.isNotEmpty &&
                      art.artistName == _effectiveAuthorName &&
                      art.title.contains(normalizedSeriesTitle))));
      if (sameSeries) {
        put(
          PtiloNovelSeriesChapter(
            novelId: art.id,
            title: art.title,
            authorName: art.artistName,
            seriesTitle: artSeries.isNotEmpty
                ? artSeries
                : _effectiveSeriesTitle,
            coverUrl: art.previewUrl,
          ),
        );
      }
    }

    final result = byId.values.toList();
    if (result.any((ch) => ch.seriesOrderHint != null)) {
      result.sort((a, b) {
        final ao = a.seriesOrderHint ?? 1 << 30;
        final bo = b.seriesOrderHint ?? 1 << 30;
        return ao.compareTo(bo);
      });
    }
    return List.unmodifiable(result);
  }

  Future<void> _loadChapterProgress() async {
    final c = widget.controller;
    if (!c.isLiveBackend) return;
    final aid = c.activeAccountId;
    for (final ch in _chapters) {
      final key = _normalizeSeriesNovelId(ch.novelId);
      if (_progressByNovelId.containsKey(key)) continue;
      try {
        final data = await c.client.getReaderProgress(
          accountId: aid,
          workKey: 'novel:$key',
        );
        if (data != null && mounted) {
          final pos = (data['position'] as num?)?.toInt() ?? 0;
          final total = (data['total'] as num?)?.toInt() ?? 0;
          setState(() {
            _progressByNovelId[key] = (position: pos, total: total);
          });
        }
      } catch (_) {}
    }
  }

  void _openChapter(PtiloNovelSeriesChapter ch) {
    final scheme = Theme.of(context).colorScheme;
    Navigator.of(context).pop();
    if (widget.onOpenChapter != null) {
      widget.onOpenChapter!(ch);
      return;
    }
    widget.controller.openNovelBubble(
      PtiloArtworkItem(
        id: ch.novelId,
        title: ch.title,
        translatedTitle: ch.title,
        artistId: widget.artistId ?? 'artist:0',
        artistName: ch.authorName.isEmpty
            ? _effectiveAuthorName
            : ch.authorName,
        translatedArtistName: ch.authorName.isEmpty
            ? _effectiveAuthorName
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
        seriesId: _remoteSeriesId,
        seriesTitle: ch.seriesTitle ?? _effectiveSeriesTitle,
        previewUrl: ch.coverUrl,
      ),
    );
  }

  Future<void> _importLocalTxtDialog() async {
    final pathCtrl = TextEditingController();
    final path = await showVenireDialog<String>(
      context: context,
      icon: Icons.file_open_outlined,
      title: '导入本地小说 TXT 到阅读器',
      builder: (_) => TextField(
        controller: pathCtrl,
        decoration: const InputDecoration(
          labelText: '本地 TXT 文件路径',
          hintText: '/path/to/novel.txt',
        ),
      ),
      actionsBuilder: (ctx) => [
        TextButton(
          onPressed: () => Navigator.of(ctx).pop(),
          child: const Text('取消'),
        ),
        FilledButton(
          onPressed: () => Navigator.of(ctx).pop(pathCtrl.text.trim()),
          child: const Text('导入并阅读'),
        ),
      ],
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
        seriesTitle: _effectiveSeriesTitle,
      );
      setState(() => _chapters = [..._chapters, chapter]);
      _openChapter(chapter);
    } catch (e) {
      if (!mounted) return;
      VenireToast.show(context, '导入 TXT 失败：$e', tone: VenireTone.error);
    }
  }

  ShapeBorder _segmentShape(int index, int count) {
    if (count <= 1) return VenireShapeTokens.singleListItemShape;
    if (index == 0) return VenireShapeTokens.topListItemShape;
    if (index == count - 1) return VenireShapeTokens.bottomListItemShape;
    return VenireShapeTokens.middleListItemShape;
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final aid = widget.artistId?.trim() ?? '';
    final isLoading = _isLoadingRemoteSeries || _isLoadingNovels;
    final orderedChapters =
        _reversedOrder ? _chapters.reversed.toList(growable: false) : _chapters;
    final firstChapter = _chapters.isNotEmpty ? _chapters.first : null;
    final latestChapter = _chapters.length >= 2 ? _chapters.last : null;
    final chapterChars = _chapters.fold<int>(
      0,
      (sum, ch) => sum + ch.textLength,
    );
    final totalChars = (_remoteTotalChars ?? 0) > chapterChars
        ? _remoteTotalChars!
        : chapterChars;
    final displayCount = (_remoteContentCount ?? 0) > _chapters.length
        ? _remoteContentCount!
        : _chapters.length;
    final estMinutes = totalChars > 0 ? ((totalChars + 499) ~/ 500) : 0;
    final resolvedCover = widget.coverUrl.isNotEmpty
        ? widget.coverUrl
        : (_remoteCoverUrl ?? '').isNotEmpty
            ? _remoteCoverUrl!
            : _chapters
                  .map((c) => c.coverUrl)
                  .firstWhere((u) => u.isNotEmpty, orElse: () => '');
    final currentNormId = widget.currentNovelId != null
        ? _normalizeSeriesNovelId(widget.currentNovelId!)
        : null;

    final canOpenArtist = widget.onOpenArtist != null || aid.isNotEmpty;

    return SafeArea(
      child: Padding(
        key: const ValueKey('ptilo_novel_series_workspace_host'),
        padding: const EdgeInsets.fromLTRB(18, 6, 18, 18),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            // MD3E Bento Hero 卡片
            Material(
              color: scheme.surfaceContainerLow,
              shape: VenireShapeTokens.cardShape,
              clipBehavior: Clip.antiAlias,
              child: Padding(
                padding: const EdgeInsets.all(14),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Row(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        VenireShapedBox(
                          surface: VenireShapeSurface.avatar,
                          salt: 1,
                          width: 42,
                          height: 42,
                          color: scheme.tertiaryContainer,
                          child: GlyphIcon(
                            AppGlyphs.book,
                            fill: 1.0,
                            size: 20,
                            color: scheme.onTertiaryContainer,
                          ),
                        ),
                        const SizedBox(width: 12),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                _effectiveSeriesTitle.isNotEmpty
                                    ? _effectiveSeriesTitle
                                    : '小说系列工作空间',
                                maxLines: 2,
                                overflow: TextOverflow.ellipsis,
                                style: textTheme.titleMedium?.copyWith(
                                  fontWeight: FontWeight.w800,
                                ),
                              ),
                              if (_effectiveAuthorName.isNotEmpty) ...[
                                const SizedBox(height: 6),
                                Material(
                                  color: scheme.surfaceContainerHigh,
                                  shape: VenireShapeTokens.pill(),
                                  clipBehavior: Clip.antiAlias,
                                  child: InkWell(
                                    key: const ValueKey(
                                      'novel_series_open_artist_btn',
                                    ),
                                    onTap: canOpenArtist
                                        ? () {
                                            Navigator.of(context).pop();
                                            if (widget.onOpenArtist != null) {
                                              widget.onOpenArtist!();
                                            } else if (aid.isNotEmpty) {
                                              widget.controller
                                                  .openArtistBubble(
                                                    aid,
                                                    _effectiveAuthorName,
                                                  );
                                            }
                                          }
                                        : null,
                                    child: Padding(
                                      padding: const EdgeInsets.fromLTRB(
                                        8,
                                        4,
                                        6,
                                        4,
                                      ),
                                      child: Row(
                                        mainAxisSize: MainAxisSize.min,
                                        children: [
                                          GlyphIcon(
                                            AppGlyphs.account,
                                            fill: 1.0,
                                            size: 14,
                                            color: scheme.primary,
                                          ),
                                          const SizedBox(width: 4),
                                          Flexible(
                                            child: Text(
                                              _effectiveAuthorName,
                                              maxLines: 1,
                                              overflow: TextOverflow.ellipsis,
                                              style: textTheme.labelMedium
                                                  ?.copyWith(
                                                    color: scheme.primary,
                                                    fontWeight: FontWeight.w700,
                                                  ),
                                            ),
                                          ),
                                          if (canOpenArtist) ...[
                                            const SizedBox(width: 2),
                                            GlyphIcon(
                                              AppGlyphs.chevronForward,
                                              size: 14,
                                              color: scheme.onSurfaceVariant,
                                            ),
                                          ],
                                        ],
                                      ),
                                    ),
                                  ),
                                ),
                              ],
                              const SizedBox(height: 8),
                              Wrap(
                                spacing: 6,
                                runSpacing: 6,
                                children: [
                                  DetailMiniPill(
                                    label: '共 $displayCount 章',
                                    highlighted: true,
                                  ),
                                  if (_remoteIsConcluded != null)
                                    DetailMiniPill(
                                      label: _remoteIsConcluded! ? '已完结' : '连载中',
                                    ),
                                  if (totalChars > 0)
                                    DetailMiniPill(label: '$totalChars 字'),
                                  if (estMinutes > 0)
                                    DetailMiniPill(label: '约 $estMinutes 分钟'),
                                  if (widget.seriesId != null &&
                                      widget.seriesId!.isNotEmpty)
                                    DetailMiniPill(
                                      label: 'Series #${widget.seriesId}',
                                    ),
                                ],
                              ),
                            ],
                          ),
                        ),
                        if (resolvedCover.isNotEmpty) ...[
                          const SizedBox(width: 10),
                          SizedBox(
                            width: 62,
                            height: 84,
                            child: Material(
                              color: scheme.surfaceContainerHighest,
                              shape: VenireShapeTokens.all(14),
                              clipBehavior: Clip.antiAlias,
                              child: PtiloAsyncImage(
                                url: resolvedCover,
                                client: widget.controller.client,
                                fit: BoxFit.cover,
                                isThumbnail: true,
                                decodeLogicalWidth: 80,
                                fallbackIcon: Icons.menu_book_rounded,
                              ),
                            ),
                          ),
                        ],
                      ],
                    ),
                    if (firstChapter != null) ...[
                      const SizedBox(height: 12),
                      Row(
                        children: [
                          Expanded(
                            child: FilledButton.icon(
                              key: const ValueKey('novel_series_read_first_btn'),
                              onPressed: () => _openChapter(firstChapter),
                              style: FilledButton.styleFrom(
                                shape: VenireShapeTokens.pill(),
                                minimumSize: const Size(0, 40),
                              ),
                              icon: const GlyphIcon(
                                AppGlyphs.openBook,
                                fill: 1.0,
                                size: 17,
                              ),
                              label: const Text('从第 1 章开读'),
                            ),
                          ),
                          if (latestChapter != null) ...[
                            const SizedBox(width: 8),
                            FilledButton.tonal(
                              key: const ValueKey(
                                'novel_series_read_latest_btn',
                              ),
                              onPressed: () => _openChapter(latestChapter),
                              style: FilledButton.styleFrom(
                                shape: VenireShapeTokens.pill(),
                                minimumSize: const Size(0, 40),
                              ),
                              child: const Text('最新章'),
                            ),
                          ],
                          const SizedBox(width: 8),
                          FilledButton.tonalIcon(
                            key: const ValueKey(
                              'novel_series_toggle_order_btn',
                            ),
                            onPressed: () => setState(
                              () => _reversedOrder = !_reversedOrder,
                            ),
                            style: FilledButton.styleFrom(
                              shape: VenireShapeTokens.pill(),
                              minimumSize: const Size(0, 40),
                              backgroundColor: _reversedOrder
                                  ? scheme.secondaryContainer
                                  : scheme.surfaceContainerHigh,
                            ),
                            icon: VenireAutoGlyphIcon.fromIconData(
                              _reversedOrder
                                  ? Icons.arrow_upward_rounded
                                  : Icons.arrow_downward_rounded,
                              size: 16,
                            ),
                            label: Text(_reversedOrder ? '倒序' : '正序'),
                          ),
                        ],
                      ),
                    ],
                  ],
                ),
              ),
            ),
            const SizedBox(height: 10),
            // 工具条：ConnectedButtonGroup（合并工坊 / 下载系列 / 刷新目录 / 导入 TXT）
            SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: ConnectedButtonGroup(
                size: ConnectedButtonSize.s,
                items: [
                  ConnectedButtonItem(
                    key: const ValueKey('novel_series_merge_btn'),
                    icon: const GlyphIcon(AppGlyphs.split),
                    label: Text(context.t.ptilo.batch_novel_merge_studio),
                    enabled: _remoteSeriesId != null || _chapters.isNotEmpty,
                    onPressed: () => _openDownloadStudio(merge: true),
                  ),
                  if (_remoteSeriesId != null)
                    ConnectedButtonItem(
                      key: const ValueKey('novel_series_download_btn'),
                      icon: const GlyphIcon(AppGlyphs.download),
                      label: Text(context.t.novelDownloadStudio.downloadSeries),
                      onPressed: () => _openDownloadStudio(merge: false),
                    ),
                  if (_remoteSeriesId != null)
                    ConnectedButtonItem(
                      key: const ValueKey('novel_series_refresh_btn'),
                      icon: const GlyphIcon(AppGlyphs.refresh),
                      label: const Text('刷新目录'),
                      enabled: !_isLoadingRemoteSeries,
                      onPressed: () => _loadRemoteSeries(forceRefresh: true),
                    ),
                  ConnectedButtonItem(
                    key: const ValueKey('novel_series_import_txt_btn'),
                    icon: const GlyphIcon(AppGlyphs.folder),
                    label: const Text('导入本地 TXT'),
                    onPressed: _importLocalTxtDialog,
                  ),
                ],
              ),
            ),
            if (isLoading) ...[
              const SizedBox(height: 8),
              const M3EProgressIndicator.linear(),
            ],
            if (_remoteSeriesError != null && !_isLoadingRemoteSeries) ...[
              const SizedBox(height: 8),
              Material(
                color: scheme.errorContainer,
                shape: VenireShapeTokens.all(12),
                child: Padding(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 12,
                    vertical: 8,
                  ),
                  child: Row(
                    children: [
                      Expanded(
                        child: Text(
                          '远程目录拉取失败，当前展示本地缓存：$_remoteSeriesError',
                          maxLines: 2,
                          overflow: TextOverflow.ellipsis,
                          style: textTheme.labelSmall?.copyWith(
                            color: scheme.onErrorContainer,
                          ),
                        ),
                      ),
                      TextButton(
                        onPressed: () => _loadRemoteSeries(forceRefresh: true),
                        child: const Text('重试'),
                      ),
                    ],
                  ),
                ),
              ),
            ],
            const SizedBox(height: 10),
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 4),
              child: Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  Text(
                    '章节目录 (${orderedChapters.length})',
                    style: textTheme.titleSmall?.copyWith(
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  Text(
                    _isLoadingRemoteSeries ? '正在同步完整目录…' : '点击直达阅读器',
                    style: textTheme.labelSmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 8),
            Flexible(
              child: orderedChapters.isEmpty
                  ? Center(
                      child: Padding(
                        padding: const EdgeInsets.all(24),
                        child: Text(
                          isLoading
                              ? '正在拉取完整系列章节…'
                              : '暂无章节记录，打开系列任一章节后将自动收录至此工作空间。',
                          style: TextStyle(color: scheme.onSurfaceVariant),
                        ),
                      ),
                    )
                  : ListView.separated(
                      shrinkWrap: true,
                      itemCount: orderedChapters.length,
                      separatorBuilder: (_, _) => const SizedBox(height: 2),
                      itemBuilder: (context, index) {
                        final ch = orderedChapters[index];
                        final normId = _normalizeSeriesNovelId(ch.novelId);
                        final isCurrent =
                            currentNormId != null && normId == currentNormId;
                        final chapterOrder = _reversedOrder
                            ? orderedChapters.length - index
                            : index + 1;
                        final prog = _progressByNovelId[normId];
                        final progText = prog != null && prog.total > 0
                            ? '已读 ${prog.position + 1}/${prog.total} 页'
                            : (ch.textLength > 0
                                  ? '${ch.textLength} 字 · 约 ${((ch.textLength + 499) ~/ 500)} 分钟'
                                  : '点击阅读');
                        return Material(
                          color: isCurrent
                              ? scheme.primaryContainer.withValues(alpha: 0.62)
                              : scheme.surfaceContainerHigh,
                          shape: _segmentShape(index, orderedChapters.length),
                          clipBehavior: Clip.antiAlias,
                          child: InkWell(
                            key: ValueKey('novel_series_chapter_${ch.novelId}'),
                            onTap: () => _openChapter(ch),
                            child: Padding(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 12,
                                vertical: 10,
                              ),
                              child: Row(
                                children: [
                                  VenireShapedBox(
                                    surface: VenireShapeSurface.badge,
                                    salt: chapterOrder,
                                    width: 34,
                                    height: 34,
                                    color: isCurrent
                                        ? scheme.primary
                                        : scheme.secondaryContainer,
                                    child: Text(
                                      chapterOrder.toString().padLeft(2, '0'),
                                      style: textTheme.labelMedium?.copyWith(
                                        color: isCurrent
                                            ? scheme.onPrimary
                                            : scheme.onSecondaryContainer,
                                        fontWeight: FontWeight.w800,
                                      ),
                                    ),
                                  ),
                                  const SizedBox(width: 12),
                                  Expanded(
                                    child: Column(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.start,
                                      children: [
                                        Text(
                                          ch.title,
                                          maxLines: 1,
                                          overflow: TextOverflow.ellipsis,
                                          style: textTheme.titleSmall?.copyWith(
                                            fontWeight: isCurrent
                                                ? FontWeight.w800
                                                : FontWeight.w600,
                                          ),
                                        ),
                                        const SizedBox(height: 2),
                                        Text(
                                          progText,
                                          style: textTheme.labelSmall?.copyWith(
                                            color: scheme.onSurfaceVariant,
                                          ),
                                        ),
                                      ],
                                    ),
                                  ),
                                  const SizedBox(width: 8),
                                  Material(
                                    color: isCurrent
                                        ? scheme.primary
                                        : scheme.secondaryContainer,
                                    shape: VenireShapeTokens.pill(),
                                    child: Padding(
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 10,
                                        vertical: 5,
                                      ),
                                      child: Text(
                                        isCurrent ? '当前' : '阅读',
                                        style: textTheme.labelSmall?.copyWith(
                                          color: isCurrent
                                              ? scheme.onPrimary
                                              : scheme.onSecondaryContainer,
                                          fontWeight: FontWeight.w700,
                                        ),
                                      ),
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ),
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
