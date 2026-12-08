import 'package:flutter/widgets.dart';

/// A live page that is temporarily not the active destination. Hidden pages
/// keep their elements/controllers, and cannot receive focus, semantics or taps.
class PtiloRetainedSurface extends StatelessWidget {
  const PtiloRetainedSurface({
    super.key,
    required this.visible,
    required this.child,
  });

  final bool visible;
  final Widget child;

  @override
  Widget build(BuildContext context) => Offstage(
    offstage: !visible,
    child: TickerMode(
      enabled: visible,
      child: ExcludeFocus(excluding: !visible, child: child),
    ),
  );
}
