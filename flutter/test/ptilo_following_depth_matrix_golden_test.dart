import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_page.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      const CapabilityResult.ok(handledByModuleId: 'rossi');
}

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

Widget _wrapWorkspace({
  required Size viewport,
  required CapabilityDispatcher dispatcher,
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
      data: MediaQueryData(size: viewport),
      child: MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: themed,
        home: VenireExpressiveThemeBridge(
          child: DefaultTextStyle.merge(
            style: const TextStyle(fontFamily: _goldenFontFamily),
            child: PtiloInteractiveWorkspace(dispatcher: dispatcher),
          ),
        ),
      ),
    ),
  );
}

/// 有界推进：工作区首帧存在持续排帧的来源（后端 hydrate 与图片预热的异步帧），
/// `pumpAndSettle` 会一直等到超时。这里按固定虚拟时长推进，保证 Golden 稳定落盘。
Future<void> _settle(WidgetTester tester, {int frames = 12}) async {
  for (var i = 0; i < frames; i++) {
    await tester.pump(const Duration(milliseconds: 100));
  }
}

/// 动态全深度（Depth 0 → Depth 1 → Depth 2）× 横竖屏双视口 × 可切换组件组合截图矩阵。
void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));
  const goldenRoot = '../../../../docs/parity/screenshots/following_slice';

  setUpAll(() async {
    await _ensureGoldenFontsLoaded();
  });

  for (final vp in const [
    (tag: 'landscape', size: Size(1280, 840)),
    (tag: 'portrait', size: Size(400, 890)),
  ]) {
    group(
      '动态全深度截图矩阵 [${vp.tag} ${vp.size.width.toInt()}x${vp.size.height.toInt()}]',
      () {
        testWidgets('Depth 0-2 · 动态(瀑布流/信息流) → 快速回顾(卡堆/展开) → 画师气泡 → 详情页', (
          tester,
        ) async {
          tester.view.physicalSize = vp.size;
          tester.view.devicePixelRatio = 1.0;
          addTearDown(tester.view.resetPhysicalSize);
          addTearDown(tester.view.resetDevicePixelRatio);

          final dispatcher = _NoopDispatcher();
          await tester.pumpWidget(
            _wrapWorkspace(viewport: vp.size, dispatcher: dispatcher),
          );
          await _settle(tester);

          // 切换到「动态」Tab
          await tester.tap(find.bySemanticsLabel('动态').first);
          await _settle(tester);
          expect(
            find.byKey(const ValueKey('ptilo_following_page')),
            findsOneWidget,
          );

          // Depth 0a：动态首页 · 瀑布流 · 全部关注
          await expectLater(
            find.byType(MaterialApp),
            matchesGoldenFile(
              '$goldenRoot/venire_${vp.tag}_07_following_masonry.png',
            ),
          );

          // Depth 0b：动态首页 · 公开关注 + 社交信息流
          await tester.tap(
            find.byKey(const ValueKey('following_filter_button')),
          );
          await _settle(tester);
          final restrictPublic = find.byKey(
            const ValueKey('following_restrict_public'),
          );
          await tester.tap(restrictPublic);
          await _settle(tester);
          Navigator.of(tester.element(restrictPublic)).pop();
          await _settle(tester);
          await tester.tap(
            find.byKey(const ValueKey('following_layout_mode_toggle')),
          );
          await _settle(tester);
          await expectLater(
            find.byType(MaterialApp),
            matchesGoldenFile(
              '$goldenRoot/venire_${vp.tag}_07_following_social.png',
            ),
          );

          // Depth 1a: Following's recall entry opens a populated grid.
          await tester.tap(
            find.byKey(const ValueKey('following_open_recall_btn')),
          );
          await _settle(tester);
          final review = tester
              .widget<PtiloQuickReviewPage>(find.byType(PtiloQuickReviewPage))
              .controller;
          review.setUseStackMode(false);
          await _settle(tester);
          final stackFinder = find.byKey(
            const ValueKey('ptilo_stack_review_engine'),
          );
          expect(
            find.byKey(const ValueKey('quick_review_feed')),
            findsOneWidget,
          );
          expect(stackFinder, findsNothing);
          await expectLater(
            find.byType(MaterialApp),
            matchesGoldenFile(
              '$goldenRoot/venire_${vp.tag}_20_quick_review.png',
            ),
          );

          // Depth 1b: drag the same review session into expanded stack mode.
          final batchId = review.currentBatch!.id;
          review.setUseStackMode(true);
          await _settle(tester);
          expect(stackFinder, findsOneWidget);
          await tester.drag(stackFinder, const Offset(0, 380));
          await _settle(tester);
          expect(review.currentBatch!.id, batchId);
          expect(find.text(t.ptilo.expand_space), findsOneWidget);
          await expectLater(
            find.byType(MaterialApp),
            matchesGoldenFile(
              '$goldenRoot/venire_${vp.tag}_21_quick_review_expanded.png',
            ),
          );

          // Depth 2: return to Following before opening either overlay.
          final following = find.byKey(const ValueKey('ptilo_following_page'));
          final dynamicTab = find.bySemanticsLabel('动态');
          if (dynamicTab.evaluate().isNotEmpty) {
            await tester.tap(dynamicTab.first);
          } else {
            final dynamic wsState = tester.state(
              find.byType(PtiloInteractiveWorkspace),
            );
            // ignore: avoid_dynamic_calls
            wsState.selectTabForTest(PtiloTab.following);
          }
          await _settle(tester);
          expect(following, findsOneWidget);

          final artistBubble = find
              .descendant(of: following, matching: find.text('白面鸮画师'))
              .hitTestable()
              .first;
          expect(artistBubble, findsOneWidget);
          await tester.tap(artistBubble);
          await _settle(tester);
          expect(find.byType(PtiloBubbleWorkspaceHost), findsOneWidget);
          await expectLater(
            find.byType(MaterialApp),
            matchesGoldenFile(
              '$goldenRoot/venire_${vp.tag}_49_workspace_artist_bubble.png',
            ),
          );
          await tester.binding.handlePopRoute();
          await _settle(tester);
          expect(find.byType(PtiloBubbleWorkspaceHost), findsNothing);

          const sampleTitle = '抚云间 · 晨雾中的白面鸮';
          final sampleWork = find
              .descendant(of: following, matching: find.text(sampleTitle))
              .hitTestable()
              .first;
          expect(sampleWork, findsOneWidget);
          await tester.tap(sampleWork);
          await _settle(tester);
          final detail = tester.widget<PtiloLiveDetailHost>(
            find.byType(PtiloLiveDetailHost),
          );
          expect(detail.artwork.title, sampleTitle);
          await expectLater(
            find.byType(MaterialApp),
            matchesGoldenFile(
              '$goldenRoot/venire_${vp.tag}_46_detail_inspector.png',
            ),
          );
        }, tags: const ['golden']);
      },
    );
  }
}
