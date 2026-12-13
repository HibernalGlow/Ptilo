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
	@override String get tagFavorites => 'Favorite tags';
	@override String get tagMutes => 'Muted tags';
	@override String get tagInput => 'Filter or add a tag';
	@override String get tagSync => 'Preview tag sync';
	@override String get tagLocal => 'Merge locally';
	@override String get tagNoMatch => 'Review';
	@override String get tagWiki => 'Look up on Danbooru Wiki';
	@override String get tagSaved => 'Saved';
	@override String get tagFailed => 'Could not complete. Check your connection or account.';
	@override String get tagRemote => 'Save searches on Danbooru';
	@override String get tagAccount => 'Website account';
	@override String get tagManual => 'Copy matched tags to save them manually on this site';
	@override String get tagLogin => 'Configure a Danbooru account and API key first';
	@override String get tagMatch => 'Target tag';
	@override String get tagSame => 'Already local';
	@override String get tagDone => 'Merged';
	@override String get tagCopy => 'Copy tags';
	@override String get tagEmpty => 'No matching tags';
	@override String get tagSummary => 'Manage favorite tags and mute rules by site';
	@override String get tagSelect => 'Select tags to sync';
	@override String get tagSearch => 'Search tag';
	@override String get tagError => 'Save unconfirmed. Check your account before retrying.';
	@override String get mirrorLocal => 'Local mirror';
	@override String get mirrorCloud => 'Online';
	@override String get mirrorPrivate => 'Private';
	@override String get mirrorPublic => 'Public';
	@override String get mirrorSecret => 'Private';
	@override String mirrorFull({required Object count}) => 'Checking all · ${count} reviewed';
	@override String mirrorChecking({required Object count}) => 'Checking updates · ${count} reviewed';
	@override String mirrorReady({required Object count}) => 'Up to date · ${count} local';
	@override String mirrorLast({required Object time}) => 'Last synced ${time}';
	@override String mirrorIdle({required Object count}) => 'Not synced · ${count} local';
	@override String mirrorOnlineCount({required Object count}) => 'Online · ${count} loaded';
	@override String mirrorFailed({required Object count}) => 'Sync failed · ${count} kept · Retry';
	@override String mirrorPending({required Object count}) => 'Confirming empty list · ${count} kept';
	@override String mirrorPartial({required Object count}) => 'Incomplete · ${count} local';
	@override String get mirrorBusy => 'Loading bookmarks…';
	@override String get mirrorReadError => 'Load failed. Refresh to retry.';
	@override String get mirrorLogin => 'Sign in to view Pixiv bookmarks';
	@override String get mirrorNoResults => 'No matching bookmarks';
	@override String get mirrorEmpty => 'No bookmarks';
	@override String get mirrorMore => 'Load more';
	@override String get mirrorNewest => 'Newest';
	@override String get mirrorOldest => 'Oldest';
	@override String get mirrorHint => 'Search title, artist, tag or ID';
	@override String get mirrorFullRefresh => 'Sync all bookmarks';
	@override String mirrorSiteCount({required Object site, required Object count, required Object total}) => '${site} · ${count} / ${total} bookmarks';
	@override String mirrorSwitch({required Object mode}) => 'Switch to ${mode}';
	@override String mirrorMatched({required Object count}) => '${count} matches';
	@override String get navLayeredIcons => 'Layered icons';
	@override String get navSingleShape => 'Single';
	@override String get navDoubleShape => 'Overlap';
	@override String get navLayerBack => 'Back';
	@override String get navLayerFront => 'Front';
	@override String get navLayerShuffle => 'Shuffle shapes';
	@override String get navRandomOnSelect => 'Randomize on selection';
	@override String get navLayerEdit => 'Background shapes';
	@override String get similarTitle => 'Similar bookmarks';
	@override String get similarReview => 'Review';
	@override String get similarLibrary => 'Local library';
	@override String get similarDone => 'Resolved';
	@override String get similarGroup => 'Group both';
	@override String get similarLeft => 'Keep left';
	@override String get similarRight => 'Keep right';
	@override String get similarBoth => 'Keep both';
	@override String get similarUnrelated => 'Unrelated';
	@override String get similarUndo => 'Reopen';
	@override String get similarFound => 'Similar bookmark found';
	@override String get similarSync => 'Sync and index bookmarks';
	@override String get similarEmpty => 'All caught up';
	@override String get similarStart => 'No indexed images yet';
	@override String get similarNoHistory => 'No decisions yet';
	@override String get similarNoLibrary => 'No images to show';
	@override String get similarPrevious => 'Previous pair';
	@override String get similarNext => 'Next pair';
	@override String get similarSameHash => 'Matching fingerprints';
	@override String get similarCloseHash => 'Similar fingerprints';
	@override String similarZoom({required Object label}) => 'Enlarge ${label}';
	@override String get similarSavingError => 'Could not save the decision. Refresh the pair.';
	@override String get similarFailure => 'Some images could not be indexed. Try again later.';
	@override String get similarRetry => 'Retry';
	@override String similarScan({required Object count}) => 'Indexing ${count} works';
	@override String similarCount({required Object count, required Object pending}) => 'Indexed ${count} · ${pending} to review';
	@override String similarPage({required Object number}) => 'Page ${number}';
	@override String get similarLocal => 'Only the local library changes. Cloud bookmarks are unaffected.';
	@override String similarMembers({required Object count}) => 'Group · ${count} images';
	@override String get similarError => 'Could not load similar bookmarks';
	@override String similarComplete({required Object count}) => 'Processed ${count} works';
	@override String get home => 'Home';
	@override String get tags => 'Tags';
	@override String get layout => 'Switch layout';
	@override String get files => 'Attachments';
	@override String get downloadAll => 'Download all originals';
	@override String get imagesOnly => 'Download images only';
	@override String get previewOnly => 'Preview only';
	@override String get published => 'Published';
	@override String get dimensions => 'Dimensions';
	@override String get latest => 'Latest';
	@override String get day => 'Daily';
	@override String get week => 'Weekly';
	@override String get month => 'Monthly';
	@override String get error => 'Could not load posts';
	@override String get empty => 'No posts';
	@override String get more => 'Load more';
	@override String get refresh => 'Refresh';
	@override String get retry => 'Retry';
	@override String get collect => 'Collect current results';
	@override String collected({required Object count, required Object total}) => 'Processed ${count} posts, ${total} in pool';
	@override String get missingOriginal => 'Original file unavailable';
	@override String get oldest => 'Oldest';
	@override String get updated => 'Recently updated';
	@override String get tagLimit => 'Danbooru tag limit exceeded. Remove tags or sort by newest.';
	@override String get artist => 'Artist';
	@override String get copyright => 'Copyright';
	@override String get character => 'Character';
	@override String get general => 'General';
	@override String get meta => 'Metadata';
	@override String get uploader => 'Uploader';
	@override String get followUploader => 'Follow uploader locally';
	@override String get followingUploader => 'Following locally';
	@override String get unfollowUploader => 'Unfollow uploader';
	@override String get followedUploaders => 'Followed uploaders';
	@override String get noUploaders => 'No followed uploaders on this site';
	@override String get uploaderError => 'Could not save follow status. Try again.';
	@override String get origin => 'Source';
	@override String get score => 'Score';
	@override String get size => 'File size';
	@override String get rating => 'Rating';
	@override String get other => 'Other';
	@override String get login => 'Sign in on website';
	@override String get account => 'Site account';
	@override String get keySaved => 'API settings saved in the system keychain';
	@override String get keyError => 'Could not verify the API settings. Check the site address and account details.';
	@override String get sensitive => 'Sensitive';
	@override String get questionable => 'Questionable';
	@override String get explicit => 'Explicit';
	@override String get allRatings => 'All ratings';
	@override String get sort => 'Sort';
	@override String get highest => 'Highest score';
	@override String get favorites => 'Most favorites';
	@override String get random => 'Random';
	@override String get collectFailed => 'Collection failed. Try again.';
	@override String get sources => 'Source';
	@override String get acrossSources => 'All sources';
	@override String get searchElsewhere => 'Search another workspace';
	@override String get sourceTools => 'Sources and tools';
	@override String get media => 'Media type';
	@override String results({required Object count}) => '${count} results';
	@override String get siteOrder => 'Site order';
	@override String get localOrder => 'Loaded results';
	@override String localSort({required Object order}) => 'Local · ${order}';
	@override String get restoreOrder => 'Restore site order';
	@override String get advancedOrder => 'Advanced sorting';
	@override String get orderBy => 'Sort by';
	@override String get byBookmarks => 'Bookmarks';
	@override String get byPublished => 'Published';
	@override String get byViews => 'Views';
	@override String get byRate => 'Bookmark rate';
	@override String get byPages => 'Pages';
	@override String get byTitle => 'Title';
	@override String get byFormula => 'Formula';
	@override String get popular => 'Popular';
	@override String get relevance => 'Relevance';
	@override String popularDays({required Object days}) => '${days} days';
	@override String popularMonths({required Object months}) => '${months} months';
	@override String get yearly => 'Yearly';
	@override String get history => 'Ranking date';
	@override String get clearDate => 'Clear date';
	@override String get filter => 'Filter';
	@override String get filterResults => 'Filter results';
	@override String get worksMode => 'Works';
	@override String get pixivFilter => 'Pixiv filters';
	@override String get pixivFilterHint => 'Search Pixiv again with new criteria';
	@override String get searchBoard => 'Back to search dashboard';
	@override String get openBrowser => 'Open in browser';
	@override String get filterSubtitle => 'Applies to loaded works';
	@override String get moreActions => 'More actions';
	@override String get openSite => 'Open site';
	@override String get openTag => 'Open tag on site';
	@override String get webCheck => 'Web verification';
	@override String get queue => 'Download queue';
	@override String bulk({required Object count}) => 'Download all (${count})';
	@override String get savePreset => 'Save preset';
	@override String get layoutDensity => 'Switch layout, hold for density';
	@override String get emptyResults => 'No matching works';
	@override String hiddenItems({required Object count}) => '${count} hidden';
	@override String get retryLabel => 'Retried';
	@override String attachments({required Object count}) => '${count} files';
	@override String get pickPreset => 'Switch preset';
	@override String get presetList => 'All presets';
	@override String get editPreset => 'Edit preset';
	@override String get saveCurrent => 'Update preset from search';
	@override String rankCount({required Object count}) => '${count} works';
	@override String rankShown({required Object count}) => '${count} shown';
	@override String get rankMore => 'Preset and collection actions';
	@override String get rankStats => 'Loaded works';
	@override String get median => 'Median bookmarks';
	@override String get viewsTotal => 'Total views';
	@override String get avgRate => 'Average bookmark rate';
	@override String rankUpdated({required Object day}) => 'Updated ${day}';
	@override String get rankStart => 'Collect';
	@override String get rankResume => 'Resume';
	@override String get rankRefresh => 'Update';
	@override String get rankPause => 'Pause';
	@override String get rankStop => 'Cancel collection';
	@override String get rankBackfill => 'Collect by date';
	@override String get rankConfig => 'Collection settings';
	@override String get rankRange => 'Collection dates';
	@override String get rankConfirm => 'Collect';
	@override String get rankRevisions => 'Version history';
	@override String get rankNone => 'No versions yet';
	@override String get rankCurrent => 'Current version';
	@override String rankArchived({required Object day}) => 'Archived ${day}';
	@override String rankCreated({required Object day}) => 'Created ${day}';
	@override String rankCopy({required Object format}) => 'Copy ranking as ${format}';
	@override String rankCopied({required Object count}) => 'Copied ${count} rows';
	@override String get rankClear => 'Clear this ranking';
	@override String get rankScanning => 'Discovering works';
	@override String get rankUpdating => 'Updating scores';
	@override String get rankWaiting => 'Queued';
	@override String get rankPaused => 'Paused';
	@override String get rankPartial => 'Partially collected';
	@override String get rankFailed => 'Collection failed';
	@override String rankScanned({required Object pages}) => '${pages} pages scanned';
	@override String rankAdded({required Object count}) => '${count} new';
	@override String rankChanged({required Object count}) => '${count} updated';
	@override String get rankOther => 'Collecting another preset';
	@override String get rankKeyword => 'Search this ranking';
	@override String get rankDates => 'Publication dates';
	@override String get rankAnytime => 'All time';
	@override String get rankWeek => 'Past week';
	@override String get rankMonth => 'Past month';
	@override String get rankHalfYear => 'Past 6 months';
	@override String get rankYear => 'Past year';
	@override String get rankCustom => 'Custom dates';
	@override String get rankDefault => 'Default order';
	@override String get rankReset => 'Reset all';
	@override String get rankEmpty => 'No works in this preset';
	@override String rankMetrics({required Object rank}) => 'Rank ${rank} · View metrics';
	@override String get rankOpen => 'View work';
	@override String get rankDateApply => 'Apply dates';
	@override String get rankRule => 'Sort rules and formula';
	@override String get rankDone => 'Up to date';
	@override String get rankIdle => 'Not collected';
	@override String get rankClose => 'Close';
	@override String rankAvailable({required Object count}) => '${count} loaded';
}

/// The flat map containing all translations for locale <en-US>.
/// Only for edge cases! For simple maps, use the map function of this library.
///
/// The Dart AOT compiler has issues with very large switch statements,
/// so the map is split into smaller functions (512 entries each).
extension on TranslationsEnUs {
	dynamic _flatMapFunction(String path) {
		return switch (path) {
			'tagFavorites' => 'Favorite tags',
			'tagMutes' => 'Muted tags',
			'tagInput' => 'Filter or add a tag',
			'tagSync' => 'Preview tag sync',
			'tagLocal' => 'Merge locally',
			'tagNoMatch' => 'Review',
			'tagWiki' => 'Look up on Danbooru Wiki',
			'tagSaved' => 'Saved',
			'tagFailed' => 'Could not complete. Check your connection or account.',
			'tagRemote' => 'Save searches on Danbooru',
			'tagAccount' => 'Website account',
			'tagManual' => 'Copy matched tags to save them manually on this site',
			'tagLogin' => 'Configure a Danbooru account and API key first',
			'tagMatch' => 'Target tag',
			'tagSame' => 'Already local',
			'tagDone' => 'Merged',
			'tagCopy' => 'Copy tags',
			'tagEmpty' => 'No matching tags',
			'tagSummary' => 'Manage favorite tags and mute rules by site',
			'tagSelect' => 'Select tags to sync',
			'tagSearch' => 'Search tag',
			'tagError' => 'Save unconfirmed. Check your account before retrying.',
			'mirrorLocal' => 'Local mirror',
			'mirrorCloud' => 'Online',
			'mirrorPrivate' => 'Private',
			'mirrorPublic' => 'Public',
			'mirrorSecret' => 'Private',
			'mirrorFull' => ({required Object count}) => 'Checking all · ${count} reviewed',
			'mirrorChecking' => ({required Object count}) => 'Checking updates · ${count} reviewed',
			'mirrorReady' => ({required Object count}) => 'Up to date · ${count} local',
			'mirrorLast' => ({required Object time}) => 'Last synced ${time}',
			'mirrorIdle' => ({required Object count}) => 'Not synced · ${count} local',
			'mirrorOnlineCount' => ({required Object count}) => 'Online · ${count} loaded',
			'mirrorFailed' => ({required Object count}) => 'Sync failed · ${count} kept · Retry',
			'mirrorPending' => ({required Object count}) => 'Confirming empty list · ${count} kept',
			'mirrorPartial' => ({required Object count}) => 'Incomplete · ${count} local',
			'mirrorBusy' => 'Loading bookmarks…',
			'mirrorReadError' => 'Load failed. Refresh to retry.',
			'mirrorLogin' => 'Sign in to view Pixiv bookmarks',
			'mirrorNoResults' => 'No matching bookmarks',
			'mirrorEmpty' => 'No bookmarks',
			'mirrorMore' => 'Load more',
			'mirrorNewest' => 'Newest',
			'mirrorOldest' => 'Oldest',
			'mirrorHint' => 'Search title, artist, tag or ID',
			'mirrorFullRefresh' => 'Sync all bookmarks',
			'mirrorSiteCount' => ({required Object site, required Object count, required Object total}) => '${site} · ${count} / ${total} bookmarks',
			'mirrorSwitch' => ({required Object mode}) => 'Switch to ${mode}',
			'mirrorMatched' => ({required Object count}) => '${count} matches',
			'navLayeredIcons' => 'Layered icons',
			'navSingleShape' => 'Single',
			'navDoubleShape' => 'Overlap',
			'navLayerBack' => 'Back',
			'navLayerFront' => 'Front',
			'navLayerShuffle' => 'Shuffle shapes',
			'navRandomOnSelect' => 'Randomize on selection',
			'navLayerEdit' => 'Background shapes',
			'similarTitle' => 'Similar bookmarks',
			'similarReview' => 'Review',
			'similarLibrary' => 'Local library',
			'similarDone' => 'Resolved',
			'similarGroup' => 'Group both',
			'similarLeft' => 'Keep left',
			'similarRight' => 'Keep right',
			'similarBoth' => 'Keep both',
			'similarUnrelated' => 'Unrelated',
			'similarUndo' => 'Reopen',
			'similarFound' => 'Similar bookmark found',
			'similarSync' => 'Sync and index bookmarks',
			'similarEmpty' => 'All caught up',
			'similarStart' => 'No indexed images yet',
			'similarNoHistory' => 'No decisions yet',
			'similarNoLibrary' => 'No images to show',
			'similarPrevious' => 'Previous pair',
			'similarNext' => 'Next pair',
			'similarSameHash' => 'Matching fingerprints',
			'similarCloseHash' => 'Similar fingerprints',
			'similarZoom' => ({required Object label}) => 'Enlarge ${label}',
			'similarSavingError' => 'Could not save the decision. Refresh the pair.',
			'similarFailure' => 'Some images could not be indexed. Try again later.',
			'similarRetry' => 'Retry',
			'similarScan' => ({required Object count}) => 'Indexing ${count} works',
			'similarCount' => ({required Object count, required Object pending}) => 'Indexed ${count} · ${pending} to review',
			'similarPage' => ({required Object number}) => 'Page ${number}',
			'similarLocal' => 'Only the local library changes. Cloud bookmarks are unaffected.',
			'similarMembers' => ({required Object count}) => 'Group · ${count} images',
			'similarError' => 'Could not load similar bookmarks',
			'similarComplete' => ({required Object count}) => 'Processed ${count} works',
			'home' => 'Home',
			'tags' => 'Tags',
			'layout' => 'Switch layout',
			'files' => 'Attachments',
			'downloadAll' => 'Download all originals',
			'imagesOnly' => 'Download images only',
			'previewOnly' => 'Preview only',
			'published' => 'Published',
			'dimensions' => 'Dimensions',
			'latest' => 'Latest',
			'day' => 'Daily',
			'week' => 'Weekly',
			'month' => 'Monthly',
			'error' => 'Could not load posts',
			'empty' => 'No posts',
			'more' => 'Load more',
			'refresh' => 'Refresh',
			'retry' => 'Retry',
			'collect' => 'Collect current results',
			'collected' => ({required Object count, required Object total}) => 'Processed ${count} posts, ${total} in pool',
			'missingOriginal' => 'Original file unavailable',
			'oldest' => 'Oldest',
			'updated' => 'Recently updated',
			'tagLimit' => 'Danbooru tag limit exceeded. Remove tags or sort by newest.',
			'artist' => 'Artist',
			'copyright' => 'Copyright',
			'character' => 'Character',
			'general' => 'General',
			'meta' => 'Metadata',
			'uploader' => 'Uploader',
			'followUploader' => 'Follow uploader locally',
			'followingUploader' => 'Following locally',
			'unfollowUploader' => 'Unfollow uploader',
			'followedUploaders' => 'Followed uploaders',
			'noUploaders' => 'No followed uploaders on this site',
			'uploaderError' => 'Could not save follow status. Try again.',
			'origin' => 'Source',
			'score' => 'Score',
			'size' => 'File size',
			'rating' => 'Rating',
			'other' => 'Other',
			'login' => 'Sign in on website',
			'account' => 'Site account',
			'keySaved' => 'API settings saved in the system keychain',
			'keyError' => 'Could not verify the API settings. Check the site address and account details.',
			'sensitive' => 'Sensitive',
			'questionable' => 'Questionable',
			'explicit' => 'Explicit',
			'allRatings' => 'All ratings',
			'sort' => 'Sort',
			'highest' => 'Highest score',
			'favorites' => 'Most favorites',
			'random' => 'Random',
			'collectFailed' => 'Collection failed. Try again.',
			'sources' => 'Source',
			'acrossSources' => 'All sources',
			'searchElsewhere' => 'Search another workspace',
			'sourceTools' => 'Sources and tools',
			'media' => 'Media type',
			'results' => ({required Object count}) => '${count} results',
			'siteOrder' => 'Site order',
			'localOrder' => 'Loaded results',
			'localSort' => ({required Object order}) => 'Local · ${order}',
			'restoreOrder' => 'Restore site order',
			'advancedOrder' => 'Advanced sorting',
			'orderBy' => 'Sort by',
			'byBookmarks' => 'Bookmarks',
			'byPublished' => 'Published',
			'byViews' => 'Views',
			'byRate' => 'Bookmark rate',
			'byPages' => 'Pages',
			'byTitle' => 'Title',
			'byFormula' => 'Formula',
			'popular' => 'Popular',
			'relevance' => 'Relevance',
			'popularDays' => ({required Object days}) => '${days} days',
			'popularMonths' => ({required Object months}) => '${months} months',
			'yearly' => 'Yearly',
			'history' => 'Ranking date',
			'clearDate' => 'Clear date',
			'filter' => 'Filter',
			'filterResults' => 'Filter results',
			'worksMode' => 'Works',
			'pixivFilter' => 'Pixiv filters',
			'pixivFilterHint' => 'Search Pixiv again with new criteria',
			'searchBoard' => 'Back to search dashboard',
			'openBrowser' => 'Open in browser',
			'filterSubtitle' => 'Applies to loaded works',
			'moreActions' => 'More actions',
			'openSite' => 'Open site',
			'openTag' => 'Open tag on site',
			'webCheck' => 'Web verification',
			'queue' => 'Download queue',
			'bulk' => ({required Object count}) => 'Download all (${count})',
			'savePreset' => 'Save preset',
			'layoutDensity' => 'Switch layout, hold for density',
			'emptyResults' => 'No matching works',
			'hiddenItems' => ({required Object count}) => '${count} hidden',
			'retryLabel' => 'Retried',
			'attachments' => ({required Object count}) => '${count} files',
			'pickPreset' => 'Switch preset',
			'presetList' => 'All presets',
			'editPreset' => 'Edit preset',
			'saveCurrent' => 'Update preset from search',
			'rankCount' => ({required Object count}) => '${count} works',
			'rankShown' => ({required Object count}) => '${count} shown',
			'rankMore' => 'Preset and collection actions',
			'rankStats' => 'Loaded works',
			'median' => 'Median bookmarks',
			'viewsTotal' => 'Total views',
			'avgRate' => 'Average bookmark rate',
			'rankUpdated' => ({required Object day}) => 'Updated ${day}',
			'rankStart' => 'Collect',
			'rankResume' => 'Resume',
			'rankRefresh' => 'Update',
			'rankPause' => 'Pause',
			'rankStop' => 'Cancel collection',
			'rankBackfill' => 'Collect by date',
			'rankConfig' => 'Collection settings',
			'rankRange' => 'Collection dates',
			'rankConfirm' => 'Collect',
			'rankRevisions' => 'Version history',
			'rankNone' => 'No versions yet',
			'rankCurrent' => 'Current version',
			'rankArchived' => ({required Object day}) => 'Archived ${day}',
			'rankCreated' => ({required Object day}) => 'Created ${day}',
			'rankCopy' => ({required Object format}) => 'Copy ranking as ${format}',
			'rankCopied' => ({required Object count}) => 'Copied ${count} rows',
			'rankClear' => 'Clear this ranking',
			'rankScanning' => 'Discovering works',
			'rankUpdating' => 'Updating scores',
			'rankWaiting' => 'Queued',
			'rankPaused' => 'Paused',
			'rankPartial' => 'Partially collected',
			'rankFailed' => 'Collection failed',
			'rankScanned' => ({required Object pages}) => '${pages} pages scanned',
			'rankAdded' => ({required Object count}) => '${count} new',
			'rankChanged' => ({required Object count}) => '${count} updated',
			'rankOther' => 'Collecting another preset',
			'rankKeyword' => 'Search this ranking',
			'rankDates' => 'Publication dates',
			'rankAnytime' => 'All time',
			'rankWeek' => 'Past week',
			'rankMonth' => 'Past month',
			'rankHalfYear' => 'Past 6 months',
			'rankYear' => 'Past year',
			'rankCustom' => 'Custom dates',
			'rankDefault' => 'Default order',
			'rankReset' => 'Reset all',
			'rankEmpty' => 'No works in this preset',
			'rankMetrics' => ({required Object rank}) => 'Rank ${rank} · View metrics',
			'rankOpen' => 'View work',
			'rankDateApply' => 'Apply dates',
			'rankRule' => 'Sort rules and formula',
			'rankDone' => 'Up to date',
			'rankIdle' => 'Not collected',
			'rankClose' => 'Close',
			'rankAvailable' => ({required Object count}) => '${count} loaded',
			_ => null,
		};
	}
}
