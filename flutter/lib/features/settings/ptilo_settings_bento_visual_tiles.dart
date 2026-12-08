import 'dart:math' as math;

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:flutter/material.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/reader/ptilo_manga_reader_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:venire_bento_detail/venire_bento_detail.dart' show BentoTileSurface;

/// 1:1 复刻原版 `CardsHeroBentoTile`：
/// `primaryContainer -> secondaryContainer` 竖向渐变底 + 4 张错落迷你画框（含 3P/AI 胶囊与异形装饰）+ 左下角标题。
class PtiloCardsHeroBentoTile extends StatelessWidget {
  const PtiloCardsHeroBentoTile({
    super.key,
    required this.controller,
    required this.settingsStore,
    required this.selected,
    required this.onTap,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final cornerDp = settingsStore.intValue('cards.cardCornerRadiusDp', 16);
    final miniRadius = (cornerDp * 0.72).clamp(5.0, 18.0);
    final miniGap =
        (settingsStore.intValue('cards.cardGridSpacingDp', 12) * 0.45).clamp(
          5.0,
          10.0,
        );

    return BentoTileSurface(
      selected: selected,
      onTap: onTap,
      cornerRadius: 32,
      pressedCornerRadius: 18,
      containerColor: scheme.primaryContainer,
      child: Container(
        decoration: BoxDecoration(
          gradient: LinearGradient(
            begin: Alignment.topCenter,
            end: Alignment.bottomCenter,
            colors: [
              scheme.primaryContainer,
              scheme.secondaryContainer.withValues(alpha: 0.88),
            ],
          ),
        ),
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Expanded(
              child: Row(
                children: [
                  Expanded(
                    child: Column(
                      children: [
                        Expanded(
                          flex: 126,
                          child: _MiniArtworkCard(
                            radius: miniRadius,
                            gradient: [scheme.primary, scheme.tertiary],
                            badgeText: '3P',
                            decorShape: M3EShapeKind.sunny,
                          ),
                        ),
                        SizedBox(height: miniGap),
                        Expanded(
                          flex: 74,
                          child: _MiniArtworkCard(
                            radius: miniRadius,
                            gradient: [
                              scheme.surfaceContainerLowest,
                              scheme.tertiaryContainer,
                            ],
                            decorShape: M3EShapeKind.clover4Leaf,
                          ),
                        ),
                      ],
                    ),
                  ),
                  SizedBox(width: miniGap),
                  Expanded(
                    child: Column(
                      children: [
                        Expanded(
                          flex: 84,
                          child: _MiniArtworkCard(
                            radius: miniRadius,
                            gradient: [
                              scheme.tertiaryContainer,
                              scheme.primary.withValues(alpha: 0.72),
                            ],
                            decorShape: M3EShapeKind.flower,
                          ),
                        ),
                        SizedBox(height: miniGap),
                        Expanded(
                          flex: 116,
                          child: _MiniArtworkCard(
                            radius: miniRadius,
                            gradient: [
                              scheme.secondary,
                              scheme.primary.withValues(alpha: 0.85),
                            ],
                            badgeText: 'AI',
                            decorShape: M3EShapeKind.cookie7Sided,
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 10),
            Text(
              t.ptilo.frame_cards,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: Theme.of(context).textTheme.titleMedium?.copyWith(
                fontWeight: FontWeight.w800,
                color: scheme.onPrimaryContainer,
              ),
            ),
            Text(
              t.ptilo.corner_radius_cornerdp_dp_controller_cardaspectmode_label(
                ph1: cornerDp,
                ph2: controller.cardAspectMode.label,
              ),
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: Theme.of(context).textTheme.labelSmall?.copyWith(
                color: scheme.onPrimaryContainer.withValues(alpha: 0.78),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _MiniArtworkCard extends StatelessWidget {
  const _MiniArtworkCard({
    required this.radius,
    required this.gradient,
    required this.decorShape,
    this.badgeText,
  });

  final double radius;
  final List<Color> gradient;
  final M3EShapeKind decorShape;
  final String? badgeText;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return ClipRRect(
      borderRadius: BorderRadius.circular(radius),
      child: Container(
        decoration: BoxDecoration(
          gradient: LinearGradient(
            begin: Alignment.topLeft,
            end: Alignment.bottomRight,
            colors: gradient,
          ),
        ),
        padding: const EdgeInsets.all(6),
        child: Stack(
          children: [
            Align(
              alignment: Alignment.topLeft,
              child: M3EShapeContainer(
                kind: decorShape,
                width: 16,
                height: 16,
                color: Colors.white.withValues(alpha: 0.34),
              ),
            ),
            if (badgeText != null)
              Align(
                alignment: Alignment.topRight,
                child: Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 5,
                    vertical: 1,
                  ),
                  decoration: BoxDecoration(
                    color: scheme.surface.withValues(alpha: 0.85),
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: Text(
                    badgeText!,
                    style: TextStyle(
                      fontSize: 8,
                      height: 1.2,
                      fontWeight: FontWeight.w800,
                      color: scheme.onSurface,
                    ),
                  ),
                ),
              ),
            Align(
              alignment: Alignment.bottomLeft,
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Container(
                    height: 4,
                    width: 20,
                    decoration: BoxDecoration(
                      color: Colors.white.withValues(alpha: 0.78),
                      borderRadius: BorderRadius.circular(999),
                    ),
                  ),
                  const SizedBox(width: 3),
                  Container(
                    width: 5,
                    height: 5,
                    decoration: BoxDecoration(
                      color: scheme.onPrimary,
                      shape: BoxShape.circle,
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

/// 1:1 复刻原版 `ThemeBentoTile`：
/// `tertiaryContainer` 底 + 3 枚交叠 MD3E 雕塑色块（曲奇 + 花朵 + 柔星爆）+ 右上角明暗模式胶囊。
class PtiloThemeBentoTile extends StatelessWidget {
  const PtiloThemeBentoTile({
    super.key,
    required this.presetName,
    required this.isDark,
    required this.blackTheme,
    required this.selected,
    required this.onTap,
  });

  final String presetName;
  final bool isDark;
  final bool blackTheme;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final modeLabel = blackTheme
        ? 'OLED'
        : (isDark ? t.ptilo.dark : t.ptilo.light);

    return BentoTileSurface(
      selected: selected,
      onTap: onTap,
      cornerRadius: 30,
      containerColor: scheme.tertiaryContainer,
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            Row(
              children: [
                SizedBox(
                  width: 74,
                  height: 34,
                  child: Stack(
                    alignment: Alignment.centerLeft,
                    children: [
                      M3EShapeContainer(
                        kind: M3EShapeKind.cookie9Sided,
                        width: 32,
                        height: 32,
                        color: scheme.primary,
                      ),
                      Positioned(
                        left: 21,
                        child: M3EShapeContainer(
                          kind: M3EShapeKind.flower,
                          width: 32,
                          height: 32,
                          color: scheme.secondary,
                        ),
                      ),
                      Positioned(
                        left: 42,
                        child: M3EShapeContainer(
                          kind: M3EShapeKind.softBurst,
                          width: 32,
                          height: 32,
                          color: scheme.tertiary,
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(width: 6),
                Expanded(
                  child: Align(
                    alignment: Alignment.centerRight,
                    child: FittedBox(
                      fit: BoxFit.scaleDown,
                      alignment: Alignment.centerRight,
                      child: Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 8,
                          vertical: 3,
                        ),
                        decoration: BoxDecoration(
                          color: scheme.onTertiaryContainer.withValues(
                            alpha: 0.14,
                          ),
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Text(
                          modeLabel,
                          maxLines: 1,
                          softWrap: false,
                          style: Theme.of(context).textTheme.labelSmall
                              ?.copyWith(
                                fontWeight: FontWeight.w700,
                                color: scheme.onTertiaryContainer,
                              ),
                        ),
                      ),
                    ),
                  ),
                ),
              ],
            ),
            Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  t.ptilo.theme_colors,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(
                    fontWeight: FontWeight.w800,
                    color: scheme.onTertiaryContainer,
                  ),
                ),
                Text(
                  presetName,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelSmall?.copyWith(
                    color: scheme.onTertiaryContainer.withValues(alpha: 0.78),
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

/// 1:1 复刻原版 `ReaderBentoTile`：
/// 左侧粗体 `Aa` 排版预览 + 模式/方向胶囊，右侧 3×3 九宫格点击区（中枢为花朵异形）。
class PtiloReaderBentoTile extends StatelessWidget {
  const PtiloReaderBentoTile({
    super.key,
    required this.settingsStore,
    required this.selected,
    required this.onTap,
  });

  final PtiloSettingsStore settingsStore;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final rtl = settingsStore.boolValue('reader.rightToLeft', false);
    final rawMode = resolvePtiloDefaultReaderMode(settingsStore);
    final modeLabel = switch (rawMode) {
      'adaptive' => t.ptilo.adaptive,
      'v3_shaft' => t.ptilo.engine,
      _ => t.ptilo.paged,
    };
    final fontSize = settingsStore.intValue('novelReader.fontSizeSp', 17);

    return BentoTileSurface(
      selected: selected,
      onTap: onTap,
      cornerRadius: 30,
      containerColor: scheme.surfaceContainerHigh,
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              crossAxisAlignment: CrossAxisAlignment.center,
              children: [
                Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'Aa',
                      style: TextStyle(
                        fontSize: (fontSize.clamp(14, 22) * 1.45),
                        height: 1.05,
                        fontWeight: FontWeight.w900,
                        color: scheme.primary,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 6,
                        vertical: 2,
                      ),
                      decoration: BoxDecoration(
                        color: scheme.primaryContainer,
                        borderRadius: BorderRadius.circular(999),
                      ),
                      child: Text(
                        '$modeLabel · ${rtl ? 'RTL' : 'LTR'}',
                        style: TextStyle(
                          fontSize: 9,
                          fontWeight: FontWeight.w700,
                          color: scheme.onPrimaryContainer,
                        ),
                      ),
                    ),
                  ],
                ),
                Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    for (var row = 0; row < 3; row++)
                      Padding(
                        padding: EdgeInsets.only(bottom: row < 2 ? 3 : 0),
                        child: Row(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            for (var col = 0; col < 3; col++)
                              Padding(
                                padding: EdgeInsets.only(
                                  right: col < 2 ? 3 : 0,
                                ),
                                child: (row == 1 && col == 1)
                                    ? M3EShapeContainer(
                                        kind: M3EShapeKind.flower,
                                        width: 10,
                                        height: 10,
                                        color: scheme.tertiary,
                                      )
                                    : Container(
                                        width: 10,
                                        height: 10,
                                        decoration: BoxDecoration(
                                          color: (col == 0 || col == 2)
                                              ? scheme.primary.withValues(
                                                  alpha: 0.72,
                                                )
                                              : scheme.surfaceContainerHighest,
                                          borderRadius: BorderRadius.circular(
                                            3.5,
                                          ),
                                        ),
                                      ),
                              ),
                          ],
                        ),
                      ),
                  ],
                ),
              ],
            ),
            Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  '阅读器与操作',
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.titleMedium
                      ?.copyWith(fontWeight: FontWeight.w800),
                ),
                Text(
                  t.ptilo.fontsize_sp_grid_wheel(ph1: fontSize),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelSmall
                      ?.copyWith(color: scheme.onSurfaceVariant),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

/// 1:1 复刻原版 `NavigationBentoTile`：
/// `secondaryContainer` 底 + 迷你线框预览（顶栏 Logo/搜索胶囊 + 右侧气泡指示 + 底部悬浮胶囊 Dock）。
class PtiloNavigationBentoTile extends StatelessWidget {
  const PtiloNavigationBentoTile({
    super.key,
    required this.bubblesOn,
    required this.selected,
    required this.onTap,
  });

  final bool bubblesOn;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return BentoTileSurface(
      selected: selected,
      onTap: onTap,
      cornerRadius: 28,
      containerColor: scheme.secondaryContainer.withValues(alpha: 0.78),
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            Container(
              height: 58,
              width: double.infinity,
              decoration: BoxDecoration(
                color: scheme.surfaceContainerLow,
                borderRadius: BorderRadius.circular(16),
              ),
              padding: const EdgeInsets.all(7),
              child: Stack(
                children: [
                  Align(
                    alignment: Alignment.topLeft,
                    child: Row(
                      children: [
                        M3EShapeContainer(
                          kind: M3EShapeKind.cookie9Sided,
                          width: 9,
                          height: 9,
                          color: scheme.primary,
                        ),
                        const SizedBox(width: 5),
                        Expanded(
                          child: Container(
                            height: 8,
                            decoration: BoxDecoration(
                              color: scheme.surfaceContainerHighest,
                              borderRadius: BorderRadius.circular(999),
                            ),
                          ),
                        ),
                        const SizedBox(width: 5),
                        Container(
                          width: 8,
                          height: 8,
                          decoration: BoxDecoration(
                            color: scheme.secondary,
                            shape: BoxShape.circle,
                          ),
                        ),
                      ],
                    ),
                  ),
                  if (bubblesOn)
                    Align(
                      alignment: Alignment.centerRight,
                      child: M3EShapeContainer(
                        kind: M3EShapeKind.sunny,
                        width: 18,
                        height: 18,
                        color: scheme.tertiary,
                      ),
                    ),
                  Align(
                    alignment: Alignment.bottomCenter,
                    child: Container(
                      height: 16,
                      padding: const EdgeInsets.symmetric(horizontal: 11),
                      decoration: BoxDecoration(
                        color: scheme.primaryContainer,
                        borderRadius: BorderRadius.circular(999),
                      ),
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          Container(
                            width: 14,
                            height: 6,
                            decoration: BoxDecoration(
                              color: scheme.primary,
                              borderRadius: BorderRadius.circular(999),
                            ),
                          ),
                          const SizedBox(width: 6),
                          Container(
                            width: 6,
                            height: 6,
                            decoration: BoxDecoration(
                              color: scheme.onPrimaryContainer.withValues(
                                alpha: 0.45,
                              ),
                              shape: BoxShape.circle,
                            ),
                          ),
                          const SizedBox(width: 6),
                          Container(
                            width: 6,
                            height: 6,
                            decoration: BoxDecoration(
                              color: scheme.onPrimaryContainer.withValues(
                                alpha: 0.45,
                              ),
                              shape: BoxShape.circle,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                ],
              ),
            ),
            Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  t.ptilo.navigation_bubbles,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(
                    fontWeight: FontWeight.w800,
                    color: scheme.onSecondaryContainer,
                  ),
                ),
                Text(
                  '${ptiloL10n(context, 'Venire 侧栏', 'Venire Sidebar')}${bubblesOn ? ' · ${ptiloL10n(context, '气泡开', 'Bubbles On')}' : ''}',
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelSmall?.copyWith(
                    color: scheme.onSecondaryContainer.withValues(alpha: 0.78),
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

/// 1:1 复刻原版 `AppearanceBentoTile`：
/// 左侧详情展开线框预览（侧栏停靠/悬浮居中/圆顶展开）+ 右侧异形叠层与语言标签。
class PtiloAppearanceBentoTile extends StatelessWidget {
  const PtiloAppearanceBentoTile({
    super.key,
    required this.settingsStore,
    required this.selected,
    required this.onTap,
  });

  final PtiloSettingsStore settingsStore;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final detailMode = settingsStore.stringValue(
      'cards.detailPresentationStyle',
      settingsStore.stringValue(
        'appearance.detailPresentation',
        'floating_center',
      ),
    );
    final translations = ptiloSettingTranslations(context);
    final langTag = switch (translations.$meta.locale) {
      AppLocale.enUs => 'EN',
      AppLocale.zhCn => translations.ptilo.chinese,
    };
    final detailLabel = switch (detailMode) {
      'docked_right' => t.ptilo.dock_right,
      'docked_left' => t.ptilo.dock_left,
      'dome_expand' => t.ptilo.dome_expand,
      _ => t.ptilo.floating_center,
    };

    return BentoTileSurface(
      selected: selected,
      onTap: onTap,
      cornerRadius: 28,
      containerColor: scheme.surfaceContainerHigh,
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            SizedBox(
              height: 58,
              child: Row(
                children: [
                  Expanded(
                    child: Container(
                      height: double.infinity,
                      decoration: BoxDecoration(
                        color: scheme.surfaceContainerLow,
                        borderRadius: BorderRadius.circular(16),
                      ),
                      padding: const EdgeInsets.all(6),
                      child: switch (detailMode) {
                        'docked_right' || 'docked_left' => Row(
                          children: [
                            Expanded(
                              flex: 10,
                              child: Container(
                                decoration: BoxDecoration(
                                  color: scheme.surfaceContainerHighest,
                                  borderRadius: BorderRadius.circular(8),
                                ),
                              ),
                            ),
                            const SizedBox(width: 5),
                            Expanded(
                              flex: 8,
                              child: Container(
                                decoration: BoxDecoration(
                                  color: scheme.primary,
                                  borderRadius: BorderRadius.circular(8),
                                ),
                              ),
                            ),
                          ],
                        ),
                        'dome_expand' => Align(
                          alignment: Alignment.bottomCenter,
                          child: FractionallySizedBox(
                            heightFactor: 0.72,
                            widthFactor: 1,
                            child: Container(
                              decoration: BoxDecoration(
                                color: scheme.primary,
                                borderRadius: const BorderRadius.vertical(
                                  top: Radius.circular(12),
                                  bottom: Radius.circular(5),
                                ),
                              ),
                            ),
                          ),
                        ),
                        _ => Padding(
                          padding: const EdgeInsets.all(4),
                          child: Container(
                            decoration: BoxDecoration(
                              color: scheme.primary,
                              borderRadius: BorderRadius.circular(10),
                            ),
                          ),
                        ),
                      },
                    ),
                  ),
                  const SizedBox(width: 8),
                  Column(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      M3EShapeContainer(
                        kind: M3EShapeKind.sunny,
                        width: 21,
                        height: 21,
                        color: scheme.primaryContainer,
                      ),
                      M3EShapeContainer(
                        kind: M3EShapeKind.clover4Leaf,
                        width: 19,
                        height: 19,
                        color: scheme.tertiaryContainer,
                      ),
                      Text(
                        langTag,
                        style: TextStyle(
                          fontSize: 9,
                          height: 1.1,
                          fontWeight: FontWeight.w800,
                          color: scheme.primary,
                        ),
                      ),
                    ],
                  ),
                ],
              ),
            ),
            Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  t.ptilo.appearance_details,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.titleMedium
                      ?.copyWith(fontWeight: FontWeight.w800),
                ),
                Text(
                  t.ptilo.detaillabel_shape_motion(ph1: detailLabel),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelSmall
                      ?.copyWith(color: scheme.onSurfaceVariant),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

/// 1:1 复刻原版 `QuickReviewBannerBentoTile`：
/// `36dp` 大胶囊横幅 + `secondaryContainer` 底 + 右侧双层倾角堆叠卡片（含曲奇勾选徽章）。
class PtiloQuickReviewBannerBentoTile extends StatelessWidget {
  const PtiloQuickReviewBannerBentoTile({
    super.key,
    required this.autoAdvance,
    required this.selected,
    required this.onTap,
  });

  final bool autoAdvance;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final autoText = autoAdvance
        ? t.ptilo.auto_next_batch_after_completion
        : t.ptilo.manual_batch_switch;

    return BentoTileSurface(
      selected: selected,
      onTap: onTap,
      cornerRadius: 36,
      pressedCornerRadius: 20,
      containerColor: scheme.secondaryContainer,
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 12),
        child: Row(
          children: [
            Expanded(
              child: Column(
                mainAxisAlignment: MainAxisAlignment.center,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    t.ptilo.quick_review,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.titleMedium?.copyWith(
                      fontWeight: FontWeight.w800,
                      color: scheme.onSecondaryContainer,
                    ),
                  ),
                  const SizedBox(height: 3),
                  Text(
                    t.ptilo.autotext_following_feed_unread_backlog_cleanup(
                      ph1: autoText,
                    ),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: Theme.of(context).textTheme.labelSmall?.copyWith(
                      color: scheme.onSecondaryContainer.withValues(
                        alpha: 0.78,
                      ),
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(width: 12),
            SizedBox(
              width: 66,
              height: 54,
              child: Stack(
                alignment: Alignment.center,
                children: [
                  Transform.translate(
                    offset: const Offset(-10, 2),
                    child: Transform.rotate(
                      angle: -10 * math.pi / 180,
                      child: Container(
                        width: 38,
                        height: 46,
                        decoration: BoxDecoration(
                          color: scheme.tertiaryContainer,
                          borderRadius: BorderRadius.circular(12),
                        ),
                      ),
                    ),
                  ),
                  Transform.translate(
                    offset: const Offset(8, 0),
                    child: Transform.rotate(
                      angle: 7 * math.pi / 180,
                      child: Container(
                        width: 40,
                        height: 48,
                        decoration: BoxDecoration(
                          color: scheme.primary,
                          borderRadius: BorderRadius.circular(13),
                          border: Border.all(
                            color: scheme.secondaryContainer,
                            width: 2,
                          ),
                        ),
                        alignment: Alignment.center,
                        child: M3EShapeContainer(
                          kind: M3EShapeKind.cookie9Sided,
                          width: 24,
                          height: 24,
                          color: scheme.primaryContainer,
                          child: Center(
                            child: Icon(
                              Icons.check_rounded,
                              size: 14,
                              color: scheme.onPrimaryContainer,
                            ),
                          ),
                        ),
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
