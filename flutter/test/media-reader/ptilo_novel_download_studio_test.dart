import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/reader/ptilo_novel_download_studio.dart';
import 'package:ptilo_flutter/features/reader/ptilo_novel_series_workspace_host.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

Finder key(String name) => find.byKey(ValueKey(name));

Widget app(Widget body) => TranslationProvider(
  child: MaterialApp(
    theme: VenireTheme.build(brightness: Brightness.light),
    home: Scaffold(body: body),
  ),
);

void main() {
  testWidgets('series opens with two cached chapter bodies', (tester) async {
    tester.view.physicalSize = const Size(462, 906);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: _StudioTransport()),
    );
    addTearDown(controller.dispose);
    controller.novelReadCache['novel:2'] = const PtiloNovelRead(
      id: 2,
      title: 'Cached first chapter',
      authorName: 'Author',
      text: 'Body of the first chapter',
      seriesId: 71,
      seriesTitle: 'A series',
    );
    controller.novelReadCache['novel:10'] = const PtiloNovelRead(
      id: 10,
      title: 'Cached last chapter',
      authorName: 'Author',
      text: 'Body of the last chapter',
      seriesId: 71,
      seriesTitle: 'A series',
    );
    await tester.pumpWidget(
      app(
        Builder(
          builder: (context) => FilledButton(
            onPressed: () => showPtiloNovelSeriesWorkspaceSheet(
              context,
              controller: controller,
              seriesId: '71',
              seriesTitle: 'A series',
            ),
            child: const Text('open'),
          ),
        ),
      ),
    );
    await tester.tap(find.text('open'));
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
    expect(key('novel_series_chapter_2'), findsOneWidget);
    expect(key('novel_series_chapter_10'), findsOneWidget);
    expect(controller.novelReadCache.keys, ['novel:2', 'novel:10']);
  });

  testWidgets('series opens complete list and submits original chapter order', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(360, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final transport = _StudioTransport();
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(controller.dispose);
    await tester.pumpWidget(
      app(
        Builder(
          builder: (context) => FilledButton(
            onPressed: () => showPtiloNovelSeriesWorkspaceSheet(
              context,
              controller: controller,
              seriesId: '71',
              seriesTitle: 'A series',
            ),
            child: const Text('open'),
          ),
        ),
      ),
    );
    await tester.tap(find.text('open'));
    await tester.pumpAndSettle();
    await tester.ensureVisible(key('novel_series_download_btn').first);
    await tester.tap(key('novel_series_download_btn').first);
    await tester.pumpAndSettle();
    expect(transport.callsOf('novel.series').single['seriesId'], 71);
    expect(transport.callsOf('novel.merge.sort').single['sortMode'], 'custom');
    expect(key('ptilo_novel_merge_studio_sheet'), findsOneWidget);
    expect(
      tester.widget<ChoiceChip>(key('novel_download_individual')).selected,
      isTrue,
    );
    await tester.tap(key('novel_merge_confirm_btn'));
    await tester.pumpAndSettle();
    final download = transport.callsOf('download.novels').single;
    expect(download['mode'], 'individual');
    expect(download['format'], 'epub');
    expect((download['items'] as List).map((item) => item['id']), ['2', '10']);
    expect(key('ptilo_novel_merge_studio_sheet'), findsNothing);
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'merge submits only checked items and retains local chapter text',
    (tester) async {
      tester.view.physicalSize = const Size(1280, 800);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      final transport = _StudioTransport();
      final client = PtiloCoreClient(transport: transport);
      await tester.pumpWidget(
        app(
          Builder(
            builder: (context) => FilledButton(
              onPressed: () => showPtiloNovelMergeStudioSheet(
                context,
                client: client,
                items: const [
                  PtiloNovelMergeItem(
                    id: '10',
                    title: '第10章',
                    authorName: 'An Author',
                  ),
                  PtiloNovelMergeItem(
                    id: 'novel:2',
                    title: '第2章',
                    authorName: 'An Author',
                    content: 'Known text',
                  ),
                ],
              ),
              child: const Text('open'),
            ),
          ),
        ),
      );
      await tester.tap(find.text('open'));
      await tester.pumpAndSettle();
      expect(
        transport.callsOf('novel.merge.sort').single['sortMode'],
        'smart_auto',
      );
      expect(
        tester.getTopLeft(key('merge_novel_2')).dy,
        lessThan(tester.getTopLeft(key('merge_novel_10')).dy),
      );
      await tester.ensureVisible(key('merge_novel_10'));
      await tester.tap(key('merge_novel_10'));
      await tester.pumpAndSettle();
      await tester.tap(key('novel_merge_confirm_btn'));
      await tester.pumpAndSettle();
      final download = transport.callsOf('download.novels').single;
      expect(download['mode'], 'merge');
      final items = download['items'] as List;
      expect(items.single['id'], '2');
      expect(items.single['content'], 'Known text');
      expect(download['skipFailed'], isTrue);
      expect(download['fastTextOnly'], isTrue);
      expect(download['concurrency'], 3);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'series workspace auto-fetches full chapters beyond single initial chapter and preloads studio',
    (tester) async {
      tester.view.physicalSize = const Size(462, 906);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      final transport = _StudioTransport();
      final controller = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(controller.dispose);
      await tester.pumpWidget(
        app(
          Builder(
            builder: (context) => FilledButton(
              onPressed: () => showPtiloNovelSeriesWorkspaceSheet(
                context,
                controller: controller,
                seriesId: '71',
                seriesTitle: 'A series',
                initialChapters: const [
                  PtiloNovelSeriesChapter(
                    novelId: '2',
                    title: 'First',
                    authorName: 'Author',
                  ),
                ],
              ),
              child: const Text('open'),
            ),
          ),
        ),
      );
      await tester.tap(find.text('open'));
      await tester.pumpAndSettle();
      expect(key('novel_series_chapter_2'), findsOneWidget);
      expect(key('novel_series_chapter_10'), findsOneWidget);
      expect(transport.callsOf('novel.series').length, 1);

      await tester.ensureVisible(key('novel_series_merge_btn').first);
      await tester.tap(key('novel_series_merge_btn').first);
      await tester.pumpAndSettle();
      expect(key('ptilo_novel_merge_studio_sheet'), findsOneWidget);
      expect(transport.callsOf('novel.series').length, 1);
      expect(key('merge_novel_2'), findsOneWidget);
      expect(key('merge_novel_10'), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'cross-series studio supports mergePerSeries mode',
    (tester) async {
      tester.view.physicalSize = const Size(1280, 800);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      final transport = _StudioTransport();
      final client = PtiloCoreClient(transport: transport);
      await tester.pumpWidget(
        app(
          Builder(
            builder: (context) => FilledButton(
              onPressed: () => showPtiloNovelMergeStudioSheet(
                context,
                client: client,
                initialMode: PtiloNovelDownloadMode.mergePerSeries,
                items: const [
                  PtiloNovelMergeItem(
                    id: '2',
                    title: 'S1 Ch1',
                    authorName: 'Author',
                    seriesId: 10,
                    seriesTitle: 'Series 1',
                  ),
                  PtiloNovelMergeItem(
                    id: '10',
                    title: 'S2 Ch1',
                    authorName: 'Author',
                    seriesId: 20,
                    seriesTitle: 'Series 2',
                  ),
                ],
              ),
              child: const Text('open'),
            ),
          ),
        ),
      );
      await tester.tap(find.text('open'));
      await tester.pumpAndSettle();
      expect(key('novel_download_merge_per_series'), findsOneWidget);
      expect(
        tester
            .widget<ChoiceChip>(key('novel_download_merge_per_series'))
            .selected,
        isTrue,
      );
      await tester.tap(key('novel_merge_confirm_btn'));
      await tester.pumpAndSettle();
      final download = transport.callsOf('download.novels').single;
      expect(download['mode'], 'merge_per_series');
      expect(download['skipFailed'], isTrue);
      expect(download['fastTextOnly'], isTrue);
      expect(download['concurrency'], 3);
      expect(tester.takeException(), isNull);
    },
  );
}

class _StudioTransport implements PtiloCoreTransport {
  final calls = <(String, Map<String, Object?>)>[];
  Iterable<Map<String, Object?>> callsOf(String name) =>
      calls.where((record) => record.$1 == name).map((record) => record.$2);

  @override
  bool get isConnected => true;

  @override
  String get transportName => 'rust-frb-studio-fixture';

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add((method, params));
    final Object data = switch (method) {
      'novel.series' => {
        'items': <Map<String, Object?>>[
          {'id': 2, 'title': 'First', 'seriesId': 71},
          {'id': 10, 'title': 'Last', 'seriesId': 71},
        ],
      },
      'novel.merge.sort' => {
        'items': params['sortMode'] == 'custom'
            ? params['items']
            : (params['items'] as List).reversed.toList(),
        'suggestedTitle': 'Example book',
      },
      'download.novels' => {
        'completedCount': (params['items'] as List).length,
        'files': ['/books/one.epub'],
      },
      'tasks.list' => [],
      _ => <String, Object?>{},
    };
    return PtiloBridgeResponse(
      id: '1',
      ok: true,
      result: {'ok': true, 'data': data},
    );
  }
}
