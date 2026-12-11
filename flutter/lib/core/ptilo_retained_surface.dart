import 'package:flutter/widgets.dart';

/// A live page that is temporarily not the active destination. Hidden pages
/// keep their elements/controllers, cannot receive focus, semantics or taps,
/// and freeze their child reference while offstage so ancestor rebuilds do not
/// cascade into hidden bubbles, tabs, or detail stacks.
class PtiloRetainedSurface extends StatefulWidget {
  const PtiloRetainedSurface({
    super.key,
    required this.visible,
    required this.child,
  });

  final bool visible;
  final Widget child;

  @override
  State<PtiloRetainedSurface> createState() => _PtiloRetainedSurfaceState();
}

class _PtiloRetainedSurfaceState extends State<PtiloRetainedSurface> {
  late Widget _retainedChild = widget.child;

  @override
  void didUpdateWidget(covariant PtiloRetainedSurface oldWidget) {
    super.didUpdateWidget(oldWidget);
    // Only propagate fresh widget trees when visible; while offstage, keeping
    // the identical child instance short-circuits Element reconciliation and
    // avoids O(bubbles * details) rebuild & layout cascades.
    if (widget.visible) {
      _retainedChild = widget.child;
    }
  }

  @override
  Widget build(BuildContext context) => Offstage(
    offstage: !widget.visible,
    child: TickerMode(
      enabled: widget.visible,
      child: ExcludeFocus(
        excluding: !widget.visible,
        child: ExcludeSemantics(
          excluding: !widget.visible,
          child: RepaintBoundary(child: _retainedChild),
        ),
      ),
    ),
  );
}
