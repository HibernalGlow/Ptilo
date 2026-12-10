import 'package:flutter/widgets.dart';

import 'i18n/strings.g.dart';

/// Exposes the effective Ptilo locale to the root shell and to Ptilo widgets.
/// Mount once above the app's Navigator so pushed routes use the same locale.
class PtiloLocaleHost extends StatelessWidget {
  const PtiloLocaleHost({super.key, required this.builder});

  final Widget Function(BuildContext context, Locale locale) builder;

  static List<Locale> get supportedLocales => AppLocaleUtils.supportedLocales;

  static Future<void> initialize() async {
    await LocaleSettings.setLocale(AppLocale.zhCn);
  }

  @override
  Widget build(BuildContext context) => TranslationProvider(
    child: Builder(
      builder: (context) =>
          builder(context, TranslationProvider.of(context).flutterLocale),
    ),
  );
}
