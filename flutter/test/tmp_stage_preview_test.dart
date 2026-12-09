import 'dart:io';
import 'dart:ui' show ImageByteFormat;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_browse_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_pulse_qr_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

const _goldenFontFamily = 'VenireGoldenCJK';
const _captureKey = ValueKey('stage_capture');

Future<void> _ensureFonts() async {
  final cjkFile = File('/System/Library/Fonts/Hiragino Sans GB.ttc');
  if (cjkFile.existsSync()) {
    final loader = FontLoader(_goldenFontFamily);
    loader.addFont(
      Future.value(ByteData.sublistView(await cjkFile.readAsBytes())),
    );
    await loader.load();
  }
  final iconsFile = File(
    '/Users/glow/.local/share/mise/installs/flutter/3.50.0/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
  );
  if (iconsFile.existsSync()) {
    final iconLoader = FontLoader('MaterialIcons');
    iconLoader.addFont(
      Future.value(ByteData.sublistView(await iconsFile.readAsBytes())),
    );
    await iconLoader.load();
  }
}

ThemeData _theme() {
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

Widget _wrap(Widget child) {
  final scheme = _theme().colorScheme;
  return RepaintBoundary(
    key: _captureKey,
    child: TranslationProvider(
      child: MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: _theme(),
        home: VenireExpressiveThemeBridge(
          child: Material(
            color: scheme.surfaceContainerLow,
            child: Align(
              alignment: Alignment.topCenter,
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 600),
                child: SingleChildScrollView(
                  padding: const EdgeInsets.all(16),
                  child: child,
                ),
              ),
            ),
          ),
        ),
      ),
    ),
  );
}

Future<void> _snap(WidgetTester tester, String name) async {
  for (var i = 0; i < 16; i++) {
    await tester.pump(const Duration(milliseconds: 50));
  }
  final boundary = tester.renderObject<RenderRepaintBoundary>(
    find.byKey(_captureKey),
  );
  final image = boundary.toImageSync(pixelRatio: 2.0);
  final bytes = await image.toByteData(format: ImageByteFormat.png);
  image.dispose();
  File('/tmp/stage_$name.png').writeAsBytesSync(bytes!.buffer.asUint8List());
}

Future<void> _renderOne(
  WidgetTester tester,
  String name,
  Widget Function(PtiloSettingsStore store) build,
) async {
  tester.view.physicalSize = const Size(640, 1400);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(tester.view.reset);

  final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
  final store = PtiloSettingsStore(client: client);
  addTearDown(store.dispose);

  await tester.pumpWidget(_wrap(build(store)));
  await _snap(tester, name);
}

void main() {
  setUpAll(() async {
    LocaleSettings.setLocale(AppLocale.zhCn);
    await _ensureFonts();
  });

  testWidgets(
    'browse',
    (t) => _renderOne(
      t,
      'browse',
      (s) => PtiloBrowseSandboxStage(settingsStore: s),
    ),
    timeout: const Timeout(Duration(seconds: 60)),
  );

  testWidgets(
    'pulse',
    (t) => _renderOne(
      t,
      'pulse',
      (s) => PtiloPulseNotificationStage(settingsStore: s),
    ),
    timeout: const Timeout(Duration(seconds: 60)),
  );

  testWidgets(
    'qr',
    (t) => _renderOne(
      t,
      'qr',
      (s) => PtiloQuickReviewBatchStage(settingsStore: s),
    ),
    timeout: const Timeout(Duration(seconds: 60)),
  );
}
