import 'dart:math' as math;
import 'package:flutter/material.dart';
import 'package:flutter/physics.dart';

/// 严格对齐 Ptilo CMP 版的无过冲临界阻尼弹簧（DampingRatioNoBouncy = 1.0）。
class PtiloExpressiveMotion {
  PtiloExpressiveMotion._();

  static SpringDescription criticallyDamped({double stiffness = 420.0}) {
    final damping = 2.0 * math.sqrt(stiffness);
    return SpringDescription(mass: 1.0, stiffness: stiffness, damping: damping);
  }

  static const Duration standardDuration = Duration(milliseconds: 240);
  static const Curve standardCurve = Curves.easeOutCubic;
}

/// 纯按压缩放反馈（无 hover 弹跳，符合 Ptilo MD3E 交互基线）。
class ExpressiveTap extends StatefulWidget {
  const ExpressiveTap({
    super.key,
    required this.child,
    this.onTap,
    this.onLongPress,
    this.pressedScale = 0.96,
    this.borderRadius = const BorderRadius.all(Radius.circular(24)),
  });

  final Widget child;
  final VoidCallback? onTap;
  final VoidCallback? onLongPress;
  final double pressedScale;
  final BorderRadius borderRadius;

  @override
  State<ExpressiveTap> createState() => _ExpressiveTapState();
}

class _ExpressiveTapState extends State<ExpressiveTap>
    with SingleTickerProviderStateMixin {
  late final AnimationController _controller = AnimationController.unbounded(
    vsync: this,
    value: 1.0,
  );

  void _animateTo(double target) {
    final sim = SpringSimulation(
      PtiloExpressiveMotion.criticallyDamped(),
      _controller.value,
      target,
      0.0,
    );
    _controller.animateWith(sim);
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onTapDown: (_) => _animateTo(widget.pressedScale),
      onTapUp: (_) => _animateTo(1.0),
      onTapCancel: () => _animateTo(1.0),
      onTap: widget.onTap,
      onLongPress: widget.onLongPress,
      child: AnimatedBuilder(
        animation: _controller,
        builder: (context, child) => Transform.scale(
          scale: _controller.value.clamp(0.90, 1.0),
          child: child,
        ),
        child: ClipRRect(
          borderRadius: widget.borderRadius,
          child: widget.child,
        ),
      ),
    );
  }
}

/// 借鉴 BunPod 的 Material 3 Expressive 波浪加载指示条（零三方依赖）。
class WavyProgressIndicator extends StatefulWidget {
  const WavyProgressIndicator({
    super.key,
    this.height = 10,
    this.amplitude = 3.0,
    this.wavelength = 28.0,
  });

  final double height;
  final double amplitude;
  final double wavelength;

  @override
  State<WavyProgressIndicator> createState() => _WavyProgressIndicatorState();
}

class _WavyProgressIndicatorState extends State<WavyProgressIndicator>
    with SingleTickerProviderStateMixin {
  late final AnimationController _phase = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 1100),
  )..repeat();

  @override
  void dispose() {
    _phase.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return SizedBox(
      height: widget.height,
      width: double.infinity,
      child: AnimatedBuilder(
        animation: _phase,
        builder: (context, _) => CustomPaint(
          painter: _WavyPainter(
            phase: _phase.value * 2 * math.pi,
            color: scheme.primary,
            trackColor: scheme.surfaceContainerHighest,
            amplitude: widget.amplitude,
            wavelength: widget.wavelength,
          ),
        ),
      ),
    );
  }
}

class _WavyPainter extends CustomPainter {
  _WavyPainter({
    required this.phase,
    required this.color,
    required this.trackColor,
    required this.amplitude,
    required this.wavelength,
  });

  final double phase;
  final Color color;
  final Color trackColor;
  final double amplitude;
  final double wavelength;

  @override
  void paint(Canvas canvas, Size size) {
    final midY = size.height / 2;
    final trackPaint = Paint()
      ..color = trackColor
      ..strokeWidth = 3
      ..strokeCap = StrokeCap.round
      ..style = PaintingStyle.stroke;
    canvas.drawLine(Offset(0, midY), Offset(size.width, midY), trackPaint);

    final wavePaint = Paint()
      ..color = color
      ..strokeWidth = 3.2
      ..strokeCap = StrokeCap.round
      ..style = PaintingStyle.stroke;

    final path = Path();
    for (double x = 0; x <= size.width; x += 2) {
      final y = midY + math.sin((x / wavelength) * 2 * math.pi - phase) * amplitude;
      if (x == 0) {
        path.moveTo(x, y);
      } else {
        path.lineTo(x, y);
      }
    }
    canvas.drawPath(path, wavePaint);
  }

  @override
  bool shouldRepaint(_WavyPainter oldDelegate) =>
      oldDelegate.phase != phase || oldDelegate.color != color;
}
