import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';

/// 快速回顾 Bento 视觉磁贴：
/// `secondaryContainer` 底 + 倾角双卡堆叠与曲奇勾选徽章，与卡片栈回顾组成非对称回顾行。
class PtiloQuickReviewBentoTile extends StatelessWidget {
  const PtiloQuickReviewBentoTile({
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
      cornerRadius: 28,
      pressedCornerRadius: 18,
      containerColor: scheme.secondaryContainer,
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                SizedBox(
                  width: 62,
                  height: 46,
                  child: Stack(
                    alignment: Alignment.center,
                    children: [
                      Transform.translate(
                        offset: const Offset(-9, 2),
                        child: Transform.rotate(
                          angle: -10 * math.pi / 180,
                          child: Container(
                            width: 32,
                            height: 40,
                            decoration: BoxDecoration(
                              color: scheme.tertiaryContainer,
                              borderRadius: BorderRadius.circular(10),
                            ),
                          ),
                        ),
                      ),
                      Transform.translate(
                        offset: const Offset(7, 0),
                        child: Transform.rotate(
                          angle: 7 * math.pi / 180,
                          child: Container(
                            width: 34,
                            height: 42,
                            decoration: BoxDecoration(
                              color: scheme.primary,
                              borderRadius: BorderRadius.circular(11),
                              border: Border.all(
                                color: scheme.secondaryContainer,
                                width: 2,
                              ),
                            ),
                            alignment: Alignment.center,
                            child: M3EShapeContainer(
                              kind: M3EShapeKind.cookie9Sided,
                              width: 20,
                              height: 20,
                              color: scheme.primaryContainer,
                              child: Center(
                                child: Icon(
                                  Icons.check_rounded,
                                  size: 12,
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
                const Spacer(),
                Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 8,
                    vertical: 3,
                  ),
                  decoration: BoxDecoration(
                    color: scheme.onSecondaryContainer.withValues(alpha: 0.12),
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: Text(
                    autoAdvance
                        ? ptiloL10n(context, '自动下一批', 'Auto Batch')
                        : ptiloL10n(context, '手动切批', 'Manual'),
                    maxLines: 1,
                    style: Theme.of(context).textTheme.labelSmall?.copyWith(
                      color: scheme.onSecondaryContainer,
                      fontWeight: FontWeight.w700,
                      fontSize: 10,
                    ),
                  ),
                ),
              ],
            ),
            Column(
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
                Text(
                  autoText,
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

/// 卡片栈回顾 Bento 视觉磁贴：
/// 三层空间层叠卡片预览 + 启用状态胶囊，取代单调长横条。
class PtiloStackReviewBentoTile extends StatelessWidget {
  const PtiloStackReviewBentoTile({
    super.key,
    required this.stackEnabled,
    required this.selected,
    required this.onTap,
  });

  final bool stackEnabled;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return BentoTileSurface(
      selected: selected,
      onTap: onTap,
      cornerRadius: 28,
      pressedCornerRadius: 18,
      containerColor: scheme.tertiaryContainer.withValues(alpha: 0.72),
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                // 3 层空间堆叠迷你预览
                SizedBox(
                  width: 56,
                  height: 46,
                  child: Stack(
                    alignment: Alignment.topCenter,
                    children: [
                      Positioned(
                        top: 0,
                        child: Container(
                          width: 34,
                          height: 18,
                          decoration: BoxDecoration(
                            color: scheme.onTertiaryContainer.withValues(
                              alpha: 0.18,
                            ),
                            borderRadius: BorderRadius.circular(7),
                          ),
                        ),
                      ),
                      Positioned(
                        top: 7,
                        child: Container(
                          width: 44,
                          height: 22,
                          decoration: BoxDecoration(
                            color: scheme.tertiary.withValues(alpha: 0.45),
                            borderRadius: BorderRadius.circular(8),
                          ),
                        ),
                      ),
                      Positioned(
                        top: 15,
                        child: Container(
                          width: 54,
                          height: 28,
                          decoration: BoxDecoration(
                            color: scheme.tertiary,
                            borderRadius: BorderRadius.circular(10),
                          ),
                          padding: const EdgeInsets.symmetric(
                            horizontal: 7,
                            vertical: 5,
                          ),
                          child: Align(
                            alignment: Alignment.bottomLeft,
                            child: Container(
                              width: 20,
                              height: 4,
                              decoration: BoxDecoration(
                                color: scheme.onTertiary.withValues(
                                  alpha: 0.82,
                                ),
                                borderRadius: BorderRadius.circular(999),
                              ),
                            ),
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
                const Spacer(),
                Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 8,
                    vertical: 3,
                  ),
                  decoration: BoxDecoration(
                    color: stackEnabled
                        ? scheme.tertiary
                        : scheme.onTertiaryContainer.withValues(alpha: 0.14),
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: Text(
                    stackEnabled ? t.ptilo.enabled : t.ptilo.not_enabled,
                    maxLines: 1,
                    style: Theme.of(context).textTheme.labelSmall?.copyWith(
                      color: stackEnabled
                          ? scheme.onTertiary
                          : scheme.onTertiaryContainer,
                      fontWeight: FontWeight.w700,
                      fontSize: 10,
                    ),
                  ),
                ),
              ],
            ),
            Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  t.ptilo.card_stack_review,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(
                    fontWeight: FontWeight.w800,
                    color: scheme.onTertiaryContainer,
                  ),
                ),
                Text(
                  ptiloL10n(context, '空间堆叠与弹簧阻尼', 'Spatial stack & springs'),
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

/// 通知与脉搏中枢 Bento 视觉磁贴：
/// 迷你悬浮微胶囊通知条 + 轮播节奏指示点，取代单调长横条。
class PtiloPulseHubBentoTile extends StatelessWidget {
  const PtiloPulseHubBentoTile({
    super.key,
    required this.pulseEnabled,
    required this.pulseAuto,
    required this.pulseInterval,
    required this.selected,
    required this.onTap,
  });

  final bool pulseEnabled;
  final bool pulseAuto;
  final int pulseInterval;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final badge = !pulseEnabled
        ? t.ptilo.closed
        : (pulseAuto
              ? t.ptilo.carousel_pulseinterval_s(ph1: pulseInterval)
              : t.ptilo.enabled_2);

    return BentoTileSurface(
      selected: selected,
      onTap: onTap,
      cornerRadius: 28,
      pressedCornerRadius: 18,
      containerColor: scheme.surfaceContainerHigh,
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            // 迷你顶栏悬浮通知胶囊预览
            Container(
              height: 44,
              width: double.infinity,
              padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 6),
              decoration: BoxDecoration(
                color: scheme.surfaceContainerLow,
                borderRadius: BorderRadius.circular(16),
              ),
              child: Row(
                children: [
                  M3EShapeContainer(
                    kind: M3EShapeKind.sunny,
                    width: 24,
                    height: 24,
                    color: pulseEnabled
                        ? scheme.primaryContainer
                        : scheme.surfaceContainerHighest,
                    child: Center(
                      child: Icon(
                        Icons.notifications_active_rounded,
                        size: 13,
                        color: pulseEnabled
                            ? scheme.onPrimaryContainer
                            : scheme.onSurfaceVariant,
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Column(
                      mainAxisAlignment: MainAxisAlignment.center,
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Container(
                          height: 6,
                          width: double.infinity,
                          decoration: BoxDecoration(
                            color: pulseEnabled
                                ? scheme.primary.withValues(alpha: 0.65)
                                : scheme.outlineVariant,
                            borderRadius: BorderRadius.circular(999),
                          ),
                        ),
                        const SizedBox(height: 5),
                        Row(
                          children: [
                            Container(
                              height: 4,
                              width: 28,
                              decoration: BoxDecoration(
                                color: scheme.surfaceContainerHighest,
                                borderRadius: BorderRadius.circular(999),
                              ),
                            ),
                            const Spacer(),
                            for (var i = 0; i < 3; i++)
                              Padding(
                                padding: EdgeInsets.only(left: i > 0 ? 3 : 0),
                                child: Container(
                                  width: i == 0 ? 10 : 4,
                                  height: 4,
                                  decoration: BoxDecoration(
                                    color: i == 0 && pulseEnabled
                                        ? scheme.primary
                                        : scheme.outlineVariant,
                                    borderRadius: BorderRadius.circular(999),
                                  ),
                                ),
                              ),
                          ],
                        ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
            Row(
              crossAxisAlignment: CrossAxisAlignment.end,
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        t.ptilo.notifications_pulse_hub,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: Theme.of(context).textTheme.titleMedium
                            ?.copyWith(fontWeight: FontWeight.w800),
                      ),
                      Text(
                        ptiloL10n(context, '微胶囊与轮播提醒', 'Micro-pills & alerts'),
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: Theme.of(context).textTheme.labelSmall
                            ?.copyWith(color: scheme.onSurfaceVariant),
                      ),
                    ],
                  ),
                ),
                const SizedBox(width: 6),
                Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 7,
                    vertical: 2.5,
                  ),
                  decoration: BoxDecoration(
                    color: pulseEnabled
                        ? scheme.primaryContainer
                        : scheme.surfaceContainerHighest,
                    borderRadius: BorderRadius.circular(999),
                  ),
                  child: Text(
                    badge,
                    maxLines: 1,
                    style: Theme.of(context).textTheme.labelSmall?.copyWith(
                      color: pulseEnabled
                          ? scheme.onPrimaryContainer
                          : scheme.onSurfaceVariant,
                      fontWeight: FontWeight.w700,
                      fontSize: 10,
                    ),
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

/// 手势命令 Bento 视觉磁贴：
/// 迷你轨迹画布（单笔圆弧路径 + 起止锚点）+ 已绑定数量胶囊。
class PtiloGestureCommandsBentoTile extends StatelessWidget {
  const PtiloGestureCommandsBentoTile({
    super.key,
    required this.bindingCount,
    required this.selected,
    required this.onTap,
  });

  final int bindingCount;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return BentoTileSurface(
      selected: selected,
      onTap: onTap,
      cornerRadius: 28,
      pressedCornerRadius: 18,
      containerColor: scheme.surfaceContainerHigh,
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            Container(
              height: 44,
              width: double.infinity,
              decoration: BoxDecoration(
                color: scheme.surfaceContainerLow,
                borderRadius: BorderRadius.circular(16),
              ),
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
              child: Row(
                children: [
                  Expanded(
                    child: CustomPaint(
                      size: const Size(double.infinity, 32),
                      painter: _MiniGestureTrailPainter(
                        strokeColor: scheme.primary,
                        dotColor: scheme.tertiary,
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 8,
                      vertical: 3,
                    ),
                    decoration: BoxDecoration(
                      color: scheme.primaryContainer,
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(
                      t.ptilo.bound_controller_gesturebindings_length(
                        ph1: bindingCount,
                      ),
                      maxLines: 1,
                      style: Theme.of(context).textTheme.labelSmall?.copyWith(
                        color: scheme.onPrimaryContainer,
                        fontWeight: FontWeight.w700,
                        fontSize: 10,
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
                  t.ptilo.gesture_commands,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(
                    fontWeight: FontWeight.w800,
                  ),
                ),
                Text(
                  ptiloL10n(context, '单笔轨迹 · 右键触发与录制', 'Single-stroke trails'),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelSmall?.copyWith(
                    color: scheme.onSurfaceVariant,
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

class _MiniGestureTrailPainter extends CustomPainter {
  const _MiniGestureTrailPainter({
    required this.strokeColor,
    required this.dotColor,
  });

  final Color strokeColor;
  final Color dotColor;

  @override
  void paint(Canvas canvas, Size size) {
    final w = size.width;
    final h = size.height;
    final path = Path()
      ..moveTo(w * 0.08, h * 0.72)
      ..cubicTo(w * 0.28, h * 0.08, w * 0.56, h * 0.14, w * 0.44, h * 0.68)
      ..cubicTo(w * 0.36, h * 0.96, w * 0.74, h * 0.92, w * 0.92, h * 0.28);

    final glowPaint = Paint()
      ..color = strokeColor.withValues(alpha: 0.22)
      ..style = PaintingStyle.stroke
      ..strokeWidth = 6
      ..strokeCap = StrokeCap.round;
    canvas.drawPath(path, glowPaint);

    final strokePaint = Paint()
      ..color = strokeColor
      ..style = PaintingStyle.stroke
      ..strokeWidth = 2.6
      ..strokeCap = StrokeCap.round;
    canvas.drawPath(path, strokePaint);

    canvas.drawCircle(
      Offset(w * 0.08, h * 0.72),
      3.2,
      Paint()..color = dotColor,
    );
    canvas.drawCircle(
      Offset(w * 0.92, h * 0.28),
      3.6,
      Paint()..color = strokeColor,
    );
  }

  @override
  bool shouldRepaint(covariant _MiniGestureTrailPainter oldDelegate) =>
      oldDelegate.strokeColor != strokeColor ||
      oldDelegate.dotColor != dotColor;
}
