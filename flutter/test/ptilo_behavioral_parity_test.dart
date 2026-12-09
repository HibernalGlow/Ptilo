import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_ui_parity/venire_ui_parity.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

const _traceOutDir = String.fromEnvironment(
  'VENIRE_PARITY_TRACE_DIR',
  defaultValue: 'build/parity_traces/flutter',
);

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async {
    return const CapabilityResult.ok(handledByModuleId: 'rossi');
  }
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));
  group('Venire Behavioral UI Parity (ADR-0012 · 虚拟时钟录制)', () {
    testWidgets('01_motion_spring_no_overshoot: 采样全局 Spatial 弹簧零过冲约束', (
      tester,
    ) async {
      const viewport = Size(1280, 800);
      final recorder = FlutterBehavioralParityRecorder(
        tester: tester,
        scenario: '01_motion_spring_no_overshoot',
        viewport: viewport,
        notes: '对齐原版 PtiloGlobalMotionTest.kt 临界阻尼零过冲门禁',
      );
      recorder.recordAction(
        const ParityAction(
          type: 'sample_spring_curves',
          target: 'venire_motion_spatial',
        ),
      );

      final curves = <Curve>[
        VenireMotion.standardSpatialCurve,
        VenireMotion.fastSpatialCurve,
        VenireMotion.snappyPressCurve,
        VenireSpringCurve(VenireMotion.sheetSettle),
      ];

      bool detectOvershootInWindow(double startT, double endT) {
        for (final curve in curves) {
          for (var step = 0; step <= 20; step++) {
            final t = startT + (endT - startT) * (step / 20.0);
            final v = curve.transform(t.clamp(0.0, 1.0));
            if (v > 1.0005 || v < -0.0005) return true;
          }
        }
        return false;
      }

      const fractions = [0.0, 0.25, 0.5, 0.75, 1.0];
      var prev = 0.0;
      for (final f in fractions) {
        final deltaMs = ((f - prev) * 300).round();
        if (deltaMs > 0) {
          await recorder.advanceClock(Duration(milliseconds: deltaMs));
        }
        final overshot = detectOvershootInWindow(prev, f);
        recorder.captureCheckpoint(
          state: f == 0.0 ? 'start' : (f >= 1.0 ? 'settled' : 'animating'),
          progress: f,
          overshootDetected: overshot,
        );
        prev = f;
      }

      recorder.writeTraceToFile(
        '$_traceOutDir/01_motion_spring_no_overshoot.json',
      );
    });

    testWidgets('02_layout_density_bottom_sheet: BottomSheet 完整生命周期轨迹', (
      tester,
    ) async {
      const viewport = Size(1280, 800);
      tester.view.physicalSize = viewport;
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final controller = PtiloWorkspaceController();
      addTearDown(controller.dispose);
      final store = PtiloSettingsStore(client: controller.client);
      addTearDown(store.dispose);
      final recorder = FlutterBehavioralParityRecorder(
        tester: tester,
        scenario: '02_layout_density_bottom_sheet',
        viewport: viewport,
      );

      await tester.pumpWidget(
        MaterialApp(
          theme: VenireTheme.build(
            brightness: Brightness.dark,
            preset: VenirePalettePreset.ptiloSage,
          ),
          home: Scaffold(
            key: const ValueKey('feed_surface'),
            body: Builder(
              builder: (context) => Center(
                child: FilledButton(
                  key: const ValueKey('open_density_sheet'),
                  onPressed: () => showPtiloFeedDensityPopover(
                    context: context,
                    anchorOf: () => _anchorOf(context),
                    controller: controller,
                    store: store,
                  ),
                  child: const Text('打开密度面板'),
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      final tracked = {
        'feed_surface': find.byKey(const ValueKey('feed_surface')),
        'density_sheet': find.textContaining('形态与显示样式'),
        'density_title': find.text('形态与显示样式'),
      };

      // 1. 初始隐藏态
      recorder.captureCheckpoint(state: 'hidden', trackedNodes: tracked);

      // 2. 触发打开 + 虚拟时钟 0/25/50/75/100% 采样展开动画
      await recorder.tapTarget(
        'open_density_sheet',
        find.byKey(const ValueKey('open_density_sheet')),
      );
      await recorder.sampleAnimationLifecycle(
        totalDuration: const Duration(milliseconds: 300),
        stateForProgress: (p) => p >= 1.0 ? 'expanded' : 'entering',
        trackedNodes: tracked,
      );

      // 3. 交互状态：点击「紧凑」切换列密度
      await recorder.tapTarget('layout_social', find.text('信息流'));
      await tester.pumpAndSettle();
      expect(controller.layoutMode, PtiloFeedLayoutMode.stream);
      recorder.captureCheckpoint(
        state: 'interactive_updated',
        trackedNodes: tracked,
        metrics: {'layout_stream': 1.0},
      );

      // 4. 关闭动画并验证底层恢复交互
      recorder.recordAction(
        const ParityAction(type: 'back', target: 'dismiss_sheet'),
      );
      Navigator.of(tester.element(find.text('形态与显示样式'))).pop();
      await recorder.advanceClock(const Duration(milliseconds: 300));
      await tester.pumpAndSettle();
      recorder.captureCheckpoint(state: 'closed', trackedNodes: tracked);

      recorder.writeTraceToFile(
        '$_traceOutDir/02_layout_density_bottom_sheet.json',
      );
    });

    testWidgets('03_bento_detail_mid_animation_interrupt: 动画 50% 中途返回打断', (
      tester,
    ) async {
      const viewport = Size(1280, 800);
      tester.view.physicalSize = viewport;
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final recorder = FlutterBehavioralParityRecorder(
        tester: tester,
        scenario: '03_bento_detail_mid_animation_interrupt',
        viewport: viewport,
        exploratory: true,
      );

      await tester.pumpWidget(
        MaterialApp(
          theme: VenireTheme.build(
            brightness: Brightness.dark,
            preset: VenirePalettePreset.ptiloSage,
          ),
          home: PtiloInteractiveWorkspace(dispatcher: _NoopDispatcher()),
        ),
      );
      await tester.pumpAndSettle();

      final tracked = {
        'feed_surface': find.text('热度标签'),
        'bento_detail': find.text('作品详情'),
      };

      recorder.captureCheckpoint(state: 'feed_idle', trackedNodes: tracked);

      await recorder.tapTarget(
        'artwork_card_0',
        find.text('抚云间 · 晨雾中的白面鸮').first,
      );
      await recorder.advanceClock(const Duration(milliseconds: 150));
      recorder.captureCheckpoint(
        state: 'entering_interrupted',
        progress: 0.5,
        trackedNodes: tracked,
      );

      // 动画未结束直接点返回打断
      recorder.recordAction(
        const ParityAction(type: 'back', target: 'detail_back_button'),
      );
      await tester.binding.handlePopRoute();
      await recorder.advanceClock(const Duration(milliseconds: 300));
      await tester.pumpAndSettle();
      recorder.captureCheckpoint(state: 'returned_idle', trackedNodes: tracked);

      recorder.writeTraceToFile(
        '$_traceOutDir/03_bento_detail_mid_animation_interrupt.json',
      );
    });

    testWidgets('04_quick_review_drag_reverse_cancel: 快速回顾半程拖动反向取消', (
      tester,
    ) async {
      const viewport = Size(1280, 800);
      tester.view.physicalSize = viewport;
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final recorder = FlutterBehavioralParityRecorder(
        tester: tester,
        scenario: '04_quick_review_drag_reverse_cancel',
        viewport: viewport,
        exploratory: true,
      );

      await tester.pumpWidget(
        MaterialApp(
          theme: VenireTheme.build(
            brightness: Brightness.dark,
            preset: VenirePalettePreset.ptiloSage,
          ),
          home: PtiloInteractiveWorkspace(dispatcher: _NoopDispatcher()),
        ),
      );
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const ValueKey('quickReview:false')));
      await tester.pumpAndSettle();

      final tracked = {'quick_review_card': find.textContaining('下滑切换 / 深拉展开')};

      double currentIndex() =>
          find.textContaining('快速回顾 · 2/').evaluate().isNotEmpty ? 1.0 : 0.0;

      recorder.captureCheckpoint(
        state: 'card_0_idle',
        trackedNodes: tracked,
        metrics: {'card_index': currentIndex()},
      );

      // 对抗探索：向下拖动 70px 后反向拉回起点松手
      await recorder.dragHalfwayAndReverse(
        'quick_review_card',
        find.text('抚云间 · 晨雾中的白面鸮'),
        const Offset(0, 70),
      );
      await recorder.advanceClock(const Duration(milliseconds: 100));
      await tester.pumpAndSettle();
      recorder.captureCheckpoint(
        state: 'drag_cancelled_restored',
        trackedNodes: tracked,
        metrics: {'card_index': currentIndex()},
      );

      // 完整超过阈值下滑切换至下一张
      await recorder.dragTarget(
        'quick_review_card',
        find.text('抚云间 · 晨雾中的白面鸮'),
        const Offset(0, 220),
      );
      await recorder.advanceClock(const Duration(milliseconds: 300));
      await tester.pumpAndSettle();
      recorder.captureCheckpoint(
        state: 'card_1_settled',
        trackedNodes: tracked,
        metrics: {'card_index': currentIndex()},
      );

      recorder.writeTraceToFile(
        '$_traceOutDir/04_quick_review_drag_reverse_cancel.json',
      );
    });

    testWidgets('05_bookmark_cue_rapid_double_tap: 连续快速双击收藏与画师胶囊', (
      tester,
    ) async {
      const viewport = Size(1280, 800);
      tester.view.physicalSize = viewport;
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final recorder = FlutterBehavioralParityRecorder(
        tester: tester,
        scenario: '05_bookmark_cue_rapid_double_tap',
        viewport: viewport,
        exploratory: true,
      );

      await tester.pumpWidget(
        MaterialApp(
          theme: VenireTheme.build(
            brightness: Brightness.dark,
            preset: VenirePalettePreset.ptiloSage,
          ),
          home: PtiloInteractiveWorkspace(dispatcher: _NoopDispatcher()),
        ),
      );
      await tester.pumpAndSettle();

      final tracked = {
        'artist_cue_capsule': find.byIcon(Icons.keyboard_arrow_right_rounded),
      };

      final firstHeart = find.byIcon(Icons.favorite_border).first;
      final heartCenter = tester.getCenter(firstHeart);

      recorder.captureCheckpoint(
        state: 'unbookmarked',
        trackedNodes: tracked,
        metrics: {'bookmarked': 0.0},
      );

      // 第一次点击：收藏并弹出画师快跳胶囊
      await recorder.tapTarget('bookmark_button', firstHeart);
      await recorder.advanceClock(const Duration(milliseconds: 50));
      recorder.captureCheckpoint(
        state: 'bookmarked_cue_active',
        trackedNodes: tracked,
        metrics: {
          'bookmarked': find.byIcon(Icons.favorite).evaluate().isNotEmpty
              ? 1.0
              : 0.0,
        },
      );

      // 仅 50ms 后再次点击同一位置取消收藏：胶囊必须立即消失、无残留态
      recorder.recordAction(
        const ParityAction(type: 'tap', target: 'bookmark_button'),
      );
      await tester.tapAt(heartCenter);
      await recorder.advanceClock(const Duration(milliseconds: 300));
      await tester.pumpAndSettle();

      final stillCue = find
          .byIcon(Icons.keyboard_arrow_right_rounded)
          .evaluate()
          .isNotEmpty;
      recorder.captureCheckpoint(
        state: 'unbookmarked_cue_dismissed',
        trackedNodes: tracked,
        metrics: {'bookmarked': stillCue ? 1.0 : 0.0},
      );

      recorder.writeTraceToFile(
        '$_traceOutDir/05_bookmark_cue_rapid_double_tap.json',
      );
    });

    testWidgets('06_theme_switch_while_sheet_open: 弹窗保持打开状态下切换明暗主题', (
      tester,
    ) async {
      const viewport = Size(1280, 800);
      tester.view.physicalSize = viewport;
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final themeMode = ValueNotifier<ThemeMode>(ThemeMode.dark);
      final controller = PtiloWorkspaceController();
      addTearDown(themeMode.dispose);
      addTearDown(controller.dispose);
      final store = PtiloSettingsStore(client: controller.client);
      addTearDown(store.dispose);

      final recorder = FlutterBehavioralParityRecorder(
        tester: tester,
        scenario: '06_theme_switch_while_sheet_open',
        viewport: viewport,
        exploratory: true,
      );

      await tester.pumpWidget(
        ValueListenableBuilder<ThemeMode>(
          valueListenable: themeMode,
          builder: (context, mode, _) => MaterialApp(
            themeMode: mode,
            theme: VenireTheme.build(
              brightness: Brightness.light,
              preset: VenirePalettePreset.ptiloSage,
            ),
            darkTheme: VenireTheme.build(
              brightness: Brightness.dark,
              preset: VenirePalettePreset.ptiloSage,
            ),
            home: Scaffold(
              body: Builder(
                builder: (ctx) => Center(
                  child: FilledButton(
                    key: const ValueKey('open_density_sheet'),
                    onPressed: () => showPtiloFeedDensityPopover(
                      context: ctx,
                      anchorOf: () => _anchorOf(ctx),
                      controller: controller,
                      store: store,
                    ),
                    child: const Text('打开密度面板'),
                  ),
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      final tracked = {'density_sheet': find.textContaining('形态与显示样式')};

      await recorder.tapTarget(
        'open_density_sheet',
        find.byKey(const ValueKey('open_density_sheet')),
      );
      await tester.pumpAndSettle();

      double sheetIsDark() {
        final ctx = tester.element(find.textContaining('形态与显示样式'));
        return Theme.of(ctx).brightness == Brightness.dark ? 1.0 : 0.0;
      }

      recorder.captureCheckpoint(
        state: 'dark_sheet_open',
        trackedNodes: tracked,
        metrics: {'is_dark': sheetIsDark()},
      );

      // 弹窗打开状态下动态切换至浅色主题
      recorder.recordAction(
        const ParityAction(type: 'theme_switch', target: 'brightness_light'),
      );
      themeMode.value = ThemeMode.light;
      await recorder.advanceClock(const Duration(milliseconds: 250));
      await tester.pumpAndSettle();

      recorder.captureCheckpoint(
        state: 'light_sheet_kept_open',
        trackedNodes: tracked,
        metrics: {'is_dark': sheetIsDark()},
      );

      recorder.writeTraceToFile(
        '$_traceOutDir/06_theme_switch_while_sheet_open.json',
      );
    });

    testWidgets('07_quick_review_deep_expand_and_collapse: 深拉展开多卡空间与收起回堆叠', (
      tester,
    ) async {
      const viewport = Size(1280, 800);
      tester.view.physicalSize = viewport;
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final recorder = FlutterBehavioralParityRecorder(
        tester: tester,
        scenario: '07_quick_review_deep_expand_and_collapse',
        viewport: viewport,
      );

      await tester.pumpWidget(
        MaterialApp(
          theme: VenireTheme.build(
            brightness: Brightness.dark,
            preset: VenirePalettePreset.ptiloSage,
          ),
          home: PtiloInteractiveWorkspace(dispatcher: _NoopDispatcher()),
        ),
      );
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const ValueKey('quickReview:false')));
      await tester.pumpAndSettle();

      final tracked = {
        'stack_review_engine': find.byKey(
          const ValueKey('ptilo_stack_review_engine'),
        ),
        'stack_expanded_space': find.byKey(
          const ValueKey('ptilo_stack_expanded_space'),
        ),
        'stack_collapse_button': find.byKey(
          const ValueKey('ptilo_stack_collapse_button'),
        ),
      };

      recorder.captureCheckpoint(
        state: 'collapsed_idle',
        trackedNodes: tracked,
      );

      // 深拉超过展开阈值（460px）并释放
      await recorder.dragTarget(
        'stack_review_engine',
        find.text('抚云间 · 晨雾中的白面鸮'),
        const Offset(0, 460),
      );
      await recorder.advanceClock(const Duration(milliseconds: 700));
      await tester.pumpAndSettle();

      final expandedExists = tracked['stack_expanded_space']!
          .evaluate()
          .isNotEmpty;
      recorder.captureCheckpoint(
        state: expandedExists ? 'expanded_cards_space' : 'stayed_collapsed',
        trackedNodes: tracked,
      );

      if (tracked['stack_collapse_button']!.evaluate().isNotEmpty) {
        await recorder.tapTarget(
          'stack_collapse_button',
          tracked['stack_collapse_button']!,
        );
        await recorder.advanceClock(const Duration(milliseconds: 500));
        await tester.pumpAndSettle();
      }
      recorder.captureCheckpoint(
        state: 'collapsed_after_expand',
        trackedNodes: tracked,
      );

      recorder.writeTraceToFile(
        '$_traceOutDir/07_quick_review_deep_expand_and_collapse.json',
      );
    });

    testWidgets('08_bubble_nested_detail_and_return: 画师气泡内多层作品详情逐级回退且不丢失气泡焦点', (
      tester,
    ) async {
      const viewport = Size(1280, 800);
      final recorder = FlutterBehavioralParityRecorder(
        tester: tester,
        scenario: '08_bubble_nested_detail_and_return',
        viewport: viewport,
      );

      final bubbles = WorkspaceBubbleController();
      addTearDown(bubbles.dispose);

      bubbles.openOrFocus(
        const WorkspaceBubbleItem(
          workspaceId: 'artist:11',
          displayTitle: '白面鸮画师',
          kind: WorkspaceBubbleKind.artist,
        ),
      );
      bubbles.openLocalDetail('artist:11', '401');
      bubbles.openLocalDetail('artist:11', '402');

      recorder.captureCheckpoint(
        state: 'artist_detail_402',
        metrics: {
          'workspace_focused': bubbles.isWorkspaceFocused ? 1.0 : 0.0,
          'local_detail_id':
              double.tryParse(
                bubbles.activeWorkspace?.activeLocalDetailId ?? '',
              ) ??
              0.0,
        },
      );

      recorder.recordAction(
        const ParityAction(type: 'back', target: 'detail_402'),
      );
      bubbles.popOneLevel();
      await recorder.advanceClock(const Duration(milliseconds: 100));
      recorder.captureCheckpoint(
        state: 'artist_detail_401',
        metrics: {
          'workspace_focused': bubbles.isWorkspaceFocused ? 1.0 : 0.0,
          'local_detail_id':
              double.tryParse(
                bubbles.activeWorkspace?.activeLocalDetailId ?? '',
              ) ??
              0.0,
        },
      );

      recorder.recordAction(
        const ParityAction(type: 'back', target: 'detail_401'),
      );
      bubbles.popOneLevel();
      await recorder.advanceClock(const Duration(milliseconds: 100));
      recorder.captureCheckpoint(
        state: 'artist_bubble_grid',
        metrics: {
          'workspace_focused': bubbles.isWorkspaceFocused ? 1.0 : 0.0,
          'local_detail_id':
              double.tryParse(
                bubbles.activeWorkspace?.activeLocalDetailId ?? '',
              ) ??
              0.0,
        },
      );

      recorder.recordAction(
        const ParityAction(type: 'back', target: 'artist_bubble'),
      );
      bubbles.popOneLevel();
      await recorder.advanceClock(const Duration(milliseconds: 100));
      recorder.captureCheckpoint(
        state: 'returned_to_feed_bubble_alive',
        metrics: {
          'workspace_focused': bubbles.isWorkspaceFocused ? 1.0 : 0.0,
          'bubble_count': bubbles.workspaces.length.toDouble(),
        },
      );

      recorder.writeTraceToFile(
        '$_traceOutDir/08_bubble_nested_detail_and_return.json',
      );
    });

    testWidgets(
      '09_bubble_unpinned_novel_vs_pinned_back: 未固定小说返回销毁 vs 固定小说保留',
      (tester) async {
        const viewport = Size(1280, 800);
        final recorder = FlutterBehavioralParityRecorder(
          tester: tester,
          scenario: '09_bubble_unpinned_novel_vs_pinned_back',
          viewport: viewport,
          exploratory: true,
        );

        final bubbles = WorkspaceBubbleController();
        addTearDown(bubbles.dispose);

        bubbles.openOrFocus(
          const WorkspaceBubbleItem(
            workspaceId: 'novel:9001',
            displayTitle: '直接阅读的小说',
            kind: WorkspaceBubbleKind.novel,
            pinnedAsBubble: false,
          ),
        );
        recorder.recordAction(
          const ParityAction(type: 'back', target: 'unpinned_novel'),
        );
        bubbles.popOneLevel();
        recorder.captureCheckpoint(
          state: 'unpinned_novel_dismissed',
          metrics: {
            'workspace_focused': bubbles.isWorkspaceFocused ? 1.0 : 0.0,
            'bubble_count': bubbles.workspaces.length.toDouble(),
          },
        );

        bubbles.openOrFocus(
          const WorkspaceBubbleItem(
            workspaceId: 'novel:9002',
            displayTitle: '主动挂起的小说',
            kind: WorkspaceBubbleKind.novel,
            pinnedAsBubble: false,
          ),
        );
        bubbles.pinWorkspaceAsBubble('novel:9002');
        bubbles.selectWorkspace('novel:9002');
        recorder.recordAction(
          const ParityAction(type: 'back', target: 'pinned_novel'),
        );
        bubbles.popOneLevel();
        await recorder.advanceClock(const Duration(milliseconds: 150));
        recorder.captureCheckpoint(
          state: 'pinned_novel_minimized_kept',
          metrics: {
            'workspace_focused': bubbles.isWorkspaceFocused ? 1.0 : 0.0,
            'bubble_count': bubbles.workspaces.length.toDouble(),
          },
        );

        recorder.recordAction(
          const ParityAction(type: 'dismiss', target: 'pinned_novel'),
        );
        bubbles.dismissWorkspace('novel:9002');
        await recorder.advanceClock(const Duration(milliseconds: 150));
        recorder.captureCheckpoint(
          state: 'pinned_novel_explicit_dismissed',
          metrics: {'bubble_count': bubbles.workspaces.length.toDouble()},
        );

        recorder.writeTraceToFile(
          '$_traceOutDir/09_bubble_unpinned_novel_vs_pinned_back.json',
        );
      },
    );

    testWidgets(
      '10_quick_review_history_undo_and_expand_select: 快速回顾撤销栈与多卡展开点选聚焦',
      (tester) async {
        const viewport = Size(1280, 800);
        tester.view.physicalSize = viewport;
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);

        final recorder = FlutterBehavioralParityRecorder(
          tester: tester,
          scenario: '10_quick_review_history_undo_and_expand_select',
          viewport: viewport,
        );

        await tester.pumpWidget(
          MaterialApp(
            theme: VenireTheme.build(
              brightness: Brightness.dark,
              preset: VenirePalettePreset.ptiloSage,
            ),
            home: PtiloInteractiveWorkspace(dispatcher: _NoopDispatcher()),
          ),
        );
        await tester.pumpAndSettle();

        await tester.tap(find.byKey(const ValueKey('quickReview:false')));
        await tester.pumpAndSettle();

        double currentCardIndex() {
          for (var i = 0; i < 6; i++) {
            if (find.textContaining('快速回顾 · ${i + 1}/').evaluate().isNotEmpty) {
              return i.toDouble();
            }
          }
          return -1.0;
        }

        double canUndoMetric() {
          final btn = tester.widget<IconButton>(
            find.byKey(const ValueKey('ptilo_quick_review_undo_btn')),
          );
          return btn.onPressed != null ? 1.0 : 0.0;
        }

        recorder.captureCheckpoint(
          state: 'initial_no_undo',
          metrics: {
            'card_index': currentCardIndex(),
            'can_undo': canUndoMetric(),
          },
        );

        await recorder.tapTarget(
          'next_btn',
          find.byKey(const ValueKey('ptilo_quick_review_next_btn')),
        );
        await recorder.advanceClock(const Duration(milliseconds: 400));
        await tester.pumpAndSettle();
        recorder.captureCheckpoint(
          state: 'switched_to_1_can_undo',
          metrics: {
            'card_index': currentCardIndex(),
            'can_undo': canUndoMetric(),
          },
        );

        await recorder.tapTarget(
          'undo_btn',
          find.byKey(const ValueKey('ptilo_quick_review_undo_btn')),
        );
        await recorder.advanceClock(const Duration(milliseconds: 400));
        await tester.pumpAndSettle();
        recorder.captureCheckpoint(
          state: 'undone_to_0_no_undo',
          metrics: {
            'card_index': currentCardIndex(),
            'can_undo': canUndoMetric(),
          },
        );

        await recorder.dragTarget(
          'stack_review_engine',
          find.text('抚云间 · 晨雾中的白面鸮'),
          const Offset(0, 460),
        );
        await recorder.advanceClock(const Duration(milliseconds: 400));
        await tester.pumpAndSettle();

        final thirdCardId = PtiloWorkspaceController.catalog[2].id;
        final thirdFinder = find.byKey(
          ValueKey('ptilo_stack_expanded_card_$thirdCardId'),
        );
        await tester.drag(find.byType(ListView).last, const Offset(0, -220));
        await tester.pumpAndSettle();
        if (thirdFinder.evaluate().isNotEmpty) {
          await tester.ensureVisible(thirdFinder);
          await tester.pumpAndSettle();
          await recorder.tapTarget('select_card_2', thirdFinder);
          await recorder.advanceClock(const Duration(milliseconds: 300));
          await tester.pumpAndSettle();
        }

        final tracked = {
          'stack_review_engine': find.byKey(
            const ValueKey('ptilo_stack_review_engine'),
          ),
          'stack_expanded_space': find.byKey(
            const ValueKey('ptilo_stack_expanded_space'),
          ),
        };
        recorder.captureCheckpoint(
          state: 'expanded_selected_card_2',
          trackedNodes: tracked,
          metrics: {'card_index': currentCardIndex()},
        );

        recorder.writeTraceToFile(
          '$_traceOutDir/10_quick_review_history_undo_and_expand_select.json',
        );
      },
    );
  });
}

Rect? _anchorOf(BuildContext context) {
  final box = context.findRenderObject() as RenderBox?;
  if (box == null || !box.hasSize) return null;
  return box.localToGlobal(Offset.zero) & box.size;
}
