import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_sync_settings_pane.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_secure_store/venire_secure_store.dart';

void main() {
  for (final width in [360.0, 400.0]) {
    testWidgets('saved WebDAV and mobile GitHub login at $width', (
      tester,
    ) async {
      await tester.binding.setSurfaceSize(Size(width, 890));
      addTearDown(() => tester.binding.setSurfaceSize(null));
      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final vault = MemoryVenireSecureStore();
      final controller = PtiloWorkspaceController(
        client: client,
        syncVault: vault,
      );
      final store = PtiloSettingsStore(client: client);
      addTearDown(controller.dispose);
      addTearDown(store.dispose);
      await client.saveSyncConfig({
        'provider': 'WEBDAV',
        'webDavUrl': 'https://dav.test',
        'webDavUsername': 'alice',
        'webDavPassword': 'test',
      });
      Finder by(String id) => find.byKey(ValueKey(id));
      Future<void> tap(String id) async {
        final f = by(id);
        await tester.ensureVisible(f);
        await tester.pumpAndSettle();
        await tester.tap(f);
        await tester.pumpAndSettle();
      }

      Future<void> open() async {
        await tester.pumpWidget(
          TranslationProvider(
            child: MaterialApp(
              home: Scaffold(
                body: PtiloSyncSettingsPane(
                  key: UniqueKey(),
                  controller: controller,
                  settingsStore: store,
                ),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();
        final node = find.descendant(
          of: by('ptilo_stage_node_backup.sync'),
          matching: find.byType(ListTile),
        );
        await tester.ensureVisible(node);
        await tester.tap(node);
        await tester.pumpAndSettle();
      }

      Future<void> checkSaved(String id, bool saved) async {
        final field = find.descendant(
          of: by(id),
          matching: find.byType(TextField),
        );
        await tester.ensureVisible(field);
        await tester.pumpAndSettle();
        final input = tester.widget<TextField>(field);
        expect(input.obscureText, isTrue);
        expect(input.controller!.text, isEmpty);
        expect(input.decoration!.hintText, saved ? '••••••••' : null);
        expect(input.decoration!.helperText, saved ? isNotEmpty : isNull);
        if (saved)
          expect(find.text('••••••••', findRichText: true), findsWidgets);
      }

      await open();
      await checkSaved('sync_webdav_pass', true);
      await tap('sync_test_connection_btn');
      expect((await client.getSyncStatus())['hasWebDavPassword'], true);
      await tester.enterText(by('sync_webdav_user'), 'bob');
      await tester.pumpAndSettle();
      await checkSaved('sync_webdav_pass', false);
      await tap('sync_test_connection_btn');
      expect((await client.getSyncStatus())['webDavUsername'], 'alice');
      await tap('sync_provider_GITHUB');
      expect(by('sync_github_open_token'), findsOneWidget);
      expect((await client.getSyncStatus())['provider'], 'WEBDAV');
      await tester.enterText(by('sync_github_token'), 'example-token');
      await tap('sync_test_connection_btn');
      final state = await client.getSyncStatus();
      expect(state['githubRepo'], 'ptilo-sync-backup');
      expect(state['githubUseVault'], true);
      expect(state.toString(), isNot(contains('example-token')));
      expect(await controller.cloudToken(), 'example-token');
      await open();
      await checkSaved('sync_github_token', true);
      await tap('sync_now_btn');
      expect(tester.takeException(), isNull);
    });
  }
}
