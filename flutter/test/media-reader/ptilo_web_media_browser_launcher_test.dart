import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_browser.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_models.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

final class _FakeBrowserLauncher implements PtiloWebMediaBrowserLauncher {
  Uri? initialUrl;
  ValueChanged<PtiloWebMediaScanResult>? onMediaSelected;

  @override
  Widget buildBrowser({
    required Uri initialUrl,
    required ValueChanged<PtiloWebMediaScanResult> onMediaSelected,
    Widget? toolbarTrailing,
  }) {
    this.initialUrl = initialUrl;
    this.onMediaSelected = onMediaSelected;
    return const Center(child: Text('fake browser surface'));
  }
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets('launcher receives initial URL and selection callback', (
    tester,
  ) async {
    final launcher = _FakeBrowserLauncher();
    PtiloWebMediaScanResult? received;
    const result = PtiloWebMediaScanResult(items: []);
    await tester.pumpWidget(
      MaterialApp(
        home: TranslationProvider(
          child: PtiloWebMediaBrowserPage(
            initialUrl: Uri.parse('https://example.test/article'),
            launcher: launcher,
            onMediaSelected: (value) => received = value,
          ),
        ),
      ),
    );

    expect(launcher.initialUrl, Uri.parse('https://example.test/article'));
    expect(find.text('fake browser surface'), findsOneWidget);
    launcher.onMediaSelected!(result);
    expect(received, same(result));
  });

  testWidgets('unavailable Otoban adapter displays an explicit state', (
    tester,
  ) async {
    await tester.pumpWidget(
      MaterialApp(
        home: TranslationProvider(
          child: PtiloWebMediaBrowserPage(
            initialUrl: Uri.parse('https://example.test'),
            launcher: const PtiloUnavailableWebMediaBrowserLauncher(),
            onMediaSelected: (_) {},
          ),
        ),
      ),
    );

    expect(find.text('网页浏览器尚未接入'), findsOneWidget);
    expect(find.textContaining('Otoban 浏览器适配器'), findsOneWidget);
  });
}
