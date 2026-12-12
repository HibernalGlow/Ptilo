import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:slang_flutter/slang_flutter.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 独立弹窗也可能挂在模块外的 Navigator 上；没有模块翻译作用域时使用 slang 当前语言。
Translations ptiloSettingTranslations(BuildContext context) =>
    context
        .dependOnInheritedWidgetOfExactType<
          InheritedLocaleData<AppLocale, Translations>
        >()
        ?.translations ??
    t;

/// 待录入共享 slang 字典的旧文案。选择语言只读 slang，避免 Material 默认 en 覆盖 Ptilo 的 zh_CN。
String ptiloL10n(BuildContext context, String zh, String en) =>
    ptiloSettingTranslations(context).$meta.locale == AppLocale.enUs ? en : zh;

/// 保存兼容设置键，并通知 PtiloLocaleHost 重建 Material locale 和 slang 作用域。
Future<void> ptiloApplySettingsLocale(
  PtiloSettingsStore store,
  AppLocale locale,
) async {
  await store.setValue('ui.language', locale == AppLocale.enUs ? 'en' : 'zh');
  await LocaleSettings.setLocale(locale);
}

/// 1:1 对齐原版 `DetailPaneScaffold` / `PtiloSettingsScreen` 背景色：
/// 昼间模式使用 `surfaceContainerLow` (`#F3F4E9`)，使 `surfaceBright` (`#F9FAEF`) 分段卡片清晰浮起；
/// 夜间模式使用 `surface` 与 `surfaceContainerHigh` 形成层级对比。
Color ptiloSettingsPaneBackground(ColorScheme scheme) {
  return scheme.brightness == Brightness.dark
      ? scheme.surface
      : scheme.surfaceContainerLow;
}

/// 1:1 对齐原版 `CustomColors.listItemColors` 容器色：
/// 昼间 `surfaceBright`，夜间 `surfaceContainerHigh`。
Color ptiloSettingsCardBackground(ColorScheme scheme) {
  return scheme.brightness == Brightness.dark
      ? scheme.surfaceContainerHigh
      : scheme.surfaceBright;
}

/// 统一带数值徽标标签的滑块行（复用于画框设置、阅读器排版、缩略图定制、卡片弹窗等）。
class PtiloLabeledSliderRow extends StatelessWidget {
  const PtiloLabeledSliderRow({
    super.key,
    required this.label,
    required this.valueText,
    required this.value,
    required this.min,
    required this.max,
    this.divisions,
    required this.onChanged,
    this.trailingIcon,
    this.minLabel,
    this.midLabel,
    this.maxLabel,
    this.sliderKey,
  });

  final String label;
  final String valueText;
  final double value;
  final double min;
  final double max;
  final int? divisions;
  final ValueChanged<double> onChanged;
  final IconData? trailingIcon;
  final String? minLabel;
  final String? midLabel;
  final String? maxLabel;
  final Key? sliderKey;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            Expanded(
              child: Text(
                label,
                style: tt.labelLarge?.copyWith(
                  color: scheme.onSurface,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
            Text(
              valueText,
              style: tt.labelLarge?.copyWith(
                color: scheme.primary,
                fontWeight: FontWeight.w800,
              ),
            ),
            if (trailingIcon != null) ...[
              const SizedBox(width: 8),
              VenireAutoGlyphIcon.fromIconData(trailingIcon, size: 18, color: scheme.onSurfaceVariant),
            ],
          ],
        ),
        VenireSlider(
          key: sliderKey,
          value: value.clamp(min, max),
          min: min,
          max: max,
          divisions: divisions,
          onChanged: onChanged,
        ),
        if (minLabel != null || midLabel != null || maxLabel != null)
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Text(
                minLabel ?? '',
                style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
              Text(
                midLabel ?? '',
                style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
              Text(
                maxLabel ?? '',
                style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
            ],
          ),
      ],
    );
  }
}
