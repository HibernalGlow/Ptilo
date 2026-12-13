import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/library/ptilo_library_and_following_views.dart';
import 'package:ptilo_flutter/features/library/ptilo_site_tag_panel.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

class _TestTransport implements PtiloCoreTransport {
  final calls = <String>[];
  @override
  bool get isConnected => true;
  @override
  String get transportName => 'rust-frb-test';
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}
  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add(method);
    final data = switch (method) {
      'booru.tag_candidates' => {
        'candidates': {
          'ブルーアーカイブ': ['blue_archive'],
          'unknown': [],
        },
      },
      'booru.save_tag_search' => {'saved': true},
      'tags.sites.merge' => {
        'sourceId': params['targetId'],
        'kind': 'favorites',
        'tags': ['blue_archive'],
      },
      _ => <String, Object?>{},
    };
    return PtiloBridgeResponse(id: 'test', ok: true, result: {'data': data});
  }
}

void main() {
  final library = Platform.environment['PTILO_RUST_LIB'];
  test(
    'native tag mapping and site isolation',
    () async {
      final native = PtiloRustFrbTransport(libraryPath: library);
      await native.connect();
      addTearDown(native.disconnect);
      final c = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: native),
      );
      addTearDown(c.dispose);
      final reply = await native.invoke('tags.sites.list');
      expect(reply.backend, 'rust-frb-2.12.0');
      expect(reply.ok, isTrue);
      await c.setSiteTag('pixiv', 'ブルーアーカイブ', muted: false, enabled: true);
      final options = await c.tagCandidates('pixiv', 'gelbooru', ['ブルーアーカイブ']);
      expect(options['ブルーアーカイブ'], ['blue_archive']);
      await c.mergeSiteTags('pixiv', 'gelbooru', {
        'ブルーアーカイブ': 'blue_archive',
      }, muted: false);
      await c.loadSiteTags();
      expect(c.tagsForSite('booru.gelbooru'), contains('blue_archive'));
      expect(c.tagsForSite('danbooru'), isNot(contains('blue_archive')));
      expect(
        (await c.tagCandidates('gelbooru', 'pixiv', [
          'blue_archive',
        ]))['blue_archive'],
        ['ブルーアーカイブ'],
      );
      await c.setSiteTag('danbooru', 'sky', muted: true, enabled: true);
      expect(c.tagsForSite('danbooru', muted: true), contains('sky'));
      expect(c.mutedTags, isNot(contains('sky')));
    },
    skip: library == null || Platform.environment['PTILO_RUST_DB_PATH'] == null,
  );

  for (final width in [360.0, 400.0]) {
    testWidgets('preview and confirm account at $width', (tester) async {
      tester.view.physicalSize = Size(width, 890);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      final transport = _TestTransport();
      final c = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(c.dispose);
      final old = c.sourceRegistry.credentialsFor('danbooru');
      c.sourceRegistry.updateCredentials(
        'danbooru',
        old.copyWith(username: 'tester', apiKey: 'test'),
      );
      addTearDown(() => c.sourceRegistry.updateCredentials('danbooru', old));
      c.favoriteTags
        ..clear()
        ..addAll(['ブルーアーカイブ', 'unknown']);
      final s = siteStringsForLanguage('en');
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: PtiloLibraryView(
              controller: c,
              initialSectionIndex: 5,
              onOpenDetail: (_) {},
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(find.byType(PtiloSiteTagPanel), findsOneWidget);
      expect(
        find
            .byKey(const ValueKey('ptilo_library_section_select'))
            .hitTestable(),
        findsOneWidget,
      );
      await tester.tap(find.byKey(const ValueKey('site_tag_sync')));
      await tester.pumpAndSettle();
      expect(find.text('blue_archive'), findsOneWidget);
      expect(find.text(s.tagNoMatch), findsOneWidget);
      await tester.tap(find.byKey(const ValueKey('tag_merge_local')));
      await tester.pumpAndSettle();
      expect(c.tagsForSite('danbooru'), {'blue_archive'});
      final remote = find.textContaining('@tester');
      await tester.tap(remote);
      await tester.pumpAndSettle();
      expect(transport.calls, isNot(contains('booru.save_tag_search')));
      await tester.tap(find.text('Cancel'));
      await tester.pumpAndSettle();
      expect(transport.calls, isNot(contains('booru.save_tag_search')));
      await tester.tap(remote);
      await tester.pumpAndSettle();
      await tester.tap(find.text('OK'));
      await tester.pumpAndSettle();
      expect(
        transport.calls.where((e) => e == 'booru.save_tag_search'),
        hasLength(1),
      );
      expect(transport.calls.where((e) => e.startsWith('bookmark.')), isEmpty);
      expect(tester.takeException(), isNull);
    });
  }
}
