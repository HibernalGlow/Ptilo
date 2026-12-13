import 'dart:async';

import 'ptilo_lru_cache.dart';

/// View resources outlive individual widgets. Only successful, completed
/// values count towards the LRU. Eviction also detaches pending writers.
final class PtiloContentCache<K extends Object, V extends Object> {
  PtiloContentCache({required int capacity})
    : _values = PtiloLruMap(maxEntries: capacity);

  final PtiloLruMap<K, V> _values;
  final _pending = <K, Completer<V?>>{};

  V? peek(K key) => _values[key];

  void evict(K key) {
    _values.remove(key);
    _pending.remove(key);
  }

  void clear() {
    _values.clear();
    _pending.clear();
  }

  Future<V?> resolve(K key, Future<V?> Function() load) =>
      resolveMany([key], (_) async => [await load()]).then((v) => v.single);

  /// Reserve each miss before dispatch so overlapping batches only fetch
  /// new keys. Install error listeners before starting even synchronous loads.
  Future<List<V?>> resolveMany(
    List<K> keys,
    Future<List<V?>> Function(List<K>) load,
  ) {
    final owned = <K, Completer<V?>>{};
    final results = Future.wait<V?>(
      keys.map((key) {
        final hit = peek(key);
        if (hit != null) return Future.value(hit);
        return _pending
            .putIfAbsent(key, () => owned[key] = Completer<V?>())
            .future;
      }),
    );
    if (owned.isNotEmpty) unawaited(_fill(owned, load));
    return results;
  }

  Future<void> _fill(
    Map<K, Completer<V?>> owned,
    Future<List<V?>> Function(List<K>) load,
  ) async {
    try {
      final values = await load(owned.keys.toList(growable: false));
      if (values.length != owned.length)
        throw StateError('Invalid cache batch length');
      var i = 0;
      owned.forEach((key, waiter) {
        final value = values[i++];
        if (identical(_pending[key], waiter)) {
          _pending.remove(key);
          if (value != null) _values[key] = value;
        }
        waiter.complete(value);
      });
    } catch (error, stack) {
      owned.forEach((key, waiter) {
        if (identical(_pending[key], waiter)) _pending.remove(key);
        waiter.completeError(error, stack);
      });
    }
  }
}
