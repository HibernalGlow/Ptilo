import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_storage_panel.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_downloads_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_panes_system.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

Future<void> _loadFonts() async {
  final cjkFile = File('/System/Library/Fonts/Hiragino Sans GB.ttc');
  if (cjkFile.existsSync()) {
    final loader = FontLoader('VenireGoldenCJK')
      ..addFont(
        Future<ByteData>.value(
          ByteData.sublistView(cjkFile.readAsBytesSync()),
        ),
      );
    await loader.load();
  }
  for (final candidate in [
    '/Volumes/VenireBuild/flutter-main/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
    '/opt/homebrew/share/flutter/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
  ]) {
    final iconFile = File(candidate);
    if (iconFile.existsSync()) {
      final loader = FontLoader('MaterialIcons')
        ..addFont(
          Future<ByteData>.value(
            ByteData.sublistView(iconFile.readAsBytesSync()),
          ),
        );
      await loader.load();
      break;
    }
  }
}

ThemeData _buildTheme(Brightness brightness) {
  final base = VenireTheme.build(
    brightness: brightness,
    preset: VenirePalettePreset.ptiloSage,
  );
  return base.copyWith(
    textTheme: base.textTheme.apply(fontFamily: 'VenireGoldenCJK'),
    primaryTextTheme: base.primaryTextTheme.apply(fontFamily: 'VenireGoldenCJK'),
  );
}

final class _VisualDownloadTransport implements PtiloCoreTransport {
  final tasks = <Map<String, Object?>>[
    {
      'taskId': 'task-1',
      'title': '晨曦海平面 · 原画合集',
      'workId': 101,
      'nativeId': '101',
      'status': 'downloading',
      'progress': 0.42,
      'totalBytes': 4200000,
      'downloadedBytes': 1764000,
      'outputPath': '/storage/emulated/0/Download/Freya/ptilo/101_p0.png',
    },
    {
      'taskId': 'task-2',
      'title': '翡翠林间',
      'workId': 102,
      'nativeId': '102',
      'status': 'completed',
      'progress': 1.0,
      'totalBytes': 3100000,
      'downloadedBytes': 3100000,
      'outputPath': '/storage/emulated/0/Download/Freya/ptilo/102_p0.png',
    },
    {
      'taskId': 'task-3',
      'title': '星轨长卷失败任务示例',
      'workId': 103,
      'nativeId': '103',
      'status': 'failed',
      'progress': 0.15,
      'totalBytes': 5100000,
      'downloadedBytes': 765000,
      'errorMessage': 'HTTP 403 Forbidden: token expired',
    },
  ];

  @override
  String get transportName => 'visual-download';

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
    final data = switch (method) {
      'tasks.list' => tasks,
      'download.summarize_queue' => <String, Object?>{
        'running': 1,
        'completed': 1,
        'failed': 1,
        'filteredTaskIds': [for (final t in tasks) t['taskId']],
      },
      'download.roots.get' => <String, Object?>{
        'registry': {
          'version': 1,
          'deliveryMode': 'direct_visible',
          'androidUnifiedDownloads': true,
          'roots': [
            {
              'rootId': 'visible_main',
              'label': 'Download/Freya/ptilo',
              'kind': 'android_media_store',
              'location': 'Download/Freya/ptilo',
              'isActive': true,
              'fileCount': 24,
              'permissionOk': true,
              'lastSeenAtMs': 1700000000000,
            },
            {
              'rootId': 'saf_sd',
              'label': 'SDCard/ArtArchive',
              'kind': 'android_saf_tree',
              'location':
                  'content://com.android.externalstorage.documents/tree/primary%3AArtArchive',
              'isActive': false,
              'fileCount': 112,
              'permissionOk': false,
              'lastSeenAtMs': 1700000000000,
            },
          ],
        },
        'defaultVisibleRoot': 'Download/Freya/ptilo',
        'legacyDownloadsDir': '/data/user/0/com.hibernalglow.venire/files/.freya/shared/downloads',
        'androidMediaStoreTargets': {
          'image': 'Download/Freya/ptilo',
          'video': 'Download/Freya/ptilo',
          'document': 'Download/Freya/ptilo',
        },
      },
      'download.nomedia.list' => <String, Object?>{
        'entries': [
          {
            'path': '/storage/emulated/0/Android/data/com.hibernalglow.venire/files/.freya',
            'role': 'app_data',
            'locked': true,
            'hasNomedia': true,
            'desiredHidden': true,
          },
          {
            'path': '/storage/emulated/0/Download/Freya/ptilo',
            'role': 'downloads',
            'locked': false,
            'hasNomedia': false,
            'desiredHidden': false,
          },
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
  setUpAll(() async {
    LocaleSettings.setLocale(AppLocale.zhCn);
    await _loadFonts();
  });

  testWidgets('capture narrow mobile download settings & storage panel', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(360, 820);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(() {
      tester.view.resetPhysicalSize();
      tester.view.resetDevicePixelRatio();
    });

    final transport = _VisualDownloadTransport();
    final client = PtiloCoreClient(transport: transport);
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);

    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          debugShowCheckedModeBanner: false,
          theme: _buildTheme(Brightness.dark),
          locale: const Locale('zh', 'CN'),
          supportedLocales: const [Locale('zh', 'CN')],
          localizationsDelegates: GlobalMaterialLocalizations.delegates,
          home: VenireResponsiveContainer(
            child: VenireExpressiveThemeBridge(
              child: PtiloCardSettingsScope(
                store: store,
                child: Scaffold(
                  body: PtiloSystemSettingsDetailPane(
                    section: PtiloSettingSection.download,
                    controller: controller,
                    settingsStore: store,
                    onBack: () {},
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '../../../../../docs/parity/screenshots/download_mobile/settings_top_360.png',
      ),
    );

    final scrollable = find.byType(Scrollable).first;
    await tester.drag(scrollable, const Offset(0, -680));
    await tester.pumpAndSettle();
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '../../../../../docs/parity/screenshots/download_mobile/settings_mid1_360.png',
      ),
    );

    await tester.drag(scrollable, const Offset(0, -680));
    await tester.pumpAndSettle();
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '../../../../../docs/parity/screenshots/download_mobile/settings_mid2_360.png',
      ),
    );

    await tester.drag(scrollable, const Offset(0, -680));
    await tester.pumpAndSettle();
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '../../../../../docs/parity/screenshots/download_mobile/settings_mid3_360.png',
      ),
    );

    await tester.drag(scrollable, const Offset(0, -680));
    await tester.pumpAndSettle();
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '../../../../../docs/parity/screenshots/download_mobile/settings_mid4_360.png',
      ),
    );
  });

  testWidgets('capture narrow mobile storage panel standalone (Android)', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(360, 1180);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(() {
      tester.view.resetPhysicalSize();
      tester.view.resetDevicePixelRatio();
    });

    final transport = _VisualDownloadTransport();
    final client = PtiloCoreClient(transport: transport);
    final store = PtiloSettingsStore(client: client);
    addTearDown(store.dispose);

    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          debugShowCheckedModeBanner: false,
          theme: _buildTheme(Brightness.dark),
          locale: const Locale('zh', 'CN'),
          supportedLocales: const [Locale('zh', 'CN')],
          localizationsDelegates: GlobalMaterialLocalizations.delegates,
          home: VenireResponsiveContainer(
            child: VenireExpressiveThemeBridge(
              child: Scaffold(
                body: SingleChildScrollView(
                  padding: const EdgeInsets.all(12),
                  child: PtiloDownloadStoragePanel(
                    coreClient: client,
                    settingsStore: store,
                    isAndroidOverride: true,
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '../../../../../docs/parity/screenshots/download_mobile/storage_panel_android_360.png',
      ),
    );
  });

  testWidgets('capture narrow mobile downloads center view', (tester) async {
    tester.view.physicalSize = const Size(360, 820);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(() {
      tester.view.resetPhysicalSize();
      tester.view.resetDevicePixelRatio();
    });

    final transport = _VisualDownloadTransport();
    final client = PtiloCoreClient(transport: transport);
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);

    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          debugShowCheckedModeBanner: false,
          theme: _buildTheme(Brightness.dark),
          locale: const Locale('zh', 'CN'),
          supportedLocales: const [Locale('zh', 'CN')],
          localizationsDelegates: GlobalMaterialLocalizations.delegates,
          home: VenireResponsiveContainer(
            child: VenireExpressiveThemeBridge(
              child: PtiloCardSettingsScope(
                store: store,
                child: Scaffold(
                  body: PtiloDownloadsView(
                    controller: controller,
                    settingsStore: store,
                    onSync: () {},
                    onOpenSearch: () {},
                    onSubmitSearch: (_) {},
                    onOpenQuickReview: () {},
                    onOpenSettings: () {},
                    onOpenDetail: (_) {},
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '../../../../../docs/parity/screenshots/download_mobile/downloads_center_360.png',
      ),
    );
  });
}
