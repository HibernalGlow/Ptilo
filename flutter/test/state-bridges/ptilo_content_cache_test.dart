import 'dart:async';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_content_cache.dart';

void main() {
  test('overlapping batches, partial replies, LRU and invalidation', () async {
    final cache = PtiloContentCache<String, String>(capacity: 2);
    final first = Completer<List<String?>>();
    final a = cache.resolveMany(['a', 'b'], (_) => first.future);
    final b = cache.resolveMany(['b', 'c'], (keys) async {
      expect(keys, ['c']);
      return ['C'];
    });
    first.complete(['A', null]);
    expect(await a, ['A', null]);
    expect(await b, [null, 'C']);
    expect(cache.peek('a'), 'A');
    expect(await cache.resolve('b', () async => 'B'), 'B');
    expect(cache.peek('c'), isNull);
    final pending = cache.resolve('d', () async => 'D');
    cache.clear();
    await pending;
    expect(cache.peek('d'), isNull);
    await expectLater(
      cache.resolve('d', () async => throw StateError('retry')),
      throwsStateError,
    );
    expect(await cache.resolve('d', () async => 'new'), 'new');
  });

  test('external images coalesce, reuse disk, isolate headers and reload missing files', () async {
    final dir = await Directory.systemTemp.createTemp('ptilo-cache-test');
    final cache = PtiloImageCacheCoordinator.instance;
    cache.resetForTest(directory: () => dir);
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    addTearDown(() async {
      cache.resetForTest();
      await server.close(force: true);
      await dir.delete(recursive: true);
    });
    var count = 0;
    server.listen((req) {
      count++;
      req.response.write(req.headers.value('x-source'));
      unawaited(req.response.close());
    });
    final url = 'http://127.0.0.1:${server.port}/test.png';
    Future<String?> fetch(String source) =>
        cache.resolveWithHeaders(url, {'X-Source': source});
    final paths = await Future.wait([fetch('one'), fetch('one')]);
    expect(paths.first, isNotNull);
    expect(paths.last, paths.first);
    expect(count, 1);
    cache.clearPaths();
    expect(
      await cache.resolveWithHeaders(url, {'x-source': 'one'}),
      paths.first,
    );
    expect(count, 1);
    final other = await fetch('two');
    expect(other, isNot(paths.first));
    expect(await File(other!).readAsString(), 'two');
    expect(await File(paths.first!).readAsString(), 'one');
    expect(count, 2);
    await File(paths.first!).delete();
    expect(await fetch('one'), paths.first);
    expect(count, 3);
  });
}
