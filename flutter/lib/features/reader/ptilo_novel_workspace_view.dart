import 'dart:io';

import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_novel_external_open.dart';
import 'package:ptilo_flutter/features/reader/ptilo_novel_reader_view.dart';
import 'package:ptilo_flutter/features/reader/ptilo_novel_series_workspace_host.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

typedef PtiloNovelHandoffCallback = Future<void> Function({
  required String novelId,
  required String title,
  required String contentText,
  String? authorName,
  String? seriesId,
  String? seriesTitle,
});

/// 气泡小说工作区视图（ADR-0015）：
/// - 正文就绪后全屏沉浸内嵌 `VenireNovelReaderHost`（Fushi 小说阅读器组件）；
/// - 自动从 Rust `reader_progress.get` 恢复上次阅读页码，并经 `buildPtiloNovelSessionDelegate`
///   将收藏 / Keep / 稍后再看 / 作者主页 / 标签搜图 / 阅读进度回传 Ptilo Rust 引擎；
/// - 传入 `buildPtiloNovelImageResolver`（Rust 磁盘缓存直连）、Pixiv Referer、
///   系列上下章无缝切换、`PtiloNovelSeriesWorkspaceHost` 目录、TXT 本地导出与合并工坊入口；
/// - 设置 `reserveTopTrailingSpace: true` 避免与右上角气泡悬浮岛按钮重叠。
class PtiloNovelWorkspaceView extends StatefulWidget {
  const PtiloNovelWorkspaceView({
    super.key,
    required this.controller,
    required this.workspace,
    this.onHandoffNovelToFushi,
    this.onOpenTagSearch,
  });

  final PtiloWorkspaceController controller;
  final WorkspaceBubbleItem workspace;
  final PtiloNovelHandoffCallback? onHandoffNovelToFushi;
  final ValueChanged<String>? onOpenTagSearch;

  @override
  State<PtiloNovelWorkspaceView> createState() =>
      _PtiloNovelWorkspaceViewState();
}

class _PtiloNovelWorkspaceViewState extends State<PtiloNovelWorkspaceView> {
  (PtiloWorkspaceController, String, int)? _progressKey;
  int? _restoredInitialPage;
  int _progressGeneration = 0;

  void _hydrateProgressIfNeeded() {
    final c = widget.controller;
    final workKey = widget.workspace.workspaceId;
    final accountId = c.activeAccountId;
    final key = (c, workKey, accountId);
    if (_progressKey == key) return;
    _progressKey = key;
    final generation = ++_progressGeneration;
    _restoredInitialPage = c.isLiveBackend ? null : 0;
    if (c.isLiveBackend) {
      loadPtiloNovelInitialPage(c.client, workKey, accountId: accountId).then((
        page,
      ) {
        if (!mounted || generation != _progressGeneration) return;
        setState(() => _restoredInitialPage = page);
      });
    }
  }

  void _openChapterById(int targetNovelId, {String? fallbackTitle}) {
    final c = widget.controller;
    final current = widget.workspace;
    final novel = c.novelReadCache[current.workspaceId];
    c.openNovelBubble(
      PtiloArtworkItem(
        id: targetNovelId.toString(),
        title: fallbackTitle ?? '小说 #$targetNovelId',
        translatedTitle: fallbackTitle ?? '小说 #$targetNovelId',
        artistId: current.artistId.isNotEmpty ? current.artistId : 'artist:0',
        artistName: novel?.authorName ?? '',
        translatedArtistName: novel?.authorName ?? '',
        artistStatus: const ArtistStatusSnapshot(
          state: ArtistRelationshipState.neutral,
        ),
        mediaType: PtiloMediaLens.novel,
        tags: const [],
        width: 600,
        height: 800,
        pageCount: 1,
        bookmarkCount: 0,
        topColor: Theme.of(context).colorScheme.primaryContainer,
        bottomColor: Theme.of(context).colorScheme.secondaryContainer,
      ),
      initialWindowMode: c.bubbles.windowMode,
    );
  }

  Future<void> _exportNovelTxt(PtiloNovelRead novel, String novelId) async {
    final c = widget.controller;
    try {
      final safeName = novel.title
          .replaceAll(RegExp(r'[^\w\u4e00-\u9fff-]+'), '_')
          .trim();
      final dir = Directory('${Directory.systemTemp.path}/ptilo_novels');
      if (!dir.existsSync()) dir.createSync(recursive: true);
      final dest =
          '${dir.path}/${safeName.isEmpty ? 'novel_$novelId' : safeName}.txt';
      await c.client.exportNovelTxtRust(
        destPath: dest,
        title: novel.title,
        authorName: novel.authorName,
        novelId: novel.id,
        text: novel.text,
      );
      if (!mounted) return;
      VenireToast.show(context, '已导出 TXT：$dest', tone: VenireTone.success);
    } catch (e) {
      if (!mounted) return;
      VenireToast.show(context, '导出 TXT 失败：$e', tone: VenireTone.error);
    }
  }

  void _openSeriesWorkspace(PtiloNovelRead novel, String novelId) {
    final c = widget.controller;
    showPtiloNovelSeriesWorkspaceSheet(
      context,
      controller: c,
      seriesTitle: (novel.seriesTitle ?? '').isNotEmpty
          ? novel.seriesTitle!
          : novel.title,
      seriesId: novel.seriesId?.toString(),
      authorName: novel.authorName,
      currentNovelId: novelId,
      initialChapters: [
        if (novel.prevNovelId != null && novel.prevNovelId! > 0)
          PtiloNovelSeriesChapter(
            novelId: novel.prevNovelId.toString(),
            title: '上一章 (#${novel.prevNovelId})',
            authorName: novel.authorName,
            seriesTitle: novel.seriesTitle,
          ),
        PtiloNovelSeriesChapter(
          novelId: novelId,
          title: novel.title,
          authorName: novel.authorName,
          text: novel.text,
          textLength: novel.text.length,
          seriesTitle: novel.seriesTitle,
        ),
        if (novel.nextNovelId != null && novel.nextNovelId! > 0)
          PtiloNovelSeriesChapter(
            novelId: novel.nextNovelId.toString(),
            title: '下一章 (#${novel.nextNovelId})',
            authorName: novel.authorName,
            seriesTitle: novel.seriesTitle,
          ),
      ],
      onOpenChapter: (ch) {
        final parsed = int.tryParse(ch.novelId);
        if (parsed != null && parsed > 0) {
          _openChapterById(parsed, fallbackTitle: ch.title);
        } else if (ch.text.isNotEmpty) {
          widget.onHandoffNovelToFushi?.call(
            novelId: ch.novelId,
            title: ch.title,
            contentText: ch.text,
            authorName: ch.authorName,
            seriesId: novel.seriesId?.toString(),
            seriesTitle: ch.seriesTitle,
          );
        }
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    _hydrateProgressIfNeeded();
    final c = widget.controller;
    final current = widget.workspace;
    final novel = c.novelReadCache[current.workspaceId];
    final novelId = current.workspaceId.replaceFirst('novel:', '');
    final scheme = Theme.of(context).colorScheme;
    final hasBody = novel != null && novel.text.trim().isNotEmpty;

    if (!hasBody) {
      return Padding(
        padding: const EdgeInsets.all(20),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                IconButton.filledTonal(
                  onPressed: c.bubbles.popOneLevel,
                  icon: const GlyphIcon(AppGlyphs.arrowBack),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Text(
                    novel?.title ?? current.displayTitle,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.titleLarge
                        ?.copyWith(fontWeight: FontWeight.w800),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 12),
            Expanded(
              child: VenireSurfaceCard(
                padding: EdgeInsets.zero,
                child: SingleChildScrollView(
                  padding: const EdgeInsets.all(24),
                  child: SelectableText(
                    t.ptilo
                        .bubble_workspace_current_displaytitle_keep_alive_running_tapping_a_novel_entry_fetches_the_full_text_via_the_pure_kotlin_backend(
                          ph1: current.displayTitle,
                        ),
                    style: const TextStyle(fontSize: 16, height: 1.8),
                  ),
                ),
              ),
            ),
          ],
        ),
      );
    }

    final initialPage = _restoredInitialPage;
    if (initialPage == null) {
      return const Center(
        child: SizedBox(width: 28, height: 28, child: LoadingIndicatorM3E()),
      );
    }

    final matchedArt = c.knownArtworksPool
        .where((a) => a.id == novelId)
        .firstOrNull;
    final sessionDelegate = buildPtiloNovelSessionDelegate(
      c,
      novelId: novelId,
      title: novel.title,
      authorId: current.artistId.isNotEmpty
          ? current.artistId
          : (matchedArt?.artistId ?? ''),
      authorName: novel.authorName,
      artwork: matchedArt,
      initialBookmarked: novel.isBookmarked,
      onOpenTag:
          widget.onOpenTagSearch ??
          (tag) {
            c.setSearchQuery(tag);
            c.executeRemoteSearch(refresh: true);
            c.openSpecialPanelBubble(SpecialPanelKind.search);
          },
    );

    void openMergeStudio() => showPtiloNovelMergeStudioSheet(
      context,
      client: c.client,
      onDownloadsChanged: c.refreshDownloadTasks,
      items: [
        PtiloNovelMergeItem(
          id: novelId,
          title: novel.title,
          authorName: novel.authorName.isEmpty
              ? t.ptilo.unknown_author
              : novel.authorName,
          content: novel.text,
          seriesTitle: novel.seriesTitle,
        ),
      ],
    );

    return Stack(
      children: [
        Positioned.fill(
          child: VenireNovelReaderHost(
            key: ValueKey(_progressKey),
            request: OpenNovelRequest(
              sourceId: 'pixiv',
              uri: 'ptilo://novel/$novelId',
              title: novel.title,
              contentText: novel.text,
              authorName: novel.authorName,
              seriesId: novel.seriesId?.toString(),
              seriesTitle: novel.seriesTitle,
              initialPage: initialPage,
              embeddedImageUrls: novel.embeddedImageUrls,
              tags: matchedArt?.tags ?? const [],
              headers: const {'Referer': 'https://www.pixiv.net/'},
              imageFileResolver: buildPtiloNovelImageResolver(c.client),
              prevChapterTitle: novel.prevNovelId != null
                  ? '上一章 (#${novel.prevNovelId})'
                  : null,
              nextChapterTitle: novel.nextNovelId != null
                  ? '下一章 (#${novel.nextNovelId})'
                  : null,
              onOpenPrevChapter:
                  novel.prevNovelId != null && novel.prevNovelId! > 0
                  ? () => _openChapterById(novel.prevNovelId!)
                  : null,
              onOpenNextChapter:
                  novel.nextNovelId != null && novel.nextNovelId! > 0
                  ? () => _openChapterById(novel.nextNovelId!)
                  : null,
              onOpenSeriesToc:
                  (novel.seriesTitle ?? '').isNotEmpty || novel.seriesId != null
                  ? () => _openSeriesWorkspace(novel, novelId)
                  : null,
              onExportTxt: () => _exportNovelTxt(novel, novelId),
              onOpenMergeStudio: openMergeStudio,
              reserveTopTrailingSpace: true,
              immersiveSystemBars: WorkspaceStageScope.maybeOf(context)?.windowMode ==
                  WorkspaceWindowMode.fullscreen,
              sessionDelegate: sessionDelegate,
            ),
            fallback: (_) => VenireSurfaceCard(
              padding: EdgeInsets.zero,
              margin: const EdgeInsets.all(16),
              child: SingleChildScrollView(
                padding: const EdgeInsets.all(24),
                child: SelectableText(
                  novel.text,
                  style: const TextStyle(fontSize: 16, height: 1.8),
                ),
              ),
            ),
          ),
        ),
        // 右上角精简悬浮岛（Fushi 顶栏已通过 reserveTopTrailingSpace 预留间距，彻底消除重叠）
        Positioned(
          top: MediaQuery.paddingOf(context).top + 6,
          right: 12,
          child: Material(
            color: scheme.surfaceContainerHigh.withValues(alpha: 0.94),
            elevation: 2,
            borderRadius: BorderRadius.circular(28),
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 4, vertical: 2),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  if (!(WorkspaceStageScope.maybeOf(context)
                          ?.hostsWindowActions ??
                      false)) ...[
                    IconButton(
                      key: const ValueKey('ptilo_novel_minimize_bubble_btn'),
                      tooltip: '收起到气泡栏',
                      visualDensity: VisualDensity.compact,
                      onPressed: c.bubbles.collapseToFeed,
                      icon: const GlyphIcon(AppGlyphs.chevronDown, size: 20),
                    ),
                    IconButton(
                      key: const ValueKey('ptilo_novel_toggle_floating_btn'),
                      tooltip:
                          c.bubbles.windowMode == WorkspaceWindowMode.floating
                          ? '切换为独占全屏'
                          : '切换为悬浮台',
                      visualDensity: VisualDensity.compact,
                      onPressed: c.bubbles.toggleFloatingMode,
                      icon: VenireAutoGlyphIcon.fromIconData(c.bubbles.windowMode == WorkspaceWindowMode.floating
                            ? Icons.open_in_full_rounded
                            : Icons.picture_in_picture_alt_rounded, size: 18),
                    ),
                    IconButton(
                      tooltip: '关闭气泡',
                      visualDensity: VisualDensity.compact,
                      onPressed: () =>
                          c.bubbles.dismissWorkspace(current.workspaceId),
                      icon: const GlyphIcon(AppGlyphs.close, size: 19),
                    ),
                  ],
                  VenireMoreMenuButton(
                    key: const ValueKey('ptilo_novel_more_menu'),
                    tooltip: '作品工具',
                    size: 36,
                    iconSize: 19,
                    itemsBuilder: (menuContext) => [
                      VenireMoreMenuItem(
                        key: const ValueKey('novel_workspace_series_btn'),
                        icon: Icons.collections_bookmark_outlined,
                        label: '小说系列工作空间',
                        onPressed: () => _openSeriesWorkspace(novel, novelId),
                      ),
                      VenireMoreMenuItem(
                        key: const ValueKey('novel_workspace_merge_btn'),
                        icon: Icons.merge_type_rounded,
                        label: t.ptilo.batch_novel_merge_studio,
                        onPressed: openMergeStudio,
                      ),
                      VenireMoreMenuItem(
                        key: const ValueKey('novel_workspace_open_system_btn'),
                        icon: Icons.open_in_new_rounded,
                        label: '用系统默认程序打开小说',
                        onPressed: () => openPtiloNovelWithSystem(
                          controller: c,
                          novelId: novelId,
                          title: novel.title,
                          authorName: novel.authorName,
                          seriesTitle: novel.seriesTitle,
                          preloadedText: novel.text,
                          context: context,
                        ),
                      ),
                      VenireMoreMenuItem(
                        key: const ValueKey('novel_workspace_export_txt_btn'),
                        icon: Icons.save_alt_rounded,
                        label: '导出本地 TXT',
                        onPressed: () => _exportNovelTxt(novel, novelId),
                      ),
                      if (widget.onHandoffNovelToFushi != null)
                        VenireMoreMenuItem(
                          key: const ValueKey('ptilo_handoff_fushi_novel_btn'),
                          icon: Icons.auto_stories_rounded,
                          label: t.ptilo.hand_off_to_fushi_novel_reader,
                          dividerBefore: true,
                          onPressed: () => widget.onHandoffNovelToFushi!(
                            novelId: novelId,
                            title: novel.title,
                            contentText: novel.text,
                            authorName: novel.authorName,
                            seriesId: novel.seriesId?.toString(),
                            seriesTitle: novel.seriesTitle,
                          ),
                        ),
                    ],
                  ),
                ],
              ),
            ),
          ),
        ),
      ],
    );
  }
}
