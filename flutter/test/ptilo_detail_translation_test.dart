import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart' as app;
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_secure_store/venire_secure_store.dart';
import 'package:venire_translation/venire_translation.dart';
import 'package:ptilo_flutter/features/detail/translation/ptilo_detail_translation_scope.dart';
import 'package:ptilo_flutter/features/detail/translation/i18n/detail_strings.g.dart'
    as detail;

final _strings = detail.DetailTranslationLocale.zhCn.translations.ptilo;
final _button = find.byKey(const ValueKey('ptilo_detail_translate'));

String? _tooltip(WidgetTester tester) => tester
    .widget<Tooltip>(
      find.descendant(of: _button, matching: find.byType(Tooltip)).first,
    )
    .message;

void main() {
  testWidgets('reopen shares pending work and restores manual display', (
    tester,
  ) async {
    final transport = _Transport();
    final client = PtiloCoreClient(transport: transport);
    await tester.pumpWidget(_surface(client));
    await tester.tap(_button);
    await tester.pumpWidget(_surface(client, work: 'another'));
    await tester.pumpWidget(_surface(client));
    await tester.pump();
    expect(transport.params, hasLength(1));
    transport.resolve(['Work', 'Description']);
    await tester.pumpAndSettle();
    expect(find.text('作品\nWork'), findsOneWidget);
    expect(
      find.byKey(const ValueKey('ptilo_tag_origin_engine_google')),
      findsOneWidget,
    );
    await tester.pumpWidget(const SizedBox());
    await tester.pumpWidget(_surface(client, texts: ['作品', 'new']));
    expect(find.text('作品\nWork'), findsOneWidget);
    await tester.pump();
    expect(transport.params.last['texts'], ['new']);
    transport.resolve(['New']);
    await tester.pumpAndSettle();
    await tester.tap(_button);
    await tester.pumpWidget(const SizedBox());
    await tester.pumpWidget(_surface(client));
    await tester.pumpAndSettle();
    expect(find.text('作品'), findsOneWidget);
    await tester.tap(_button);
    await tester.pumpAndSettle();
    expect(find.text('作品\nWork'), findsOneWidget);
    expect(transport.params, hasLength(2));
  });

  testWidgets(
    'tag origin badge distinguishes dictionary, official and engine',
    (tester) async {
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: Wrap(
              children: [
                PtiloTagOriginBadge(
                  origin: const PtiloTagTranslationOrigin.dictionary(
                    'curated_community',
                  ),
                  color: Colors.black,
                ),
                PtiloTagOriginBadge(
                  origin: const PtiloTagTranslationOrigin.official(),
                  color: Colors.black,
                ),
                PtiloTagOriginBadge(
                  origin: const PtiloTagTranslationOrigin.engine('local_model'),
                  color: Colors.black,
                ),
              ],
            ),
          ),
        ),
      );
      expect(
        find.byKey(
          const ValueKey('ptilo_tag_origin_dictionary_curated_community'),
        ),
        findsOneWidget,
      );
      expect(find.byIcon(Icons.menu_book_rounded), findsOneWidget);
      expect(
        find.byKey(const ValueKey('ptilo_tag_origin_official')),
        findsOneWidget,
      );
      expect(find.byIcon(Icons.verified_rounded), findsOneWidget);
      expect(
        find.byKey(const ValueKey('ptilo_tag_origin_engine_local_model')),
        findsOneWidget,
      );
      expect(find.byIcon(Icons.memory_rounded), findsOneWidget);
    },
  );

  testWidgets('bilingual display, source tags, and reopen from cache', (
    tester,
  ) async {
    final transport = _Transport();
    await tester.pumpWidget(_surface(PtiloCoreClient(transport: transport)));
    expect(find.text('作品'), findsOneWidget);
    // Pixiv 官方 translated_name 默认展示，无需点翻译。
    expect(find.text('タグ / Tag'), findsOneWidget);
    expect(
      find.byKey(const ValueKey('ptilo_tag_origin_official')),
      findsOneWidget,
    );
    await tester.tap(_button);
    await tester.pump();
    expect(transport.params.single['texts'], ['作品', '説明']);
    expect(_providers(transport.params.single), [
      {'provider': 'google'},
    ]);
    expect(transport.params.single['target'], 'en');
    expect(_tooltip(tester), _strings.translating);
    transport.resolve(['Work', 'Description']);
    await tester.pumpAndSettle();
    expect(find.text('作品\nWork'), findsOneWidget);
    expect(find.text('タグ / Tag'), findsOneWidget);
    await tester.tap(_button);
    await tester.pumpAndSettle();
    expect(find.text('作品'), findsOneWidget);
    expect(find.text('タグ / Tag'), findsOneWidget);
    await tester.tap(_button);
    await tester.pumpAndSettle();
    expect(find.text('作品\nWork'), findsOneWidget);
    expect(transport.params, hasLength(1));
  });

  testWidgets(
    'failed translation can be retried and discard an old work reply',
    (tester) async {
      final transport = _Transport();
      final client = PtiloCoreClient(transport: transport);
      await tester.pumpWidget(_surface(client, bilingual: false));
      await tester.tap(_button);
      transport.resolve(['invalid count']);
      await tester.pumpAndSettle();
      expect(_tooltip(tester), _strings.retry);
      expect(find.text('作品'), findsOneWidget);
      await tester.tap(_button);
      await tester.pump();
      await tester.pumpWidget(_surface(client, work: 'new', bilingual: false));
      transport.resolve(['Old', 'Old description']);
      await tester.pumpAndSettle();
      expect(find.text('Old'), findsNothing);
      expect(_tooltip(tester), _strings.translate);
      await tester.tap(_button);
      transport.resolve(['New', 'New description']);
      await tester.pumpAndSettle();
      expect(find.text('New'), findsOneWidget);
      // Let the failure toast's dismiss timer elapse before teardown.
      await tester.pump(const Duration(seconds: 3));
    },
  );

  testWidgets(
    'local provider sends the configured URL and model without Google fallback',
    (tester) async {
      final transport = _Transport();
      await tester.pumpWidget(_surface(PtiloCoreClient(transport: transport)));
      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_translation_engine')),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text(_strings.local).last);
      await tester.pumpAndSettle();
      await tester.enterText(
        find.byType(TextField).at(0),
        'http://127.0.0.1:11434/v1',
      );
      await tester.enterText(find.byType(TextField).at(1), 'test-model');
      await tester.tap(find.text(_strings.apply));
      await tester.pump();
      expect(
        _providers(transport.params.single).single,
        containsPair('provider', 'local_model'),
      );
      expect(
        _providers(transport.params.single).single,
        containsPair('baseUrl', 'http://127.0.0.1:11434/v1'),
      );
      expect(
        _providers(transport.params.single).single,
        containsPair('model', 'test-model'),
      );
      transport.resolve(['Work', 'Description']);
      await tester.pumpAndSettle();
      expect(find.text('作品\nWork'), findsOneWidget);
      expect(
        find.byKey(const ValueKey('ptilo_tag_origin_engine_local_model')),
        findsOneWidget,
      );
    },
  );

  testWidgets('Index Translate needs no credentials and has a distinct cache', (
    tester,
  ) async {
    final transport = _Transport();
    await tester.pumpWidget(_surface(PtiloCoreClient(transport: transport)));
    await tester.tap(_button);
    transport.resolve(['Google work', 'Google description']);
    await tester.pumpAndSettle();
    await _openEngineMenu(tester);
    await tester.tap(find.text(_strings.indexTranslate).last);
    await tester.pumpAndSettle();
    expect(find.text('Index-Translate-2B'), findsOneWidget);
    expect(find.text('Index-Translate-35B-A3B'), findsOneWidget);
    await tester.tap(find.text('Index-Translate-9B'));
    await tester.pump();
    expect(_providers(transport.params.last), [
      {'provider': 'index_translate', 'model': 'Index-Translate-9B'},
    ]);
    transport.resolve(['Index work', 'Index description']);
    await tester.pumpAndSettle();
    expect(find.text('作品\nIndex work'), findsOneWidget);
    await _openEngineMenu(tester);
    await tester.tap(find.text(_strings.google).last);
    await tester.pumpAndSettle();
    expect(find.text('作品\nGoogle work'), findsOneWidget);
    expect(transport.params, hasLength(2));
  });

  testWidgets(
    'auto toggle persists, translates new works and late fields only',
    (tester) async {
      final transport = _Transport();
      final client = PtiloCoreClient(transport: transport);
      final store = PtiloSettingsStore(client: client);
      addTearDown(store.dispose);
      await tester.pumpWidget(_surface(client, store: store));
      await _openEngineMenu(tester);
      await tester.tap(find.text(_strings.automatic));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      expect(transport.saved, containsPair('automatic', true));
      expect(transport.params.single['texts'], ['作品', '説明']);
      transport.resolve(['Work', 'Description']);
      await tester.pumpAndSettle();
      await tester.pumpWidget(
        _surface(client, store: store, texts: ['作品', '説明', 'late']),
      );
      await tester.pump();
      expect(transport.params.last['texts'], ['late']);
      transport.resolve(['Late']);
      await tester.pumpAndSettle();
      await tester.pumpWidget(
        _surface(client, store: store, work: 'next', active: false),
      );
      await tester.pumpAndSettle();
      expect(transport.params, hasLength(2));
      await tester.pumpWidget(_surface(client, store: store, work: 'next'));
      await tester.pump();
      expect(transport.params, hasLength(3));
      await _openEngineMenu(tester, busy: true);
      await tester.tap(find.text(_strings.automatic));
      await tester.pumpAndSettle();
      expect(transport.saved, containsPair('automatic', false));
      transport.resolve(['Stale', 'Stale description']);
      await tester.pumpAndSettle();
      expect(find.textContaining('Stale'), findsNothing);
      await tester.pumpWidget(_surface(client, store: store, work: 'third'));
      await tester.pumpAndSettle();
      expect(transport.params, hasLength(3));
    },
  );

  for (final packAvailable in [true, false]) {
    testWidgets(
      'first Apple auto-translation ${packAvailable ? 'recovers' : 'shows the missing pair'} after a retry',
      (tester) async {
        debugDefaultTargetPlatformOverride = TargetPlatform.macOS;
        final messenger = tester.binding.defaultBinaryMessenger;
        final channel = AppleSystemTranslator.channel;
        addTearDown(() => messenger.setMockMethodCallHandler(channel, null));
        var attempts = 0;
        messenger.setMockMethodCallHandler(channel, (call) async {
          expect(call.method, 'translate');
          expect(call.arguments, {
            'source': 'ja',
            'target': 'en',
            'texts': ['作品', '説明'],
          });
          if (++attempts == 1 || !packAvailable) {
            throw PlatformException(code: 'notInstalled');
          }
          return {
            'texts': ['Work', 'Description'],
          };
        });
        final transport = _Transport()
          ..saved = {'automatic': true, 'engine': 'apple'};
        final client = PtiloCoreClient(transport: transport);
        final store = PtiloSettingsStore(client: client);
        addTearDown(store.dispose);
        await store.hydrate();
        await tester.pumpWidget(_surface(client, store: store));
        await tester.pump();
        expect(attempts, 1);
        final warning = find.text(
          _strings.languagePack(source: 'ja', target: 'en'),
        );
        expect(warning, findsNothing);
        await tester.pump(const Duration(milliseconds: 300));
        await tester.pumpAndSettle();
        expect(attempts, 2);
        expect(transport.params, isEmpty);
        if (packAvailable) {
          expect(find.text('作品\nWork'), findsOneWidget);
          expect(warning, findsNothing);
          await tester.pumpWidget(const SizedBox());
          await tester.pumpWidget(_surface(client, store: store));
          await tester.pumpAndSettle();
          expect(find.text('作品\nWork'), findsOneWidget);
          expect(attempts, 2);
        } else {
          expect(find.text('作品'), findsOneWidget);
          expect(warning, findsOneWidget);
          await tester.pump(const Duration(seconds: 3));
        }
        debugDefaultTargetPlatformOverride = null;
      },
    );
  }

  testWidgets(
    'restored settings send concurrency and fallback order, keep partial results',
    (tester) async {
      final transport = _Transport()
        ..saved = {
          'automatic': true,
          'engine': 'index_translate',
          'model': 'Index-Translate-35B-A3B',
          'fallbacks': ['microsoft', 'google'],
          'parallel': ['google'],
          'concurrency': 6,
          'segmentChars': 160,
        };
      final client = PtiloCoreClient(transport: transport);
      final store = PtiloSettingsStore(client: client);
      addTearDown(store.dispose);
      await store.hydrate();
      expect(
        store.boolValue('ptiloExtensions.detailTranslation.automatic', false),
        true,
      );
      final credentials = MemoryVenireSecureStore();
      await credentials.write(
        'ptilo.detailTranslation.microsoft',
        jsonEncode({'account': 'eastus', 'key': 'test-key'}),
      );
      await tester.pumpWidget(
        _surface(client, store: store, secureStore: credentials),
      );
      await tester.pump();
      final request = transport.params.single;
      expect(request['concurrency'], 6);
      expect(request['segmentChars'], 160);
      expect(request['parallelProviders'], [0, 2]);
      expect(_providers(request), [
        {'provider': 'index_translate', 'model': 'Index-Translate-35B-A3B'},
        {'provider': 'microsoft', 'key': 'test-key', 'region': 'eastus'},
        {'provider': 'google'},
      ]);
      transport.resolve(['Work', null]);
      await tester.pumpAndSettle();
      expect(find.text('作品\nWork'), findsOneWidget);
      expect(_tooltip(tester), _strings.retry);
      expect(transport.params, hasLength(1));
      await tester.tap(_button);
      await tester.pump();
      expect(transport.params.last['texts'], ['説明']);
      transport.resolve(['Description']);
      await tester.pumpAndSettle();
    },
  );

  testWidgets(
    'settings dialog saves the default and adds ordered fallbacks on narrow screens',
    (tester) async {
      await tester.binding.setSurfaceSize(const Size(360, 780));
      addTearDown(() => tester.binding.setSurfaceSize(null));
      final transport = _Transport();
      final client = PtiloCoreClient(transport: transport);
      final store = PtiloSettingsStore(client: client);
      addTearDown(store.dispose);
      await tester.pumpWidget(_surface(client, store: store));
      await _openEngineMenu(tester);
      await tester.tap(find.text(_strings.settings));
      await tester.pumpAndSettle();
      await tester.tap(
        find.byKey(const ValueKey('ptilo_translation_default_engine')),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text(_strings.indexTranslate).last);
      await tester.pumpAndSettle();
      for (final engine in [_strings.google, _strings.baidu]) {
        final addFallback = find.byKey(
          const ValueKey('ptilo_translation_add_fallback'),
        );
        await tester.ensureVisible(addFallback);
        await tester.tap(addFallback);
        await tester.pumpAndSettle();
        await tester.tap(find.text(engine).last);
        await tester.pumpAndSettle();
      }
      final moveUp = find
          .byWidgetPredicate(
            (w) => w is M3EIconButton && w.tooltip == _strings.moveUp,
          )
          .last;
      await tester.ensureVisible(moveUp);
      await tester.tap(moveUp);
      await tester.pumpAndSettle();
      await tester.tap(find.text(_strings.save));
      await tester.pumpAndSettle();
      expect(transport.saved, containsPair('engine', 'index_translate'));
      expect(transport.saved, containsPair('fallbacks', ['baidu', 'google']));
      expect(transport.params, isEmpty);
      expect(tester.takeException(), isNull);
    },
  );

  for (final (label, provider, account, secretField) in [
    (_strings.baidu, 'baidu', 'appId', 'secret'),
    (_strings.microsoft, 'microsoft', 'region', 'key'),
  ]) {
    testWidgets('$provider sends credentials only after confirming', (
      tester,
    ) async {
      final transport = _Transport();
      await tester.pumpWidget(_surface(PtiloCoreClient(transport: transport)));
      await _chooseEngine(tester, label);
      expect(transport.params, isEmpty);
      await tester.tap(find.text(_strings.apply));
      await tester.pumpAndSettle();
      expect(find.text(_strings.requiredField), findsWidgets);
      final fields = find.byType(TextField);
      expect(tester.widget<TextField>(fields.last).obscureText, true);
      final accountValue = provider == 'baidu' ? 'test-app' : 'eastus';
      await tester.enterText(fields.first, accountValue);
      await tester.enterText(fields.last, 'test-key');
      await tester.tap(find.text(_strings.apply));
      await tester.pump();
      expect(
        _providers(transport.params.single).single,
        containsPair('provider', provider),
      );
      expect(
        _providers(transport.params.single).single,
        containsPair(account, accountValue),
      );
      expect(
        _providers(transport.params.single).single,
        containsPair(secretField, 'test-key'),
      );
      transport.resolve(['Cloud work', 'Cloud description']);
      await tester.pumpAndSettle();
      expect(find.text('作品\nCloud work'), findsOneWidget);
    });
  }

  for (final novel in [false, true]) {
    testWidgets(
      'live ${novel ? 'novel' : 'illustration'} inspector exposes translated metadata',
      (tester) async {
        tester.view.devicePixelRatio = 1;
        tester.view.physicalSize = const Size(1280, 800);
        addTearDown(tester.view.reset);
        final transport = _Transport();
        final client = PtiloCoreClient(transport: transport);
        final controller = PtiloWorkspaceController(client: client);
        addTearDown(controller.dispose);
        final work = novel
            ? PtiloArtworkItem.fromNovelSummary(
                const PtiloNovelSummary(
                  id: 42,
                  title: '短編',
                  authorId: 10,
                  authorName: '作家',
                  caption: '紹介<br>改行',
                  tags: ['作品タグ'],
                ),
                followedArtistIds: {},
                bookmarkedIds: {},
                mutedTags: {},
              )
            : PtiloArtworkItem.fromSummary(
                const PtiloIllustSummary(
                  id: 42,
                  title: '短編',
                  authorId: 10,
                  authorName: '作家',
                  width: 200,
                  height: 300,
                  pageCount: 1,
                  totalBookmarks: 0,
                  tags: ['作品タグ'],
                ),
                followedArtistIds: {},
                bookmarkedIds: {},
                mutedTags: {},
              );
        controller.commentsCache[work.id] = const [
          PtiloIllustComment(
            id: 1,
            comment: '作品へのコメント',
            date: '',
            userId: 2,
            userName: '読者',
          ),
        ];
        await tester.pumpWidget(
          app.TranslationProvider(
            child: MaterialApp(
              theme: VenireTheme.build(
                brightness: Brightness.light,
                preset: VenirePalettePreset.ptiloSage,
              ),
              home: Scaffold(
                body: PtiloLiveDetailHost(
                  artwork: work,
                  controller: controller,
                  isPhone: false,
                  initialPage: 0,
                  background: const SizedBox.expand(),
                  onClose: () {},
                  onOpenArtwork: (_, {page = 0}) {},
                  onOpenTagSearch: (_) {},
                  onHandoffNovel: ({
                    required novelId,
                    required title,
                    required contentText,
                    authorName,
                    seriesId,
                    seriesTitle,
                  }) async {},
                ),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();
        expect(find.text('短編'), findsOneWidget);
        expect(_button, findsOneWidget);
        await tester.ensureVisible(_button);
        await tester.tap(_button);
        await tester.pump();
        final inputs = transport.params.single['texts']! as List<String>;
        expect(inputs, containsAll(['短編', '作家', '作品タグ', '作品へのコメント', '読者']));
        if (novel) expect(inputs, contains('紹介\n改行'));
        transport.resolve(
          inputs
              .map((text) => text == '短編' ? 'Translated title' : 'T $text')
              .toList(),
        );
        await tester.pumpAndSettle();
        expect(find.text('Translated title'), findsOneWidget);
      },
    );
  }
}

List<Object?> _providers(Map<String, Object?> request) =>
    request['providers']! as List<Object?>;

Future<void> _openEngineMenu(WidgetTester tester, {bool busy = false}) async {
  await tester.tap(
    find.byKey(const ValueKey('ptilo_detail_translation_engine')),
  );
  if (busy) {
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 500));
  } else {
    await tester.pumpAndSettle();
  }
}

Future<void> _chooseEngine(WidgetTester tester, String label) async {
  await _openEngineMenu(tester);
  await tester.tap(find.text(label).last);
  await tester.pumpAndSettle();
}

Widget _surface(
  PtiloCoreClient client, {
  String work = 'original',
  bool bilingual = true,
  bool active = true,
  PtiloSettingsStore? store,
  VenireSecureStore? secureStore,
  List<String> texts = const ['作品', '説明', '', '作品'],
}) => MaterialApp(
  home: Scaffold(
    body: TickerMode(
      enabled: active,
      child: PtiloDetailTranslationScope(
        workKey: work,
        client: client,
        texts: texts,
        settingsStore: store,
        secureStore: secureStore,
        tagTranslations: const {'タグ': 'Tag'},
        tagOrigins: const {'タグ': PtiloTagTranslationOrigin.official()},
        target: 'en',
        bilingual: bilingual,
        child: Builder(
          builder: (context) => Column(
            children: [
              const PtiloDetailTranslateAction(),
              Text(PtiloDetailTranslationScope.display(context, '作品')),
              Text(PtiloDetailTranslationScope.displayTag(context, 'タグ')),
              for (final tag in const ['作品', 'タグ'])
                if (PtiloDetailTranslationScope.originOf(context, tag)
                    case final origin?)
                  PtiloTagOriginBadge(origin: origin, color: Colors.black),
            ],
          ),
        ),
      ),
    ),
  ),
);

final class _Transport implements PtiloCoreTransport {
  final params = <Map<String, Object?>>[];
  Map<String, Object?> saved = {};
  Completer<PtiloBridgeResponse>? _pending;
  @override
  String get transportName => 'test-translation';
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
  ]) {
    if (method == 'settings.set') {
      expect(params['key'], 'ptiloExtensions.detailTranslation');
      saved = (jsonDecode(params['value']! as String) as Map).cast();
      return Future.value(_ok(params));
    }
    if (method == 'settings.export') {
      return Future.value(
        _ok({
          'json': jsonEncode({
            'ptiloExtensions': {'detailTranslation': saved},
          }),
        }),
      );
    }
    if (method == 'settings.get' || method.startsWith('sync.')) {
      return Future.value(_ok({}));
    }
    expect(method, 'translation.translate');
    this.params.add(params);
    final pending = _pending = Completer();
    return pending.future;
  }

  PtiloBridgeResponse _ok(Map<String, Object?> data) => PtiloBridgeResponse(
    id: 'test-translation',
    ok: true,
    result: {'ok': true, 'data': data},
  );

  void resolve(List<String?> texts, {List<int?>? providers}) =>
      _pending!.complete(_ok({'texts': texts, 'providers': ?providers}));
}
