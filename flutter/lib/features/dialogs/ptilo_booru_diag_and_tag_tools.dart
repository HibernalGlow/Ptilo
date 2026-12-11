import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// Booru 站点诊断 + 账号校验 + Booru 下载队列管理弹窗（直连 Rust `booru.diagnose_site`、
/// `booru.verify_account`、`booru_download.list/pause/resume/cancel`）。
Future<void> showPtiloBooruDiagnosticsAndDownloadsSheet(
  BuildContext context, {
  required PtiloCoreClient client,
  String initialSiteId = 'danbooru',
  String initialBaseUrl = '',
}) {
  return VenireAdaptiveSheet.show<void>(
    context: context,
    detents: const [0.7, 0.92],
    builder: (_, _) => _PtiloBooruDiagAndDownloadsSheet(
      client: client,
      initialSiteId: initialSiteId,
      initialBaseUrl: initialBaseUrl,
    ),
  );
}

class _PtiloBooruDiagAndDownloadsSheet extends StatefulWidget {
  const _PtiloBooruDiagAndDownloadsSheet({
    required this.client,
    required this.initialSiteId,
    required this.initialBaseUrl,
  });

  final PtiloCoreClient client;
  final String initialSiteId;
  final String initialBaseUrl;

  @override
  State<_PtiloBooruDiagAndDownloadsSheet> createState() =>
      _PtiloBooruDiagAndDownloadsSheetState();
}

class _PtiloBooruDiagAndDownloadsSheetState
    extends State<_PtiloBooruDiagAndDownloadsSheet> {
  late final TextEditingController _urlCtrl;
  late String _engine;
  bool _runningDiag = false;
  bool _loadingQueue = false;
  String? _diagSummary;
  List<Map<String, Object?>> _downloads = const [];

  @override
  void initState() {
    super.initState();
    _engine = widget.initialSiteId;
    _urlCtrl = TextEditingController(text: widget.initialBaseUrl);
    _loadDownloads();
  }

  @override
  void dispose() {
    _urlCtrl.dispose();
    super.dispose();
  }

  Future<void> _runDiagnostics() async {
    setState(() {
      _runningDiag = true;
      _diagSummary = null;
    });
    try {
      final res = await widget.client.diagnoseBooruSite({
        'engine': _engine,
        'sourceId': _engine,
        'baseUrl': _urlCtrl.text.trim(),
      });
      if (!mounted) return;
      final ok = res['reachable'] == true || res['ok'] == true;
      final status = res['statusCode'] ?? res['httpStatus'] ?? '-';
      final ms = res['latencyMs'] ?? '-';
      setState(() {
        _diagSummary = ok
            ? '连通正常 · HTTP $status · 延迟 ${ms}ms'
            : '探测异常 · HTTP $status · ${res['error'] ?? res['message'] ?? '请检查代理或站点地址'}';
      });
    } catch (e) {
      if (mounted) setState(() => _diagSummary = '诊断失败：$e');
    } finally {
      if (mounted) setState(() => _runningDiag = false);
    }
  }

  Future<void> _verifyAccount() async {
    setState(() => _runningDiag = true);
    try {
      final res = await widget.client.verifyBooruAccount({
        'engine': _engine,
        'sourceId': _engine,
        'baseUrl': _urlCtrl.text.trim(),
      });
      if (!mounted) return;
      final ok = res['authenticated'] == true || res['valid'] == true;
      setState(() {
        _diagSummary = ok
            ? 'Booru 账号凭据有效 (${res['username'] ?? _engine})'
            : '未登录或凭据无效：${res['message'] ?? '游客模式可用'}';
      });
    } catch (e) {
      if (mounted) setState(() => _diagSummary = '校验失败：$e');
    } finally {
      if (mounted) setState(() => _runningDiag = false);
    }
  }

  Future<void> _loadDownloads() async {
    setState(() => _loadingQueue = true);
    try {
      final res = await widget.client.listBooruDownloads();
      final raw = res['items'] ?? res['tasks'];
      if (!mounted) return;
      setState(() {
        _downloads = raw is List
            ? [
                for (final e in raw.whereType<Map>())
                  Map<String, Object?>.from(e),
              ]
            : const [];
      });
    } catch (_) {
    } finally {
      if (mounted) setState(() => _loadingQueue = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return SafeArea(
      child: Padding(
        key: const ValueKey('ptilo_booru_diag_sheet'),
        padding: const EdgeInsets.fromLTRB(20, 8, 20, 20),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(
              'Booru 站点诊断 & 断点下载队列',
              style: Theme.of(context).textTheme.titleMedium?.copyWith(
                fontWeight: FontWeight.w800,
              ),
            ),
            const SizedBox(height: 10),
            TextField(
              controller: _urlCtrl,
              decoration: const InputDecoration(
                labelText: '站点 Base URL（留空使用引擎默认地址）',
                prefixIcon: GlyphIcon(AppGlyphs.globe),
              ),
            ),
            const SizedBox(height: 10),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                FilledButton.tonalIcon(
                  onPressed: _runningDiag ? null : _runDiagnostics,
                  icon: const GlyphIcon(AppGlyphs.networkCheck, size: 17),
                  label: Text(_runningDiag ? '检测中...' : '诊断站点连通性'),
                ),
                OutlinedButton.icon(
                  onPressed: _runningDiag ? null : _verifyAccount,
                  icon: const GlyphIcon(AppGlyphs.shield, size: 17),
                  label: const Text('校验站点凭据'),
                ),
                OutlinedButton.icon(
                  onPressed: _loadingQueue ? null : _loadDownloads,
                  icon: const GlyphIcon(AppGlyphs.refresh, size: 17),
                  label: const Text('刷新下载队列'),
                ),
              ],
            ),
            if (_diagSummary != null) ...[
              const SizedBox(height: 10),
              Container(
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: scheme.secondaryContainer.withValues(alpha: 0.6),
                  borderRadius: BorderRadius.circular(14),
                ),
                child: Text(_diagSummary!),
              ),
            ],
            const SizedBox(height: 14),
            Text(
              'Booru 断点续传队列 (${_downloads.length})',
              style: Theme.of(context).textTheme.titleSmall?.copyWith(
                fontWeight: FontWeight.w700,
              ),
            ),
            const SizedBox(height: 8),
            Expanded(
              child: _downloads.isEmpty
                  ? Center(
                      child: Text(
                        '当前无 Booru 断点下载任务',
                        style: TextStyle(color: scheme.onSurfaceVariant),
                      ),
                    )
                  : ListView.separated(
                      itemCount: _downloads.length,
                      separatorBuilder: (_, _) => const SizedBox(height: 6),
                      itemBuilder: (context, idx) {
                        final task = _downloads[idx];
                        final key = task['canonicalKey']?.toString() ?? '';
                        final state = task['state']?.toString() ?? 'PENDING';
                        return ListTile(
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(14),
                          ),
                          tileColor: scheme.surfaceContainerHigh,
                          title: Text(
                            task['title']?.toString() ?? key,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                          ),
                          subtitle: Text(
                            '${task['sourceId'] ?? _engine} · $state',
                          ),
                          trailing: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              if (state == 'PAUSED')
                                IconButton(
                                  tooltip: '继续下载',
                                  icon: const GlyphIcon(AppGlyphs.play, fill: 1.0),
                                  onPressed: () async {
                                    await widget.client.resumeBooruDownload(key);
                                    _loadDownloads();
                                  },
                                )
                              else
                                IconButton(
                                  tooltip: '暂停',
                                  icon: const GlyphIcon(AppGlyphs.pause),
                                  onPressed: () async {
                                    await widget.client.pauseBooruDownload(key);
                                    _loadDownloads();
                                  },
                                ),
                              IconButton(
                                tooltip: '取消',
                                icon: const GlyphIcon(AppGlyphs.close),
                                onPressed: () async {
                                  await widget.client.cancelBooruDownload(key);
                                  _loadDownloads();
                                },
                              ),
                            ],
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

/// Rust 标签共现分析 & 跨源标签语法映射分析弹窗（直连 `tags.cooccurrence`、`tags.map_query`、`tags.analyze_hints`）。
Future<void> showPtiloTagCooccurrenceAnalysisSheet(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required String seedTag,
  required ValueChanged<String> onSearchTag,
}) {
  return VenireAdaptiveSheet.show<void>(
    context: context,
    detents: const [0.65, 0.9],
    builder: (_, _) => _PtiloTagCooccurrenceSheet(
      controller: controller,
      seedTag: seedTag,
      onSearchTag: onSearchTag,
    ),
  );
}

class _PtiloTagCooccurrenceSheet extends StatefulWidget {
  const _PtiloTagCooccurrenceSheet({
    required this.controller,
    required this.seedTag,
    required this.onSearchTag,
  });

  final PtiloWorkspaceController controller;
  final String seedTag;
  final ValueChanged<String> onSearchTag;

  @override
  State<_PtiloTagCooccurrenceSheet> createState() =>
      _PtiloTagCooccurrenceSheetState();
}

class _PtiloTagCooccurrenceSheetState extends State<_PtiloTagCooccurrenceSheet> {
  bool _loading = true;
  String _mappedQuery = '';
  List<({String tag, int count})> _coTags = const [];
  List<String> _hints = const [];

  @override
  void initState() {
    super.initState();
    _analyze();
  }

  Future<void> _analyze() async {
    final c = widget.controller;
    final pool = [
      for (final art in c.knownArtworksPool.take(150))
        {'id': art.id, 'tags': art.tags},
    ];
    try {
      final res = await Future.wait([
        c.client
            .computeTagCooccurrence(
              anchorTag: widget.seedTag,
              artworks: pool,
              limit: 24,
            )
            .catchError((_) => const <String, Object?>{}),
        c.client
            .mapCrossSourceTagQuery(
              query: widget.seedTag,
              sourceId: 'booru',
              engineType: 'danbooru',
            )
            .catchError((_) => const <String, Object?>{}),
        c.client
            .analyzeTagHints(query: widget.seedTag)
            .catchError((_) => const <String, Object?>{}),
      ]);
      final coRaw = res[0]['items'] ?? res[0]['cooccurrences'];
      final mapped = res[1]['mappedQuery']?.toString() ?? widget.seedTag;
      final rawHints = res[2]['hints'];
      if (!mounted) return;
      setState(() {
        _mappedQuery = mapped;
        _coTags = coRaw is List
            ? [
                for (final e in coRaw.whereType<Map>())
                  if ((e['tag'] ?? e['name']) != null)
                    (
                      tag: (e['tag'] ?? e['name']).toString(),
                      count: (e['count'] as num?)?.toInt() ?? 1,
                    ),
              ]
            : const [];
        _hints = rawHints is List
            ? rawHints.map((e) => e.toString()).toList(growable: false)
            : const [];
        _loading = false;
      });
    } catch (_) {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return SafeArea(
      child: Padding(
        key: const ValueKey('ptilo_tag_cooccurrence_sheet'),
        padding: const EdgeInsets.fromLTRB(20, 8, 20, 20),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              '标签共现与跨源映射：#${widget.seedTag}',
              style: Theme.of(context).textTheme.titleMedium?.copyWith(
                fontWeight: FontWeight.w800,
              ),
            ),
            const SizedBox(height: 8),
            if (_mappedQuery.isNotEmpty)
              Chip(
                avatar: const GlyphIcon(AppGlyphs.translate, size: 16),
                label: Text('Booru 映射表达式：$_mappedQuery'),
              ),
            if (_hints.isNotEmpty) ...[
              const SizedBox(height: 6),
              Text(
                _hints.join(' · '),
                style: Theme.of(context).textTheme.bodySmall?.copyWith(
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ],
            const SizedBox(height: 12),
            if (_loading)
              const Center(
                child: Padding(
                  padding: EdgeInsets.all(24),
                  child: SizedBox(
                    width: 28,
                    height: 28,
                    child: LoadingIndicatorM3E(),
                  ),
                ),
              )
            else if (_coTags.isEmpty)
              Text(
                '当前本地作品池中暂无更多共现标签',
                style: TextStyle(color: scheme.onSurfaceVariant),
              )
            else
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  for (final item in _coTags)
                    ActionChip(
                      label: Text('#${item.tag} (${item.count})'),
                      onPressed: () {
                        Navigator.of(context).pop();
                        widget.onSearchTag('${widget.seedTag} ${item.tag}');
                      },
                    ),
                ],
              ),
          ],
        ),
      ),
    );
  }
}
