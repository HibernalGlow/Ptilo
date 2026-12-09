import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/search/ptilo_local_ranking_preset_gallery.dart';
import 'package:ptilo_flutter/features/search/ptilo_local_ranking_preset_selector.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:venire_design_system/venire_design_system.dart';

Widget _wrap(PtiloWorkspaceController c) => MaterialApp(
  theme: ThemeData(useMaterial3: true, colorSchemeSeed: Colors.indigo),
  home: VenireExpressiveThemeBridge(
    child: Scaffold(
      body: SingleChildScrollView(
        child: ListenableBuilder(
          listenable: c,
          builder: (_, _) => PtiloLocalRankingPresetSelector(
            controller: c,
            heroPreset: c.searchPresets.first,
          ),
        ),
      ),
    ),
  ),
);

const _btn = ValueKey('preset_gallery_layout_button');

// ConnectedButtonGroup 的分段用 GestureDetector 处理点击（非 InkWell），
// spec.key 落在分段本身，直接点击该 key。
Finder _btnTap() => find.byKey(_btn);

void main() {
  testWidgets('点击布局按钮在 列表 → 瀑布流 → 信息流 间循环，并写入 destination', (tester) async {
    final c = PtiloWorkspaceController();
    addTearDown(c.dispose);
    await tester.pumpWidget(_wrap(c));
    await tester.pumpAndSettle();

    expect(c.presetGalleryLayout, PtiloPresetGalleryLayout.list);
    expect(find.byType(PtiloPresetGalleryGrid), findsNothing);

    await tester.tap(_btnTap().first);
    await tester.pumpAndSettle();
    expect(c.presetGalleryLayout, PtiloPresetGalleryLayout.masonry);
    expect(c.layoutModeFor(kPtiloPresetGalleryDestination), PtiloFeedLayoutMode.masonry);
    expect(find.byKey(const ValueKey('preset_gallery_masonry')), findsOneWidget);

    await tester.tap(_btnTap().first);
    await tester.pumpAndSettle();
    expect(c.presetGalleryLayout, PtiloPresetGalleryLayout.feed);
    expect(find.byKey(const ValueKey('preset_gallery_feed')), findsOneWidget);

    await tester.tap(_btnTap().first);
    await tester.pumpAndSettle();
    expect(c.presetGalleryLayout, PtiloPresetGalleryLayout.list);
    expect(find.byType(PtiloPresetGalleryGrid), findsNothing);
  });

  testWidgets('长按布局按钮打开共用「形态与显示样式」面板', (tester) async {
    final c = PtiloWorkspaceController();
    addTearDown(c.dispose);
    await tester.pumpWidget(_wrap(c));
    await tester.pumpAndSettle();

    await tester.longPress(find.byKey(_btn));
    await tester.pumpAndSettle();
    expect(find.byType(PtiloFeedDensityPanel), findsOneWidget);
  });

  testWidgets('轮播数量可增减且限制在 1–10', (tester) async {
    final c = PtiloWorkspaceController();
    addTearDown(c.dispose);
    await tester.pumpWidget(_wrap(c));
    await tester.pumpAndSettle();

    expect(c.presetCarouselCount, kPtiloPresetCarouselDefaultCount);
    final plus = find.byKey(const ValueKey('preset_gallery_count_plus'));
    final minus = find.byKey(const ValueKey('preset_gallery_count_minus'));

    await tester.tap(plus);
    await tester.pumpAndSettle();
    expect(c.presetCarouselCount, kPtiloPresetCarouselDefaultCount + 1);

    for (var i = 0; i < 20; i++) {
      if (c.presetCarouselCount == kPtiloPresetCarouselMinCount) break;
      await tester.tap(minus);
      await tester.pumpAndSettle();
    }
    expect(c.presetCarouselCount, kPtiloPresetCarouselMinCount);
    expect(tester.widget<IconButton>(minus).onPressed, isNull);

    await c.setPresetCarouselCount(99);
    await tester.pumpAndSettle();
    expect(c.presetCarouselCount, kPtiloPresetCarouselMaxCount);
    expect(tester.widget<IconButton>(plus).onPressed, isNull);
  });

  test('热门轮播按收藏数降序且不覆盖当前榜单', () async {
    final c = PtiloWorkspaceController();
    addTearDown(c.dispose);
    final items = await c.loadHottestCollectedArtworks(3);
    expect(items.length, lessThanOrEqualTo(3));
    for (var i = 1; i < items.length; i++) {
      expect(items[i - 1].bookmarkCount, greaterThanOrEqualTo(items[i].bookmarkCount));
    }
    expect(c.localRankingItems, isEmpty);
  });
}
