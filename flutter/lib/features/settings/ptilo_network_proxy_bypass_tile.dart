import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 直连时是否绕过系统代理（`network.bypassSystemProxy`，Rust 直连层读取，默认开启）。
/// 参考 pipixiv `BypassSetting.Direct` 与 Ptilo `PixivNetworkFactory` 的 NO_PROXY 行为。
class PtiloNetworkProxyBypassTile extends StatelessWidget {
  const PtiloNetworkProxyBypassTile({
    super.key,
    required this.store,
    required this.index,
    required this.count,
  });

  static const settingKey = 'network.bypassSystemProxy';
  static const legacyKey = 'network.bypass_system_proxy';

  final PtiloSettingsStore store;
  final int index;
  final int count;

  bool get _value => store.hasKey(settingKey)
      ? store.boolValue(settingKey, true)
      : store.boolValue(legacyKey, true);

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final value = _value;
    return PtiloSegmentedTile(
      key: const ValueKey('net_bypass_system_proxy'),
      index: index,
      count: count,
      onTap: () => store.setValue(settingKey, !value),
      child: Row(
        children: [
          Icon(
            Icons.alt_route_rounded,
            size: 22,
            color: scheme.onSurfaceVariant,
          ),
          const SizedBox(width: 16),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  t.ptilo.bypass_system_proxy_bypasssystemproxy,
                  style: textTheme.bodyLarge?.copyWith(
                    fontWeight: FontWeight.w500,
                  ),
                ),
                const SizedBox(height: 2),
                Text(
                  t.ptilo.bypass_system_proxy_desc,
                  style: textTheme.bodySmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(width: 12),
          VenireSwitch(
            value: value,
            semanticLabel: t.ptilo.bypass_system_proxy_bypasssystemproxy,
            onChanged: (v) => store.setValue(settingKey, v),
          ),
        ],
      ),
    );
  }
}
