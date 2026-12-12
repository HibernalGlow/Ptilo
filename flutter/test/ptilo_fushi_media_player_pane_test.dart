import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_fushi_media_player_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_media_player/venire_media_player.dart';

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets('PtiloFushiMediaPlayerPane 支持流媒体、本地文件、请求头、后端切换与停止释放', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1280, 900);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final store = PtiloSettingsStore(client: client);
    addTearDown(store.dispose);
    await store.setValue('media.playerBackend', 'fushi');

    VideoPageTarget? lastTarget;
    VideoPageSettings? lastSettings;
    BoxFit? lastFit;

    await tester.pumpWidget(
      MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.light),
        home: Scaffold(
          body: PtiloFushiMediaPlayerPane(
            settingsStore: store,
            filePicker: () async => '/tmp/sample_demo.mkv',
            surfaceBuilder: (context, target, settings, fit, onFullscreen) {
              lastTarget = target;
              lastSettings = settings;
              lastFit = fit;
              return Container(
                key: const ValueKey('fake_fushi_video_surface'),
                alignment: Alignment.center,
                child: Text(
                  '${target.entryName}|${settings.playerBackend.name}',
                  style: const TextStyle(color: Colors.white),
                ),
              );
            },
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(
      find.byKey(const ValueKey('settings_pane_fushiMedia')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('fake_fushi_video_surface')),
      findsNothing,
    );

    // 1. 展开自定义请求头并载入流媒体地址
    await tester.tap(
      find.byKey(const ValueKey('fushi_media_toggle_headers_btn')),
    );
    await tester.pumpAndSettle();
    await tester.enterText(
      find.byKey(const ValueKey('fushi_media_header_referer')),
      'https://media.local/',
    );
    await tester.enterText(
      find.byKey(const ValueKey('fushi_media_source_input')),
      'https://stream.local/live/index.m3u8',
    );
    await tester.tap(find.byKey(const ValueKey('fushi_media_play_btn')));
    await tester.pumpAndSettle();

    expect(
      find.byKey(const ValueKey('fake_fushi_video_surface')),
      findsOneWidget,
    );
    expect(lastTarget?.sourcePath, 'https://stream.local/live/index.m3u8');
    expect(lastTarget?.headers['Referer'], 'https://media.local/');
    expect(lastSettings?.playerBackend, MediaPlayerBackendKind.fushi);
    expect(lastSettings?.hardwareDecode, isTrue);
    expect(lastFit, BoxFit.contain);

    // 2. 选择本地视频文件
    await tester.tap(find.byKey(const ValueKey('fushi_media_pick_local_btn')));
    await tester.pumpAndSettle();
    expect(lastTarget?.sourcePath, '/tmp/sample_demo.mkv');
    expect(lastTarget?.entryName, 'sample_demo.mkv');
    expect(lastTarget?.headers, isEmpty);

    // 3. 切换解码后端至 Rossi MPV 对照，再切回 Fushi
    final rossiBtn = find.byKey(
      ValueKey('fushi_media_backend_${MediaPlayerBackendKind.rossi}'),
    );
    final paneScroll = find
        .descendant(
          of: find.byKey(const ValueKey('settings_pane_fushiMedia')),
          matching: find.byType(Scrollable),
        )
        .first;
    Future<void> revealDecoderButton(Finder button) async {
      await tester.scrollUntilVisible(button, 350, scrollable: paneScroll);
      await tester.pumpAndSettle();
      await Scrollable.ensureVisible(tester.element(button), alignment: 0.5);
      await tester.pumpAndSettle();
    }

    await revealDecoderButton(rossiBtn);
    await tester.tap(rossiBtn);
    await tester.pumpAndSettle();
    expect(store.stringValue('media.playerBackend', 'fushi'), 'rossi');
    final stage = find.byKey(const ValueKey('fushi_media_stage_card'));
    await tester.ensureVisible(stage);
    await tester.pumpAndSettle();
    expect(lastSettings?.playerBackend, MediaPlayerBackendKind.rossi);

    final fushiBtn = find.byKey(
      ValueKey('fushi_media_backend_${MediaPlayerBackendKind.fushi}'),
    );
    await revealDecoderButton(fushiBtn);
    await tester.tap(fushiBtn);
    await tester.pumpAndSettle();
    expect(store.stringValue('media.playerBackend', 'rossi'), 'fushi');
    await tester.ensureVisible(stage);
    await tester.pumpAndSettle();
    expect(lastSettings?.playerBackend, MediaPlayerBackendKind.fushi);

    // 4. 停止并释放会话
    final stopBtn = find.byKey(const ValueKey('fushi_media_stop_btn'));
    await tester.pumpAndSettle();
    await Scrollable.ensureVisible(tester.element(stopBtn), alignment: 0.5);
    await tester.pumpAndSettle();
    await tester.tap(stopBtn);
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('fake_fushi_video_surface')),
      findsNothing,
    );
  });

  testWidgets('PtiloSettingsView 可通过 Bento 入口与搜索直达 Fushi 播放器模块', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1440, 1000);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(() {
      store.dispose();
      controller.dispose();
    });

    await tester.pumpWidget(
      MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.light),
        home: Scaffold(
          body: PtiloSettingsView(
            controller: controller,
            settingsStore: store,
            sidebarExpanded: true,
            onToggleSidebarExpanded: () {},
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    // 全局搜索「Fushi」命中 fushiMedia 分区并跳转
    await tester.enterText(
      find.descendant(
        of: find.byKey(const ValueKey('ptilo_settings_search_input')),
        matching: find.byType(TextField),
      ),
      'Fushi',
    );
    await tester.pumpAndSettle();
    await tester.tap(
      find.byKey(const ValueKey('settings_search_hit_fushiMedia_0')),
    );
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('settings_pane_fushiMedia')),
      findsOneWidget,
    );
    expect(
      PtiloSettingSection.values,
      contains(PtiloSettingSection.fushiMedia),
    );
  });
}
