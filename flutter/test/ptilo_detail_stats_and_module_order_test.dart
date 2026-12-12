import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_sections.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_illust_modes.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_module_order_editor.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_toolbar_config.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

Widget _wrapTestApp(Widget child, {Size size = const Size(420, 860)}) {
  return TranslationProvider(
    child: MaterialApp(
      theme: VenireTheme.build(
        brightness: Brightness.dark,
        preset: VenirePalettePreset.ptiloSage,
      ),
      home: MediaQuery(
        data: MediaQueryData(size: size),
        child: Scaffold(body: child),
      ),
    ),
  );
}

PtiloArtworkItem _sampleArtwork() => PtiloArtworkItem(
  id: '153163550',
  title: 'Sample Artwork',
  translatedTitle: '示例作品',
  artistId: '9001',
  artistName: 'Test Artist',
  translatedArtistName: '测试画师',
  artistStatus: PtiloWorkspaceController.catalog.first.artistStatus,
  topColor: const Color(0xFF2B3440),
  bottomColor: const Color(0xFF192028),
  bookmarkCount: 369,
  totalViews: 1092,
  pageCount: 3,
  width: 4866,
  height: 4765,
  tags: const ['白面鸮', '厚涂'],
  caption: 'Artwork caption text',
);

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets(
    'PtiloDetailStatsCaptionCard copies every stat pill on tap and triggers original URL button',
    (tester) async {
      final copied = <String>[];
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(SystemChannels.platform, (call) async {
            if (call.method == 'Clipboard.setData') {
              final args = call.arguments as Map<Object?, Object?>;
              copied.add('${args['text']}');
            }
            return null;
          });
      addTearDown(() {
        TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
            .setMockMethodCallHandler(SystemChannels.platform, null);
      });

      var openedOriginal = 0;
      await tester.pumpWidget(
        _wrapTestApp(
          PtiloDetailStatsCaptionCard(
            artwork: _sampleArtwork(),
            totalPages: 3,
            caption: 'Artwork caption text',
            onOpenOriginalUrl: () => openedOriginal++,
          ),
        ),
      );
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const ValueKey('ptilo_detail_stat_copy_id')));
      await tester.pump();
      expect(copied.last, '153163550');

      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_stat_copy_resolution')),
      );
      await tester.pump();
      expect(copied.last, '4866×4765');

      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_stat_copy_pages')),
      );
      await tester.pump();
      expect(copied.last, '3P');

      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_stat_copy_bookmarks')),
      );
      await tester.pump();
      expect(copied.last, '369');

      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_stat_copy_views')),
      );
      await tester.pump();
      expect(copied.last, '1092');

      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_stats_open_original_url')),
      );
      await tester.pump();
      expect(openedOriginal, 1);

      // Flush the 1400ms copied feedback timer cleanly before test ends.
      await tester.pump(const Duration(milliseconds: 1500));
    },
  );

  test(
    'PtiloDetailZoneConfig persists and normalizes custom moduleOrder cleanly',
    () {
      const customOrder = [
        PtiloDetailModuleIds.stats,
        PtiloDetailModuleIds.identity,
        PtiloDetailModuleIds.tags,
        PtiloDetailModuleIds.related,
        PtiloDetailModuleIds.comments,
        PtiloDetailModuleIds.artistMore,
      ];
      final cfg = PtiloDetailZoneConfig.globalDefault.copyWith(
        moduleOrder: customOrder,
      );
      final restored = PtiloDetailZoneConfig.fromJson(cfg.toJson());
      expect(restored.moduleOrder, customOrder);
      expect(restored, cfg);

      // Partial/invalid persisted order still normalizes to all 6 unique modules.
      final partial = PtiloDetailZoneConfig.fromJson({
        'moduleOrder': ['stats', 'unknown_id', 'stats', 'tags'],
      });
      expect(partial.normalizedModuleOrder(), [
        PtiloDetailModuleIds.stats,
        PtiloDetailModuleIds.tags,
        PtiloDetailModuleIds.identity,
        PtiloDetailModuleIds.comments,
        PtiloDetailModuleIds.artistMore,
        PtiloDetailModuleIds.related,
      ]);
    },
  );

  testWidgets(
    'PtiloDetailModuleOrderEditor moves modules up/down and resets default order',
    (tester) async {
      var order = List<String>.of(PtiloDetailModuleIds.defaultOrder);
      await tester.pumpWidget(
        _wrapTestApp(
          StatefulBuilder(
            builder: (context, setState) => SingleChildScrollView(
              child: PtiloDetailModuleOrderEditor(
                order: order,
                onChanged: (next) => setState(() => order = next),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('detail_module_reset_order')),
        findsNothing,
      );

      await tester.tap(
        find.byKey(const ValueKey('detail_module_move_up_stats')),
      );
      await tester.pumpAndSettle();
      expect(order.indexOf(PtiloDetailModuleIds.stats), 4);
      expect(
        find.byKey(const ValueKey('detail_module_reset_order')),
        findsOneWidget,
      );

      await tester.tap(find.byKey(const ValueKey('detail_module_reset_order')));
      await tester.pumpAndSettle();
      expect(order, PtiloDetailModuleIds.defaultOrder);
    },
  );

  testWidgets(
    'PtiloIllustInspectorPane renders Bento cards in custom moduleOrder',
    (tester) async {
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(1100, 860);
      addTearDown(tester.view.reset);

      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final controller = PtiloWorkspaceController(client: client);
      final store = PtiloSettingsStore(client: client);
      addTearDown(() {
        controller.dispose();
        store.dispose();
      });

      await savePtiloDetailCustomization(
        store,
        PtiloDetailCustomization(
          defaultConfig: PtiloDetailZoneConfig.globalDefault.copyWith(
            moduleOrder: const [
              PtiloDetailModuleIds.stats,
              PtiloDetailModuleIds.identity,
              PtiloDetailModuleIds.tags,
              PtiloDetailModuleIds.comments,
              PtiloDetailModuleIds.artistMore,
              PtiloDetailModuleIds.related,
            ],
          ),
        ),
      );

      await tester.pumpWidget(
        _wrapTestApp(
          PtiloIllustInspectorPane(
            artwork: _sampleArtwork(),
            controller: controller,
            settingsStore: store,
            presentationStyle: PtiloDetailPresentationStyle.sidePanel,
            sidebarSide: PtiloDetailSidebarSide.right,
            sidebarPinned: true,
            isPhone: false,
            onChangeStyle: (_, _) {},
            onTogglePinned: () {},
            onClose: () {},
            onOpenArtwork: (_) {},
            onOpenArtist: () {},
            onOpenTagSearch: (_) {},
            onOpenReader: (_) {},
          ),
          size: const Size(1100, 860),
        ),
      );
      await tester.pumpAndSettle();

      final statsTop = tester
          .getTopLeft(
            find.byKey(const ValueKey('ptilo_detail_stats_caption_card')),
          )
          .dy;
      final tagsTop = tester
          .getTopLeft(find.byType(PtiloDetailTagsBentoCard))
          .dy;
      expect(statsTop, lessThan(tagsTop));
    },
  );
}
