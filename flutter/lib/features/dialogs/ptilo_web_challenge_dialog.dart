import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 宿主可选注入的原生 WebView（Android WebView / macOS WKWebView / Windows WebView2）
/// 过盾捕获结果。
class PtiloWebViewCaptureResult {
  const PtiloWebViewCaptureResult({
    required this.cookie,
    this.userAgent,
    this.referer,
  });

  final String cookie;
  final String? userAgent;
  final String? referer;
}

typedef PtiloNativeWebViewLauncher =
    Future<PtiloWebViewCaptureResult?> Function({
      required String url,
      required String recommendedUserAgent,
      required List<String> expectedCookies,
    });

/// 自适应弹出桌面端 Dialog / 移动端 BottomSheet 网页过盾（Cloudflare / WAF）与 Cookie/UA 同步面板。
/// 全部持久化与自动注入由 Rust `booru.challenge_plan` / `booru.session.*` 接管。
Future<bool?> showPtiloWebChallengeSheet(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required String sourceId,
  String? sourceDisplayName,
  PtiloNativeWebViewLauncher? nativeWebViewLauncher,
  VoidCallback? onSessionSynced,
}) {
  final isDesktop = MediaQuery.sizeOf(context).width >= 700;
  final child = PtiloWebChallengePanel(
    controller: controller,
    sourceId: sourceId,
    sourceDisplayName: sourceDisplayName,
    nativeWebViewLauncher: nativeWebViewLauncher,
    onSessionSynced: onSessionSynced,
    isSheet: !isDesktop,
  );
  if (isDesktop) {
    return showDialog<bool>(
      context: context,
      builder: (_) => Dialog(
        shape: VenireShapes.islandShape,
        clipBehavior: Clip.antiAlias,
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 560, maxHeight: 680),
          child: child,
        ),
      ),
    );
  }
  return showModalBottomSheet<bool>(
    context: context,
    isScrollControlled: true,
    useSafeArea: true,
    showDragHandle: true,
    builder: (_) => Padding(
      padding: EdgeInsets.only(bottom: MediaQuery.viewInsetsOf(context).bottom),
      child: FractionallySizedBox(heightFactor: 0.88, child: child),
    ),
  );
}

class PtiloWebChallengePanel extends StatefulWidget {
  const PtiloWebChallengePanel({
    super.key,
    required this.controller,
    required this.sourceId,
    this.sourceDisplayName,
    this.nativeWebViewLauncher,
    this.onSessionSynced,
    this.isSheet = false,
  });

  final PtiloWorkspaceController controller;
  final String sourceId;
  final String? sourceDisplayName;
  final PtiloNativeWebViewLauncher? nativeWebViewLauncher;
  final VoidCallback? onSessionSynced;
  final bool isSheet;

  @override
  State<PtiloWebChallengePanel> createState() => _PtiloWebChallengePanelState();
}

class _PtiloWebChallengePanelState extends State<PtiloWebChallengePanel> {
  final TextEditingController _cookieCtrl = TextEditingController();
  final TextEditingController _uaCtrl = TextEditingController();

  bool _loading = true;
  bool _saving = false;
  bool _launchingWebView = false;
  int _ttlSeconds = 86400; // 24h
  String? _statusMessage;
  bool _statusIsError = false;
  Map<String, Object?>? _plan;

  @override
  void initState() {
    super.initState();
    _loadPlan();
  }

  @override
  void dispose() {
    _cookieCtrl.dispose();
    _uaCtrl.dispose();
    super.dispose();
  }

  Future<void> _loadPlan() async {
    setState(() {
      _loading = true;
      _statusMessage = null;
      _statusIsError = false;
    });
    try {
      final plan = await widget.controller.planWebChallengeForSource(
        widget.sourceId,
      );
      if (!mounted) return;
      final current = plan?['currentSession'];
      final currentMap = current is Map ? current.cast<String, Object?>() : null;
      if (currentMap != null) {
        final c = (currentMap['cookie'] as String?) ?? '';
        final u = (currentMap['userAgent'] as String?) ?? '';
        if (c.isNotEmpty) _cookieCtrl.text = c;
        if (u.isNotEmpty) _uaCtrl.text = u;
      }
      if (_uaCtrl.text.trim().isEmpty) {
        _uaCtrl.text = (plan?['recommendedUserAgent'] as String?) ?? '';
      }
      setState(() {
        _plan = plan;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _statusMessage = '读取过盾状态失败：$e';
        _statusIsError = true;
      });
    }
  }

  Future<void> _launchNativeWebView() async {
    final launcher = widget.nativeWebViewLauncher;
    if (launcher == null) return;
    final url = (_plan?['challengeUrl'] as String?) ?? '';
    if (url.isEmpty) return;
    setState(() {
      _launchingWebView = true;
      _statusMessage = null;
      _statusIsError = false;
    });
    try {
      final expected = [
        if (_plan?['expectedClearanceCookies'] is List)
          for (final item in _plan!['expectedClearanceCookies'] as List)
            if (item is String && item.isNotEmpty) item,
      ];
      final captured = await launcher(
        url: url,
        recommendedUserAgent: _uaCtrl.text.trim(),
        expectedCookies: expected,
      );
      if (!mounted) return;
      if (captured != null && captured.cookie.trim().isNotEmpty) {
        _cookieCtrl.text = captured.cookie.trim();
        if (captured.userAgent != null &&
            captured.userAgent!.trim().isNotEmpty) {
          _uaCtrl.text = captured.userAgent!.trim();
        }
        await _saveSession();
      }
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _statusMessage = '原生 WebView 过盾失败：$e';
        _statusIsError = true;
      });
    } finally {
      if (mounted) {
        setState(() => _launchingWebView = false);
      }
    }
  }

  Future<void> _saveSession() async {
    final cookie = _cookieCtrl.text.trim();
    if (cookie.isEmpty) {
      setState(() {
        _statusMessage = '请先粘贴通过浏览器或 WebView 获取的 Cookie（例如 cf_clearance=...）';
        _statusIsError = true;
      });
      return;
    }
    setState(() {
      _saving = true;
      _statusMessage = null;
      _statusIsError = false;
    });
    try {
      final challengeUrl = (_plan?['challengeUrl'] as String?) ?? '';
      await widget.controller.syncWebViewSessionForSource(
        sourceId: widget.sourceId,
        cookie: cookie,
        userAgent: _uaCtrl.text.trim(),
        referer: challengeUrl.isEmpty ? null : '$challengeUrl/',
        ttlSeconds: _ttlSeconds,
      );
      await _loadPlan();
      if (!mounted) return;
      setState(() {
        _saving = false;
        _statusMessage = '已同步 Cookie 与 User-Agent 至 Rust 会话存储，后续搜索与下载将自动携带';
        _statusIsError = false;
      });
      widget.onSessionSynced?.call();
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _saving = false;
        _statusMessage = '保存会话失败：$e';
        _statusIsError = true;
      });
    }
  }

  Future<void> _clearSession() async {
    setState(() {
      _saving = true;
      _statusMessage = null;
      _statusIsError = false;
    });
    try {
      await widget.controller.client.clearExternalSiteSessionRust(
        sourceId: widget.sourceId,
      );
      _cookieCtrl.clear();
      await _loadPlan();
      if (!mounted) return;
      setState(() {
        _saving = false;
        _statusMessage = '已清除该站点的过盾 Cookie 会话';
        _statusIsError = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _saving = false;
        _statusMessage = '清除会话失败：$e';
        _statusIsError = true;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final title = widget.sourceDisplayName ?? widget.sourceId;
    final challengeUrl = (_plan?['challengeUrl'] as String?) ?? '';
    final hasActive = (_plan?['hasActiveSession'] as bool?) ?? false;
    final expired = (_plan?['sessionExpired'] as bool?) ?? false;
    final expectedCookies = [
      if (_plan?['expectedClearanceCookies'] is List)
        for (final c in _plan!['expectedClearanceCookies'] as List)
          if (c is String) c,
    ];
    final currentMap = _plan?['currentSession'] is Map
        ? (_plan!['currentSession'] as Map).cast<String, Object?>()
        : null;
    final clearedCookies = [
      if (currentMap?['clearanceCookies'] is List)
        for (final c in currentMap!['clearanceCookies'] as List)
          if (c is String) c,
    ];

    final statusLabel = hasActive
        ? '已过盾活跃'
        : expired
        ? '会话已过期'
        : '未过盾';
    final statusColor = hasActive
        ? scheme.primaryContainer
        : expired
        ? scheme.errorContainer
        : scheme.surfaceContainerHighest;

    return Column(
      key: const ValueKey('ptilo_web_challenge_panel'),
      mainAxisSize: MainAxisSize.min,
      children: [
        Padding(
          padding: EdgeInsets.fromLTRB(20, widget.isSheet ? 4 : 18, 12, 10),
          child: Row(
            children: [
              Icon(Icons.verified_user_outlined, color: scheme.primary),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      '网页过盾与会话同步 · $title',
                      style: textTheme.titleMedium?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    Text(
                      'Cloudflare / WAF 凭据将持久化于 Rust 内核并自动注入请求头',
                      style: textTheme.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
              Container(
                key: const ValueKey('ptilo_web_challenge_status_badge'),
                padding: const EdgeInsets.symmetric(
                  horizontal: 10,
                  vertical: 4,
                ),
                decoration: BoxDecoration(
                  color: statusColor,
                  borderRadius: BorderRadius.circular(999),
                ),
                child: Text(
                  statusLabel,
                  style: textTheme.labelSmall?.copyWith(
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
              if (!widget.isSheet)
                IconButton(
                  onPressed: () => Navigator.of(context).pop(false),
                  icon: const Icon(Icons.close_rounded),
                ),
            ],
          ),
        ),
        const Divider(height: 1),
        Expanded(
          child: _loading
              ? const Center(child: CircularProgressIndicator())
              : ListView(
                  padding: const EdgeInsets.fromLTRB(20, 14, 20, 16),
                  children: [
                    Container(
                      padding: const EdgeInsets.all(12),
                      decoration: BoxDecoration(
                        color: scheme.surfaceContainerLow,
                        borderRadius: BorderRadius.circular(16),
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            children: [
                              Expanded(
                                child: SelectableText(
                                  challengeUrl.isEmpty
                                      ? '未配置站点基础地址'
                                      : challengeUrl,
                                  key: const ValueKey(
                                    'ptilo_web_challenge_url_text',
                                  ),
                                  style: textTheme.bodyMedium?.copyWith(
                                    color: scheme.primary,
                                    fontWeight: FontWeight.w600,
                                  ),
                                ),
                              ),
                              IconButton(
                                tooltip: '复制过盾链接',
                                onPressed: challengeUrl.isEmpty
                                    ? null
                                    : () => Clipboard.setData(
                                        ClipboardData(text: challengeUrl),
                                      ),
                                icon: const Icon(Icons.copy_rounded, size: 18),
                              ),
                            ],
                          ),
                          if (expectedCookies.isNotEmpty) ...[
                            const SizedBox(height: 6),
                            Wrap(
                              spacing: 6,
                              runSpacing: 6,
                              children: [
                                for (final name in expectedCookies)
                                  Chip(
                                    visualDensity: VisualDensity.compact,
                                    avatar: Icon(
                                      clearedCookies.contains(name)
                                          ? Icons.check_circle_rounded
                                          : Icons.cookie_outlined,
                                      size: 14,
                                    ),
                                    label: Text(name),
                                  ),
                              ],
                            ),
                          ],
                          if (widget.nativeWebViewLauncher != null) ...[
                            const SizedBox(height: 10),
                            FilledButton.tonalIcon(
                              key: const ValueKey(
                                'ptilo_web_challenge_launch_webview_btn',
                              ),
                              onPressed: _launchingWebView
                                  ? null
                                  : _launchNativeWebView,
                              icon: const Icon(Icons.open_in_browser_rounded),
                              label: Text(
                                _launchingWebView
                                    ? '正在打开内置 WebView...'
                                    : '打开内置 WebView 自动捕获 Cookie',
                              ),
                            ),
                          ],
                        ],
                      ),
                    ),
                    const SizedBox(height: 14),
                    TextField(
                      key: const ValueKey('ptilo_web_challenge_cookie_field'),
                      controller: _cookieCtrl,
                      minLines: 2,
                      maxLines: 4,
                      decoration: const InputDecoration(
                        labelText: 'Cookie 请求头（例如 cf_clearance=...; __cf_bm=...）',
                        border: OutlineInputBorder(),
                      ),
                    ),
                    const SizedBox(height: 12),
                    TextField(
                      key: const ValueKey('ptilo_web_challenge_ua_field'),
                      controller: _uaCtrl,
                      maxLines: 2,
                      decoration: const InputDecoration(
                        labelText: 'User-Agent（需与过盾浏览器一致）',
                        border: OutlineInputBorder(),
                      ),
                    ),
                    const SizedBox(height: 12),
                    Row(
                      children: [
                        Text('有效时长：', style: textTheme.labelMedium),
                        const SizedBox(width: 8),
                        for (final entry in const [
                          (86400, '24 小时'),
                          (604800, '7 天'),
                          (2592000, '30 天'),
                        ])
                          Padding(
                            padding: const EdgeInsets.only(right: 6),
                            child: ChoiceChip(
                              label: Text(entry.$2),
                              selected: _ttlSeconds == entry.$1,
                              onSelected: (_) =>
                                  setState(() => _ttlSeconds = entry.$1),
                            ),
                          ),
                      ],
                    ),
                    if (_statusMessage != null) ...[
                      const SizedBox(height: 12),
                      Container(
                        key: const ValueKey('ptilo_web_challenge_feedback'),
                        padding: const EdgeInsets.all(10),
                        decoration: BoxDecoration(
                          color: _statusIsError
                              ? scheme.errorContainer
                              : scheme.secondaryContainer,
                          borderRadius: BorderRadius.circular(12),
                        ),
                        child: Text(
                          _statusMessage!,
                          style: textTheme.bodySmall?.copyWith(
                            color: _statusIsError
                                ? scheme.onErrorContainer
                                : scheme.onSecondaryContainer,
                          ),
                        ),
                      ),
                    ],
                  ],
                ),
        ),
        const Divider(height: 1),
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 10, 16, 12),
          child: Row(
            children: [
              TextButton.icon(
                key: const ValueKey('ptilo_web_challenge_clear_btn'),
                onPressed: _saving ? null : _clearSession,
                icon: const Icon(Icons.delete_outline_rounded, size: 18),
                label: const Text('清除会话'),
              ),
              const Spacer(),
              FilledButton.icon(
                key: const ValueKey('ptilo_web_challenge_save_btn'),
                onPressed: _saving ? null : _saveSession,
                icon: const Icon(Icons.sync_rounded, size: 18),
                label: Text(_saving ? '同步中...' : '同步至 Rust'),
              ),
            ],
          ),
        ),
      ],
    );
  }
}
