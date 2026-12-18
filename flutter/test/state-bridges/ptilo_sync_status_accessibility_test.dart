import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_sync_settings_pane.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

void main() {
  testWidgets(
    'WebDAV status changes remain selectable and are not text fields',
    (tester) async {
      await tester.binding.setSurfaceSize(const Size(1100, 900));
      addTearDown(() => tester.binding.setSurfaceSize(null));

      final transport = _ControlledSyncTransport();
      final client = PtiloCoreClient(transport: transport);
      await client.saveSyncConfig({
        'provider': 'WEBDAV',
        'webDavUsername': 'tester',
        'webDavPassword': 'example',
        'webDavUrl': 'https://example.test/dav/',
      });
      final controller = PtiloWorkspaceController(client: client);
      final store = PtiloSettingsStore(client: client);
      addTearDown(controller.dispose);
      addTearDown(store.dispose);
      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            home: Scaffold(
              body: PtiloSyncSettingsPane(
                controller: controller,
                settingsStore: store,
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      final syncNow = find.byKey(const ValueKey('sync_now_btn'));
      final status = find.byKey(const ValueKey('sync_status_message'));
      final selection = find.descendant(
        of: status,
        matching: find.byType(SelectionArea),
      );
      final syncNode = find.descendant(
        of: find.byKey(const ValueKey('ptilo_stage_node_backup.sync')),
        matching: find.byType(ListTile),
      );
      await tester.ensureVisible(syncNode);
      await tester.tap(syncNode);
      await tester.pumpAndSettle();
      await tester.ensureVisible(syncNow);
      await tester.pumpAndSettle();

      void expectStatus(String message) {
        expect(selection, findsOneWidget);
        expect(
          tester.getSemantics(status),
          isSemantics(label: message, isLiveRegion: true, isTextField: false),
        );
      }

      await tester.tap(syncNow);
      await tester.pumpAndSettle();
      await tester.ensureVisible(status);
      await tester.pumpAndSettle();
      expectStatus(t.ptilo.running_two_way_sync);
      expect(tester.widget<FilledButton>(syncNow).onPressed, isNull);

      transport.complete(ok: true, message: 'WebDAV sync completed');
      await tester.pumpAndSettle();
      expectStatus('WebDAV sync completed');

      await tester.ensureVisible(syncNow);
      await tester.pumpAndSettle();
      await tester.tap(syncNow);
      await tester.pumpAndSettle();
      expectStatus(t.ptilo.running_two_way_sync);
      transport.complete(ok: false, message: 'WebDAV server unavailable');
      await tester.pumpAndSettle();
      expectStatus('WebDAV server unavailable');
      expect(tester.widget<FilledButton>(syncNow).onPressed, isNotNull);

      String? copied;
      final messenger = tester.binding.defaultBinaryMessenger;
      messenger.setMockMethodCallHandler(SystemChannels.platform, (call) async {
        if (call.method == 'Clipboard.setData') {
          copied = (call.arguments as Map)['text'] as String;
        }
        return null;
      });
      addTearDown(
        () => messenger.setMockMethodCallHandler(SystemChannels.platform, null),
      );
      final region = tester
          .state<SelectionAreaState>(selection)
          .selectableRegion;
      region.selectAll(SelectionChangedCause.keyboard);
      await tester.pump();
      Actions.invoke(
        tester.element(find.text('WebDAV server unavailable')),
        CopySelectionTextIntent.copy,
      );
      await tester.pump();
      expect(copied, 'WebDAV server unavailable');
      expect(tester.takeException(), isNull);
    },
  );
}

class _ControlledSyncTransport implements PtiloCoreTransport {
  final _delegate = LoopbackPtiloTransport();
  Completer<PtiloBridgeResponse>? _pending;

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
  ]) {
    if (method != 'sync.now') return _delegate.invoke(method, params);
    return (_pending = Completer<PtiloBridgeResponse>()).future;
  }

  void complete({required bool ok, required String message}) {
    _pending!.complete(
      PtiloBridgeResponse(
        id: 'sync.now',
        ok: true,
        result: {
          'data': {'ok': ok, 'message': message},
        },
      ),
    );
  }
}
