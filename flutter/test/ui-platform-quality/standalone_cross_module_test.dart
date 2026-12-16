// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:module_fushi/module_fushi.dart';
import 'package:module_rossi/module_rossi.dart';
import 'package:ptilo_flutter/features/settings/ptilo_sync_actions_helper.dart';
import 'package:ptilo_flutter/main.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/workspace/ptilo_rust_external_sources.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

void main() {
  testWidgets(
    '独立版 Ptilo 仅暴露 Ptilo 顶级入口，同时完整挂载 Rossi/Fushi/Prisma 与 Venire 组件',
    (tester) async {
      registerPtiloRustSources(ContentSourceRegistry.instance);
      expect(ContentSourceRegistry.instance.all, isNotEmpty);
      expect(ContentSourceRegistry.instance.byId('pawchive'), isNotNull);

      final ptiloModule = PtiloModule(transport: LoopbackPtiloTransport());
      final rossiModule = RossiModule(
        embeddedFullRossi: false,
        testWebDavCredentials: const VenireSharedWebDavCredentials(
          sourceModuleId: 'rossi',
          sourceDisplayName: 'Rossi',
          host: 'dav.local/ptilo',
          username: 'demo',
          password: '',
        ),
      );
      final fushiModule = FushiModule();

      await tester.pumpWidget(
        buildStandalonePtiloApp(
          ptiloModule: ptiloModule,
          savedAppearance: defaultPtiloAppearance,
          rossiModule: rossiModule,
          fushiModule: fushiModule,
          navigatorKey: GlobalKey<NavigatorState>(),
        ),
      );
      await tester.pumpAndSettle();

      final ptiloContext = tester.element(
        find.byType(PtiloInteractiveWorkspace),
      );
      final shell = VenireShellScope.of(ptiloContext);

      // 1. 顶级入口仅为 Ptilo
      expect(shell.modules.map((m) => m.descriptor.id).toList(), ['ptilo']);
      expect(shell.activeModuleId, 'ptilo');

      // 2. Rossi 与 Fushi 均在 registeredModules 中，原地阅读器/设置/WebDAV 全部可用
      expect(
        shell.registeredModules.map((m) => m.descriptor.id).toSet(),
        containsAll(['ptilo', 'rossi', 'fushi']),
      );
      expect(
        shell.registeredModules.whereType<VenireEmbeddedImageReaderProvider>(),
        isNotEmpty,
      );
      expect(
        shell.registeredModules.whereType<VenireEmbeddedNovelReaderProvider>(),
        isNotEmpty,
      );

      // 3. 跨模块 WebDAV 凭据共享可用（通过 embeddedModules 中的 Rossi）
      final webDav = resolveSharedWebDavAccount(ptiloContext);
      expect(webDav, isNotNull);
      expect(webDav!.sourceModuleId, 'rossi');
      expect(webDav.host, 'dav.local/ptilo');

      // 4. 跨模块能力路由（OpenMediaRequest -> Rossi, OpenNovelRequest -> Fushi）
      final mediaResult = await shell.dispatcher!.dispatch(
        const OpenMediaRequest(
          sourceId: 'ptilo',
          uri: 'ptilo://illust/123456',
          title: 'Test Illust',
        ),
      );
      expect(mediaResult.success, isTrue);
      expect(mediaResult.handledByModuleId, 'rossi');

      final novelResult = await shell.dispatcher!.dispatch(
        const OpenNovelRequest(
          sourceId: 'ptilo',
          uri: 'ptilo://novel/654321',
          title: 'Test Novel',
          contentText: 'Chapter 1\nHello Ptilo Standalone',
        ),
      );
      expect(novelResult.success, isTrue);
      expect(novelResult.handledByModuleId, 'fushi');

      // 5. Venire 公共主题/配色/动效组件上下文齐全
      expect(VenireColorScope.maybeOf(ptiloContext), isNotNull);
      expect(VenireMotionScope.maybeOf(ptiloContext), isNotNull);

      // 6. 验证 Rossi 阅读器设置面板与 Fushi 小说阅读器宿主均可在独立版中渲染
      final navigator = Navigator.of(ptiloContext);
      navigator.push(
        MaterialPageRoute<void>(
          builder: (_) => Scaffold(
            body: ListView(
              children: const [
                VenireImageReaderSettingsHost(),
                VenireNovelReaderSettingsHost(),
                SizedBox(
                  height: 400,
                  child: VenireNovelReaderHost(
                    request: OpenNovelRequest(
                      sourceId: 'ptilo',
                      uri: 'ptilo://novel/embed',
                      title: 'Embedded Novel',
                      contentText: '正文内容测试',
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.textContaining('Rossi'), findsWidgets);
      expect(find.textContaining('正文内容测试'), findsWidgets);
    },
  );
}
