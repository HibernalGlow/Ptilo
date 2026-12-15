import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

/// 模拟已连接的真实 Rust 后端，记录全部 Wave 3 `booru.*` RPC 调用并返回固定响应。
final class _Wave3MockLiveTransport implements PtiloCoreTransport {
  final List<(String method, Map<String, Object?> params)> calls = [];
  int _seq = 0;

  @override
  String get transportName => 'rust-frb-mock-wave3';

  @override
  bool get isConnected => true;

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  PtiloBridgeResponse _ok(Map<String, Object?> data) => PtiloBridgeResponse(
    id: 'w3_${++_seq}',
    ok: true,
    result: {'ok': true, 'data': data},
  );

  PtiloBridgeResponse _blacklistEval(Map<String, Object?> params) {
    final rules = (params['rules'] as List? ?? const [])
        .map((rule) => '$rule')
        .toSet();
    final posts = params['posts'] as List? ?? const [];
    final kept = <Map<String, Object?>>[];
    final hidden = <Map<String, Object?>>[];
    for (final post in posts.whereType<Map>()) {
      final tags = (post['tags'] as List? ?? const [])
          .map((tag) => '$tag')
          .toSet();
      final matched = tags.where(rules.contains).toList();
      if (matched.isEmpty) {
        kept.add({'id': '${post['id']}'});
      } else {
        hidden.add({'id': '${post['id']}', 'matchedRules': matched});
      }
    }
    return _ok({
      'kept': kept,
      'hidden': hidden,
      'hiddenCount': hidden.length,
      'keptCount': kept.length,
    });
  }

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add((method, params));
    return switch (method) {
      'booru.capabilities' => _ok({
        'sourceId': 'danbooru',
        'engine': 'danbooru',
        'supportsAutocomplete': true,
        'autocompleteMinChars': 2,
        'supportsPopular': true,
        'supportsNotes': true,
        'supportsComments': true,
        'supportsRelated': true,
      }),
      'booru.autocomplete' => _ok({
        'items': [
          {
            'name': 'ptilopsis_(arknights)',
            'label': 'ptilopsis (arknights)',
            'category': 'character',
            'postCount': 3200,
          },
          {
            'name': 'ptilopsis',
            'label': 'ptilopsis',
            'category': 'character',
            'postCount': 800,
          },
        ],
      }),
      'booru.popular' => _ok({
        'items': [
          {
            'nativeId': '9001',
            'sourceId': 'danbooru',
            'title': 'Popular Ptilopsis',
            'authorName': 'rhine_artist',
            'width': 1000,
            'height': 1400,
            'score': 520,
            'totalBookmarks': 520,
            'tags': ['ptilopsis_(arknights)', 'highres'],
            'previewUrl': '',
            'originalUrl': '',
            'isR18': false,
          },
          {
            'nativeId': '9002',
            'sourceId': 'danbooru',
            'title': 'Blocked Post',
            'authorName': 'spam_bot',
            'width': 1000,
            'height': 1000,
            'score': 10,
            'totalBookmarks': 10,
            'tags': ['bad_tag'],
            'previewUrl': '',
            'originalUrl': '',
            'isR18': false,
          },
        ],
        'hasNextPage': true,
      }),
      'booru.blacklist_eval' => _blacklistEval(params),
      'tags.sites.set' => _ok({
        'sourceId': params['sourceId'],
        'kind': params['kind'],
        'tags': params['enabled'] == true ? [params['tag']] : const <Object?>[],
      }),
      'booru.fanout_search' => _ok({
        'items': [
          {
            'nativeId': '7001',
            'sourceId': 'danbooru',
            'title': 'Fanout Danbooru',
            'authorName': 'a1',
            'width': 1000,
            'height': 1200,
            'score': 300,
            'totalBookmarks': 300,
            'tags': ['arknights'],
            'previewUrl': '',
            'originalUrl': '',
            'isR18': false,
          },
        ],
        'hiddenCount': 2,
        'deduplicatedCount': 1,
        'perSourceStats': [
          {
            'sourceId': 'danbooru',
            'engine': 'danbooru',
            'resultCount': 1,
            'elapsedMs': 42,
            'retried': false,
            'timedOut': false,
          },
        ],
      }),
      'booru.post_notes' => _ok({
        'items': [
          {
            'id': 11,
            'x': 100,
            'y': 120,
            'width': 220,
            'height': 80,
            'body': '[b]Good morning![/b]',
            'plainBody': 'Good morning!',
          },
        ],
      }),
      'booru.related_posts' => _ok({
        'items': [
          {
            'nativeId': '8888',
            'sourceId': 'danbooru',
            'title': 'Related Artwork',
            'authorName': 'rhine_artist',
            'width': 900,
            'height': 1200,
            'score': 200,
            'totalBookmarks': 200,
            'tags': ['ptilopsis_(arknights)'],
            'previewUrl': '',
            'originalUrl': '',
            'isR18': false,
          },
        ],
      }),
      'booru.post_comments' => _ok({
        'items': [
          {
            'id': '501',
            'authorName': 'reviewer',
            'body': '[b]Lovely lighting[/b]',
            'markdownBody': '**Lovely lighting**',
            'publishedAt': '2026-12-07',
          },
        ],
      }),
      'booru.artist_commentary' => _ok({
        'commentary': {
          'postId': '9001',
          'originalTitle': '白面鸮',
          'originalDescription': '落書き',
          'translatedTitle': 'Ptilopsis',
          'translatedDescription': 'Morning doodle',
          'originalMarkdown': '落書き',
          'translatedMarkdown': 'Morning doodle',
        },
      }),
      'booru.extract_cloud_links' => _ok({
        'items': [
          {
            'url': 'https://cloud.example.invalid/u/AbC_123',
            'service': 'pixeldrain',
            'title': 'Archive Pack',
            'directStreamUrl': 'https://cloud.example.invalid/api/file/AbC_123',
            'isFolder': false,
            'isStreamable': true,
            'detectedCode': 'abcd',
          },
        ],
        'cleanedText': 'Cleaned caption text',
      }),
      'booru.parse_dtext' => _ok({
        'markdown': '## Notes\n**Bold** ||hidden_spoiler||',
        'plain': 'Notes Bold hidden_spoiler',
      }),
      _ => _ok(const {}),
    };
  }
}

final class _DummyDanbooruSource implements ContentSource {
  @override
  ContentSourceDescriptor get descriptor => const ContentSourceDescriptor(
    id: 'danbooru',
    displayName: 'Danbooru',
    category: ContentSourceCategory.booru,
    baseUrl: 'https://board.example.invalid',
    originProvider: 'prisma',
    description: 'Dummy Danbooru for Wave 3 tests',
    capabilities: ProviderCapabilities(),
  );

  @override
  TranslatedSiteQuery translateQuery(
    SourceSearchQuery query, {
    SourceSiteCredentials? credentials,
  }) => TranslatedSiteQuery(
    sourceId: 'danbooru',
    effectiveBaseUrl: 'https://board.example.invalid',
    wireQuery: query.query,
    requestPreview: 'GET /posts.json',
  );

  @override
  Future<SourceSearchResult> search(
    SourceSearchQuery query, {
    SourceSiteCredentials? credentials,
  }) async => SourceSearchResult(
    sourceId: 'danbooru',
    translated: translateQuery(query),
    works: const [],
  );

  @override
  Future<List<String>> autocompleteTags(
    String prefix, {
    int limit = 10,
  }) async => const [];

  @override
  Future<MediaWork?> fetchWorkDetail(String workId) async => null;
}

void main() {
  group('Wave 3 UI Widgets', () {
    testWidgets('PtiloNotesOverlayLayer toggles boxes and opens popover', (
      tester,
    ) async {
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SizedBox(
              width: 400,
              height: 400,
              child: PtiloNotesOverlayLayer(
                imageWidth: 1000,
                imageHeight: 1000,
                notes: const [
                  PtiloExternalPostNote(
                    id: 'n1',
                    x: 100,
                    y: 120,
                    width: 240,
                    height: 120,
                    body: '[b]Hello Note[/b]',
                    plainBody: 'Hello Note',
                  ),
                ],
                child: const ColoredBox(color: Colors.black12),
              ),
            ),
          ),
        ),
      );

      expect(
        find.byKey(const ValueKey('ptilo_notes_overlay_toggle')),
        findsOneWidget,
      );
      expect(find.byKey(const ValueKey('ptilo_note_box_n1')), findsOneWidget);
      expect(
        find.byKey(const ValueKey('ptilo_note_popover_card')),
        findsNothing,
      );

      await tester.tap(find.byKey(const ValueKey('ptilo_note_box_n1')));
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('ptilo_note_popover_card')),
        findsOneWidget,
      );
      expect(
        find.textContaining('Hello Note', findRichText: true),
        findsOneWidget,
      );

      await tester.tap(
        find.byKey(const ValueKey('ptilo_notes_overlay_toggle')),
      );
      await tester.pumpAndSettle();
      expect(find.byKey(const ValueKey('ptilo_note_box_n1')), findsNothing);
    });

    testWidgets(
      'PtiloCloudLinksBentoCard and PtiloArtistCommentaryBentoCard render & toggle',
      (tester) async {
        await tester.pumpWidget(
          MaterialApp(
            home: Scaffold(
              body: ListView(
                children: const [
                  PtiloCloudLinksBentoCard(
                    links: [
                      PtiloCloudLinkItem(
                        url: 'https://cloud.example.invalid/u/AbC_123',
                        service: 'pixeldrain',
                        title: 'Archive Pack',
                        detectedCode: 'abcd',
                      ),
                    ],
                  ),
                  PtiloArtistCommentaryBentoCard(
                    commentary: PtiloArtistCommentary(
                      postId: '9001',
                      originalTitle: '白面鸮',
                      originalDescription: '落書き',
                      translatedTitle: 'Ptilopsis',
                      translatedDescription: 'Morning doodle',
                      originalMarkdown: '落書き',
                      translatedMarkdown: 'Morning doodle',
                    ),
                  ),
                ],
              ),
            ),
          ),
        );

        expect(
          find.byKey(const ValueKey('ptilo_detail_cloud_links_card')),
          findsOneWidget,
        );
        expect(
          find.byKey(const ValueKey('ptilo_cloud_code_chip_abcd')),
          findsOneWidget,
        );
        expect(find.text('Ptilopsis'), findsOneWidget);
        expect(
          find.textContaining('Morning doodle', findRichText: true),
          findsOneWidget,
        );

        await tester.tap(
          find.byKey(const ValueKey('ptilo_commentary_lang_toggle')),
        );
        await tester.pumpAndSettle();
        expect(find.text('白面鸮'), findsOneWidget);
        expect(find.textContaining('落書き', findRichText: true), findsOneWidget);
      },
    );
  });

  group('Wave 3 Controller Rust Wiring', () {
    test('wires autocomplete, popular, blacklist, fanout, and detail extras to Rust RPCs', () async {
      final transport = _Wave3MockLiveTransport();
      final registry = ContentSourceRegistry()
        ..register(_DummyDanbooruSource());
      final controller = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
        sourceRegistry: registry,
      );
      addTearDown(controller.dispose);
      controller.mutedTags = ['bad_tag'];
      await controller.setSiteTag('danbooru', 'bad_tag', muted: true);

      await controller.selectSearchSource('danbooru');
      final suggestions = await controller.autocompleteExternalTags('pt');
      expect(suggestions, contains('ptilopsis_(arknights)'));

      await controller.setExternalFeedMode(1);
      expect(controller.activeExternalWorks.length, 1);
      expect(controller.activeExternalWorks.first.id, '9001');
      expect(controller.activeExternalBlacklistHiddenCount, 1);

      await controller.selectSearchSource('all_prisma');
      expect(controller.activeExternalWorks.length, 1);
      expect(controller.activeExternalWorks.first.id, '7001');
      expect(controller.activeFanoutStats.length, 1);
      expect(controller.activeFanoutStats.first.sourceId, 'danbooru');
      expect(controller.activeExternalBlacklistHiddenCount, 2);

      final art = PtiloArtworkItem(
        id: '9001',
        sourceId: 'danbooru',
        title: 'Popular Ptilopsis',
        translatedTitle: 'Popular Ptilopsis',
        artistId: 'rhine_artist',
        artistName: 'rhine_artist',
        translatedArtistName: 'rhine_artist',
        width: 1000,
        height: 1400,
        pageCount: 1,
        bookmarkCount: 520,
        tags: const ['ptilopsis_(arknights)', 'highres'],
        caption: 'Download: https://cloud.example.invalid/u/AbC_123',
        topColor: const Color(0xFF356859),
        bottomColor: const Color(0xFF162E27),
        artistStatus: const ArtistStatusSnapshot(
          state: ArtistRelationshipState.neutral,
        ),
      );
      await controller.loadArtworkDetailExtras(art);

      final extras = controller.externalExtrasCache[art.detailCacheKey];
      expect(extras, isNotNull);
      expect(extras!.notes.length, 1);
      expect(extras.notes.first.plainBody, 'Good morning!');
      expect(extras.cloudLinks.length, 1);
      expect(extras.cloudLinks.first.detectedCode, 'abcd');
      expect(extras.commentary?.translatedTitle, 'Ptilopsis');
      expect(extras.dtextCaptionMarkdown, contains('## Notes'));
      expect(controller.relatedCache[art.detailCacheKey]?.length, 1);
      expect(controller.commentsCache[art.detailCacheKey]?.length, 1);
    });
  });
}
