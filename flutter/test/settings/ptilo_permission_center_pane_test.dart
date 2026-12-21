import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/settings/ptilo_permission_center_pane.dart';

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets('PtiloPermissionCenterPane 展示权限状态并支持主动申请 All Files Access', (
    tester,
  ) async {
    final requested = <String>[];
    var allFilesGranted = false;

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: PtiloPermissionCenterPane(
            isAndroidOverride: true,
            statusLoader: () async => <String, dynamic>{
              'platform': 'android',
              'freyaRoot': '/storage/emulated/0/.freya',
              'allFilesAccess': allFilesGranted,
              'storage': false,
              'notifications': true,
              'batteryOptimization': false,
              'installPackages': true,
            },
            permissionRequester: (permission) async {
              requested.add(permission);
              if (permission == 'allFilesAccess') {
                allFilesGranted = true;
              }
              return true;
            },
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(
      find.byKey(const ValueKey('settings_pane_permissions')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('ptilo_permission_btn_allFilesAccess')),
      findsOneWidget,
    );

    // 主动点击申请 All Files Access
    await tester.tap(
      find.byKey(const ValueKey('ptilo_permission_btn_allFilesAccess')),
    );
    await tester.pumpAndSettle();
    expect(requested, ['allFilesAccess']);

    // 模拟返回后刷新状态，验证权限状态同步更新
    await tester.tap(
      find.byKey(const ValueKey('ptilo_permission_refresh_btn')),
    );
    await tester.pumpAndSettle();
    expect(find.text('Android 权限状态总览（已授予 3/5）'), findsOneWidget);
    // 权限明细直接可视化展示，不再需要点击折叠节点展开底部抽屉
    expect(find.text('所有文件访问权限 (All Files Access)'), findsOneWidget);
    expect(find.byKey(const ValueKey('ptilo_stage_detail_permissions.storage')), findsNothing);
    await tester.pump(const Duration(seconds: 3));
    await tester.pumpAndSettle();
  });
}
