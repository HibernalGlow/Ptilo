import 'package:flutter/material.dart';
import '../design_system/expressive_motion.dart';
import '../rpc/ptilo_rpc_models.dart';
import '../rpc/ptilo_rpc_transport.dart';

class FeedPage extends StatefulWidget {
  const FeedPage({super.key, required this.client});

  final PtiloRpcClient client;

  @override
  State<FeedPage> createState() => _FeedPageState();
}

class _FeedPageState extends State<FeedPage> {
  String _mode = 'day';
  bool _loading = true;
  String? _error;
  List<IllustSummary> _items = const [];
  final Set<int> _keptIds = <int>{};

  static const _modes = [
    ('day', '日榜'),
    ('recommended', '推荐'),
    ('following', '关注'),
    ('week', '周榜'),
  ];

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    final resp = _mode == 'following'
        ? await widget.client.getFollowingFeed()
        : await widget.client.getHomeFeed(mode: _mode);
    final keepsResp = await widget.client.listKeeps(limit: 200);
    if (!mounted) return;
    setState(() {
      _loading = false;
      if (resp.ok && resp.data != null) {
        _items = resp.data!.items;
      } else {
        _error = resp.error?.message ?? '加载失败';
      }
      if (keepsResp.ok && keepsResp.data != null) {
        _keptIds
          ..clear()
          ..addAll(keepsResp.data!.map((e) => e.artworkId));
      }
    });
  }

  Future<void> _toggleKeep(IllustSummary item) async {
    final resp = await widget.client.toggleKeep(item.id);
    if (!mounted || !resp.ok || resp.data == null) return;
    setState(() {
      if (resp.data!.kept) {
        _keptIds.add(item.id);
      } else {
        _keptIds.remove(item.id);
      }
    });
  }

  Future<void> _toggleBookmark(IllustSummary item) async {
    final next = !item.isBookmarked;
    final resp = await widget.client.setBookmark(item.id, next);
    if (!mounted || !resp.ok) return;
    setState(() {
      _items = _items.map((e) => e.id == item.id ? e.copyWith(isBookmarked: next) : e).toList();
    });
  }

  void _openDetail(IllustSummary item) {
    showModalBottomSheet<void>(
      context: context,
      showDragHandle: true,
      isScrollControlled: true,
      builder: (ctx) {
        final scheme = Theme.of(ctx).colorScheme;
        return Padding(
          padding: const EdgeInsets.fromLTRB(20, 4, 20, 28),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(item.title, style: Theme.of(ctx).textTheme.titleLarge),
              const SizedBox(height: 4),
              Text('${item.authorName} · #${item.id}',
                  style: Theme.of(ctx).textTheme.bodyMedium?.copyWith(color: scheme.onSurfaceVariant)),
              const SizedBox(height: 12),
              Wrap(
                spacing: 8,
                runSpacing: 6,
                children: [
                  for (final tag in item.tags.take(8)) Chip(label: Text(tag)),
                ],
              ),
              const SizedBox(height: 16),
              Row(
                children: [
                  Expanded(
                    child: FilledButton.icon(
                      onPressed: () {
                        Navigator.of(ctx).pop();
                        _toggleBookmark(item);
                      },
                      icon: Icon(item.isBookmarked ? Icons.favorite : Icons.favorite_border),
                      label: Text(item.isBookmarked ? '已收藏' : '收藏'),
                    ),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: FilledButton.tonalIcon(
                      onPressed: () {
                        Navigator.of(ctx).pop();
                        _toggleKeep(item);
                      },
                      icon: Icon(_keptIds.contains(item.id) ? Icons.bookmark : Icons.bookmark_border),
                      label: Text(_keptIds.contains(item.id) ? '已留存' : '留存'),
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

  @override
  Widget build(BuildContext context) {
    final width = MediaQuery.sizeOf(context).width;
    final columns = width >= 1100 ? 4 : (width >= 720 ? 3 : 2);

    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 8),
          child: Row(
            children: [
              Expanded(
                child: SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  child: Row(
                    children: [
                      for (final (key, label) in _modes)
                        Padding(
                          padding: const EdgeInsets.only(right: 8),
                          child: ChoiceChip(
                            label: Text(label),
                            selected: _mode == key,
                            onSelected: (_) {
                              if (_mode != key) {
                                setState(() => _mode = key);
                                _load();
                              }
                            },
                          ),
                        ),
                    ],
                  ),
                ),
              ),
              IconButton.filledTonal(
                onPressed: _load,
                tooltip: '刷新',
                icon: const Icon(Icons.refresh),
              ),
            ],
          ),
        ),
        if (_loading)
          const Padding(
            padding: EdgeInsets.symmetric(horizontal: 16, vertical: 6),
            child: WavyProgressIndicator(),
          ),
        Expanded(
          child: _error != null
              ? Center(
                  child: Padding(
                    padding: const EdgeInsets.all(24),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Text(_error!, textAlign: TextAlign.center),
                        const SizedBox(height: 12),
                        FilledButton(onPressed: _load, child: const Text('重试')),
                      ],
                    ),
                  ),
                )
              : GridView.builder(
                  padding: const EdgeInsets.fromLTRB(16, 8, 16, 24),
                  gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                    crossAxisCount: columns,
                    crossAxisSpacing: 12,
                    mainAxisSpacing: 12,
                    childAspectRatio: 0.74,
                  ),
                  itemCount: _items.length,
                  itemBuilder: (context, index) {
                    final item = _items[index];
                    return _IllustCard(
                      item: item,
                      kept: _keptIds.contains(item.id),
                      onTap: () => _openDetail(item),
                      onBookmark: () => _toggleBookmark(item),
                      onKeep: () => _toggleKeep(item),
                    );
                  },
                ),
        ),
      ],
    );
  }
}

class _IllustCard extends StatelessWidget {
  const _IllustCard({
    required this.item,
    required this.kept,
    required this.onTap,
    required this.onBookmark,
    required this.onKeep,
  });

  final IllustSummary item;
  final bool kept;
  final VoidCallback onTap;
  final VoidCallback onBookmark;
  final VoidCallback onKeep;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return ExpressiveTap(
      onTap: onTap,
      child: Card(
        margin: EdgeInsets.zero,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Expanded(
              child: Stack(
                fit: StackFit.expand,
                children: [
                  if (item.previewUrl.isNotEmpty)
                    Image.network(
                      item.previewUrl,
                      fit: BoxFit.cover,
                      headers: const {'Referer': 'https://www.pixiv.net/'},
                      errorBuilder: (_, __, ___) => _PlaceholderCover(title: item.title),
                    )
                  else
                    _PlaceholderCover(title: item.title),
                  if (item.pageCount > 1)
                    Positioned(
                      top: 8,
                      right: 8,
                      child: Container(
                        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                        decoration: BoxDecoration(
                          color: Colors.black.withValues(alpha: 0.58),
                          borderRadius: BorderRadius.circular(12),
                        ),
                        child: Text(
                          '${item.pageCount}P',
                          style: const TextStyle(color: Colors.white, fontSize: 11, fontWeight: FontWeight.w600),
                        ),
                      ),
                    ),
                ],
              ),
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(10, 8, 6, 8),
              child: Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(item.title, maxLines: 1, overflow: TextOverflow.ellipsis,
                            style: Theme.of(context).textTheme.labelLarge),
                        Text(item.authorName, maxLines: 1, overflow: TextOverflow.ellipsis,
                            style: Theme.of(context).textTheme.labelSmall?.copyWith(color: scheme.onSurfaceVariant)),
                      ],
                    ),
                  ),
                  IconButton(
                    visualDensity: VisualDensity.compact,
                    onPressed: onKeep,
                    icon: Icon(kept ? Icons.bookmark : Icons.bookmark_border, size: 18),
                  ),
                  IconButton(
                    visualDensity: VisualDensity.compact,
                    onPressed: onBookmark,
                    icon: Icon(
                      item.isBookmarked ? Icons.favorite : Icons.favorite_border,
                      size: 18,
                      color: item.isBookmarked ? scheme.error : null,
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _PlaceholderCover extends StatelessWidget {
  const _PlaceholderCover({required this.title});

  final String title;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      color: scheme.surfaceContainerHighest,
      alignment: Alignment.center,
      padding: const EdgeInsets.all(12),
      child: Text(title, maxLines: 3, overflow: TextOverflow.ellipsis, textAlign: TextAlign.center),
    );
  }
}
