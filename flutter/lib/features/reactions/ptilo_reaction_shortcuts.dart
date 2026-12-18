import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'ptilo_reaction_store.dart';

extension PtiloReactionShortcuts on PtiloReactionStore {
  /// An extra arc, independent of both user-configured rings. Alternate
  /// catalog updates and per-subject recents so neither crowds out the other.
  List<VenireReactionSlotItem> wheelShortcuts(
    PtiloReactionSubject subject,
    Set<String> activeIds,
  ) {
    const limit = 6;
    final config = wheelConfig;
    final seen = {
      ...config.innerSlotIds,
      if (config.secondRingEnabled) ...config.outerSlotIds,
    };
    final custom = catalog.where((e) => !e.builtin && !e.isDeleted).toList()
      ..sort((a, b) {
        final time = b.updatedAt.compareTo(a.updatedAt);
        return time != 0 ? time : a.emojiId.compareTo(b.emojiId);
      });
    final sources = [custom.iterator, recentEmojisFor(subject).iterator];
    final ids = <String>[];
    while (ids.length < limit) {
      final before = ids.length;
      for (final source in sources) {
        while (source.moveNext()) {
          final id = source.current.emojiId;
          if (seen.add(id)) {
            ids.add(id);
            break;
          }
        }
        if (ids.length == limit) break;
      }
      if (ids.length == before) break;
    }
    return buildWheelSlots(ids, activeIds);
  }
}
