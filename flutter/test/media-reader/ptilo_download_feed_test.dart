import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_post_card.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_thumbnail.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_downloads_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

final class _DownloadsTransport implements PtiloCoreTransport {
  final writes = <Map<String, Object?>>[];
  final tasks = [
    for (final status in ['downloading', 'completed'])
      <String, Object?>{
        'taskId': 'task-$status',
        'title': 'Work',
        'workId': 101,
        'nativeId': '101',
        'status': status,
        'progress': status == 'completed' ? 1.0 : 0.42,
      },
  ];

  @override
  bool get isConnected => true;
  @override
  String get transportName => 'test-downloads';
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}
  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    if (method == 'feed.layout.set') writes.add(params);
    final data = switch (method) {
      'tasks.list' => tasks,
      'feed.layout.get' when params['destination'] == 'downloads' => {
        'layoutMode': 'stream',
      },
      'download.summarize_queue' => <String, Object?>{
        'running': 1,
        'completed': 1,
        'filteredTaskIds': [
          for (final task in tasks)
            if (params['stateFilter'] == 'all' ||
                params['stateFilter'] == task['status'] ||
                (params['stateFilter'] == 'running' &&
                    task['status'] == 'downloading'))
              task['taskId'],
        ],
      },
      _ => <String, Object?>{},
    };
    return PtiloBridgeResponse(
      id: method,
      ok: true,
      result: {'ok': true, 'data': data},
    );
  }
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));
  final layout = find.byKey(const ValueKey('downloads_layout_btn'));
  final first = find.byKey(const ValueKey('downloads_task_task-downloading'));
  final second = find.byKey(const ValueKey('downloads_task_task-completed'));

  Future<_DownloadsTransport> pumpPage(
    WidgetTester tester,
    double width, {
    ValueChanged<PtiloArtworkItem>? onOpenDetail,
  }) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = Size(width, 890);
    addTearDown(tester.view.resetDevicePixelRatio);
    addTearDown(tester.view.resetPhysicalSize);
    final transport = _DownloadsTransport();
    final client = PtiloCoreClient(transport: transport);
    final c = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(c.dispose);
    addTearDown(store.dispose);
    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: VenireTheme.build(brightness: Brightness.dark),
          home: VenireExpressiveThemeBridge(
            child: PtiloCardSettingsScope(
              store: store,
              child: Scaffold(
                body: PtiloDownloadsView(
                  controller: c,
                  settingsStore: store,
                  onSync: () {},
                  onOpenSearch: () {},
                  onSubmitSearch: (_) {},
                  onOpenQuickReview: () {},
                  onOpenSettings: () {},
                  onOpenDetail: onOpenDetail,
                ),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    return transport;
  }

  test('downloads restores its own persisted mode independently', () async {
    final transport = _DownloadsTransport();
    final c = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(c.dispose);
    await c.hydrateFromBackend().timeout(const Duration(seconds: 15));
    expect(c.layoutModeFor('downloads'), PtiloFeedLayoutMode.stream);
    expect(c.layoutModeFor('library'), PtiloFeedLayoutMode.masonry);
    expect(transport.writes, isEmpty);
  });

  Future<void> closeTaskMenu(WidgetTester tester) async {
    final entry = find.text(t.ptilo.download_center_delete_record);
    Navigator.of(tester.element(entry)).pop();
    await tester.pumpAndSettle();
    expect(entry, findsNothing);
  }

  testWidgets(
    'merged social feed keeps local previews and task actions separate',
    (tester) async {
      await pumpPage(tester, 400);
      final page = tester.widget<PtiloDownloadsView>(
        find.byType(PtiloDownloadsView),
      );
      await page.settingsStore!.setValue('cards.mergeSingleImagePosts', true);
      await tester.tap(layout);
      await tester.pumpAndSettle();
      expect(find.byType(PtiloCompactSocialPostTile), findsNWidgets(2));
      expect(find.byType(PtiloDownloadThumbnail), findsNWidgets(2));
      await tester.longPress(
        find.descendant(
          of: second,
          matching: find.byType(PtiloDownloadThumbnail),
        ),
      );
      await tester.pumpAndSettle();
      expect(find.text(t.ptilo.download_center_delete_record), findsOneWidget);
      expect(find.text(t.ptilo.x_video_pause), findsNothing);
      await closeTaskMenu(tester);
      expect(tester.takeException(), isNull);
    },
  );

  for (final width in [360.0, 400.0, 1040.0]) {
    testWidgets(
      'downloads $width uses the workspace switch and standard cards once per task',
      (tester) async {
        final transport = await pumpPage(tester, width);
        final row = find.byType(PtiloUnifiedControlRow<int>);
        expect(
          find.descendant(of: row, matching: layout).hitTestable(),
          findsOneWidget,
        );
        final actions = tester
            .widget<PtiloUnifiedControlRow<int>>(row)
            .actionSpecs;
        expect(actions.first.id, 'layout');
        expect(actions.map((a) => a.id), isNot(contains('viewMode')));
        expect(first, findsOneWidget);
        expect(second, findsOneWidget);
        expect(find.byType(PtiloOverlayArtworkCard), findsNWidgets(2));
        expect(find.byType(PtiloDownloadThumbnail), findsNWidgets(2));
        expect(find.text('42%'), findsOneWidget);
        await tester.tap(layout);
        await tester.pumpAndSettle();
        expect(find.byType(PtiloOverlayArtworkCard), findsNothing);
        expect(find.byType(PtiloSocialIllustPost), findsNWidgets(2));
        expect(find.byType(PtiloDownloadThumbnail), findsNWidgets(2));
        expect(tester.widget<PtiloSocialIllustPost>(first).artwork.id, '101');
        expect(tester.widget<PtiloSocialIllustPost>(second).artwork.id, '101');
        await tester.tap(layout);
        await tester.pumpAndSettle();
        expect(find.byType(PtiloOverlayArtworkCard), findsNWidgets(2));
        expect(find.byType(PtiloSocialIllustPost), findsNothing);
        expect(transport.writes, [
          {
            'destination': 'downloads',
            'layoutMode': PtiloFeedLayoutMode.stream.name,
          },
          {
            'destination': 'downloads',
            'layoutMode': PtiloFeedLayoutMode.masonry.name,
          },
        ]);
        expect(tester.takeException(), isNull);
      },
    );
  }

  testWidgets('long press opens the shared density panel without switching', (
    tester,
  ) async {
    final transport = await pumpPage(tester, 360);
    await tester.longPress(layout);
    await tester.pumpAndSettle();
    final panel = tester.widget<PtiloFeedDensityPanel>(
      find.byType(PtiloFeedDensityPanel),
    );
    expect(panel.destination, 'downloads');
    expect(panel.showTimeline, isFalse);
    expect(transport.writes, isEmpty);
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'filter survives the switch and previews still open task details',
    (tester) async {
      PtiloArtworkItem? opened;
      await pumpPage(tester, 400, onOpenDetail: (art) => opened = art);
      final row = tester.widget<PtiloUnifiedControlRow<int>>(
        find.byType(PtiloUnifiedControlRow<int>),
      );
      row.onTabChanged!(2);
      await tester.pumpAndSettle();
      await tester.tap(layout);
      await tester.pumpAndSettle();
      expect(first, findsNothing);
      expect(second, findsOneWidget);
      await tester.tap(find.byType(PtiloDownloadThumbnail));
      await tester.pumpAndSettle();
      expect(opened?.id, '101');
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets('long press on an active download opens its task menu', (
    tester,
  ) async {
    await pumpPage(tester, 400);
    await tester.longPress(
      find.descendant(of: first, matching: find.byType(PtiloDownloadThumbnail)),
    );
    await tester.pumpAndSettle();
    expect(find.text(t.ptilo.x_video_pause), findsOneWidget);
    expect(find.text(t.ptilo.download_center_delete_record), findsOneWidget);
    await closeTaskMenu(tester);
    expect(tester.takeException(), isNull);
  });
}
