import 'package:flutter/material.dart';

import '../../core/ptilo_async_image.dart';
import '../detail/translation/ptilo_detail_translation_scope.dart';
import '../search/ptilo_search_translation_scope.dart';

import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// Rust 离线操作补发队列 + 磁盘图片缓存 LRU 管理 + API 响应缓存控制面板。
/// 完整对接 `offline_queue.*`、`media.cache_stats/clear/prune` 与 `cache.stats/clear`。
class PtiloOfflineAndCachePanel extends StatefulWidget {
  const PtiloOfflineAndCachePanel({super.key, required this.client});

  final PtiloCoreClient client;

  @override
  State<PtiloOfflineAndCachePanel> createState() =>
      _PtiloOfflineAndCachePanelState();
}

class _PtiloOfflineAndCachePanelState extends State<PtiloOfflineAndCachePanel> {
  bool _loading = false;
  bool _flushing = false;
  int _pendingOfflineCount = 0;
  int _diskFileCount = 0;
  int _diskTotalBytes = 0;
  int _apiCacheEntries = 0;
  String? _statusMessage;

  @override
  void initState() {
    super.initState();
    _refreshStats();
  }

  Future<void> _refreshStats() async {
    if (_loading) return;
    setState(() => _loading = true);
    try {
      final results = await Future.wait([
        widget.client.listOfflineActionsRust().catchError(
          (_) => const <String, Object?>{},
        ),
        widget.client.getImageCacheStatsRust().catchError(
          (_) => const <String, Object?>{},
        ),
        widget.client.getResponseCacheStatsRust().catchError(
          (_) => const <String, Object?>{},
        ),
        widget.client
            .getImageCacheStatsRust(
              cacheDir: PtiloImageCacheCoordinator.externalDirectory,
            )
            .catchError((_) => const <String, Object?>{}),
      ]);
      final offline = results[0];
      final disk = results[1];
      final apiCache = results[2];
      final offlineItems = offline['items'];
      if (!mounted) return;
      setState(() {
        _pendingOfflineCount = offlineItems is List
            ? offlineItems.length
            : ((offline['count'] as num?)?.toInt() ?? 0);
        int total(String field) =>
            ((disk[field] as num?)?.toInt() ?? 0) +
            ((results[3][field] as num?)?.toInt() ?? 0);
        _diskFileCount = total('fileCount');
        _diskTotalBytes = total('totalBytes');
        _apiCacheEntries =
            (apiCache['entries'] as num?)?.toInt() ??
            (apiCache['size'] as num?)?.toInt() ??
            0;
      });
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _flushOfflineQueue() async {
    if (_flushing) return;
    setState(() => _flushing = true);
    try {
      final res = await widget.client.flushOfflineActionsRust();
      final ok = (res['succeeded'] as num?)?.toInt() ?? 0;
      final fail = (res['failed'] as num?)?.toInt() ?? 0;
      if (mounted) {
        setState(() {
          _statusMessage = '离线队列补发完成：成功 $ok 条，失败 $fail 条';
        });
      }
      await _refreshStats();
    } catch (e) {
      if (mounted) setState(() => _statusMessage = '补发失败：$e');
    } finally {
      if (mounted) setState(() => _flushing = false);
    }
  }

  Future<void> _pruneDiskCache() async {
    try {
      final res = await widget.client.pruneImageCacheRust(
        maxBytes: 512 * 1024 * 1024,
      );
      final external = await widget.client.pruneImageCacheRust(
        cacheDir: PtiloImageCacheCoordinator.externalDirectory,
        maxBytes: 512 * 1024 * 1024,
      );
      PtiloImageCacheCoordinator.instance.clearPaths();
      final removed =
          ((res['removedFiles'] as num?)?.toInt() ?? 0) +
          ((external['removedFiles'] as num?)?.toInt() ?? 0);
      if (mounted) {
        setState(() => _statusMessage = 'LRU 缓存裁剪完成，清理了 $removed 个旧文件');
      }
      await _refreshStats();
    } catch (e) {
      if (mounted) setState(() => _statusMessage = '裁剪失败：$e');
    }
  }

  Future<void> _clearAllCaches() async {
    try {
      PtiloDetailTranslationScope.clearCache(widget.client);
      PtiloSearchDictionaryCache.clearCache(widget.client);
      PtiloImageCacheCoordinator.instance.clearPaths();
      await Future.wait([
        widget.client.clearImageCacheRust(),
        widget.client.clearImageCacheRust(
          cacheDir: PtiloImageCacheCoordinator.externalDirectory,
        ),
        widget.client.clearResponseCacheRust(),
      ]);
      if (mounted) {
        setState(() => _statusMessage = '已清空图片磁盘缓存与 API 内存响应缓存');
      }
      await _refreshStats();
    } catch (e) {
      if (mounted) setState(() => _statusMessage = '清理失败：$e');
    }
  }

  String _formatBytes(int bytes) {
    if (bytes < 1024) return '$bytes B';
    if (bytes < 1024 * 1024) return '${(bytes / 1024).toStringAsFixed(1)} KB';
    return '${(bytes / (1024 * 1024)).toStringAsFixed(1)} MB';
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return M3ECard(
      key: const ValueKey('ptilo_offline_and_cache_panel'),
      variant: M3ECardVariant.filled,
      color: scheme.surfaceContainerLow,
      borderRadius: BorderRadius.circular(22),
      elevation: 0,
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              GlyphIcon(AppGlyphs.storage, color: scheme.primary, size: 20),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  '离线补发队列 & Rust 缓存管线',
                  style: Theme.of(context).textTheme.titleSmall
                      ?.copyWith(fontWeight: FontWeight.w800),
                ),
              ),
              IconButton(
                tooltip: '刷新状态',
                onPressed: _loading ? null : _refreshStats,
                icon: _loading
                    ? const SizedBox(
                        width: 16,
                        height: 16,
                        child: LoadingIndicatorM3E(),
                      )
                    : const GlyphIcon(AppGlyphs.refresh, size: 19),
              ),
            ],
          ),
          const SizedBox(height: 10),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              Chip(
                avatar: const GlyphIcon(AppGlyphs.wifiOff, size: 16),
                label: Text('待补发离线操作：$_pendingOfflineCount 条'),
              ),
              Chip(
                avatar: const GlyphIcon(AppGlyphs.photos, size: 16),
                label: Text(
                  '图片磁盘缓存：$_diskFileCount 文件 · ${_formatBytes(_diskTotalBytes)}',
                ),
              ),
              Chip(
                avatar: const GlyphIcon(AppGlyphs.bolt, size: 16),
                label: Text('API 响应缓存：$_apiCacheEntries 项'),
              ),
            ],
          ),
          const SizedBox(height: 12),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              FilledButton.tonalIcon(
                key: const ValueKey('ptilo_offline_flush_btn'),
                onPressed: _flushing ? null : _flushOfflineQueue,
                icon: const GlyphIcon(AppGlyphs.sync, size: 17),
                label: Text(_flushing ? '补发中...' : '立即补发离线队列'),
              ),
              OutlinedButton.icon(
                key: const ValueKey('ptilo_cache_prune_btn'),
                onPressed: _pruneDiskCache,
                icon: const GlyphIcon(AppGlyphs.wand, size: 17),
                label: const Text('LRU 裁剪至 512MB'),
              ),
              OutlinedButton.icon(
                key: const ValueKey('ptilo_cache_clear_btn'),
                onPressed: _clearAllCaches,
                icon: const GlyphIcon(AppGlyphs.clearAll, size: 17),
                label: const Text('清空全部缓存'),
              ),
            ],
          ),
          if (_statusMessage != null) ...[
            const SizedBox(height: 10),
            Text(
              _statusMessage!,
              style: Theme.of(context).textTheme.bodySmall?.copyWith(
                color: scheme.primary,
                fontWeight: FontWeight.w600,
              ),
            ),
          ],
        ],
      ),
    );
  }
}

/// 1:1 复刻 CMP `PtiloReadingSyncSettings.kt`：
/// 展示 Rust `reader_progress.list` 与 `feed_progress.list` 断点记录，并支持一键触发云同步与清空断点。
class PtiloReadingSyncCard extends StatefulWidget {
  const PtiloReadingSyncCard({super.key, required this.controller});

  final PtiloWorkspaceController controller;

  @override
  State<PtiloReadingSyncCard> createState() => _PtiloReadingSyncCardState();
}

class _PtiloReadingSyncCardState extends State<PtiloReadingSyncCard> {
  List<Map<String, Object?>> _readerItems = const [];
  int _feedCheckpointCount = 0;
  bool _loading = false;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    if (_loading) return;
    setState(() => _loading = true);
    try {
      final aid = widget.controller.activeAccountId;
      final readerResp = await widget.controller.client.transport.invoke(
        'reader_progress.list',
        {'accountId': aid},
      );
      final feedResp = await widget.controller.client.transport.invoke(
        'feed_progress.list',
        {'accountId': aid},
      );
      final rawReader = readerResp.result is Map
          ? (readerResp.result as Map)['data']
          : readerResp.result;
      final rawFeed = feedResp.result is Map
          ? (feedResp.result as Map)['data']
          : feedResp.result;
      if (!mounted) return;
      setState(() {
        _readerItems = rawReader is List
            ? [
                for (final e in rawReader.whereType<Map>())
                  Map<String, Object?>.from(e),
              ]
            : const [];
        _feedCheckpointCount = rawFeed is List
            ? rawFeed.length
            : (rawFeed is Map && rawFeed['items'] is List
                  ? (rawFeed['items'] as List).length
                  : 0);
      });
    } catch (_) {
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return M3ECard(
      key: const ValueKey('ptilo_reading_sync_card'),
      variant: M3ECardVariant.filled,
      color: scheme.surfaceContainerLow,
      borderRadius: BorderRadius.circular(22),
      elevation: 0,
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              GlyphIcon(
                AppGlyphs.openBook,
                fill: 1.0,
                color: scheme.primary,
                size: 20,
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  '阅读进度 & 信息流断点云同步',
                  style: Theme.of(context).textTheme.titleSmall
                      ?.copyWith(fontWeight: FontWeight.w800),
                ),
              ),
              IconButton(
                tooltip: '刷新进度记录',
                onPressed: _loading ? null : _load,
                icon: const GlyphIcon(AppGlyphs.refresh, size: 19),
              ),
            ],
          ),
          const SizedBox(height: 8),
          Text(
            '已记录 ${_readerItems.length} 篇小说/漫画阅读断点 · $_feedCheckpointCount 条信息流进度锚点',
            style: Theme.of(context).textTheme.bodySmall
                ?.copyWith(color: scheme.onSurfaceVariant),
          ),
          if (_readerItems.isNotEmpty) ...[
            const SizedBox(height: 10),
            for (final item in _readerItems.take(4))
              Padding(
                padding: const EdgeInsets.only(bottom: 4),
                child: Row(
                  children: [
                    const VenireAutoGlyphIcon.fromIconData(
                      Icons.bookmark_outline_rounded,
                      size: 15,
                    ),
                    const SizedBox(width: 6),
                    Expanded(
                      child: Text(
                        item['workKey']?.toString() ?? '',
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: Theme.of(context).textTheme.labelMedium,
                      ),
                    ),
                    Text(
                      '第 ${((item['position'] as num?)?.toInt() ?? 0) + 1}/${(item['total'] as num?)?.toInt() ?? 1} 页',
                      style: Theme.of(context).textTheme.labelSmall
                          ?.copyWith(color: scheme.primary),
                    ),
                  ],
                ),
              ),
          ],
          const SizedBox(height: 10),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              FilledButton.tonalIcon(
                key: const ValueKey('ptilo_reading_sync_now_btn'),
                onPressed: () async {
                  await widget.controller.triggerCloudSync();
                  await _load();
                },
                icon: const GlyphIcon(AppGlyphs.cloudSync, size: 17),
                label: const Text('立即双向同步进度'),
              ),
              OutlinedButton.icon(
                key: const ValueKey('ptilo_reading_progress_clear_btn'),
                onPressed: _readerItems.isEmpty
                    ? null
                    : () async {
                        await widget.controller.client.clearReaderProgress(
                          accountId: widget.controller.activeAccountId,
                        );
                        await _load();
                      },
                icon: const GlyphIcon(AppGlyphs.clearAll, size: 17),
                label: const Text('清空阅读断点'),
              ),
              OutlinedButton.icon(
                key: const ValueKey('ptilo_import_room_legacy_btn'),
                onPressed: () async {
                  final ctrl = TextEditingController();
                  final dbPath = await showVenireDialog<String>(
                    context: context,
                    icon: Icons.drive_file_move_outlined,
                    title: '导入旧版 Ptilo Room 数据库',
                    builder: (_) => TextField(
                      controller: ctrl,
                      decoration: const InputDecoration(
                        labelText: '旧版 SQLite/Room 数据库文件路径',
                        hintText: '/path/to/ptilo_database.db',
                      ),
                    ),
                    actionsBuilder: (ctx) => [
                      TextButton(
                        onPressed: () => Navigator.of(ctx).pop(),
                        child: const Text('取消'),
                      ),
                      FilledButton(
                        onPressed: () =>
                            Navigator.of(ctx).pop(ctrl.text.trim()),
                        child: const Text('开始导入'),
                      ),
                    ],
                  );
                  ctrl.dispose();
                  if (dbPath == null || dbPath.isEmpty || !context.mounted) {
                    return;
                  }
                  try {
                    await widget.controller.client.transport.invoke(
                      'storage.import_room_legacy',
                      {'sourceDbPath': dbPath},
                    );
                    if (!context.mounted) return;
                    VenireToast.show(
                      context,
                      '已导入旧版 Room 数据库记录',
                      tone: VenireTone.success,
                    );
                    await _load();
                  } catch (e) {
                    if (!context.mounted) return;
                    VenireToast.show(
                      context,
                      '导入失败：$e',
                      tone: VenireTone.error,
                    );
                  }
                },
                icon: const GlyphIcon(AppGlyphs.folderCopy, size: 17),
                label: const Text('导入旧版 Room 库'),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
