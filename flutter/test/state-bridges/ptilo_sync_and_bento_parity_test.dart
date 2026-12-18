import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));
  testWidgets('PtiloSyncSettingsPane 支持 WebDAV 配置、保存测试、立即同步与 ZIP/JSON 导入', (
    tester,
  ) async {
    await tester.binding.setSurfaceSize(const Size(1280, 900));
    addTearDown(() => tester.binding.setSurfaceSize(null));

    final transport = LoopbackPtiloTransport();
    final client = PtiloCoreClient(transport: transport);
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(() {
      controller.dispose();
      store.dispose();
    });

    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: ThemeData(useMaterial3: true, colorSchemeSeed: Colors.indigo),
          home: VenireViewportScope(
            width: 1280,
            viewportClass: VenireViewportClass.expanded,
            inSwimlane: false,
            child: PtiloSettingsView(
              controller: controller,
              settingsStore: store,
              sidebarExpanded: true,
              onToggleSidebarExpanded: () {},
              initialSection: PtiloSettingSection.backup,
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    // 验证左侧 1:1 Bento 首页主视觉拼图元素存在
    expect(find.byKey(const ValueKey('bento_tile_cards')), findsOneWidget);
    expect(find.byKey(const ValueKey('bento_tile_theme')), findsOneWidget);
    expect(find.text('Aa'), findsOneWidget);

    expect(find.byKey(const ValueKey('backup_live_preview')), findsOneWidget);
    Future<void> stage(String name) async {
      final node = find.byKey(ValueKey('ptilo_stage_node_backup.$name'));
      await tester.ensureVisible(node);
      await tester.tap(node);
      await tester.pumpAndSettle();
    }

    await stage('import');
    expect(
      find.byKey(const ValueKey('ptilo_sync_import_zip_tile')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('ptilo_sync_import_json_file_tile')),
      findsOneWidget,
    );

    // 同步配置与导入现在共用一个舞台。
    await stage('sync');
    final webdavChip = find.byKey(const ValueKey('sync_provider_WEBDAV'));
    await tester.ensureVisible(webdavChip);
    await tester.pumpAndSettle();
    await tester.tap(webdavChip);
    await tester.pumpAndSettle();

    // 输入 WebDAV 地址、用户名、密码并触发保存并测试
    await tester.enterText(
      find.byKey(const ValueKey('sync_webdav_url')),
      'https://dav.jianguoyun.com/dav/',
    );
    const deltaPath = '/Ptilo/ptilo-sync.json.delta';
    await tester.enterText(
      find.byKey(const ValueKey('sync_webdav_path')),
      deltaPath,
    );
    await tester.enterText(
      find.byKey(const ValueKey('sync_webdav_user')),
      'demo@example.com',
    );
    await tester.enterText(
      find.byKey(const ValueKey('sync_webdav_pass')),
      'app-secret-123',
    );
    await tester.pumpAndSettle();

    final testBtn = find.byKey(const ValueKey('sync_test_connection_btn'));
    await tester.ensureVisible(testBtn);
    await tester.pumpAndSettle();
    await tester.tap(testBtn);
    await tester.pumpAndSettle();
    expect(find.textContaining('连接测试通过（WEBDAV）'), findsOneWidget);

    expect((await client.getSyncStatus())['webDavRemotePath'], deltaPath);

    // 触发立即同步
    final syncNow = find.byKey(const ValueKey('sync_now_btn'));
    await tester.ensureVisible(syncNow);
    await tester.pumpAndSettle();
    await tester.tap(syncNow);
    await tester.pumpAndSettle();
    expect(find.textContaining('三路合并成功（WEBDAV）'), findsWidgets);
  });
}
