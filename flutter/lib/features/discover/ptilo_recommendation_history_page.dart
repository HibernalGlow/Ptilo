import 'package:file_selector/file_selector.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_quick_review/venire_quick_review.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_widgets.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_page.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

part 'ptilo_recommendation_batch_detail.dart';
part 'ptilo_recommendation_history_cards.dart';

const _historyFilters = [
  [
    PtiloRecommendationType.illust,
    PtiloRecommendationType.manga,
    PtiloRecommendationType.artist,
  ],
  [PtiloRecommendationType.novel],
  [PtiloRecommendationType.artist],
  <PtiloRecommendationType>[],
];
const _cloudPlaceholder = 'ptilo-reading-cloud-ref';

Future<void> openPtiloRecommendationHistory(
  BuildContext context,
  PtiloWorkspaceController controller,
  ValueChanged<PtiloArtworkItem> onOpenDetail, {
  PtiloSettingsStore? settingsStore,
  int filter = 0,
}) => Navigator.of(context).push<void>(
  MaterialPageRoute(
    builder: (context) => Scaffold(
      body: SafeArea(
        bottom: false,
        child: PtiloRecommendationHistoryView(
          controller: controller,
          settingsStore: settingsStore,
          initialFilter: filter,
          onBack: () => Navigator.of(context).pop(),
          onOpenArtist: (id, name) {
            Navigator.of(context).pop();
            controller.openArtistBubble(id, name);
          },
          onOpenDetail: (item) {
            Navigator.of(context).pop();
            onOpenDetail(item);
          },
        ),
      ),
    ),
  ),
);

/// Also hosted as a library panel. Every entry is read from account-scoped Rust storage.
class PtiloRecommendationHistoryView extends StatefulWidget {
  const PtiloRecommendationHistoryView({
    super.key,
    required this.controller,
    required this.onOpenDetail,
    this.onBack,
    this.onOpenArtist,
    this.settingsStore,
    this.initialFilter = 0,
  });

  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final VoidCallback? onBack;
  final void Function(String, String)? onOpenArtist;
  final PtiloSettingsStore? settingsStore;
  final int initialFilter;

  @override
  State<PtiloRecommendationHistoryView> createState() => _HistoryState();
}

class _HistoryState extends State<PtiloRecommendationHistoryView> {
  late int _filter = widget.initialFilter;
  PtiloWorkspaceController get _controller => widget.controller;
  int _account = -1;
  int _generation = 0;
  int? _next;
  String? _query;
  Object? _error;
  bool _busy = false;
  PtiloRecommendationBatch? _selected;
  List<PtiloRecommendationEntry> _entries = const [];

  @override
  void initState() {
    super.initState();
    _controller.addListener(_accountChanged);
    _accountChanged();
  }

  @override
  void dispose() {
    _controller.removeListener(_accountChanged);
    super.dispose();
  }

  @override
  void didUpdateWidget(covariant PtiloRecommendationHistoryView oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.initialFilter != widget.initialFilter) {
      _filter = widget.initialFilter;
      _query = null;
      _selected = null;
      _entries = const [];
      _load();
    }
  }

  void _accountChanged() {
    final id = _controller.recommendHistory.accountId;
    if (id == _account) return;
    _account = id;
    _query = null;
    _selected = null;
    _entries = const [];
    _load(applyRetention: true);
  }

  Future<void> _load({
    bool more = false,
    bool locate = false,
    bool applyRetention = false,
    String? query,
  }) async {
    if (more && (_next == null || _busy)) return;
    if (!more) _next = null;
    final generation = ++_generation;
    setState(() {
      _busy = true;
      _error = null;
    });
    if (_account == 0 || !_controller.routesRecommendationHistory) {
      setState(() => _busy = false);
      return;
    }
    try {
      final result = await _controller.client.listRecommendationHistory(
        _account,
        types: _historyFilters[_filter],
        query: locate ? query : _query,
        offset: more ? _next! : 0,
        applyRetention: applyRetention,
      );
      if (!mounted || _generation != generation) return;
      setState(() {
        _entries = [if (more) ..._entries, ...result.entries];
        _next = result.nextOffset;
        if (locate) {
          _query = query;
          _selected = _entries.length == 1 && _next == null
              ? _entries.single.batch
              : null;
        }
      });
    } catch (error) {
      if (mounted && _generation == generation) setState(() => _error = error);
    } finally {
      if (mounted && _generation == generation) setState(() => _busy = false);
    }
  }

  Future<void> _find() async {
    final generation = _generation;
    final result = await showVenireOverlay<String>(
      context: context,
      builder: (dialog) => _HistoryLocator(initial: _query ?? ''),
    );
    if (!mounted || result == null || generation != _generation) return;
    await _load(locate: true, query: result);
  }

  Future<void> _action(Future<void> Function(int account) action) async {
    if (_account == 0 || _busy) return;
    final generation = ++_generation;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await action(_account);
      if (mounted && generation == _generation) await _load();
    } catch (error) {
      if (mounted && generation == _generation) setState(() => _error = error);
    } finally {
      if (mounted && generation == _generation) setState(() => _busy = false);
    }
  }

  Future<void> _retention() async {
    final texts = context.t.ptilo;
    final store = widget.settingsStore;
    final generation = _generation;
    int count = 500;
    int age = 0;
    {
      try {
        final settings = await _controller.client.recommendationHistory(
          _account,
          'retention',
        );
        count = settings['maxBatches'] as int;
        age = settings['maxAgeDays'] as int;
      } catch (error) {
        if (mounted) setState(() => _error = error);
        return;
      }
    }
    if (!mounted || generation != _generation) return;
    final result = await showVenireOverlay<(int, int)>(
      context: context,
      builder: (dialog) => _HistoryRetention(count: count, age: age),
    );
    if (!mounted || result == null || generation != _generation) return;
    (count, age) = result;
    await _action((account) async {
      final values = {
        'browsing.recommendationHistoryMaxBatches': count.clamp(1, 5000),
        'browsing.recommendationHistoryMaxAgeDays': age.clamp(0, 3650),
      };
      if (store != null) {
        if (!await store.setValues(values, optimistic: false))
          throw StateError(
            store.lastError ?? texts.recommend_history_retention,
          );
      } else {
        for (final entry in values.entries) {
          await _controller.client.setSetting(entry.key, '${entry.value}');
        }
      }
      await _controller.client.recommendationHistory(account, 'prune');
    });
  }

  Future<void> _sync() async {
    final account = _account;
    var key = '';
    final confirmed = await showVenireOverlay<bool>(
      context: context,
      builder: (dialog) {
        final texts = dialog.t.ptilo;
        return AlertDialog(
          title: Text(texts.recommend_history_sync),
          content: TextField(
            obscureText: true,
            autocorrect: false,
            enableSuggestions: false,
            decoration: InputDecoration(
              labelText: texts.recommend_history_sync_key,
              helperText: texts.recommend_history_sync_hint,
              helperMaxLines: 3,
            ),
            onChanged: (value) => key = value.trim(),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(dialog),
              child: Text(texts.cancel),
            ),
            FilledButton(
              onPressed: () => Navigator.pop(dialog, true),
              child: Text(texts.apply),
            ),
          ],
        );
      },
    );
    if (!mounted || confirmed != true || _account != account || key.isEmpty)
      return;
    await _action((account) async {
      await _controller.client.recommendationHistory(account, 'sync_webdav', {
        'recoveryKey': key,
      });
    });
  }

  Future<void> _import() async => _action((account) async {
    final file = await openFile();
    if (file == null || !mounted || account != _account) return;
    if (await file.length() > 6100000) {
      if (mounted) _message(t.ptilo.recommend_history_shaft_ignored);
      return;
    }
    final result = await _controller.client.recommendationHistory(
      account,
      'import_shaft',
      {'fileName': file.name, 'text': await file.readAsString()},
    );
    if (!mounted) return;
    if (account != _account) return;
    final texts = context.t.ptilo;
    _message(switch (result['status']) {
      'imported' => texts.recommend_history_shaft_imported,
      'already_imported' => texts.recommend_history_shaft_duplicate,
      _ => texts.recommend_history_shaft_ignored,
    });
  });

  void _message(String text) =>
      ScaffoldMessenger.maybeOf(context)
          ?.showSnackBar(SnackBar(content: Text(text)));

  Future<void> _remove([String? id]) async {
    final texts = t.ptilo;
    final label = id == null
        ? texts.recommend_history_clear
        : texts.recommend_history_delete;
    final account = _account;
    final filter = _filter;
    final generation = _generation;
    final confirmed = await showVenireOverlay<bool>(
      context: context,
      builder: (dialog) => AlertDialog(
        title: Text(label),
        content: Text(
          id != null
              ? texts.recommend_history_delete_scope
              : switch (filter) {
                  0 => texts.recommend_history_clear_picture_scope,
                  1 => texts.recommend_history_clear_novel_scope,
                  2 => texts.recommend_history_clear_artist_scope,
                  _ => texts.recommend_history_clear_scope,
                },
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialog),
            child: Text(texts.cancel),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(dialog, true),
            child: Text(label),
          ),
        ],
      ),
    );
    if (!mounted ||
        confirmed != true ||
        account != _account ||
        generation != _generation)
      return;
    await _action((account) async {
      if (id != null) {
        await _controller.client.recommendationHistory(account, 'delete', {
          'batchId': id,
        });
        if (mounted && account == _account) setState(() => _selected = null);
      } else {
        await _controller.client.recommendationHistory(account, 'clear', {
          'types': _historyFilters[filter]
              .map((type) => type.name)
              .toList(growable: false),
        });
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    final texts = context.t.ptilo;
    final selected = _selected;
    if (selected != null) {
      return PopScope(
        canPop: false,
        onPopInvokedWithResult: (didPop, _) {
          if (!didPop) setState(() => _selected = null);
        },
        child: _PtiloRecommendationBatchDetail(
          key: ValueKey((_account, selected.id)),
          controller: _controller,
          account: _account,
          batch: selected,
          settingsStore: widget.settingsStore,
          onOpenDetail: widget.onOpenDetail,
          onOpenArtist:
              widget.onOpenArtist ??
              (id, name) => _controller.openArtistBubble(id, name),
          onLocate: _find,
          onDelete: () => _remove(selected.id),
          onBack: () => setState(() => _selected = null),
        ),
      );
    }
    final available = _account > 0 && _controller.routesRecommendationHistory;
    return LayoutBuilder(
      builder: (context, constraints) {
        final phone = constraints.maxWidth < 600;
        final padding = EdgeInsets.symmetric(
          horizontal: widget.onBack == null ? 0 : (phone ? 12 : 24),
        );
        return Padding(
          padding: padding,
          child: Column(
            children: [
              _HistoryToolbar(
                back: widget.onBack,
                title: switch (_filter) {
                  2 => texts.recommend_history_artist_type,
                  1 when !phone => texts.recommend_history_novel_type,
                  _ => texts.recommend_history,
                },
                count: texts.recommend_history_batches(count: _entries.length),
                actions: available
                    ? [
                        _HistoryTool(
                          icon: Icons.search,
                          label: texts.recommend_history_locate,
                          onPressed: _busy ? null : _find,
                        ),
                        _HistoryTool(
                          icon: Icons.settings_outlined,
                          label: texts.recommend_history_retention,
                          onPressed: _busy ? null : _retention,
                        ),
                        if (_filter != 1 && _filter != 2)
                          _HistoryTool(
                            icon: Icons.upload_file_outlined,
                            label: texts.recommend_history_shaft,
                            onPressed: _busy ? null : _import,
                          ),
                        if (_entries.isNotEmpty)
                          _HistoryTool(
                            icon: Icons.delete_outline,
                            label: texts.recommend_history_clear,
                            destructive: true,
                            onPressed: _busy ? null : () => _remove(),
                          ),
                        if (!phone)
                          _HistoryTool(
                            icon: Icons.sync,
                            label: texts.recommend_history_sync,
                            onPressed: _busy ? null : _sync,
                          ),
                        if (phone)
                          PopupMenuButton<VoidCallback>(
                            enabled: !_busy,
                            onSelected: (action) => action(),
                            itemBuilder: (_) => [
                              PopupMenuItem(
                                value: _sync,
                                child: Text(texts.recommend_history_sync),
                              ),
                            ],
                          ),
                      ]
                    : const [],
              ),
              if (available && widget.onBack != null)
                Padding(
                  padding: const EdgeInsets.symmetric(vertical: 4),
                  child: Wrap(
                    spacing: 8,
                    children: [
                      for (final (index, label) in [
                        texts.recommend_history_illust,
                        texts.recommend_history_novel,
                        texts.recommend_history_artist,
                      ].indexed)
                        FilterChip(
                          label: Text(label),
                          selected: _filter == index && _query == null,
                          shape: const StadiumBorder(),
                          onSelected: _busy
                              ? null
                              : (_) {
                                  setState(() {
                                    _filter = index;
                                    _query = null;
                                    _entries = const [];
                                  });
                                  _load();
                                },
                        ),
                    ],
                  ),
                ),
              if (_query case final String query)
                Align(
                  alignment: Alignment.centerLeft,
                  child: InputChip(
                    label: Text(
                      texts.recommend_history_filter(query: query),
                      overflow: TextOverflow.ellipsis,
                    ),
                    deleteButtonTooltipMessage:
                        texts.recommend_history_view_all,
                    onDeleted: _busy
                        ? null
                        : () {
                            _query = null;
                            _load();
                          },
                  ),
                ),
              if (_error case final Object error)
                ListTile(
                  title: Text(texts.recommend_history_failed(error: error)),
                  trailing: IconButton(
                    tooltip: texts.refresh,
                    onPressed: _load,
                    icon: const Icon(Icons.refresh),
                  ),
                ),
              Expanded(
                child: !available
                    ? PtiloExpressiveEmptyCard(
                        title: texts.recommend_history_sign_in,
                        subtitle: texts.recommend_history_local_hint,
                      )
                    : _busy && _entries.isEmpty
                    ? Center(
                        child: CircularProgressIndicator(
                          semanticsLabel: texts.recommend_history,
                        ),
                      )
                    : _entries.isEmpty && _error == null
                    ? PtiloExpressiveEmptyCard(
                        title: _query == null
                            ? texts.recommend_history_no_batches
                            : texts.recommend_history_empty,
                        subtitle: texts.recommend_history_local_hint,
                      )
                    : ListView.builder(
                        key: const ValueKey(
                          'ptilo_recommendation_history_page',
                        ),
                        padding: const EdgeInsets.only(top: 8, bottom: 100),
                        itemCount: _entries.length + 1,
                        itemBuilder: (context, index) {
                          if (index == _entries.length) {
                            return Wrap(
                              alignment: WrapAlignment.center,
                              spacing: 10,
                              children: [
                                FilledButton.tonalIcon(
                                  onPressed: _busy ? null : _load,
                                  icon: const Icon(Icons.refresh),
                                  label: Text(texts.recommend_history_reload),
                                ),
                                if (_next != null)
                                  FilledButton(
                                    onPressed: _busy
                                        ? null
                                        : () => _load(more: true),
                                    child: Text(
                                      texts.recommend_history_more_batches,
                                    ),
                                  ),
                              ],
                            );
                          }
                          final entry = _entries[index];
                          return Padding(
                            key: ValueKey(entry.batch.id),
                            padding: const EdgeInsets.only(bottom: 10),
                            child: _HistoryBatchCard(
                              entry: entry,
                              client: _controller.client,
                              phone: phone,
                              onOpen: _busy
                                  ? null
                                  : () =>
                                        setState(() => _selected = entry.batch),
                            ),
                          );
                        },
                      ),
              ),
            ],
          ),
        );
      },
    );
  }
}

String _utcLabel(DateTime date) {
  final iso = date.toUtc().toIso8601String().replaceFirst('T', ' ');
  return '${date.millisecond == 0 ? iso.split('.').first : iso.substring(0, iso.length - 1)} UTC';
}

class _HistoryImage extends StatelessWidget {
  const _HistoryImage({required this.client, required this.item});
  final PtiloCoreClient client;
  final PtiloRecommendationSnapshot item;

  @override
  Widget build(BuildContext context) {
    final color = Theme.of(context).colorScheme.surfaceContainerHighest;
    return PtiloAsyncImage(
      url: _snapshotText(item, 'previewUrl').isNotEmpty
          ? _snapshotText(item, 'previewUrl')
          : _snapshotText(item, 'authorAvatarUrl'),
      client: client,
      fit: BoxFit.cover,
      fallbackTopColor: color,
      fallbackBottomColor: color,
    );
  }
}
