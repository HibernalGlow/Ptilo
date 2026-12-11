import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_network_direct/venire_network_direct.dart';

part 'ptilo_direct_test_runner.dart';
part 'ptilo_direct_test_widgets.dart';

enum _DirectTestMode { autoTune, layeredProbe, classicDiagnostics }

/// 统一网络直连测试中心（桌面端 + 移动端共用同一套 Rust 直连自动调优引擎）：
/// - 整合原版 Shaft 直连测试、Parfait 5 层探针/图床竞速、旧版四维诊断与新版 Rust AutoTuner；
/// - 默认勾选「绕过应用和系统代理」，方便代理环境下直接实测纯直连可用性；
/// - 展示 Rust AutoTuner 实时档位（ECH Front / Origin No-SNI / Standard）、延迟与 OriginBook。
class PtiloDirectTestPane extends StatefulWidget {
  const PtiloDirectTestPane({
    super.key,
    required this.controller,
    required this.settingsStore,
    required this.onBack,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final VoidCallback onBack;

  @override
  State<PtiloDirectTestPane> createState() => _PtiloDirectTestPaneState();
}

class _PtiloDirectTestPaneState extends State<PtiloDirectTestPane> {
  final TextEditingController _illustCtrl = TextEditingController();
  _DirectTestMode _mode = _DirectTestMode.autoTune;
  bool _bypassProxy = true;
  bool _skipImage = false;
  bool _running = false;
  bool _resetting = false;
  bool _showLog = false;
  bool _logCopied = false;
  bool _hasRunOnce = false;
  String? _overallTitle;
  String? _overallSubtitle;
  String? _bestImageHostMode;
  Map<String, Object?>? _tunerStats;
  List<_DirectTargetReportView> _targets = const [];
  String _rawLog = '';

  @override
  void initState() {
    super.initState();
    _loadTunerStats();
  }

  @override
  void dispose() {
    _illustCtrl.dispose();
    super.dispose();
  }

  bool get _invalidIllustId {
    final text = _illustCtrl.text.trim();
    if (text.isEmpty) return false;
    final parsed = int.tryParse(text);
    return parsed == null || parsed <= 0;
  }

  Future<void> _loadTunerStats() async {
    if (!widget.controller.isLiveBackend) return;
    try {
      final stats = await widget.controller.client.getTunerStatsRust();
      if (mounted) {
        setState(() => _tunerStats = stats);
      }
    } catch (_) {}
  }

  Future<void> _resetNetworkCaches() async {
    if (_running || _resetting) return;
    setState(() => _resetting = true);
    try {
      PtiloImageCacheCoordinator.instance.clearFailures();
      if (widget.controller.isLiveBackend) {
        await widget.controller.client.notifyNetworkChangeRust();
        await _loadTunerStats();
      }
      if (!mounted) return;
      setState(() {
        _overallTitle = ptiloL10n(
          context,
          '已重置网络与图片失败缓存',
          'Network & image failure caches reset',
        );
        _overallSubtitle = ptiloL10n(
          context,
          '已清空 Rust DoH/ECH 缓存、AutoTuner 冷却与连接池，可直接重新测试。',
          'Cleared Rust DoH/ECH caches, AutoTuner cooldowns, and pools.',
        );
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _overallTitle = t.ptilo.test_failed_e(ph1: e);
        _overallSubtitle = null;
      });
    } finally {
      if (mounted) setState(() => _resetting = false);
    }
  }

  void _updateState(VoidCallback fn) {
    if (mounted) setState(fn);
  }

  Future<void> _startSelectedTest({bool illustOnly = false}) async {
    if (illustOnly) {
      await _runClassicDiagnostics(illustOnly: true);
      return;
    }
    switch (_mode) {
      case _DirectTestMode.autoTune:
        await _runAutoTuneTest();
      case _DirectTestMode.layeredProbe:
        await _runLayeredProbe();
      case _DirectTestMode.classicDiagnostics:
        await _runClassicDiagnostics(illustOnly: false);
    }
  }

  String _tierDisplayName(BuildContext context, String raw) =>
      switch (raw.trim().toLowerCase()) {
        'ech_front' => ptiloL10n(context, 'ECH 前置直连', 'ECH Front'),
        'ech_cdn_alias' => ptiloL10n(context, 'ECH CDN 别名直连', 'ECH CDN Alias'),
        'no_sni_origin_h1' || 'origin_no_sni' => ptiloL10n(
          context,
          '源站 No-SNI (H1)',
          'Origin No-SNI (H1)',
        ),
        'no_sni_origin_insecure' || 'origin_no_sni_insecure' => ptiloL10n(
          context,
          '源站 No-SNI 兼容',
          'Origin No-SNI (Compat)',
        ),
        'doh_real_sni' => ptiloL10n(context, 'DoH 直连', 'DoH Direct'),
        'direct_system' || 'standard' => ptiloL10n(
          context,
          '标准 HTTPS',
          'Standard HTTPS',
        ),
        _ => raw,
      };

  String _targetDisplayName(BuildContext context, String raw) =>
      switch (raw.trim().toLowerCase()) {
        'appapi' || 'app_api' => 'App API (app-api.pixiv.net)',
        'oauth' || 'o_auth' => 'OAuth (oauth.secure.pixiv.net)',
        'web' => 'Web (www.pixiv.net)',
        'image' => t.ptilo.official_image_host_i_pximg_net,
        _ => raw,
      };

  String _imageHostDisplayName(String code) => switch (code) {
    'AUTO' => t.ptilo.image_host_auto_race,
    'PIXIV_CAT' => t.ptilo.pixiv_cat_mirror,
    'PIXIV_RE' => t.ptilo.pixiv_re_mirror,
    'PIXIV_NL' => t.ptilo.pixiv_nl_mirror,
    'CUSTOM' => t.ptilo.custom_reverse_proxy,
    _ => t.ptilo.official_native_i_pximg_net,
  };

  String _proxyDisplayName(String code) => switch (code) {
    'DIRECT' => t.ptilo.direct_no_proxy,
    'HTTP' => 'HTTP',
    'SOCKS5' => 'SOCKS5',
    _ => t.ptilo.follow_system,
  };

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final store = widget.settingsStore;

    final effectiveDirect =
        _bypassProxy ||
        (store.hasKey('network.directConnect')
            ? store.boolValue('network.directConnect', true)
            : store.boolValue('network.direct_connect', true));
    final effectiveSecureDns =
        _bypassProxy ||
        (store.hasKey('network.useSecureDns')
            ? store.boolValue('network.useSecureDns', true)
            : store.boolValue('network.secure_dns', true));
    final effectiveImageHost = _bypassProxy
        ? 'PIXIV'
        : (store.hasKey('network.imageHostMode')
              ? store.stringValue('network.imageHostMode', 'PIXIV')
              : store.stringValue('network.image_host_mode', 'PIXIV'));
    final effectiveProxyType = _bypassProxy
        ? 'DIRECT'
        : store.stringValue('network.desktopProxyType', 'SYSTEM');

    final tunerTargets = _tunerStats?['targets'] is Map
        ? Map<String, Object?>.from(_tunerStats!['targets'] as Map)
        : const <String, Object?>{};

    return VenireExpressiveThemeBridge(
      child: Material(
        color: ptiloSettingsPaneBackground(scheme),
        child: Column(
          key: const ValueKey('ptilo_direct_test_pane'),
          children: [
            Expanded(
              child: Align(
                alignment: Alignment.topCenter,
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 720),
                  child: ListView(
                    padding: const EdgeInsets.fromLTRB(20, 16, 20, 20),
                    children: [
                      Align(
                        alignment: Alignment.centerLeft,
                        child: IconButton.filledTonal(
                          key: const ValueKey('direct_test_back_btn'),
                          onPressed: widget.onBack,
                          icon: const GlyphIcon(AppGlyphs.arrowBack, size: 20),
                          tooltip: t.ptilo.back_to_network_settings,
                        ),
                      ),
                      const SizedBox(height: 12),
                      Text(
                        ptiloL10n(
                          context,
                          '网络直连测试',
                          'Direct Connection Test',
                        ),
                        style: textTheme.headlineLarge?.copyWith(
                          fontWeight: FontWeight.w500,
                          color: scheme.onSurface,
                        ),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        ptiloL10n(
                          context,
                          'Rust 自适应直连调优、5 层探针与图床竞速（桌面端与移动端统一引擎）',
                          'Unified Rust AutoTuner, 5-layer probe & image host race (Desktop & Mobile)',
                        ),
                        style: textTheme.bodyMedium?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                      const SizedBox(height: 18),
                      // 当前引擎与配置摘要卡片
                      Material(
                        color: scheme.surfaceContainerHigh,
                        borderRadius: BorderRadius.circular(28),
                        child: Padding(
                          padding: const EdgeInsets.all(20),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Row(
                                children: [
                                  GlyphIcon(AppGlyphs.connections, fill: 1.0, size: 20, color: scheme.primary),
                                  const SizedBox(width: 8),
                                  Expanded(
                                    child: Text(
                                      ptiloL10n(
                                        context,
                                        'Rust 直连引擎 · ${widget.controller.client.transport.transportName}',
                                        'Rust Direct Engine · ${widget.controller.client.transport.transportName}',
                                      ),
                                      style: textTheme.titleMedium?.copyWith(
                                        fontWeight: FontWeight.w700,
                                      ),
                                    ),
                                  ),
                                ],
                              ),
                              const SizedBox(height: 10),
                              Wrap(
                                spacing: 12,
                                runSpacing: 4,
                                children: [
                                  Text(
                                    '${ptiloL10n(context, '直连', 'Direct')} ${effectiveDirect ? ptiloL10n(context, '开', 'on') : ptiloL10n(context, '关', 'off')}',
                                    style: textTheme.bodyMedium?.copyWith(
                                      fontWeight: FontWeight.w600,
                                    ),
                                  ),
                                  Text(
                                    '${ptiloL10n(context, '安全 DNS', 'Secure DNS')} ${effectiveSecureDns ? ptiloL10n(context, '开', 'on') : ptiloL10n(context, '关', 'off')}',
                                    style: textTheme.bodyMedium?.copyWith(
                                      fontWeight: FontWeight.w600,
                                    ),
                                  ),
                                  Text(
                                    t.ptilo.proxy_proxydisplayname_effectiveproxytype(
                                      ph1: _proxyDisplayName(
                                        effectiveProxyType,
                                      ),
                                    ),
                                    style: textTheme.bodyMedium,
                                  ),
                                ],
                              ),
                              const SizedBox(height: 6),
                              Text(
                                t.ptilo
                                    .image_source_imagehostdisplayname_effectiveimagehost(
                                      ph1: _imageHostDisplayName(
                                        effectiveImageHost,
                                      ),
                                    ),
                                style: textTheme.bodyMedium,
                              ),
                              if (tunerTargets.isNotEmpty) ...[
                                const SizedBox(height: 12),
                                Wrap(
                                  spacing: 8,
                                  runSpacing: 6,
                                  children: [
                                    for (final key in const [
                                      'appApi',
                                      'oauth',
                                      'web',
                                      'image',
                                    ])
                                      if (tunerTargets[key] is Map)
                                        _TunerTierChip(
                                          label:
                                              '${_shortTargetLabel(key)} · ${_tierDisplayName(context, (tunerTargets[key] as Map)['bestTier']?.toString() ?? '-')}',
                                        ),
                                  ],
                                ),
                              ],
                            ],
                          ),
                        ),
                      ),
                      const SizedBox(height: 14),
                      // 测试模式切换（三合一）
                      Wrap(
                        spacing: 8,
                        runSpacing: 8,
                        children: [
                          VenireAnimatedPill(
                            key: const ValueKey('direct_test_mode_autotune'),
                            label: ptiloL10n(
                              context,
                              '自适应调优直连',
                              'Auto-Tune Direct',
                            ),
                            selected: _mode == _DirectTestMode.autoTune,
                            onTap: () {
                              if (!_running) {
                                setState(
                                  () => _mode = _DirectTestMode.autoTune,
                                );
                              }
                            },
                          ),
                          VenireAnimatedPill(
                            key: const ValueKey('direct_test_mode_layered'),
                            label: ptiloL10n(
                              context,
                              '5 层探针与图床竞速',
                              '5-Layer & Image Race',
                            ),
                            selected: _mode == _DirectTestMode.layeredProbe,
                            onTap: () {
                              if (!_running) {
                                setState(
                                  () => _mode = _DirectTestMode.layeredProbe,
                                );
                              }
                            },
                          ),
                          VenireAnimatedPill(
                            key: const ValueKey('direct_test_mode_classic'),
                            label: ptiloL10n(
                              context,
                              '逐项连通诊断',
                              'Endpoint Diagnostics',
                            ),
                            selected:
                                _mode == _DirectTestMode.classicDiagnostics,
                            onTap: () {
                              if (!_running) {
                                setState(
                                  () => _mode =
                                      _DirectTestMode.classicDiagnostics,
                                );
                              }
                            },
                          ),
                        ],
                      ),
                      const SizedBox(height: 10),
                      // 两个开关行
                      _DirectTestCheckboxRow(
                        key: const ValueKey('direct_test_bypass_proxy'),
                        checked: _bypassProxy,
                        enabled: !_running,
                        title: t.ptilo.bypass_app_and_system_proxies,
                        description: ptiloL10n(
                          context,
                          '忽略应用代理与系统 HTTP/SOCKS 代理，强制以纯直连 + DoH + ECH 实测',
                          'Ignore app & system proxies and probe pure direct + DoH + ECH connectivity',
                        ),
                        onChanged: (v) => setState(() => _bypassProxy = v),
                      ),
                      if (_bypassProxy)
                        Padding(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 16,
                            vertical: 4,
                          ),
                          child: Text(
                            t
                                .ptilo
                                .system_vpn_or_tun_may_still_forward_traffic_judge_together_with_device_routing,
                            style: textTheme.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ),
                      _DirectTestCheckboxRow(
                        key: const ValueKey('direct_test_skip_image'),
                        checked: _skipImage,
                        enabled: !_running,
                        title: t.ptilo.skip_image_download,
                        description: t
                            .ptilo
                            .only_check_dns_api_and_handshake_connectivity,
                        onChanged: (v) => setState(() => _skipImage = v),
                      ),
                      const SizedBox(height: 12),
                      // 测试结果总览卡
                      if (_running || _overallTitle != null) ...[
                        Material(
                          color: scheme.secondaryContainer,
                          borderRadius: BorderRadius.circular(28),
                          child: Padding(
                            padding: const EdgeInsets.all(20),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                if (_running) ...[
                                  const M3EProgressIndicator.linear(),
                                  const SizedBox(height: 10),
                                ],
                                Text(
                                  _overallTitle ?? '',
                                  style: textTheme.titleLarge?.copyWith(
                                    color: scheme.onSecondaryContainer,
                                  ),
                                ),
                                if (_overallSubtitle != null) ...[
                                  const SizedBox(height: 4),
                                  Text(
                                    _overallSubtitle!,
                                    style: textTheme.bodyMedium?.copyWith(
                                      color: scheme.onSecondaryContainer,
                                    ),
                                  ),
                                ],
                                if (_bestImageHostMode != null &&
                                    _bestImageHostMode!.isNotEmpty) ...[
                                  const SizedBox(height: 12),
                                  Wrap(
                                    spacing: 8,
                                    runSpacing: 8,
                                    children: [
                                      FilledButton.tonal(
                                        onPressed: () =>
                                            store.setValue(
                                              'network.imageHostMode',
                                              'AUTO',
                                            ),
                                        style: FilledButton.styleFrom(
                                          shape: const StadiumBorder(),
                                          visualDensity: VisualDensity.compact,
                                        ),
                                        child: Text(
                                          t.ptilo.image_host_apply_auto,
                                        ),
                                      ),
                                      OutlinedButton(
                                        onPressed: () => store.setValue(
                                          'network.imageHostMode',
                                          _bestImageHostMode!,
                                        ),
                                        style: OutlinedButton.styleFrom(
                                          shape: const StadiumBorder(),
                                          visualDensity: VisualDensity.compact,
                                        ),
                                        child: Text(
                                          ptiloL10n(
                                            context,
                                            '应用最快源: $_bestImageHostMode',
                                            'Apply Fastest: $_bestImageHostMode',
                                          ),
                                        ),
                                      ),
                                    ],
                                  ),
                                ],
                              ],
                            ),
                          ),
                        ),
                        const SizedBox(height: 12),
                      ],
                      // 逐目标诊断结果卡片
                      for (final report in _targets) ...[
                        _DirectTargetResultCard(report: report),
                        const SizedBox(height: 12),
                      ],
                      // 作品 API 探测 OutlinedCard（28dp）
                      Card.outlined(
                        margin: EdgeInsets.zero,
                        shape: RoundedRectangleBorder(
                          borderRadius: BorderRadius.circular(28),
                          side: BorderSide(color: scheme.outlineVariant),
                        ),
                        color: scheme.surface,
                        child: Padding(
                          padding: const EdgeInsets.all(16),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                t.ptilo.artwork_api_probe,
                                style: textTheme.titleMedium,
                              ),
                              const SizedBox(height: 12),
                              TextField(
                                key: const ValueKey('direct_test_illust_id'),
                                controller: _illustCtrl,
                                enabled: !_running,
                                keyboardType: TextInputType.number,
                                onChanged: (_) => setState(() {}),
                                decoration: InputDecoration(
                                  labelText: t
                                      .ptilo
                                      .artwork_id_optional_sign_in_required,
                                  errorText: _invalidIllustId
                                      ? t.ptilo.enter_a_positive_integer_id
                                      : null,
                                  border: OutlineInputBorder(
                                    borderRadius: BorderRadius.circular(16),
                                  ),
                                ),
                              ),
                              const SizedBox(height: 12),
                              OutlinedButton(
                                key: const ValueKey(
                                  'direct_test_probe_illust_btn',
                                ),
                                onPressed:
                                    !_running &&
                                        !_invalidIllustId &&
                                        _illustCtrl.text.trim().isNotEmpty
                                    ? () => _startSelectedTest(illustOnly: true)
                                    : null,
                                style: OutlinedButton.styleFrom(
                                  minimumSize: const Size(0, 44),
                                ),
                                child: Text(t.ptilo.test_artwork_api),
                              ),
                            ],
                          ),
                        ),
                      ),
                      if (_rawLog.isNotEmpty) ...[
                        const SizedBox(height: 12),
                        Align(
                          alignment: Alignment.centerLeft,
                          child: TextButton(
                            onPressed: () =>
                                setState(() => _showLog = !_showLog),
                            child: Text(
                              _showLog
                                  ? t.ptilo.collapse_raw_logs
                                  : t.ptilo.expand_raw_logs,
                            ),
                          ),
                        ),
                        if (_showLog)
                          SelectableText(
                            _rawLog,
                            style: textTheme.bodySmall?.copyWith(
                              fontFamily: 'monospace',
                            ),
                          ),
                      ],
                    ],
                  ),
                ),
              ),
            ),
            // 底部全宽 surfaceContainer 操作栏
            Material(
              color: scheme.surfaceContainer,
              child: Align(
                alignment: Alignment.center,
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 720),
                  child: Align(
                    alignment: Alignment.centerLeft,
                    child: Padding(
                      padding: const EdgeInsets.fromLTRB(20, 12, 20, 20),
                      child: Wrap(
                        spacing: 8,
                        runSpacing: 8,
                        children: [
                          FilledButton(
                            key: const ValueKey('direct_test_start_btn'),
                            onPressed: !_running && !_invalidIllustId
                                ? () => _startSelectedTest()
                                : null,
                            style: FilledButton.styleFrom(
                              minimumSize: const Size(0, 44),
                            ),
                            child: Text(
                              _hasRunOnce
                                  ? t.ptilo.re_test
                                  : t.ptilo.start_test,
                            ),
                          ),
                          FilledButton.tonal(
                            key: const ValueKey('direct_test_reset_cache_btn'),
                            onPressed: !_running && !_resetting
                                ? _resetNetworkCaches
                                : null,
                            style: FilledButton.styleFrom(
                              minimumSize: const Size(0, 44),
                            ),
                            child: Text(
                              ptiloL10n(context, '重置网络缓存', 'Reset Caches'),
                            ),
                          ),
                          if (_running)
                            OutlinedButton(
                              onPressed: () => setState(() => _running = false),
                              style: OutlinedButton.styleFrom(
                                minimumSize: const Size(0, 44),
                              ),
                              child: Text(t.ptilo.cancel),
                            ),
                          OutlinedButton(
                            key: const ValueKey('direct_test_copy_log_btn'),
                            onPressed: _rawLog.isNotEmpty
                                ? () async {
                                    await Clipboard.setData(
                                      ClipboardData(text: _rawLog),
                                    );
                                    if (mounted) {
                                      setState(() => _logCopied = true);
                                    }
                                  }
                                : null,
                            style: OutlinedButton.styleFrom(
                              minimumSize: const Size(0, 44),
                            ),
                            child: Text(
                              _logCopied
                                  ? t.ptilo.logs_copied
                                  : t.ptilo.copy_logs,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  String _shortTargetLabel(String key) => switch (key) {
    'appApi' => 'App API',
    'oauth' => 'OAuth',
    'web' => 'Web',
    'image' => 'Image',
    _ => key,
  };
}
