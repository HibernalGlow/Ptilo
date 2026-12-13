import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_controller.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart' as i18n;
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';

final class _Dispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      const CapabilityResult.ok(handledByModuleId: 'rossi');
}

void main() {
  testWidgets(
    'macOS debug startup defers Pawchive keychain access until requested',
    (tester) async {
      tester.view.physicalSize = const Size(1280, 800);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      const channel = MethodChannel(
        'plugins.it_nomads.com/flutter_secure_storage',
      );
      final messenger = tester.binding.defaultBinaryMessenger;
      final reads = <String>[];
      final loginKeychainReads = <String>[];
      messenger.setMockMethodCallHandler(channel, (call) async {
        if (call.method == 'read') {
          final key = call.arguments['key'] as String;
          reads.add(key);
          if (call.arguments['options']['usesDataProtectionKeychain'] !=
              'true') {
            loginKeychainReads.add(key);
          }
        }
        return null;
      });
      addTearDown(() => messenger.setMockMethodCallHandler(channel, null));
      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      await tester.pumpWidget(
        i18n.TranslationProvider(
          child: MaterialApp(
            theme: VenireTheme.build(
              brightness: Brightness.light,
              preset: VenirePalettePreset.ptiloSage,
            ),
            home: PtiloInteractiveWorkspace(
              dispatcher: _Dispatcher(),
              client: client,
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(reads, isNotEmpty);
      expect(reads, isNot(contains(ptiloPawchiveCookieKey)));
      expect(loginKeychainReads, isEmpty);
      await tester.pumpWidget(const SizedBox.shrink());
    },
    variant: const TargetPlatformVariant(<TargetPlatform>{
      TargetPlatform.macOS,
    }),
  );
}
