import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// Parfait-style Image Host auto-race & 5-layer connectivity probe widget
/// mounted inside Network Settings (`PtiloNetworkSettingsPane`).
class PtiloNetworkProbeCard extends StatefulWidget {
  const PtiloNetworkProbeCard({
    super.key,
    required this.controller,
    required this.settingsStore,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloNetworkProbeCard> createState() => _PtiloNetworkProbeCardState();
}

class _PtiloNetworkProbeCardState extends State<PtiloNetworkProbeCard> {
  bool _racing = false;
  bool _probing = false;
  Map<String, Object?>? _raceReport;
  Map<String, Object?>? _probeReport;
  String? _errorText;

  Future<void> _runImageRace() async {
    if (_racing || !widget.controller.isLiveBackend) return;
    setState(() {
      _racing = true;
      _errorText = null;
    });
    try {
      final res = await widget.controller.client.raceImageHostsRust();
      if (!mounted) return;
      setState(() => _raceReport = res);
    } catch (e) {
      if (!mounted) return;
      setState(() => _errorText = '$e');
    } finally {
      if (mounted) setState(() => _racing = false);
    }
  }

  Future<void> _runLayeredProbe() async {
    if (_probing || !widget.controller.isLiveBackend) return;
    setState(() {
      _probing = true;
      _errorText = null;
    });
    try {
      final res = await widget.controller.client
          .runLayeredConnectivityProbeRust(includeImageRace: true);
      if (!mounted) return;
      setState(() {
        _probeReport = res;
        final embeddedRace = res['imageRace'];
        if (embeddedRace is Map<String, Object?>) {
          _raceReport = embeddedRace;
        }
      });
    } catch (e) {
      if (!mounted) return;
      setState(() => _errorText = '$e');
    } finally {
      if (mounted) setState(() => _probing = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final raceResults =
        (_raceReport?['results'] as List<Object?>? ?? const [])
            .whereType<Map>()
            .toList(growable: false);
    final bestMode = _raceReport?['bestMode']?.toString();
    final layers = (_probeReport?['layers'] as List<Object?>? ?? const [])
        .whereType<Map>()
        .toList(growable: false);
    final recommendation = _probeReport?['recommendation']?.toString();

    return Column(
      children: [
        PtiloSegmentedTile(
          key: const ValueKey('net_image_host_race_tile'),
          index: 0,
          count: 2,
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Icon(
                    Icons.speed_rounded,
                    size: 22,
                    color: scheme.primary,
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          t.ptilo.image_host_race_action,
                          style: textTheme.bodyLarge?.copyWith(
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          t.ptilo.image_host_race_subtitle,
                          style: textTheme.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(width: 8),
                  FilledButton.tonal(
                    key: const ValueKey('net_image_host_race_btn'),
                    onPressed: _racing ? null : _runImageRace,
                    style: FilledButton.styleFrom(
                      shape: const StadiumBorder(),
                      visualDensity: VisualDensity.compact,
                    ),
                    child: Text(
                      _racing
                          ? t.ptilo.testing
                          : t.ptilo.image_host_race_action,
                    ),
                  ),
                ],
              ),
              if (_racing) ...[
                const SizedBox(height: 10),
                const M3EProgressIndicator.linear(),
                const SizedBox(height: 4),
                Text(
                  t.ptilo.image_host_race_running,
                  style: textTheme.bodySmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              ],
              if (raceResults.isNotEmpty) ...[
                const SizedBox(height: 10),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    for (final row in raceResults)
                      Chip(
                        visualDensity: VisualDensity.compact,
                        shape: const StadiumBorder(),
                        avatar: Icon(
                          row['ok'] == true
                              ? Icons.check_circle_rounded
                              : Icons.error_outline_rounded,
                          size: 16,
                          color: row['ok'] == true
                              ? scheme.primary
                              : scheme.error,
                        ),
                        label: Text(
                          row['ok'] == true
                              ? '${row['mode']} · ${row['latencyMs']}ms (${row['speed'] ?? ''})'
                              : '${row['mode']} · ${t.ptilo.failed}',
                        ),
                      ),
                  ],
                ),
                const SizedBox(height: 8),
                Wrap(
                  spacing: 8,
                  runSpacing: 6,
                  children: [
                    FilledButton.tonal(
                      key: const ValueKey('net_apply_auto_host_btn'),
                      onPressed: () => widget.settingsStore.setValue(
                        'network.imageHostMode',
                        'AUTO',
                      ),
                      style: FilledButton.styleFrom(
                        shape: const StadiumBorder(),
                        visualDensity: VisualDensity.compact,
                      ),
                      child: Text(t.ptilo.image_host_apply_auto),
                    ),
                    if (bestMode != null && bestMode.isNotEmpty)
                      OutlinedButton(
                        key: const ValueKey('net_apply_best_host_btn'),
                        onPressed: () => widget.settingsStore.setValue(
                          'network.imageHostMode',
                          bestMode,
                        ),
                        style: OutlinedButton.styleFrom(
                          shape: const StadiumBorder(),
                          visualDensity: VisualDensity.compact,
                        ),
                        child: Text(bestMode),
                      ),
                  ],
                ),
              ],
            ],
          ),
        ),
        PtiloSegmentedTile(
          key: const ValueKey('net_layered_probe_tile'),
          index: 1,
          count: 2,
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Icon(
                    Icons.layers_rounded,
                    size: 22,
                    color: scheme.primary,
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          t.ptilo.layered_probe_action,
                          style: textTheme.bodyLarge?.copyWith(
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          t.ptilo.layered_probe_subtitle,
                          style: textTheme.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(width: 8),
                  FilledButton.tonal(
                    key: const ValueKey('net_layered_probe_btn'),
                    onPressed: _probing ? null : _runLayeredProbe,
                    style: FilledButton.styleFrom(
                      shape: const StadiumBorder(),
                      visualDensity: VisualDensity.compact,
                    ),
                    child: Text(
                      _probing
                          ? t.ptilo.testing
                          : t.ptilo.layered_probe_action,
                    ),
                  ),
                ],
              ),
              if (_probing) ...[
                const SizedBox(height: 10),
                const M3EProgressIndicator.linear(),
                const SizedBox(height: 4),
                Text(
                  t.ptilo.layered_probe_running,
                  style: textTheme.bodySmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              ],
              if (recommendation != null && recommendation.isNotEmpty) ...[
                const SizedBox(height: 10),
                Material(
                  color: scheme.secondaryContainer,
                  borderRadius: BorderRadius.circular(14),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 8,
                    ),
                    child: Text(
                      recommendation,
                      style: textTheme.bodySmall?.copyWith(
                        color: scheme.onSecondaryContainer,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ),
                ),
              ],
              if (layers.isNotEmpty) ...[
                const SizedBox(height: 8),
                for (final layer in layers)
                  Padding(
                    padding: const EdgeInsets.only(top: 3),
                    child: Text(
                      '${layer['ok'] == true ? "✓" : "✗"} ${layer['title'] ?? layer['layer']} · ${layer['latencyMs'] ?? 0}ms${layer['detail'] != null ? ' · ${layer['detail']}' : ''}',
                      style: textTheme.bodySmall?.copyWith(
                        color: layer['ok'] == true
                            ? scheme.primary
                            : scheme.error,
                      ),
                    ),
                  ),
              ],
              if (_errorText != null) ...[
                const SizedBox(height: 8),
                Text(
                  _errorText!,
                  style: textTheme.bodySmall?.copyWith(color: scheme.error),
                ),
              ],
            ],
          ),
        ),
      ],
    );
  }
}
