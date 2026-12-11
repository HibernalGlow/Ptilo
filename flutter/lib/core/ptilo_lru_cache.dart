import 'dart:collection';

/// 有界 LRU Map，透明兼容标准 [Map] 接口，用于限制详情/画师/评论等内存缓存的无限增长。
final class PtiloLruMap<K, V> extends MapBase<K, V> {
  PtiloLruMap({required this.maxEntries}) : assert(maxEntries > 0);

  final int maxEntries;
  final LinkedHashMap<K, V> _entries = LinkedHashMap<K, V>();

  @override
  V? operator [](Object? key) {
    final value = _entries.remove(key);
    if (value != null && key is K) {
      _entries[key] = value;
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
