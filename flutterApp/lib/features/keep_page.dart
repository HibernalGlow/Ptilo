import 'dart:async';
import 'package:flutter/material.dart';
import '../design_system/expressive_motion.dart';
import '../rpc/ptilo_rpc_models.dart';
import '../rpc/ptilo_rpc_transport.dart';

class KeepPage extends StatefulWidget {
  const KeepPage({super.key, required this.client});

  final PtiloRpcClient client;

  @override
  State<KeepPage> createState() => _KeepPageState();
}

class _KeepPageState extends State<KeepPage> {
  bool _loading = true;
  List<KeepEntry> _keeps = const [];
  StreamSubscription<PtiloRpcEvent>? _sub;

  @override
  void initState() {
    super.initState();
    _load();
    _sub = widget.client.events.listen((ev) {
      if (ev.event == 'keep.changed') _load();
    });
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    final resp = await widget.client.listKeeps(limit: 100);
    if (!mounted) return;
    setState(() {
      _loading = false;
      if (resp.ok && resp.data != null) {
        _keeps = resp.data!;
      }
    });
  }

  @override
  void dispose() {
    _sub?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 24),
      children: [
        Row(
          children: [
            Expanded(child: Text('本地留存 (Keep)', style: Theme.of(context).textTheme.titleLarge)),
            IconButton.filledTonal(onPressed: _load, icon: const Icon(Icons.refresh)),
          ],
        ),
        const SizedBox(height: 8),
        if (_loading) const WavyProgressIndicator(),
        if (!_loading && _keeps.isEmpty)
          const Padding(
            padding: EdgeInsets.symmetric(vertical: 48),
            child: Center(child: Text('暂无留存作品，在首页点击书签图标即可加入本地留存。')),
          ),
        for (final entry in _keeps)
          Card(
            margin: const EdgeInsets.only(bottom: 10),
            child: ListTile(
              leading: const Icon(Icons.bookmark),
              title: Text('作品 #${entry.artworkId}'),
              subtitle: Text('加入时间戳: ${entry.createdAt}'),
              trailing: IconButton(
                icon: const Icon(Icons.delete_outline),
                onPressed: () async {
                  await widget.client.toggleKeep(entry.artworkId);
                  _load();
                },
              ),
            ),
          ),
      ],
    );
  }
}
