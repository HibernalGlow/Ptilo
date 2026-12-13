part of 'ptilo_me_content_widgets.dart';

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
          onOpenFullView: widget.scope.isCompact
              ? null
              : widget.onOpenDownloads,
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
                      child: GlyphIcon(
                        AppGlyphs.downloadDone,
                        fill: 1.0,
                        size: 16,
                        color: scheme.onTertiary,
                      ),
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
                  Expanded(
                    child: SingleChildScrollView(
                      scrollDirection: Axis.horizontal,
                      child: Row(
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
                        ],
                      ),
                    ),
                  ),
                  const SizedBox(width: 4),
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
                      icon: const GlyphIcon(
                        AppGlyphs.folder,
                        fill: 1.0,
                        size: 13,
                      ),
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
