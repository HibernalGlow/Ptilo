import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_locale_host.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feature_dialogs.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_panes_system.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_topic_dialogs.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

class _BackupTransport implements PtiloCoreTransport {
  static const sample = '{"ui":{"theme":"dark"}}';
  final calls = <({String method, Map<String, Object?> params})>[];
  final _delegate = LoopbackPtiloTransport();

  @override
  String get transportName => _delegate.transportName;
  @override
  bool get isConnected => _delegate.isConnected;
  @override
  Future<void> connect() => _delegate.connect();
  @override
  Future<void> disconnect() => _delegate.disconnect();

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add((method: method, params: Map.of(params)));
    return switch (method) {
      'settings.export' => const PtiloBridgeResponse(
        id: 'export',
        ok: true,
        result: {
          'data': {'json': sample},
        },
      ),
      'settings.import' => const PtiloBridgeResponse(
        id: 'import',
        ok: true,
        result: {'data': <String, Object?>{}},
      ),
      _ => _delegate.invoke(method, params),
    };
  }
}

void _viewport(WidgetTester tester, Size size) {
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = size;
  addTearDown(tester.view.reset);
}

Widget _host(Widget child) => TranslationProvider(
  child: MaterialApp(
    theme: VenireTheme.build(brightness: Brightness.light)
        .copyWith(splashFactory: InkRipple.splashFactory),
    home: Scaffold(body: child),
  ),
);

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets('390dp 备份恢复：双动作可命中，备份与有效导入跨 RPC 边界', (tester) async {
    _viewport(tester, const Size(390, 844));
    final transport = _BackupTransport();
    final store = PtiloSettingsStore(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(store.dispose);
    await tester.pumpWidget(
      _host(PtiloBackupRestorePane(settingsStore: store)),
    );
    await tester.pumpAndSettle();
    const exportKey = ValueKey('backup_restore_export_btn');
    const importKey = ValueKey('backup_restore_import_btn');
    const inputKey = ValueKey('backup_restore_json_input');
    final export = find.byKey(exportKey);
    final import = find.byKey(importKey);
    final input = find.byKey(inputKey);

    expect(tester.takeException(), isNull);
    await tester.ensureVisible(export);
    await tester.tap(export);
    await tester.pumpAndSettle();
    expect(
      tester.widget<TextField>(input).controller?.text,
      _BackupTransport.sample,
    );
    await tester.ensureVisible(import);
    await tester.tap(import);
    await tester.pumpAndSettle();
    expect(transport.calls.map((call) => call.method), [
      'settings.export',
      'settings.import',
      'settings.export',
    ]);
    expect(transport.calls[1].params, {'json': _BackupTransport.sample});

    await tester.enterText(input, 'not json');
    await tester.pumpAndSettle();
    await tester.testTextInput.receiveAction(TextInputAction.done);
    await tester.ensureVisible(import);
    await tester.tap(import);
    await tester.pumpAndSettle();
    expect(
      transport.calls.where((call) => call.method == 'settings.import'),
      hasLength(1),
    );
    expect(tester.takeException(), isNull);
  });

  testWidgets('390dp 设置真实搜索导航：17 分区逐一进入并正常返回', (tester) async {
    const size = Size(390, 844);
    _viewport(tester, size);
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);
    await tester.pumpWidget(
      _host(
        VenireViewportScope(
          width: size.width,
          viewportClass: VenireViewportClass.compact,
          inSwimlane: false,
          child: PtiloSettingsView(
            controller: controller,
            settingsStore: store,
            sidebarExpanded: false,
            onToggleSidebarExpanded: () {},
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(PtiloSettingSection.values, hasLength(18));
    final field = find.descendant(
      of: find.byKey(const ValueKey('ptilo_settings_search_input')),
      matching: find.byType(TextField),
    );
    for (final section in PtiloSettingSection.values) {
      final query = kPtiloSettingSearchIndex
          .firstWhere((entry) => entry.section == section)
          .title;
      final hits = kPtiloSettingSearchIndex
          .where((entry) => entry.matches(query))
          .toList();
      final idx = hits.indexWhere((hit) => hit.section == section);
      expect(idx, greaterThanOrEqualTo(0), reason: section.name);
      await tester.enterText(field, query);
      await tester.pumpAndSettle();
      await tester.tap(
        find.byKey(ValueKey('settings_search_hit_${section.name}_$idx')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(ValueKey('settings_pane_${section.name}')),
        findsOneWidget,
      );
      expect(tester.takeException(), isNull, reason: section.name);
      final back = find.byIcon(Icons.arrow_back_rounded);
      expect(back, findsWidgets, reason: section.name);
      await tester.tap(back.first);
      await tester.pumpAndSettle();
      expect(field, findsOneWidget, reason: section.name);
    }
  });

  testWidgets('排行榜日期弹窗：取消不回传，确认以注入时钟为默认日期', (tester) async {
    _viewport(tester, const Size(390, 844));
    late BuildContext hostContext;
    await tester.pumpWidget(
      _host(
        Builder(
          builder: (context) {
            hostContext = context;
            return const SizedBox.expand();
          },
        ),
      ),
    );
    final dates = <String>[];
    final cancelled = showPtiloRankingDatePickerDialog(
      hostContext,
      clock: () => DateTime(2026, 12, 6, 14),
      onDateSelected: dates.add,
    );
    await tester.pumpAndSettle();
    final dialog = find.byKey(
      const ValueKey('ptilo_ranking_date_picker_dialog'),
    );
    await tester.tap(
      find.descendant(of: dialog, matching: find.text(t.ptilo.cancel)),
    );
    await tester.pumpAndSettle();
    expect(await cancelled, isNull);
    expect(dates, isEmpty);

    final accepted = showPtiloRankingDatePickerDialog(
      hostContext,
      clock: () => DateTime(2026, 12, 6, 14),
      onDateSelected: dates.add,
    );
    await tester.pumpAndSettle();
    await tester.tap(
      find.descendant(of: dialog, matching: find.byType(FilledButton)).last,
    );
    await tester.pumpAndSettle();
    expect(await accepted, '2026-12-06');
    expect(dates, ['2026-12-06']);
  });

  testWidgets('语言抽屉只提供中英：选中后写 settings.set 并更新根宿主作用域', (tester) async {
    _viewport(tester, const Size(390, 844));
    final transport = _BackupTransport();
    final store = PtiloSettingsStore(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(store.dispose);
    addTearDown(() => LocaleSettings.setLocale(AppLocale.zhCn));
    late BuildContext routeContext;
    late Locale appLocale;
    await tester.pumpWidget(
      PtiloLocaleHost(
        builder: (context, locale) {
          appLocale = locale;
          return MaterialApp(
            home: Builder(
              builder: (context) {
                routeContext = context;
                return Scaffold(body: Text(context.t.ptilo.settings));
              },
            ),
          );
        },
      ),
    );
    await tester.pumpAndSettle();
    final picker = showPtiloLocaleBottomSheet(routeContext, store);
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_locale_choice_ja_JP')),
      findsNothing,
    );
    await tester.tap(find.byKey(const ValueKey('ptilo_locale_choice_en_US')));
    await tester.pumpAndSettle();
    await picker;
    expect(appLocale, AppLocale.enUs.flutterLocale);
    expect(
      find.text(AppLocale.enUs.translations.ptilo.settings),
      findsOneWidget,
    );
    expect(
      transport.calls
          .where((call) => call.method == 'settings.set')
          .single
          .params,
      {'key': 'ui.language', 'value': 'en'},
    );
  });

  final installed = Platform.environment['VENIRE_PTILO_TEST_DAEMON'];
  test(
    '隔离 Kotlin JVM 真后端：设置写入、重启读回与备份导入',
    () async {
      final dir = await Directory.systemTemp.createTemp(
        'venire-ptilo-settings-',
      );
      final transport = PtiloNdjsonDaemonTransport(
        executable: installed!,
        arguments: [],
        environment: {'JAVA_TOOL_OPTIONS': '-Duser.home=${dir.path}'},
      );
      addTearDown(() async {
        await transport.disconnect();
        await dir.delete(recursive: true);
      });
      final client = PtiloCoreClient(transport: transport);
      final store = PtiloSettingsStore(client: client);
      addTearDown(store.dispose);
      await store.hydrate();
      await store.setValue('download.concurrent', 5);
      expect(await client.getSetting('download.concurrent'), '5');
      expect(
        await store.updateAppearance(
          preset: VenirePalettePreset.sakuraClay,
          mode: ThemeMode.system,
          amoledBlack: true,
        ),
        isTrue,
        reason: store.lastError,
      );
      await transport.disconnect();
      expect(await client.getSetting('download.concurrent'), '5');
      expect(await loadSavedPtiloAppearance(client: client), (
        preset: VenirePalettePreset.sakuraClay,
        themeMode: ThemeMode.system,
        amoledBlack: true,
        themePackId: ExpressiveThemePack.packId,
        useDynamicColor: true,
        motionTier: VenireMotionTier.rich,
      ));
      final backup = await store.exportFullJson();
      await store.setValue('download.concurrent', 4);
      expect(await client.getSetting('download.concurrent'), '4');
      expect(await store.importFullJson(backup), isTrue);
      expect(await client.getSetting('download.concurrent'), '5');
    },
    skip: installed == null
        ? 'Set VENIRE_PTILO_TEST_DAEMON to the installed JVM bridge'
        : false,
  );
}
