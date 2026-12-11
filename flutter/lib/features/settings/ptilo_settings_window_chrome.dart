import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:venire_window_chrome/venire_window_chrome.dart';

import 'package:venire_design_system/venire_design_system.dart';
/// 桌面窗口外观卡片：三档标题栏直选。
///
/// 只在桌面平台出现；移动端与 Web 返回空列表，设置页不显示这一组。
///
/// 三档口径与 Rossi 一致（透明 + 融合两个布尔开关），但这里直接给三档，
/// 少一次「先开透明再开融合」的操作（见 Ptilo AGENTS.md「减少摩擦」）。
List<Widget> buildPtiloWindowChromeSettings({
  required BuildContext context,
  required PtiloSettingsStore settingsStore,
  required VenireTitleBarStyle current,
  required ValueChanged<VenireTitleBarStyle> onChanged,
}) {
  if (!venireWindowChromeSupported) return const [];

  return [
    PtiloSettingsGroupCard(
      title: ptiloL10n(context, '桌面窗口标题栏', 'Desktop Window Title Bar'),
      subtitle: ptiloL10n(
        context,
        '控制 macOS / Windows / Linux 窗口顶部那条栏的画法',
        'How the bar at the top of the desktop window is drawn',
      ),
      child: Column(
        children: [
          for (var i = 0; i < VenireTitleBarStyle.values.length; i++)
            _buildTile(
              context,
              style: VenireTitleBarStyle.values[i],
              index: i,
              count: VenireTitleBarStyle.values.length,
              selected: current,
              onChanged: onChanged,
            ),
        ],
      ),
    ),
  ];
}

Widget _buildTile(
  BuildContext context, {
  required VenireTitleBarStyle style,
  required int index,
  required int count,
  required VenireTitleBarStyle selected,
  required ValueChanged<VenireTitleBarStyle> onChanged,
}) {
  final scheme = Theme.of(context).colorScheme;
  final isSelected = style == selected;
  return PtiloSegmentedTile(
    index: index,
    count: count,
    onTap: () => onChanged(style),
    child: Row(
      key: ValueKey('ptilo_settings_title_bar_${style.name}'),
      children: [
        VenireAutoGlyphIcon.fromIconData(switch (style) {
            VenireTitleBarStyle.native => Icons.crop_portrait_rounded,
            VenireTitleBarStyle.transparent => Icons.gradient_rounded,
            VenireTitleBarStyle.fused => Icons.view_agenda_rounded,
          }, size: 20, color: isSelected ? scheme.primary : scheme.onSurfaceVariant),
        const SizedBox(width: 14),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                _titleOf(context, style),
                style: Theme.of(context).textTheme.titleSmall?.copyWith(
                  fontWeight: FontWeight.w700,
                ),
              ),
              Text(
                _subtitleOf(context, style),
                style: Theme.of(context).textTheme.bodySmall?.copyWith(
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ],
          ),
        ),
        if (isSelected)
          GlyphIcon(AppGlyphs.checkCircle, fill: 1.0, size: 20, color: scheme.primary),
      ],
    ),
  );
}

String _titleOf(BuildContext context, VenireTitleBarStyle style) =>
    switch (style) {
      VenireTitleBarStyle.native => ptiloL10n(context, '原生标题栏', 'Native'),
      VenireTitleBarStyle.transparent => ptiloL10n(
        context,
        '透明标题栏',
        'Transparent',
      ),
      VenireTitleBarStyle.fused => ptiloL10n(context, '内嵌标题栏', 'Fused'),
    };

String _subtitleOf(BuildContext context, VenireTitleBarStyle style) =>
    switch (style) {
      VenireTitleBarStyle.native => ptiloL10n(
        context,
        '系统默认：占一行、有底色，内容从栏下方开始',
        'System default: one row with a background, content starts below',
      ),
      VenireTitleBarStyle.transparent => ptiloL10n(
        context,
        '不画底色，内容背景透上来，栏仍占一行',
        'No background; the content shows through, the bar keeps its row',
      ),
      VenireTitleBarStyle.fused => ptiloL10n(
        context,
        '内容顶到窗口最上方，红绿灯浮在内容之上',
        'Content reaches the top edge; traffic lights float above it',
      ),
    };
