import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feature_dialogs.dart';
import 'package:ptilo_flutter/features/dialogs/iqdb/ptilo_iqdb.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

class _Site implements PtiloCoreTransport {
  int requests = 0;
  String? page;
  bool failFirst = false;
  @override
  bool get isConnected => true;
  @override
  String get transportName => 'test';
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}
  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    if (method != 'search.iqdb') {
      return const PtiloBridgeResponse(id: 'other', ok: false);
    }
    page = params['imageUrl'] as String;
    requests++;
    if (failFirst && requests == 1) {
      return const PtiloBridgeResponse(id: '1', ok: false);
    }
    return PtiloBridgeResponse(
      id: '2',
      ok: true,
      result: {
        'data': [
          for (final site in ['danbooru', 'gelbooru'])
            {
              'providerId': site,
              'originalId': '41',
              'originalUrl': site == 'gelbooru'
                  ? 'https://gelbooru.com/index.php?page=post&s=view&id=41'
                  : 'https://danbooru.donmai.us/posts/41',
              'thumbnailUrl': 'https://iqdb.org/$site/41.jpg',
              'similarity': site == 'gelbooru' ? 93.5 : 98.0,
              'width': 800,
              'height': 600,
              'tags': ['sky'],
              'rating': 'g',
            },
        ],
      },
    );
  }
}

void main() {
  for (final width in [360.0, 1100.0]) {
    testWidgets('IQDB compares and opens the chosen source at $width', (
      tester,
    ) async {
      await tester.binding.setSurfaceSize(Size(width, 800));
      addTearDown(() => tester.binding.setSurfaceSize(null));
      final transport = _Site()..failFirst = width == 360;
      final controller = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(controller.dispose);
      PtiloArtworkItem? opened;
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: Builder(
              builder: (context) => TextButton(
                onPressed: () => showPtiloReverseSearchDialog(
                  context,
                  artworkTitle: 'Test',
                  imageUrl: 'https://example.org/p2.jpg',
                  controller: controller,
                  onOpenArtwork: (art) => opened = art,
                ),
                child: const Text('Go'),
              ),
            ),
          ),
        ),
      );
      await tester.tap(find.text('Go'));
      await tester.pumpAndSettle();
      expect(transport.requests, 0);
      final search = find.byKey(const ValueKey('ptilo_iqdb_search'));
      await tester.ensureVisible(search);
      await tester.pumpAndSettle();
      await tester.tap(search);
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      if (transport.failFirst) {
        await tester.tap(find.byIcon(Icons.refresh));
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 400));
      }
      expect(transport.page, 'https://example.org/p2.jpg');
      expect(find.text('98.0%'), findsOneWidget);
      expect(find.text('93.5%'), findsOneWidget);
      await tester.tap(find.byKey(const ValueKey('iqdb-gelbooru-41')));
      await tester.pump();
      expect(
        find.byKey(const ValueKey('https://iqdb.org/gelbooru/41.jpg')),
        findsNWidgets(2),
      );
      expect(opened, isNull);
      await tester.tap(find.byKey(const ValueKey('ptilo_iqdb_open')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      expect(opened?.sourceId, 'gelbooru');
      expect(opened?.id, '41');
      expect(opened?.detailCacheKey, 'gelbooru:41');
      expect(opened?.externalWork?.originUrl, contains('gelbooru.com'));
      expect(find.byType(PtiloIqdbDialog), findsNothing);
      expect(
        find.byKey(const ValueKey('ptilo_reverse_search_dialog')),
        findsNothing,
      );
    });
  }
  final library = Platform.environment['PTILO_RUST_LIB'];
  final db = Platform.environment['PTILO_RUST_DB_PATH'];
  test(
    'IQDB real FRB and public service with a synthetic PNG',
    () async {
      final dir = await Directory.systemTemp.createTemp('iqdb-');
      addTearDown(() => dir.delete(recursive: true));
      const url = 'https://example.invalid/iqdb.png';
      var hash = 0xcbf29ce484222325;
      for (final b in utf8.encode(url)) {
        hash = (hash ^ b) * 0x100000001b3;
      }
      final key = BigInt.from(hash)
          .toUnsigned(64)
          .toRadixString(16)
          .padLeft(16, '0');
      await File('${dir.path}/$key.png').writeAsBytes(
        base64Decode(
          'iVBORw0KGgoAAAANSUhEUgAAAGAAAABgBAAAAAACA8XlAAAAWElEQVRYw+3TMQoAIRBDUU8r7IUEb7uFqQLBOvinShhembHPrXnuWgcA0AMUP72uFQAoAop5AFYBgCKgmAdgFQAoAop5AFYBgCKgmAdgFQAoAop5AFafBD8Vw/rZtqHlhgAAAABJRU5ErkJggg==',
        ),
      );
      final transport = PtiloRustFrbTransport(
        libraryPath: library,
        prepareImageCache: () async => dir.path,
      );
      await transport.connect();
      addTearDown(transport.disconnect);
      final controller = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(controller.dispose);
      final hits = await queryIqdb(controller, url);
      for (final hit in hits) {
        expect(hit.work.originUrl, startsWith('https://'));
        expect(hit.work.id, isNotEmpty);
      }
    },
    skip:
        library == null ||
        db == null ||
        !db.endsWith('/iqdb-test.db') ||
        Platform.environment['PTILO_TEST_IQDB'] != '1',
    timeout: const Timeout(Duration(seconds: 80)),
  );
}
