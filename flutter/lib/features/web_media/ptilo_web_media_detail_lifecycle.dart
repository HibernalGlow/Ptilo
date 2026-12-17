import 'package:flutter/widgets.dart';

import '../../core/ptilo_workspace_models.dart';
import 'ptilo_web_media_work_mapper.dart';

/// Releases temporary webpage request context when its detail tab is removed.
/// Existing detail work remains in memory while its tab is merely inactive.
class PtiloWebMediaDetailLifecycle extends StatefulWidget {
  const PtiloWebMediaDetailLifecycle({
    super.key,
    required this.artworks,
    required this.child,
  });

  final List<PtiloArtworkItem> artworks;
  final Widget child;

  @override
  State<PtiloWebMediaDetailLifecycle> createState() =>
      _PtiloWebMediaDetailLifecycleState();
}

class _PtiloWebMediaDetailLifecycleState
    extends State<PtiloWebMediaDetailLifecycle> {
  Set<String> _keysFor(Iterable<PtiloArtworkItem> artworks) => {
    for (final artwork in artworks)
      if (artwork.sourceId == 'webpage')
        PtiloWebMediaWorkRegistry.keyFor(artwork),
  };

  late Set<String> _ownedKeys = _keysFor(widget.artworks);

  @override
  void didUpdateWidget(covariant PtiloWebMediaDetailLifecycle oldWidget) {
    super.didUpdateWidget(oldWidget);
    final nextKeys = _keysFor(widget.artworks);
    for (final key in _ownedKeys.difference(nextKeys)) {
      PtiloWebMediaWorkRegistry.instance.releaseByKey(key);
    }
    _ownedKeys = nextKeys;
  }

  @override
  void dispose() {
    for (final key in _ownedKeys) {
      PtiloWebMediaWorkRegistry.instance.releaseByKey(key);
    }
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => widget.child;
}
