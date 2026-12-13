///
/// Generated file. Do not edit.
///
// coverage:ignore-file
// ignore_for_file: type=lint, unused_import
// dart format off

part of 'iqdb_strings.g.dart';

// Path: <root>
typedef TranslationsZhCn = Translations; // ignore: unused_element
class Translations with BaseTranslations<IqdbLocale, Translations> {
	/// You can call this constructor and build your own translation instance of this locale.
	/// Constructing via the enum [IqdbLocale.build] is preferred.
	Translations({Map<String, Node>? overrides, PluralResolver? cardinalResolver, PluralResolver? ordinalResolver, TranslationMetadata<IqdbLocale, Translations>? meta})
		: assert(overrides == null, 'Set "translation_overrides: true" in order to enable this feature.'),
		  _meta = meta ?? TranslationMetadata(
		    locale: IqdbLocale.zhCn,
		    overrides: overrides ?? {},
		    cardinalResolver: cardinalResolver,
		    ordinalResolver: ordinalResolver,
		  ) {
		_meta.setFlatMapFunction(_flatMapFunction);
	}

	/// Metadata for the translations of <zh-CN>.
	final TranslationMetadata<IqdbLocale, Translations> _meta;
	@override TranslationMetadata<IqdbLocale, Translations> get $meta => _meta;

	/// Access flat map
	dynamic operator[](String key) => _meta.getTranslation(key);

	late final Translations _root = this; // ignore: unused_field

	Translations $copyWith({TranslationMetadata<IqdbLocale, Translations>? meta}) => Translations(meta: meta ?? this.$meta);

	// Translations

	/// zh-CN: '向 IQDB 发送当前图片的缩略图'
	String get notice => '向 IQDB 发送当前图片的缩略图';

	/// zh-CN: '搜图'
	String get search => '搜图';

	/// zh-CN: 'IQDB 以图搜图'
	String get title => 'IQDB 以图搜图';

	/// zh-CN: '当前图片'
	String get original => '当前图片';

	/// zh-CN: '打开作品详情'
	String get open => '打开作品详情';

	/// zh-CN: '没有找到匹配图片'
	String get empty => '没有找到匹配图片';

	/// zh-CN: '搜图失败，请检查网络或换一张图片重试。'
	String get error => '搜图失败，请检查网络或换一张图片重试。';

	/// zh-CN: '重试'
	String get retry => '重试';

	/// zh-CN: '暂不支持此站点的详情'
	String get unsupported => '暂不支持此站点的详情';

	/// zh-CN: '正在查询 IQDB…'
	String get loading => '正在查询 IQDB…';
}

/// The flat map containing all translations for locale <zh-CN>.
/// Only for edge cases! For simple maps, use the map function of this library.
///
/// The Dart AOT compiler has issues with very large switch statements,
/// so the map is split into smaller functions (512 entries each).
extension on Translations {
	dynamic _flatMapFunction(String path) {
		return switch (path) {
			'notice' => '向 IQDB 发送当前图片的缩略图',
			'search' => '搜图',
			'title' => 'IQDB 以图搜图',
			'original' => '当前图片',
			'open' => '打开作品详情',
			'empty' => '没有找到匹配图片',
			'error' => '搜图失败，请检查网络或换一张图片重试。',
			'retry' => '重试',
			'unsupported' => '暂不支持此站点的详情',
			'loading' => '正在查询 IQDB…',
			_ => null,
		};
	}
}
