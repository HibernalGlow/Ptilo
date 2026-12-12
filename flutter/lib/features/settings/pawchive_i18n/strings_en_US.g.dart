///
/// Generated file. Do not edit.
///
// coverage:ignore-file
// ignore_for_file: type=lint, unused_import
// dart format off

import 'package:intl/intl.dart';
import 'package:slang/generated.dart';
import 'strings.g.dart';

// Path: <root>
class TranslationsEnUs extends Translations with BaseTranslations<AppLocale, Translations> {
	/// You can call this constructor and build your own translation instance of this locale.
	/// Constructing via the enum [AppLocale.build] is preferred.
	TranslationsEnUs({Map<String, Node>? overrides, PluralResolver? cardinalResolver, PluralResolver? ordinalResolver, TranslationMetadata<AppLocale, Translations>? meta})
		: assert(overrides == null, 'Set "translation_overrides: true" in order to enable this feature.'),
		  _meta = meta ?? TranslationMetadata(
		    locale: AppLocale.enUs,
		    overrides: overrides ?? {},
		    cardinalResolver: cardinalResolver,
		    ordinalResolver: ordinalResolver,
		  ),
		  super(cardinalResolver: cardinalResolver, ordinalResolver: ordinalResolver) {
		_meta.setFlatMapFunction(_flatMapFunction);
	}

	/// Metadata for the translations of <en-US>.
	final TranslationMetadata<AppLocale, Translations> _meta;
	@override TranslationMetadata<AppLocale, Translations> get $meta => _meta;

	/// Access flat map
	@override dynamic operator[](String key) => _meta.getTranslation(key) ?? super[key];

	late final TranslationsEnUs _root = this; // ignore: unused_field

	@override
	TranslationsEnUs $copyWith({TranslationMetadata<AppLocale, Translations>? meta}) => TranslationsEnUs(meta: meta ?? this.$meta);

	// Translations
	@override String get creatorDirectory => 'Creator directory';
	@override String get creators => 'Creators';
	@override String get importCreators => 'Import favorite creators';
	@override String get pushCreators => 'Upload favorite creators';
	@override String get importWorks => 'Import favorite works';
	@override String get workFavoritesEmpty => 'No favorite works on Pawchive';
	@override String worksImported({required Object added, required Object existing}) => 'Added ${added} works to cross-source bookmarks. ${existing} already saved.';
	@override String worksSkipped({required Object count}) => 'Skipped ${count} works with missing identifiers.';
	@override String get favoriteCreators => 'Creators';
	@override String get favoriteWorks => 'Works';
	@override String get noSavedWorks => 'No saved works yet';
	@override String get favoriteWorksLoadFailed => 'Could not load favorite works';
	@override String get syncWorks => 'Sync works from Pawchive';
}

/// The flat map containing all translations for locale <en-US>.
/// Only for edge cases! For simple maps, use the map function of this library.
///
/// The Dart AOT compiler has issues with very large switch statements,
/// so the map is split into smaller functions (512 entries each).
extension on TranslationsEnUs {
	dynamic _flatMapFunction(String path) {
		return switch (path) {
			'creatorDirectory' => 'Creator directory',
			'creators' => 'Creators',
			'importCreators' => 'Import favorite creators',
			'pushCreators' => 'Upload favorite creators',
			'importWorks' => 'Import favorite works',
			'workFavoritesEmpty' => 'No favorite works on Pawchive',
			'worksImported' => ({required Object added, required Object existing}) => 'Added ${added} works to cross-source bookmarks. ${existing} already saved.',
			'worksSkipped' => ({required Object count}) => 'Skipped ${count} works with missing identifiers.',
			'favoriteCreators' => 'Creators',
			'favoriteWorks' => 'Works',
			'noSavedWorks' => 'No saved works yet',
			'favoriteWorksLoadFailed' => 'Could not load favorite works',
			'syncWorks' => 'Sync works from Pawchive',
			_ => null,
		};
	}
}
