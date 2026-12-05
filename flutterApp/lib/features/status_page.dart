import 'package:flutter/material.dart';
import '../rpc/ptilo_rpc_models.dart';
import '../rpc/ptilo_rpc_transport.dart';

class StatusPage extends StatefulWidget {
  const StatusPage({
    super.key,
    required this.client,
    required this.themeMode,
    required this.onThemeModeChanged,
  });

  final PtiloRpcClient client;
  final ThemeMode themeMode;
  final ValueChanged<ThemeMode> onThemeModeChanged;

  @override
  State<StatusPage> createState() => _StatusPageState();
}

class _StatusPageState extends State<StatusPage> {
  final _tokenController = TextEditingController();
  Map<String, String>? _health;
  AuthStatus? _auth;
  String? _statusMessage;

  @override
  void initState() {
    super.initState();
    _refresh();
  }

  Future<void> _refresh() async {
    final h = await widget.client.health();
    final a = await widget.client.authStatus();
    if (!mounted) return;
    setState(() {
      _health = h.data;
      _auth = a.data;
      if (!h.ok) _statusMessage = h.error?.message;
    });
  }

  Future<void> _loginWithToken() async {
    final token = _tokenController.text.trim();
    if (token.isEmpty) return;
    final resp = await widget.client.loginWithRefreshToken(token);
    if (!mounted) return;
    setState(() {
      _statusMessage = resp.ok ? '登录成功：${resp.data?.userName}' : (resp.error?.message ?? '登录失败');
    });
    if (resp.ok) {
      _tokenController.clear();
      _refresh();
    }
  }

  @override
  void dispose() {
    _tokenController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 24),
      children: [
        Text('架构与账号状态', style: Theme.of(context).textTheme.titleLarge),
        const SizedBox(height: 12),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Icon(Icons.hub, color: scheme.primary),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Text(
                        'Kotlin RPC 后端 (${widget.client.transportLabel})',
                        style: Theme.of(context).textTheme.titleMedium,
                      ),
                    ),
                    IconButton(onPressed: _refresh, icon: const Icon(Icons.refresh)),
                  ],
                ),
                const SizedBox(height: 8),
                Text('状态：${_health?['status'] ?? '未连接'} · 平台：${_health?['platform'] ?? '-'} · 协议 v${_health?['protocol'] ?? '-'}'),
                const SizedBox(height: 4),
                Text(
                  _auth?.authenticated == true
                      ? '当前账号：${_auth!.activeAccount?.userName} (UID: ${_auth!.activeAccount?.userId})'
                      : '当前账号：未登录（游客/本地模式，已存账号 ${_auth?.totalAccounts ?? 0} 个）',
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 12),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('主题模式 (抚云间 MD3E)', style: Theme.of(context).textTheme.titleMedium),
                const SizedBox(height: 10),
                SegmentedButton<ThemeMode>(
                  segments: const [
                    ButtonSegment(value: ThemeMode.system, label: Text('跟随系统')),
                    ButtonSegment(value: ThemeMode.light, label: Text('浅色')),
                    ButtonSegment(value: ThemeMode.dark, label: Text('深色')),
                  ],
                  selected: {widget.themeMode},
                  onSelectionChanged: (set) => widget.onThemeModeChanged(set.first),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 12),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('Refresh Token 登录', style: Theme.of(context).textTheme.titleMedium),
                const SizedBox(height: 10),
                TextField(
                  controller: _tokenController,
                  obscureText: true,
                  decoration: const InputDecoration(hintText: '粘贴 Pixiv Refresh Token'),
                ),
                const SizedBox(height: 10),
                FilledButton(onPressed: _loginWithToken, child: const Text('登录并激活账号')),
                if (_statusMessage != null) ...[
                  const SizedBox(height: 8),
                  Text(_statusMessage!, style: Theme.of(context).textTheme.bodySmall),
                ],
              ],
            ),
          ),
        ),
      ],
    );
  }
}
