/// Generated file. Do not edit.
///
/// Source: i18n
/// To regenerate, run: `dart run slang`
///
/// Locales: 2
/// Strings: 222 (111 per locale)
///
/// Built on 2026-12-17 at 10:23 UTC

// coverage:ignore-file
// ignore_for_file: type=lint, unused_import
// dart format off

import 'package:intl/intl.dart';
import 'package:slang/generated.dart';
import 'package:slang/slang.dart';
export 'package:slang/slang.dart';

import 'detail_strings_en_US.g.dart' as l_en_US;
part 'detail_strings_zh_CN.g.dart';

/// Supported locales.
///
/// Usage:
/// - LocaleSettings.setLocale(DetailTranslationLocale.zhCn) // set locale
/// - Locale locale = DetailTranslationLocale.zhCn.flutterLocale // get flutter locale from enum
/// - if (LocaleSettings.currentLocale == DetailTranslationLocale.zhCn) // locale check
enum DetailTranslationLocale with BaseAppLocale<DetailTranslationLocale, Translations> {
	zhCn(languageCode: 'zh', countryCode: 'CN'),
	enUs(languageCode: 'en', countryCode: 'US');

	const DetailTranslationLocale({
		required this.languageCode,
		this.scriptCode, // ignore: unused_element, unused_element_parameter
		this.countryCode, // ignore: unused_element, unused_element_parameter
	});

	@override final String languageCode;
	@override final String? scriptCode;
	@override final String? countryCode;

	@override
	Future<Translations> build({
		Map<String, Node>? overrides,
		PluralResolver? cardinalResolver,
		PluralResolver? ordinalResolver,
	}) async {
		return buildSync(
			overrides: overrides,
			cardinalResolver: cardinalResolver,
			ordinalResolver: ordinalResolver,
		);
	}

	@override
	Translations buildSync({
		Map<String, Node>? overrides,
		PluralResolver? cardinalResolver,
		PluralResolver? ordinalResolver,
	}) {
		switch (this) {
			case DetailTranslationLocale.zhCn:
				return TranslationsZhCn(
					overrides: overrides,
					cardinalResolver: cardinalResolver,
					ordinalResolver: ordinalResolver,
				);
			case DetailTranslationLocale.enUs:
				return l_en_US.TranslationsEnUs(
					overrides: overrides,
					cardinalResolver: cardinalResolver,
					ordinalResolver: ordinalResolver,
				);
		}
	}

	/// Gets current instance managed by [LocaleSettings].
	Translations get translations => LocaleSettings.instance.getTranslations(this);
}

/// Method A: Simple
///
/// No rebuild after locale change.
/// Translation happens during initialization of the widget (call of detailTranslations).
/// Configurable via 'translate_var'.
///
/// Usage:
/// String a = detailTranslations.someKey.anotherKey;
/// String b = detailTranslations['someKey.anotherKey']; // Only for edge cases!
Translations get detailTranslations => LocaleSettings.instance.currentTranslations;

/// Manages all translation instances and the current locale
class LocaleSettings extends BaseLocaleSettings<DetailTranslationLocale, Translations> {
	LocaleSettings._() : super(
		utils: AppLocaleUtils.instance,
		lazy: false,
	);

	static final instance = LocaleSettings._();

	// static aliases (checkout base methods for documentation)
	static DetailTranslationLocale get currentLocale => instance.currentLocale;
	static Stream<DetailTranslationLocale> getLocaleStream() => instance.getLocaleStream();
	static Future<DetailTranslationLocale> setLocale(DetailTranslationLocale locale, {bool? listenToDeviceLocale = false}) => instance.setLocale(locale, listenToDeviceLocale: listenToDeviceLocale);
	static Future<DetailTranslationLocale> setLocaleRaw(String rawLocale, {bool? listenToDeviceLocale = false}) => instance.setLocaleRaw(rawLocale, listenToDeviceLocale: listenToDeviceLocale);
	static Future<void> setPluralResolver({String? language, DetailTranslationLocale? locale, PluralResolver? cardinalResolver, PluralResolver? ordinalResolver}) => instance.setPluralResolver(
		language: language,
		locale: locale,
		cardinalResolver: cardinalResolver,
		ordinalResolver: ordinalResolver,
	);

	// synchronous versions
	static DetailTranslationLocale setLocaleSync(DetailTranslationLocale locale, {bool? listenToDeviceLocale = false}) => instance.setLocaleSync(locale, listenToDeviceLocale: listenToDeviceLocale);
	static DetailTranslationLocale setLocaleRawSync(String rawLocale, {bool? listenToDeviceLocale = false}) => instance.setLocaleRawSync(rawLocale, listenToDeviceLocale: listenToDeviceLocale);
	static void setPluralResolverSync({String? language, DetailTranslationLocale? locale, PluralResolver? cardinalResolver, PluralResolver? ordinalResolver}) => instance.setPluralResolverSync(
		language: language,
		locale: locale,
		cardinalResolver: cardinalResolver,
		ordinalResolver: ordinalResolver,
	);
}

/// Provides utility functions without any side effects.
class AppLocaleUtils extends BaseAppLocaleUtils<DetailTranslationLocale, Translations> {
	AppLocaleUtils._() : super(
		baseLocale: DetailTranslationLocale.zhCn,
		locales: DetailTranslationLocale.values,
	);

	static final instance = AppLocaleUtils._();

	// static aliases (checkout base methods for documentation)
	static DetailTranslationLocale parse(String rawLocale) => instance.parse(rawLocale);
	static DetailTranslationLocale parseLocaleParts({required String languageCode, String? scriptCode, String? countryCode}) => instance.parseLocaleParts(languageCode: languageCode, scriptCode: scriptCode, countryCode: countryCode);
	static List<String> get supportedLocalesRaw => instance.supportedLocalesRaw;
}
