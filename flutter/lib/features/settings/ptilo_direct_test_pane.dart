import 'dart:convert';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_network_direct/venire_network_direct.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 复刻原版 `PtiloDirectTestPane.kt` + `PtiloDirectTestResults.kt`：
/// - 顶部圆角返回按钮 + `网络测试` / `连通性、DNS 与 TLS 诊断`
/// - 当前直连配置摘要卡（引擎名、直连/安全 DNS/PxveAPI 状态、图片源、代理）
/// - 两个开关行：`绕过应用和系统代理`、`跳过图片下载`
/// - `作品 API 探测` OutlinedCard（作品 ID 输入框 + `测试作品 API` 按钮）
/// - 实时测试结果卡片（状态总览、逐目标可折叠诊断卡、原始日志展开与复制）
/// - 底部全宽 `surfaceContainer` 操作栏（`开始测试` / `重新测试`、`取消`、`复制日志`）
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
  bool _bypassProxy = false;
  bool _skipImage = false;
  bool _running = false;
  bool _showLog = false;
  bool _logCopied = false;
  bool _hasRunOnce = false;
  String? _overallTitle;
  String? _overallSubtitle;
  List<_DirectTargetReportView> _targets = const [];
  String _rawLog = '';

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

  Future<void> _startTest({bool illustOnly = false}) async {
    final illustText = _illustCtrl.text.trim();
    final illustId = int.tryParse(illustText);
    if (_running || _invalidIllustId || (illustOnly && illustId == null)) {
      return;
    }

    setState(() {
      _running = true;
      _hasRunOnce = true;
      _logCopied = false;
      _overallTitle = t.ptilo.testing;
      _overallSubtitle = t
          .ptilo
          .probing_the_link_via_the_venire_direct_engine_and_kotlin_backend;
      _targets = const [];
      _rawLog = '';
    });

    final store = widget.settingsStore;
    final effectiveImageHost = _bypassProxy
        ? 'PIXIV'
        : (store.hasKey('network.imageHostMode')
            ? store.stringValue('network.imageHostMode', 'PIXIV')
            : store.stringValue('network.image_host_mode', 'PIXIV'));

    final resolver = const DirectRouteResolver();
    final cfg = _bypassProxy
        ? DirectTransportConfig(
            mode: DirectTransportMode.rhttpSniBypass,
            dohPreset: widget.controller.directNetworkConfig.dohPreset,
          )
        : widget.controller.directNetworkConfig;

    final reports = <_DirectTargetReportView>[];
    final logBuf = StringBuffer();

    try {
      if (!illustOnly) {
        var usedLiveDiagnostics = false;
        if (widget.controller.isLiveBackend) {
          try {
            final diag = await widget.controller.client.diagnoseNetworkRust(
              bypassProxy: _bypassProxy,
              skipImage: _skipImage,
              imageHostMode: effectiveImageHost,
              imageHostDisplayName: _imageHostDisplayName(effectiveImageHost),
            );
            final rawItems = diag['items'];
            if (rawItems is List && rawItems.isNotEmpty) {
              usedLiveDiagnostics = true;
              for (final entry in rawItems.whereType<Map>()) {
                final name = entry['name']?.toString() ?? 'Probe';
                final success = entry['success'] == true;
                final message = entry['message']?.toString() ?? '';
                final targetUrl = entry['targetUrl']?.toString() ?? '';
                final transport = entry['transport']?.toString() ?? '';
                final latencyMs = entry['latencyMs'];
                final resolvedIps = (entry['resolvedIps'] as List<Object?>? ?? const [])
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
              logBuf.writeln(
                const JsonEncoder.withIndent('  ').convert(diag),
              );
            }
          } catch (_) {
            // Fall through to legacy target + system.diagnostics probes when RPC is unavailable.
          }
        }

        if (!usedLiveDiagnostics) {
          final targets = <({String host, String title})>[
            (host: 'app-api.pixiv.net', title: 'App API (app-api.pixiv.net)'),
            (
              host: 'oauth.secure.pixiv.net',
              title: 'OAuth (oauth.secure.pixiv.net)',
            ),
            if (!_skipImage)
              (
                host: 'i.pximg.net',
                title: t.ptilo.official_image_host_i_pximg_net,
              ),
          ];
          for (final tgt in targets) {
            final plan = resolver.resolve(host: tgt.host, config: cfg);
            Map<String, Object?>? rustDoh;
            if (widget.controller.isLiveBackend) {
              try {
                rustDoh = await widget.controller.client.dohResolve(
                  tgt.host,
                  endpoint: plan.dohEndpoint,
                );
              } catch (_) {}
            }
            final dohIps =
                (rustDoh?['resolvedIps'] as List<Object?>? ?? const [])
                    .whereType<String>()
                    .toList(growable: false);
            final effectiveIps = dohIps.isNotEmpty ? dohIps : plan.resolvedIps;
            final dohOk = rustDoh == null || rustDoh['ok'] == true;
            final dohMessage = rustDoh?['message'] as String?;
            final steps = <_DirectStepView>[
              _DirectStepView(
                statusLabel: t.ptilo.pass,
                label: t.ptilo.direct_route_solving,
                detail:
                    'Channel: ${plan.effectiveMode.label} · SNI=${plan.sendSni ? "on" : "hidden (bypass)"} · '
                    'DoH=${plan.dohEndpoint}',
              ),
              _DirectStepView(
                statusLabel: dohOk ? t.ptilo.pass : t.ptilo.note,
                label: t.ptilo.candidate_direct_ip_pool,
                detail: dohMessage ??
                    (effectiveIps.isEmpty
                        ? t.ptilo.via_system_dns_proxy_routing
                        : effectiveIps.join(', ')),
                isError: !dohOk,
              ),
            ];
            reports.add(
              _DirectTargetReportView(
                title: tgt.title,
                statusLabel: dohOk ? t.ptilo.ready : t.ptilo.failed,
                subtitle:
                    plan.fallbackReason ??
                    t.ptilo.follows_the_pixez_flutter_adr_0010_routing_policy,
                steps: steps,
              ),
            );
            logBuf.writeln(
              '[${tgt.title}] mode=${plan.effectiveMode.name} ips=$effectiveIps${dohMessage != null ? ' | $dohMessage' : ''}',
            );
          }

          // 调用真实后端诊断
          final resp = await widget.controller.client.transport.invoke(
            'system.diagnostics',
          );
          final diagJson = const JsonEncoder.withIndent(
            '  ',
          ).convert(resp.result ?? {'ok': resp.ok, 'error': resp.error?.message});
          reports.add(
            _DirectTargetReportView(
              title: t.ptilo.kotlin_backend_link_diagnostics_system_diagnostics,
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
        }
      }

      if (illustId != null) {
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
                label: 'illust.detail',
                detail: detailJson,
                isError: !resp.ok,
              ),
            ],
          ),
        );
        logBuf.writeln('\n[illust.detail #$illustId]\n$detailJson');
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
      if (mounted) {
        setState(() => _running = false);
      }
    }
  }

  Future<void> _startLayeredProbe() async {
    if (_running || !widget.controller.isLiveBackend) return;
    setState(() {
      _running = true;
      _hasRunOnce = true;
      _logCopied = false;
      _overallTitle = t.ptilo.layered_probe_action;
      _overallSubtitle = t.ptilo.layered_probe_running;
      _targets = const [];
      _rawLog = '';
    });
    try {
      final probe = await widget.controller.client
          .runLayeredConnectivityProbeRust(
            includeImageRace: !_skipImage,
            bypassProxy: _bypassProxy,
          );
      final reports = <_DirectTargetReportView>[];
      final rawLayers = probe['layers'];
      if (rawLayers is List) {
        for (final layer in rawLayers.whereType<Map>()) {
          final ok = layer['ok'] == true;
          final title = layer['title']?.toString() ?? layer['layer']?.toString() ?? 'Layer';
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
      final imageRace = probe['imageRace'];
      if (imageRace is Map && imageRace['results'] is List) {
        final bestMode = imageRace['bestMode']?.toString() ?? 'PIXIV';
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
            statusLabel: bestMode,
            subtitle: '${t.ptilo.image_host_apply_auto}: $bestMode',
            steps: steps,
          ),
        );
      }
      if (!mounted) return;
      final ok = probe['ok'] == true;
      setState(() {
        _targets = reports;
        _rawLog = const JsonEncoder.withIndent('  ').convert(probe);
        _overallTitle = ok ? t.ptilo.network_healthy : t.ptilo.some_links_abnormal;
        _overallSubtitle = probe['recommendation']?.toString();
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
            ? store.boolValue('network.directConnect', false)
            : store.boolValue('network.direct_connect', false));
    final effectiveSecureDns =
        _bypassProxy ||
        (store.hasKey('network.useSecureDns')
            ? store.boolValue('network.useSecureDns', true)
            : store.boolValue('network.secure_dns', true));
    final effectiveAppProxy = _bypassProxy
        ? ''
        : store.stringValue('network.appApiProxy', '');
    final effectiveImageHost = _bypassProxy
        ? 'PIXIV'
        : (store.hasKey('network.imageHostMode')
            ? store.stringValue('network.imageHostMode', 'PIXIV')
            : store.stringValue('network.image_host_mode', 'PIXIV'));
    final effectiveProxyType = _bypassProxy
        ? 'DIRECT'
        : store.stringValue('network.desktopProxyType', 'SYSTEM');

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
                    t.ptilo.network_test,
                    style: textTheme.headlineLarge?.copyWith(
                      fontWeight: FontWeight.w500,
                      color: scheme.onSurface,
                    ),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    t.ptilo.connectivity_dns_tls_diagnostics,
                    style: textTheme.bodyMedium?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                  const SizedBox(height: 18),
                  // DirectTestConfiguration 摘要卡片（28dp 无边框 tonal Card）
                  Material(
                    color: scheme.surfaceContainerHigh,
                    borderRadius: BorderRadius.circular(28),
                    child: Padding(
                      padding: const EdgeInsets.all(20),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            t.ptilo
                                .widget_controller_directnetworkconfig_mode_label_kotlin_image_host(
                                  ph1: widget
                                      .controller
                                      .directNetworkConfig
                                      .mode
                                      .label,
                                ),
                            style: textTheme.titleMedium?.copyWith(
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          const SizedBox(height: 8),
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
                                'PxveAPI ${effectiveAppProxy.isEmpty ? ptiloL10n(context, '关', 'off') : ptiloL10n(context, '开', 'on')}',
                                style: textTheme.bodyMedium?.copyWith(
                                  fontWeight: FontWeight.w600,
                                ),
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
                          const SizedBox(height: 4),
                          Text(
                            t.ptilo.proxy_proxydisplayname_effectiveproxytype(
                              ph1: _proxyDisplayName(effectiveProxyType),
                            ),
                            style: textTheme.bodyMedium,
                          ),
                        ],
                      ),
                    ),
                  ),
                  const SizedBox(height: 12),
                  // 两个 Checkbox 开关行
                  _DirectTestCheckboxRow(
                    key: const ValueKey('direct_test_bypass_proxy'),
                    checked: _bypassProxy,
                    enabled: !_running,
                    title: t.ptilo.bypass_app_and_system_proxies,
                    description: t
                        .ptilo
                        .test_with_official_addresses_direct_connection_and_secure_dns,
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
                    description:
                        t.ptilo.only_check_dns_api_and_handshake_connectivity,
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
                          ],
                        ),
                      ),
                    ),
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
                              labelText:
                                  t.ptilo.artwork_id_optional_sign_in_required,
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
                            key: const ValueKey('direct_test_probe_illust_btn'),
                            onPressed:
                                !_running &&
                                    !_invalidIllustId &&
                                    _illustCtrl.text.trim().isNotEmpty
                                ? () => _startTest(illustOnly: true)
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
                  const SizedBox(height: 12),
                  // 逐目标诊断结果卡片
                  for (final report in _targets) ...[
                    _DirectTargetResultCard(report: report),
                    const SizedBox(height: 12),
                  ],
                  if (_rawLog.isNotEmpty) ...[
                    Align(
                      alignment: Alignment.centerLeft,
                      child: TextButton(
                        onPressed: () => setState(() => _showLog = !_showLog),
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
                            ? () => _startTest()
                            : null,
                        style: FilledButton.styleFrom(
                          minimumSize: const Size(0, 44),
                        ),
                        child: Text(
                          _hasRunOnce ? t.ptilo.re_test : t.ptilo.start_test,
                        ),
                      ),
                      if (widget.controller.isLiveBackend)
                        FilledButton.tonal(
                          key: const ValueKey('direct_test_layered_probe_btn'),
                          onPressed: !_running ? _startLayeredProbe : null,
                          style: FilledButton.styleFrom(
                            minimumSize: const Size(0, 44),
                          ),
                          child: Text(t.ptilo.layered_probe_action),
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
                                if (mounted) setState(() => _logCopied = true);
                              }
                            : null,
                        style: OutlinedButton.styleFrom(
                          minimumSize: const Size(0, 44),
                        ),
                        child: Text(
                          _logCopied ? t.ptilo.logs_copied : t.ptilo.copy_logs,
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
