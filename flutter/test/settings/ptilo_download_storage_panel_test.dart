import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_storage_panel.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

final class _FakeStorageTransport implements PtiloCoreTransport {
  String deliveryMode = 'direct_visible';
  bool androidUnified = false;
  String activeRootId = 'visible_main';
  bool downloadHidden = false;
  final List<String> invokedMethods = [];

  @override
  String get transportName => 'fake-storage';

  @override
  bool get isConnected => true;

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  Map<String, Object?> _snapshotJson() => {
    'registry': {
      'version': 1,
      'deliveryMode': deliveryMode,
      'androidUnifiedDownloads': androidUnified,
      'roots': [
        {
          'rootId': 'visible_main',
          'label': 'Downloads/Freya',
          'kind': 'fs_path',
          'location': '/Users/tester/Downloads/Freya',
          'isActive': activeRootId == 'visible_main',
          'fileCount': 10,
          'permissionOk': true,
          'lastSeenAtMs': 1700000000000,
        },
        {
          'rootId': 'archive_disk',
          'label': 'External Drive',
          'kind': 'fs_path',
          'location': '/Volumes/Archive/Freya',
          'isActive': activeRootId == 'archive_disk',
          'fileCount': 4,
          'permissionOk': true,
          'lastSeenAtMs': 1700000000000,
        },
      ],
    },
    'defaultVisibleRoot': '/Users/tester/Downloads/Freya',
    'legacyDownloadsDir': '/Users/tester/.freya/shared/downloads',
    'androidMediaStoreTargets': {
      'image': androidUnified
          ? 'Download/Freya/ptilo'
          : 'Pictures/Freya/ptilo',
      'video': androidUnified ? 'Download/Freya/ptilo' : 'Movies/Freya/ptilo',
      'document': 'Download/Freya/ptilo',
    },
  };

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    invokedMethods.add(method);
    return switch (method) {
      'download.roots.get' => PtiloBridgeResponse(
        id: '1',
        ok: true,
        result: {'ok': true, 'data': _snapshotJson()},
      ),
      'download.roots.set_delivery_mode' => () {
        deliveryMode = (params['mode'] as String?) ?? deliveryMode;
        return PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {'ok': true, 'data': _snapshotJson()},
        );
      }(),
      'download.roots.set_android_unified' => () {
        androidUnified = (params['unified'] as bool?) ?? androidUnified;
        return PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {'ok': true, 'data': _snapshotJson()},
        );
      }(),
      'download.roots.set_active' => () {
        activeRootId = (params['rootId'] as String?) ?? activeRootId;
        return PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {'ok': true, 'data': _snapshotJson()},
        );
      }(),
      'download.migration.plan' => const PtiloBridgeResponse(
        id: '1',
        ok: true,
        result: {
          'ok': true,
          'data': {
            'plan': {
              'sourceDir': '/Users/tester/.freya/shared/downloads',
              'targetRootId': 'visible_main',
              'targetDir': '/Users/tester/Downloads/Freya',
              'fileCount': 3,
              'totalBytes': 12288,
              'skippedMissingCount': 0,
              'conflictCount': 0,
              'items': [],
            },
          },
        },
      ),
      'download.migration.execute' => const PtiloBridgeResponse(
        id: '1',
        ok: true,
        result: {
          'ok': true,
          'data': {
            'report': {
              'planFileCount': 3,
              'migratedCount': 3,
              'resumedSkippedCount': 0,
              'deletedSourceCount': 0,
              'failedCount': 0,
              'bytesCopied': 12288,
              'failedItems': {},
              'completed': true,
            },
          },
        },
      ),
      'download.nomedia.list' => PtiloBridgeResponse(
        id: '1',
        ok: true,
        result: {
          'ok': true,
          'data': {
            'entries': [
              {
                'path': '/Users/tester/.freya',
                'role': 'app_data',
                'locked': true,
                'hasNomedia': true,
                'desiredHidden': true,
              },
              {
                'path': '/Users/tester/Downloads/Freya',
                'role': 'downloads',
                'locked': false,
                'hasNomedia': downloadHidden,
                'desiredHidden': downloadHidden,
              },
            ],
          },
        },
      ),
      'download.nomedia.set' => () {
        downloadHidden = (params['hidden'] as bool?) ?? downloadHidden;
        return PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {
            'ok': true,
            'data': {
              'result': {
                'path': params['path'] ?? '/Users/tester/Downloads/Freya',
                'role': 'downloads',
                'hidden': downloadHidden,
                'changed': true,
                'needsMediaRescan': true,
              },
            },
          },
        );
      }(),
      _ => const PtiloBridgeResponse(id: '1', ok: true, result: {'ok': true}),
    };
  }
}

class _FakePlatformStorageBridge extends FreyaPlatformStorageBridge {
  final List<List<String>> rescannedPaths = [];

  @override
  Future<int> rescanMediaPaths(List<String> paths) async {
    rescannedPaths.add(paths);
    return paths.length;
  }
}

void main() {
  testWidgets(
    'storage panel switches delivery mode, active root, toggles nomedia, and runs migration wizard',
    (tester) async {
      final transport = _FakeStorageTransport();
      final client = PtiloCoreClient(transport: transport);
      final store = PtiloSettingsStore(client: client);
      final bridge = _FakePlatformStorageBridge();
      String? lastActivePath;

      tester.view.physicalSize = const Size(900, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SingleChildScrollView(
              padding: const EdgeInsets.all(16),
              child: PtiloDownloadStoragePanel(
                coreClient: client,
                settingsStore: store,
                platformStorageBridge: bridge,
                isAndroidOverride: false,
                onActiveRootPathChanged: (p) => lastActivePath = p,
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      // Zero legacy switches per Venire Settings UI rules.
      expect(find.byType(VenireSwitchListTile), findsNothing);
      expect(find.byType(VenireSwitch), findsNothing);
      expect(
        find.byKey(const ValueKey('download_root_item_visible_main')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('download_root_item_archive_disk')),
        findsOneWidget,
      );

      // Switch active root -> syncs download.dir and triggers callback.
      await tester.tap(
        find.byKey(const ValueKey('activate_root_archive_disk')),
      );
      await tester.pumpAndSettle();
      expect(transport.invokedMethods, contains('download.roots.set_active'));
      expect(lastActivePath, '/Volumes/Archive/Freya');
      expect(store.stringValue('download.dir', ''), '/Volumes/Archive/Freya');

      // Toggle .nomedia on download root -> calls RPC + triggers MediaScanner rescan.
      await tester.tap(
        find.byKey(const ValueKey('nomedia_toggle_/Users/tester/Downloads/Freya')),
      );
      await tester.pumpAndSettle();
      expect(transport.invokedMethods, contains('download.nomedia.set'));
      expect(bridge.rescannedPaths, isNotEmpty);

      // Open One-Click Migration Wizard -> dry-run plan -> execute.
      await tester.tap(
        find.byKey(const ValueKey('download_open_migration_wizard_btn')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('download_migration_plan_summary')),
        findsOneWidget,
      );
      await tester.tap(
        find.byKey(const ValueKey('download_migration_execute_btn')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('download_migration_report_summary')),
        findsOneWidget,
      );
      expect(transport.invokedMethods, contains('download.migration.execute'));
    },
  );
}
