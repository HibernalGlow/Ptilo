import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_lru_cache.dart';

void main() {
  test('bulk reads visit all entries without changing eviction order', () {
    final cache = PtiloLruMap<String, int>(maxEntries: 2)
      ..['first'] = 1
      ..['second'] = 2;

    expect(cache.entries.map((entry) => (entry.key, entry.value)).toList(), [
      ('first', 1),
      ('second', 2),
    ]);
    expect(cache.values.toList(), [1, 2]);
    final visited = <String>[];
    cache.forEach((key, _) => visited.add(key));
    expect(visited, ['first', 'second']);
    expect(cache.containsValue(2), isTrue);
    expect(cache.map((key, value) => MapEntry(value, key)), {
      1: 'first',
      2: 'second',
    });
    expect(cache.keys.toList(), ['first', 'second']);

    cache['third'] = 3;
    expect(cache.keys.toList(), ['second', 'third']);
    expect(cache['second'], 2);
    cache['fourth'] = 4;
    expect(cache.keys.toList(), ['second', 'fourth']);
  });

  test('bulk changes visit all entries and keep their relative order', () {
    final cache = PtiloLruMap<String, int>(maxEntries: 3)
      ..['first'] = 1
      ..['second'] = 2
      ..['third'] = 3;

    cache.updateAll((_, value) => value * 2);
    cache.removeWhere((_, value) => value == 4);
    expect(cache.keys.toList(), ['first', 'third']);
    expect(cache.values.toList(), [2, 6]);
  });

  test('a cached null is preserved and refreshed on direct lookup', () {
    final cache = PtiloLruMap<String, int?>(maxEntries: 2)
      ..['end-of-feed'] = null
      ..['other'] = 1;

    expect(cache['missing'], isNull);
    expect(cache.containsKey('missing'), isFalse);
    expect(cache['end-of-feed'], isNull);
    expect(cache.containsKey('end-of-feed'), isTrue);
    cache['new'] = 2;
    expect(cache.keys.toList(), ['end-of-feed', 'new']);
  });
}
