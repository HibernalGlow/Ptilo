import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_collection.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 对齐 CMP `PtiloSeriesDialog.kt` 与 `PtiloArtistSeriesTabs.kt` 的 Material 3 Expressive 漫画/插画系列工作空间：
/// - MD3E Bento 头部卡片（封面、可点击作者胶囊、话数/总页数统计）；
/// - 自动调用 Rust `illust.series`（5 分钟 TTL + singleflight 缓存）补全完整漫画系列目录；
/// - 快捷动作条（从第 1 话开看、最新话、正序/倒序切换）+ `ConnectedButtonGroup`（整套移交 Rossi 连读、批量下载系列、刷新目录）。
Future<void> showPtiloMangaSeriesWorkspaceSheet(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required String seriesTitle,
  String? seriesId,
  String? artistId,
  String authorName = '',
  String coverUrl = '',
  List<PtiloArtworkItem> initialWorks = const [],
  String? currentArtworkId,
  ValueChanged<PtiloArtworkItem>? onOpenArtwork,
  void Function(PtiloArtworkItem art, {int page})? onOpenReader,
  ValueChanged<PtiloReaderWorks>? onHandoffWorks,
  VoidCallback? onOpenArtist,
}) {
  return VenireAdaptiveSheet.show<void>(
    context: context,
    detents: const [0.74, 0.94],
    builder: (_, _) => PtiloMangaSeriesWorkspaceHost(
      controller: controller,
      seriesTitle: seriesTitle,
      seriesId: seriesId,
      artistId: artistId,
      authorName: authorName,
      coverUrl: coverUrl,
      initialWorks: initialWorks,
      currentArtworkId: currentArtworkId,
      onOpenArtwork: onOpenArtwork,
      onOpenReader: onOpenReader,
      onHandoffWorks: onHandoffWorks,
      onOpenArtist: onOpenArtist,
    ),
  );
}

class PtiloMangaSeriesWorkspaceHost extends StatefulWidget {
  const PtiloMangaSeriesWorkspaceHost({
    super.key,
    required this.controller,
    required this.seriesTitle,
    this.seriesId,
    this.artistId,
    this.authorName = '',
    this.coverUrl = '',
    this.initialWorks = const [],
    this.currentArtworkId,
    this.onOpenArtwork,
    this.onOpenReader,
    this.onHandoffWorks,
    this.onOpenArtist,
  });

  final PtiloWorkspaceController controller;
  final String seriesTitle;
  final String? seriesId;
  final String? artistId;
  final String authorName;
  final String coverUrl;
  final List<PtiloArtworkItem> initialWorks;
  final String? currentArtworkId;
  final ValueChanged<PtiloArtworkItem>? onOpenArtwork;
  final void Function(PtiloArtworkItem art, {int page})? onOpenReader;
  final ValueChanged<PtiloReaderWorks>? onHandoffWorks;
  final VoidCallback? onOpenArtist;

  @override
  State<PtiloMangaSeriesWorkspaceHost> createState() =>
      _PtiloMangaSeriesWorkspaceHostState();
}

class _PtiloMangaSeriesWorkspaceHostState
    extends State<PtiloMangaSeriesWorkspaceHost> {
  late List<PtiloArtworkItem> _works;
  List<PtiloArtworkItem> _remoteWorks = const [];
  bool _isLoadingManga = false;
  bool _isLoadingRemoteSeries = false;
  bool _batchDownloading = false;
  String? _remoteSeriesError;
  String? _remoteSeriesTitle;
  String? _remoteAuthorName;
  String? _remoteCoverUrl;
  int? _remoteContentCount;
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

  bool _readIsLoadingManga() {
    final aid = widget.artistId?.trim() ?? '';
    return aid.isNotEmpty &&
        widget.controller.isArtistLoading(aid, PtiloArtistContent.manga);
  }

  @override
  void initState() {
    super.initState();
    _works = _collectWorks();
    _isLoadingManga = _readIsLoadingManga();
    widget.controller.addListener(_onControllerChanged);
    if (_remoteSeriesId != null) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (!mounted) return;
        _loadRemoteSeries();
      });
    } else {
      final aid = widget.artistId?.trim() ?? '';
      if (aid.isNotEmpty &&
          !widget.controller.artistMangaCache.containsKey(aid)) {
        WidgetsBinding.instance.addPostFrameCallback((_) {
          if (!mounted) return;
          widget.controller.loadArtistContent(aid, PtiloArtistContent.manga);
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
      final data = await widget.controller.client.loadIllustSeries(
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
      final c = widget.controller;
      final parsed = <PtiloArtworkItem>[
        for (final raw in rawItems)
          PtiloArtworkItem.fromSummary(
            PtiloIllustSummary.fromJson(raw),
            artistStatusAccountId: c.activeAccountId,
            followedArtistIds: c.followedArtistIds,
            bookmarkedIds: c.bookmarkedIds,
            mutedTags: c.mutedTags.toSet(),
          ),
      ];
      setState(() {
        _remoteWorks = parsed;
        if (title != null && title.isNotEmpty) _remoteSeriesTitle = title;
        if (author != null && author.isNotEmpty) _remoteAuthorName = author;
        if (cover != null && cover.isNotEmpty) _remoteCoverUrl = cover;
        _remoteContentCount = (data['contentCount'] as num?)?.toInt();
        _isLoadingRemoteSeries = false;
        _works = _collectWorks();
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _isLoadingRemoteSeries = false;
        _remoteSeriesError = '$e';
      });
      final aid = widget.artistId?.trim() ?? '';
      if (aid.isNotEmpty &&
          !widget.controller.artistMangaCache.containsKey(aid)) {
        widget.controller.loadArtistContent(aid, PtiloArtistContent.manga);
      }
    }
  }

  Future<void> _batchDownloadSeries(List<PtiloArtworkItem> works) async {
    if (_batchDownloading || works.isEmpty) return;
    setState(() => _batchDownloading = true);
    try {
      for (final work in works) {
        await widget.controller.enqueueDownload(work, silent: true);
      }
      if (!mounted) return;
      VenireToast.show(
        context,
        '已将《$_effectiveSeriesTitle》共 ${works.length} 话加入下载队列',
        tone: VenireTone.success,
      );
    } catch (e) {
      if (!mounted) return;
      VenireToast.show(
        context,
        '批量加入下载失败：$e',
        tone: VenireTone.error,
      );
    } finally {
      if (mounted) setState(() => _batchDownloading = false);
    }
  }

  @override
  void dispose() {
    widget.controller.removeListener(_onControllerChanged);
    super.dispose();
  }

  void _onControllerChanged() {
    if (!mounted) return;
    final next = _collectWorks();
    final loading = _readIsLoadingManga();
    if (next.length != _works.length ||
        !_sameIds(next, _works) ||
        loading != _isLoadingManga) {
      setState(() {
        _works = next;
        _isLoadingManga = loading;
      });
    }
  }

  bool _sameIds(List<PtiloArtworkItem> a, List<PtiloArtworkItem> b) {
    if (a.length != b.length) return false;
    for (var i = 0; i < a.length; i++) {
      if (a[i].id != b[i].id) return false;
    }
    return true;
  }

  List<PtiloArtworkItem> _collectWorks() {
    final byId = <String, PtiloArtworkItem>{};
    final normalizedTitle = _effectiveSeriesTitle.trim();

    void put(PtiloArtworkItem item) {
      if (item.mediaType == PtiloMediaLens.novel) return;
      byId.putIfAbsent(item.id, () => item);
    }

    for (final item in _remoteWorks) {
      put(item);
    }
    for (final item in widget.initialWorks) {
      put(item);
    }

    bool matchesSeries(PtiloArtworkItem item) {
      if (item.mediaType == PtiloMediaLens.novel) return false;
      if (widget.seriesId != null &&
          widget.seriesId!.isNotEmpty &&
          item.seriesId?.toString() == widget.seriesId) {
        return true;
      }
      final itemSeries = (item.seriesTitle ?? '').trim();
      if (normalizedTitle.isNotEmpty && itemSeries == normalizedTitle) {
        return true;
      }
      final detail = widget.controller.detailCache[item.detailCacheKey];
      final detailSeries = (detail?.summary.seriesTitle ?? '').trim();
      if (normalizedTitle.isNotEmpty && detailSeries == normalizedTitle) {
        return true;
      }
      if (widget.seriesId != null &&
          widget.seriesId!.isNotEmpty &&
          detail?.summary.seriesId?.toString() == widget.seriesId) {
        return true;
      }
      return false;
    }

    final aid = widget.artistId?.trim() ?? '';
    if (aid.isNotEmpty) {
      for (final item
          in widget.controller.artistMangaCache[aid] ??
              const <PtiloArtworkItem>[]) {
        if (matchesSeries(item)) put(item);
      }
      for (final item
          in widget.controller.artistIllustsCache[aid] ??
              const <PtiloArtworkItem>[]) {
        if (matchesSeries(item)) put(item);
      }
    }

    for (final item in widget.controller.knownArtworksPool) {
      if (matchesSeries(item)) put(item);
    }

    return byId.values.toList(growable: false);
  }

  void _openWork(PtiloArtworkItem work, {bool preferReader = false}) {
    Navigator.of(context).pop();
    if (preferReader && widget.onOpenReader != null) {
      widget.onOpenReader!(work, page: 0);
      return;
    }
    if (widget.onOpenArtwork != null) {
      widget.onOpenArtwork!(work);
      return;
    }
    if (widget.onOpenReader != null) {
      widget.onOpenReader!(work, page: 0);
      return;
    }
    widget.controller.pinArtworkToBubble(work);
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
    final isLoading = _isLoadingRemoteSeries || _isLoadingManga;
    final orderedWorks =
        _reversedOrder ? _works.reversed.toList(growable: false) : _works;
    final firstWork = _works.isNotEmpty ? _works.first : null;
    final latestWork = _works.length >= 2 ? _works.last : null;
    final totalPages = _works.fold<int>(0, (sum, w) => sum + w.pageCount);
    final displayCount = (_remoteContentCount ?? 0) > _works.length
        ? _remoteContentCount!
        : _works.length;
    final resolvedCover = widget.coverUrl.isNotEmpty
        ? widget.coverUrl
        : (_remoteCoverUrl ?? '').isNotEmpty
            ? _remoteCoverUrl!
            : _works
                  .map((w) => w.previewUrl)
                  .firstWhere((u) => u.isNotEmpty, orElse: () => '');
    final canOpenArtist = widget.onOpenArtist != null || aid.isNotEmpty;

    return SafeArea(
      child: Padding(
        key: const ValueKey('ptilo_manga_series_workspace_host'),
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
                          salt: 2,
                          width: 42,
                          height: 42,
                          color: scheme.secondaryContainer,
                          child: GlyphIcon(
                            AppGlyphs.openBook,
                            fill: 1.0,
                            size: 20,
                            color: scheme.onSecondaryContainer,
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
                                    : '漫画系列工作空间',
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
                                      'manga_series_open_artist_btn',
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
                                    label: '共 $displayCount 话',
                                    highlighted: true,
                                  ),
                                  if (totalPages > 0)
                                    DetailMiniPill(label: '共 $totalPages 页'),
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
                                fallbackIcon: Icons.auto_stories_rounded,
                              ),
                            ),
                          ),
                        ],
                      ],
                    ),
                    if (firstWork != null) ...[
                      const SizedBox(height: 12),
                      Row(
                        children: [
                          Expanded(
                            child: FilledButton.icon(
                              key: const ValueKey('manga_series_read_first_btn'),
                              onPressed: () =>
                                  _openWork(firstWork, preferReader: true),
                              style: FilledButton.styleFrom(
                                shape: VenireShapeTokens.pill(),
                                minimumSize: const Size(0, 40),
                              ),
                              icon: const GlyphIcon(
                                AppGlyphs.openBook,
                                fill: 1.0,
                                size: 17,
                              ),
                              label: const Text('从第 1 话开看'),
                            ),
                          ),
                          if (latestWork != null) ...[
                            const SizedBox(width: 8),
                            FilledButton.tonal(
                              key: const ValueKey(
                                'manga_series_read_latest_btn',
                              ),
                              onPressed: () =>
                                  _openWork(latestWork, preferReader: true),
                              style: FilledButton.styleFrom(
                                shape: VenireShapeTokens.pill(),
                                minimumSize: const Size(0, 40),
                              ),
                              child: const Text('最新话'),
                            ),
                          ],
                          const SizedBox(width: 8),
                          FilledButton.tonalIcon(
                            key: const ValueKey(
                              'manga_series_toggle_order_btn',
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
            if (_works.isNotEmpty || _remoteSeriesId != null) ...[
              const SizedBox(height: 10),
              SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                child: ConnectedButtonGroup(
                  size: ConnectedButtonSize.s,
                  items: [
                    if (widget.onHandoffWorks != null && _works.isNotEmpty)
                      ConnectedButtonItem(
                        key: const ValueKey('manga_series_handoff_rossi_btn'),
                        icon: const GlyphIcon(AppGlyphs.book, fill: 1.0),
                        label: const Text('整套移交 Rossi 连读'),
                        onPressed: () {
                          Navigator.of(context).pop();
                          widget.onHandoffWorks!(
                            PtiloReaderWorks(
                              title: _effectiveSeriesTitle,
                              items: orderedWorks,
                            ),
                          );
                        },
                      ),
                    if (_works.isNotEmpty)
                      ConnectedButtonItem(
                        key: const ValueKey('manga_series_batch_download_btn'),
                        icon: const GlyphIcon(AppGlyphs.download),
                        label: Text(
                          _batchDownloading ? '正在加入队列…' : '批量下载系列',
                        ),
                        enabled: !_batchDownloading,
                        onPressed: () => _batchDownloadSeries(orderedWorks),
                      ),
                    if (_remoteSeriesId != null)
                      ConnectedButtonItem(
                        key: const ValueKey('manga_series_refresh_btn'),
                        icon: const GlyphIcon(AppGlyphs.refresh),
                        label: const Text('刷新目录'),
                        enabled: !_isLoadingRemoteSeries,
                        onPressed: () => _loadRemoteSeries(forceRefresh: true),
                      ),
                  ],
                ),
              ),
            ],
            if (isLoading) ...[
              const SizedBox(height: 8),
              const M3EProgressIndicator.linear(strokeWidth: 2),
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
                          '远程目录拉取失败：$_remoteSeriesError',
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
                    '系列目录 (${orderedWorks.length})',
                    style: textTheme.titleSmall?.copyWith(
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      _isLoadingRemoteSeries
                          ? '正在同步完整目录…'
                          : '点条目看详情 · 点阅读进 Rossi',
                      textAlign: TextAlign.end,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: textTheme.labelSmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 8),
            Flexible(
              child: orderedWorks.isEmpty
                  ? Center(
                      child: Padding(
                        padding: const EdgeInsets.all(24),
                        child: Text(
                          isLoading
                              ? '正在拉取完整系列漫画…'
                              : '暂无系列作品记录，打开同系列任一作品后将自动收录至此。',
                          style: TextStyle(color: scheme.onSurfaceVariant),
                        ),
                      ),
                    )
                  : ListView.separated(
                      shrinkWrap: true,
                      itemCount: orderedWorks.length,
                      separatorBuilder: (_, _) => const SizedBox(height: 2),
                      itemBuilder: (context, index) {
                        final work = orderedWorks[index];
                        final isCurrent = work.id == widget.currentArtworkId;
                        final order = _reversedOrder
                            ? orderedWorks.length - index
                            : index + 1;
                        return Material(
                          color: isCurrent
                              ? scheme.primaryContainer.withValues(alpha: 0.62)
                              : scheme.surfaceContainerHigh,
                          shape: _segmentShape(index, orderedWorks.length),
                          clipBehavior: Clip.antiAlias,
                          child: InkWell(
                            key: ValueKey('manga_series_item_${work.id}'),
                            onTap: () => _openWork(work),
                            child: Padding(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 12,
                                vertical: 9,
                              ),
                              child: Row(
                                children: [
                                  VenireShapedBox(
                                    surface: VenireShapeSurface.badge,
                                    salt: order,
                                    width: 32,
                                    height: 32,
                                    color: isCurrent
                                        ? scheme.primary
                                        : scheme.secondaryContainer,
                                    child: Text(
                                      order.toString().padLeft(2, '0'),
                                      style: textTheme.labelMedium?.copyWith(
                                        color: isCurrent
                                            ? scheme.onPrimary
                                            : scheme.onSecondaryContainer,
                                        fontWeight: FontWeight.w800,
                                      ),
                                    ),
                                  ),
                                  const SizedBox(width: 10),
                                  SizedBox(
                                    width: 38,
                                    height: 50,
                                    child: Material(
                                      color: scheme.surfaceContainerHighest,
                                      shape: VenireShapeTokens.all(10),
                                      clipBehavior: Clip.antiAlias,
                                      child: PtiloAsyncImage(
                                        url: work.previewUrl,
                                        client: widget.controller.client,
                                        fit: BoxFit.cover,
                                        isThumbnail: true,
                                        decodeLogicalWidth: 64,
                                        fallbackIcon:
                                            Icons.auto_stories_rounded,
                                      ),
                                    ),
                                  ),
                                  const SizedBox(width: 10),
                                  Expanded(
                                    child: Column(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.start,
                                      children: [
                                        Text(
                                          work.title,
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
                                          '${work.pageCount}P · 收藏 ${work.bookmarkCount}',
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
                                    clipBehavior: Clip.antiAlias,
                                    child: InkWell(
                                      key: ValueKey(
                                        'manga_series_read_${work.id}',
                                      ),
                                      onTap: () => _openWork(
                                        work,
                                        preferReader: true,
                                      ),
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
