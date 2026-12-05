import 'package:flutter/material.dart';
import '../design_system/expressive_motion.dart';
import '../rpc/ptilo_rpc_models.dart';
import '../rpc/ptilo_rpc_transport.dart';

class SearchPage extends StatefulWidget {
  const SearchPage({super.key, required this.client});

  final PtiloRpcClient client;

  @override
  State<SearchPage> createState() => _SearchPageState();
}

class _SearchPageState extends State<SearchPage> {
  final _controller = TextEditingController();
  bool _loading = false;
  List<TrendingTag> _trending = const [];
  List<IllustSummary> _results = const [];
  String? _error;

  @override
  void initState() {
    super.initState();
    _loadTrending();
  }

  Future<void> _loadTrending() async {
    final resp = await widget.client.getTrendingTags();
    if (!mounted) return;
    if (resp.ok && resp.data != null) {
      setState(() => _trending = resp.data!);
    }
  }

  Future<void> _search(String query) async {
    final q = query.trim();
    if (q.isEmpty) return;
    _controller.text = q;
    setState(() {
      _loading = true;
      _error = null;
    });
    final resp = await widget.client.searchIllustrations(q);
    if (!mounted) return;
    setState(() {
      _loading = false;
      if (resp.ok && resp.data != null) {
        _results = resp.data!.items;
      } else {
        _error = resp.error?.message ?? '搜索失败';
      }
    });
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 24),
      children: [
        TextField(
          controller: _controller,
          textInputAction: TextInputAction.search,
          onSubmitted: _search,
          decoration: InputDecoration(
            hintText: '搜索标签、作品或画师…',
            prefixIcon: const Icon(Icons.search),
            suffixIcon: IconButton(
              icon: const Icon(Icons.arrow_forward),
              onPressed: () => _search(_controller.text),
            ),
          ),
        ),
        if (_loading) ...[
          const SizedBox(height: 12),
          const WavyProgressIndicator(),
        ],
        if (_trending.isNotEmpty) ...[
          const SizedBox(height: 16),
          Text('热门标签', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              for (final tag in _trending.take(12))
                ActionChip(
                  label: Text(tag.displayLabel),
                  onPressed: () => _search(tag.tag),
                ),
            ],
          ),
        ],
        if (_error != null) ...[
          const SizedBox(height: 16),
          Text(_error!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
        ],
        if (_results.isNotEmpty) ...[
          const SizedBox(height: 16),
          Text('搜索结果 (${_results.length})', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 8),
          for (final item in _results)
            Card(
              margin: const EdgeInsets.only(bottom: 10),
              child: ListTile(
                title: Text(item.title, maxLines: 1, overflow: TextOverflow.ellipsis),
                subtitle: Text('${item.authorName} · ❤ ${item.totalBookmarks}'),
                trailing: Text('#${item.id}', style: Theme.of(context).textTheme.labelSmall),
              ),
            ),
        ],
      ],
    );
  }
}
