import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/library/ptilo_bookmark_row.dart';
import 'package:ptilo_flutter/features/library/ptilo_similarity_page.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

const _sample =
    'iVBORw0KGgoAAAANSUhEUgAAAGAAAABgBAAAAAACA8XlAAAAWElEQVRYw+3TMQoAIRBDUU8r7IUEb7uFqQLBOvinShhembHPrXnuWgcA0AMUP72uFQAoAop5AFYBgCKgmAdgFQAoAop5AFYBgCKgmAdgFQAoAop5AFafBD8Vw/rZtqHlhgAAAABJRU5ErkJggg==';

// Never forward network operations to the user's account.
final class _OfflineSite implements PtiloCoreTransport {
  _OfflineSite(this.native, this.file);
  final PtiloRustFrbTransport native;
  final File file;
  final calls = <String>[];

  @override
  String get transportName => 'rust-frb-offline-site';
  @override
  bool get isConnected => native.isConnected;
  @override
  Future<void> connect() => native.connect();
  @override
  Future<void> disconnect() => native.disconnect();

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add(method);
    if (method.startsWith('bookmark_similarity.')) {
      final response = await native.invoke(method, params);
      expect(response.backend, 'rust-frb-2.12.0');
      return response;
    }
    if (method == 'media.fetch_image') {
      return PtiloBridgeResponse(
        id: 'image',
        ok: true,
        result: {'url': params['url'], 'path': file.path},
      );
    }
    if (method == 'bookmark.add' || method == 'bookmark.remove') {
      return PtiloBridgeResponse(id: 'star', ok: true, result: {'ok': true});
    }
    throw UnsupportedError(method);
  }
}

Future<void> _waitFor(WidgetTester tester, Finder target) async {
  for (var i = 0; i < 150; i++) {
    await tester.pump(const Duration(milliseconds: 50));
    if (target.hitTestable().evaluate().isNotEmpty &&
        find.byType(LinearProgressIndicator).evaluate().isEmpty) {
      await tester.pumpAndSettle();
      return;
    }
    await tester.runAsync(
      () => Future<void>.delayed(const Duration(milliseconds: 30)),
    );
  }
  expect(target.hitTestable(), findsOneWidget);
  expect(find.byType(LinearProgressIndicator), findsNothing);
}

void main() {
  final library = Platform.environment['PTILO_RUST_LIB'];
  final path = Platform.environment['PTILO_RUST_DB_PATH'];
  final reopen = Platform.environment['PTILO_SIMILARITY_REOPEN'] == '1';
  testWidgets(
    reopen
        ? 'saved group survives process restart'
        : 'two bookmark actions open a real Czkawka pair and save a group',
    (tester) async {
      final db = File(path!);
      final image = File('${db.parent.path}/sample.png');
      final transport = _OfflineSite(
        PtiloRustFrbTransport(libraryPath: library),
        image,
      );
      late final PtiloWorkspaceController controller;
      final s = siteStringsForLanguage('en');
      addTearDown(transport.disconnect);
      var hits = 0;
      var failures = 0;
      final ready = await tester.runAsync(() async {
        // Start the queue and its first Future in the real async zone.
        controller = PtiloWorkspaceController(
          client: PtiloCoreClient(transport: transport),
        );
        addTearDown(controller.dispose);
        controller.similarity.onMatch = () => hits++;
        controller.similarity.onFailure = () => failures++;
        expect(await db.exists(), reopen);
        await transport.connect();
        final notice = await controller.similarity.request('cached', {
          'source': 'pixiv',
          'work': 'unavailable',
          'paths': ['/common/images/limit_unknown_360.png', '/normal.png'],
        });
        expect(notice['pages'], isEmpty);
        expect(notice['skippedPages'], [0]);
        final skipped = await controller.similarity.request('index', {
          'source': 'pixiv',
          'work': 'unavailable',
          'page': 0,
          'path': '/common/images/limit_unknown_360.png',
        });
        expect(skipped['skipped'], 'placeholder');
        if (!reopen) {
          for (final page in [0, 1]) {
            final indexed = await controller.similarity.request('index', {
              'source': 'pixiv',
              'work': '42',
              'page': page,
              'path': '/42_p$page.png',
              'image': _sample,
            });
            expect(indexed['matches'], 0);
          }
          final siblingList = await controller.similarity.request('list', {});
          expect(siblingList['indexed'], 2);
          expect(siblingList['pending'], 0);
          final checked = await controller.similarity.request('cached', {
            'source': 'pixiv',
            'work': '42',
            'paths': ['/42_p0.png', '/42_p0_master1200.jpg'],
          });
          expect(checked['invalidPages'], [1]);
          expect(checked['pages'], [0]);
          await controller.similarity.request('remove', {
            'source': 'pixiv',
            'work': '42',
          });
        }
        transport.calls.clear();
        if (!reopen) {
          await image.writeAsBytes(base64Decode(_sample));
          for (final id in ['83941001', '83941002']) {
            final work = ptiloBookmarkRowToArtwork({
              'sourceId': 'pixiv',
              'nativeId': id,
              'previewUrl': 'https://example.invalid/$id.png',
              'title': 'Work $id',
            }, const ColorScheme.light());
            await controller.toggleBookmark(work);
            await controller.similarity.idle.timeout(
              const Duration(seconds: 15),
              onTimeout: () => fail('Index stalled after ${transport.calls}'),
            );
          }
          expect(
            transport.calls.where((m) => m == 'bookmark.add'),
            hasLength(2),
          );
          expect(
            transport.calls.where((m) => m == 'bookmark_similarity.index'),
            hasLength(2),
          );
          expect(failures, 0);
          expect(hits, 1);
        } else {
          final work = ptiloBookmarkRowToArtwork({
            'sourceId': 'pixiv',
            'nativeId': '83941001',
            'previewUrl': 'https://new.invalid/83941001.png?signature=changed',
            'title': 'Work 83941001',
          }, const ColorScheme.light());
          controller.similarity.change(work, remove: false);
          await controller.similarity.idle;
          expect(failures, 0);
          expect(hits, 0);
          expect(transport.calls, contains('bookmark_similarity.cached'));
          expect(transport.calls, isNot(contains('media.fetch_image')));
          expect(transport.calls, isNot(contains('bookmark_similarity.index')));
        }
        final data = await controller.similarity.request('list', {});
        expect(data['indexed'], 2);
        expect(data['pending'], reopen ? 0 : 1);
        return true;
      });
      expect(ready, isTrue);
      await tester.pumpWidget(
        MaterialApp(
          home: Builder(
            builder: (context) => Scaffold(
              body: TextButton(
                onPressed: () => showBookmarkSimilarity(context, controller),
                child: Text(s.similarTitle),
              ),
            ),
          ),
        ),
      );
      await tester.tap(find.text(s.similarTitle));
      if (!reopen) {
        await _waitFor(tester, find.text(s.similarGroup));
        expect(find.byType(Image), findsNWidgets(2));
        await tester.tap(find.text(s.similarGroup));
      }
      await _waitFor(tester, find.text(s.similarEmpty));
      await tester.tap(find.text(s.similarLibrary));
      final group = find.text(s.similarMembers(count: 2));
      await _waitFor(tester, group);
      await tester.tap(group);
      await _waitFor(tester, find.text('Work 83941002'));
      final older = find.text('Work 83941001');
      await tester.scrollUntilVisible(
        older,
        150,
        scrollable: find
            .descendant(
              of: find.byType(ListView),
              matching: find.byType(Scrollable),
            )
            .first,
      );
      await tester.pumpAndSettle();
      expect(older.hitTestable(), findsOneWidget);
      expect(transport.calls, isNot(contains('bookmark.remove')));
      expect(
        transport.calls.where((m) => m == 'bookmark_similarity.decide'),
        hasLength(reopen ? 0 : 1),
      );
      expect(await tester.runAsync(() => db.exists()), isTrue);
    },
    skip:
        library == null ||
        path == null ||
        !path.endsWith('/similarity-ui-test.db'),
  );
}
