import 'dart:async';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:venire_request_scheduler/venire_request_scheduler.dart';

void main() {
  test(
    'the selected external image finishes while the list is blocked',
    () async {
      final dir = await Directory.systemTemp.createTemp('ptilo-foreground-');
      addTearDown(() => dir.delete(recursive: true));
      final cache = PtiloImageCacheCoordinator.instance;
      cache.resetForTest(directory: () => dir);
      addTearDown(cache.resetForTest);
      final origin = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
      addTearDown(() => origin.close(force: true));
      final release = Completer<void>();
      final saturated = Completer<void>();
      final paths = <String>[];
      origin.listen((request) async {
        final path = request.uri.path;
        paths.add(path);
        if (paths.length == 8) saturated.complete();
        if (path.startsWith('/grid')) await release.future;
        request.response.write(path);
        await request.response.close();
      });
      Future<String?> get(String path, {bool focused = false}) =>
          cache.resolveWithHeaders(
            'http://127.0.0.1:${origin.port}/$path.jpg',
            const {'Referer': 'https://example.test/'},
            priority: focused
                ? VenireRequestPriority.focused
                : VenireRequestPriority.normal,
          );
      final grid = [for (var i = 0; i < 8; i++) get('grid$i')];
      const timeout = Duration(seconds: 5);
      try {
        await saturated.future.timeout(timeout);
        final older = get('grid8');
        final queued = get('original');
        final focused = get('original', focused: true);
        final result = await focused.timeout(timeout);
        expect(result, isNotNull);
        expect(await File(result!).readAsString(), '/original.jpg');
        expect(await queued, result);
        expect(await get('original', focused: true), result);
        expect(paths.where((p) => p == '/original.jpg'), hasLength(1));
        expect(paths, isNot(contains('/grid8.jpg')));
        grid.add(older);
      } finally {
        release.complete();
        await Future.wait(grid).timeout(timeout);
      }
      expect(paths, contains('/grid8.jpg'));
      expect(VenireRequestScheduler.shared.activeCount, 0);
    },
  );
}
