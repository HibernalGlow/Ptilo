import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:venire_network_direct/venire_network_direct.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 复刻原版 `PixivNetworkTarget`。
///
/// `displayName` / `purpose` 走 i18n getter：原版 `PixivNetworkTarget.kt` 的
/// 枚举标签是中文真源，且模块禁止在 `lib/` 写中文字面量。
enum PtiloNetworkTarget {
  appApi('APP_API', Icons.view_day_rounded),
  oauth('OAUTH', Icons.phonelink_lock_rounded),
  web('WEB', Icons.public_rounded),
  image('IMAGE', Icons.grid_view_rounded);

  const PtiloNetworkTarget(this.code, this.icon);

  final String code;
  final IconData icon;

  /// 对齐原版 `PixivNetworkTarget.displayName`。
  String get displayName => switch (this) {
        PtiloNetworkTarget.appApi => t.ptilo.net_target_app_api,
        PtiloNetworkTarget.oauth => t.ptilo.net_target_oauth,
        PtiloNetworkTarget.web => t.ptilo.net_target_web,
        PtiloNetworkTarget.image => t.ptilo.net_target_image,
      };

  /// 对齐原版 `PtiloNetworkModeSettings.kt` 的 `PixivNetworkTarget.purpose`。
  String get purpose => switch (this) {
        PtiloNetworkTarget.appApi => t.ptilo.net_purpose_app_api,
        PtiloNetworkTarget.oauth => t.ptilo.net_purpose_oauth,
        PtiloNetworkTarget.web => t.ptilo.net_purpose_web,
        PtiloNetworkTarget.image => t.ptilo.net_purpose_image,
      };

  String get policyKey => switch (this) {
    PtiloNetworkTarget.appApi => 'appApi',
    PtiloNetworkTarget.oauth => 'oauth',
    PtiloNetworkTarget.web => 'web',
    PtiloNetworkTarget.image => 'image',
  };
}

/// 1:1 复刻原版 `PixivNetworkMode`。
///
/// `displayName` 对齐原版 `PixivNetworkMode.kt` 的中文标签真源。
enum PtiloNetworkMode {
  auto('AUTO'),
  enhanced('ENHANCED'),
  quic('QUIC'),
  compatible('COMPATIBLE'),
  standard('STANDARD');

  const PtiloNetworkMode(this.code);

  final String code;

  String get displayName => switch (this) {
        PtiloNetworkMode.auto => t.ptilo.net_mode_auto,
        PtiloNetworkMode.enhanced => t.ptilo.net_mode_enhanced,
        PtiloNetworkMode.quic => t.ptilo.net_mode_quic,
        PtiloNetworkMode.compatible => t.ptilo.net_mode_compatible,
        PtiloNetworkMode.standard => t.ptilo.net_mode_standard,
      };

  static PtiloNetworkMode fromCode(String raw) {
    final normalized = raw.trim().toUpperCase();
    for (final mode in values) {
      if (mode.code == normalized) return mode;
    }
    if (normalized == 'PIPIXIV_ECH') return PtiloNetworkMode.enhanced;
    if (normalized == 'SHAFT_QUIC') return PtiloNetworkMode.quic;
    if (normalized == 'COMPAT_DIRECT') return PtiloNetworkMode.compatible;
    return PtiloNetworkMode.auto;
  }

  String summary(bool directConnect) => switch (this) {
    PtiloNetworkMode.auto =>
      directConnect
          ? t.ptilo.direct_is_on_available_transport_is_chosen_per_request
          : t.ptilo.direct_is_off_using_standard_https,
    PtiloNetworkMode.enhanced => t.ptilo.net_summary_enhanced,
    PtiloNetworkMode.quic => t.ptilo.net_summary_quic,
    PtiloNetworkMode.compatible => t.ptilo.net_summary_compatible,
    PtiloNetworkMode.standard => t.ptilo.net_summary_standard,
  };

  String? unavailableReason(PtiloNetworkTarget target) => switch (this) {
    PtiloNetworkMode.enhanced =>
      target == PtiloNetworkTarget.image
          ? t.ptilo.this_request_does_not_support_ech_yet
          : null,
    PtiloNetworkMode.quic =>
      target == PtiloNetworkTarget.image
          ? t.ptilo.image_requests_do_not_support_quic
          : null,
    _ => null,
  };
}

/// 1:1 复刻原版 `PtiloNetworkModeSettings.kt`。
class PtiloNetworkModeSection extends StatelessWidget {
  const PtiloNetworkModeSection({
    super.key,
    required this.controller,
    required this.settingsStore,
    required this.directConnect,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final bool directConnect;

  PtiloNetworkMode _modeForTarget(PtiloNetworkTarget target) {
    // 1:1 对齐原版 `PixivNetworkSettingsCompat.kt` 键形状 `network.{target}Mode`（GAP-NET-002）。
    final canonical = settingsStore.stringValue(
      'network.${target.policyKey}Mode',
      '',
    );
    if (canonical.isNotEmpty) {
      return PtiloNetworkMode.fromCode(canonical);
    }
    // 一次性只读迁移旧键，互不串扰。
    final legacyPerTarget = settingsStore.stringValue(
      'network.pixivNetworkPolicy.${target.policyKey}',
      '',
    );
    if (legacyPerTarget.isNotEmpty) {
      return PtiloNetworkMode.fromCode(legacyPerTarget);
    }
    return PtiloNetworkMode.auto;
  }

  Future<void> _selectTargetMode(
    PtiloNetworkTarget target,
    PtiloNetworkMode mode,
  ) async {
    await settingsStore.setValue(
      'network.${target.policyKey}Mode',
      mode.code,
    );
    if (target == PtiloNetworkTarget.appApi) {
      final directMode = switch (mode) {
        PtiloNetworkMode.enhanced => DirectTransportMode.rhttpEch,
        PtiloNetworkMode.compatible => DirectTransportMode.rhttpSniBypass,
        PtiloNetworkMode.quic => DirectTransportMode.jvmConscryptFallback,
        PtiloNetworkMode.standard => DirectTransportMode.systemDirect,
        PtiloNetworkMode.auto => DirectTransportMode.rhttpSniBypass,
      };
      controller.setDirectNetworkConfig(
        DirectTransportConfig(
          mode: directMode,
          dohPreset: controller.directNetworkConfig.dohPreset,
        ),
      );
    }
  }

  Future<void> _showTransportPicker(
    BuildContext context,
    PtiloNetworkTarget target,
  ) async {
    final selected = _modeForTarget(target);
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    await VenireAdaptiveSheet.show<void>(
      context: context,
      title: t.ptilo.target_displayname_connection_method(
        ph1: target.displayName,
      ),
      detents: const [0.62, 0.9],
      builder: (sheetCtx, scrollController) {
        return SingleChildScrollView(
          controller: scrollController,
          padding: const EdgeInsets.fromLTRB(16, 4, 16, 20),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 8),
                child: Text(
                  target.purpose,
                  style: textTheme.bodyMedium?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              ),
              const SizedBox(height: 14),
              for (var i = 0; i < PtiloNetworkMode.values.length; i++)
                Builder(
                  builder: (_) {
                    final mode = PtiloNetworkMode.values[i];
                    final unavailable = mode.unavailableReason(target);
                    final enabled = unavailable == null;
                    final summaryText = [
                      mode.summary(directConnect),
                      ?unavailable,
                    ].join('\n');
                    return PtiloSegmentedTile(
                      key: ValueKey('net_mode_${target.code}_${mode.code}'),
                      index: i,
                      count: PtiloNetworkMode.values.length,
                      onTap: enabled
                          ? () {
                              Navigator.of(sheetCtx).pop();
                              _selectTargetMode(target, mode);
                            }
                          : null,
                      child: Opacity(
                        opacity: enabled ? 1.0 : 0.5,
                        child: Row(
                          children: [
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    mode.displayName,
                                    style: textTheme.bodyLarge,
                                  ),
                                  const SizedBox(height: 2),
                                  Text(
                                    summaryText,
                                    style: textTheme.bodySmall?.copyWith(
                                      color: enabled
                                          ? scheme.onSurfaceVariant
                                          : scheme.onSurface,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                            M3ERadio<PtiloNetworkMode>(
                              value: mode,
                              groupValue: selected,
                              onChanged: enabled
                                  ? (_) {
                                      Navigator.of(sheetCtx).pop();
                                      _selectTargetMode(target, mode);
                                    }
                                  : null,
                            ),
                          ],
                        ),
                      ),
                    );
                  },
                ),
            ],
          ),
        );
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Material(
          color: scheme.primaryContainer,
          borderRadius: BorderRadius.circular(28),
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Row(
              children: [
                Material(
                  color: scheme.primary,
                  borderRadius: BorderRadius.circular(16),
                  child: SizedBox(
                    width: 44,
                    height: 44,
                    child: Icon(
                      Icons.bolt_rounded,
                      color: scheme.onPrimary,
                      size: 22,
                    ),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      // 原版用 typography.titleLargeEmphasized（加粗强调标题）。
                      Text(
                        t.ptilo.connection_method,
                        style: textTheme.titleLarge?.copyWith(
                          color: scheme.onPrimaryContainer,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        t
                            .ptilo
                            .pick_a_request_type_to_switch_between_pipixiv_ech_and_shaft_quic,
                        style: textTheme.bodyMedium?.copyWith(
                          color: scheme.onPrimaryContainer,
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 8),
        for (var i = 0; i < PtiloNetworkTarget.values.length; i++)
          Builder(
            builder: (_) {
              final target = PtiloNetworkTarget.values[i];
              final mode = _modeForTarget(target);
              return PtiloSegmentedTile(
                key: ValueKey('net_target_${target.code}'),
                index: i,
                count: PtiloNetworkTarget.values.length,
                onTap: () => _showTransportPicker(context, target),
                child: Row(
                  children: [
                    Icon(target.icon, size: 22, color: scheme.onSurfaceVariant),
                    const SizedBox(width: 16),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          // 原版 SegmentedListItem 的 content 是加粗标题行。
                          Text(
                            target.displayName,
                            style: textTheme.bodyLarge?.copyWith(
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            mode.displayName,
                            style: textTheme.bodySmall?.copyWith(
                              color: scheme.primary,
                            ),
                          ),
                        ],
                      ),
                    ),
                    Icon(
                      Icons.keyboard_arrow_right_rounded,
                      color: scheme.onSurfaceVariant,
                    ),
                  ],
                ),
              );
            },
          ),
      ],
    );
  }
}
