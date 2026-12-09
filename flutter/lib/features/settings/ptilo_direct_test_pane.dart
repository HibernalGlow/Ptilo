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

  Future<void> _runAutoTuneTest() async {
    if (_running || _invalidIllustId) return;
    final illustId = int.tryParse(_illustCtrl.text.trim());
    setState(() {
      _running = true;
      _hasRunOnce = true;
      _logCopied = false;
      _bestImageHostMode = null;
      _overallTitle = t.ptilo.testing;
      _overallSubtitle = ptiloL10n(
        context,
        '正在通过 Rust 直连自动调优引擎探测 ECH / Origin No-SNI / 标准直连档位…',
        'Probing ECH / Origin No-SNI / Standard tiers via Rust AutoTuner…',
      );
      _targets = const [];
      _rawLog = '';
    });

    final reports = <_DirectTargetReportView>[];
    final logBuf = StringBuffer();

    try {
      if (widget.controller.isLiveBackend) {
        final report = await widget.controller.client.autoTuneDirectRust(
          includeImageProbe: !_skipImage,
          bypassProxy: _bypassProxy,
        );
        if (!mounted) return;
        final tuner = report['tuner'];
        if (tuner is Map<String, Object?>) {
          _tunerStats = tuner;
        }
        final probes = (report['probes'] as List<Object?>? ?? const [])
            .whereType<Map>();
        var okCount = 0;
        var totalCount = 0;
        for (final p in probes) {
          totalCount++;
          final ok = p['ok'] == true;
          if (ok) okCount++;
          final target = p['target']?.toString() ?? 'unknown';
          final tier = p['tier']?.toString() ?? '-';
          final elapsedMs = p['elapsedMs'] ?? p['latencyMs'] ?? 0;
          final status = p['status'];
          final error = p['error']?.toString();
          final detailParts = <String>[
            '${ptiloL10n(context, '档位', 'Tier')}: ${_tierDisplayName(context, tier)}',
            '${elapsedMs}ms',
            if (status != null) 'HTTP $status',
            if (error != null && error.isNotEmpty) error,
          ];
          reports.add(
            _DirectTargetReportView(
              title: _targetDisplayName(context, target),
              statusLabel: ok ? t.ptilo.normal : t.ptilo.failed,
              subtitle: detailParts.join(' · '),
              steps: [
                _DirectStepView(
                  statusLabel: ok ? t.ptilo.pass : t.ptilo.failed,
                  label: _tierDisplayName(context, tier),
                  detail: detailParts.join(' · '),
                  isError: !ok,
                ),
              ],
            ),
          );
        }
        logBuf.writeln(const JsonEncoder.withIndent('  ').convert(report));

        if (illustId != null) {
          await _appendIllustProbe(illustId, reports, logBuf);
        }

        if (!mounted) return;
        final elapsed = report['elapsedMs'] ?? 0;
        final allOk = totalCount > 0 && okCount == totalCount;
        setState(() {
          _targets = reports;
          _rawLog = logBuf.toString().trimRight();
          _overallTitle = allOk
              ? ptiloL10n(
                  context,
                  '直连自动调优通过（$okCount/$totalCount）',
                  'Auto-tune passed ($okCount/$totalCount)',
                )
              : ptiloL10n(
                  context,
                  '部分直连目标异常（$okCount/$totalCount）',
                  'Partial direct connectivity ($okCount/$totalCount)',
                );
          _overallSubtitle = ptiloL10n(
            context,
            '总耗时 ${elapsed}ms · ${_bypassProxy ? '已绕过应用和系统代理' : '按当前代理策略执行'}',
            'Total ${elapsed}ms · ${_bypassProxy ? 'Bypassed app & system proxy' : 'Used active proxy policy'}',
          );
        });
      } else {
        await _runFallbackLoopbackProbes(illustId, reports, logBuf);
      }
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _overallTitle = t.ptilo.test_failed_e(ph1: e);
        _overallSubtitle = null;
        _rawLog = e.toString();
      });
    } finally {
      if (mounted) setState(() => _running = false);
    }
  }

  Future<void> _runLayeredProbe() async {
    if (_running || _invalidIllustId) return;
    final illustId = int.tryParse(_illustCtrl.text.trim());
    setState(() {
      _running = true;
      _hasRunOnce = true;
      _logCopied = false;
      _bestImageHostMode = null;
      _overallTitle = t.ptilo.layered_probe_action;
      _overallSubtitle = t.ptilo.layered_probe_running;
      _targets = const [];
      _rawLog = '';
    });

    final reports = <_DirectTargetReportView>[];
    final logBuf = StringBuffer();

    try {
      if (widget.controller.isLiveBackend) {
        final probe = await widget.controller.client
            .runLayeredConnectivityProbeRust(
              includeImageRace: !_skipImage,
              bypassProxy: _bypassProxy,
            );
        final rawLayers = probe['layers'];
        if (rawLayers is List) {
          for (final layer in rawLayers.whereType<Map>()) {
            final ok = layer['ok'] == true;
            final title =
                layer['title']?.toString() ??
                layer['layer']?.toString() ??
                'Layer';
            final ms = layer['latencyMs'];
            final detailParts = <String>[
              if (ms != null) '${ms}ms',
              if (layer['transport'] != null) '${layer['transport']}',
              if (layer['targetIp'] != null) '${layer['targetIp']}',
              if (layer['endpoint'] != null) '${layer['endpoint']}',
              if (layer['detail'] != null) '${layer['detail']}',
              if (layer['ips'] is List && (layer['ips'] as List).isNotEmpty)
                (layer['ips'] as List).join(', '),
            ];
            reports.add(
              _DirectTargetReportView(
                title: title,
                statusLabel: ok ? t.ptilo.normal : t.ptilo.failed,
                subtitle: detailParts.join(' · '),
                steps: [
                  _DirectStepView(
                    statusLabel: ok ? t.ptilo.pass : t.ptilo.failed,
                    label: layer['layer']?.toString() ?? title,
                    detail: detailParts.join(' · '),
                    isError: !ok,
                  ),
                ],
              ),
            );
          }
        }
        String? bestMode;
        final imageRace = probe['imageRace'];
        if (imageRace is Map && imageRace['results'] is List) {
          bestMode = imageRace['bestMode']?.toString();
          final steps = <_DirectStepView>[];
          for (final row in (imageRace['results'] as List).whereType<Map>()) {
            final ok = row['ok'] == true;
            steps.add(
              _DirectStepView(
                statusLabel: ok ? t.ptilo.pass : t.ptilo.failed,
                label: '${row['mode'] ?? ''}',
                detail: ok
                    ? '${row['latencyMs']}ms · ${row['speed'] ?? ''} · ${row['transport'] ?? ''}'
                    : '${row['error'] ?? t.ptilo.failed}',
                isError: !ok,
              ),
            );
          }
          reports.add(
            _DirectTargetReportView(
              title: t.ptilo.image_host_race_action,
              statusLabel: bestMode ?? 'PIXIV',
              subtitle:
                  '${t.ptilo.image_host_apply_auto}: ${bestMode ?? 'PIXIV'}',
              steps: steps,
            ),
          );
        }
        logBuf.writeln(const JsonEncoder.withIndent('  ').convert(probe));
        if (illustId != null) {
          await _appendIllustProbe(illustId, reports, logBuf);
        }
        if (!mounted) return;
        final ok = probe['ok'] == true;
        setState(() {
          _targets = reports;
          _bestImageHostMode = bestMode;
          _rawLog = logBuf.toString().trimRight();
          _overallTitle = ok
              ? t.ptilo.network_healthy
              : t.ptilo.some_links_abnormal;
          _overallSubtitle = probe['recommendation']?.toString();
        });
      } else {
        await _runFallbackLoopbackProbes(illustId, reports, logBuf);
      }
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _overallTitle = t.ptilo.test_failed_e(ph1: e);
        _overallSubtitle = null;
        _rawLog = e.toString();
      });
    } finally {
      if (mounted) setState(() => _running = false);
    }
  }

  Future<void> _runClassicDiagnostics({required bool illustOnly}) async {
    final illustText = _illustCtrl.text.trim();
    final illustId = int.tryParse(illustText);
    if (_running || _invalidIllustId || (illustOnly && illustId == null)) {
      return;
    }

    setState(() {
      _running = true;
      _hasRunOnce = true;
      _logCopied = false;
      _bestImageHostMode = null;
      _overallTitle = t.ptilo.testing;
      _overallSubtitle = ptiloL10n(
        context,
        '正在通过 Rust 引擎执行连通性与作品 API 诊断…',
        'Running Rust connectivity & artwork API diagnostics…',
      );
      _targets = const [];
      _rawLog = '';
    });

    final store = widget.settingsStore;
    final effectiveImageHost = _bypassProxy
        ? 'PIXIV'
        : (store.hasKey('network.imageHostMode')
              ? store.stringValue('network.imageHostMode', 'PIXIV')
              : store.stringValue('network.image_host_mode', 'PIXIV'));

    final reports = <_DirectTargetReportView>[];
    final logBuf = StringBuffer();

    try {
      if (!illustOnly) {
        if (widget.controller.isLiveBackend) {
          final diag = await widget.controller.client.diagnoseNetworkRust(
            bypassProxy: _bypassProxy,
            skipImage: _skipImage,
            imageHostMode: effectiveImageHost,
            imageHostDisplayName: _imageHostDisplayName(effectiveImageHost),
          );
          final rawItems = diag['items'];
          if (rawItems is List && rawItems.isNotEmpty) {
            for (final entry in rawItems.whereType<Map>()) {
              final name = entry['name']?.toString() ?? 'Probe';
              final success = entry['success'] == true;
              final message = entry['message']?.toString() ?? '';
              final targetUrl = entry['targetUrl']?.toString() ?? '';
              final transport = entry['transport']?.toString() ?? '';
              final latencyMs = entry['latencyMs'];
              final resolvedIps =
                  (entry['resolvedIps'] as List<Object?>? ?? const [])
                      .whereType<String>()
                      .toList(growable: false);
              final detailParts = <String>[
                if (targetUrl.isNotEmpty) targetUrl,
                if (transport.isNotEmpty) transport,
                if (latencyMs != null) '${latencyMs}ms',
                if (resolvedIps.isNotEmpty) resolvedIps.join(', '),
                if (message.isNotEmpty) message,
              ];
              reports.add(
                _DirectTargetReportView(
                  title: name,
                  statusLabel: success ? t.ptilo.normal : t.ptilo.failed,
                  subtitle: message.isNotEmpty
                      ? message
                      : (success
                            ? t.ptilo.backend_responded_successfully
                            : t.ptilo.call_failed),
                  steps: [
                    _DirectStepView(
                      statusLabel: success ? t.ptilo.pass : t.ptilo.failed,
                      label: transport.isNotEmpty
                          ? transport
                          : t.ptilo.direct_route_solving,
                      detail: detailParts.join(' · '),
                      isError: !success,
                    ),
                  ],
                ),
              );
            }
            logBuf.writeln(const JsonEncoder.withIndent('  ').convert(diag));
          }
        } else {
          await _runFallbackLoopbackProbes(null, reports, logBuf);
        }
      }

      if (illustId != null) {
        await _appendIllustProbe(illustId, reports, logBuf);
      }

      if (!mounted) return;
      final anyFail = reports.any((r) => r.statusLabel == t.ptilo.failed);
      setState(() {
        _targets = reports;
        _rawLog = logBuf.toString().trimRight();
        _overallTitle = anyFail
            ? t.ptilo.some_links_abnormal
            : t.ptilo.network_healthy;
        _overallSubtitle = anyFail
            ? t
                  .ptilo
                  .some_probe_items_returned_abnormal_results_expand_the_cards_below_for_details
            : t.ptilo.completed_reports_length_direct_backend_probes(
                ph1: reports.length,
              );
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _overallTitle = t.ptilo.test_failed_e(ph1: e);
        _overallSubtitle = null;
        _rawLog = e.toString();
      });
    } finally {
      if (mounted) setState(() => _running = false);
    }
  }

  Future<void> _runFallbackLoopbackProbes(
    int? illustId,
    List<_DirectTargetReportView> reports,
    StringBuffer logBuf,
  ) async {
    const resolver = DirectRouteResolver();
    final cfg = _bypassProxy
        ? DirectTransportConfig(
            mode: DirectTransportMode.rhttpSniBypass,
            dohPreset: widget.controller.directNetworkConfig.dohPreset,
          )
        : widget.controller.directNetworkConfig;
    final targets = <({String host, String title})>[
      (host: 'app-api.pixiv.net', title: 'App API (app-api.pixiv.net)'),
      (host: 'oauth.secure.pixiv.net', title: 'OAuth (oauth.secure.pixiv.net)'),
      if (!_skipImage)
        (host: 'i.pximg.net', title: t.ptilo.official_image_host_i_pximg_net),
    ];
    for (final tgt in targets) {
      final plan = resolver.resolve(host: tgt.host, config: cfg);
      reports.add(
        _DirectTargetReportView(
          title: tgt.title,
          statusLabel: t.ptilo.ready,
          subtitle:
              plan.fallbackReason ??
              ptiloL10n(
                context,
                '离线模拟模式：已校验路由规划',
                'Offline loopback mode: route plan verified',
              ),
          steps: [
            _DirectStepView(
              statusLabel: t.ptilo.pass,
              label: t.ptilo.direct_route_solving,
              detail:
                  'Channel: ${plan.effectiveMode.label} · DoH=${plan.dohEndpoint}',
            ),
          ],
        ),
      );
      logBuf.writeln('[${tgt.title}] mode=${plan.effectiveMode.name}');
    }
    final resp = await widget.controller.client.transport.invoke(
      'system.diagnostics',
    );
    if (!mounted) return;
    final diagJson = const JsonEncoder.withIndent(
      '  ',
    ).convert(resp.result ?? {'ok': resp.ok, 'error': resp.error?.message});
    reports.add(
      _DirectTargetReportView(
        title: ptiloL10n(
          context,
          'Rust 引擎连通自检 (system.diagnostics)',
          'Rust Engine Self-Check (system.diagnostics)',
        ),
        statusLabel: resp.ok ? t.ptilo.normal : t.ptilo.failed,
        subtitle: resp.ok
            ? t.ptilo.backend_responded_successfully
            : (resp.error?.message ?? t.ptilo.call_failed),
        steps: [
          _DirectStepView(
            statusLabel: resp.ok ? t.ptilo.pass : t.ptilo.failed,
            label: t.ptilo.bridge_rpc_diagnostic_output,
            detail: diagJson,
            isError: !resp.ok,
          ),
        ],
      ),
    );
    logBuf.writeln('\n[system.diagnostics]\n$diagJson');
    if (illustId != null) {
      await _appendIllustProbe(illustId, reports, logBuf);
    }
    if (!mounted) return;
    final anyFail = reports.any((r) => r.statusLabel == t.ptilo.failed);
    setState(() {
      _targets = reports;
      _rawLog = logBuf.toString().trimRight();
      _overallTitle = anyFail
          ? t.ptilo.some_links_abnormal
          : t.ptilo.network_healthy;
      _overallSubtitle = t.ptilo.completed_reports_length_direct_backend_probes(
        ph1: reports.length,
      );
    });
  }

  Future<void> _appendIllustProbe(
    int illustId,
    List<_DirectTargetReportView> reports,
    StringBuffer logBuf,
  ) async {
    final resp = await widget.controller.client.transport.invoke(
      'illustration.detail',
      {'illustId': illustId},
    );
    final detailJson = const JsonEncoder.withIndent(
      '  ',
    ).convert(resp.result ?? {'ok': resp.ok, 'error': resp.error?.message});
    reports.add(
      _DirectTargetReportView(
        title: t.ptilo.artwork_api_probe_illustid(ph1: illustId),
        statusLabel: resp.ok ? t.ptilo.normal : t.ptilo.failed,
        subtitle: resp.ok
            ? t.ptilo.artwork_detail_response_fetched_successfully
            : (resp.error?.message ?? t.ptilo.probe_failed),
        steps: [
          _DirectStepView(
            statusLabel: resp.ok ? t.ptilo.pass : t.ptilo.failed,
            label: 'illustration.detail',
            detail: detailJson,
            isError: !resp.ok,
          ),
        ],
      ),
    );
    logBuf.writeln('\n[illustration.detail #$illustId]\n$detailJson');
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
                          icon: const Icon(Icons.arrow_back_rounded, size: 20),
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
                                  Icon(
                                    Icons.hub_rounded,
                                    size: 20,
                                    color: scheme.primary,
                                  ),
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

class _TunerTierChip extends StatelessWidget {
  const _TunerTierChip({required this.label});

  final String label;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return Material(
      color: scheme.secondaryContainer,
      borderRadius: BorderRadius.circular(999),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
        child: Text(
          label,
          style: textTheme.labelMedium?.copyWith(
            color: scheme.onSecondaryContainer,
            fontWeight: FontWeight.w600,
          ),
        ),
      ),
    );
  }
}

class _DirectTestCheckboxRow extends StatelessWidget {
  const _DirectTestCheckboxRow({
    super.key,
    required this.checked,
    required this.enabled,
    required this.title,
    required this.description,
    required this.onChanged,
  });

  final bool checked;
  final bool enabled;
  final String title;
  final String description;
  final ValueChanged<bool> onChanged;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return InkWell(
      borderRadius: BorderRadius.circular(16),
      onTap: enabled ? () => onChanged(!checked) : null,
      child: ConstrainedBox(
        constraints: const BoxConstraints(minHeight: 64),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
          child: Row(
            children: [
              VenireCheckbox(
                value: checked,
                onChanged: enabled ? (v) => onChanged(v ?? false) : null,
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(title, style: textTheme.bodyLarge),
                    const SizedBox(height: 2),
                    Text(
                      description,
                      style: textTheme.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _DirectStepView {
  const _DirectStepView({
    required this.statusLabel,
    required this.label,
    this.detail,
    this.isError = false,
  });

  final String statusLabel;
  final String label;
  final String? detail;
  final bool isError;
}

class _DirectTargetReportView {
  const _DirectTargetReportView({
    required this.title,
    required this.statusLabel,
    required this.subtitle,
    required this.steps,
  });

  final String title;
  final String statusLabel;
  final String subtitle;
  final List<_DirectStepView> steps;
}

class _DirectTargetResultCard extends StatefulWidget {
  const _DirectTargetResultCard({required this.report});

  final _DirectTargetReportView report;

  @override
  State<_DirectTargetResultCard> createState() =>
      _DirectTargetResultCardState();
}

class _DirectTargetResultCardState extends State<_DirectTargetResultCard> {
  bool _expanded = true;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final report = widget.report;
    return Material(
      color: scheme.surfaceContainerHigh,
      borderRadius: BorderRadius.circular(28),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            InkWell(
              borderRadius: BorderRadius.circular(14),
              onTap: () => setState(() => _expanded = !_expanded),
              child: Padding(
                padding: const EdgeInsets.symmetric(vertical: 4),
                child: Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(report.title, style: textTheme.titleMedium),
                          const SizedBox(height: 2),
                          Text(
                            report.statusLabel,
                            style: textTheme.labelLarge?.copyWith(
                              color: report.statusLabel == t.ptilo.failed
                                  ? scheme.error
                                  : scheme.primary,
                            ),
                          ),
                        ],
                      ),
                    ),
                    Icon(
                      _expanded
                          ? Icons.keyboard_arrow_up_rounded
                          : Icons.keyboard_arrow_down_rounded,
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(height: 4),
            Text(
              report.subtitle,
              style: textTheme.bodySmall?.copyWith(
                color: scheme.onSurfaceVariant,
              ),
            ),
            if (_expanded) ...[
              const SizedBox(height: 8),
              for (final step in report.steps) ...[
                Text(
                  '${step.statusLabel} · ${step.label}',
                  style: textTheme.labelLarge?.copyWith(
                    color: step.isError ? scheme.error : scheme.onSurface,
                  ),
                ),
                if (step.detail != null) ...[
                  const SizedBox(height: 2),
                  SelectableText(step.detail!, style: textTheme.bodyMedium),
                ],
                const SizedBox(height: 6),
              ],
            ],
          ],
        ),
      ),
    );
  }
}
