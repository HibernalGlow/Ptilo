import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_flutter/features/downloads/ptilo_download_batch_actions.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_center_tools.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

final class _NullTransport implements PtiloCoreTransport {
  @override
  bool get isConnected => true;
  @override
  String get transportName => 'test-null';
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}
  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async => PtiloBridgeResponse(
    id: method,
    ok: true,
    result: const {'ok': true, 'data': <String, Object?>{}},
  );
}

PtiloDownloadTaskSummary _task(String id, String status) =>
    PtiloDownloadTaskSummary(
      taskId: id,
      title: 'Work $id',
      workId: 1,
      status: status,
      outputPath: '/tmp/ptilo_test_not_exist/$id.jpg',
    );

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  PtiloWorkspaceController makeController() {
    final c = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: _NullTransport()),
    );
    c.downloadTasks = [
      _task('1', 'downloading'),
      _task('2', 'queued'),
      _task('3', 'paused'),
      _task('4', 'failed'),
      _task('5', 'completed'),
    ];
    return c;
  }

  testWidgets('工具栏在 360dp 宽度下不溢出且显示速度胶囊', (tester) async {
    tester.view.physicalSize = const Size(360, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final c = makeController();
    addTearDown(c.dispose);
    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          home: Scaffold(
            body: SingleChildScrollView(
              child: PtiloDownloadCenterToolbar(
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
      ),
    );
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
    expect(find.byKey(const ValueKey('ptilo_download_speed_chip')), findsOneWidget);
    expect(find.byType(FilterChip), findsNWidgets(5));
  });

  testWidgets('删除记录和文件需二次确认，取消后记录保留', (tester) async {
    final c = makeController();
    addTearDown(c.dispose);
    final task = c.downloadTasks.last;
    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          home: Builder(
            builder: (context) => Scaffold(
              body: Center(
                child: TextButton(
                  onPressed: () => showPtiloDownloadTaskMenu(
                    context,
                    controller: c,
                    task: task,
                    labels: ptiloDownloadCenterLabels(),
                  ),
                  child: const Text('menu'),
                ),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.tap(find.text('menu'));
    await tester.pumpAndSettle();
    await tester.tap(find.text(t.ptilo.download_center_delete_with_files));
    await tester.pumpAndSettle();
    expect(find.text(t.ptilo.download_center_delete_confirm_title), findsOneWidget);
    await tester.tap(find.text(t.ptilo.download_center_cancel));
    await tester.pumpAndSettle();
    expect(c.downloadTasks.any((x) => x.taskId == task.taskId), isTrue);
  });
}
