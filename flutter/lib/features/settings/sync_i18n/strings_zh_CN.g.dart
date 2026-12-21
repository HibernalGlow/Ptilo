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
		  );

	/// Metadata for the translations of <zh-CN>.
	final TranslationMetadata<AppLocale, Translations> _meta;
	@override TranslationMetadata<AppLocale, Translations> get $meta => _meta;

	late final Translations _root = this; // ignore: unused_field

	Translations $copyWith({TranslationMetadata<AppLocale, Translations>? meta}) => Translations(meta: meta ?? this.$meta);

	// Translations

	/// zh-CN: 'WebDAV 服务器地址'
	String get address => 'WebDAV 服务器地址';

	/// zh-CN: '请输入完整的 HTTP 或 HTTPS 地址，账号请单独填写'
	String get invalid => '请输入完整的 HTTP 或 HTTPS 地址，账号请单独填写';

	/// zh-CN: '请填写此项'
	String get requiredField => '请填写此项';

	/// zh-CN: '已保存，留空即可继续使用'
	String get saved => '已保存，留空即可继续使用';

	/// zh-CN: '显示新输入的内容'
	String get show => '显示新输入的内容';

	/// zh-CN: '隐藏输入内容'
	String get hide => '隐藏输入内容';

	/// zh-CN: '在 GitHub 创建细粒度令牌，仅选择 ptilo-sync-backup 私有仓库，授予 Contents 读写权限。将令牌粘贴到下方，验证后保存在本机。'
	String get githubHelp => '在 GitHub 创建细粒度令牌，仅选择 ptilo-sync-backup 私有仓库，授予 Contents 读写权限。将令牌粘贴到下方，验证后保存在本机。';

	/// zh-CN: '在 GitHub 创建令牌'
	String get createToken => '在 GitHub 创建令牌';

	/// zh-CN: 'GitHub 个人访问令牌'
	String get token => 'GitHub 个人访问令牌';

	/// zh-CN: 'GitHub 连接方式'
	String get cli => 'GitHub 连接方式';

	/// zh-CN: '本机自带命令行'
	String get cliModeHost => '本机自带命令行';

	/// zh-CN: '内置命令行'
	String get cliModeBuiltin => '内置命令行';

	/// zh-CN: '使用本机已登录的 GitHub CLI（gh），不在设备中保存令牌。'
	String get cliModeHostHelp => '使用本机已登录的 GitHub CLI（gh），不在设备中保存令牌。';

	/// zh-CN: '与移动端一致，使用 GitHub 个人访问令牌同步，验证后加密保存在本机保管库。'
	String get cliModeBuiltinHelp => '与移动端一致，使用 GitHub 个人访问令牌同步，验证后加密保存在本机保管库。';

	/// zh-CN: '私有仓库名或 owner/repo'
	String get repo => '私有仓库名或 owner/repo';

	/// zh-CN: 'WebDAV 上传失败（403）。上传流量已用尽，请等额度恢复或切换同步服务。'
	String get quota => 'WebDAV 上传失败（403）。上传流量已用尽，请等额度恢复或切换同步服务。';

	/// zh-CN: '连接测试只检查访问权限，上传额度以实际同步为准。'
	String get readOnly => '连接测试只检查访问权限，上传额度以实际同步为准。';

	/// zh-CN: '验证并保存'
	String get verify => '验证并保存';

	/// zh-CN: '登录信息不完整，请检查表单。'
	String get failed => '登录信息不完整，请检查表单。';

	/// zh-CN: '请使用私有备份仓库。'
	String get privateOnly => '请使用私有备份仓库。';

	/// zh-CN: '请检查令牌、私有仓库名称和访问权限。'
	String get denied => '请检查令牌、私有仓库名称和访问权限。';

	/// zh-CN: '已验证 GitHub 私有仓库并保存配置。'
	String get verified => '已验证 GitHub 私有仓库并保存配置。';

	/// zh-CN: '如需新建私有仓库，令牌还需有建仓权限。'
	String get createHelp => '如需新建私有仓库，令牌还需有建仓权限。';
}
