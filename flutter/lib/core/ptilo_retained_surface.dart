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
    // Propagate fresh widget trees while visible AND once on the visible->hidden
    // transition so offstage surfaces release shared GlobalKey subtrees (e.g.
    // detail background) before freezing; repeated hidden->hidden updates stay
    // short-circuited to avoid O(bubbles * details) rebuild & layout cascades.
    if (widget.visible || oldWidget.visible) {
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
