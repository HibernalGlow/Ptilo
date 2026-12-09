import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_pages_and_panes.dart';
import 'package:ptilo_flutter/features/library/ptilo_library_and_following_views.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_control_widgets.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_dialogs.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_page.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_widgets.dart'
    show PtiloLibTabPill;
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_utility_views.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

const _goldenFontFamily = 'VenireGoldenCJK';
bool _fontsLoaded = false;

Future<void> _ensureGoldenFontsLoaded() async {
  if (_fontsLoaded) return;
  _fontsLoaded = true;

  final cjkFile = File('/System/Library/Fonts/Hiragino Sans GB.ttc');
  if (cjkFile.existsSync()) {
    final loader = FontLoader(_goldenFontFamily);
    final bytes = await cjkFile.readAsBytes();
    loader.addFont(Future.value(ByteData.sublistView(bytes)));
    await loader.load();
  }

  final iconsFile = File(
    '/Users/glow/.local/share/mise/installs/flutter/3.50.0/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
  );
  if (iconsFile.existsSync()) {
    final iconLoader = FontLoader('MaterialIcons');
    final bytes = await iconsFile.readAsBytes();
    iconLoader.addFont(Future.value(ByteData.sublistView(bytes)));
    await iconLoader.load();
  }
}

final class _FixtureRecommendationHistoryTransport
    implements PtiloCoreTransport {
  final LoopbackPtiloTransport _delegate = LoopbackPtiloTransport();

  @override
  String get transportName => 'rust-frb-fixture';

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
    if (method == 'recommendation_history.open' ||
        method == 'recommendation_history.list') {
      return const PtiloBridgeResponse(
        id: 'fixture_rec_hist',
        ok: true,
        result: {
          'ok': true,
          'data': {
            'entries': [
              {
                'batch': {
                  'id': 'batch-sa',
                  'recommendationType': 'illust',
                  'createdAt': 1700000000000,
                  'itemCount': 0,
                  'status': 'COMPLETE',
                  'pageCount': 1,
                  'source': 'pixiv',
                },
                'preview': <Map<String, Object?>>[],
              },
            ],
            'nextOffset': null,
          },
        },
      );
    }
    return _delegate.invoke(method, params);
  }
}

PtiloWorkspaceController _buildFixtureController({
  bool seedDownloads = true,
  bool seedKeep = true,
  bool emptyFollowing = false,
  bool seedRecommendHistory = false,
}) {
  final controller = seedRecommendHistory
      ? PtiloWorkspaceController(
          client: PtiloCoreClient(
            transport: _FixtureRecommendationHistoryTransport(),
          ),
        )
      : PtiloWorkspaceController();
  if (seedRecommendHistory) {
    controller.recommendHistory.setAccount(1);
  }
  controller.accounts = const [
    PtiloAccountSummary(
      userId: 1,
      userName: 'Freya 测试用户',
      userAccount: 'freya_dev',
      isPremium: true,
      isActive: true,
    ),
    PtiloAccountSummary(
      userId: 2,
      userName: '备用小号 · Sketch',
      userAccount: 'sketch_alt',
    ),
  ];
  controller.authStatus = const PtiloAuthStatus(
    authenticated: true,
    activeUserId: 1,
    activeUserName: 'Freya 测试用户',
    activeUserAccount: 'freya_dev',
    totalAccounts: 2,
  );
  if (seedKeep) {
    controller.keptIds
      ..clear()
      ..addAll(
        PtiloWorkspaceController.catalog.take(5).map((a) => a.numericId),
      );
  }
  if (seedDownloads) {
    controller.downloadTasks = const [
      PtiloDownloadTaskSummary(
        taskId: 'dl_101',
        title: '夏きちゃん・海風中の白色草帽',
        workId: 101,
        status: 'completed',
        outputPath: '/tmp/101.png',
        progress: 1.0,
        totalBytes: 2048,
      ),
      PtiloDownloadTaskSummary(
        taskId: 'dl_102',
        title: '小游戏与雨夜霓虹站台',
        workId: 102,
        status: 'running',
        outputPath: '/tmp/102.png',
        progress: 0.48,
        totalBytes: 2048,
      ),
      PtiloDownloadTaskSummary(
        taskId: 'dl_103',
        title: 'たまご寿司と朝ごはん',
        workId: 103,
        status: 'failed',
        outputPath: '/tmp/103.png',
        progress: 0.0,
        totalBytes: 2048,
      ),
    ];
  }
  if (emptyFollowing) {
    controller.followedArtistIds.clear();
  }
  return controller;
}

Widget _wrapPtiloApp({
  required String keyId,
  required Size viewport,
  required double devicePixelRatio,
  required Widget child,
  Brightness brightness = Brightness.light,
}) {
  final baseTheme = VenireTheme.build(
    brightness: brightness,
    preset: VenirePalettePreset.ptiloSage,
  );
  final themed = baseTheme.copyWith(
    textTheme: baseTheme.textTheme.apply(fontFamily: _goldenFontFamily),
    primaryTextTheme: baseTheme.primaryTextTheme.apply(
      fontFamily: _goldenFontFamily,
    ),
  );
  return TranslationProvider(
    child: MediaQuery(
      data: MediaQueryData(
        size: viewport,
        devicePixelRatio: devicePixelRatio,
        platformBrightness: brightness,
      ),
      child: MaterialApp(
        key: ValueKey(keyId),
        debugShowCheckedModeBanner: false,
        theme: themed,
        darkTheme: themed,
        themeMode: brightness == Brightness.dark
            ? ThemeMode.dark
            : ThemeMode.light,
        home: VenireExpressiveThemeBridge(
          child: VenireResponsiveContainer(child: child),
        ),
      ),
    ),
  );
}

Widget _wrapShell({
  required PtiloTab activeTab,
  required PtiloWorkspaceController controller,
  required Widget body,
}) {
  return PtiloNavigationShell(
    activeTab: activeTab,
    sidebarExpanded: true,
    bubbleController: controller.bubbles,
    onTabSelect: (_) {},
    onToggleSidebarExpand: () {},
    onCustomizeNavigation: () {},
    onSelectBubble: (_) {},
    onDismissBubble: (_) {},
    reduceDockMotion: true,
    body: body,
  );
}

Future<void> _settle(WidgetTester tester, {int frames = 10}) async {
  for (var i = 0; i < frames; i++) {
    await tester.pump(const Duration(milliseconds: 60));
  }
}

Size _readPngSize(String path) {
  final file = File(path).openSync();
  try {
    final header = ByteData.sublistView(file.readSync(24));
    expect(header.lengthInBytes, 24, reason: path);
    expect(header.getUint32(0), 0x89504e47, reason: path); // PNG signature.
    expect(header.getUint32(12), 0x49484452, reason: path); // IHDR.
    return Size(
      header.getUint32(16).toDouble(),
      header.getUint32(20).toDouble(),
    );
  } finally {
    file.closeSync();
  }
}

void main() {
  setUpAll(() async {
    LocaleSettings.setLocale(AppLocale.zhCn);
    await _ensureGoldenFontsLoaded();
  });

  const goldenRoot = '../../../../docs/parity/screenshots/me_library_slice';

  // Keep the parity profile in sync with PtiloVisualAuditHarness.kt. Compose
  // captures the mobile scene at its native 3x density, not a resized 1x PNG.
  const profiles = [
    (prefix: 'desktop', size: Size(1280, 840), dpr: 1.0),
    (prefix: 'mobile', size: Size(400, 890), dpr: 3.0),
  ];

  for (final profile in profiles) {
    testWidgets('Track 3 ${profile.prefix} CMP viewport parity', (
      tester,
    ) async {
      const captureKey = ValueKey('track3_capture_boundary');
      final physicalSize = profile.size * profile.dpr;
      tester.view.physicalSize = physicalSize;
      tester.view.devicePixelRatio = profile.dpr;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);

      Future<void> pumpScene({
        required String filename,
        required Widget child,
        Brightness brightness = Brightness.light,
      }) => tester.pumpWidget(
        RepaintBoundary(
          key: captureKey,
          child: _wrapPtiloApp(
            keyId: filename,
            viewport: profile.size,
            devicePixelRatio: profile.dpr,
            brightness: brightness,
            child: child,
          ),
        ),
      );

      Future<void> matchScene(String filename) async {
        final boundary = tester.renderObject<RenderRepaintBoundary>(
          find.byKey(captureKey),
        );
        expect(boundary.size, profile.size, reason: filename);
        expect(tester.takeException(), isNull, reason: filename);
        final baselineName = filename.replaceFirst('venire_', 'baseline_');
        final baselineUri = goldenFileComparator.getTestUri(
          Uri.parse('$goldenRoot/$baselineName'),
          null,
        );
        final baselinePath = (goldenFileComparator as LocalFileComparator)
            .basedir
            .resolveUri(baselineUri)
            .toFilePath();
        expect(_readPngSize(baselinePath), physicalSize, reason: baselineName);
        final image = boundary.toImageSync(pixelRatio: profile.dpr);
        try {
          expect(image.width, physicalSize.width.toInt(), reason: filename);
          expect(image.height, physicalSize.height.toInt(), reason: filename);
          await expectLater(image, matchesGoldenFile('$goldenRoot/$filename'));
        } finally {
          image.dispose();
        }
      }

      Future<void> capture({
        required String filename,
        required Widget child,
        Brightness brightness = Brightness.light,
      }) async {
        await pumpScene(
          filename: filename,
          brightness: brightness,
          child: child,
        );
        await _settle(tester);
        await matchScene(filename);
      }

      Future<void> captureDialog({
        required String filename,
        required PtiloWorkspaceController controller,
        required PtiloSettingsStore settings,
        required void Function(BuildContext ctx) openDialog,
      }) async {
        late BuildContext capturedCtx;
        await pumpScene(
          filename: filename,
          child: Builder(
            builder: (context) {
              capturedCtx = context;
              return _wrapShell(
                activeTab: PtiloTab.me,
                controller: controller,
                body: PtiloMePage(
                  controller: controller,
                  settingsStore: settings,
                  sidebarExpanded: true,
                  onToggleSidebarExpanded: () {},
                  onNavigateTab: (_) {},
                  onOpenDetail: (_) {},
                ),
              );
            },
          ),
        );
        await _settle(tester, frames: 6);
        openDialog(capturedCtx);
        await _settle(tester, frames: 12);
        await matchScene(filename);
        Navigator.of(capturedCtx, rootNavigator: true).pop();
        await _settle(tester, frames: 4);
      }

      final controller = _buildFixtureController();
      final settings = PtiloSettingsStore(client: controller.client);
      final emptyFollowCtrl = _buildFixtureController(emptyFollowing: true);
      final historyCtrl = _buildFixtureController(seedRecommendHistory: true);

      await capture(
        filename: 'venire_${profile.prefix}_12_library_bookmarks.png',
        child: _wrapShell(
          activeTab: PtiloTab.library,
          controller: controller,
          body: PtiloLibraryView(
            controller: controller,
            settingsStore: settings,
            onOpenDetail: (_) {},
          ),
        ),
      );

      if (profile.prefix == 'mobile') {
        await capture(
          brightness: Brightness.dark,
          filename: 'venire_mobile_12b_library_bookmarks_device_dark.png',
          child: _wrapShell(
            activeTab: PtiloTab.library,
            controller: controller,
            body: PtiloLibraryView(
              controller: controller,
              settingsStore: settings,
              onOpenDetail: (_) {},
            ),
          ),
        );
      }

      await capture(
        filename: 'venire_${profile.prefix}_13_library_mirror.png',
        child: Scaffold(
          body: PtiloLibraryView(
            controller: controller,
            settingsStore: settings,
            initialMirrorOnly: true,
            hideSectionHeader: true,
            onOpenDetail: (_) {},
          ),
        ),
      );

      await capture(
        filename: 'venire_${profile.prefix}_14_keep.png',
        child: Scaffold(
          body: PtiloLibraryView(
            controller: controller,
            settingsStore: settings,
            initialSectionIndex: 1,
            hideSectionHeader: true,
            onOpenDetail: (_) {},
          ),
        ),
      );

      await capture(
        filename: 'venire_${profile.prefix}_15_watch_later.png',
        child: Scaffold(
          body: PtiloLibraryView(
            controller: controller,
            settingsStore: settings,
            initialSectionIndex: 2,
            hideSectionHeader: true,
            onOpenDetail: (_) {},
          ),
        ),
      );

      await capture(
        filename: 'venire_${profile.prefix}_16_r18.png',
        child: Scaffold(
          body: PtiloR18View(
            controller: controller,
            settingsStore: settings,
            ignoreHiddenGate: true,
            onOpenDetail: (_) {},
            onOpenArtist: (_, _) {},
          ),
        ),
      );

      await capture(
        filename: 'venire_${profile.prefix}_17_recommendation_history.png',
        child: Scaffold(
          body: PtiloRecommendationHistoryView(
            controller: historyCtrl,
            onOpenDetail: (_) {},
            onBack: () {},
          ),
        ),
      );

      await capture(
        filename: 'venire_${profile.prefix}_18_downloads.png',
        child: _wrapShell(
          activeTab: PtiloTab.downloads,
          controller: controller,
          body: PtiloDownloadsView(controller: controller),
        ),
      );

      await capture(
        filename: 'venire_${profile.prefix}_22_statistics.png',
        child: _wrapShell(
          activeTab: PtiloTab.stats,
          controller: controller,
          body: PtiloStatsView(controller: controller),
        ),
      );

      await capture(
        filename: 'venire_${profile.prefix}_23_me.png',
        child: _wrapShell(
          activeTab: PtiloTab.me,
          controller: controller,
          body: PtiloMePage(
            controller: controller,
            settingsStore: settings,
            sidebarExpanded: true,
            onToggleSidebarExpanded: () {},
            onNavigateTab: (_) {},
            onOpenDetail: (_) {},
          ),
        ),
      );

      await capture(
        filename: 'venire_${profile.prefix}_24_motion_showcase.png',
        child: PtiloMotionShowcaseView(onBack: () {}),
      );

      await captureDialog(
        filename: 'venire_${profile.prefix}_56_dialog_auth_manage.png',
        controller: controller,
        settings: settings,
        openDialog: (ctx) => showPtiloAuthManageDialog(ctx, controller),
      );

      await captureDialog(
        filename: 'venire_${profile.prefix}_57_dialog_personal_profile.png',
        controller: controller,
        settings: settings,
        openDialog: (ctx) => showPtiloPersonalProfileDialog(
          ctx,
          controller,
          onOpenLibrary: () {},
          onOpenFollowing: () {},
        ),
      );

      await captureDialog(
        filename: 'venire_${profile.prefix}_58_dialog_following_users.png',
        controller: emptyFollowCtrl,
        settings: settings,
        openDialog: (ctx) =>
            showPtiloFollowingUsersDialog(ctx, emptyFollowCtrl),
      );

      controller.dispose();
      settings.dispose();
      emptyFollowCtrl.dispose();
      historyCtrl.dispose();
    });
  }

  testWidgets('390×844 narrow-screen library sections remain tappable', (
    tester,
  ) async {
    const viewport = Size(390, 844);
    tester.view.physicalSize = viewport;
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final controller = _buildFixtureController();
    final settings = PtiloSettingsStore(client: controller.client);
    addTearDown(controller.dispose);
    addTearDown(settings.dispose);

    await tester.pumpWidget(
      _wrapPtiloApp(
        keyId: 'narrow_library_behavior',
        viewport: viewport,
        devicePixelRatio: 1,
        child: _wrapShell(
          activeTab: PtiloTab.library,
          controller: controller,
          body: PtiloLibraryView(
            controller: controller,
            settingsStore: settings,
            onOpenDetail: (_) {},
          ),
        ),
      ),
    );
    await _settle(tester);

    for (final key in [
      'ptilo_library_keep_chip',
      'ptilo_library_watch_later_chip',
    ]) {
      final pill = find.byKey(ValueKey(key));
      await tester.ensureVisible(pill);
      await _settle(tester);
      expect(pill.hitTestable(), findsOneWidget);
      await tester.tap(pill);
      await _settle(tester);
      expect(
        tester
            .widget<PtiloLibTabPill>(
              find.ancestor(of: pill, matching: find.byType(PtiloLibTabPill)),
            )
            .selected,
        isTrue,
      );
      expect(tester.takeException(), isNull);
    }
  });
}
