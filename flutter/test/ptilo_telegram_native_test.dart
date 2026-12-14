import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/telegram/i18n/strings.g.dart' as l;
import 'package:ptilo_flutter/features/telegram/ptilo_telegram_page.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/shell/ptilo_direct_site_catalog.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

void main() {
  final library = Platform.environment['PTILO_RUST_LIB'];
  testWidgets('isolated Rust status and validation reach the Telegram form', (
    tester,
  ) async {
    final dir = Directory.systemTemp.createTempSync('ptilo-telegram-ui-');
    final db = '${dir.path}/private.db';
    final client = PtiloCoreClient(
      transport: PtiloBackendRouter(
        kotlinTransport: LoopbackPtiloTransport(),
        config: PtiloBackendRoutingConfig.singleRustFirst,
        rustTransport: PtiloRustFrbTransport(
          libraryPath: library,
          prepareHost: () async => (cacheDir: dir.path, storageSpec: db),
        ),
      ),
    );
    addTearDown(() async {
      await client.disconnect();
      dir.deleteSync(recursive: true);
    });
    final s = l.AppLocale.enUs.buildSync().ptilo;
    Future<void> waitFor(String label) async {
      for (var i = 0; i < 100 && find.text(label).evaluate().isEmpty; i++) {
        await tester.runAsync(
          () => Future<void>.delayed(const Duration(milliseconds: 20)),
        );
        await tester.pump();
      }
      expect(find.text(label), findsOneWidget);
    }

    await tester.runAsync(() async {
      await client.connect();
      final controller = PtiloWorkspaceController(
        client: client,
        sourceRegistry: ContentSourceRegistry(),
      );
      final registry = PtiloWorkspaceRegistryController(client: client);
      final restored = PtiloWorkspaceRegistryController(client: client);
      try {
        await registry.refresh();
        final id = await ensurePtiloWorkspaceForTarget(
          'site:telegram',
          registry: registry,
          workspaceController: controller,
        );
        expect(id, 'telegram');
        await registry.switchTo(id!);
        // Verify persistence independently of the controller's offline fallback.
        expect((await client.getActiveWorkspace())['activeWorkspaceId'], id);
        await restored.refresh();
        expect(restored.activeWorkspace!.isTelegram, isTrue);
        expect(restored.activeWorkspace!.providers, isEmpty);
        expect(restored.activeWorkspace!.homeTabName, 'CHATS');
        await restored.switchTo(
          'pawchive',
          currentSessionSnapshot: {'searchQuery': 'private'},
        );
        expect(await client.getWorkspaceSession(id), {'home': 'CHATS'});
        expect(
          (await client.getActiveWorkspace())['activeWorkspaceId'],
          'pawchive',
        );
      } finally {
        registry.dispose();
        restored.dispose();
        controller.dispose();
      }
    });
    await tester.pumpWidget(
      MaterialApp(home: PtiloTelegramPage(client: client)),
    );
    await waitFor(s.phone);
    expect(File(db).existsSync(), isTrue);
    await tester.enterText(find.byType(TextField), 'invalid');
    await tester.pump();
    await tester.tap(find.text(s.request));
    await waitFor(s.invalidPhone);
    expect(Directory('${dir.path}/telegram').existsSync(), isFalse);
  }, skip: library == null);
}
