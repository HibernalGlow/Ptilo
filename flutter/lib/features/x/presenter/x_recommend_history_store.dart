import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import '../../../core/ptilo_async_image.dart';
import '../../../core/ptilo_x_client.dart';
import '../../settings/ptilo_settings_store.dart';

const String kXRecommendHistoryKey = 'x.recommend.history.v1';

@immutable
class XRecommendHistoryBatch {
  const XRecommendHistoryBatch({
    required this.id,
    required this.accountId,
    required this.tabId,
    required this.tabTitle,
    required this.fetchedAtMs,
    required this.items,
    this.nextCursor,
  });

  final String id;
  final String accountId;
  final String tabId;
  final String tabTitle;
  final int fetchedAtMs;
  final List<PtiloXPayload> items;
  final String? nextCursor;

  XRecommendHistoryBatch copyWith({
    int? fetchedAtMs,
    List<PtiloXPayload>? items,
    String? nextCursor,
  }) => XRecommendHistoryBatch(
    id: id,
    accountId: accountId,
    tabId: tabId,
    tabTitle: tabTitle,
    fetchedAtMs: fetchedAtMs ?? this.fetchedAtMs,
    items: items ?? this.items,
    nextCursor: nextCursor ?? this.nextCursor,
  );

  Map<String, Object?> toJson() => {
    'id': id,
    'accountId': accountId,
    'tabId': tabId,
    'tabTitle': tabTitle,
    'fetchedAtMs': fetchedAtMs,
    if (nextCursor != null && nextCursor!.isNotEmpty) 'nextCursor': nextCursor,
    'items': items,
  };

  static XRecommendHistoryBatch? fromJson(Object? raw) {
    if (raw is! Map) return null;
    final id = raw['id']?.toString().trim() ?? '';
    final accountId = raw['accountId']?.toString().trim() ?? '';
    final tabId = raw['tabId']?.toString().trim() ?? '';
    if (id.isEmpty || tabId.isEmpty) return null;
    final items = (raw['items'] as List? ?? const [])
        .whereType<Map>()
        .map((m) => Map<String, Object?>.from(m))
        .toList(growable: false);
    return XRecommendHistoryBatch(
      id: id,
      accountId: accountId,
      tabId: tabId,
      tabTitle: raw['tabTitle']?.toString().trim().isNotEmpty == true
          ? raw['tabTitle'].toString().trim()
          : tabId,
      fetchedAtMs: (raw['fetchedAtMs'] as num?)?.toInt() ?? 0,
      nextCursor: raw['nextCursor']?.toString(),
      items: items,
    );
  }
}

/// X 推荐历史本地存储（对标 Pixiv `PtiloRecommendHistoryController`）：
/// - 每次手动刷新记录独立批次，加载更多时合并到最新批次；
/// - 打开 X 时直接从本地最新批次恢复内容，不自动发起网络请求。
class XRecommendHistoryStore extends ChangeNotifier {
  XRecommendHistoryStore({
    this.settingsStore,
    this.maxBatches = 40,
    this.maxItemsPerBatch = 120,
  }) {
    _hydrate();
  }

  final PtiloSettingsStore? settingsStore;
  final int maxBatches;
  final int maxItemsPerBatch;

  List<XRecommendHistoryBatch> _batches = const [];
  List<XRecommendHistoryBatch> get allBatches => _batches;

  void _hydrate() {
    final raw = settingsStore?.stringValue(kXRecommendHistoryKey, '').trim();
    if (raw == null || raw.isEmpty) return;
    try {
      final decoded = jsonDecode(raw);
      if (decoded is! List) return;
      _batches = decoded
          .map(XRecommendHistoryBatch.fromJson)
          .whereType<XRecommendHistoryBatch>()
          .toList(growable: false);
    } catch (_) {
      _batches = const [];
    }
  }

  void _persist() {
    final store = settingsStore;
    if (store == null) return;
    final encoded = jsonEncode([for (final b in _batches) b.toJson()]);
    unawaited(store.setValue(kXRecommendHistoryKey, encoded));
  }

  String _normAccount(String? accountId) =>
      (accountId == null || accountId.trim().isEmpty)
      ? 'default'
      : accountId.trim();

  List<XRecommendHistoryBatch> batchesFor(
    String? accountId, {
    String? tabId,
  }) {
    final acc = _normAccount(accountId);
    return [
      for (final b in _batches)
        if (b.accountId == acc && (tabId == null || b.tabId == tabId)) b,
    ];
  }

  XRecommendHistoryBatch? latestBatch(
    String? accountId, {
    required String tabId,
  }) {
    final acc = _normAccount(accountId);
    for (final b in _batches) {
      if (b.accountId == acc && b.tabId == tabId) return b;
    }
    return null;
  }

  void recordBatch({
    required String? accountId,
    required String tabId,
    required String tabTitle,
    required List<PtiloXPayload> items,
    String? nextCursor,
    bool mergeIntoLatest = false,
    int? nowMs,
  }) {
    if (items.isEmpty) return;
    final acc = _normAccount(accountId);
    final ts = nowMs ?? DateTime.now().millisecondsSinceEpoch;
    final capped = items.length > maxItemsPerBatch
        ? items.sublist(0, maxItemsPerBatch)
        : List<PtiloXPayload>.of(items);
    final next = List<XRecommendHistoryBatch>.of(_batches);
    if (mergeIntoLatest) {
      final idx = next.indexWhere(
        (b) => b.accountId == acc && b.tabId == tabId,
      );
      if (idx >= 0) {
        next[idx] = next[idx].copyWith(
          fetchedAtMs: ts,
          items: capped,
          nextCursor: nextCursor,
        );
        _batches = next;
        _persist();
        notifyListeners();
        return;
      }
    }
    final batch = XRecommendHistoryBatch(
      id: '${acc}_${tabId}_$ts',
      accountId: acc,
      tabId: tabId,
      tabTitle: tabTitle,
      fetchedAtMs: ts,
      items: capped,
      nextCursor: nextCursor,
    );
    next.insert(0, batch);
    if (next.length > maxBatches) {
      next.removeRange(maxBatches, next.length);
    }
    _batches = next;
    _persist();
    notifyListeners();
  }

  void deleteBatch(String batchId) {
    final next = _batches.where((b) => b.id != batchId).toList(growable: false);
    if (next.length == _batches.length) return;
    _batches = next;
    _persist();
    notifyListeners();
  }

  void clearAccount(String? accountId, {String? tabId}) {
    final acc = _normAccount(accountId);
    final next = _batches
        .where(
          (b) => !(b.accountId == acc && (tabId == null || b.tabId == tabId)),
        )
        .toList(growable: false);
    if (next.length == _batches.length) return;
    _batches = next;
    _persist();
    notifyListeners();
  }
}

/// X 推荐历史查看器：直接复用 Venire 提取自 Pixiv 的
/// [VenireRecommendationHistoryToolbar] / [VenireRecommendationHistoryBatchCard]
/// 与 [VenireRecommendationHistoryCollage]，与 Pixiv 推荐历史保持 1:1 视觉与交互一致。
class XRecommendHistorySheet extends StatefulWidget {
  const XRecommendHistorySheet({
    super.key,
    required this.store,
    required this.accountId,
    required this.onRestoreBatch,
    this.client,
    this.onOpenPost,
  });

  final XRecommendHistoryStore store;
  final String? accountId;
  final ValueChanged<XRecommendHistoryBatch> onRestoreBatch;
  final PtiloCoreClient? client;
  final ValueChanged<PtiloXPayload>? onOpenPost;

  @override
  State<XRecommendHistorySheet> createState() => _XRecommendHistorySheetState();
}

class _XRecommendHistorySheetState extends State<XRecommendHistorySheet> {
  String _filter = 'all';
  XRecommendHistoryBatch? _selectedBatch;

  String _formatTime(int ms) {
    if (ms <= 0) return '--';
    final dt = DateTime.fromMillisecondsSinceEpoch(ms).toLocal();
    String two(int v) => v.toString().padLeft(2, '0');
    return '${dt.year}-${two(dt.month)}-${two(dt.day)} '
        '${two(dt.hour)}:${two(dt.minute)}';
  }

  List<String> _extractPreviewUrls(XRecommendHistoryBatch batch) {
    final urls = <String>[];
    for (final post in batch.items) {
      final media = post['media'];
      if (media is List) {
        for (final entry in media.whereType<Map>()) {
          final url = entry['previewUrl']?.toString().trim() ?? '';
          if (url.isNotEmpty) {
            urls.add(url);
            if (urls.length >= 4) return urls;
          }
        }
      }
      final mediaUrls = post['mediaUrls'];
      if (mediaUrls is List) {
        for (final raw in mediaUrls.whereType<String>()) {
          final url = raw.trim();
          if (url.isNotEmpty) {
            urls.add(url);
            if (urls.length >= 4) return urls;
          }
        }
      }
    }
    return urls;
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return ListenableBuilder(
      listenable: widget.store,
      builder: (context, _) {
        final batches = widget.store.batchesFor(
          widget.accountId,
          tabId: _filter == 'all' ? null : _filter,
        );
        final selected = _selectedBatch;
        return SafeArea(
          child: SizedBox(
            height: MediaQuery.sizeOf(context).height * 0.8,
            child: LayoutBuilder(
              builder: (context, constraints) {
                final phone = constraints.maxWidth < 600;
                return Padding(
                  padding: EdgeInsets.fromLTRB(
                    phone ? 12 : 20,
                    12,
                    phone ? 12 : 20,
                    12,
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      VenireRecommendationHistoryToolbar(
                        title: selected == null ? '推荐历史' : selected.tabTitle,
                        countLabel: selected == null
                            ? '${batches.length} 批次'
                            : '${selected.items.length} 条帖子',
                        onBack: selected != null
                            ? () => setState(() => _selectedBatch = null)
                            : () => Navigator.of(context).pop(),
                        actions: [
                          if (selected != null)
                            FilledButton.tonalIcon(
                              key: const ValueKey(
                                'x_history_restore_selected_btn',
                              ),
                              onPressed: () {
                                widget.onRestoreBatch(selected);
                                Navigator.of(context).pop();
                              },
                              icon: const GlyphIcon(AppGlyphs.undo, size: 16),
                              label: const Text('恢复到信息流'),
                            )
                          else if (batches.isNotEmpty)
                            VenireRecommendationHistoryToolButton(
                              key: const ValueKey('x_history_clear_btn'),
                              glyph: AppGlyphs.delete,
                              label: '清空当前筛选历史',
                              destructive: true,
                              onPressed: () => widget.store.clearAccount(
                                widget.accountId,
                                tabId: _filter == 'all' ? null : _filter,
                              ),
                            ),
                        ],
                      ),
                      if (selected == null)
                        Padding(
                          padding: const EdgeInsets.only(top: 10, bottom: 8),
                          child: Align(
                            alignment: Alignment.centerLeft,
                            child: ConnectedButtonGroup.singleSelect<String>(
                              key: const ValueKey('x_history_filter_group'),
                              size: ConnectedButtonSize.xs,
                              height: 34,
                              selected: _filter,
                              options: [
                                ConnectedButtonOption<String>(
                                  value: 'all',
                                  icon: GlyphIcon(
                                    AppGlyphs.history,
                                    fill: _filter == 'all' ? 1.0 : 0.0,
                                    size: 15,
                                  ),
                                  label: const Text('全部'),
                                ),
                                ConnectedButtonOption<String>(
                                  value: 'for_you',
                                  icon: GlyphIcon(
                                    AppGlyphs.sparkle,
                                    fill: _filter == 'for_you' ? 1.0 : 0.0,
                                    size: 15,
                                  ),
                                  label: const Text('推荐'),
                                ),
                                ConnectedButtonOption<String>(
                                  value: 'following',
                                  icon: GlyphIcon(
                                    AppGlyphs.people,
                                    fill: _filter == 'following' ? 1.0 : 0.0,
                                    size: 15,
                                  ),
                                  label: const Text('正在关注'),
                                ),
                              ],
                              onChanged: (v) => setState(() => _filter = v),
                            ),
                          ),
                        )
                      else
                        const SizedBox(height: 8),
                      Expanded(
                        child: selected != null
                            ? _buildBatchPosts(context, selected)
                            : batches.isEmpty
                            ? Center(
                                child: Padding(
                                  padding: const EdgeInsets.all(24),
                                  child: Column(
                                    mainAxisSize: MainAxisSize.min,
                                    children: [
                                      GlyphIcon(
                                        AppGlyphs.history,
                                        size: 36,
                                        color: scheme.onSurfaceVariant,
                                      ),
                                      const SizedBox(height: 10),
                                      Text(
                                        '暂无推荐历史批次',
                                        style: tt.titleSmall?.copyWith(
                                          color: scheme.onSurfaceVariant,
                                        ),
                                      ),
                                      const SizedBox(height: 4),
                                      Text(
                                        '点击顶栏刷新拉取动态后，将自动保存到本地推荐历史；再次打开 X 默认恢复最新批次',
                                        textAlign: TextAlign.center,
                                        style: tt.bodySmall?.copyWith(
                                          color: scheme.onSurfaceVariant,
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                              )
                            : ListView.separated(
                                key: const ValueKey('x_recommend_history_list'),
                                padding: const EdgeInsets.only(
                                  top: 4,
                                  bottom: 24,
                                ),
                                itemCount: batches.length,
                                separatorBuilder: (_, _) =>
                                    const SizedBox(height: 10),
                                itemBuilder: (context, index) =>
                                    _buildBatchCard(
                                      context,
                                      batches[index],
                                      phone: phone,
                                    ),
                              ),
                      ),
                    ],
                  ),
                );
              },
            ),
          ),
        );
      },
    );
  }

  Widget _buildBatchCard(
    BuildContext context,
    XRecommendHistoryBatch batch, {
    required bool phone,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final previewUrls = _extractPreviewUrls(batch);
    final subtitle = batch.items
        .take(3)
        .map((p) {
          final handle = p['authorHandle']?.toString() ?? '';
          final text = (p['text']?.toString() ?? '').replaceAll('\n', ' ').trim();
          return handle.isNotEmpty ? '@$handle: $text' : text;
        })
        .where((s) => s.isNotEmpty)
        .join(' · ');

    final preview = VenireRecommendationHistoryCollage(
      emptyGlyph: batch.tabId == 'following'
          ? AppGlyphs.people
          : AppGlyphs.sparkle,
      overflowCount: (batch.items.length - previewUrls.length).clamp(0, 999),
      tiles: [
        for (final url in previewUrls)
          PtiloAsyncImage(
            url: url,
            client: widget.client,
            fit: BoxFit.cover,
            isThumbnail: true,
            decodeLogicalWidth: 160,
            fallbackTopColor: scheme.surfaceContainerHighest,
            fallbackBottomColor: scheme.surfaceContainer,
          ),
      ],
    );

    final isFollowing = batch.tabId == 'following';
    return VenireRecommendationHistoryBatchCard(
      key: ValueKey('x_history_batch_${batch.id}'),
      categoryLabel: '${batch.tabTitle} · ${batch.items.length} 条',
      categoryGlyph: isFollowing ? AppGlyphs.people : AppGlyphs.sparkle,
      timestampLabel: _formatTime(batch.fetchedAtMs),
      subtitle: subtitle,
      shortIdLabel: '#${batch.id.characters.take(8)}',
      badgeBackground: isFollowing
          ? scheme.secondaryContainer
          : scheme.primaryContainer,
      badgeForeground: isFollowing
          ? scheme.onSecondaryContainer
          : scheme.onPrimaryContainer,
      preview: preview,
      phone: phone,
      onOpen: () => setState(() => _selectedBatch = batch),
      trailingActions: [
        TextButton.icon(
          onPressed: () {
            widget.onRestoreBatch(batch);
            Navigator.of(context).pop();
          },
          icon: const GlyphIcon(AppGlyphs.undo, size: 15),
          label: const Text('恢复到信息流'),
        ),
        IconButton(
          tooltip: '删除此批次',
          onPressed: () => widget.store.deleteBatch(batch.id),
          icon: const GlyphIcon(AppGlyphs.delete, size: 16),
        ),
      ],
    );
  }

  Widget _buildBatchPosts(BuildContext context, XRecommendHistoryBatch batch) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return ListView.separated(
      padding: const EdgeInsets.only(top: 4, bottom: 24),
      itemCount: batch.items.length,
      separatorBuilder: (_, _) => const SizedBox(height: 8),
      itemBuilder: (context, index) {
        final post = batch.items[index];
        final author =
            post['authorName']?.toString() ??
            post['authorHandle']?.toString() ??
            '';
        final handle = post['authorHandle']?.toString() ?? '';
        final text = post['text']?.toString().trim() ?? '';
        return VenireSurfaceCard(
          borderRadius: BorderRadius.circular(18),
          padding: EdgeInsets.zero,
          child: ListTile(
            title: Text(
              handle.isNotEmpty ? '$author · @$handle' : author,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w600),
            ),
            subtitle: text.isEmpty
                ? null
                : Text(
                    text,
                    maxLines: 3,
                    overflow: TextOverflow.ellipsis,
                    style: tt.bodySmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
            trailing: const GlyphIcon(AppGlyphs.chevronForward, size: 16),
            onTap: widget.onOpenPost == null
                ? null
                : () {
                    Navigator.of(context).pop();
                    widget.onOpenPost!(post);
                  },
          ),
        );
      },
    );
  }
}
