import 'dart:collection';

/// 有界 LRU Map，透明兼容标准 [Map] 接口，用于限制详情/画师/评论等内存缓存的无限增长。
final class PtiloLruMap<K, V> extends MapBase<K, V> {
  PtiloLruMap({required this.maxEntries}) : assert(maxEntries > 0);

  final int maxEntries;
  final LinkedHashMap<K, V> _entries = LinkedHashMap<K, V>();

  @override
  V? operator [](Object? key) {
    final value = _entries[key];
    if (key is K && (value != null || _entries.containsKey(key))) {
      _entries.remove(key);
      _entries[key] = value as V;
    }
    return value;
  }

  @override
  void operator []=(K key, V value) {
    _entries.remove(key);
    _entries[key] = value;
    _evictOverflow();
  }

  @override
  void clear() => _entries.clear();

  @override
  Iterable<K> get keys => _entries.keys;

  // MapBase implements bulk operations by iterating keys and calling operator
  // []. Here each lookup changes the key order, invalidating that iterator.
  @override
  Iterable<MapEntry<K, V>> get entries => _entries.entries;

  @override
  Iterable<V> get values => _entries.values;

  @override
  void forEach(void Function(K, V) action) => _entries.forEach(action);

  @override
  bool containsValue(Object? value) => _entries.containsValue(value);

  @override
  Map<K2, V2> map<K2, V2>(MapEntry<K2, V2> Function(K, V) transform) =>
      _entries.map(transform);

  @override
  void updateAll(V Function(K, V) update) => _entries.updateAll(update);

  @override
  void removeWhere(bool Function(K, V) test) => _entries.removeWhere(test);

  @override
  V? remove(Object? key) => _entries.remove(key);

  @override
  bool containsKey(Object? key) => _entries.containsKey(key);

  @override
  int get length => _entries.length;

  /// 在内存紧张或气泡休眠时收缩缓存，跳过 [isProtected] 指定的活跃键。
  int trimTo(int targetSize, {bool Function(K key)? isProtected}) {
    final limit = targetSize < 0 ? 0 : targetSize;
    if (_entries.length <= limit) return 0;
    var removed = 0;
    final candidates = _entries.keys.toList(growable: false);
    for (final key in candidates) {
      if (_entries.length <= limit) break;
      if (isProtected != null && isProtected(key)) continue;
      _entries.remove(key);
      removed++;
    }
    return removed;
  }

  void _evictOverflow() {
    while (_entries.length > maxEntries) {
      _entries.remove(_entries.keys.first);
    }
  }
}
