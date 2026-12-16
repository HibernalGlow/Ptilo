import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_engine_resolver.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

const _sitePoliciesKey = 'network.sitePolicies';
const _defaultDohEndpoint = 'https://cloudflare-dns.com/dns-query';

Future<void> showPtiloSiteNetworkEditorDialog(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required PtiloSettingsStore settingsStore,
  required String siteId,
}) => showDialog<void>(
  context: context,
  builder: (dialogContext) => Dialog(
    child: ConstrainedBox(
      constraints: BoxConstraints(
        maxWidth: 640,
        maxHeight: MediaQuery.sizeOf(dialogContext).height * .9,
      ),
      child: SingleChildScrollView(
        child: PtiloSiteNetworkEditor(
          controller: controller,
          settingsStore: settingsStore,
          initialSourceId: siteId,
          showSourceSelector: false,
          onClose: () => Navigator.of(dialogContext).pop(),
        ),
      ),
    ),
  ),
);

/// Per-source transport profiles for external sites handled by ptilo-engine.
class PtiloSiteNetworkEditor extends StatefulWidget {
  const PtiloSiteNetworkEditor({
    super.key,
    required this.controller,
    required this.settingsStore,
    this.initialSourceId,
    this.showSourceSelector = true,
    this.onClose,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final String? initialSourceId;
  final bool showSourceSelector;
  final VoidCallback? onClose;

  @override
  State<PtiloSiteNetworkEditor> createState() => _PtiloSiteNetworkEditorState();
}

class _PtiloSiteNetworkEditorState extends State<PtiloSiteNetworkEditor> {
  late final TextEditingController _proxyController;
  late final TextEditingController _dohController;
  late final TextEditingController _hostsController;
  String? _selectedSourceId;
  String _mode = 'system_proxy';
  bool _enableDoh = false;
  bool _enableSniBypass = false;
  bool _benchmarkRunning = false;
  bool _benchmarkPolicyApplied = false;
  List<Map<String, Object?>> _benchmarkResults = const [];
  int? _selectedBenchmarkIndex;
  String? _benchmarkMessage;
  String? _formatError;
  String? _draftError;

  List<_SiteChoice> get _sites {
    final choices =
        widget.controller.sourceRegistry.all
            .where(
              (source) =>
                  ptiloResolveRustEngineForSource(source.descriptor.id) != null,
            )
            .map(
              (source) => _SiteChoice(
                id: source.descriptor.id.trim().toLowerCase(),
                label: source.descriptor.displayName,
              ),
            )
            .where((source) => source.id.isNotEmpty)
            .toList()
          ..sort(
            (a, b) => a.label.toLowerCase().compareTo(b.label.toLowerCase()),
          );

    final requestedId = widget.initialSourceId?.trim().toLowerCase();
    if (requestedId != null &&
        requestedId.isNotEmpty &&
        !choices.any((site) => site.id == requestedId)) {
      final canonicalId = ptiloCanonicalSiteKey(requestedId);
      final registeredChoice = choices
          .where((site) => site.id == canonicalId)
          .firstOrNull;
      if (registeredChoice != null &&
          ptiloResolveRustEngineForSource(requestedId) != null) {
        choices.add(
          _SiteChoice(
            id: requestedId,
            label: registeredChoice.label,
            registryId: registeredChoice.registryId,
          ),
        );
      }
    }
    return choices;
  }

  String _registryIdFor(String sourceId) =>
      _sites.where((site) => site.id == sourceId).firstOrNull?.registryId ??
      sourceId;

  String? get _activeSourceId {
    final sites = _sites;
    final initial = widget.initialSourceId?.trim().toLowerCase();
    if (initial != null && initial.isNotEmpty) {
      return sites.any((site) => site.id == initial) ? initial : null;
    }
    if (sites.isEmpty) return null;
    final selected = _selectedSourceId;
    return sites.any((site) => site.id == selected) ? selected : sites.first.id;
  }

  @override
  void initState() {
    super.initState();
    _proxyController = TextEditingController();
    _dohController = TextEditingController();
    _hostsController = TextEditingController();
    widget.settingsStore.addListener(_onSettingsChanged);
    _loadDraft(_activeSourceId);
  }

  void _onSettingsChanged() {
    if (!mounted) return;
    setState(() => _loadDraft(_activeSourceId));
  }

  @override
  void dispose() {
    widget.settingsStore.removeListener(_onSettingsChanged);
    _proxyController.dispose();
    _dohController.dispose();
    _hostsController.dispose();
    super.dispose();
  }

  Map<String, Object?>? _readProfiles() {
    final raw = widget.settingsStore.stringValue(_sitePoliciesKey, '{}');
    try {
      final decoded = jsonDecode(raw);
      if (decoded is Map) {
        final profiles = <String, Object?>{};
        for (final entry in decoded.entries) {
          if (entry.key is! String) continue;
          final original = entry.key as String;
          final normalized = original.trim().toLowerCase();
          if (normalized.isEmpty) continue;
          if (!profiles.containsKey(normalized) || original == normalized) {
            profiles[normalized] = entry.value;
          }
        }
        return profiles;
      }
      _formatError = t.ptilo.site_network_invalid_profiles;
    } on FormatException {
      _formatError = t.ptilo.site_network_invalid_profiles;
    }
    return null;
  }

  Map<String, Object?> _profileFor(String? sourceId) {
    if (sourceId == null) return const {};
    final profiles = _readProfiles();
    final rawProfile = profiles?[sourceId];
    final saved = rawProfile is Map
        ? <String, Object?>{
            for (final entry in rawProfile.entries)
              if (entry.key is String) entry.key as String: entry.value,
          }
        : <String, Object?>{};
    return {
      'sourceId': sourceId,
      'mode': 'system_proxy',
      'enableDoh': false,
      'enableEch': false,
      'enableSniBypass': false,
      'dohEndpoint': _defaultDohEndpoint,
      'proxyUrl': null,
      'hostOverrides': const <String, Object?>{},
      'connectTimeoutMs': 10000,
      'readTimeoutMs': 20000,
      ...saved,
    };
  }

  void _loadDraft(String? sourceId) {
    _selectedSourceId = sourceId;
    _formatError = null;
    _draftError = null;
    final profile = _profileFor(sourceId);
    final mode = profile['mode']?.toString();
    _mode =
        const {
          'rust_rhttp_direct',
          'system_proxy',
          'custom_proxy',
        }.contains(mode)
        ? mode!
        : 'system_proxy';
    _enableDoh = profile['enableDoh'] == true;
    _enableSniBypass = profile['enableSniBypass'] == true;
    _proxyController.text = profile['proxyUrl']?.toString() ?? '';
    _dohController.text =
        profile['dohEndpoint']?.toString() ?? _defaultDohEndpoint;
    final overrides = profile['hostOverrides'];
    _hostsController.text = overrides is Map
        ? overrides.entries
              .map((entry) {
                final ips = entry.value is List
                    ? (entry.value as List).join(', ')
                    : '';
                return '${entry.key}=$ips';
              })
              .join('\n')
        : '';
  }

  Map<String, Object?> _parseHostOverrides() {
    final hosts = <String, Object?>{};
    for (final line in _hostsController.text.split('\n')) {
      final split = line.indexOf('=');
      if (split <= 0) continue;
      final host = line.substring(0, split).trim();
      final ips = line
          .substring(split + 1)
          .split(',')
          .map((ip) => ip.trim())
          .where((ip) => ip.isNotEmpty)
          .toList();
      if (host.isNotEmpty && ips.isNotEmpty) hosts[host] = ips;
    }
    return hosts;
  }

  void _clearBenchmarkResults() {
    _benchmarkResults = const [];
    _selectedBenchmarkIndex = null;
    _benchmarkMessage = null;
    _benchmarkPolicyApplied = false;
  }

  Future<bool> _saveDraft() async {
    final sourceId = _activeSourceId;
    if (sourceId == null) return false;
    final profiles = _readProfiles();
    if (profiles == null) {
      if (mounted) setState(() {});
      return false;
    }
    if (_mode == 'custom_proxy' &&
        !_isValidUrl(_proxyController.text, const {
          'http',
          'https',
          'socks5',
          'socks5h',
        })) {
      if (mounted) {
        setState(() => _draftError = t.ptilo.site_network_invalid_proxy);
      }
      return false;
    }
    if (_enableDoh && !_isValidUrl(_dohController.text, const {'https'})) {
      if (mounted) {
        setState(() => _draftError = t.ptilo.site_network_invalid_doh);
      }
      return false;
    }

    final profile = _profileFor(sourceId);
    profile
      ..['sourceId'] = sourceId
      ..['mode'] = _mode
      ..['enableDoh'] = _enableDoh
      ..['enableSniBypass'] = _enableSniBypass
      ..['dohEndpoint'] = _dohController.text.trim().isEmpty
          ? _defaultDohEndpoint
          : _dohController.text.trim()
      ..['proxyUrl'] = _proxyController.text.trim().isEmpty
          ? null
          : _proxyController.text.trim()
      ..['hostOverrides'] = _parseHostOverrides();
    profiles[sourceId] = profile;
    final saved = await widget.settingsStore.setValues({
      _sitePoliciesKey: profiles,
    }, optimistic: false);
    if (!saved && mounted) {
      setState(() => _draftError = t.ptilo.site_network_save_failed);
    }
    return saved;
  }

  Future<void> _runBenchmark() async {
    final sourceId = _activeSourceId;
    final engine = sourceId == null
        ? null
        : ptiloResolveRustEngineForSource(sourceId);
    if (sourceId == null || engine == null || _benchmarkRunning) return;

    setState(() {
      _draftError = null;
      _benchmarkMessage = null;
      _benchmarkResults = const [];
      _selectedBenchmarkIndex = null;
      _benchmarkPolicyApplied = false;
      _benchmarkRunning = true;
    });

    try {
      if (!await _saveDraft()) return;

      final registryId = _registryIdFor(sourceId);
      final source = widget.controller.sourceRegistry.byId(registryId);
      final credentials = widget.controller.sourceRegistry.credentialsFor(
        sourceId,
      );
      final registeredCredentials = widget.controller.sourceRegistry
          .credentialsFor(registryId);
      final customBaseUrl = credentials.customBaseUrl.trim().isNotEmpty
          ? credentials.customBaseUrl.trim()
          : registeredCredentials.customBaseUrl.trim();
      final descriptorBaseUrl = source?.descriptor.baseUrl.trim() ?? '';
      final baseUrl = customBaseUrl.isNotEmpty
          ? customBaseUrl
          : descriptorBaseUrl;
      final response = await widget.settingsStore.client
          .benchmarkExternalSiteNetworkRust(
            engine: engine,
            sourceId: sourceId,
            baseUrl: baseUrl.isEmpty ? null : baseUrl,
          );

      final rawResults = response['results'];
      final results = <Map<String, Object?>>[
        if (rawResults is List)
          for (final value in rawResults)
            if (value is Map)
              <String, Object?>{
                for (final entry in value.entries)
                  if (entry.key is String) entry.key as String: entry.value,
              },
      ];
      final rawIndex = response['selectedIndex'];
      final candidateIndex = rawIndex is num ? rawIndex.toInt() : null;
      final selectedIndex =
          candidateIndex != null &&
              candidateIndex >= 0 &&
              candidateIndex < results.length &&
              _isReachable(results[candidateIndex])
          ? candidateIndex
          : null;
      if (mounted) {
        setState(() {
          _benchmarkResults = results;
          _selectedBenchmarkIndex = selectedIndex;
        });
      }

      final rawPolicy = response['selectedPolicy'];
      if (selectedIndex == null || rawPolicy is! Map) {
        if (mounted) {
          setState(
            () => _benchmarkMessage = t.ptilo.site_network_benchmark_failed,
          );
        }
        return;
      }

      final profiles = _readProfiles();
      if (profiles == null) {
        if (mounted) setState(() {});
        return;
      }
      final selectedPolicy = <String, Object?>{
        for (final entry in rawPolicy.entries)
          if (entry.key is String) entry.key as String: entry.value,
        'sourceId': sourceId,
      };
      profiles[sourceId] = selectedPolicy;
      final saved = await widget.settingsStore.setValues({
        _sitePoliciesKey: profiles,
      }, optimistic: false);
      if (!mounted) return;
      if (!saved) {
        setState(() => _benchmarkMessage = t.ptilo.site_network_save_failed);
        return;
      }
      setState(() {
        _loadDraft(sourceId);
        _benchmarkPolicyApplied = true;
        final latency = results[selectedIndex]['latencyMs'];
        _benchmarkMessage = t.ptilo.site_network_benchmark_applied(
          latency: latency is num ? latency : '',
        );
      });
    } catch (_) {
      if (mounted) {
        setState(
          () => _benchmarkMessage = t.ptilo.site_network_benchmark_failed,
        );
      }
    } finally {
      if (mounted) setState(() => _benchmarkRunning = false);
    }
  }

  bool _isReachable(Map<String, Object?> result) =>
      result['latencyMs'] is num && result['statusCode'] is num;

  String _benchmarkCandidateLabel(Map<String, Object?> result) {
    final policy = result['policy'];
    final map = policy is Map ? policy : const <Object?, Object?>{};
    final mode = switch (map['mode']) {
      'rust_rhttp_direct' => t.ptilo.site_network_mode_direct,
      'custom_proxy' => t.ptilo.site_network_mode_custom,
      _ => t.ptilo.site_network_mode_system,
    };
    final doh = map['enableDoh'] == true
        ? t.ptilo.site_network_benchmark_doh
        : t.ptilo.site_network_benchmark_system_dns;
    final sni = map['enableSniBypass'] == true
        ? t.ptilo.site_network_benchmark_omit_sni
        : t.ptilo.site_network_benchmark_keep_sni;
    return '$mode · $doh · $sni';
  }

  bool _isValidUrl(String raw, Set<String> schemes) {
    final uri = Uri.tryParse(raw.trim());
    return uri != null && schemes.contains(uri.scheme) && uri.host.isNotEmpty;
  }

  Future<void> _resetProfile() async {
    final sourceId = _activeSourceId;
    if (sourceId == null) return;
    final profiles = _readProfiles();
    if (profiles == null) return;
    profiles.remove(sourceId);
    await widget.settingsStore.setValue(_sitePoliciesKey, profiles);
    if (mounted) setState(() => _loadDraft(sourceId));
  }

  @override
  Widget build(BuildContext context) {
    final sourceId = _activeSourceId;
    final sites = _sites;
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final selectedLabel = sites
        .where((site) => site.id == sourceId)
        .map((site) => site.label)
        .firstOrNull;
    final title = Text(
      t.ptilo.site_network_title,
      style: textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w700),
    );
    final resetButton = sourceId == null
        ? null
        : TextButton.icon(
            key: const ValueKey('site_network_reset'),
            onPressed: _benchmarkRunning ? null : _resetProfile,
            icon: const GlyphIcon(AppGlyphs.refresh, size: 18),
            label: Text(t.ptilo.site_network_reset),
          );
    final closeButton = widget.onClose == null
        ? null
        : IconButton(
            tooltip: MaterialLocalizations.of(context).closeButtonTooltip,
            onPressed: widget.onClose,
            icon: const Icon(Icons.close_rounded),
          );
    final heading = LayoutBuilder(
      builder: (context, constraints) {
        final leading = [
          GlyphIcon(AppGlyphs.networkCheck, color: scheme.primary),
          const SizedBox(width: 12),
        ];
        if (constraints.maxWidth < 420) {
          return Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  ...leading,
                  Expanded(child: title),
                  ?closeButton,
                ],
              ),
              if (resetButton != null)
                Align(
                  alignment: AlignmentDirectional.centerEnd,
                  child: resetButton,
                ),
            ],
          );
        }
        return Row(
          children: [
            ...leading,
            Expanded(child: title),
            ?resetButton,
            ?closeButton,
          ],
        );
      },
    );

    return Card(
      key: const ValueKey('ptilo_site_network_editor'),
      color: ptiloSettingsCardBackground(scheme),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            heading,
            const SizedBox(height: 6),
            Text(
              t.ptilo.site_network_description,
              style: textTheme.bodyMedium?.copyWith(
                color: scheme.onSurfaceVariant,
              ),
            ),
            if (!widget.showSourceSelector && selectedLabel != null) ...[
              const SizedBox(height: 6),
              Text(
                '$selectedLabel · $sourceId',
                style: textTheme.labelLarge?.copyWith(
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ],
            const SizedBox(height: 12),
            if (sites.isEmpty)
              Text(t.ptilo.site_network_empty)
            else ...[
              if (widget.showSourceSelector)
                DropdownButtonFormField<String>(
                  key: const ValueKey('site_network_source'),
                  initialValue: sourceId,
                  isExpanded: true,
                  decoration: InputDecoration(
                    labelText: t.ptilo.site_network_source,
                    border: const OutlineInputBorder(),
                  ),
                  items: [
                    for (final site in sites)
                      DropdownMenuItem(
                        value: site.id,
                        child: Text('${site.label} · ${site.id}'),
                      ),
                  ],
                  onChanged: _benchmarkRunning
                      ? null
                      : (value) {
                          if (value == null) return;
                          setState(() {
                            _loadDraft(value);
                            _clearBenchmarkResults();
                          });
                        },
                ),
              if (selectedLabel != null) ...[
                if (widget.showSourceSelector) const SizedBox(height: 12),
                DropdownButtonFormField<String>(
                  key: const ValueKey('site_network_mode'),
                  initialValue: _mode,
                  isExpanded: true,
                  decoration: InputDecoration(
                    labelText: t.ptilo.site_network_mode,
                    border: const OutlineInputBorder(),
                  ),
                  items: [
                    DropdownMenuItem(
                      value: 'system_proxy',
                      child: Text(t.ptilo.site_network_mode_system),
                    ),
                    DropdownMenuItem(
                      value: 'rust_rhttp_direct',
                      child: Text(t.ptilo.site_network_mode_direct),
                    ),
                    DropdownMenuItem(
                      value: 'custom_proxy',
                      child: Text(t.ptilo.site_network_mode_custom),
                    ),
                  ],
                  onChanged: _benchmarkRunning
                      ? null
                      : (value) {
                          if (value == null) return;
                          setState(() {
                            _mode = value;
                            _clearBenchmarkResults();
                          });
                          _saveDraft();
                        },
                ),
                if (_mode == 'custom_proxy') ...[
                  const SizedBox(height: 12),
                  TextField(
                    key: const ValueKey('site_network_proxy_url'),
                    controller: _proxyController,
                    enabled: !_benchmarkRunning,
                    keyboardType: TextInputType.url,
                    decoration: InputDecoration(
                      labelText: t.ptilo.site_network_proxy,
                      hintText: t.ptilo.site_network_proxy_hint,
                      border: const OutlineInputBorder(),
                    ),
                    onChanged: _benchmarkRunning
                        ? null
                        : (_) => setState(_clearBenchmarkResults),
                    onSubmitted: (_) => _saveDraft(),
                  ),
                ],
                SwitchListTile.adaptive(
                  key: const ValueKey('site_network_enable_doh'),
                  contentPadding: EdgeInsets.zero,
                  title: Text(t.ptilo.site_network_doh),
                  subtitle: Text(t.ptilo.site_network_doh_hint),
                  value: _enableDoh,
                  onChanged: _benchmarkRunning
                      ? null
                      : (value) {
                          setState(() {
                            _enableDoh = value;
                            _clearBenchmarkResults();
                          });
                          _saveDraft();
                        },
                ),
                if (_enableDoh) ...[
                  TextField(
                    key: const ValueKey('site_network_doh_endpoint'),
                    controller: _dohController,
                    enabled: !_benchmarkRunning,
                    keyboardType: TextInputType.url,
                    decoration: InputDecoration(
                      labelText: t.ptilo.site_network_doh_endpoint,
                      border: const OutlineInputBorder(),
                    ),
                    onChanged: _benchmarkRunning
                        ? null
                        : (_) => setState(_clearBenchmarkResults),
                    onSubmitted: (_) => _saveDraft(),
                  ),
                  const SizedBox(height: 8),
                ],
                SwitchListTile.adaptive(
                  key: const ValueKey('site_network_enable_sni_bypass'),
                  contentPadding: EdgeInsets.zero,
                  title: Text(t.ptilo.site_network_sni),
                  subtitle: Text(t.ptilo.site_network_sni_hint),
                  value: _enableSniBypass,
                  onChanged: _benchmarkRunning
                      ? null
                      : (value) {
                          setState(() {
                            _enableSniBypass = value;
                            _clearBenchmarkResults();
                          });
                          _saveDraft();
                        },
                ),
                const SizedBox(height: 8),
                TextField(
                  key: const ValueKey('site_network_host_overrides'),
                  controller: _hostsController,
                  enabled: !_benchmarkRunning,
                  minLines: 2,
                  maxLines: 5,
                  keyboardType: TextInputType.multiline,
                  decoration: InputDecoration(
                    labelText: t.ptilo.site_network_hosts,
                    hintText: t.ptilo.site_network_hosts_hint,
                    helperText: t.ptilo.site_network_hosts_help,
                    border: const OutlineInputBorder(),
                  ),
                  onChanged: _benchmarkRunning
                      ? null
                      : (_) => setState(_clearBenchmarkResults),
                  onSubmitted: (_) => _saveDraft(),
                ),
                const SizedBox(height: 12),
                Wrap(
                  alignment: WrapAlignment.end,
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    OutlinedButton.icon(
                      key: const ValueKey('site_network_benchmark'),
                      onPressed: _benchmarkRunning ? null : _runBenchmark,
                      icon: _benchmarkRunning
                          ? const SizedBox.square(
                              dimension: 18,
                              child: CircularProgressIndicator(strokeWidth: 2),
                            )
                          : const GlyphIcon(AppGlyphs.networkCheck, size: 18),
                      label: Text(
                        _benchmarkRunning
                            ? t.ptilo.site_network_benchmark_running
                            : t.ptilo.site_network_benchmark,
                      ),
                    ),
                    FilledButton.icon(
                      key: const ValueKey('site_network_save'),
                      onPressed: _benchmarkRunning ? null : _saveDraft,
                      icon: const GlyphIcon(AppGlyphs.check, size: 18),
                      label: Text(t.ptilo.site_network_save),
                    ),
                  ],
                ),
                if (_benchmarkMessage != null) ...[
                  const SizedBox(height: 8),
                  Text(
                    _benchmarkMessage!,
                    key: const ValueKey('site_network_benchmark_message'),
                    style: textTheme.bodySmall?.copyWith(
                      color: _benchmarkPolicyApplied
                          ? scheme.primary
                          : scheme.error,
                    ),
                  ),
                ],
                if (_benchmarkResults.isNotEmpty) ...[
                  const SizedBox(height: 12),
                  Text(
                    t.ptilo.site_network_benchmark_results,
                    style: textTheme.titleSmall,
                  ),
                  const SizedBox(height: 4),
                  for (var index = 0; index < _benchmarkResults.length; index++)
                    _buildBenchmarkResult(
                      index,
                      _benchmarkResults[index],
                      scheme,
                      textTheme,
                    ),
                ],
              ],
            ],
            if (_formatError != null || _draftError != null) ...[
              const SizedBox(height: 8),
              Text(
                _draftError ?? _formatError!,
                style: textTheme.bodySmall?.copyWith(color: scheme.error),
              ),
            ],
          ],
        ),
      ),
    );
  }

  Widget _buildBenchmarkResult(
    int index,
    Map<String, Object?> result,
    ColorScheme scheme,
    TextTheme textTheme,
  ) {
    final reachable = _isReachable(result);
    final selected = index == _selectedBenchmarkIndex;
    final latency = result['latencyMs'];
    return Card(
      key: ValueKey('site_network_benchmark_result_$index'),
      color: selected ? scheme.secondaryContainer : scheme.surfaceContainerLow,
      child: ListTile(
        dense: true,
        leading: GlyphIcon(
          reachable ? AppGlyphs.checkCircle : AppGlyphs.error,
          color: reachable ? scheme.primary : scheme.error,
        ),
        title: Text(_benchmarkCandidateLabel(result)),
        subtitle: Text(
          reachable
              ? t.ptilo.site_network_benchmark_reachable(
                  latency: latency is num ? latency : '',
                )
              : t.ptilo.site_network_benchmark_unreachable,
          maxLines: 2,
          overflow: TextOverflow.ellipsis,
        ),
        trailing: selected
            ? Text(
                _benchmarkPolicyApplied
                    ? t.ptilo.site_network_benchmark_applied_label
                    : t.ptilo.site_network_benchmark_recommended,
                style: textTheme.labelMedium?.copyWith(
                  color: scheme.onSecondaryContainer,
                ),
              )
            : null,
      ),
    );
  }
}

final class _SiteChoice {
  const _SiteChoice({required this.id, required this.label, String? registryId})
    : registryId = registryId ?? id;

  final String id;
  final String label;
  final String registryId;
}
