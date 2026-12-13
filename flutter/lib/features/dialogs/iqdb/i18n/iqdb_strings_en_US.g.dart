///
/// Generated file. Do not edit.
///
// coverage:ignore-file
// ignore_for_file: type=lint, unused_import
// dart format off

import 'iqdb_strings.g.dart';
import 'package:intl/intl.dart';
import 'package:slang/generated.dart';

// Path: <root>
class TranslationsEnUs with BaseTranslations<IqdbLocale, Translations> implements Translations {
	/// You can call this constructor and build your own translation instance of this locale.
	/// Constructing via the enum [IqdbLocale.build] is preferred.
	TranslationsEnUs({Map<String, Node>? overrides, PluralResolver? cardinalResolver, PluralResolver? ordinalResolver, TranslationMetadata<IqdbLocale, Translations>? meta})
		: assert(overrides == null, 'Set "translation_overrides: true" in order to enable this feature.'),
		  _meta = meta ?? TranslationMetadata(
		    locale: IqdbLocale.enUs,
		    overrides: overrides ?? {},
		    cardinalResolver: cardinalResolver,
		    ordinalResolver: ordinalResolver,
		  ) {
		_meta.setFlatMapFunction(_flatMapFunction);
	}

	/// Metadata for the translations of <en-US>.
	final TranslationMetadata<IqdbLocale, Translations> _meta;
	@override TranslationMetadata<IqdbLocale, Translations> get $meta => _meta;

	/// Access flat map
	@override dynamic operator[](String key) => _meta.getTranslation(key);

	late final TranslationsEnUs _root = this; // ignore: unused_field

	@override 
	TranslationsEnUs $copyWith({TranslationMetadata<IqdbLocale, Translations>? meta}) => TranslationsEnUs(meta: meta ?? this.$meta);

	// Translations
	@override String get notice => 'Send a thumbnail of this image to IQDB';
	@override String get search => 'Search';
	@override String get title => 'IQDB image search';
	@override String get original => 'Current image';
	@override String get open => 'Open post';
	@override String get empty => 'No matches found';
	@override String get error => 'Search failed. Check your connection or try another image.';
	@override String get retry => 'Retry';
	@override String get unsupported => 'Post details unavailable for this site';
	@override String get loading => 'Searching IQDB…';
}

/// The flat map containing all translations for locale <en-US>.
/// Only for edge cases! For simple maps, use the map function of this library.
///
/// The Dart AOT compiler has issues with very large switch statements,
/// so the map is split into smaller functions (512 entries each).
extension on TranslationsEnUs {
	dynamic _flatMapFunction(String path) {
		return switch (path) {
			'notice' => 'Send a thumbnail of this image to IQDB',
			'search' => 'Search',
			'title' => 'IQDB image search',
			'original' => 'Current image',
			'open' => 'Open post',
			'empty' => 'No matches found',
			'error' => 'Search failed. Check your connection or try another image.',
			'retry' => 'Retry',
			'unsupported' => 'Post details unavailable for this site',
			'loading' => 'Searching IQDB…',
			_ => null,
		};
	}
}
