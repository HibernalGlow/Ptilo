import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:slang_flutter/slang_flutter.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';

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

/// 1:1 复刻原版 `CardsLivePreviewStage` / `PtiloCardFrameLivePreview`：
/// 供「画框与卡片设置页」与「画框精细自定义弹窗」共用，实时响应比例/叠层/圆角/开关变化。
class PtiloLiveArtworkPreviewCard extends StatelessWidget {
  const PtiloLiveArtworkPreviewCard({
    super.key,
    required this.infoStyle,
    required this.aspectMode,
    required this.cornerRadius,
    required this.overlayOpacity,
    required this.showTitle,
    required this.titleMaxLines,
    required this.showTags,
    this.tagDisplayMode,
    required this.showAuthor,
    required this.showBadges,
    required this.showBookmarks,
    this.height = 176,
  });

  final PtiloCardInfoStyle infoStyle;
  final PtiloCardAspectMode aspectMode;
  final double cornerRadius;
  final double overlayOpacity;
  final bool showTitle;
  final int titleMaxLines;
  final bool showTags;
  final PtiloCardTagDisplayMode? tagDisplayMode;
  final bool showAuthor;
  final bool showBadges;
  final bool showBookmarks;
  final double height;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final radius = cornerRadius.clamp(4.0, 28.0);
    final title = ptiloL10n(
      context,
      '夏夜星轨与海风',
      'Summer Starlight & Sea Breeze',
    );
    final author = ptiloL10n(context, '纸风车工作室', 'Pinwheel Studio');

    Widget buildImageBody({required Widget? overlay}) {
      return Container(
        height: height,
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(radius),
          gradient: LinearGradient(
            begin: Alignment.topLeft,
            end: Alignment.bottomRight,
            colors: [
              scheme.primaryContainer,
              scheme.secondaryContainer,
              scheme.primary.withValues(alpha: 0.48),
            ],
          ),
        ),
        child: Stack(
          fit: StackFit.expand,
          children: [
            if (showBadges)
              Positioned(
                top: 10,
                left: 10,
                child: Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 8,
                    vertical: 3,
                  ),
                  decoration: BoxDecoration(
                    color: Colors.black.withValues(alpha: 0.52),
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: const Text(
                    '3P',
                    style: TextStyle(
                      color: Colors.white,
                      fontSize: 10,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                ),
              ),
            if (overlay != null) overlay,
          ],
        ),
      );
    }

    Widget buildMetaLine({required bool onDark}) {
      final fg = onDark ? Colors.white : scheme.onSurface;
      final sub = onDark
          ? Colors.white.withValues(alpha: 0.84)
          : scheme.onSurfaceVariant;
      return Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (showTitle)
            Text(
              title,
              maxLines: titleMaxLines.clamp(1, 3),
              overflow: TextOverflow.ellipsis,
              style: tt.labelLarge?.copyWith(
                color: fg,
                fontWeight: FontWeight.w800,
              ),
            ),
          if ((tagDisplayMode ??
                  (showTags
                      ? PtiloCardTagDisplayMode.all
                      : PtiloCardTagDisplayMode.off)) !=
              PtiloCardTagDisplayMode.off) ...[
            const SizedBox(height: 3),
            Wrap(
              spacing: 4,
              children: [
                for (final entry in (tagDisplayMode ==
                        PtiloCardTagDisplayMode.favoritesOnly
                    ? const [(label: '#夜空', fav: true)]
                    : const [
                        (label: '#夜空', fav: true),
                        (label: '#风景', fav: false),
                        (label: '#原创', fav: false),
                      ]))
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 6,
                      vertical: 2,
                    ),
                    decoration: BoxDecoration(
                      color: entry.fav
                          ? scheme.primaryContainer.withValues(alpha: 0.88)
                          : (onDark
                                ? Colors.white.withValues(alpha: 0.16)
                                : scheme.surfaceContainerHighest),
                      borderRadius: BorderRadius.circular(entry.fav ? 999 : 6),
                    ),
                    child: Text(
                      entry.label,
                      style: tt.labelSmall?.copyWith(
                        fontSize: 10,
                        fontWeight: entry.fav
                            ? FontWeight.w700
                            : FontWeight.w500,
                        color: entry.fav ? scheme.onPrimaryContainer : fg,
                      ),
                    ),
                  ),
              ],
            ),
          ],
          if (showAuthor || showBookmarks) ...[
            const SizedBox(height: 4),
            Row(
              children: [
                if (showAuthor) ...[
                  CircleAvatar(
                    radius: 8,
                    backgroundColor: scheme.primary,
                    child: Text(
                      '纸',
                      style: TextStyle(
                        fontSize: 8,
                        color: scheme.onPrimary,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                  const SizedBox(width: 5),
                  Expanded(
                    child: Text(
                      showBookmarks ? '$author · 4820' : author,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: tt.labelSmall?.copyWith(color: sub),
                    ),
                  ),
                ] else
                  const Spacer(),
                if (showBookmarks)
                  Container(
                    padding: const EdgeInsets.all(5),
                    decoration: BoxDecoration(
                      color: scheme.tertiaryContainer,
                      shape: BoxShape.circle,
                    ),
                    child: GlyphIcon(AppGlyphs.heart, fill: 1.0, size: 13, color: scheme.onTertiaryContainer),
                  ),
              ],
            ),
          ],
        ],
      );
    }

    return Center(
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 280),
        child: Material(
          color: scheme.surfaceContainerLowest,
          borderRadius: BorderRadius.circular(radius),
          clipBehavior: Clip.antiAlias,
          child: switch (infoStyle) {
            PtiloCardInfoStyle.minimal => buildImageBody(overlay: null),
            PtiloCardInfoStyle.overlay => buildImageBody(
              overlay: Positioned(
                left: 0,
                right: 0,
                bottom: 0,
                child: Container(
                  padding: const EdgeInsets.fromLTRB(12, 22, 12, 10),
                  decoration: BoxDecoration(
                    gradient: LinearGradient(
                      begin: Alignment.topCenter,
                      end: Alignment.bottomCenter,
                      colors: [
                        Colors.transparent,
                        Colors.black.withValues(
                          alpha: overlayOpacity.clamp(0.25, 0.92),
                        ),
                      ],
                    ),
                  ),
                  child: buildMetaLine(onDark: true),
                ),
              ),
            ),
            PtiloCardInfoStyle.below => Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                buildImageBody(overlay: null),
                Padding(
                  padding: const EdgeInsets.all(10),
                  child: buildMetaLine(onDark: false),
                ),
              ],
            ),
          },
        ),
      ),
    );
  }
}
