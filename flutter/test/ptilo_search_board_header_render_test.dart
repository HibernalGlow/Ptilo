import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_bar_and_controls.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_view.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 回归：桌面宽度看板态下，「搜索小组件看板」标题上方的
/// 搜索/本地 tab 行与图源作用域条必须真实渲染，不得只占位留黑。
void main() {
  testWidgets('桌面看板态顶部 tab 行与图源条正常渲染且无 build 异常', (tester) async {
    await tester.binding.setSurfaceSize(const Size(940, 780));
    addTearDown(() => tester.binding.setSurfaceSize(null));

    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(),
    );
    addTearDown(controller.dispose);

    final errors = <FlutterErrorDetails>[];
    final previous = FlutterError.onError;
    FlutterError.onError = errors.add;
    addTearDown(() => FlutterError.onError = previous);

    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: VenireTheme.build(brightness: Brightness.dark),
          home: Scaffold(
            body: AnimatedBuilder(
              animation: controller,
              builder: (context, _) => PtiloSearchView(
                controller: controller,
                onOpenDetail: (_, {int page = 0}) {},
                isFloatingWindow: true,
                onMinimizeBubble: () {},
                onCloseBubble: () {},
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pump(const Duration(milliseconds: 500));

    FlutterError.onError = previous;
    for (final e in errors) {
      // ignore: avoid_print
      print('BUILD ERROR: ${e.exceptionAsString()}\n${e.context}');
    }
    expect(errors, isEmpty);
    expect(find.byKey(const ValueKey('ptilo_search_top_tabs')), findsOneWidget);
    expect(find.byType(PtiloSearchSourceScopeStrip), findsOneWidget);
    expect(find.text('搜索小组件看板'), findsOneWidget);

    final tabsBox = tester.getRect(
      find.byKey(const ValueKey('ptilo_search_top_tabs')),
    );
    final titleBox = tester.getRect(find.text('搜索小组件看板'));
    expect(tabsBox.height, greaterThan(20));
    expect(tabsBox.bottom, lessThan(titleBox.top));

    await expectLater(
      find.byType(PtiloSearchView),
      matchesGoldenFile('goldens/tmp_search_board_header.png'),
    );
  });
}
