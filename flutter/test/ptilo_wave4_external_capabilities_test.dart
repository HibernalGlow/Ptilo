import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_sources_mixin.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

final class _Wave4MockTransport implements PtiloCoreTransport {
  final List<String> invokedMethods = <String>[];
  final Map<String, Map<String, Object?>> lastParamsByMethod = {};
  int _seq = 0;
  bool sessionSaved = false;

  @override
  String get transportName => 'rust-frb-mock-wave4';

  @override
  bool get isConnected => true;

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  PtiloBridgeResponse _ok(Map<String, Object?> data) => PtiloBridgeResponse(
    id: 'w4_${++_seq}',
    ok: true,
    result: {'ok': true, 'data': data},
  );

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    invokedMethods.add(method);
    lastParamsByMethod[method] = Map<String, Object?>.from(params);

    if (method == 'booru.web_links') {
      final pid = params['postId'] ?? '1';
      return _ok({
        'sourceId': params['sourceId'] ?? 'booru.shimmie2',
        'engine': params['engine'] ?? 'shimmie2',
        'baseUrl': 'https://shimmie.example',
        'homeUrl': 'https://shimmie.example',
        'postUrl': 'https://shimmie.example/post/view/$pid',
        'tagUrl': 'https://shimmie.example/post/list/owl/1',
        'artistUrl': 'https://shimmie.example/post/list/owl/1',
      });
    }

    if (method == 'booru_download.plan_bulk') {
      final items = (params['items'] as List?) ?? const [];
      return _ok({
        'rootDir': params['rootDir'] ?? '/tmp/ptilo_bulk',
        'template': params['template'] ?? '{source}/{artist}_{id}.{ext}',
        'conflictPolicy': params['conflictPolicy'] ?? 'skip',
        'summary': {
          'total': items.length,
          'toDownload': items.length,
          'skipped': 0,
          'renamed': 0,
          'overwritten': 0,
        },
        'items': [
          for (final it in items)
            if (it is Map)
              {
                'canonicalKey': '${it['sourceId']}:${it['nativeId']}',
                'sourceId': it['sourceId'],
                'nativeId': it['nativeId'],
                'destFilePath':
                    '/tmp/ptilo_bulk/${it['sourceId']}/${it['nativeId']}.png',
                'action': 'write',
                'exists': false,
              },
        ],
      });
    }

    if (method == 'booru_download.execute_batch') {
      return _ok({
        'total': 1,
        'completed': 1,
        'skipped': 0,
        'failed': 0,
        'concurrency': params['concurrency'] ?? 3,
        'results': const [],
      });
    }

    if (method == 'booru_download.list') {
      return _ok({
        'count': 1,
        'items': [
          {
            'canonicalKey': 'booru.shimmie2:4201',
            'sourceId': 'booru.shimmie2',
            'nativeId': '4201',
            'title': 'Owl Study',
            'destFilePath': '/tmp/ptilo_bulk/booru.shimmie2/4201.png',
            'state': 'QUEUED',
            'downloadedBytes': 0,
            'totalBytes': 1024,
            'progressFraction': 0.0,
          },
        ],
      });
    }

    if (method == 'booru.challenge_plan') {
      return _ok({
        'sourceId': params['sourceId'] ?? 'booru.danbooru',
        'engine': params['engine'] ?? 'danbooru',
        'challengeUrl': 'https://board.example',
        'recommendedUserAgent': 'Mozilla/5.0 Mock-UA',
        'expectedClearanceCookies': ['cf_clearance', '__cf_bm'],
        'hasActiveSession': sessionSaved,
        'sessionExpired': false,
        if (sessionSaved)
          'currentSession': {
            'cookie': 'cf_clearance=demo_token_123',
            'userAgent': 'Custom-WebView-UA/1.0',
            'clearanceCookies': ['cf_clearance'],
          },
      });
    }

    if (method == 'booru.session.save') {
      sessionSaved = true;
      return _ok({
        'sourceId': params['sourceId'],
        'cookie': params['cookie'],
        'userAgent': params['userAgent'] ?? 'Mozilla/5.0 Mock-UA',
        'challengeCleared': true,
        'clearanceCookies': ['cf_clearance'],
      });
    }

    if (method == 'booru.session.clear') {
      sessionSaved = false;
      return _ok({'sourceId': params['sourceId'], 'cleared': true});
    }

    return _ok(const {});
  }
}

const _sampleArtwork = PtiloArtworkItem(
  id: '4201',
  title: 'Owl Study',
  translatedTitle: 'Owl Study',
  artistId: 'hibernal',
  artistName: 'Hibernal',
  translatedArtistName: 'Hibernal',
  width: 1920,
  height: 1080,
  pageCount: 1,
  bookmarkCount: 42,
  tags: ['owl', 'arknights'],
  topColor: Color(0xFF356859),
  bottomColor: Color(0xFF162E27),
  artistStatus: ArtistStatusSnapshot(state: ArtistRelationshipState.neutral),
  previewUrl: 'https://shimmie.example/_thumbs/4201.jpg',
  pageUrls: ['https://shimmie.example/_images/4201.png'],
  sourceId: 'booru.shimmie2',
);

void main() {
  test('Wave 4 resolves all 4 long-tail Boorusama engines', () {
    expect(
      PtiloExternalSourcesMixin.resolveRustEngineForSource('booru.shimmie2'),
      'shimmie2',
    );
    expect(
      PtiloExternalSourcesMixin.resolveRustEngineForSource('e-shuushuu'),
      'eshuushuu',
    );
    expect(
      PtiloExternalSourcesMixin.resolveRustEngineForSource('booru.nozomi'),
      'nozomi',
    );
    expect(
      PtiloExternalSourcesMixin.resolveRustEngineForSource('hybooru'),
      'hybooru',
    );
  });

  test(
    'Wave 4 bridge & mixin wire web_links, bulk download plan, and challenge session sync',
    () async {
      final transport = _Wave4MockTransport();
      final client = PtiloCoreClient(transport: transport);
      final controller = PtiloWorkspaceController(client: client);
      addTearDown(controller.dispose);

      final links = await controller.fetchCanonicalWebLinksForArtwork(
        _sampleArtwork,
        tag: 'owl',
      );
      expect(links?['postUrl'], 'https://shimmie.example/post/view/4201');
      expect(transport.invokedMethods, contains('booru.web_links'));

      final bulkPlan = await controller.planExternalBulkDownload(
        artworks: const [_sampleArtwork],
        rootDir: '/tmp/ptilo_bulk',
        template: '{source}/{id}.{ext}',
        conflictPolicy: 'rename',
      );
      expect((bulkPlan?['summary'] as Map?)?['toDownload'], 1);
      expect(transport.invokedMethods, contains('booru_download.plan_bulk'));
      expect(
        transport
            .lastParamsByMethod['booru_download.plan_bulk']?['conflictPolicy'],
        'rename',
      );

      final challenge = await controller.planWebChallengeForSource(
        'booru.danbooru',
      );
      expect(challenge?['hasActiveSession'], isFalse);
      expect(transport.invokedMethods, contains('booru.challenge_plan'));

      final saved = await controller.syncWebViewSessionForSource(
        sourceId: 'booru.danbooru',
        cookie: 'cf_clearance=demo_token_123',
        userAgent: 'Custom-WebView-UA/1.0',
      );
      expect(saved?['challengeCleared'], isTrue);
      expect(transport.invokedMethods, contains('booru.session.save'));
      expect(
        transport.lastParamsByMethod['booru.session.save']?['cookie'],
        'cf_clearance=demo_token_123',
      );
    },
  );

  testWidgets(
    'PtiloWebChallengePanel loads plan, runs native WebView capture, and syncs session to Rust',
    (tester) async {
      final transport = _Wave4MockTransport();
      final controller = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(controller.dispose);

      var syncedCallbackFired = false;
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: PtiloWebChallengePanel(
              controller: controller,
              sourceId: 'booru.danbooru',
              sourceDisplayName: 'Danbooru',
              nativeWebViewLauncher: ({
                required url,
                required recommendedUserAgent,
                required expectedCookies,
              }) async => const PtiloWebViewCaptureResult(
                cookie: 'cf_clearance=demo_token_123',
                userAgent: 'Custom-WebView-UA/1.0',
              ),
              onSessionSynced: () => syncedCallbackFired = true,
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('ptilo_web_challenge_panel')),
        findsOneWidget,
      );
      expect(find.text('https://board.example'), findsOneWidget);
      expect(find.text('未过盾'), findsOneWidget);

      await tester.tap(
        find.byKey(const ValueKey('ptilo_web_challenge_launch_webview_btn')),
      );
      await tester.pumpAndSettle();

      expect(syncedCallbackFired, isTrue);
      expect(transport.invokedMethods, contains('booru.session.save'));
      expect(find.text('已过盾活跃'), findsOneWidget);

      await tester.tap(
        find.byKey(const ValueKey('ptilo_web_challenge_clear_btn')),
      );
      await tester.pumpAndSettle();
      expect(transport.invokedMethods, contains('booru.session.clear'));
      expect(find.text('未过盾'), findsOneWidget);
    },
  );

  testWidgets(
    'PtiloBulkDownloadManagerPanel previews template plan, executes batch, and renders SQLite queue',
    (tester) async {
      final transport = _Wave4MockTransport();
      final controller = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(controller.dispose);

      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: PtiloBulkDownloadManagerPanel(
              controller: controller,
              seedArtworks: const [_sampleArtwork],
              initialSourceId: 'booru.shimmie2',
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('ptilo_bulk_download_manager_panel')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('ptilo_bulk_plan_summary')),
        findsOneWidget,
      );
      expect(transport.invokedMethods, contains('booru_download.plan_bulk'));
      expect(transport.invokedMethods, contains('booru_download.list'));

      await tester.tap(find.byKey(const ValueKey('ptilo_bulk_execute_btn')));
      await tester.pumpAndSettle();

      expect(
        transport.invokedMethods,
        contains('booru_download.execute_batch'),
      );
      expect(
        find.byKey(const ValueKey('ptilo_bulk_status_banner')),
        findsOneWidget,
      );
      expect(find.textContaining('Owl Study'), findsOneWidget);
    },
  );
}
