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
	late final Translations$ptilo$zh_CN ptilo = Translations$ptilo$zh_CN.internal(_root);
}

// Path: ptilo
class Translations$ptilo$zh_CN {
	Translations$ptilo$zh_CN.internal(this._root);

	final Translations _root; // ignore: unused_field

	// Translations

	/// zh-CN: 'Telegram'
	String get title => 'Telegram';

	/// zh-CN: '会话与消息'
	String get subtitle => '会话与消息';

	/// zh-CN: '手机号（含国际区号）'
	String get phone => '手机号（含国际区号）';

	/// zh-CN: '登录验证码'
	String get code => '登录验证码';

	/// zh-CN: '两步验证密码'
	String get password => '两步验证密码';

	/// zh-CN: '登录 Telegram'
	String get signIn => '登录 Telegram';

	/// zh-CN: '获取验证码'
	String get request => '获取验证码';

	/// zh-CN: '继续'
	String get submit => '继续';

	/// zh-CN: '重新输入手机号'
	String get restart => '重新输入手机号';

	/// zh-CN: '此客户端使用共享应用凭据，Telegram 可能限制登录或账号使用。'
	String get notice => '此客户端使用共享应用凭据，Telegram 可能限制登录或账号使用。';

	/// zh-CN: '检查登录状态'
	String get check => '检查登录状态';

	/// zh-CN: '退出登录'
	String get logout => '退出登录';

	/// zh-CN: '退出此设备上的 Telegram？'
	String get confirmLogout => '退出此设备上的 Telegram？';

	/// zh-CN: '未能确认退出结果，请检查登录状态和 Telegram 的设备列表。'
	String get logoutError => '未能确认退出结果，请检查登录状态和 Telegram 的设备列表。';

	/// zh-CN: '验证码无效或已过期，请重试或重新获取。'
	String get invalidCode => '验证码无效或已过期，请重试或重新获取。';

	/// zh-CN: '密码错误，请重新输入。'
	String get invalidPassword => '密码错误，请重新输入。';

	/// zh-CN: '请检查国际区号和手机号，只输入数字和开头的加号。'
	String get invalidPhone => '请检查国际区号和手机号，只输入数字和开头的加号。';

	/// zh-CN: '登录已失效，请重新登录。'
	String get expired => '登录已失效，请重新登录。';

	/// zh-CN: '请求过于频繁，请稍后重试。'
	String get rate => '请求过于频繁，请稍后重试。';

	/// zh-CN: '无法连接 Telegram，请检查网络后重试。'
	String get unavailable => '无法连接 Telegram，请检查网络后重试。';

	/// zh-CN: '无法访问本机登录数据，请检查存储权限。'
	String get storage => '无法访问本机登录数据，请检查存储权限。';

	/// zh-CN: '操作被拒绝，请检查输入及账号权限。'
	String get rejected => '操作被拒绝，请检查输入及账号权限。';

	/// zh-CN: '无法访问该会话，请刷新会话列表。'
	String get noChat => '无法访问该会话，请刷新会话列表。';

	/// zh-CN: '会话'
	String get chats => '会话';

	/// zh-CN: '消息'
	String get messages => '消息';

	/// zh-CN: '搜索会话或用户名'
	String get findChats => '搜索会话或用户名';

	/// zh-CN: '搜索所有消息'
	String get findMessages => '搜索所有消息';

	/// zh-CN: '搜索此会话'
	String get findHere => '搜索此会话';

	/// zh-CN: '搜索'
	String get search => '搜索';

	/// zh-CN: '刷新'
	String get refresh => '刷新';

	/// zh-CN: '重试'
	String get retry => '重试';

	/// zh-CN: '还没有会话'
	String get noChats => '还没有会话';

	/// zh-CN: '没有找到匹配项'
	String get noResults => '没有找到匹配项';

	/// zh-CN: '还没有消息'
	String get noMessages => '还没有消息';

	/// zh-CN: '选择会话查看消息'
	String get choose => '选择会话查看消息';

	/// zh-CN: '加载更早的消息'
	String get older => '加载更早的消息';

	/// zh-CN: '私聊'
	String get user => '私聊';

	/// zh-CN: '群组'
	String get group => '群组';

	/// zh-CN: '频道'
	String get channel => '频道';

	/// zh-CN: '会话 $id'
	String chatId({required Object id}) => '会话 ${id}';

	/// zh-CN: '发送者 $id'
	String sender({required Object id}) => '发送者 ${id}';

	/// zh-CN: '回复 #$id'
	String reply({required Object id}) => '回复 #${id}';

	/// zh-CN: '图片'
	String get photo => '图片';

	/// zh-CN: '查看大图'
	String get openPhoto => '查看大图';

	/// zh-CN: '查看剧透内容'
	String get spoiler => '查看剧透内容';

	/// zh-CN: '图片加载失败'
	String get imageError => '图片加载失败';

	/// zh-CN: '非文本消息'
	String get media => '非文本消息';

	/// zh-CN: '输入消息'
	String get compose => '输入消息';

	/// zh-CN: '发送'
	String get send => '发送';

	/// zh-CN: '发送结果未知，请先刷新会话核对，避免重复发送。'
	String get unknown => '发送结果未知，请先刷新会话核对，避免重复发送。';

	/// zh-CN: '未能发送，请检查会话权限后重试。'
	String get failed => '未能发送，请检查会话权限后重试。';

	/// zh-CN: '我的收藏'
	String get saved => '我的收藏';

	/// zh-CN: '作品详情'
	String get details => '作品详情';

	/// zh-CN: '视频'
	String get video => '视频';

	/// zh-CN: '播放视频'
	String get play => '播放视频';

	/// zh-CN: '暂停'
	String get pause => '暂停';

	/// zh-CN: '视频加载失败'
	String get videoError => '视频加载失败';

	/// zh-CN: '作品标签'
	String get tags => '作品标签';

	/// zh-CN: '转发自 $source'
	String forwarded({required Object source}) => '转发自 ${source}';

	/// zh-CN: '未知发送者'
	String get senderUnknown => '未知发送者';

	/// zh-CN: '消息 #$id'
	String messageNumber({required Object id}) => '消息 #${id}';

	/// zh-CN: '全屏'
	String get fullscreen => '全屏';

	/// zh-CN: '退出全屏'
	String get exitFullscreen => '退出全屏';

	/// zh-CN: '播放速度'
	String get speed => '播放速度';

	/// zh-CN: '音量'
	String get volume => '音量';

	/// zh-CN: '字幕'
	String get subtitles => '字幕';

	/// zh-CN: '缓冲中…'
	String get buffering => '缓冲中…';

	/// zh-CN: '后退 10 秒'
	String get backward => '后退 10 秒';

	/// zh-CN: '前进 10 秒'
	String get forward => '前进 10 秒';

	/// zh-CN: '更多'
	String get more => '更多';

	/// zh-CN: '媒体信息'
	String get info => '媒体信息';

	/// zh-CN: '将评论区媒体加入阅读器'
	String get readerDiscussionMedia => '将评论区媒体加入阅读器';

	/// zh-CN: '开启后，阅读器会在频道原帖后按顺序加入评论消息中的媒体。'
	String get readerDiscussionMediaDescription => '开启后，阅读器会在频道原帖后按顺序加入评论消息中的媒体。';
}
