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
	@override String get workTabs => 'Artwork tabs';
	@override String get workTabsHint => 'Switch between open works';
	@override String get tabsInline => 'Inline';
	@override String get tabsHover => 'On hover';
	@override String get tabsBelow => 'Below image';
	@override String get tabsModule => 'Reorder as a module';
	@override String get workWall => 'Gallery';
	@override String get hideWorkTabs => 'Collapse tabs';
	@override String get tabClose => 'Close tab';
	@override String get tabCloseOthers => 'Close other tabs';
	@override String get tabCloseToRight => 'Close tabs to the right';
	@override String get tabCloseAll => 'Close all tabs';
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
	@override String languagePack({required Object source, required Object target}) => 'Apple system translation cannot access the language packs for ${source} → ${target}. Check that both languages are downloaded, then retry.';
	@override String get unavailable => 'Apple system translation is unavailable in this host (requires macOS 26 or later).';
	@override String get unsupported => 'Apple system translation does not support this language pair.';
	@override String get failed => 'Translation failed. Showing the original. Retry or switch engines.';
	@override String get indexTranslate => 'Index Translate (online, no key)';
	@override String get baidu => 'Baidu Translate';
	@override String get microsoft => 'Microsoft Translator (Azure)';
	@override String cloudCredentials({required Object engine}) => 'Configure ${engine}';
	@override String get cloudCredentialsHint => 'Credentials are stored in this device’s secure storage and are not synced. The selected service receives text when it translates.';
	@override String get baiduAppId => 'Baidu App ID';
	@override String get baiduSecret => 'Baidu secret';
	@override String get microsoftKey => 'Azure Translator key';
	@override String get microsoftRegion => 'Azure region (optional for global resources)';
	@override String get requiredField => 'This field is required';
	@override String get credentialsRejected => 'The provider rejected your credentials. Reconfigure them from the engine menu.';
	@override String get rateLimited => 'The provider is rate limited or out of quota. Try again later or switch engines.';
	@override String get cloudUnsupported => 'The selected translation engine does not support this language.';
	@override String get automatic => 'Auto-translate content';
	@override String get automaticHint => 'Translate waterfall, feed and detail text automatically. Online engines receive the text you translate.';
	@override String get settings => 'Global translation settings';
	@override String get authorIndicators => 'Author & follow indicators';
	@override String get followCheck => 'Checkmark';
	@override String get followTint => 'Highlight';
	@override String get networkHint => 'Online engines receive the displayed content.';
	@override String get sampleTitle => 'Museum under a starry sky';
	@override String get displayMode => 'Translation display';
	@override String get originalOnly => 'Original only (no translation)';
	@override String get translatedOnly => 'Translation only';
	@override String get translatedAbove => 'Bilingual · translation first';
	@override String get translatedBelow => 'Bilingual · original first';
	@override String get defaultEngine => 'Default engine';
	@override String get indexModel => 'Index Translate model';
	@override String get fallbackOrder => 'Fallback order';
	@override String get fallbackHint => 'Try from top to bottom only after a failure. Configure Baidu, Microsoft, and local models in the engine menu first.';
	@override String get addFallback => 'Add fallback engine';
	@override String get moveUp => 'Move up';
	@override String get remove => 'Remove';
	@override String get concurrency => 'Maximum concurrent requests';
	@override String get serial => '1 (serial)';
	@override String get segmentLength => 'Segment length';
	@override String get wholeFields => 'Keep each field whole';
	@override String segmentChars({required Object count}) => 'Up to ${count} characters';
	@override String get parallelEngines => 'Engines that share parallel work';
	@override String get parallelHint => 'Selected engines take turns with the default engine. Add them to the fallback order first. Apple and the engines after it are fallback-only.';
	@override String get tagDictionaryTitle => 'Tag dictionary (offline)';
	@override String get tagDictionaryHint => 'Each field’s priority determines when to use the offline dictionary.';
	@override String tagDictionaryStatus({required Object sites, required Object rows}) => '${sites} sites imported, ${rows} entries';
	@override String get tagDictionaryEmpty => 'No tag dictionary imported yet';
	@override String get tagDictionaryManage => 'Manage tag dictionary';
	@override String get save => 'Save';
	@override String get saveFailed => 'Could not save translation settings.';
	@override String get notConfigured => 'The translation engine is not configured. Configure it in the engine menu and retry.';
	@override String get credentialSaveFailed => 'Secure storage is unavailable. Credentials only apply to this detail page.';
	@override String get invalidLocal => 'Enter a local HTTP URL without credentials or query parameters, and a model name.';
	@override String get carouselDistancePaging => 'Swipe distance multi-page';
	@override String get carouselDistancePagingHint => 'Off: one screen width flips at most 1 page. On: drag distance flips multiple pages';
	@override String get carouselDistanceThreshold => 'Swipe distance per page';
	@override String carouselDistanceThresholdValue({required Object percent}) => '${percent}% width/page';
	@override String get carouselDistanceFast => '10% Fast';
	@override String get carouselDistanceDefault => '35% Default';
	@override String get carouselDistanceOnePerScreen => '100% 1/screen';
	@override String tagOriginDictionary({required Object source}) => 'Dictionary: ${source}';
	@override String get tagOriginOfficial => 'Official site translation';
	@override String tagOriginEngine({required Object engine}) => 'Translation engine: ${engine}';
	@override String get dictSourceLocked => 'locked manual entry';
	@override String get dictSourceManual => 'manual entry';
	@override String get dictSourceSiteNative => 'site native';
	@override String get dictSourceCommunity => 'community dictionary';
	@override String get dictSourceOnlineCache => 'online cache';
	@override String get dictSourceCrossSite => 'cross-site inherited';
	@override String get dictSourceLlm => 'dictionary LLM fallback';
	@override String get dictSourceOffline => 'offline dictionary';
	@override String get routeOrder => 'Translation priority';
	@override String get routeHint => 'Choose a field. Sources are tried from top to bottom. Remove all sources to keep the original.';
	@override String get routeTitle => 'Title';
	@override String get routeAuthor => 'Author';
	@override String get routeTag => 'Tags';
	@override String get routeBody => 'Body and comments';
	@override String get routeEngine => 'Translation engine';
	@override String get routeReset => 'Reset';
	@override String get routeEdit => 'Edit priority';
	@override String get moveDown => 'Move down';
	@override String get preferredEngine => 'Preferred engine for this field';
	@override String get followGlobal => 'Use global settings';
	@override String get preferredEngineHint => 'A preferred engine runs first. On failure, the global chain is tried in order.';
}

/// The flat map containing all translations for locale <en-US>.
/// Only for edge cases! For simple maps, use the map function of this library.
///
/// The Dart AOT compiler has issues with very large switch statements,
/// so the map is split into smaller functions (512 entries each).
extension on TranslationsEnUs {
	dynamic _flatMapFunction(String path) {
		return switch (path) {
			'ptilo.workTabs' => 'Artwork tabs',
			'ptilo.workTabsHint' => 'Switch between open works',
			'ptilo.tabsInline' => 'Inline',
			'ptilo.tabsHover' => 'On hover',
			'ptilo.tabsBelow' => 'Below image',
			'ptilo.tabsModule' => 'Reorder as a module',
			'ptilo.workWall' => 'Gallery',
			'ptilo.hideWorkTabs' => 'Collapse tabs',
			'ptilo.tabClose' => 'Close tab',
			'ptilo.tabCloseOthers' => 'Close other tabs',
			'ptilo.tabCloseToRight' => 'Close tabs to the right',
			'ptilo.tabCloseAll' => 'Close all tabs',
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
			'ptilo.languagePack' => ({required Object source, required Object target}) => 'Apple system translation cannot access the language packs for ${source} → ${target}. Check that both languages are downloaded, then retry.',
			'ptilo.unavailable' => 'Apple system translation is unavailable in this host (requires macOS 26 or later).',
			'ptilo.unsupported' => 'Apple system translation does not support this language pair.',
			'ptilo.failed' => 'Translation failed. Showing the original. Retry or switch engines.',
			'ptilo.indexTranslate' => 'Index Translate (online, no key)',
			'ptilo.baidu' => 'Baidu Translate',
			'ptilo.microsoft' => 'Microsoft Translator (Azure)',
			'ptilo.cloudCredentials' => ({required Object engine}) => 'Configure ${engine}',
			'ptilo.cloudCredentialsHint' => 'Credentials are stored in this device’s secure storage and are not synced. The selected service receives text when it translates.',
			'ptilo.baiduAppId' => 'Baidu App ID',
			'ptilo.baiduSecret' => 'Baidu secret',
			'ptilo.microsoftKey' => 'Azure Translator key',
			'ptilo.microsoftRegion' => 'Azure region (optional for global resources)',
			'ptilo.requiredField' => 'This field is required',
			'ptilo.credentialsRejected' => 'The provider rejected your credentials. Reconfigure them from the engine menu.',
			'ptilo.rateLimited' => 'The provider is rate limited or out of quota. Try again later or switch engines.',
			'ptilo.cloudUnsupported' => 'The selected translation engine does not support this language.',
			'ptilo.automatic' => 'Auto-translate content',
			'ptilo.automaticHint' => 'Translate waterfall, feed and detail text automatically. Online engines receive the text you translate.',
			'ptilo.settings' => 'Global translation settings',
			'ptilo.authorIndicators' => 'Author & follow indicators',
			'ptilo.followCheck' => 'Checkmark',
			'ptilo.followTint' => 'Highlight',
			'ptilo.networkHint' => 'Online engines receive the displayed content.',
			'ptilo.sampleTitle' => 'Museum under a starry sky',
			'ptilo.displayMode' => 'Translation display',
			'ptilo.originalOnly' => 'Original only (no translation)',
			'ptilo.translatedOnly' => 'Translation only',
			'ptilo.translatedAbove' => 'Bilingual · translation first',
			'ptilo.translatedBelow' => 'Bilingual · original first',
			'ptilo.defaultEngine' => 'Default engine',
			'ptilo.indexModel' => 'Index Translate model',
			'ptilo.fallbackOrder' => 'Fallback order',
			'ptilo.fallbackHint' => 'Try from top to bottom only after a failure. Configure Baidu, Microsoft, and local models in the engine menu first.',
			'ptilo.addFallback' => 'Add fallback engine',
			'ptilo.moveUp' => 'Move up',
			'ptilo.remove' => 'Remove',
			'ptilo.concurrency' => 'Maximum concurrent requests',
			'ptilo.serial' => '1 (serial)',
			'ptilo.segmentLength' => 'Segment length',
			'ptilo.wholeFields' => 'Keep each field whole',
			'ptilo.segmentChars' => ({required Object count}) => 'Up to ${count} characters',
			'ptilo.parallelEngines' => 'Engines that share parallel work',
			'ptilo.parallelHint' => 'Selected engines take turns with the default engine. Add them to the fallback order first. Apple and the engines after it are fallback-only.',
			'ptilo.tagDictionaryTitle' => 'Tag dictionary (offline)',
			'ptilo.tagDictionaryHint' => 'Each field’s priority determines when to use the offline dictionary.',
			'ptilo.tagDictionaryStatus' => ({required Object sites, required Object rows}) => '${sites} sites imported, ${rows} entries',
			'ptilo.tagDictionaryEmpty' => 'No tag dictionary imported yet',
			'ptilo.tagDictionaryManage' => 'Manage tag dictionary',
			'ptilo.save' => 'Save',
			'ptilo.saveFailed' => 'Could not save translation settings.',
			'ptilo.notConfigured' => 'The translation engine is not configured. Configure it in the engine menu and retry.',
			'ptilo.credentialSaveFailed' => 'Secure storage is unavailable. Credentials only apply to this detail page.',
			'ptilo.invalidLocal' => 'Enter a local HTTP URL without credentials or query parameters, and a model name.',
			'ptilo.carouselDistancePaging' => 'Swipe distance multi-page',
			'ptilo.carouselDistancePagingHint' => 'Off: one screen width flips at most 1 page. On: drag distance flips multiple pages',
			'ptilo.carouselDistanceThreshold' => 'Swipe distance per page',
			'ptilo.carouselDistanceThresholdValue' => ({required Object percent}) => '${percent}% width/page',
			'ptilo.carouselDistanceFast' => '10% Fast',
			'ptilo.carouselDistanceDefault' => '35% Default',
			'ptilo.carouselDistanceOnePerScreen' => '100% 1/screen',
			'ptilo.tagOriginDictionary' => ({required Object source}) => 'Dictionary: ${source}',
			'ptilo.tagOriginOfficial' => 'Official site translation',
			'ptilo.tagOriginEngine' => ({required Object engine}) => 'Translation engine: ${engine}',
			'ptilo.dictSourceLocked' => 'locked manual entry',
			'ptilo.dictSourceManual' => 'manual entry',
			'ptilo.dictSourceSiteNative' => 'site native',
			'ptilo.dictSourceCommunity' => 'community dictionary',
			'ptilo.dictSourceOnlineCache' => 'online cache',
			'ptilo.dictSourceCrossSite' => 'cross-site inherited',
			'ptilo.dictSourceLlm' => 'dictionary LLM fallback',
			'ptilo.dictSourceOffline' => 'offline dictionary',
			'ptilo.routeOrder' => 'Translation priority',
			'ptilo.routeHint' => 'Choose a field. Sources are tried from top to bottom. Remove all sources to keep the original.',
			'ptilo.routeTitle' => 'Title',
			'ptilo.routeAuthor' => 'Author',
			'ptilo.routeTag' => 'Tags',
			'ptilo.routeBody' => 'Body and comments',
			'ptilo.routeEngine' => 'Translation engine',
			'ptilo.routeReset' => 'Reset',
			'ptilo.routeEdit' => 'Edit priority',
			'ptilo.moveDown' => 'Move down',
			'ptilo.preferredEngine' => 'Preferred engine for this field',
			'ptilo.followGlobal' => 'Use global settings',
			'ptilo.preferredEngineHint' => 'A preferred engine runs first. On failure, the global chain is tried in order.',
			_ => null,
		};
	}
}
