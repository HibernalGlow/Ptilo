import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// M3E Expressive 关注切换胶囊按钮：
/// - 修复历史 `+ + 关注` 重复加号问题（自动清洗前缀 `+` 并由图标统一承载）；
/// - 点击时具备按压微缩回弹（`AnimatedScale`）、超椭圆形变（圆角方 11dp ↔ 全圆胶囊）、
///   色阶过渡（`primaryContainer` ↔ `tertiaryContainer`）、宽度弹性过渡（`AnimatedSize`）
///   与图标/文案平滑入场切换（`AnimatedSwitcher`）；
/// - 支持 `MediaQuery.disableAnimationsOf` 降级为无动效。
class PtiloExpressiveFollowButton extends StatefulWidget {
  const PtiloExpressiveFollowButton({
    super.key,
    required this.isFollowed,
    required this.followLabel,
    required this.followingLabel,
    required this.onPressed,
    this.busy = false,
    this.height = 32.0,
  });

  final bool isFollowed;
  final String followLabel;
  final String followingLabel;
  final VoidCallback? onPressed;
  final bool busy;
  final double height;

  /// 清理本地化文案中自带的前置 `+`（例如 `"+ 关注"` -> `"关注"`），避免出现 `++关注`。
  static String sanitizeFollowLabel(String raw) =>
      raw.trim().replaceFirst(RegExp(r'^\++\s*'), '');

  @override
  State<PtiloExpressiveFollowButton> createState() =>
      _PtiloExpressiveFollowButtonState();
}

class _PtiloExpressiveFollowButtonState
    extends State<PtiloExpressiveFollowButton>
    with SingleTickerProviderStateMixin {
  bool _pressed = false;
  bool _hovered = false;
  late final AnimationController _pulseController;
  late final Animation<double> _pulseScale;

  @override
  void initState() {
    super.initState();
    _pulseController = AnimationController(
      vsync: this,
      duration: VenireMotion.defaultEffects,
    );
    _pulseScale = TweenSequence<double>([
      TweenSequenceItem(tween: Tween(begin: 1.0, end: 0.92), weight: 22),
      TweenSequenceItem(tween: Tween(begin: 0.92, end: 1.07), weight: 42),
      TweenSequenceItem(tween: Tween(begin: 1.07, end: 1.0), weight: 36),
    ]).animate(
      CurvedAnimation(
        parent: _pulseController,
        curve: VenireMotion.standardSpatialCurve,
      ),
    );
  }

  @override
  void didUpdateWidget(covariant PtiloExpressiveFollowButton oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.isFollowed != widget.isFollowed &&
        !MediaQuery.disableAnimationsOf(context)) {
      _pulseController.forward(from: 0);
    }
  }

  @override
  void dispose() {
    _pulseController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final reduceMotion = MediaQuery.disableAnimationsOf(context);
    final shapeDuration = reduceMotion
        ? Duration.zero
        : VenireMotion.defaultEffects;
    final fastDuration = reduceMotion ? Duration.zero : VenireMotion.fastEffects;

    final followed = widget.isFollowed;
    final baseBg = followed
        ? scheme.tertiaryContainer
        : scheme.primaryContainer;
    final fg = followed
        ? scheme.onTertiaryContainer
        : scheme.onPrimaryContainer;
    final bg = _hovered
        ? Color.alphaBlend(fg.withValues(alpha: 0.08), baseBg)
        : baseBg;
    final radius = _pressed ? (followed ? 16.0 : 9.0) : (followed ? 999.0 : 12.0);
    final cleanFollowText = PtiloExpressiveFollowButton.sanitizeFollowLabel(
      widget.followLabel,
    );
    final labelText = followed ? widget.followingLabel : cleanFollowText;

    return MouseRegion(
      cursor: widget.onPressed != null && !widget.busy
          ? SystemMouseCursors.click
          : SystemMouseCursors.basic,
      onEnter: (_) {
        if (!_hovered) setState(() => _hovered = true);
      },
      onExit: (_) {
        if (_hovered) setState(() => _hovered = false);
      },
      child: ScaleTransition(
        scale: _pulseScale,
        child: AnimatedScale(
          scale: _pressed ? 0.94 : 1.0,
          duration: fastDuration,
          curve: VenireMotion.fastSpatialCurve,
          child: Semantics(
            button: true,
            toggled: followed,
            label: labelText,
            child: AnimatedContainer(
              duration: shapeDuration,
              curve: VenireMotion.fastSpatialCurve,
              constraints: BoxConstraints(minHeight: widget.height),
              decoration: ShapeDecoration(
                color: bg,
                shape: RoundedSuperellipseBorder(
                  borderRadius: BorderRadius.circular(radius),
                ),
              ),
              clipBehavior: Clip.antiAlias,
              child: Material(
                type: MaterialType.transparency,
                child: InkWell(
                  onTap: widget.busy ? null : widget.onPressed,
                  onHighlightChanged: (v) {
                    if (_pressed != v) setState(() => _pressed = v);
                  },
                  splashColor: fg.withValues(alpha: 0.14),
                  highlightColor: fg.withValues(alpha: 0.06),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 11,
                      vertical: 5,
                    ),
                    child: AnimatedSize(
                      duration: shapeDuration,
                      curve: VenireMotion.fastSpatialCurve,
                      alignment: Alignment.centerLeft,
                      child: AnimatedSwitcher(
                        duration: fastDuration,
                        switchInCurve: VenireMotion.fastSpatialCurve,
                        switchOutCurve: VenireMotion.standardSpatialCurve,
                        transitionBuilder: (child, animation) => FadeTransition(
                          opacity: animation,
                          child: ScaleTransition(
                            scale: Tween<double>(
                              begin: 0.88,
                              end: 1.0,
                            ).animate(animation),
                            child: child,
                          ),
                        ),
                        child: widget.busy
                            ? SizedBox(
                                key: const ValueKey('follow_busy'),
                                width: 15,
                                height: 15,
                                child: CircularProgressIndicator(
                                  strokeWidth: 2,
                                  color: fg,
                                ),
                              )
                            : Row(
                                key: ValueKey(
                                  followed ? 'follow_on' : 'follow_off',
                                ),
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  if (!followed) ...[
                                    Icon(
                                      Icons.add_rounded,
                                      size: 15,
                                      color: fg,
                                    ),
                                    const SizedBox(width: 3),
                                  ],
                                  Text(
                                    labelText,
                                    maxLines: 1,
                                    softWrap: false,
                                    style: tt.labelMedium?.copyWith(
                                      color: fg,
                                      fontWeight: FontWeight.w700,
                                    ),
                                  ),
                                  if (followed) ...[
                                    const SizedBox(width: 4),
                                    GlyphIcon(
                                      AppGlyphs.check,
                                      size: 14,
                                      color: fg,
                                    ),
                                  ],
                                ],
                              ),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
