import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/translation/ptilo_detail_translation_scope.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_post_card.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_ai_translate_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_cards_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart' as app;
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

import '../ptilo_settings_live_stage_golden_helper.dart';

const _key = 'ptiloExtensions.detailTranslation';

class _Transport implements PtiloCoreTransport {
  final batches = <Map<String, Object?>>[];
  final lookups = <Map<String, Object?>>[];
  Map<String, Object?> saved = {};
  Completer<void>? wait;
  bool fail = false;

  @override
  String get transportName => 'feed-test';
  @override
  bool get isConnected => true;
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    Map<String, Object?> data = {};
    switch (method) {
      case 'settings.set':
        if (params['key'] == _key) {
          saved = (jsonDecode(params['value']! as String) as Map).cast();
        }
      case 'settings.export':
        data = {
          'json': jsonEncode({
            'ptiloExtensions': {'detailTranslation': saved},
          }),
        };
      case 'tags.translate_batch':
        lookups.add(params);
        data = {
          'items': [
            {'tag': '夜', 'displayName': '夜晚'},
          ],
        };
      case 'translation.translate':
        batches.add(params);
        if (wait != null) await wait!.future;
        if (fail) throw StateError('offline');
        data = {
          'texts': [
            for (final text in params['texts']! as List)
              switch (text) {
                '同じ' => text,
                '空欄' => ' ',
                _ => '译$text',
              },
          ],
        };
    }
    return PtiloBridgeResponse(
      id: 'local',
      ok: true,
      result: {'ok': true, 'data': data},
    );
  }
}

class _Fixture {
  _Fixture() {
    addTearDown(() {
      cue.dispose();
      store.dispose();
      controller.dispose();
    });
  }
  final transport = _Transport();
  late final client = PtiloCoreClient(transport: transport);
  late final controller = PtiloWorkspaceController(client: client);
  late final store = PtiloSettingsStore(client: client);
  final cue = BookmarkArtistCueStore();

  Future<void> mode(
    String display, {
    Map<String, List<String>> routes = const {},
  }) async {
    await store.setValues({
      _key: jsonEncode({
        'automatic': true,
        'display': display,
        'routes': routes,
        'engine': 'index_translate',
        'fallbacks': ['google'],
        'concurrency': 2,
      }),
      'cards.cardShowAuthorAvatar': false,
      'cards.cardShowTags': true,
    });
  }

  Widget wrap(Widget child) => app.TranslationProvider(
    child: MaterialApp(
      theme: VenireTheme.build(
        brightness: Brightness.light,
        preset: VenirePalettePreset.ptiloSage,
      ),
      home: Scaffold(
        body: PtiloCardSettingsScope(
          store: store,
          child: PtiloFeedArtistScope(
            controller: controller,
            child: SingleChildScrollView(
              child: SizedBox(width: 340, child: child),
            ),
          ),
        ),
      ),
    ),
  );

  Widget cards({
    bool overlay = false,
    bool flare = false,
    bool followed = false,
    bool minimal = false,
  }) {
    final art = PtiloArtworkItem(
      id: '98765',
      artistId: 'artist:8765',
      title: '星空',
      translatedTitle: '星空',
      artistName: '画家',
      translatedArtistName: '画家',
      caption: '夕暮れ',
      artistStatus: ArtistStatusSnapshot(
        state: followed
            ? ArtistRelationshipState.followed
            : ArtistRelationshipState.hasBookmarkedWorks,
        isFollowed: followed,
        hasBookmarkedWorks: true,
      ),
      width: 1000,
      height: 800,
      pageCount: 1,
      bookmarkCount: 10,
      tags: const ['夜', '猫'],
      tagTranslations: const {'夜': '官方夜', '猫': '猫咪'},
      topColor: Colors.black,
      bottomColor: Colors.black,
    );
    final style = minimal
        ? PtiloCardInfoStyle.minimal
        : overlay
        ? PtiloCardInfoStyle.overlay
        : PtiloCardInfoStyle.below;
    return Column(
      children: [
        SizedBox(
          width: 160,
          child: PtiloOverlayArtworkCard(
            artwork: art,
            sourcePrefix: 'masonry',
            aspectRatio: 1.25,
            bookmarkCue: cue,
            bookmarked: true,
            favoriteTags: const {},
            blockedTags: const {},
            infoStyle: style,
            enableDragFollow: false,
            onOpenDetail: () {},
            onToggleBookmark: () {},
            onOpenArtist: () {},
          ),
        ),
        PtiloSocialIllustPost(
          artwork: art,
          sourcePrefix: 'post',
          bookmarkCue: cue,
          bookmarked: true,
          favoriteTags: const {},
          blockedTags: const {},
          infoStyle: style,
          flareStyle: flare,
          onOpenDetail: () {},
          onToggleBookmark: () {},
          onOpenArtist: () {},
        ),
      ],
    );
  }

  Widget detail() => PtiloDetailTranslationScope(
    workKey: '98765',
    texts: const ['星空'],
    target: 'zh-CN',
    shareContentCache: true,
    bilingual: false,
    client: client,
    settingsStore: store,
    tagTranslations: const {'猫': '猫咪'},
    child: Builder(
      builder: (context) => Column(
        children: [
          Text(PtiloDetailTranslationScope.display(context, '星空')),
          Text(PtiloDetailTranslationScope.displayTag(context, '猫')),
        ],
      ),
    ),
  );
}

void main() {
  setUpAll(() => app.LocaleSettings.setLocale(app.AppLocale.zhCn));

  testWidgets(
    'live follow and unfollow override cached cards without avatars',
    (tester) async {
      final f = _Fixture();
      await f.mode('originalOnly');
      await tester.pumpWidget(f.wrap(f.cards()));
      await tester.pumpAndSettle();
      expect(find.byType(PtiloFollowMark), findsNothing);
      await f.controller.toggleFollowArtist('artist:8765');
      await tester.pumpAndSettle();
      expect(find.byType(PtiloFollowMark), findsNWidgets(2));
      expect(
        find.byTooltip(app.t.ptilo.artist_workspace_following),
        findsNWidgets(2),
      );
      await tester.pumpWidget(f.wrap(f.cards(followed: true)));
      await f.controller.toggleFollowArtist('artist:8765');
      await tester.pumpAndSettle();
      expect(find.byType(PtiloFollowMark), findsNothing);
      expect(f.transport.batches, isEmpty);
      expect(f.transport.lookups, isEmpty);
    },
  );

  testWidgets(
    'cards batch visible fields, reuse detail plan, reorder both languages and restore originals',
    (tester) async {
      final f = _Fixture();
      await f.mode('translatedAbove');
      await tester.pumpWidget(f.wrap(f.cards()));
      await tester.pumpAndSettle();
      expect(f.transport.batches, hasLength(1));
      final batch = f.transport.batches.single;
      expect(batch['texts'], unorderedEquals(['星空', '画家']));
      expect(batch['concurrency'], 2);
      expect((batch['providers'] as List).map((e) => e['provider']), [
        'index_translate',
        'google',
      ]);
      expect(f.transport.lookups.single['allowOnlineLookup'], false);
      expect(find.text('#夜晚 / 夜'), findsNWidgets(2));
      expect(find.text('#猫咪 / 猫'), findsNWidgets(2));
      expect(find.text('译画家'), findsNWidgets(2));
      double y(String s) => tester.getTopLeft(find.text(s).first).dy;
      expect(y('译星空'), lessThan(y('星空')));
      await f.mode('translatedBelow');
      await tester.pumpAndSettle();
      expect(y('译星空'), greaterThan(y('星空')));
      expect(find.text('#猫 / 猫咪'), findsNWidgets(2));
      await f.mode('translatedOnly');
      await tester.pumpAndSettle();
      expect(find.text('译星空'), findsNWidgets(2));
      expect(find.text('星空'), findsNothing);
      await tester.pumpWidget(f.wrap(f.detail()));
      await tester.pumpAndSettle();
      expect(find.text('译星空'), findsOneWidget);
      expect(f.transport.batches, hasLength(1));
      await f.mode('translatedAbove');
      await tester.pumpAndSettle();
      expect(find.text('译星空\n星空'), findsOneWidget);
      await f.mode('originalOnly');
      await tester.pumpAndSettle();
      expect(find.text('星空'), findsOneWidget);
      expect(find.text('猫'), findsOneWidget);
      final reloaded = PtiloSettingsStore(client: f.client);
      addTearDown(reloaded.dispose);
      await reloaded.hydrate();
      expect(
        PtiloContentTranslationSettings(reloaded).display,
        PtiloTranslationDisplay.originalOnly,
      );
      expect(PtiloContentTranslationSettings(reloaded).automatic, isFalse);
      expect(f.transport.batches, hasLength(1));
    },
  );

  testWidgets(
    'original-only suppresses late responses, offstage fields stay idle',
    (tester) async {
      final f = _Fixture();
      f.transport.wait = Completer();
      await f.mode('translatedBelow');
      await tester.pumpWidget(
        f.wrap(
          const TickerMode(enabled: false, child: PtiloTranslatedText('后台')),
        ),
      );
      await tester.pumpAndSettle();
      expect(f.transport.batches, isEmpty);
      await tester.pumpWidget(f.wrap(const PtiloTranslatedText('任意文字')));
      await tester.pump();
      expect(f.transport.batches, hasLength(1));
      await f.mode('originalOnly');
      await tester.pump();
      f.transport.wait!.complete();
      await tester.pumpAndSettle();
      expect(find.text('任意文字'), findsOneWidget);
      await tester.pumpWidget(f.wrap(f.cards(overlay: true)));
      await tester.pumpAndSettle();
      expect(f.transport.batches, hasLength(1));
    },
  );

  testWidgets(
    'overlay and social body use translations, empty and failed results stay readable',
    (tester) async {
      final f = _Fixture();
      await f.mode('translatedAbove');
      await tester.pumpWidget(
        f.wrap(f.cards(overlay: true, flare: true, followed: true)),
      );
      await tester.pumpAndSettle();
      expect(find.text('译夕暮れ\n夕暮れ'), findsOneWidget);
      expect(find.byType(PtiloFollowMark), findsNWidgets(2));
      await tester.pumpWidget(
        f.wrap(
          const Column(
            children: [PtiloTranslatedText('同じ'), PtiloTranslatedText('空欄')],
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(find.text('同じ'), findsOneWidget);
      expect(find.text('空欄'), findsOneWidget);
      f.transport.fail = true;
      await tester.pumpWidget(f.wrap(const PtiloTranslatedText('失敗')));
      await tester.pumpAndSettle();
      expect(find.text('失敗'), findsOneWidget);
    },
  );

  test(
    'account changes and blocked authors override cached follow snapshots',
    () {
      final f = _Fixture();
      final owner = f.controller;
      void activate(int id) {
        owner.accounts = [
          PtiloAccountSummary(
            userId: id,
            userName: 'p',
            userAccount: 'p',
            isActive: true,
          ),
        ];
      }

      activate(1);
      owner.followedArtistIds.addAll({'artist:9', 'booru:site:artist'});
      PtiloArtworkItem art({bool muted = false}) =>
          PtiloArtworkItem.fromSummary(
            PtiloIllustSummary.fromJson({
              'id': 12,
              'authorId': 9,
              'authorFollowed': true,
              'tags': ['cat'],
            }),
            followedArtistIds: const {},
            bookmarkedIds: const {},
            mutedTags: muted ? const {'cat'} : const {},
            artistStatusAccountId: 1,
          );
      final snapshot = art();
      expect(snapshot.artistStatus.isFollowed, isTrue);
      expect(
        owner.feedAuthorStatus(art(muted: true)).state,
        ArtistRelationshipState.blockedOrHasBlockedWorks,
      );
      activate(2);
      expect(owner.followedArtistIds, {'booru:site:artist'});
      expect(owner.feedAuthorStatus(snapshot).isFollowed, isFalse);
    },
  );

  testWidgets(
    'avatar-only and minimal cards retain the follow mark; indicator settings are independent',
    (tester) async {
      final f = _Fixture();
      await f.mode('originalOnly');
      await f.store.setValues({
        'cards.cardShowAuthor': false,
        'cards.cardShowAuthorAvatar': true,
      });
      for (final minimal in [false, true]) {
        await tester.pumpWidget(
          f.wrap(f.cards(followed: true, minimal: minimal)),
        );
        await tester.pumpAndSettle();
        expect(find.byType(PtiloFollowMark), findsNWidgets(2));
        await f.store.setValue('cards.followTint', false);
        await tester.pumpAndSettle();
        expect(find.byType(PtiloFollowMark), findsNWidgets(2));
        await f.store.setValue('cards.followCheck', false);
        await tester.pumpAndSettle();
        expect(find.byType(PtiloFollowMark), findsNothing);
        await f.store.setValues({
          'cards.followTint': true,
          'cards.followCheck': true,
        });
      }
    },
  );

  testWidgets('short bilingual overlay keeps its follow mark visible', (
    tester,
  ) async {
    final f = _Fixture();
    await f.mode('translatedBelow');
    await tester.pumpWidget(f.wrap(f.cards(overlay: true, followed: true)));
    await tester.pumpAndSettle();
    final mark = find.descendant(
      of: find.byType(PtiloOverlayArtworkCard),
      matching: find.byType(PtiloFollowMark),
    );
    final bounds = tester.getRect(mark);
    for (final clip
        in find
            .ancestor(of: mark, matching: find.byType(ClipRect))
            .evaluate()) {
      final box = clip.renderObject as RenderBox;
      final rect = box.localToGlobal(Offset.zero) & box.size;
      expect(bounds.bottom, lessThanOrEqualTo(rect.bottom + 0.1));
    }
  });

  testWidgets(
    'preferred engines isolate identical text, keep the global fallback order and reuse results',
    (tester) async {
      final f = _Fixture();
      await f.store.setValues({
        _key: jsonEncode({
          'automatic': true,
          'display': 'translatedOnly',
          'preferredEngines': {'author': 'index_translate'},
          'engine': 'google',
        }),
      });
      const title = PtiloTranslationContext.title;
      const author = PtiloTranslationContext.author;
      await tester.pumpWidget(
        f.wrap(
          PtiloDetailTranslationScope(
            workKey: 'plans',
            shareContentCache: true,
            target: 'zh-CN',
            bilingual: false,
            settingsStore: f.store,
            client: f.client,
            fields: const {
              title: ['夜'],
              author: ['夜'],
            },
            child: Builder(
              builder: (context) => Column(
                children: [
                  for (final kind in [title, author])
                    Text(
                      PtiloDetailTranslationScope.display(
                        context,
                        '夜',
                        kind: kind,
                      ),
                    ),
                ],
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(find.text('译夜'), findsNWidgets(2));
      final plans = f.transport.batches
          .map(
            (batch) =>
                (batch['providers'] as List).map((p) => p['provider']).toList(),
          )
          .toList();
      expect(plans, [
        ['google'],
        ['index_translate', 'google'],
      ]);
      await tester.pumpWidget(
        f.wrap(
          const Column(
            children: [
              PtiloTranslatedText('夜', kind: title),
              PtiloTranslatedText('夜', kind: author),
            ],
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(find.text('译夜'), findsNWidgets(2));
      expect(f.transport.batches, hasLength(2));
    },
  );

  testWidgets(
    'identical fields choose separate sources and update together across feed and detail',
    (tester) async {
      final f = _Fixture();
      await f.mode(
        'translatedOnly',
        routes: {
          'author': [],
          'body': ['official', 'engine'],
        },
      );
      const title = PtiloTranslationContext.title;
      const tag = PtiloTranslationContext.tag;
      const author = PtiloTranslationContext.author;
      const body = PtiloTranslationContext.body;
      Widget build({bool pending = false}) => f.wrap(
        Column(
          children: [
            for (final kind in PtiloTranslationContext.values)
              PtiloTranslatedText('夜', kind: kind, knownTranslation: '官方夜'),
            PtiloDetailTranslationScope(
              workKey: 'field-test',
              target: 'zh-CN',
              bilingual: false,
              shareContentCache: true,
              client: f.client,
              settingsStore: f.store,
              fields: const {
                title: ['夜'],
                author: ['夜'],
                tag: ['夜'],
                body: ['夜'],
              },
              tagTranslations: const {'夜': '官方夜'},
              officialTranslations: const {
                (body, '夜'): '官方夜',
                (title, '夜'): '官方夜',
              },
              dictionaryPending: pending,
              dictionaryTranslations: pending ? const {} : const {'夜': '夜晚'},
              child: Builder(
                builder: (context) => Column(
                  children: [
                    for (final kind in PtiloTranslationContext.values)
                      Text(
                        PtiloDetailTranslationScope.display(
                          context,
                          '夜',
                          kind: kind,
                        ),
                      ),
                    if (PtiloDetailTranslationScope.originOf(context, '夜')
                        case final origin?)
                      Text(origin.debugKey),
                  ],
                ),
              ),
            ),
          ],
        ),
      );
      await tester.pumpWidget(build());
      await tester.pumpAndSettle();
      for (final text in ['夜', '译夜', '官方夜', '夜晚']) {
        expect(find.text(text), findsNWidgets(2));
      }
      expect(find.text('ptilo_tag_origin_dictionary_unknown'), findsOneWidget);
      expect(f.transport.batches, hasLength(1));
      await f.mode(
        'translatedOnly',
        routes: {
          'title': ['dictionary', 'official'],
          'author': [],
          'tag': ['engine', 'dictionary', 'official'],
          'body': ['official'],
        },
      );
      await tester.pumpAndSettle();
      expect(
        find.text('ptilo_tag_origin_engine_index_translate'),
        findsOneWidget,
      );
      expect(find.text('译夜'), findsNWidgets(2));
      expect(find.text('夜晚'), findsNWidgets(2));
      expect(f.transport.batches, hasLength(1));
      await f.mode(
        'translatedOnly',
        routes: {
          'tag': ['official'],
          'title': [],
          'author': [],
          'body': [],
        },
      );
      await tester.pumpAndSettle();
      expect(find.text('官方夜'), findsNWidgets(2));
      expect(find.text('夜'), findsNWidgets(6));
      expect(find.text('ptilo_tag_origin_official'), findsOneWidget);
    },
  );

  testWidgets(
    'pending detail dictionary prevents premature engine calls and failed engine falls back',
    (tester) async {
      final f = _Fixture();
      await f.mode('translatedOnly');
      Widget wrap(bool pending) => f.wrap(
        PtiloDetailTranslationScope(
          workKey: 'tag',
          target: 'zh-CN',
          bilingual: false,
          client: f.client,
          settingsStore: f.store,
          fields: const {
            PtiloTranslationContext.tag: ['夜'],
          },
          dictionaryPending: pending,
          dictionaryTranslations: pending ? const {} : const {'夜': '夜晚'},
          child: Builder(
            builder: (context) =>
                Text(PtiloDetailTranslationScope.displayTag(context, '夜')),
          ),
        ),
      );
      await tester.pumpWidget(wrap(true));
      await tester.pumpAndSettle();
      expect(f.transport.batches, isEmpty);
      expect(find.text('夜'), findsOneWidget);
      await tester.pumpWidget(wrap(false));
      await tester.pumpAndSettle();
      expect(find.text('夜晚'), findsOneWidget);
      expect(f.transport.batches, isEmpty);
      f.transport.fail = true;
      await f.mode(
        'translatedOnly',
        routes: {
          'tag': ['engine', 'dictionary'],
        },
      );
      await tester.pumpAndSettle();
      expect(f.transport.batches, hasLength(1));
      expect(find.text('夜晚'), findsOneWidget);
      await tester.pumpWidget(
        f.wrap(
          const PtiloTranslatedText('夜', kind: PtiloTranslationContext.tag),
        ),
      );
      await tester.pumpAndSettle();
      expect(f.transport.lookups, hasLength(1));
      expect(find.text('夜晚'), findsOneWidget);
    },
  );

  testWidgets(
    'source changes ignore pending results and skip disabled lookups',
    (tester) async {
      final f = _Fixture();
      f.transport.wait = Completer<void>();
      await f.mode(
        'translatedOnly',
        routes: {
          'tag': ['engine', 'official'],
        },
      );
      await tester.pumpWidget(
        f.wrap(
          const PtiloTranslatedText(
            '夜',
            kind: PtiloTranslationContext.tag,
            knownTranslation: '官方夜',
          ),
        ),
      );
      await tester.pump();
      expect(f.transport.batches, hasLength(1));
      await f.mode(
        'translatedOnly',
        routes: {
          'tag': ['official', 'engine', 'dictionary'],
        },
      );
      await tester.pump();
      expect(find.text('官方夜'), findsOneWidget);
      f.transport.wait!.complete();
      await tester.pumpAndSettle();
      expect(find.text('官方夜'), findsOneWidget);
      expect(f.transport.lookups, isEmpty);
    },
  );

  testWidgets(
    'unchanged author is not a failure and changing global display resumes a paused detail',
    (tester) async {
      final f = _Fixture();
      await f.mode('translatedOnly');
      const name = PtiloTranslationContext.author;
      await tester.pumpWidget(
        f.wrap(
          PtiloDetailTranslationScope(
            workKey: 'manual',
            target: 'zh-CN',
            bilingual: false,
            client: f.client,
            settingsStore: f.store,
            fields: const {
              name: ['同じ'],
              PtiloTranslationContext.tag: ['猫'],
            },
            tagTranslations: const {'猫': '猫咪'},
            child: Builder(
              builder: (context) => Column(
                children: [
                  const PtiloDetailTranslateAction(),
                  Text(
                    PtiloDetailTranslationScope.display(
                      context,
                      '同じ',
                      kind: name,
                    ),
                  ),
                  Text(PtiloDetailTranslationScope.displayTag(context, '猫')),
                ],
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(find.text('同じ'), findsOneWidget);
      expect(find.text('猫咪'), findsOneWidget);
      await tester.tap(find.byKey(const ValueKey('ptilo_detail_translate')));
      await tester.pumpAndSettle();
      expect(find.text('猫'), findsOneWidget);
      await f.mode('translatedAbove');
      await tester.pumpAndSettle();
      expect(find.text('猫咪 / 猫'), findsOneWidget);
      expect(f.transport.batches, hasLength(1));
    },
  );

  for (final width in [1200.0, 390.0]) {
    testWidgets(
      'live stage controls update real preview and settings at $width',
      (tester) async {
        final f = _Fixture();
        await tester.binding.setSurfaceSize(Size(width, 900));
        addTearDown(() => tester.binding.setSurfaceSize(null));
        Future<void> stage(Widget child) async {
          await tester.pumpWidget(
            buildPtiloStageGoldenHost(width: width - 32, child: child),
          );
          await tester.pumpAndSettle();
        }

        Finder byId(String key) => find.byKey(ValueKey(key));
        Future<void> tap(String key) async {
          final target = byId(key);
          await tester.ensureVisible(target);
          await tester.pumpAndSettle();
          await tester.tap(target);
          await tester.pumpAndSettle();
        }

        await stage(
          PtiloCardsLiveStage(controller: f.controller, settingsStore: f.store),
        );
        expect(find.byType(PtiloFollowMark), findsOneWidget);
        await tap('ptilo_follow_check');
        expect(f.store.boolValue('cards.followCheck', true), isFalse);
        expect(find.byType(PtiloFollowMark), findsNothing);
        await tap('ptilo_follow_tint');
        expect(f.store.boolValue('cards.followTint', true), isFalse);
        await tap('ptilo_follow_check');
        expect(find.byType(PtiloFollowMark), findsOneWidget);
        expect(
          tester
              .widget<PtiloArtistIdentityRow>(
                find.byType(PtiloArtistIdentityRow),
              )
              .followTint,
          isFalse,
        );
        await stage(
          PtiloAiTranslateLiveStage(
            controller: f.controller,
            settingsStore: f.store,
          ),
        );
        const title = '星降る夜の美術館';
        const translated = '星辰坠落之夜的美术馆';
        for (final mode in PtiloTranslationDisplay.values) {
          final key = 'ptilo_display_${mode.name}';
          await tap(key);
          expect(
            tester.widget<PtiloExpressiveToggleChip>(byId(key)).selected,
            isTrue,
          );
          expect(f.transport.saved['display'], mode.name);
          expect(
            f.transport.saved['automatic'],
            mode != PtiloTranslationDisplay.originalOnly,
          );
          expect(find.text(mode.format(title, translated)), findsOneWidget);
        }
        expect(f.transport.batches, isEmpty);
        expect(f.transport.lookups, isEmpty);
        await tap('ptilo_priority_author');
        expect(
          tester
              .widget<PtiloExpressiveToggleChip>(byId('ptilo_context_author'))
              .selected,
          isTrue,
        );
        await tap('ptilo_route_engine_choice');
        await tester.tap(find.text('Index Translate（在线，无需密钥）').last);
        await tester.pumpAndSettle();
        await tap('ptilo_route_engine_down');
        await tap('ptilo_route_add_dictionary');
        await tap('ptilo_route_dictionary_up');
        await tap('ptilo_context_tag');
        await tap('ptilo_route_dictionary_remove');
        await tap('ptilo_translation_save');
        expect(f.transport.saved['preferredEngines'], {
          'author': 'index_translate',
        });
        final routes = f.transport.saved['routes'] as Map;
        expect(routes['author'], ['official', 'dictionary', 'engine']);
        expect(routes['tag'], ['official', 'engine']);
        expect(routes['title'], ['engine', 'official']);
        final reloaded = PtiloSettingsStore(client: f.client);
        addTearDown(reloaded.dispose);
        await reloaded.hydrate();
        final restored = PtiloContentTranslationSettings(reloaded);
        expect(
          restored.order(PtiloTranslationContext.author).map((v) => v.name),
          routes['author'],
        );
        expect(
          restored.order(PtiloTranslationContext.tag).map((v) => v.name),
          routes['tag'],
        );
        await tap('ptilo_priority_tag');
        await tap('ptilo_route_reset');
        await tap('ptilo_translation_save');
        expect((f.transport.saved['routes'] as Map)['tag'], [
          'dictionary',
          'official',
          'engine',
        ]);
        await tap('ptilo_global_translation_settings');
        expect(byId('ptilo_translation_display'), findsOneWidget);
        expect(byId('ptilo_translation_default_engine'), findsOneWidget);
        expect(tester.takeException(), isNull);
      },
    );
  }
}
