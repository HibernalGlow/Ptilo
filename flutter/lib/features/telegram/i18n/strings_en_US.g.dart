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
		  super(cardinalResolver: cardinalResolver, ordinalResolver: ordinalResolver);

	/// Metadata for the translations of <en-US>.
	final TranslationMetadata<AppLocale, Translations> _meta;
	@override TranslationMetadata<AppLocale, Translations> get $meta => _meta;

	late final TranslationsEnUs _root = this; // ignore: unused_field

	@override 
	TranslationsEnUs $copyWith({TranslationMetadata<AppLocale, Translations>? meta}) => TranslationsEnUs(meta: meta ?? this.$meta);

	// Translations
	@override late final _Translations$ptilo$en_US ptilo = _Translations$ptilo$en_US._(_root);
}

// Path: ptilo
class _Translations$ptilo$en_US extends Translations$ptilo$zh_CN {
	_Translations$ptilo$en_US._(TranslationsEnUs root) : this._root = root, super.internal(root);

	final TranslationsEnUs _root; // ignore: unused_field

	// Translations
	@override String get title => 'Telegram';
	@override String get subtitle => 'Chats and messages';
	@override String get phone => 'Phone number with country code';
	@override String get code => 'Login code';
	@override String get password => 'Two-step verification password';
	@override String get signIn => 'Sign in to Telegram';
	@override String get request => 'Request code';
	@override String get submit => 'Continue';
	@override String get restart => 'Use another phone number';
	@override String get notice => 'This client uses shared app credentials. Telegram may restrict sign-in or account access.';
	@override String get check => 'Check sign-in status';
	@override String get logout => 'Sign out';
	@override String get confirmLogout => 'Sign out of Telegram on this device?';
	@override String get logoutError => 'Sign-out could not be confirmed. Check your sign-in status and devices in Telegram.';
	@override String get invalidCode => 'Invalid or expired code. Try again or request a new code.';
	@override String get invalidPassword => 'Incorrect password. Try again.';
	@override String get invalidPhone => 'Check the country code and phone number. Use digits and an optional leading +.';
	@override String get expired => 'Your session expired. Sign in again.';
	@override String get rate => 'Too many requests. Try again later.';
	@override String get unavailable => 'Cannot reach Telegram. Check your connection and try again.';
	@override String get storage => 'Cannot access local sign-in data. Check storage permissions.';
	@override String get rejected => 'Request denied. Check your input and account permissions.';
	@override String get noChat => 'Chat unavailable. Refresh your chat list.';
	@override String get chats => 'Chats';
	@override String get messages => 'Messages';
	@override String get findChats => 'Find chats or usernames';
	@override String get findMessages => 'Search all messages';
	@override String get findHere => 'Search this chat';
	@override String get search => 'Search';
	@override String get refresh => 'Refresh';
	@override String get retry => 'Retry';
	@override String get noChats => 'No chats yet';
	@override String get noResults => 'No results found';
	@override String get noMessages => 'No messages yet';
	@override String get choose => 'Select a chat to read messages';
	@override String get older => 'Load earlier messages';
	@override String get user => 'Private chat';
	@override String get group => 'Group';
	@override String get channel => 'Channel';
	@override String chatId({required Object id}) => 'Chat ${id}';
	@override String sender({required Object id}) => 'Sender ${id}';
	@override String reply({required Object id}) => 'Reply to #${id}';
	@override String get photo => 'Photo';
	@override String get openPhoto => 'View full image';
	@override String get spoiler => 'Reveal spoiler';
	@override String get imageError => 'Could not load image';
	@override String get media => 'Non-text message';
	@override String get compose => 'Write a message';
	@override String get send => 'Send';
	@override String get unknown => 'Delivery is uncertain. Refresh the chat before sending again.';
	@override String get failed => 'Message not sent. Check chat permissions and try again.';
	@override String get saved => 'Saved Messages';
	@override String get details => 'Work details';
	@override String get video => 'Video';
	@override String get play => 'Play video';
	@override String get pause => 'Pause';
	@override String get videoError => 'Could not load video';
	@override String get tags => 'Tags';
	@override String forwarded({required Object source}) => 'Forwarded from ${source}';
	@override String get senderUnknown => 'Unknown sender';
	@override String messageNumber({required Object id}) => 'Message #${id}';
	@override String get fullscreen => 'Fullscreen';
	@override String get exitFullscreen => 'Exit fullscreen';
	@override String get speed => 'Speed';
	@override String get volume => 'Volume';
	@override String get subtitles => 'Subtitles';
	@override String get buffering => 'Buffering…';
	@override String get backward => 'Back 10 seconds';
	@override String get forward => 'Forward 10 seconds';
	@override String get more => 'More';
	@override String get info => 'Media info';
	@override String get readerDiscussionMedia => 'Include discussion media in Reader';
	@override String get readerDiscussionMediaDescription => 'When enabled, media from channel discussion messages follows the original post in message order.';
}
