import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_booru_and_filter_dialogs.dart';
import 'package:ptilo_flutter/features/detail/ptilo_context_menu_and_ugoira.dart';
import 'package:ptilo_flutter/features/settings/ptilo_direct_test_pane.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_dialogs.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feature_dialogs.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_panes_system.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_panes_visual.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_topic_dialogs.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

const _goldenFontFamily = 'VenireGoldenCJK';
const _captureKey = ValueKey('ptilo_settings_audit_capture');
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

ThemeData _goldenTheme() {
  final base = VenireTheme.build(
    brightness: Brightness.light,
    preset: VenirePalettePreset.ptiloSage,
  );
  return base.copyWith(
    splashFactory: InkRipple.splashFactory,
    textTheme: base.textTheme.apply(fontFamily: _goldenFontFamily),
    primaryTextTheme: base.primaryTextTheme.apply(
      fontFamily: _goldenFontFamily,
    ),
  );
}

Widget _wrapViewport(Size size, VenireViewportClass cls, Widget child) {
  return RepaintBoundary(
    key: _captureKey,
    child: TranslationProvider(
      child: MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: _goldenTheme(),
        home: VenireExpressiveThemeBridge(
          child: VenireViewportScope(
            width: size.width,
            viewportClass: cls,
            inSwimlane: false,
            child: child,
          ),
        ),
      ),
    ),
  );
}

Future<void> _expectCapture(WidgetTester tester, String path) async {
  final boundary = tester.renderObject<RenderRepaintBoundary>(
    find.byKey(_captureKey),
  );
  final image = boundary.toImageSync(pixelRatio: tester.view.devicePixelRatio);
  try {
    expect(image.width, tester.view.physicalSize.width.toInt());
    expect(image.height, tester.view.physicalSize.height.toInt());
    await expectLater(image, matchesGoldenFile(path));
  } finally {
    image.dispose();
  }
}

Widget _wrapDetailConstrained(
  Size size,
  VenireViewportClass cls,
  Widget child,
) {
  final scheme = _goldenTheme().colorScheme;
  return _wrapViewport(
    size,
    cls,
    Material(
      color: scheme.surfaceContainerLow,
      child: Align(
        alignment: Alignment.topCenter,
        child: ConstrainedBox(
          constraints: const BoxConstraints(
            maxWidth: ptiloSettingsPaneMaxWidth,
          ),
          child: child,
        ),
      ),
    ),
  );
}

Future<void> _settle(WidgetTester tester) async {
  for (var i = 0; i < 16; i++) {
    await tester.pump(const Duration(milliseconds: 50));
  }
}

void main() {
  setUpAll(() async {
    LocaleSettings.setLocale(AppLocale.zhCn);
    await _ensureGoldenFontsLoaded();
  });

  const settingsRoot = '../../../../docs/parity/screenshots/settings_slice';
  const dialogsRoot = '../../../../docs/parity/screenshots/dialogs_slice';

  const viewports = [
    (
      tag: 'desktop',
      size: Size(1280, 840),
      cls: VenireViewportClass.expanded,
      dpr: 1.0,
    ),
    (
      tag: 'mobile',
      size: Size(400, 890),
      cls: VenireViewportClass.compact,
      dpr: 3.0,
    ),
  ];

  for (final vp in viewports) {
    testWidgets('设置矩阵：Bento 首页及原版同组详情 [${vp.tag}]', (tester) async {
      tester.view.physicalSize = vp.size * vp.dpr;
      tester.view.devicePixelRatio = vp.dpr;
      addTearDown(tester.view.reset);

      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final controller = PtiloWorkspaceController(client: client);
      final store = PtiloSettingsStore(client: client);
      addTearDown(() {
        controller.dispose();
        store.dispose();
      });

      Future<void> capture(String code) async {
        await _settle(tester);
        expect(tester.takeException(), isNull, reason: '${vp.tag}/$code');
        await _expectCapture(
          tester,
          '$settingsRoot/venire_${vp.tag}_$code.png',
        );
      }

      // 26_settings_home
      await tester.pumpWidget(
        _wrapViewport(
          vp.size,
          vp.cls,
          PtiloSettingsView(
            controller: controller,
            settingsStore: store,
            sidebarExpanded: true,
            onToggleSidebarExpanded: () {},
            initialSection: PtiloSettingSection.cards,
          ),
        ),
      );
      await capture('26_settings_home');

      // Standalone detail panes 27..45
      final systemSections = <({String code, PtiloSettingSection sec})>[
        (code: '27_settings_network', sec: PtiloSettingSection.network),
        (
          code: 'extra_settings_booru_sources',
          sec: PtiloSettingSection.booruSources,
        ),
        (
          code: 'extra_settings_gesture_commands',
          sec: PtiloSettingSection.gestureCommands,
        ),
        (
          code: '38_settings_ai_translate',
          sec: PtiloSettingSection.aiTranslate,
        ),
        (code: '40_settings_mutes', sec: PtiloSettingSection.mute),
        (code: '41_settings_sync_backup', sec: PtiloSettingSection.backup),
        (code: '42_settings_download', sec: PtiloSettingSection.download),
        (code: '45_settings_about', sec: PtiloSettingSection.about),
      ];

      for (final entry in systemSections) {
        await tester.pumpWidget(
          _wrapDetailConstrained(
            vp.size,
            vp.cls,
            PtiloSystemSettingsDetailPane(
              key: ValueKey(entry.sec),
              section: entry.sec,
              controller: controller,
              settingsStore: store,
              onBack: () {},
              onSelectSection: (_) {},
            ),
          ),
        );
        await capture(entry.code);
      }

      // 28_settings_direct_test
      await tester.pumpWidget(
        _wrapDetailConstrained(
          vp.size,
          vp.cls,
          PtiloDirectTestPane(
            controller: controller,
            settingsStore: store,
            onBack: () {},
          ),
        ),
      );
      await capture('28_settings_direct_test');

      // Visual panes 29..36
      final visualSections = <({String code, PtiloSettingSection sec})>[
        (code: '29_settings_theme', sec: PtiloSettingSection.theme),
        (code: '30_settings_appearance', sec: PtiloSettingSection.appearance),
        (code: '31_settings_navigation', sec: PtiloSettingSection.navigation),
        (code: '32_settings_pulse_hub', sec: PtiloSettingSection.pulseHub),
        (code: '33_settings_cards', sec: PtiloSettingSection.cards),
        (code: '34_settings_reader', sec: PtiloSettingSection.reader),
        (code: '35_settings_browse', sec: PtiloSettingSection.browse),
        (
          code: '36_settings_quick_review',
          sec: PtiloSettingSection.quickReview,
        ),
        (
          code: 'extra_settings_stack_review',
          sec: PtiloSettingSection.stackReview,
        ),
      ];

      for (final entry in visualSections) {
        await tester.pumpWidget(
          _wrapDetailConstrained(
            vp.size,
            vp.cls,
            PtiloVisualSettingsDetailPane(
              key: ValueKey(entry.sec),
              section: entry.sec,
              controller: controller,
              settingsStore: store,
              sidebarExpanded: true,
              onToggleSidebarExpanded: () {},
              onBack: () {},
            ),
          ),
        );
        await capture(entry.code);
      }

      // 39_settings_favorites
      await tester.pumpWidget(
        _wrapDetailConstrained(
          vp.size,
          vp.cls,
          PtiloFavoritesExplorerPane(
            controller: controller,
            settingsStore: store,
            onBack: () {},
          ),
        ),
      );
      await capture('39_settings_favorites');

      // 43_settings_backup_restore
      await tester.pumpWidget(
        _wrapDetailConstrained(
          vp.size,
          vp.cls,
          PtiloBackupRestorePane(settingsStore: store, onBack: () {}),
        ),
      );
      await capture('43_settings_backup_restore');

      // 44_settings_plugins
      await tester.pumpWidget(
        _wrapDetailConstrained(
          vp.size,
          vp.cls,
          PtiloPluginSettingsPane(settingsStore: store, onBack: () {}),
        ),
      );
      await capture('44_settings_plugins');
    }, tags: const ['golden']);

    testWidgets('弹窗矩阵：54–68 范围内的 12 个原版状态 [${vp.tag}]', (tester) async {
      tester.view.physicalSize = vp.size * vp.dpr;
      tester.view.devicePixelRatio = vp.dpr;
      addTearDown(tester.view.reset);

      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final controller = PtiloWorkspaceController(client: client);
      final store = PtiloSettingsStore(client: client);
      addTearDown(() {
        controller.dispose();
        store.dispose();
      });

      final sampleArtwork = PtiloWorkspaceController.catalog.first;

      late BuildContext hostCtx;
      await tester.pumpWidget(
        _wrapViewport(
          vp.size,
          vp.cls,
          Scaffold(
            body: Builder(
              builder: (ctx) {
                hostCtx = ctx;
                return const SizedBox.expand();
              },
            ),
          ),
        ),
      );
      await _settle(tester);
      final navigator = Navigator.of(hostCtx);
      Future<void> captureDialog(
        String fileName,
        void Function(BuildContext ctx) openFn,
      ) async {
        expect(navigator.canPop(), isFalse, reason: '$fileName starts clean');
        openFn(hostCtx);
        await _settle(tester);
        expect(tester.takeException(), isNull, reason: '${vp.tag}/$fileName');
        expect(navigator.canPop(), isTrue, reason: '$fileName must be visible');
        await _expectCapture(
          tester,
          '$dialogsRoot/venire_${vp.tag}_$fileName.png',
        );
        navigator.pop();
        await _settle(tester);
        expect(navigator.canPop(), isFalse, reason: '$fileName must close');
      }

      await captureDialog(
        '54_dialog_search_filter',
        (ctx) => showPtiloSearchFilterSheet(ctx, store, query: 'オリジナル'),
      );
      await captureDialog(
        '55_dialog_mirror_filter',
        (ctx) => showPtiloMirrorFilterSheet(ctx, store, matchedCount: 42),
      );
      await captureDialog(
        '59_dialog_artist',
        (ctx) => showPtiloArtistDialog(ctx, artistId: '11', artistName: '街子まき'),
      );
      await captureDialog(
        '60_dialog_series',
        (ctx) => showPtiloSeriesDialog(
          ctx,
          seriesTitle: '海岸物语',
          authorName: '街子まき',
          chapters: const [],
          onOpenChapter: (_) {},
        ),
      );
      await captureDialog(
        '61_dialog_card_customize',
        (ctx) => showPtiloCardCustomizeDialog(ctx, controller, store),
      );
      await captureDialog(
        '62_dialog_dock_customize',
        (ctx) => showPtiloDockCustomizeDialog(
          ctx,
          expanded: false,
          settingsStore: store,
          onToggleExpanded: () {},
        ),
      );
      await captureDialog(
        '63_dialog_thumbnail_customize',
        (ctx) => showPtiloThumbnailBarCustomizeDialog(ctx, store),
      );
      await captureDialog(
        '64_dialog_prime_tags',
        (ctx) => showPtiloPrimeTagsDialog(ctx),
      );
      await captureDialog(
        '65_dialog_ranking_date',
        (ctx) => showPtiloRankingDatePickerDialog(
          ctx,
          currentDate: '2026-11-25',
          clock: () => DateTime(2026, 11, 27),
        ),
      );
      await captureDialog(
        '66_dialog_mute',
        (ctx) => showPtiloMuteDialog(ctx, controller, artwork: sampleArtwork),
      );
      await captureDialog(
        '67_dialog_reverse_search',
        (ctx) => showPtiloReverseSearchDialog(
          ctx,
          artworkTitle: sampleArtwork.title,
          imageUrl: sampleArtwork.previewUrl,
          authorName: sampleArtwork.artistName,
        ),
      );
      await captureDialog(
        '68_dialog_recommended_artists',
        (ctx) => showPtiloRecommendedArtistsDialog(ctx, controller),
      );
    }, tags: const ['golden']);
  }

  testWidgets('补充弹窗与底部抽屉能打开并关闭（路由冒烟）', (tester) async {
    tester.view.physicalSize = const Size(1280, 800);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(() {
      controller.dispose();
      store.dispose();
    });

    late BuildContext hostCtx;
    await tester.pumpWidget(
      _wrapViewport(
        const Size(1280, 800),
        VenireViewportClass.expanded,
        Scaffold(
          body: Builder(
            builder: (ctx) {
              hostCtx = ctx;
              return Center(
                child: PtiloUgoiraControlsOverlay(
                  frameCount: 16,
                  onFrameChanged: (_) {},
                ),
              );
            },
          ),
        ),
      ),
    );
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_ugoira_controls_overlay')),
      findsOneWidget,
    );

    showPtiloResetDataDialog(hostCtx);
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_reset_data_dialog')),
      findsOneWidget,
    );
    Navigator.of(hostCtx).pop();
    await _settle(tester);

    showPtiloLicenseBottomSheet(hostCtx);
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_license_bottom_sheet')),
      findsOneWidget,
    );
    Navigator.of(hostCtx).pop();
    await _settle(tester);

    showPtiloLocaleBottomSheet(hostCtx, store);
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_locale_bottom_sheet')),
      findsOneWidget,
    );
    Navigator.of(hostCtx).pop();
    await _settle(tester);

    showPtiloCreateTopicBottomSheet(hostCtx);
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_create_topic_bottom_sheet')),
      findsOneWidget,
    );
    Navigator.of(hostCtx).pop();
    await _settle(tester);

    showPtiloDeleteTopicDialog(hostCtx, topicName: '默认');
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_delete_topic_dialog')),
      findsOneWidget,
    );
    Navigator.of(hostCtx).pop();
    await _settle(tester);

    showPtiloTopicShapeColorBottomSheet(hostCtx);
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_topic_shape_color_bottom_sheet')),
      findsOneWidget,
    );
    Navigator.of(hostCtx).pop();
    await _settle(tester);

    showPtiloBooruSiteEditorDialog(
      hostCtx,
      siteId: 'danbooru',
      siteName: 'Danbooru',
      store: store,
    );
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_booru_site_editor_dialog')),
      findsOneWidget,
    );
    Navigator.of(hostCtx).pop();
    await _settle(tester);

    showPtiloSubscriptionCenterDialog(hostCtx, controller);
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_subscription_center_dialog')),
      findsOneWidget,
    );
    Navigator.of(hostCtx).pop();
    await _settle(tester);

    showPtiloTagWorkspaceDialog(hostCtx, controller, onSearchTag: (_) {});
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_tag_workspace_dialog')),
      findsOneWidget,
    );
    Navigator.of(hostCtx).pop();
    await _settle(tester);

    showSearchProviderVisibilityDialog(hostCtx, store, const [
      'pixiv',
      'booru',
    ]);
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('search_provider_visibility_dialog')),
      findsOneWidget,
    );
    Navigator.of(hostCtx).pop();
    await _settle(tester);

    showSharedLocalCollectionPoolSheet(hostCtx, controller);
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('shared_local_collection_pool_sheet')),
      findsOneWidget,
    );
    Navigator.of(hostCtx).pop();
    await _settle(tester);
  });
}
