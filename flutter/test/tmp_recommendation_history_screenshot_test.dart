import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommendation_history_page.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

void main() {
  for (final brightness in [Brightness.light, Brightness.dark]) {
    testWidgets('recommendation history ${brightness.name} screenshot', (
      tester,
    ) async {
      tester.view.physicalSize = const Size(360, 800);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      final transport = _ScreenshotTransport();
      final controller = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(controller.dispose);
      controller.resetRecommendationAccount(42);
      final key = GlobalKey();
      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            theme: ThemeData(
              brightness: brightness,
              colorScheme: ColorScheme.fromSeed(
                seedColor: Colors.indigo,
                brightness: brightness,
              ),
            ),
            home: Scaffold(
              body: SafeArea(
                child: RepaintBoundary(
                  key: key,
                  child: PtiloRecommendationHistoryView(
                    controller: controller,
                    onOpenDetail: (_) {},
                  ),
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
      final boundary =
          key.currentContext!.findRenderObject()! as RenderRepaintBoundary;
      final image = await boundary.toImage();
      final bytes = await image.toByteData(format: ui.ImageByteFormat.png);
      await File('/tmp/venire-recommendation-history-${brightness.name}.png')
          .writeAsBytes(bytes!.buffer.asUint8List());
      await tester.pumpWidget(const SizedBox.shrink());
    });
  }
}

final class _ScreenshotTransport implements PtiloCoreTransport {
  @override
  String get transportName => 'rust-frb-recommendation-history-screenshot';
  @override
  bool get isConnected => true;
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    final data = switch (method) {
      'recommendation_history.list' => {
        'entries': [
          {
            'batch': {
              'id': 'abcde123-4567-4321-abcd-1234567890ab',
              'recommendationType': 'illust',
              'createdAt': 1800000000000,
              'itemCount': 42,
              'status': 'COMPLETE',
              'pageCount': 3,
              'source': 'pixiv',
              'nextCursor': null,
            },
            'preview': <Object?>[],
          },
        ],
      },
      _ => <String, Object?>{},
    };
    return PtiloBridgeResponse(
      id: 'screenshot',
      ok: true,
      result: {'ok': true, 'data': data},
    );
  }
}
