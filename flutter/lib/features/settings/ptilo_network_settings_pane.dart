import 'dart:convert';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/dialogs/ptilo_booru_diag_and_tag_tools.dart';
import 'package:ptilo_flutter/features/settings/ptilo_direct_test_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_network_mode_settings.dart';
import 'package:ptilo_flutter/features/settings/ptilo_network_probe_card.dart';
import 'package:ptilo_flutter/features/settings/ptilo_network_proxy_bypass_tile.dart';
import 'package:ptilo_flutter/features/library/ptilo_offline_and_cache_panel.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/settings/ptilo_network_mode_settings.dart'
    show PtiloNetworkMode, PtiloNetworkModeSection, PtiloNetworkTarget;

/// 1:1 复刻原版 `PtiloNetworkSettingsDetailPane.kt`（配套 `PtiloNetworkModeSettings.kt` 与 `PtiloDirectTestPane.kt`）。
class PtiloNetworkSettingsPane extends StatefulWidget {
  const PtiloNetworkSettingsPane({
    super.key,
    required this.controller,
    required this.settingsStore,
    this.onBack,
    this.onOpenBooruSources,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final VoidCallback? onBack;
  final VoidCallback? onOpenBooruSources;

  @override
  State<PtiloNetworkSettingsPane> createState() =>
      _PtiloNetworkSettingsPaneState();
}

class _PtiloNetworkSettingsPaneState extends State<PtiloNetworkSettingsPane> {
  late final TextEditingController _customHostCtrl;
  late final TextEditingController _appApiProxyCtrl;
  late final TextEditingController _githubProxyCtrl;
  late final TextEditingController _proxyHostCtrl;
  late final TextEditingController _proxyPortCtrl;

  bool _showDirectTest = false;
  int _activeJumpSection = 0;
  String? _appApiProxyError;
  String? _githubProxyError;
  String? _desktopProxyError;

  final GlobalKey _secTransportsKey = GlobalKey();
  final GlobalKey _secDirectDohKey = GlobalKey();
  final GlobalKey _secImageHostKey = GlobalKey();
  final GlobalKey _secProxyDiagKey = GlobalKey();

  static final _imageHostModes = [
    ('AUTO', t.ptilo.image_host_auto_race, 5),
    ('PIXIV', t.ptilo.official_native_i_pximg_net, 0),
    ('PIXIV_CAT', t.ptilo.pixiv_cat_mirror, 1),
    ('PIXIV_RE', t.ptilo.pixiv_re_mirror, 2),
    ('PIXIV_NL', t.ptilo.pixiv_nl_mirror, 3),
    ('CUSTOM', t.ptilo.custom_reverse_proxy, 4),
  ];

  static final _proxyTypes = [
    ('DIRECT', t.ptilo.direct_no_proxy),
    ('SYSTEM', t.ptilo.follow_system_proxy),
    ('HTTP', t.ptilo.http_proxy),
    ('SOCKS5', t.ptilo.socks5_proxy),
  ];

  @override
  void initState() {
    super.initState();
    final s = widget.settingsStore;
    _customHostCtrl = TextEditingController(
      text: s.stringValue('network.customImageHost', ''),
    );
    _appApiProxyCtrl = TextEditingController(
      text: s.stringValue('network.appApiProxy', ''),
    );
    _githubProxyCtrl = TextEditingController(
      text: s.stringValue('network.githubProxy', ''),
    );
    _proxyHostCtrl = TextEditingController(
      text: s.stringValue('network.desktopProxyHost', '127.0.0.1'),
    );
    _proxyPortCtrl = TextEditingController(
      text: s.intValue('network.desktopProxyPort', 7890).toString(),
    );
  }

  @override
  void dispose() {
    _customHostCtrl.dispose();
    _appApiProxyCtrl.dispose();
    _githubProxyCtrl.dispose();
    _proxyHostCtrl.dispose();
    _proxyPortCtrl.dispose();
    super.dispose();
  }

  Future<void> _validateProxyUrl(
    String raw,
    ValueChanged<String?> assignError,
  ) async {
    final trimmed = raw.trim();
    if (trimmed.isEmpty) {
      if (mounted) setState(() => assignError(null));
      return;
    }
    bool valid = false;
    try {
      final res = await widget.controller.client.validateProxyRust(trimmed);
      valid = res['valid'] == true;
    } catch (_) {
      final uri = Uri.tryParse(trimmed);
      valid = uri != null &&
          const {'http', 'https', 'socks5', 'socks5h'}.contains(uri.scheme.toLowerCase()) &&
          uri.host.isNotEmpty;
    }
    if (!mounted) return;
    setState(
      () => assignError(
        valid ? null : ptiloL10n(context, '代理地址格式无效（需以 http/https/socks5 开头）', 'Invalid proxy URL (expected http/https/socks5)'),
      ),
    );
  }

  Future<void> _setImageTimeout(int seconds) async {
    final clamped = seconds.clamp(5, 60);
    await widget.settingsStore.setValue('network.imageReadTimeout', clamped);
    await widget.settingsStore.setValue(
      'network.imageReadTimeoutSeconds',
      clamped,
    );
  }

  void _jumpToSection(int index, List<PtiloSettingJumpSection> sections) {
    setState(() => _activeJumpSection = index);
    final ctx = sections[index].key.currentContext;
    if (ctx != null) {
      Scrollable.ensureVisible(
        ctx,
        duration: VenireMotion.defaultEffects,
        curve: VenireMotion.standardSpatialCurve,
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_showDirectTest) {
      return PtiloDirectTestPane(
        controller: widget.controller,
        settingsStore: widget.settingsStore,
        onBack: () => setState(() => _showDirectTest = false),
      );
    }

    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final store = widget.settingsStore;

    // 统一使用 schema 驼峰键，兼容旧下划线键一次性只读迁移（GAP-NET-001）。
    final directConnect = store.hasKey('network.directConnect')
        ? store.boolValue('network.directConnect', false)
        : store.boolValue('network.direct_connect', false);
    final useSecureDns = store.hasKey('network.useSecureDns')
        ? store.boolValue('network.useSecureDns', true)
        : store.boolValue('network.secure_dns', true);
    final imageHostMode = store.hasKey('network.imageHostMode')
        ? store.stringValue('network.imageHostMode', 'PIXIV')
        : store.stringValue('network.image_host_mode', 'PIXIV');
    final timeoutSec = store
        .intValue(
          'network.imageReadTimeoutSeconds',
          store.intValue('network.imageReadTimeout', 15),
        )
        .clamp(5, 60);
    final retryOnStall = store.boolValue(
      'network.imageLoadRetryOnStall',
      false,
    );
    final allowNoSni = store.boolValue(
      'network.allowInsecureNoSniImageTls',
      false,
    );
    final proxyType = store.stringValue('network.desktopProxyType', 'SYSTEM');
    final enabledBooruCount = widget.controller.inheritedExternalSources
        .where(
          (s) => widget.controller.sourceRegistry
              .credentialsFor(s.descriptor.id)
              .enabled,
        )
        .length;

    final jumpSections = [
      PtiloSettingJumpSection(
        title: t.ptilo.connection_direct,
        icon: Icons.bolt_rounded,
        key: _secTransportsKey,
      ),
      PtiloSettingJumpSection(
        title: t.ptilo.direct_doh_timeout,
        icon: Icons.public_rounded,
        key: _secDirectDohKey,
      ),
      PtiloSettingJumpSection(
        title: t.ptilo.image_host_mirror,
        icon: Icons.grid_view_rounded,
        key: _secImageHostKey,
      ),
      PtiloSettingJumpSection(
        title: t.ptilo.proxy_network_diagnostics,
        icon: Icons.query_stats_rounded,
        key: _secProxyDiagKey,
      ),
    ];

    return VenireExpressiveThemeBridge(
      child: Material(
        color: ptiloSettingsPaneBackground(scheme),
        child: ListView(
          key: const ValueKey('settings_pane_network'),
          padding: const EdgeInsets.fromLTRB(20, 16, 20, 110),
          children: [
        if (widget.onBack != null) ...[
          Align(
            alignment: Alignment.centerLeft,
            child: IconButton.filledTonal(
              key: const ValueKey('ptilo_settings_detail_back'),
              onPressed: widget.onBack,
              icon: const Icon(Icons.arrow_back_rounded, size: 20),
              tooltip: t.ptilo.back_to_category,
            ),
          ),
          const SizedBox(height: 12),
        ],
        Text(
          t.ptilo.network_direct,
          style: textTheme.headlineLarge?.copyWith(
            fontWeight: FontWeight.w500,
            color: scheme.onSurface,
          ),
        ),
        const SizedBox(height: 4),
        Text(
          t.ptilo.pixiv_transfer_policy_proxy_diagnostics,
          style: textTheme.bodyMedium?.copyWith(color: scheme.onSurfaceVariant),
        ),
        const SizedBox(height: 16),
        PtiloSettingSectionJumpPill(
          sections: jumpSections,
          activeIndex: _activeJumpSection,
          onSelect: (idx) => _jumpToSection(idx, jumpSections),
        ),
        const SizedBox(height: 14),

        KeyedSubtree(
          key: _secTransportsKey,
          child: PtiloNetworkModeSection(
            controller: widget.controller,
            settingsStore: store,
            directConnect: directConnect,
          ),
        ),
        const SizedBox(height: 14),

        PtiloSegmentedTile(
          key: const ValueKey('net_open_direct_test'),
          index: 0,
          count: 1,
          onTap: () => setState(() => _showDirectTest = true),
          child: Row(
            children: [
              Icon(
                Icons.query_stats_rounded,
                size: 22,
                color: scheme.onSurfaceVariant,
              ),
              const SizedBox(width: 16),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      t.ptilo.shaft_full_direct_test,
                      style: textTheme.bodyLarge?.copyWith(
                        fontWeight: FontWeight.w500,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      t
                          .ptilo
                          .dns_pollution_quic_tls_cdn_nodes_image_download_artwork_api,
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
        const SizedBox(height: 14),

        KeyedSubtree(
          key: _secDirectDohKey,
          child: Column(
            children: [
              PtiloSegmentedTile(
                key: const ValueKey('net_direct_connect'),
                index: 0,
                count: 4,
                onTap: () async {
                  final next = !directConnect;
                  await store.setValue('network.directConnect', next);
                  await _setImageTimeout(next ? 20 : 15);
                },
                child: Row(
                  children: [
                    Icon(
                      Icons.bolt_rounded,
                      size: 22,
                      color: scheme.onSurfaceVariant,
                    ),
                    const SizedBox(width: 16),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            t.ptilo.direct_mode_autofuckchina,
                            style: textTheme.bodyLarge?.copyWith(
                              fontWeight: FontWeight.w500,
                            ),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            t
                                .ptilo
                                .direct_fallback_only_for_official_pixiv_domains_custom_proxies_unaffected,
                            style: textTheme.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(width: 12),
                    VenireSwitch(
                      value: directConnect,
                      semanticLabel: t.ptilo.direct_mode_autofuckchina,
                      onChanged: (v) async {
                        await store.setValue('network.directConnect', v);
                        await _setImageTimeout(v ? 20 : 15);
                      },
                    ),
                  ],
                ),
              ),
              PtiloSegmentedTile(
                key: const ValueKey('net_secure_dns'),
                index: 1,
                count: 4,
                onTap: () =>
                    store.setValue('network.useSecureDns', !useSecureDns),
                child: Row(
                  children: [
                    Icon(
                      Icons.public_rounded,
                      size: 22,
                      color: scheme.onSurfaceVariant,
                    ),
                    const SizedBox(width: 16),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            t
                                .ptilo
                                .enable_doh_secure_dns_resolution_usesecuredns,
                            style: textTheme.bodyLarge?.copyWith(
                              fontWeight: FontWeight.w500,
                            ),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            t
                                .ptilo
                                .resolve_official_domains_via_cloudflare_dns_sb_alidns_against_pollution,
                            style: textTheme.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(width: 12),
                    VenireSwitch(
                      value: useSecureDns,
                      semanticLabel:
                          t.ptilo.enable_doh_secure_dns_resolution_usesecuredns,
                      onChanged: (v) =>
                          store.setValue('network.useSecureDns', v),
                    ),
                  ],
                ),
              ),
              PtiloNetworkProxyBypassTile(
                store: store,
                index: 2,
                count: 4,
              ),
              PtiloSegmentedTile(
                index: 3,
                count: 4,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        Expanded(
                          child: Text(
                            t.ptilo.image_read_timeout,
                            style: textTheme.bodyLarge?.copyWith(
                              fontWeight: FontWeight.w500,
                            ),
                          ),
                        ),
                        Text(
                          t.ptilo.timeoutsec_s(ph1: timeoutSec),
                          style: textTheme.labelLarge?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                        IconButton(
                          key: const ValueKey('net_image_timeout_reset'),
                          tooltip: t.ptilo.reset,
                          onPressed: () =>
                              _setImageTimeout(directConnect ? 20 : 15),
                          icon: const Icon(Icons.refresh_rounded, size: 18),
                        ),
                      ],
                    ),
                    VenireSlider(
                      key: const ValueKey('net_image_timeout_slider'),
                      value: timeoutSec.toDouble(),
                      min: 5,
                      max: 60,
                      divisions: 11,
                      onChanged: (v) => _setImageTimeout(v.round()),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 14),

        Column(
          children: [
            PtiloSegmentedTile(
              key: const ValueKey('net_image_retry_on_stall'),
              index: 0,
              count: 2,
              onTap: () => store.setValue(
                'network.imageLoadRetryOnStall',
                !retryOnStall,
              ),
              child: Row(
                children: [
                  Expanded(
                    child: Text(
                      t.ptilo.auto_retry_when_image_loading_stalls,
                      style: textTheme.bodyLarge?.copyWith(
                        fontWeight: FontWeight.w500,
                      ),
                    ),
                  ),
                  const SizedBox(width: 12),
                  VenireSwitch(
                    value: retryOnStall,
                    semanticLabel: t.ptilo.auto_retry_when_image_loading_stalls,
                    onChanged: (v) =>
                        store.setValue('network.imageLoadRetryOnStall', v),
                  ),
                ],
              ),
            ),
            PtiloSegmentedTile(
              key: const ValueKey('net_allow_insecure_no_sni'),
              index: 1,
              count: 2,
              onTap: () => store.setValue(
                'network.allowInsecureNoSniImageTls',
                !allowNoSni,
              ),
              child: Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          t
                              .ptilo
                              .isolation_compatibility_image_channel_allows_no_sni_tls_risky,
                          style: textTheme.bodyLarge?.copyWith(
                            fontWeight: FontWeight.w500,
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          t
                              .ptilo
                              .off_by_default_fallback_only_when_direct_official_image_hosts_are_unreachable,
                          style: textTheme.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(width: 12),
                  VenireSwitch(
                    value: allowNoSni,
                    semanticLabel: t
                        .ptilo
                        .isolation_compatibility_image_channel_allows_no_sni_tls_risky,
                    onChanged: (v) =>
                        store.setValue('network.allowInsecureNoSniImageTls', v),
                  ),
                ],
              ),
            ),
          ],
        ),
        const SizedBox(height: 14),

        KeyedSubtree(
          key: _secImageHostKey,
          child: Column(
            children: [
              for (var i = 0; i < _imageHostModes.length; i++)
                Builder(
                  builder: (_) {
                    final host = _imageHostModes[i];
                    final selected = imageHostMode == host.$1;
                    return PtiloSegmentedTile(
                      key: ValueKey('net_host_${host.$1}'),
                      index: i,
                      count: _imageHostModes.length,
                      onTap: () =>
                          store.setValue('network.imageHostMode', host.$1),
                      child: Row(
                        children: [
                          M3ERadio<String>(
                            value: host.$1,
                            groupValue: imageHostMode,
                            onChanged: (_) => store.setValue(
                              'network.imageHostMode',
                              host.$1,
                            ),
                          ),
                          const SizedBox(width: 8),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  host.$2,
                                  style: textTheme.bodyLarge?.copyWith(
                                    fontWeight: selected
                                        ? FontWeight.w600
                                        : FontWeight.w400,
                                  ),
                                ),
                                const SizedBox(height: 2),
                                Text(
                                  i == 0
                                      ? 'Shaft ImageHostManager · #${host.$3}'
                                      : '#${host.$3}',
                                  style: textTheme.bodySmall?.copyWith(
                                    color: scheme.onSurfaceVariant,
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    );
                  },
                ),
            ],
          ),
        ),
        const SizedBox(height: 14),
        PtiloNetworkProbeCard(
          controller: widget.controller,
          settingsStore: store,
        ),
        const SizedBox(height: 14),
        PtiloOfflineAndCachePanel(client: widget.controller.client),
        const SizedBox(height: 14),

        KeyedSubtree(
          key: _secProxyDiagKey,
          child: Column(
            children: [
              PtiloSegmentedTile(
                index: 0,
                count: 2,
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    if (imageHostMode == 'CUSTOM') ...[
                      TextField(
                        key: const ValueKey('net_custom_image_host'),
                        controller: _customHostCtrl,
                        onSubmitted: (v) =>
                            store.setValue('network.customImageHost', v.trim()),
                        onChanged: (v) =>
                            store.setValue('network.customImageHost', v.trim()),
                        decoration: InputDecoration(
                          labelText: t
                              .ptilo
                              .custom_image_reverse_proxy_prefix_customimagehost,
                          hintText: t.ptilo.e_g_i_pixiv_re,
                          border: OutlineInputBorder(
                            borderRadius: BorderRadius.circular(16),
                          ),
                        ),
                      ),
                      const SizedBox(height: 10),
                    ],
                    TextField(
                      key: const ValueKey('net_app_api_proxy'),
                      controller: _appApiProxyCtrl,
                      onChanged: (v) {
                        store.setValue('network.appApiProxy', v.trim());
                        if (_appApiProxyError != null) {
                          setState(() => _appApiProxyError = null);
                        }
                      },
                      onSubmitted: (v) => _validateProxyUrl(
                        v,
                        (err) => _appApiProxyError = err,
                      ),
                      onEditingComplete: () => _validateProxyUrl(
                        _appApiProxyCtrl.text,
                        (err) => _appApiProxyError = err,
                      ),
                      decoration: InputDecoration(
                        labelText:
                            t.ptilo.app_api_custom_proxy_pxveapi_appapiproxy,
                        errorText: _appApiProxyError,
                        border: OutlineInputBorder(
                          borderRadius: BorderRadius.circular(16),
                        ),
                      ),
                    ),
                    const SizedBox(height: 10),
                    TextField(
                      key: const ValueKey('net_github_proxy'),
                      controller: _githubProxyCtrl,
                      onChanged: (v) {
                        store.setValue('network.githubProxy', v.trim());
                        if (_githubProxyError != null) {
                          setState(() => _githubProxyError = null);
                        }
                      },
                      onSubmitted: (v) => _validateProxyUrl(
                        v,
                        (err) => _githubProxyError = err,
                      ),
                      onEditingComplete: () => _validateProxyUrl(
                        _githubProxyCtrl.text,
                        (err) => _githubProxyError = err,
                      ),
                      decoration: InputDecoration(
                        labelText:
                            t.ptilo.github_asset_accelerator_prefix_githubproxy,
                        errorText: _githubProxyError,
                        border: OutlineInputBorder(
                          borderRadius: BorderRadius.circular(16),
                        ),
                      ),
                    ),
                    const SizedBox(height: 12),
                    Wrap(
                      spacing: 8,
                      runSpacing: 8,
                      children: [
                        for (final pt in _proxyTypes)
                          FilterChip(
                            key: ValueKey('net_proxy_type_${pt.$1}'),
                            label: Text(pt.$2),
                            selected: proxyType == pt.$1,
                            shape: const StadiumBorder(),
                            onSelected: (_) async {
                              await store.setValue(
                                'network.desktopProxyType',
                                pt.$1,
                              );
                              if (pt.$1 == 'HTTP' || pt.$1 == 'SOCKS5') {
                                final host = _proxyHostCtrl.text.trim();
                                if (host.isNotEmpty) {
                                  await store.setValue(
                                    'network.desktopProxyHost',
                                    host,
                                  );
                                }
                                final port = int.tryParse(
                                  _proxyPortCtrl.text.trim(),
                                );
                                if (port != null) {
                                  await store.setValue(
                                    'network.desktopProxyPort',
                                    port.clamp(1, 65535),
                                  );
                                }
                              }
                            },
                          ),
                      ],
                    ),
                    if (proxyType == 'HTTP' || proxyType == 'SOCKS5') ...[
                      const SizedBox(height: 10),
                      Row(
                        children: [
                          Expanded(
                            flex: 2,
                            child: TextField(
                              key: const ValueKey('net_proxy_host'),
                              controller: _proxyHostCtrl,
                              onSubmitted: (v) {
                                final host = v.trim();
                                store.setValue('network.desktopProxyHost', host);
                                final schemePrefix = proxyType == 'SOCKS5' ? 'socks5' : 'http';
                                final port = _proxyPortCtrl.text.trim().isEmpty ? '7890' : _proxyPortCtrl.text.trim();
                                _validateProxyUrl(
                                  host.isEmpty ? '' : '$schemePrefix://$host:$port',
                                  (err) => _desktopProxyError = err,
                                );
                              },
                              onChanged: (v) {
                                store.setValue('network.desktopProxyHost', v.trim());
                                if (_desktopProxyError != null) {
                                  setState(() => _desktopProxyError = null);
                                }
                              },
                              decoration: InputDecoration(
                                labelText: t.ptilo.proxy_host_host,
                                errorText: _desktopProxyError,
                                border: OutlineInputBorder(
                                  borderRadius: BorderRadius.circular(16),
                                ),
                              ),
                            ),
                          ),
                          const SizedBox(width: 10),
                          Expanded(
                            child: TextField(
                              key: const ValueKey('net_proxy_port'),
                              controller: _proxyPortCtrl,
                              keyboardType: TextInputType.number,
                              onSubmitted: (raw) {
                                final port = int.tryParse(raw.trim());
                                if (port != null) {
                                  store.setValue(
                                    'network.desktopProxyPort',
                                    port.clamp(1, 65535),
                                  );
                                }
                              },
                              onChanged: (raw) {
                                final port = int.tryParse(raw.trim());
                                if (port != null) {
                                  store.setValue(
                                    'network.desktopProxyPort',
                                    port.clamp(1, 65535),
                                  );
                                }
                              },
                              decoration: InputDecoration(
                                labelText: t.ptilo.port_port,
                                border: OutlineInputBorder(
                                  borderRadius: BorderRadius.circular(16),
                                ),
                              ),
                            ),
                          ),
                        ],
                      ),
                    ],
                  ],
                ),
              ),
              PtiloSegmentedTile(
                key: const ValueKey('net_run_diagnostics'),
                index: 1,
                count: 2,
                onTap: store.runningDiagnostics ? null : store.runDiagnostics,
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Padding(
                      padding: const EdgeInsets.only(top: 2),
                      child: Icon(
                        Icons.refresh_rounded,
                        size: 22,
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                    const SizedBox(width: 16),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            store.runningDiagnostics
                                ? t
                                      .ptilo
                                      .running_four_dimensional_network_diagnostics
                                : t
                                      .ptilo
                                      .run_four_dimensional_connectivity_speed_diagnostics,
                            style: textTheme.bodyLarge?.copyWith(
                              fontWeight: FontWeight.w500,
                            ),
                          ),
                          const SizedBox(height: 2),
                          if (store.lastDiagnosticsJson == null)
                            Text(
                              t
                                  .ptilo
                                  .probe_app_api_web_api_image_host_handshake_and_real_sample_download_throughput_in_order,
                              style: textTheme.bodySmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                              ),
                            )
                          else
                            _DiagnosticsOutputView(
                              key: const ValueKey('net_diagnostics_output'),
                              rawJson: store.lastDiagnosticsJson!,
                            ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),

        if (widget.onOpenBooruSources != null) ...[
          const SizedBox(height: 14),
          PtiloSegmentedTile(
            key: const ValueKey('net_open_booru_shortcut'),
            index: 0,
            count: 2,
            onTap: widget.onOpenBooruSources,
            child: Row(
              children: [
                Icon(
                  Icons.public_rounded,
                  size: 22,
                  color: scheme.onSurfaceVariant,
                ),
                const SizedBox(width: 16),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        t
                            .ptilo
                            .multi_source_site_accounts_independent_network_config,
                        style: textTheme.bodyLarge?.copyWith(
                          fontWeight: FontWeight.w500,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        t.ptilo
                            .enabledboorucount_sites_enabled_independent_proxy_direct(
                              ph1: enabledBooruCount,
                            ),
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
          PtiloSegmentedTile(
            key: const ValueKey('net_open_booru_diag_downloads'),
            index: 1,
            count: 2,
            onTap: () => showPtiloBooruDiagnosticsAndDownloadsSheet(
              context,
              client: widget.controller.client,
            ),
            child: Row(
              children: [
                Icon(
                  Icons.troubleshoot_rounded,
                  size: 22,
                  color: scheme.onSurfaceVariant,
                ),
                const SizedBox(width: 16),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        'Booru 站点连通诊断 & 断点下载队列',
                        style: textTheme.bodyLarge?.copyWith(
                          fontWeight: FontWeight.w500,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        '检测站点可达性、校验账号凭据并管理 Booru Range 断点续传任务',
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
        ],
        ],
        ),
      ),
    );
  }
}

class _DiagnosticsOutputView extends StatelessWidget {
  const _DiagnosticsOutputView({super.key, required this.rawJson});

  final String rawJson;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    try {
      final decoded = jsonDecode(rawJson);
      if (decoded is Map && decoded['items'] is List) {
        final items = (decoded['items'] as List).whereType<Map>();
        return Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            for (final item in items)
              Padding(
                padding: const EdgeInsets.only(top: 2),
                child: Text(
                  '${(item['success'] == true) ? "✓" : "✗"} ${item['name'] ?? ""}: ${item['message'] ?? ""}',
                  style: textTheme.bodySmall?.copyWith(
                    color: item['success'] == true
                        ? scheme.primary
                        : scheme.error,
                  ),
                ),
              ),
          ],
        );
      }
    } catch (_) {}
    return SelectableText(
      rawJson,
      style: textTheme.bodySmall?.copyWith(fontFamily: 'monospace'),
    );
  }
}
