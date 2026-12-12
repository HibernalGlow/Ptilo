import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:flutter/services.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_board/venire_widget_board.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_widgets.dart';
import 'package:ptilo_flutter/features/me/ptilo_download_active_strip.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_presentation.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1. 收藏与足迹小组件（`me_library`，2×2 默认）。
class MeLibraryWidget extends StatefulWidget {
  const MeLibraryWidget({
    super.key,
    required this.scope,
    required this.controller,
    required this.onOpenLibrary,
    this.onOpenLibrarySection,
    required this.onOpenDetail,
    this.editControls,
  });

  final VenireWidgetScope scope;
  final PtiloWorkspaceController controller;
  final VoidCallback onOpenLibrary;
  final ValueChanged<int>? onOpenLibrarySection;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final Widget? editControls;

  @override
  State<MeLibraryWidget> createState() => _MeLibraryWidgetState();
}

class _MeLibraryWidgetState extends State<MeLibraryWidget> {
  static const double _swipeOpenThreshold = 44.0;
  int _previewTab = 0; // 0: 收藏, 1: 稍后再看, 2: 历史
  double _trailingOverscroll = 0.0;
  bool _swipeArmed = false;

  int _librarySectionForTab(int tab) => switch (tab) {
    0 => 0,
    1 => 2,
    _ => 3,
  };

  String _labelForTab(int tab) => switch (tab) {
    0 => t.ptilo.bookmark,
    1 => t.ptilo.watch_later,
    _ => t.ptilo.history,
  };

  void _openTabSection([int? tab]) {
    final section = _librarySectionForTab(tab ?? _previewTab);
    final handler = widget.onOpenLibrarySection;
    if (handler != null) {
      handler(section);
    } else {
      widget.onOpenLibrary();
    }
  }

  List<PtiloArtworkItem> _previewItemsForTab(
    PtiloWorkspaceController c,
    PtiloActiveSiteContext site,
  ) {
    if (_previewTab == 0) return c.bookmarksForSite(site);
    if (_previewTab == 1) {
      return [
        for (final wl in c.watchLaterItems)
          _findKnownOrSynthetic(
            c,
            wl.workId.toString(),
            wl.title,
            wl.authorName,
            wl.coverUrl,
            const Color(0xFFB4E3EA),
            const Color(0xFF6DA6B0),
          ),
      ];
    }
    return [
      for (final h in c.historyForSite(site))
        _findKnownOrSynthetic(
          c,
          h.workId.toString(),
          h.title,
          h.authorName,
          h.coverUrl,
          const Color(0xFFCFE6AA),
          const Color(0xFF7FA35C),
        ),
    ];
  }

  PtiloArtworkItem _findKnownOrSynthetic(
    PtiloWorkspaceController c,
    String id,
    String title,
    String authorName,
    String coverUrl,
    Color top,
    Color bottom,
  ) {
    for (final art in c.knownArtworksPool) {
      if (art.id == id) return art;
    }
    return PtiloArtworkItem(
      id: id,
      title: title,
      translatedTitle: title,
      artistId: 'artist:$authorName',
      artistName: authorName,
      translatedArtistName: authorName,
      width: 900,
      height: 1200,
      pageCount: 1,
      bookmarkCount: 0,
      tags: const [],
      topColor: top,
      bottomColor: bottom,
      artistStatus: const ArtistStatusSnapshot(
        state: ArtistRelationshipState.neutral,
      ),
      previewUrl: coverUrl,
    );
  }

  @override
  Widget build(BuildContext context) {
    final c = widget.controller;
    final site = PtiloActiveSiteScope.of(context);
    final scheme = Theme.of(context).colorScheme;
    final bookmarks = c.bookmarksForSite(site);
    final watchLater = c.watchLaterItems;
    final history = c.historyForSite(site);

    final resolvedHeartShape =
        VenireExpressiveShapes.resolve(
          widget.scope.shapeToken,
          seedKey: widget.scope.id,
          shuffleSeed: VenireWidgetShapeSeedScope.of(context),
        ) ??
        M3EShapeKind.heart;
    return PtiloMeWidgetCardShell(
      scope: widget.scope,
      icon: Icons.favorite_rounded,
      title: t.ptilo.bookmarks_footprints,
      subtitle: widget.scope.isCompact
          ? null
          : t.ptilo.bookmarks_watch_later_browse_history,
      accentRole: WidgetAccentRole.primary,
      iconShape: resolvedHeartShape,
      onCardTap: widget.scope.isCompact ? widget.onOpenLibrary : null,
      onOpenFullView: widget.scope.isCompact ? null : widget.onOpenLibrary,
      editControls: widget.editControls,
      child: widget.scope.isCompact
          ? Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisAlignment: MainAxisAlignment.end,
              children: [
                Row(
                  crossAxisAlignment: CrossAxisAlignment.end,
                  children: [
                    Text(
                      '${bookmarks.length}',
                      style: Theme.of(context).textTheme.headlineSmall
                          ?.copyWith(
                            fontWeight: FontWeight.w800,
                            color: scheme.primary,
                          ),
                    ),
                    const SizedBox(width: 4),
                    Text(
                      t.ptilo.bookmark,
                      style: Theme.of(context).textTheme.labelSmall
                          ?.copyWith(color: scheme.onSurfaceVariant),
                    ),
                  ],
                ),
                const SizedBox(height: 6),
                Row(
                  children: [
                    Expanded(
                      child: MeTinyBadge(
                        t.ptilo.later_watchlater_length(ph1: watchLater.length),
                        scheme.secondaryContainer,
                        scheme.onSecondaryContainer,
                      ),
                    ),
                    const SizedBox(width: 4),
                    Expanded(
                      child: MeTinyBadge(
                        t.ptilo.history_history_length(ph1: history.length),
                        scheme.tertiaryContainer,
                        scheme.onTertiaryContainer,
                      ),
                    ),
                  ],
                ),
              ],
            )
          : widget.scope.isWide
          ? Align(
              alignment: Alignment.bottomCenter,
              child: Row(
                children: [
                  Expanded(
                    child: MeCountPill(
                      icon: Icons.favorite_rounded,
                      label: t.ptilo.bookmark,
                      count: bookmarks.length,
                      bg: scheme.primaryContainer,
                      fg: scheme.onPrimaryContainer,
                      onTap: () => _openTabSection(0),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: MeCountPill(
                      icon: Icons.bookmark_rounded,
                      label: t.ptilo.watch_later,
                      count: watchLater.length,
                      bg: scheme.secondaryContainer,
                      fg: scheme.onSecondaryContainer,
                      onTap: () => _openTabSection(1),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: MeCountPill(
                      icon: Icons.history_rounded,
                      label: t.ptilo.history,
                      count: history.length,
                      bg: scheme.tertiaryContainer,
                      fg: scheme.onTertiaryContainer,
                      onTap: () => _openTabSection(2),
                    ),
                  ),
                ],
              ),
            )
          : Column(
              children: [
                Row(
                  children: [
                    Expanded(
                      child: MeSelectablePill(
                        text: t.ptilo.bookmarks_bookmarks_length(
                          ph1: bookmarks.length,
                        ),
                        selected: _previewTab == 0,
                        onTap: () {
                          if (_previewTab == 0) {
                            _openTabSection(0);
                          } else {
                            setState(() => _previewTab = 0);
                          }
                        },
                      ),
                    ),
                    const SizedBox(width: 6),
                    Expanded(
                      child: MeSelectablePill(
                        text: t.ptilo.later_watchlater_length(
                          ph1: watchLater.length,
                        ),
                        selected: _previewTab == 1,
                        onTap: () {
                          if (_previewTab == 1) {
                            _openTabSection(1);
                          } else {
                            setState(() => _previewTab = 1);
                          }
                        },
                      ),
                    ),
                    const SizedBox(width: 6),
                    Expanded(
                      child: MeSelectablePill(
                        text: t.ptilo.history_history_length(
                          ph1: history.length,
                        ),
                        selected: _previewTab == 2,
                        onTap: () {
                          if (_previewTab == 2) {
                            _openTabSection(2);
                          } else {
                            setState(() => _previewTab = 2);
                          }
                        },
                      ),
                    ),
                    const SizedBox(width: 6),
                    Tooltip(
                      message: '${t.ptilo.expand_full_page}（${_labelForTab(_previewTab)}）',
                      child: IconButton.filledTonal(
                        key: const ValueKey('me_library_open_section_btn'),
                        onPressed: () => _openTabSection(),
                        style: IconButton.styleFrom(
                          visualDensity: VisualDensity.compact,
                          tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                          minimumSize: const Size(32, 32),
                          padding: EdgeInsets.zero,
                          backgroundColor: scheme.surfaceContainerHigh,
                          foregroundColor: scheme.onSurface,
                        ),
                        icon: const GlyphIcon(
                          AppGlyphs.chevronForward,
                          size: 16,
                        ),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                Expanded(
                  child: _buildPreviewStrip(
                    context,
                    c,
                    _previewItemsForTab(c, site),
                  ),
                ),
              ],
            ),
    );
  }

  Widget _buildPreviewStrip(
    BuildContext context,
    PtiloWorkspaceController c,
    List<PtiloArtworkItem> items,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final tabLabel = _labelForTab(_previewTab);
    if (items.isNotEmpty) {
      final visibleCount = items.length.clamp(0, 8);
      return NotificationListener<ScrollNotification>(
        onNotification: (notification) {
          if (widget.scope.isEditing) return false;
          if (notification.metrics.axis != Axis.horizontal) return false;
          if (notification is ScrollUpdateNotification) {
            final over =
                notification.metrics.pixels -
                notification.metrics.maxScrollExtent;
            final clamped = over > 0 ? over : 0.0;
            final armed = clamped >= _swipeOpenThreshold;
            if (armed && !_swipeArmed) {
              HapticFeedback.selectionClick();
            }
            if ((clamped - _trailingOverscroll).abs() > 1.5 ||
                armed != _swipeArmed) {
              setState(() {
                _trailingOverscroll = clamped;
                _swipeArmed = armed;
              });
            }
          } else if (notification is ScrollEndNotification) {
            final shouldOpen = _swipeArmed;
            if (_trailingOverscroll != 0 || _swipeArmed) {
              setState(() {
                _trailingOverscroll = 0.0;
                _swipeArmed = false;
              });
            }
            if (shouldOpen) {
              _openTabSection();
            }
          }
          return false;
        },
        child: ListView.separated(
          scrollDirection: Axis.horizontal,
          physics: const BouncingScrollPhysics(
            parent: AlwaysScrollableScrollPhysics(),
          ),
          itemCount: visibleCount + 1,
          separatorBuilder: (_, _) => const SizedBox(width: 8),
          itemBuilder: (context, idx) {
            if (idx == visibleCount) {
              final active = _swipeArmed;
              return InkWell(
                key: const ValueKey('me_library_view_all_card'),
                onTap: widget.scope.isEditing ? null : () => _openTabSection(),
                borderRadius: BorderRadius.circular(14),
                child: AnimatedContainer(
                  duration: const Duration(milliseconds: 160),
                  width: active ? 76 : 64,
                  padding: const EdgeInsets.symmetric(
                    horizontal: 8,
                    vertical: 10,
                  ),
                  decoration: BoxDecoration(
                    color: active
                        ? scheme.primaryContainer
                        : scheme.surfaceContainerHigh.withValues(alpha: 0.85),
                    borderRadius: BorderRadius.circular(14),
                    border: Border.all(
                      color: active
                          ? scheme.primary
                          : scheme.outlineVariant.withValues(alpha: 0.35),
                    ),
                  ),
                  child: Column(
                    mainAxisAlignment: MainAxisAlignment.center,
                    children: [
                      GlyphIcon(
                        AppGlyphs.chevronForward,
                        size: 20,
                        color: active
                            ? scheme.onPrimaryContainer
                            : scheme.primary,
                      ),
                      const SizedBox(height: 6),
                      Text(
                        active ? '松手进入' : '全部\n$tabLabel',
                        textAlign: TextAlign.center,
                        maxLines: 2,
                        overflow: TextOverflow.ellipsis,
                        style: Theme.of(context).textTheme.labelSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                          color: active
                              ? scheme.onPrimaryContainer
                              : scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ),
              );
            }
            final art = items[idx];
            return GestureDetector(
              onTap: widget.scope.isEditing
                  ? null
                  : () => widget.onOpenDetail(art),
              child: ClipRRect(
                borderRadius: BorderRadius.circular(14),
                child: AspectRatio(
                  aspectRatio: 0.84,
                  child: Stack(
                    fit: StackFit.expand,
                    children: [
                      PtiloAsyncImage(
                        url: art.cardThumbnailUrl,
                        client: c.client,
                        fit: BoxFit.cover,
                        isThumbnail: true,
                        decodeLogicalWidth: 140,
                        headers:
                            art.mediaHeaders.isEmpty ? null : art.mediaHeaders,
                        fallbackTopColor: art.topColor,
                        fallbackBottomColor: art.bottomColor,
                      ),
                      Align(
                        alignment: Alignment.bottomCenter,
                        child: Container(
                          width: double.infinity,
                          padding: const EdgeInsets.symmetric(
                            horizontal: 6,
                            vertical: 4,
                          ),
                          decoration: BoxDecoration(
                            gradient: LinearGradient(
                              begin: Alignment.topCenter,
                              end: Alignment.bottomCenter,
                              colors: [
                                Colors.transparent,
                                Colors.black.withValues(alpha: 0.72),
                              ],
                            ),
                          ),
                          child: Text(
                            art.title,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: const TextStyle(
                              color: Colors.white,
                              fontSize: 10,
                              fontWeight: FontWeight.w600,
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
      );
    }

    final emptyLabel = switch (_previewTab) {
      0 => t.ptilo.no_local_cache_preview_for_bookmarks_yet,
      1 => t.ptilo.watch_later_c_watchlateritems_length_2(
        ph1: c.watchLaterItems.length,
      ),
      _ => t.ptilo.browse_history_c_browsehistory_length_2(
        ph1: c.browseHistory.length,
      ),
    };
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerHigh.withValues(alpha: 0.72),
        borderRadius: BorderRadius.circular(16),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Text(
            emptyLabel,
            style: Theme.of(context).textTheme.titleSmall
                ?.copyWith(fontWeight: FontWeight.w600),
          ),
          FilledButton.tonal(
            onPressed: () => _openTabSection(),
            style: FilledButton.styleFrom(
              visualDensity: VisualDensity.compact,
              padding: const EdgeInsets.symmetric(horizontal: 12),
            ),
            child: Text('${t.ptilo.open_bookmark_library}（$tabLabel）'),
          ),
        ],
      ),
    );
  }
}

/// 2. 下载队列小组件（`me_downloads`，2×1 默认，优先由 Rust `download.summarize_queue` 求解）。
class MeDownloadsWidget extends StatefulWidget {
  const MeDownloadsWidget({
    super.key,
    required this.scope,
    required this.controller,
    required this.onOpenDownloads,
    this.editControls,
  });

  final VenireWidgetScope scope;
  final PtiloWorkspaceController controller;
  final VoidCallback onOpenDownloads;
  final Widget? editControls;

  @override
  State<MeDownloadsWidget> createState() => _MeDownloadsWidgetState();
}

class _MeDownloadsWidgetState extends State<MeDownloadsWidget> {
  ({int completed, int active, int failed, double progress, int pct})?
      _rustSummary;
  int _lastSignature = -1;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _syncRustSummary();
  }

  @override
  void didUpdateWidget(covariant MeDownloadsWidget oldWidget) {
    super.didUpdateWidget(oldWidget);
    _syncRustSummary();
  }

  Future<void> _syncRustSummary() async {
    final site = PtiloActiveSiteScope.of(context);
    final tasks = widget.controller.downloadsForSite(site);
    final sig = Object.hash(
      site.workspaceId,
      Object.hashAll([
        for (final t in tasks) Object.hash(t.taskId, t.status, t.progress),
      ]),
    );
    if (sig == _lastSignature) return;
    _lastSignature = sig;
    try {
      final res = await widget.controller.client.summarizeDownloadQueueRust(
        tasks: [
          for (final task in tasks)
            {
              'taskId': task.taskId,
              'workId': task.workId,
              'title': task.title,
              'status': task.status,
              'totalBytes': task.totalBytes,
              'outputPath': task.outputPath,
            },
        ],
      );
      if (!mounted) return;
      setState(() {
        _rustSummary = (
          completed: (res['completed'] as num?)?.toInt() ?? 0,
          active: (res['running'] as num?)?.toInt() ?? 0,
          failed: (res['failed'] as num?)?.toInt() ?? 0,
          progress: ((res['progress'] as num?)?.toDouble() ?? 1.0).clamp(
            0.0,
            1.0,
          ),
          pct: (res['progressPercent'] as num?)?.toInt() ?? 100,
        );
      });
    } catch (_) {
      // Loopback/offline fallback handled smoothly in build().
    }
  }

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: widget.controller,
      builder: (context, _) {
        _syncRustSummary();
        final site = PtiloActiveSiteScope.of(context);
        final scheme = Theme.of(context).colorScheme;
        final tasks = widget.controller.downloadsForSite(site);
        final fallbackCompleted = tasks
            .where((t) => t.status == 'completed')
            .length;
        final fallbackActive = tasks
            .where(
              (t) =>
                  t.status == 'downloading' ||
                  t.status == 'queued' ||
                  t.status == 'running' ||
                  t.status == 'paused',
            )
            .length;
        final fallbackFailed = tasks
            .where((t) => t.status == 'failed' || t.status == 'cancelled')
            .length;
        final fallbackProgress = tasks.isEmpty
            ? 1.0
            : (fallbackCompleted / tasks.length).clamp(0.0, 1.0);
        final summary =
            _rustSummary ??
            (
              completed: fallbackCompleted,
              active: fallbackActive,
              failed: fallbackFailed,
              progress: fallbackProgress,
              pct: (fallbackProgress * 100).round(),
            );

        final resolvedDownloadShape =
            VenireExpressiveShapes.resolve(
              widget.scope.shapeToken,
              seedKey: widget.scope.id,
              shuffleSeed: VenireWidgetShapeSeedScope.of(context),
            ) ??
            M3EShapeKind.pill;
        return PtiloMeWidgetCardShell(
          scope: widget.scope,
          icon: Icons.download_for_offline_rounded,
          title: t.ptilo.download_queue,
          subtitle: widget.scope.isCompact
              ? null
              : t.ptilo.done_completed_active_active_failed_failed(
                  ph1: summary.completed,
                  ph2: summary.active,
                  ph3: summary.failed,
                ),
          badgeText: widget.scope.isWide ? '${summary.pct}%' : null,
          accentRole: WidgetAccentRole.tertiary,
          iconShape: resolvedDownloadShape,
          onCardTap: widget.onOpenDownloads,
          onOpenFullView: widget.scope.isCompact ? null : widget.onOpenDownloads,
          editControls: widget.editControls,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Row(
                crossAxisAlignment: CrossAxisAlignment.center,
                children: [
                  if (widget.scope.isAmbient) ...[
                    M3EShapeContainer(
                      kind: resolvedDownloadShape,
                      width: 30,
                      height: 30,
                      color: scheme.tertiary,
                      child: GlyphIcon(AppGlyphs.downloadDone, fill: 1.0, size: 16, color: scheme.onTertiary),
                    ),
                    const SizedBox(width: 8),
                  ],
                  Text(
                    '${summary.pct}%',
                    style: Theme.of(context).textTheme.headlineMedium?.copyWith(
                      fontWeight: FontWeight.w900,
                      letterSpacing: -1.2,
                      height: 1.0,
                      color: scheme.onTertiaryContainer,
                    ),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: ClipRRect(
                      borderRadius: BorderRadius.circular(999),
                      child: SizedBox(
                        height: 8,
                        child: M3EProgressIndicator.linear(
                          value: summary.progress,
                        ),
                      ),
                    ),
                  ),
                ],
              ),
              if (!widget.scope.isCompact)
                PtiloDownloadActiveStrip.of(widget.controller, tasks),
              Row(
                children: [
                  MeTinyBadge(
                    t.ptilo.done_completed(ph1: summary.completed),
                    scheme.surface.withValues(alpha: 0.72),
                    scheme.onTertiaryContainer,
                  ),
                  const SizedBox(width: 5),
                  if (summary.active > 0)
                    MeTinyBadge(
                      t.ptilo.downloading_active(ph1: summary.active),
                      scheme.primary,
                      scheme.onPrimary,
                    )
                  else if (summary.failed > 0)
                    MeTinyBadge(
                      t.ptilo.failed_failed(ph1: summary.failed),
                      scheme.error,
                      scheme.onError,
                    ),
                  const Spacer(),
                  if (!widget.scope.isCompact) ...[
                    FilledButton.tonalIcon(
                      onPressed: () =>
                          widget.controller.openDownloadDirectory(),
                      style: FilledButton.styleFrom(
                        visualDensity: VisualDensity.compact,
                        backgroundColor: scheme.surfaceContainerHigh,
                        foregroundColor: scheme.onSurface,
                        padding: const EdgeInsets.symmetric(horizontal: 8),
                        minimumSize: const Size(0, 30),
                      ),
                      icon: const GlyphIcon(AppGlyphs.folder, fill: 1.0, size: 13),
                      label: Text(
                        t.ptilo.open_bookmark_library.contains('收藏')
                            ? '目录'
                            : 'Dir',
                        style: const TextStyle(fontSize: 11),
                      ),
                    ),
                    const SizedBox(width: 4),
                    FilledButton.tonalIcon(
                      onPressed: widget.controller.refreshDownloadTasks,
                      style: FilledButton.styleFrom(
                        visualDensity: VisualDensity.compact,
                        backgroundColor: scheme.surfaceContainerHigh,
                        foregroundColor: scheme.onSurface,
                        padding: const EdgeInsets.symmetric(horizontal: 8),
                        minimumSize: const Size(0, 30),
                      ),
                      icon: const GlyphIcon(AppGlyphs.refresh, size: 13),
                      label: Text(
                        t.ptilo.refresh,
                        style: const TextStyle(fontSize: 11),
                      ),
                    ),
                    const SizedBox(width: 4),
                  ],
                  FilledButton(
                    onPressed: summary.failed > 0
                        ? widget.controller.retryAllFailedDownloads
                        : widget.onOpenDownloads,
                    style: FilledButton.styleFrom(
                      visualDensity: VisualDensity.compact,
                      padding: const EdgeInsets.symmetric(horizontal: 10),
                      minimumSize: const Size(0, 30),
                    ),
                    child: Text(
                      summary.failed > 0 ? t.ptilo.retry : t.ptilo.queue,
                      style: const TextStyle(fontSize: 11),
                    ),
                  ),
                ],
              ),
            ],
          ),
        );
      },
    );
  }
}

/// 7. 快速回顾小组件（`me_quick_review`，2×1 默认）。
class MeQuickReviewWidget extends StatelessWidget {
  const MeQuickReviewWidget({
    super.key,
    required this.scope,
    required this.settingsStore,
    required this.controller,
    required this.onOpenQuickReview,
    this.editControls,
  });

  final VenireWidgetScope scope;
  final PtiloSettingsStore settingsStore;
  final PtiloWorkspaceController controller;
  final VoidCallback onOpenQuickReview;
  final Widget? editControls;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final useStack =
        ptiloQuickReviewPresentation(settingsStore, controller.quickReview) == 'stack';
    Future<void> saveLayout(String mode) async {
      final saved = await savePtiloQuickReviewPresentation(
        settingsStore, controller.quickReview, mode,
      );
      if (!saved && context.mounted) {
        VenireToast.show(
          context,
          settingsStore.lastError ?? t.ptilo.failed,
          tone: VenireTone.error,
        );
      }
    }
    final resolvedFanShape =
        VenireExpressiveShapes.resolve(
          scope.shapeToken,
          seedKey: scope.id,
          shuffleSeed: VenireWidgetShapeSeedScope.of(context),
        ) ??
        M3EShapeKind.fan;
    return PtiloMeWidgetCardShell(
      scope: scope,
      icon: Icons.play_circle_fill_rounded,
      title: t.ptilo.quick_review,
      subtitle: scope.isCompact
          ? null
          : t
                .ptilo
                .catch_up_on_followed_artist_updates_and_historical_bookmarks,
      accentRole: WidgetAccentRole.secondary,
      iconShape: resolvedFanShape,
      onCardTap: scope.isCompact ? onOpenQuickReview : null,
      onOpenFullView: scope.isCompact ? null : onOpenQuickReview,
      editControls: editControls,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          if (scope.isAmbient)
            Row(
              children: [
                M3EShapeContainer(
                  kind: resolvedFanShape,
                  width: 30,
                  height: 30,
                  color: scheme.secondary,
                  child: GlyphIcon(AppGlyphs.play, fill: 1.0, size: 17, color: scheme.onSecondary),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    t.ptilo.quick_review,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.titleSmall?.copyWith(
                      fontWeight: FontWeight.w900,
                      color: scheme.onSecondaryContainer,
                    ),
                  ),
                ),
              ],
            ),
          Row(
            children: [
              Expanded(
                child: MeSelectablePill(
                  text: t.ptilo.card_stack,
                  selected: useStack,
                  onTap: () => saveLayout('stack'),
                ),
              ),
              const SizedBox(width: 6),
              Expanded(
                child: MeSelectablePill(
                  text: t.ptilo.standard_feed,
                  selected: !useStack,
                  onTap: () => saveLayout('masonry'),
                ),
              ),
              const SizedBox(width: 8),
              FilledButton(
                onPressed: onOpenQuickReview,
                style: FilledButton.styleFrom(
                  visualDensity: VisualDensity.compact,
                  padding: const EdgeInsets.symmetric(horizontal: 12),
                  shape: const StadiumBorder(),
                ),
                child: Text(t.ptilo.start),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

/// 8. 数据中心小组件（`me_statistics`，1×1 默认，支持 Ambient 异形徽章展示）。
class MeStatisticsWidget extends StatelessWidget {
  const MeStatisticsWidget({
    super.key,
    required this.scope,
    required this.controller,
    required this.onOpenStats,
    this.editControls,
  });

  final VenireWidgetScope scope;
  final PtiloWorkspaceController controller;
  final VoidCallback onOpenStats;
  final Widget? editControls;

  @override
  Widget build(BuildContext context) {
    final site = PtiloActiveSiteScope.of(context);
    final scheme = Theme.of(context).colorScheme;
    final bookmarksCount = controller.bookmarksForSite(site).length;
    final downloadsCount = controller.downloadsForSite(site).length;
    final keptCount = controller.keptCountForSite(site);
    final historyCount = controller.historyForSite(site).length;

    final resolvedStatsShape =
        VenireExpressiveShapes.resolve(
          scope.shapeToken,
          seedKey: scope.id,
          shuffleSeed: VenireWidgetShapeSeedScope.of(context),
        ) ??
        M3EShapeKind.cookie9Sided;
    return PtiloMeWidgetCardShell(
      scope: scope,
      icon: Icons.query_stats_rounded,
      title: t.ptilo.data_center,
      subtitle: scope.isCompact
          ? null
          : t.ptilo.browse_behavior_tag_preferences_and_engine_status,
      accentRole: WidgetAccentRole.primary,
      iconShape: resolvedStatsShape,
      onCardTap: onOpenStats,
      onOpenFullView: scope.isCompact ? null : onOpenStats,
      editControls: editControls,
      child: scope.isAmbient
          ? Center(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  M3EShapeContainer(
                    kind: resolvedStatsShape,
                    width: 30,
                    height: 30,
                    color: scheme.primary,
                    child: GlyphIcon(AppGlyphs.trend, size: 15, color: scheme.onPrimary),
                  ),
                  const SizedBox(height: 6),
                  Text(
                    '$bookmarksCount',
                    style: Theme.of(context).textTheme.displaySmall?.copyWith(
                      fontSize: 34,
                      fontWeight: FontWeight.w900,
                      letterSpacing: -1.4,
                      color: scheme.onPrimaryContainer,
                      height: 0.96,
                    ),
                  ),
                  const SizedBox(height: 3),
                  Text(
                    '收藏 · $downloadsCount 下载',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.labelSmall?.copyWith(
                      color: scheme.onPrimaryContainer.withValues(alpha: 0.85),
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ],
              ),
            )
          : Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisAlignment: MainAxisAlignment.end,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: MeTinyBadge(
                        t.ptilo.bookmarks_controller_activebookmarklist_length(
                          ph1: bookmarksCount,
                        ),
                        scheme.primaryContainer,
                        scheme.onPrimaryContainer,
                      ),
                    ),
                    const SizedBox(width: 4),
                    Expanded(
                      child: MeTinyBadge(
                        t.ptilo.downloads_controller_downloadtasks_length(
                          ph1: downloadsCount,
                        ),
                        scheme.tertiaryContainer,
                        scheme.onTertiaryContainer,
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 6),
                Text(
                  t.ptilo
                      .keep_controller_keptids_length_history_controller_browsehistory_length(
                        ph1: keptCount,
                        ph2: historyCount,
                      ),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelSmall
                      ?.copyWith(color: scheme.onSurfaceVariant),
                ),
              ],
            ),
    );
  }
}

/// 9. 关注画师小组件（`me_following_artists`，1×1 默认，支持 Ambient 异形徽章展示）。
class MeFollowingArtistsWidget extends StatelessWidget {
  const MeFollowingArtistsWidget({
    super.key,
    required this.scope,
    required this.controller,
    required this.onOpenFollowingUsers,
    this.editControls,
  });

  final VenireWidgetScope scope;
  final PtiloWorkspaceController controller;
  final VoidCallback onOpenFollowingUsers;
  final Widget? editControls;

  @override
  Widget build(BuildContext context) {
    final site = PtiloActiveSiteScope.of(context);
    final scheme = Theme.of(context).colorScheme;
    final uniqueArtists = controller.followedArtistsForSite(site);

    final resolvedArtistsShape =
        VenireExpressiveShapes.resolve(
          scope.shapeToken,
          seedKey: scope.id,
          shuffleSeed: VenireWidgetShapeSeedScope.of(context),
        ) ??
        M3EShapeKind.clover4Leaf;
    return PtiloMeWidgetCardShell(
      scope: scope,
      icon: Icons.people_alt_rounded,
      title: t.ptilo.followed_artists,
      subtitle: scope.isCompact
          ? null
          : t.ptilo.public_private_followed_artist_management,
      accentRole: WidgetAccentRole.secondary,
      iconShape: resolvedArtistsShape,
      onCardTap: onOpenFollowingUsers,
      onOpenFullView: scope.isCompact ? null : onOpenFollowingUsers,
      editControls: editControls,
      child: scope.isAmbient
          ? Center(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  M3EShapeContainer(
                    kind: resolvedArtistsShape,
                    width: 30,
                    height: 30,
                    color: scheme.secondary,
                    child: GlyphIcon(AppGlyphs.account, fill: 1.0, size: 15, color: scheme.onSecondary),
                  ),
                  const SizedBox(height: 6),
                  Text(
                    '${uniqueArtists.length}',
                    style: Theme.of(context).textTheme.displaySmall?.copyWith(
                      fontSize: 34,
                      fontWeight: FontWeight.w900,
                      letterSpacing: -1.4,
                      color: scheme.onSecondaryContainer,
                      height: 0.96,
                    ),
                  ),
                  const SizedBox(height: 3),
                  Text(
                    t.ptilo.followed_artists,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.labelSmall?.copyWith(
                      color: scheme.onSecondaryContainer.withValues(alpha: 0.85),
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ],
              ),
            )
          : Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisAlignment: MainAxisAlignment.end,
              children: [
                Row(
                  crossAxisAlignment: CrossAxisAlignment.end,
                  children: [
                    Text(
                      '${uniqueArtists.length}',
                      style: Theme.of(context).textTheme.headlineSmall
                          ?.copyWith(
                            fontWeight: FontWeight.w800,
                            color: scheme.secondary,
                          ),
                    ),
                    const SizedBox(width: 4),
                    Text(
                      t.ptilo.positions_active,
                      style: Theme.of(context).textTheme.labelSmall
                          ?.copyWith(color: scheme.onSurfaceVariant),
                    ),
                  ],
                ),
                const SizedBox(height: 6),
                MeTinyBadge(
                  site.isExternal
                      ? '${site.displayName} 关注'
                      : t.ptilo.public_private_management,
                  scheme.secondaryContainer,
                  scheme.onSecondaryContainer,
                ),
              ],
            ),
    );
  }
}
