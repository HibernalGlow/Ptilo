import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_sync_action.dart';
import 'package:ptilo_flutter/workspace/ptilo_sync_status_scope.dart';
import 'package:venire_design_system/venire_design_system.dart';

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  Widget host(
    PtiloSyncStatus status, {
    VenireImageLoadIndicatorStyle indicatorStyle =
        VenireImageLoadIndicatorStyle.wavyRing,
  }) {
    return TranslationProvider(
      child: MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.dark),
        home: VenireImageLoadFrameScope(
          config: VenireImageLoadFrameConfig(indicatorStyle: indicatorStyle),
          child: Scaffold(
            body: Center(
              child: PtiloSyncStatusScope(
                status: status,
                child: const PtiloSyncActionGlyph(),
              ),
            ),
          ),
        ),
      ),
    );
  }

  testWidgets('待同步数量以角标展示并在超过 99 时收敛为 99+', (tester) async {
    await tester.pumpWidget(
      host(const PtiloSyncStatus(pendingCount: 7, configured: true)),
    );
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_sync_pending_badge')),
      findsOneWidget,
    );
    expect(find.text('7'), findsOneWidget);

    await tester.pumpWidget(
      host(const PtiloSyncStatus(pendingCount: 120, configured: true)),
    );
    await tester.pumpAndSettle();
    expect(find.text('99+'), findsOneWidget);
  });

  testWidgets('无待上传记录时不显示角标', (tester) async {
    await tester.pumpWidget(host(const PtiloSyncStatus(configured: true)));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_sync_pending_badge')),
      findsNothing,
    );
  });

  testWidgets('同步中复用详情页 M3E 加载样式且不再旋转云朵图标', (tester) async {
    const syncing = PtiloSyncStatus(
      phase: PtiloSyncPhase.syncing,
      configured: true,
    );

    await tester.pumpWidget(
      host(syncing, indicatorStyle: VenireImageLoadIndicatorStyle.wavyRing),
    );
    await tester.pump();
    expect(find.byKey(const ValueKey(PtiloSyncPhase.syncing)), findsOneWidget);
    expect(find.byKey(const ValueKey('ptilo_sync_wavy_ring')), findsOneWidget);
    expect(
      find.byKey(const ValueKey('ptilo_sync_static_cloud')),
      findsOneWidget,
    );
    expect(
      find.ancestor(
        of: find.byKey(const ValueKey('ptilo_sync_static_cloud')),
        matching: find.byType(RotationTransition),
      ),
      findsNothing,
    );
    expect(tester.takeException(), isNull);

    await tester.pumpWidget(
      host(syncing, indicatorStyle: VenireImageLoadIndicatorStyle.circularRing),
    );
    await tester.pump();
    expect(
      find.byKey(const ValueKey('ptilo_sync_circular_ring')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('ptilo_sync_static_cloud')),
      findsOneWidget,
    );

    await tester.pumpWidget(
      host(syncing, indicatorStyle: VenireImageLoadIndicatorStyle.wavyBar),
    );
    await tester.pump();
    expect(find.byKey(const ValueKey('ptilo_sync_wavy_bar')), findsOneWidget);
    expect(
      find.byKey(const ValueKey('ptilo_sync_static_cloud')),
      findsOneWidget,
    );
    expect(tester.takeException(), isNull);

    await tester.pumpWidget(
      host(syncing, indicatorStyle: VenireImageLoadIndicatorStyle.morphShape),
    );
    await tester.pump();
    expect(
      find.byKey(const ValueKey('ptilo_sync_morph_indicator')),
      findsOneWidget,
    );
    expect(tester.takeException(), isNull);

    await tester.pumpWidget(
      host(syncing, indicatorStyle: VenireImageLoadIndicatorStyle.percentOnly),
    );
    await tester.pump();
    expect(
      find.byKey(const ValueKey('ptilo_sync_morph_indicator')),
      findsOneWidget,
    );
    expect(tester.takeException(), isNull);

    await tester.pumpWidget(
      host(
        const PtiloSyncStatus(phase: PtiloSyncPhase.success, configured: true),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey(PtiloSyncPhase.success)), findsOneWidget);
    expect(find.byKey(const ValueKey('ptilo_sync_wavy_ring')), findsNothing);
  });

  testWidgets('同步失败切换到错误图标并触发抖动', (tester) async {
    await tester.pumpWidget(
      host(
        const PtiloSyncStatus(phase: PtiloSyncPhase.failure, configured: true),
      ),
    );
    await tester.pump();
    expect(find.byKey(const ValueKey(PtiloSyncPhase.failure)), findsOneWidget);
    expect(find.byType(Transform), findsWidgets);
  });
}
