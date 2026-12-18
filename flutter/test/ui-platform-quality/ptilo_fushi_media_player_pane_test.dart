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

  testWidgets('视频专项测试台展示实时遥测并驱动 Fushi 探针与 MPV 开关矩阵', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1280, 1200);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final store = PtiloSettingsStore(client: client);
    addTearDown(store.dispose);
    await store.setValue('media.playerBackend', 'fushi');

    final portState = ChangeNotifier();
    addTearDown(portState.dispose);
    var posMs = 5000;
    var subDelayMs = 0;
    final rates = <double>[];
    final transport = FushiHostVideoTransport(
      FushiVideoControllerPort(
        listenable: portState,
        readIsPlaying: () => true,
        readPositionMs: () => posMs,
        readDurationMs: () => 120000,
        readSpeed: () => rates.lastOrNull ?? 1.0,
        readSubtitleDelayMs: () => subDelayMs,
        readPrimarySubtitleText: () => 'Live Fushi Subtitle',
        readWidth: () => 1920,
        readHeight: () => 1080,
        readFrameRate: () => 60.0,
        readVideoCodec: () => 'hevc',
        readAudioCodec: () => 'aac',
        onOpen:
            (
              _, {
              resumeAt,
              autoplay = true,
              hardwareDecode = true,
              deinterlace = false,
              headers = const {},
            }) async {},
        onClose: () async {},
        onPlay: () async {},
        onPause: () async {},
        onSeekMs: (ms) async {
          posMs = ms;
          portState.notifyListeners();
        },
        onSetSpeed: (v) async => rates.add(v),
        onSetSubtitleDelayMs: (ms) async {
          subDelayMs = ms;
          portState.notifyListeners();
        },
        onAvDriftMs: () async => 4.2,
      ),
    );
    final videoCtrl = ReaderVideoController(
      host: _NoopVideoHost(),
      progressKey: 'diag-test',
      backendId: 'fushi.video_player',
    );
    await videoCtrl.attach(transport);
    addTearDown(() async {
      videoCtrl.dispose();
      await transport.close();
    });

    await tester.pumpWidget(
      MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.light),
        home: Scaffold(
          body: PtiloFushiMediaPlayerPane(
            settingsStore: store,
            diagnosticController: videoCtrl,
            surfaceBuilder: (_, _, _, _, _) => const SizedBox.shrink(),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    final paneScroll = find
        .descendant(
          of: find.byKey(const ValueKey('settings_pane_fushiMedia')),
          matching: find.byType(Scrollable),
        )
        .first;
    Future<void> reveal(Finder target) async {
      await tester.scrollUntilVisible(target, 300, scrollable: paneScroll);
      await tester.pumpAndSettle();
      await Scrollable.ensureVisible(tester.element(target), alignment: 0.5);
      await tester.pumpAndSettle();
    }

    await reveal(find.byKey(const ValueKey('fushi_video_diagnostic_panel')));
    expect(find.textContaining('1920×1080'), findsOneWidget);
    expect(find.textContaining('hevc / aac'), findsOneWidget);
    expect(find.text('Live Fushi Subtitle'), findsOneWidget);

    await reveal(find.byKey(const ValueKey('fushi_diag_probe_av_drift')));
    await tester.tap(find.byKey(const ValueKey('fushi_diag_probe_av_drift')));
    await tester.pumpAndSettle();
    expect(find.text('4.2 ms'), findsOneWidget);

    await reveal(find.byKey(const ValueKey('fushi_diag_jump_75')));
    await tester.tap(find.byKey(const ValueKey('fushi_diag_jump_75')));
    await tester.pumpAndSettle();
    expect(posMs, 90000);
    expect(videoCtrl.fushiJumpBackCount, 1);

    await reveal(find.byKey(const ValueKey('fushi_diag_jump_back')));
    await tester.tap(find.byKey(const ValueKey('fushi_diag_jump_back')));
    await tester.pumpAndSettle();
    expect(posMs, 5000);

    await reveal(find.byKey(const ValueKey('fushi_diag_sub_delay_plus')));
    await tester.tap(find.byKey(const ValueKey('fushi_diag_sub_delay_plus')));
    await tester.pumpAndSettle();
    expect(subDelayMs, 100);

    await reveal(find.byKey(const ValueKey('fushi_diag_hold_speed_btn')));
    await tester.tap(find.byKey(const ValueKey('fushi_diag_hold_speed_btn')));
    await tester.pumpAndSettle();
    expect(rates.last, 2.0);
    expect(videoCtrl.isFushiHoldSpeedActive, isTrue);

    await reveal(find.byKey(const ValueKey('fushi_diag_chip_deband')));
    await tester.tap(find.byKey(const ValueKey('fushi_diag_chip_deband')));
    await tester.pumpAndSettle();
    expect(store.boolValue('media.fushiDeband', false), isTrue);

    await reveal(find.byKey(const ValueKey('fushi_diag_clear_log')));
    await tester.tap(find.byKey(const ValueKey('fushi_diag_clear_log')));
    await tester.pumpAndSettle();
  });
}

class _NoopVideoHost implements ReaderVideoHost {
  @override
  void onVideoListEnded() {}

  @override
  void onVideoProgress(VideoPlaybackProgress progress) {}
}
