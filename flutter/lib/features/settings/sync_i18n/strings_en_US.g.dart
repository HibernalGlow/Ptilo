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
	@override String get address => 'WebDAV server address';
	@override String get invalid => 'Enter an HTTP or HTTPS URL without credentials or query parameters.';
	@override String get requiredField => 'Required';
	@override String get saved => 'Saved on this device. Leave blank to reuse.';
	@override String get show => 'Show new entry';
	@override String get hide => 'Hide entry';
	@override String get githubHelp => 'Create a fine-grained token for the private ptilo-sync-backup repository with read and write access to Contents. Paste it below to verify and save on this device.';
	@override String get createToken => 'Create token on GitHub';
	@override String get token => 'GitHub personal access token';
	@override String get cli => 'GitHub transport';
	@override String get cliModeHost => 'Host CLI';
	@override String get cliModeBuiltin => 'Built-in CLI';
	@override String get cliModeHostHelp => 'Uses the GitHub CLI (gh) already signed in on this Mac without storing a token.';
	@override String get cliModeBuiltinHelp => 'Matches mobile by syncing with a GitHub personal access token stored in this device\'s secure vault.';
	@override String get repo => 'Private repository name or owner/repo';
	@override String get quota => 'WebDAV upload failed (403). Upload quota exhausted. Wait for it to reset or switch providers.';
	@override String get readOnly => 'This checks access only. Upload quota is checked during sync.';
	@override String get verify => 'Verify and save';
	@override String get failed => 'Check the missing fields.';
	@override String get privateOnly => 'Choose a private backup repository.';
	@override String get denied => 'Check the token, private repository name and access permissions.';
	@override String get verified => 'GitHub private repository verified and settings saved.';
	@override String get createHelp => 'Creating a repository requires additional permission.';
}
