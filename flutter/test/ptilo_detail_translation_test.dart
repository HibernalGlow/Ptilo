import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart' as app;
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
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
  testWidgets('bilingual display, source tags, and reopen from cache', (
    tester,
  ) async {
    final transport = _Transport();
    await tester.pumpWidget(_surface(PtiloCoreClient(transport: transport)));
    expect(find.text('作品'), findsOneWidget);
    // Pixiv 官方 translated_name 默认展示，无需点翻译。
    expect(find.text('タグ / Tag'), findsOneWidget);
    await tester.tap(_button);
    await tester.pump();
    expect(transport.params.single['texts'], ['作品', '説明']);
    expect(transport.params.single['provider'], 'google');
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
      expect(transport.params.single, containsPair('provider', 'local_model'));
      expect(
        transport.params.single,
        containsPair('baseUrl', 'http://127.0.0.1:11434/v1'),
      );
      expect(transport.params.single, containsPair('model', 'test-model'));
      transport.resolve(['Work', 'Description']);
      await tester.pumpAndSettle();
      expect(find.text('作品\nWork'), findsOneWidget);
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
    await _chooseEngine(tester, _strings.indexTranslate);
    expect(transport.params.last, {
      'target': 'en',
      'texts': ['作品', '説明'],
      'provider': 'index_translate',
      'enableThinking': false,
    });
    transport.resolve(['Index work', 'Index description']);
    await tester.pumpAndSettle();
    expect(find.text('作品\nIndex work'), findsOneWidget);
  });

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
      expect(transport.params.single, containsPair('provider', provider));
      expect(transport.params.single, containsPair(account, accountValue));
      expect(transport.params.single, containsPair(secretField, 'test-key'));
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

Future<void> _chooseEngine(WidgetTester tester, String label) async {
  await tester.tap(
    find.byKey(const ValueKey('ptilo_detail_translation_engine')),
  );
  await tester.pumpAndSettle();
  await tester.tap(find.text(label).last);
  // An Index request starts immediately and animates until it completes.
  await tester.pump();
  if (label != _strings.indexTranslate) await tester.pumpAndSettle();
}

Widget _surface(
  PtiloCoreClient client, {
  String work = 'original',
  bool bilingual = true,
}) => MaterialApp(
  home: Scaffold(
    body: PtiloDetailTranslationScope(
      workKey: work,
      client: client,
      texts: const ['作品', '説明', '', '作品'],
      tagTranslations: const {'タグ': 'Tag'},
      target: 'en',
      bilingual: bilingual,
      child: Builder(
        builder: (context) => Column(
          children: [
            const PtiloDetailTranslateAction(),
            Text(PtiloDetailTranslationScope.display(context, '作品')),
            Text(PtiloDetailTranslationScope.displayTag(context, 'タグ')),
          ],
        ),
      ),
    ),
  ),
);

final class _Transport implements PtiloCoreTransport {
  final params = <Map<String, Object?>>[];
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
    expect(method, 'translation.translate');
    this.params.add(params);
    final pending = _pending = Completer();
    return pending.future;
  }

  void resolve(List<String> texts) => _pending!.complete(
    PtiloBridgeResponse(
      id: 'translation',
      ok: true,
      result: {
        'ok': true,
        'data': {'texts': texts},
      },
    ),
  );
}
