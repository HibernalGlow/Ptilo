///
/// Generated file. Do not edit.
///
// coverage:ignore-file
// ignore_for_file: type=lint, unused_import
// dart format off

import 'detail_strings.g.dart';
import 'package:intl/intl.dart';
import 'package:slang/generated.dart';

// Path: <root>
class TranslationsEnUs extends Translations with BaseTranslations<DetailTranslationLocale, Translations> {
	/// You can call this constructor and build your own translation instance of this locale.
	/// Constructing via the enum [DetailTranslationLocale.build] is preferred.
	TranslationsEnUs({Map<String, Node>? overrides, PluralResolver? cardinalResolver, PluralResolver? ordinalResolver, TranslationMetadata<DetailTranslationLocale, Translations>? meta})
		: assert(overrides == null, 'Set "translation_overrides: true" in order to enable this feature.'),
		  _meta = meta ?? TranslationMetadata(
		    locale: DetailTranslationLocale.enUs,
		    overrides: overrides ?? {},
		    cardinalResolver: cardinalResolver,
		    ordinalResolver: ordinalResolver,
		  ),
		  super(cardinalResolver: cardinalResolver, ordinalResolver: ordinalResolver) {
		_meta.setFlatMapFunction(_flatMapFunction);
	}

	/// Metadata for the translations of <en-US>.
	final TranslationMetadata<DetailTranslationLocale, Translations> _meta;
	@override TranslationMetadata<DetailTranslationLocale, Translations> get $meta => _meta;

	/// Access flat map
	@override dynamic operator[](String key) => _meta.getTranslation(key) ?? super[key];

	late final TranslationsEnUs _root = this; // ignore: unused_field

	@override
	TranslationsEnUs $copyWith({TranslationMetadata<DetailTranslationLocale, Translations>? meta}) => TranslationsEnUs(meta: meta ?? this.$meta);

	// Translations
	@override late final _Translations$ptilo$en_US ptilo = _Translations$ptilo$en_US._(_root);
}

// Path: ptilo
class _Translations$ptilo$en_US extends Translations$ptilo$zh_CN {
	_Translations$ptilo$en_US._(TranslationsEnUs root) : this._root = root, super.internal(root);

	final TranslationsEnUs _root; // ignore: unused_field

	// Translations
	@override String get translate => 'Translate details';
	@override String get translating => 'Translating';
	@override String get original => 'Show original';
	@override String get retry => 'Retry translation';
	@override String get engine => 'Choose translation engine';
	@override String get google => 'Google Web Translate (free, online)';
	@override String get apple => 'Apple system translation (Japanese source)';
	@override String get local => 'Local model';
	@override String get configureLocal => 'Configure local model';
	@override String get endpoint => 'Local OpenAI-compatible server URL';
	@override String get model => 'Model name';
	@override String get localHint => 'Start a local inference server first. For Ollama, use http://127.0.0.1:11434/v1.';
	@override String get cancel => 'Cancel';
	@override String get apply => 'Translate';
	@override String get languagePack => 'Download Japanese and the target language for translation in macOS first.';
	@override String get unavailable => 'Apple system translation is unavailable in this host (requires macOS 26 or later).';
	@override String get unsupported => 'Apple system translation does not support this language pair.';
	@override String get failed => 'Translation failed. Showing the original. Retry or switch engines.';
}

/// The flat map containing all translations for locale <en-US>.
/// Only for edge cases! For simple maps, use the map function of this library.
///
/// The Dart AOT compiler has issues with very large switch statements,
/// so the map is split into smaller functions (512 entries each).
extension on TranslationsEnUs {
	dynamic _flatMapFunction(String path) {
		return switch (path) {
			'ptilo.translate' => 'Translate details',
			'ptilo.translating' => 'Translating',
			'ptilo.original' => 'Show original',
			'ptilo.retry' => 'Retry translation',
			'ptilo.engine' => 'Choose translation engine',
			'ptilo.google' => 'Google Web Translate (free, online)',
			'ptilo.apple' => 'Apple system translation (Japanese source)',
			'ptilo.local' => 'Local model',
			'ptilo.configureLocal' => 'Configure local model',
			'ptilo.endpoint' => 'Local OpenAI-compatible server URL',
			'ptilo.model' => 'Model name',
			'ptilo.localHint' => 'Start a local inference server first. For Ollama, use http://127.0.0.1:11434/v1.',
			'ptilo.cancel' => 'Cancel',
			'ptilo.apply' => 'Translate',
			'ptilo.languagePack' => 'Download Japanese and the target language for translation in macOS first.',
			'ptilo.unavailable' => 'Apple system translation is unavailable in this host (requires macOS 26 or later).',
			'ptilo.unsupported' => 'Apple system translation does not support this language pair.',
			'ptilo.failed' => 'Translation failed. Showing the original. Retry or switch engines.',
			_ => null,
		};
	}
}
