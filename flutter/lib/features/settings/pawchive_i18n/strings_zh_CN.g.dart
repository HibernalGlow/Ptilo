///
/// Generated file. Do not edit.
///
// coverage:ignore-file
// ignore_for_file: type=lint, unused_import
// dart format off

part of 'strings.g.dart';

// Path: <root>
typedef TranslationsZhCn = Translations; // ignore: unused_element
class Translations with BaseTranslations<AppLocale, Translations> {
	/// You can call this constructor and build your own translation instance of this locale.
	/// Constructing via the enum [AppLocale.build] is preferred.
	Translations({Map<String, Node>? overrides, PluralResolver? cardinalResolver, PluralResolver? ordinalResolver, TranslationMetadata<AppLocale, Translations>? meta})
		: assert(overrides == null, 'Set "translation_overrides: true" in order to enable this feature.'),
		  _meta = meta ?? TranslationMetadata(
		    locale: AppLocale.zhCn,
		    overrides: overrides ?? {},
		    cardinalResolver: cardinalResolver,
		    ordinalResolver: ordinalResolver,
		  ) {
		_meta.setFlatMapFunction(_flatMapFunction);
	}

	/// Metadata for the translations of <zh-CN>.
	final TranslationMetadata<AppLocale, Translations> _meta;
	@override TranslationMetadata<AppLocale, Translations> get $meta => _meta;

	/// Access flat map
	dynamic operator[](String key) => _meta.getTranslation(key);

	late final Translations _root = this; // ignore: unused_field

	Translations $copyWith({TranslationMetadata<AppLocale, Translations>? meta}) => Translations(meta: meta ?? this.$meta);

	// Translations

	/// zh-CN: '创作者目录'
	String get creatorDirectory => '创作者目录';

	/// zh-CN: '创作者'
	String get creators => '创作者';

	/// zh-CN: '导入收藏画师'
	String get importCreators => '导入收藏画师';

	/// zh-CN: '上传收藏画师'
	String get pushCreators => '上传收藏画师';

	/// zh-CN: '导入收藏作品'
	String get importWorks => '导入收藏作品';

	/// zh-CN: 'Pawchive 没有收藏作品'
	String get workFavoritesEmpty => 'Pawchive 没有收藏作品';

	/// zh-CN: '已添加 ${added} 件作品到跨源本地书签，${existing} 件已在书签中。'
	String worksImported({required Object added, required Object existing}) => '已添加 ${added} 件作品到跨源本地书签，${existing} 件已在书签中。';

	/// zh-CN: '${count} 件作品缺少标识，已跳过。'
	String worksSkipped({required Object count}) => '${count} 件作品缺少标识，已跳过。';

	/// zh-CN: '画师'
	String get favoriteCreators => '画师';

	/// zh-CN: '作品'
	String get favoriteWorks => '作品';

	/// zh-CN: '还没有收藏作品'
	String get noSavedWorks => '还没有收藏作品';

	/// zh-CN: '加载收藏作品失败'
	String get favoriteWorksLoadFailed => '加载收藏作品失败';

	/// zh-CN: '从 Pawchive 同步作品'
	String get syncWorks => '从 Pawchive 同步作品';
}

/// The flat map containing all translations for locale <zh-CN>.
/// Only for edge cases! For simple maps, use the map function of this library.
///
/// The Dart AOT compiler has issues with very large switch statements,
/// so the map is split into smaller functions (512 entries each).
extension on Translations {
	dynamic _flatMapFunction(String path) {
		return switch (path) {
			'creatorDirectory' => '创作者目录',
			'creators' => '创作者',
			'importCreators' => '导入收藏画师',
			'pushCreators' => '上传收藏画师',
			'importWorks' => '导入收藏作品',
			'workFavoritesEmpty' => 'Pawchive 没有收藏作品',
			'worksImported' => ({required Object added, required Object existing}) => '已添加 ${added} 件作品到跨源本地书签，${existing} 件已在书签中。',
			'worksSkipped' => ({required Object count}) => '${count} 件作品缺少标识，已跳过。',
			'favoriteCreators' => '画师',
			'favoriteWorks' => '作品',
			'noSavedWorks' => '还没有收藏作品',
			'favoriteWorksLoadFailed' => '加载收藏作品失败',
			'syncWorks' => '从 Pawchive 同步作品',
			_ => null,
		};
	}
}
