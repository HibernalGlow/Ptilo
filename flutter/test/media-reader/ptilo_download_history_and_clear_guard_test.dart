import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_center_tools.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_downloads_view.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_batch_actions.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/workspace/ptilo_bulk_download_manager.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

final class _HistoryFakeTransport implements PtiloCoreTransport {
  final List<(String, Map<String, Object?>)> calls = [];
  final List<Map<String, Object?>> tasks = [
    {
      'taskId': 'danbooru:101',
      'canonicalKey': 'danbooru:101',
      'sourceId': 'danbooru',
      'sourceDisplayName': 'Danbooru',
      'nativeId': '101',
      'workId': 101,
      'title': 'Moonlight',
      'mediaUrl': 'https://cdn.example.test/101.png',
      'destFilePath': '/tmp/ptilo_test_missing_101.png',
      'outputPath': '/tmp/ptilo_test_missing_101.png',
      'state': 'COMPLETED',
      'status': 'completed',
      'downloadedBytes': 2048,
      'totalBytes': 2048,
      'progress': 1.0,
      'updatedAt': 1766000000000,
    },
    {
      'taskId': 'danbooru:102',
      'canonicalKey': 'danbooru:102',
      'sourceId': 'danbooru',
      'sourceDisplayName': 'Danbooru',
      'nativeId': '102',
      'workId': 102,
      'title': 'Cancelled Work',
      'mediaUrl': 'https://cdn.example.test/102.png',
      'destFilePath': '/tmp/ptilo_test_missing_102.png',
      'outputPath': '/tmp/ptilo_test_missing_102.png',
      'state': 'CANCELLED',
      'status': 'cancelled',
      'downloadedBytes': 0,
      'totalBytes': 0,
      'progress': 0.0,
      'updatedAt': 1766000100000,
    },
  ];
  final List<Map<String, Object?>> history = [
    {
      'taskId': 'pixiv:501',
      'canonicalKey': 'pixiv:501',
      'sourceId': 'pixiv',
      'sourceDisplayName': 'Pixiv',
      'nativeId': '501',
      'workId': 501,
      'title': 'Existing Sunset',
      'mediaUrl': 'https://i.pximg.net/501.jpg',
      'destFilePath': '/tmp/existing_501.jpg',
      'outputPath': '/tmp/existing_501.jpg',
      'lastState': 'COMPLETED',
      'status': 'completed',
      'downloadedBytes': 4096,
      'totalBytes': 4096,
      'downloadCount': 2,
      'firstDownloadedAt': 1765900000000,
      'lastDownloadedAt': 1766000200000,
      'clearedFromQueueAt': 1766000250000,
      'fileExists': true,
    },
    {
      'taskId': 'danbooru:602',
      'canonicalKey': 'danbooru:602',
      'sourceId': 'danbooru',
      'sourceDisplayName': 'Danbooru',
      'nativeId': '602',
      'workId': 602,
      'title': 'Removed Star',
      'mediaUrl': 'https://cdn.example.test/602.png',
      'destFilePath': '/tmp/missing_602.png',
      'outputPath': '/tmp/missing_602.png',
      'lastState': 'COMPLETED',
      'status': 'completed',
      'downloadedBytes': 1024,
      'totalBytes': 1024,
      'downloadCount': 1,
      'firstDownloadedAt': 1765900000000,
      'lastDownloadedAt': 1766000300000,
      'clearedFromQueueAt': 1766000350000,
      'fileExists': false,
    },
  ];

  @override
  bool get isConnected => true;
  @override
  String get transportName => 'test-history';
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
    Object? data = <String, Object?>{};
    switch (method) {
      case 'tasks.list':
        data = List<Map<String, Object?>>.from(tasks);
      case 'booru_download.list':
        data = {'count': tasks.length, 'items': List<Map<String, Object?>>.from(tasks)};
      case 'tasks.clear_completed':
      case 'booru_download.clear_completed':
        final completed = tasks.where((t) => t['status'] == 'completed').toList();
        for (final t in completed) {
          history.insert(0, {
            'taskId': t['taskId'],
            'canonicalKey': t['taskId'],
            'sourceId': t['sourceId'],
            'sourceDisplayName': t['sourceDisplayName'],
            'nativeId': t['nativeId'],
            'workId': t['workId'],
            'title': t['title'],
            'mediaUrl': t['mediaUrl'],
            'destFilePath': t['destFilePath'],
            'outputPath': t['destFilePath'],
            'lastState': 'COMPLETED',
            'status': 'completed',
            'downloadedBytes': t['downloadedBytes'],
            'totalBytes': t['totalBytes'],
            'downloadCount': 1,
            'firstDownloadedAt': t['updatedAt'],
            'lastDownloadedAt': t['updatedAt'],
            'clearedFromQueueAt': 1766000999000,
            'fileExists': false,
          });
        }
        tasks.removeWhere((t) => t['status'] == 'completed');
        data = {'removedCount': completed.length};
      case 'tasks.history.list':
        final existing = history.where((h) => h['fileExists'] == true).length;
        final missing = history.where((h) => h['fileExists'] != true).length;
        data = {
          'items': List<Map<String, Object?>>.from(history),
          'totalCount': history.length,
          'existingCount': existing,
          'missingCount': missing,
        };
      case 'tasks.history.clear':
        final count = history.length;
        history.clear();
        data = {'removedCount': count};
      case 'tasks.history.delete':
        history.removeWhere((h) => h['taskId'] == params['taskId']);
        data = {'taskId': params['taskId'], 'deleted': true};
      case 'booru_download.enqueue':
        data = {
          'added': true,
          'task': {
            'canonicalKey': params['canonicalKey'],
            'destFilePath': '/tmp/redownloaded.png',
          },
        };
      case 'booru_download.execute_one':
        data = {'state': 'COMPLETED', 'destFilePath': '/tmp/redownloaded.png'};
      case 'download.default_dir':
        data = {'path': ''};
      case 'download.summarize_queue':
        data = {
          'running': 0,
          'completed': tasks.where((t) => t['status'] == 'completed').length,
          'failed': tasks.where((t) => t['status'] == 'failed' || t['status'] == 'cancelled').length,
          'filteredTaskIds': [for (final t in tasks) t['taskId']],
        };
      default:
        data = <String, Object?>{};
    }
    return PtiloBridgeResponse(
      id: method,
      ok: true,
      result: {'ok': true, 'data': data},
    );
  }
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  Future<_HistoryFakeTransport> pumpDownloads(
    WidgetTester tester,
    double width, {
    _HistoryFakeTransport? transport,
  }) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = Size(width, 890);
    addTearDown(tester.view.resetDevicePixelRatio);
    addTearDown(tester.view.resetPhysicalSize);
    final tpt = transport ?? _HistoryFakeTransport();
    final client = PtiloCoreClient(transport: tpt);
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
                ),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    return tpt;
  }

  testWidgets('清理已完成需二次确认：取消不调用接口，确认后归档并保留已取消任务', (tester) async {
    final transport = await pumpDownloads(tester, 1040);
    await tester.tap(find.text('全部站点'));
    await tester.pumpAndSettle();
    final row = tester.widget<PtiloUnifiedControlRow<int>>(
      find.byType(PtiloUnifiedControlRow<int>),
    );
    final clearSpec = row.actionSpecs.firstWhere((s) => s.id == 'clearCompleted');
    clearSpec.onPressed!();
    await tester.pumpAndSettle();

    expect(
      find.text(t.ptilo.download_center_clear_completed_confirm_title),
      findsOneWidget,
    );
    await tester.tap(find.byKey(const ValueKey('ptilo_download_cancel_clear_completed')));
    await tester.pumpAndSettle();
    expect(transport.calls.any((c) => c.$1 == 'tasks.clear_completed'), isFalse);
    expect(transport.tasks.length, 2);

    clearSpec.onPressed!();
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('ptilo_download_confirm_clear_completed')));
    await tester.pumpAndSettle();
    expect(transport.calls.any((c) => c.$1 == 'tasks.clear_completed'), isTrue);
    expect(transport.tasks.map((e) => e['taskId']), ['danbooru:102']);
    expect(transport.history.any((e) => e['taskId'] == 'danbooru:101'), isTrue);
    expect(tester.takeException(), isNull);
  });

  for (final width in [360.0, 400.0, 1040.0]) {
    testWidgets('下载记录视图在 ${width}dp 无溢出，支持筛选、重下与清空确认', (tester) async {
      final transport = await pumpDownloads(tester, width);
      await tester.tap(find.text('全部站点'));
      await tester.pumpAndSettle();
      final row = tester.widget<PtiloUnifiedControlRow<int>>(
        find.byType(PtiloUnifiedControlRow<int>),
      );
      row.onTabChanged!(4);
      await tester.pumpAndSettle();

      expect(find.text('Existing Sunset'), findsOneWidget);
      expect(find.text('Removed Star'), findsOneWidget);
      expect(find.text(t.ptilo.download_history_status_exists), findsOneWidget);
      expect(find.text(t.ptilo.download_history_status_missing), findsOneWidget);

      await tester.enterText(
        find.byKey(const ValueKey('downloads_history_search_field')),
        'Removed',
      );
      await tester.pumpAndSettle();
      expect(find.text('Existing Sunset'), findsNothing);
      expect(find.text('Removed Star'), findsOneWidget);

      await tester.tap(find.byKey(const ValueKey('downloads_history_redownload_danbooru:602')));
      await tester.runAsync(() => Future<void>.delayed(const Duration(milliseconds: 50)));
      await tester.pumpAndSettle();
      final enqueueCalls = transport.calls.where((c) => c.$1 == 'booru_download.enqueue');
      expect(enqueueCalls, isNotEmpty);
      expect(enqueueCalls.last.$2['forceRedownload'], isTrue);

      await tester.tap(find.byKey(const ValueKey('downloads_history_clear_btn')));
      await tester.pumpAndSettle();
      expect(find.text(t.ptilo.download_history_clear_confirm_title), findsOneWidget);
      await tester.tap(find.text(t.ptilo.download_center_cancel));
      await tester.pumpAndSettle();
      expect(transport.calls.any((c) => c.$1 == 'tasks.history.clear'), isFalse);
      expect(tester.takeException(), isNull);
    });
  }

  testWidgets('队列为空时显示直达下载记录快捷入口', (tester) async {
    final transport = _HistoryFakeTransport()..tasks.clear();
    await pumpDownloads(tester, 400, transport: transport);
    final shortcut = find.byKey(const ValueKey('downloads_empty_open_history_btn'));
    expect(shortcut, findsOneWidget);
    await tester.tap(shortcut);
    await tester.pumpAndSettle();
    expect(find.text('Existing Sunset'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('旧版工具栏与批量管理器清理已完成均需二次确认', (tester) async {
    final transport = _HistoryFakeTransport();
    final client = PtiloCoreClient(transport: transport);
    final c = PtiloWorkspaceController(client: client);
    c.downloadTasks = await client.listDownloadTasks();
    addTearDown(c.dispose);

    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: VenireTheme.build(brightness: Brightness.dark),
          home: Scaffold(
            body: PtiloDownloadCenterToolbar(
              controller: c,
              labels: ptiloDownloadCenterLabels(),
              filter: PtiloDownloadStatusGroup.all,
              onFilterChanged: (_) {},
              grouping: PtiloDownloadGrouping.none,
              onGroupingChanged: (_) {},
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byType(IconButton));
    await tester.pumpAndSettle();
    await tester.tap(find.text(t.ptilo.download_center_clear_completed));
    await tester.pumpAndSettle();
    expect(find.text(t.ptilo.download_center_clear_completed_confirm_title), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('ptilo_download_cancel_clear_completed')));
    await tester.pumpAndSettle();
    expect(transport.calls.any((e) => e.$1 == 'tasks.clear_completed'), isFalse);

    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: VenireTheme.build(brightness: Brightness.dark),
          home: Scaffold(
            body: PtiloBulkDownloadManagerPanel(
              controller: c,
              isSheet: true,
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.runAsync(() => Future<void>.delayed(const Duration(milliseconds: 50)));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('ptilo_bulk_tab_queue')));
    await tester.pumpAndSettle();
    final clearBtn = find.byKey(const ValueKey('ptilo_bulk_clear_completed_btn'));
    expect(clearBtn, findsOneWidget);
    expect(tester.widget<ButtonStyleButton>(clearBtn).onPressed, isNotNull);
    await tester.tap(clearBtn);
    await tester.pumpAndSettle();
    expect(find.text(t.ptilo.download_center_clear_completed_confirm_title), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('ptilo_download_cancel_clear_completed')));
    await tester.pumpAndSettle();
    expect(
      transport.calls.any((e) => e.$1 == 'booru_download.clear_completed'),
      isFalse,
    );
    expect(tester.takeException(), isNull);
  });
}
