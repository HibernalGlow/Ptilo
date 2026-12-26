import 'package:file_selector/file_selector.dart';
import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/downloads/ptilo_download_history_widgets.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_sources_mixin.dart';

/// 自适应弹出桌面端 Dialog / 移动端 BottomSheet 批量下载管理器（模板规划 + SQLite 断点续传队列）。
/// 全部路径模板净化、冲突策略与并发下载执行均由 Rust `booru_download.*` 负责。
Future<void> showPtiloBulkDownloadManager(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  List<PtiloArtworkItem> seedArtworks = const [],
  String? initialSourceId,
}) {
  final isDesktop = MediaQuery.sizeOf(context).width >= 760;
  final panel = PtiloBulkDownloadManagerPanel(
    controller: controller,
    seedArtworks: seedArtworks,
    initialSourceId: initialSourceId,
    isSheet: !isDesktop,
  );
  if (isDesktop) {
    return showVenireOverlay<void>(
      context: context,
      builder: (_) => Dialog(
        shape: VenireShapes.islandShape,
        clipBehavior: Clip.antiAlias,
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 760, maxHeight: 720),
          child: panel,
        ),
      ),
    );
  }
  return VenireAdaptiveSheet.show<void>(
    context: context,
    fitsContent: false,
    builder: (_, _) => panel,
  );
}

class PtiloBulkDownloadManagerPanel extends StatefulWidget {
  const PtiloBulkDownloadManagerPanel({
    super.key,
    required this.controller,
    this.seedArtworks = const [],
    this.initialSourceId,
    this.isSheet = false,
  });

  final PtiloWorkspaceController controller;
  final List<PtiloArtworkItem> seedArtworks;
  final String? initialSourceId;
  final bool isSheet;

  @override
  State<PtiloBulkDownloadManagerPanel> createState() =>
      _PtiloBulkDownloadManagerPanelState();
}

class _PtiloBulkDownloadManagerPanelState
    extends State<PtiloBulkDownloadManagerPanel> {
  late int _tabIndex;
  final TextEditingController _rootDirCtrl = TextEditingController();
  final TextEditingController _templateCtrl = TextEditingController(
    text: '{source}/{artist}_{id}.{ext}',
  );

  String _conflictPolicy = 'skip';
  int _concurrency = 3;
  bool _planning = false;
  bool _executing = false;
  bool _loadingQueue = false;
  String _queueStateFilter = 'ALL';
  String? _statusMessage;
  bool _statusIsError = false;

  Map<String, Object?>? _planResult;
  List<Map<String, Object?>> _queueTasks = const [];

  static const _templatePresets = [
    ('{source}/{artist}_{id}.{ext}', '按站点/画师'),
    ('{source}/{rating}/{id}.{ext}', '按站点/分级'),
    ('{artist}/{title}_{id}.{ext}', '按画师目录'),
    ('{source}/{md5}.{ext}', '按 MD5 去重'),
  ];

  @override
  void initState() {
    super.initState();
    _tabIndex = widget.seedArtworks.isNotEmpty ? 0 : 1;
    if (widget.controller.defaultDownloadDir.isNotEmpty) {
      _rootDirCtrl.text = widget.controller.defaultDownloadDir;
    }
    _initDefaultDirAndLoad();
  }

  Future<void> _initDefaultDirAndLoad() async {
    final resolved = await widget.controller.resolveDownloadDirectory();
    if (mounted && _rootDirCtrl.text.trim().isEmpty && resolved.isNotEmpty) {
      setState(() => _rootDirCtrl.text = resolved);
    }
    if (widget.seedArtworks.isNotEmpty) {
      await _runPlan();
    }
    await _refreshQueue();
  }

  @override
  void dispose() {
    _rootDirCtrl.dispose();
    _templateCtrl.dispose();
    super.dispose();
  }

  Future<void> _pickRootDirectory() async {
    try {
      final path = await getDirectoryPath(confirmButtonText: '选择下载目录');
      if (path != null && path.trim().isNotEmpty && mounted) {
        setState(() => _rootDirCtrl.text = path.trim());
        if (widget.seedArtworks.isNotEmpty) {
          await _runPlan();
        }
      }
    } catch (_) {}
  }

  Future<void> _runPlan() async {
    if (widget.seedArtworks.isEmpty) return;
    setState(() {
      _planning = true;
      _statusMessage = null;
      _statusIsError = false;
    });
    try {
      final res = await widget.controller.planExternalBulkDownload(
        artworks: widget.seedArtworks,
        rootDir: _rootDirCtrl.text.trim(),
        template: _templateCtrl.text.trim(),
        conflictPolicy: _conflictPolicy,
      );
      if (!mounted) return;
      setState(() {
        _planResult = res;
        _planning = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _planning = false;
        _statusMessage = '路径规划失败：$e';
        _statusIsError = true;
      });
    }
  }

  Future<void> _executeBatch({bool useSeedItems = true}) async {
    setState(() {
      _executing = true;
      _statusMessage = null;
      _statusIsError = false;
    });
    try {
      final res = await widget.controller.client.executeBulkDownloadBatchRust(
        items: useSeedItems ? await widget.controller.externalDownloadItems(widget.seedArtworks) : null,
        sourceId: widget.initialSourceId,
        rootDir: _rootDirCtrl.text.trim(),
        template: _templateCtrl.text.trim(),
        conflictPolicy: _conflictPolicy,
        concurrency: _concurrency,
      );
      await _refreshQueue();
      if (widget.controller.stateStore.revision > 0) {
        try {
          await widget.controller.stateStore.hydrate();
        } catch (_) {}
      }
      if (!mounted) return;
      final completed = (res['completed'] as num?)?.toInt() ?? 0;
      final skipped = (res['skipped'] as num?)?.toInt() ?? 0;
      final failed = (res['failed'] as num?)?.toInt() ?? 0;
      setState(() {
        _executing = false;
        _statusMessage = '批次执行完成：成功 $completed · 跳过 $skipped · 失败 $failed';
        _statusIsError = failed > 0 && completed == 0;
        _tabIndex = 1;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _executing = false;
        _statusMessage = '批量下载执行失败：$e';
        _statusIsError = true;
      });
    }
  }

  Future<void> _refreshQueue() async {
    setState(() => _loadingQueue = true);
    try {
      final resp = await widget.controller.client.transport.invoke(
        'booru_download.list',
        {if (_queueStateFilter != 'ALL') 'state': _queueStateFilter},
      );
      if (!mounted) return;
      final result = resp.result;
      final data = result is Map ? (result['data'] ?? result) : null;
      final rawItems = data is Map ? data['items'] : null;
      final parsed = <Map<String, Object?>>[
        if (rawItems is List)
          for (final item in rawItems)
            if (item is Map) item.cast<String, Object?>(),
      ];
      setState(() {
        _queueTasks = parsed;
        _loadingQueue = false;
      });
      await widget.controller.refreshDownloadTasks();
    } catch (_) {
      if (mounted) setState(() => _loadingQueue = false);
    }
  }

  Future<void> _invokeQueueAction(String method, String canonicalKey) async {
    try {
      await widget.controller.client.transport.invoke(method, {
        'canonicalKey': canonicalKey,
      });
      if (widget.controller.stateStore.revision > 0) {
        try {
          if (method == 'booru_download.pause') {
            await widget.controller.stateStore.pauseDownload(canonicalKey);
          } else if (method == 'booru_download.resume') {
            await widget.controller.stateStore.resumeDownload(canonicalKey);
          } else if (method == 'booru_download.cancel') {
            await widget.controller.stateStore.cancelDownload(canonicalKey);
          }
        } catch (_) {}
      }
      await _refreshQueue();
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _statusMessage = '队列操作失败：$e';
        _statusIsError = true;
      });
    }
  }

  int get _completedQueueCount => _queueTasks
      .where((t) => '${t['state'] ?? ''}'.toUpperCase() == 'COMPLETED')
      .length;

  Future<void> _clearCompleted() async {
    final completedCount = _completedQueueCount;
    if (completedCount <= 0) return;
    await confirmPtiloClearCompletedDownloads(
      context,
      completedCount: completedCount,
      onConfirmed: () async {
        try {
          await widget.controller.client.transport.invoke(
            'booru_download.clear_completed',
          );
          await _refreshQueue();
          await widget.controller.refreshDownloadHistory();
          return completedCount;
        } catch (e) {
          if (mounted) {
            setState(() {
              _statusMessage = '队列操作失败：$e';
              _statusIsError = true;
            });
          }
          return 0;
        }
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    return Column(
      key: const ValueKey('ptilo_bulk_download_manager_panel'),
      children: [
        Padding(
          padding: EdgeInsets.fromLTRB(20, widget.isSheet ? 4 : 16, 12, 8),
          child: Row(
            children: [
              GlyphIcon(AppGlyphs.downloading, color: scheme.primary),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      '批量下载管理器（Rust Range 续传）',
                      style: textTheme.titleMedium?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    Text(
                      '支持路径模板净化、冲突策略与持久化队列调度',
                      style: textTheme.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
              if (!widget.isSheet)
                IconButton(
                  onPressed: () => Navigator.of(context).pop(),
                  icon: const GlyphIcon(AppGlyphs.close),
                ),
            ],
          ),
        ),
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 0, 16, 8),
          child: ConnectedButtonGroup.singleSelect<int>(
            selected: _tabIndex,
            size: ConnectedButtonSize.s,
            equalWidth: true,
            options: [
              ConnectedButtonOption(
                value: 0,
                icon: const GlyphIcon(AppGlyphs.split),
                label: Text(
                  '批量规划 (${widget.seedArtworks.length})',
                  key: const ValueKey('ptilo_bulk_tab_planner'),
                ),
              ),
              ConnectedButtonOption(
                value: 1,
                icon: const GlyphIcon(AppGlyphs.layoutList),
                label: Text(
                  '下载队列 (${_queueTasks.length})',
                  key: const ValueKey('ptilo_bulk_tab_queue'),
                ),
              ),
            ],
            onChanged: (next) => setState(() => _tabIndex = next),
          ),
        ),
        if (_statusMessage != null)
          Padding(
            key: const ValueKey('ptilo_bulk_status_banner'),
            padding: const EdgeInsets.fromLTRB(16, 4, 16, 0),
            child: VenireStatusBanner(
              title: _statusMessage!,
              tone: _statusIsError ? VenireTone.error : VenireTone.success,
            ),
          ),
        Expanded(
          child: _tabIndex == 0
              ? _buildPlannerTab(context)
              : _buildQueueTab(context),
        ),
      ],
    );
  }

  Widget _buildPlannerTab(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final summary = _planResult?['summary'] is Map
        ? (_planResult!['summary'] as Map).cast<String, Object?>()
        : null;
    final plannedItems = [
      if (_planResult?['items'] is List)
        for (final it in _planResult!['items'] as List)
          if (it is Map) it.cast<String, Object?>(),
    ];

    return Column(
      children: [
        Expanded(
          child: ListView(
            padding: const EdgeInsets.fromLTRB(20, 14, 20, 16),
            children: [
              Row(
                children: [
                  Expanded(
                    child: TextField(
                      key: const ValueKey('ptilo_bulk_root_dir_field'),
                      controller: _rootDirCtrl,
                      decoration: const InputDecoration(
                        labelText: '保存根目录',
                        isDense: true,
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  FilledButton.tonalIcon(
                    onPressed: _pickRootDirectory,
                    icon: const GlyphIcon(AppGlyphs.folder, size: 18),
                    label: const Text('浏览'),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              TextField(
                key: const ValueKey('ptilo_bulk_template_field'),
                controller: _templateCtrl,
                decoration: const InputDecoration(
                  labelText: '文件名模板（变量：{source} {artist} {id} {md5} {rating} {title} {ext}）',
                  isDense: true,
                ),
              ),
              const SizedBox(height: 8),
              Wrap(
                spacing: 6,
                runSpacing: 6,
                children: [
                  for (final preset in _templatePresets)
                    ActionChip(
                      label: Text(preset.$2),
                      onPressed: () {
                        setState(() => _templateCtrl.text = preset.$1);
                        _runPlan();
                      },
                    ),
                ],
              ),
              const SizedBox(height: 12),
              Wrap(
                spacing: 12,
                runSpacing: 8,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: [
                  ConnectedButtonGroup.singleSelect<String>(
                    key: const ValueKey('ptilo_bulk_conflict_segmented'),
                    size: ConnectedButtonSize.s,
                    selected: _conflictPolicy,
                    options: const [
                      ConnectedButtonOption(
                        value: 'skip',
                        label: Text('跳过已存在'),
                      ),
                      ConnectedButtonOption(
                        value: 'rename',
                        label: Text('自动重命名'),
                      ),
                      ConnectedButtonOption(
                        value: 'overwrite',
                        label: Text('覆盖'),
                      ),
                    ],
                    onChanged: (next) {
                      setState(() => _conflictPolicy = next);
                      _runPlan();
                    },
                  ),
                  Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Text('并发：', style: textTheme.labelMedium),
                      const SizedBox(width: 4),
                      ConnectedButtonGroup.singleSelect<int>(
                        size: ConnectedButtonSize.xs,
                        selected: _concurrency,
                        options: [
                          for (final n in const [1, 2, 3, 4, 6])
                            ConnectedButtonOption(value: n, label: Text('$n')),
                        ],
                        onChanged: (next) =>
                            setState(() => _concurrency = next),
                      ),
                    ],
                  ),
                ],
              ),
              if (summary != null) ...[
                const SizedBox(height: 12),
                Wrap(
                  key: const ValueKey('ptilo_bulk_plan_summary'),
                  spacing: 8,
                  runSpacing: 6,
                  children: [
                    VenireBadge(label: '总计 ${summary['total'] ?? 0}'),
                    VenireBadge(
                      label: '待下载 ${summary['toDownload'] ?? 0}',
                      tone: VenireTone.success,
                    ),
                    VenireBadge(label: '跳过 ${summary['skipped'] ?? 0}'),
                    VenireBadge(label: '重命名 ${summary['renamed'] ?? 0}'),
                  ],
                ),
              ],
              const SizedBox(height: 10),
              if (widget.seedArtworks.isEmpty)
                Padding(
                  padding: const EdgeInsets.symmetric(vertical: 24),
                  child: Center(
                    child: Text(
                      '当前搜索结果为空，可切换至“下载队列”管理既有任务',
                      style: textTheme.bodyMedium?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ),
                )
              else if (_planning)
                const Padding(
                  padding: EdgeInsets.all(24),
                  child: Center(
                    child: SizedBox(
                      width: 28,
                      height: 28,
                      child: LoadingIndicatorM3E(),
                    ),
                  ),
                )
              else
                for (final item in plannedItems.take(24))
                  ListTile(
                    dense: true,
                    contentPadding: EdgeInsets.zero,
                    leading: VenireAutoGlyphIcon.fromIconData(item['action'] == 'skip'
                          ? Icons.skip_next_rounded
                          : Icons.file_download_outlined, size: 18),
                    title: Text(
                      '${item['destFilePath'] ?? ''}',
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                    ),
                    subtitle: Text(
                      '${item['sourceId']} #${item['nativeId']} · ${item['action']}',
                      style: textTheme.bodySmall,
                    ),
                  ),
            ],
          ),
        ),
        const VenireDivider(height: 1),
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 10, 16, 12),
          child: Row(
            children: [
              OutlinedButton.icon(
                key: const ValueKey('ptilo_bulk_replan_btn'),
                onPressed: _planning || widget.seedArtworks.isEmpty
                    ? null
                    : _runPlan,
                icon: const GlyphIcon(AppGlyphs.eye, size: 18),
                label: const Text('刷新路径预览'),
              ),
              const Spacer(),
              FilledButton.icon(
                key: const ValueKey('ptilo_bulk_execute_btn'),
                onPressed: _executing || widget.seedArtworks.isEmpty
                    ? null
                    : () => _executeBatch(useSeedItems: true),
                icon: const GlyphIcon(AppGlyphs.downloadDone, fill: 1.0, size: 18),
                label: Text(_executing ? '正在批量下载...' : '开始批量下载'),
              ),
            ],
          ),
        ),
      ],
    );
  }

  Widget _buildQueueTab(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 10, 16, 6),
          child: SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: Row(
              children: [
                for (final st in const [
                  ('ALL', '全部'),
                  ('QUEUED', '排队中'),
                  ('RUNNING', '下载中'),
                  ('PAUSED', '已暂停'),
                  ('COMPLETED', '已完成'),
                  ('FAILED', '失败'),
                ])
                  Padding(
                    padding: const EdgeInsets.only(right: 6),
                    child: VenireAnimatedPill(
                      label: st.$2,
                      selected: _queueStateFilter == st.$1,
                      onTap: () {
                        setState(() => _queueStateFilter = st.$1);
                        _refreshQueue();
                      },
                    ),
                  ),
              ],
            ),
          ),
        ),
        Expanded(
          child: _loadingQueue
              ? const Center(
                  child: SizedBox(
                    width: 28,
                    height: 28,
                    child: LoadingIndicatorM3E(),
                  ),
                )
              : _queueTasks.isEmpty
              ? Center(
                  child: Text(
                    '暂无匹配状态的下载任务',
                    style: textTheme.bodyMedium?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                )
              : ListView.separated(
                  padding: const EdgeInsets.fromLTRB(16, 6, 16, 16),
                  itemCount: _queueTasks.length,
                  separatorBuilder: (_, _) => const SizedBox(height: 8),
                  itemBuilder: (context, idx) {
                    final task = _queueTasks[idx];
                    final key = '${task['canonicalKey'] ?? ''}';
                    final state = '${task['state'] ?? 'QUEUED'}';
                    final progress =
                        (task['progressFraction'] as num?)?.toDouble() ?? 0.0;
                    final title = '${task['title'] ?? ''}'.isNotEmpty
                        ? '${task['title']}'
                        : key;
                    final err = task['errorMessage'] as String?;
                    return M3ECard(
                      variant: M3ECardVariant.filled,
                      color: scheme.surfaceContainerLow,
                      padding: const EdgeInsets.all(12),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            children: [
                              Expanded(
                                child: Text(
                                  title,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: textTheme.titleSmall?.copyWith(
                                    fontWeight: FontWeight.w600,
                                  ),
                                ),
                              ),
                              const SizedBox(width: 8),
                              Text(
                                state,
                                style: textTheme.labelSmall?.copyWith(
                                  color: state == 'FAILED'
                                      ? scheme.error
                                      : scheme.primary,
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 4),
                          Text(
                            '${task['destFilePath'] ?? ''}',
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: textTheme.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                          if (state == 'RUNNING' || state == 'PAUSED') ...[
                            const SizedBox(height: 6),
                            M3EProgressIndicator.linear(value: progress),
                          ],
                          if (err != null && err.isNotEmpty) ...[
                            const SizedBox(height: 4),
                            Text(
                              err,
                              style: textTheme.bodySmall?.copyWith(
                                color: scheme.error,
                              ),
                            ),
                          ],
                          const SizedBox(height: 6),
                          Row(
                            mainAxisAlignment: MainAxisAlignment.end,
                            children: [
                              if (state == 'QUEUED' || state == 'RUNNING')
                                TextButton(
                                  onPressed: () => _invokeQueueAction(
                                    'booru_download.pause',
                                    key,
                                  ),
                                  child: const Text('暂停'),
                                ),
                              if (state == 'PAUSED' || state == 'FAILED')
                                TextButton(
                                  onPressed: () => _invokeQueueAction(
                                    'booru_download.resume',
                                    key,
                                  ),
                                  child: const Text('续传'),
                                ),
                              if (state != 'COMPLETED' && state != 'CANCELLED')
                                TextButton(
                                  onPressed: () => _invokeQueueAction(
                                    'booru_download.cancel',
                                    key,
                                  ),
                                  child: const Text('取消'),
                                ),
                            ],
                          ),
                        ],
                      ),
                    );
                  },
                ),
        ),
        const VenireDivider(height: 1),
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 10, 16, 12),
          child: Row(
            children: [
              TextButton.icon(
                key: const ValueKey('ptilo_bulk_clear_completed_btn'),
                onPressed: _completedQueueCount > 0 ? _clearCompleted : null,
                icon: const GlyphIcon(AppGlyphs.broom, size: 18),
                label: Text(t.ptilo.download_center_clear_completed),
              ),
              const Spacer(),
              OutlinedButton.icon(
                onPressed: _refreshQueue,
                icon: const GlyphIcon(AppGlyphs.refresh, size: 18),
                label: const Text('刷新'),
              ),
              const SizedBox(width: 8),
              FilledButton.icon(
                key: const ValueKey('ptilo_bulk_run_queued_btn'),
                onPressed: _executing
                    ? null
                    : () => _executeBatch(useSeedItems: false),
                icon: const GlyphIcon(AppGlyphs.play, fill: 1.0, size: 18),
                label: const Text('执行排队批次'),
              ),
            ],
          ),
        ),
      ],
    );
  }
}
