import 'package:flutter/material.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_collection.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 对齐 CMP `PtiloSeriesDialog.kt` 与 `PtiloArtistSeriesTabs.kt` 的 Material 3 Expressive 漫画/插画系列工作空间：
/// - MD3E Bento 头部卡片（封面、可点击作者胶囊、话数/总页数统计）；
/// - 快捷动作条（从第 1 话开看、最新话、正序/倒序切换、一键移交 Rossi 连读）；
/// - 自动拉取同画师漫画列表补全同系列话目，并使用分段超椭圆列表展示与直达详情/阅读器。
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
  bool _isLoadingManga = false;
  bool _reversedOrder = false;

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
    final aid = widget.artistId?.trim() ?? '';
    if (aid.isNotEmpty &&
        !widget.controller.artistMangaCache.containsKey(aid)) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (!mounted) return;
        widget.controller.loadArtistContent(aid, PtiloArtistContent.manga);
      });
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
    final normalizedTitle = widget.seriesTitle.trim();

    void put(PtiloArtworkItem item) {
      if (item.mediaType == PtiloMediaLens.novel) return;
      byId.putIfAbsent(item.id, () => item);
    }

    for (final item in widget.initialWorks) {
      put(item);
    }

    bool matchesSeries(PtiloArtworkItem item) {
      if (item.mediaType == PtiloMediaLens.novel) return false;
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
    final isLoadingManga = aid.isNotEmpty &&
        widget.controller.isArtistLoading(aid, PtiloArtistContent.manga);
    final orderedWorks =
        _reversedOrder ? _works.reversed.toList(growable: false) : _works;
    final firstWork = _works.isNotEmpty ? _works.first : null;
    final latestWork = _works.length >= 2 ? _works.last : null;
    final totalPages = _works.fold<int>(0, (sum, w) => sum + w.pageCount);
    final resolvedCover = widget.coverUrl.isNotEmpty
        ? widget.coverUrl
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
                          child: GlyphIcon(AppGlyphs.openBook, fill: 1.0, size: 20, color: scheme.onSecondaryContainer),
                        ),
                        const SizedBox(width: 12),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                widget.seriesTitle.isNotEmpty
                                    ? widget.seriesTitle
                                    : '漫画系列工作空间',
                                maxLines: 2,
                                overflow: TextOverflow.ellipsis,
                                style: textTheme.titleMedium?.copyWith(
                                  fontWeight: FontWeight.w800,
                                ),
                              ),
                              if (widget.authorName.isNotEmpty) ...[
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
                                                    widget.authorName,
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
                                          GlyphIcon(AppGlyphs.account, fill: 1.0, size: 14, color: scheme.primary),
                                          const SizedBox(width: 4),
                                          Flexible(
                                            child: Text(
                                              widget.authorName,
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
                                            GlyphIcon(AppGlyphs.chevronForward, size: 14, color: scheme.onSurfaceVariant),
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
                                    label: '共 ${_works.length} 话',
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
                              icon: const GlyphIcon(AppGlyphs.openBook, fill: 1.0, size: 17),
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
                            icon: VenireAutoGlyphIcon.fromIconData(_reversedOrder
                                  ? Icons.arrow_upward_rounded
                                  : Icons.arrow_downward_rounded, size: 16),
                            label: Text(_reversedOrder ? '倒序' : '正序'),
                          ),
                        ],
                      ),
                    ],
                  ],
                ),
              ),
            ),
            if (widget.onHandoffWorks != null && _works.isNotEmpty) ...[
              const SizedBox(height: 10),
              Align(
                alignment: Alignment.centerLeft,
                child: ConnectedButtonGroup(
                  size: ConnectedButtonSize.s,
                  items: [
                    ConnectedButtonItem(
                      key: const ValueKey('manga_series_handoff_rossi_btn'),
                      icon: const GlyphIcon(AppGlyphs.book, fill: 1.0),
                      label: const Text('整套移交 Rossi 连读'),
                      onPressed: () {
                        Navigator.of(context).pop();
                        widget.onHandoffWorks!(
                          PtiloReaderWorks(
                            title: widget.seriesTitle,
                            items: orderedWorks,
                          ),
                        );
                      },
                    ),
                  ],
                ),
              ),
            ],
            if (isLoadingManga) ...[
              const SizedBox(height: 8),
              const M3EProgressIndicator.linear(strokeWidth: 2),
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
                      '点条目看详情 · 点阅读进 Rossi',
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
                          isLoadingManga
                              ? '正在拉取同系列漫画…'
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
