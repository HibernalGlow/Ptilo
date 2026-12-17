///
/// Generated file. Do not edit.
///
// coverage:ignore-file
// ignore_for_file: type=lint, unused_import
// dart format off

part of 'detail_strings.g.dart';

// Path: <root>
typedef TranslationsZhCn = Translations; // ignore: unused_element
class Translations with BaseTranslations<DetailTranslationLocale, Translations> {
	/// You can call this constructor and build your own translation instance of this locale.
	/// Constructing via the enum [DetailTranslationLocale.build] is preferred.
	Translations({Map<String, Node>? overrides, PluralResolver? cardinalResolver, PluralResolver? ordinalResolver, TranslationMetadata<DetailTranslationLocale, Translations>? meta})
		: assert(overrides == null, 'Set "translation_overrides: true" in order to enable this feature.'),
		  _meta = meta ?? TranslationMetadata(
		    locale: DetailTranslationLocale.zhCn,
		    overrides: overrides ?? {},
		    cardinalResolver: cardinalResolver,
		    ordinalResolver: ordinalResolver,
		  ) {
		_meta.setFlatMapFunction(_flatMapFunction);
	}

	/// Metadata for the translations of <zh-CN>.
	final TranslationMetadata<DetailTranslationLocale, Translations> _meta;
	@override TranslationMetadata<DetailTranslationLocale, Translations> get $meta => _meta;

	/// Access flat map
	dynamic operator[](String key) => _meta.getTranslation(key);

	late final Translations _root = this; // ignore: unused_field

	Translations $copyWith({TranslationMetadata<DetailTranslationLocale, Translations>? meta}) => Translations(meta: meta ?? this.$meta);

	// Translations
	late final Translations$ptilo$zh_CN ptilo = Translations$ptilo$zh_CN.internal(_root);
}

// Path: ptilo
class Translations$ptilo$zh_CN {
	Translations$ptilo$zh_CN.internal(this._root);

	final Translations _root; // ignore: unused_field

	// Translations

	/// zh-CN: '多标签'
	String get workTabs => '多标签';

	/// zh-CN: '切换已打开的作品'
	String get workTabsHint => '切换已打开的作品';

	/// zh-CN: '内联显示'
	String get tabsInline => '内联显示';

	/// zh-CN: '悬停显示'
	String get tabsHover => '悬停显示';

	/// zh-CN: '图片下方'
	String get tabsBelow => '图片下方';

	/// zh-CN: '作为模块排序'
	String get tabsModule => '作为模块排序';

	/// zh-CN: '作品墙'
	String get workWall => '作品墙';

	/// zh-CN: '收起多标签'
	String get hideWorkTabs => '收起多标签';

	/// zh-CN: '关闭标签页'
	String get tabClose => '关闭标签页';

	/// zh-CN: '关闭其他标签页'
	String get tabCloseOthers => '关闭其他标签页';

	/// zh-CN: '关闭右侧标签页'
	String get tabCloseToRight => '关闭右侧标签页';

	/// zh-CN: '关闭全部标签页'
	String get tabCloseAll => '关闭全部标签页';

	/// zh-CN: '翻译详情'
	String get translate => '翻译详情';

	/// zh-CN: '翻译中'
	String get translating => '翻译中';

	/// zh-CN: '显示原文'
	String get original => '显示原文';

	/// zh-CN: '重试翻译'
	String get retry => '重试翻译';

	/// zh-CN: '选择翻译引擎'
	String get engine => '选择翻译引擎';

	/// zh-CN: 'Google 网页翻译（免费，联网）'
	String get google => 'Google 网页翻译（免费，联网）';

	/// zh-CN: 'Apple 系统翻译（日语原文）'
	String get apple => 'Apple 系统翻译（日语原文）';

	/// zh-CN: '本地模型'
	String get local => '本地模型';

	/// zh-CN: '配置本地模型'
	String get configureLocal => '配置本地模型';

	/// zh-CN: '本机 OpenAI 兼容服务地址'
	String get endpoint => '本机 OpenAI 兼容服务地址';

	/// zh-CN: '模型名称'
	String get model => '模型名称';

	/// zh-CN: '请先启动本机推理服务。Ollama 可用 http://127.0.0.1:11434/v1。'
	String get localHint => '请先启动本机推理服务。Ollama 可用 http://127.0.0.1:11434/v1。';

	/// zh-CN: '取消'
	String get cancel => '取消';

	/// zh-CN: '翻译'
	String get apply => '翻译';

	/// zh-CN: 'Apple 系统翻译当前无法使用 $source → $target 的语言包。请检查这两个语言是否已下载，再重试。'
	String languagePack({required Object source, required Object target}) => 'Apple 系统翻译当前无法使用 ${source} → ${target} 的语言包。请检查这两个语言是否已下载，再重试。';

	/// zh-CN: '当前宿主无法调用 Apple 系统翻译（需 macOS 26 或更高版本）。'
	String get unavailable => '当前宿主无法调用 Apple 系统翻译（需 macOS 26 或更高版本）。';

	/// zh-CN: 'Apple 系统翻译不支持当前语言组合。'
	String get unsupported => 'Apple 系统翻译不支持当前语言组合。';

	/// zh-CN: '翻译失败，仍显示原文。可重试或切换引擎。'
	String get failed => '翻译失败，仍显示原文。可重试或切换引擎。';

	/// zh-CN: 'Index Translate（在线，无需密钥）'
	String get indexTranslate => 'Index Translate（在线，无需密钥）';

	/// zh-CN: '百度翻译'
	String get baidu => '百度翻译';

	/// zh-CN: '微软翻译（Azure）'
	String get microsoft => '微软翻译（Azure）';

	/// zh-CN: '配置 $engine'
	String cloudCredentials({required Object engine}) => '配置 ${engine}';

	/// zh-CN: '凭据保存到此设备的系统安全存储，不随设置同步。使用此引擎时，原文会发给所选服务。'
	String get cloudCredentialsHint => '凭据保存到此设备的系统安全存储，不随设置同步。使用此引擎时，原文会发给所选服务。';

	/// zh-CN: '百度 App ID'
	String get baiduAppId => '百度 App ID';

	/// zh-CN: '百度密钥'
	String get baiduSecret => '百度密钥';

	/// zh-CN: 'Azure Translator 密钥'
	String get microsoftKey => 'Azure Translator 密钥';

	/// zh-CN: 'Azure 区域（全球资源可留空）'
	String get microsoftRegion => 'Azure 区域（全球资源可留空）';

	/// zh-CN: '此项必填'
	String get requiredField => '此项必填';

	/// zh-CN: '翻译服务拒绝了凭据。请从引擎菜单重新配置。'
	String get credentialsRejected => '翻译服务拒绝了凭据。请从引擎菜单重新配置。';

	/// zh-CN: '请求过于频繁或额度不足。请稍后重试或切换引擎。'
	String get rateLimited => '请求过于频繁或额度不足。请稍后重试或切换引擎。';

	/// zh-CN: '所选翻译引擎不支持此语言。'
	String get cloudUnsupported => '所选翻译引擎不支持此语言。';

	/// zh-CN: '自动翻译作品内容'
	String get automatic => '自动翻译作品内容';

	/// zh-CN: '在瀑布流、信息流和详情中自动翻译。使用在线引擎时，文本会发送到所选服务。'
	String get automaticHint => '在瀑布流、信息流和详情中自动翻译。使用在线引擎时，文本会发送到所选服务。';

	/// zh-CN: '全局翻译设置'
	String get settings => '全局翻译设置';

	/// zh-CN: '作者与关注标识'
	String get authorIndicators => '作者与关注标识';

	/// zh-CN: '关注对勾'
	String get followCheck => '关注对勾';

	/// zh-CN: '关注底色'
	String get followTint => '关注底色';

	/// zh-CN: '在线引擎会接收作品文本。'
	String get networkHint => '在线引擎会接收作品文本。';

	/// zh-CN: '星辰坠落之夜的美术馆'
	String get sampleTitle => '星辰坠落之夜的美术馆';

	/// zh-CN: '翻译显示方式'
	String get displayMode => '翻译显示方式';

	/// zh-CN: '仅原文（不翻译）'
	String get originalOnly => '仅原文（不翻译）';

	/// zh-CN: '仅译文'
	String get translatedOnly => '仅译文';

	/// zh-CN: '双语 · 译文在上'
	String get translatedAbove => '双语 · 译文在上';

	/// zh-CN: '双语 · 译文在下'
	String get translatedBelow => '双语 · 译文在下';

	/// zh-CN: '默认引擎'
	String get defaultEngine => '默认引擎';

	/// zh-CN: 'Index Translate 档位'
	String get indexModel => 'Index Translate 档位';

	/// zh-CN: '回退顺序'
	String get fallbackOrder => '回退顺序';

	/// zh-CN: '仅在失败时从上到下尝试。百度、微软和本地模型需先从引擎菜单配置。'
	String get fallbackHint => '仅在失败时从上到下尝试。百度、微软和本地模型需先从引擎菜单配置。';

	/// zh-CN: '添加回退引擎'
	String get addFallback => '添加回退引擎';

	/// zh-CN: '上移'
	String get moveUp => '上移';

	/// zh-CN: '移除'
	String get remove => '移除';

	/// zh-CN: '最大并发数'
	String get concurrency => '最大并发数';

	/// zh-CN: '1（串行）'
	String get serial => '1（串行）';

	/// zh-CN: '分段长度'
	String get segmentLength => '分段长度';

	/// zh-CN: '不拆分单项'
	String get wholeFields => '不拆分单项';

	/// zh-CN: '每段最多 $count 字符'
	String segmentChars({required Object count}) => '每段最多 ${count} 字符';

	/// zh-CN: '分担并发的引擎'
	String get parallelEngines => '分担并发的引擎';

	/// zh-CN: '被选中的引擎和默认引擎轮流处理不同段。请先把引擎加入回退顺序；Apple 及其后的引擎只参与回退。'
	String get parallelHint => '被选中的引擎和默认引擎轮流处理不同段。请先把引擎加入回退顺序；Apple 及其后的引擎只参与回退。';

	/// zh-CN: '标签词典（离线）'
	String get tagDictionaryTitle => '标签词典（离线）';

	/// zh-CN: '离线词典按各类内容设置的顺序参与翻译。'
	String get tagDictionaryHint => '离线词典按各类内容设置的顺序参与翻译。';

	/// zh-CN: '已导入 $sites 个站点，共 $rows 条词条'
	String tagDictionaryStatus({required Object sites, required Object rows}) => '已导入 ${sites} 个站点，共 ${rows} 条词条';

	/// zh-CN: '尚未导入标签词典'
	String get tagDictionaryEmpty => '尚未导入标签词典';

	/// zh-CN: '管理标签词典'
	String get tagDictionaryManage => '管理标签词典';

	/// zh-CN: '保存'
	String get save => '保存';

	/// zh-CN: '未能保存全局翻译设置。'
	String get saveFailed => '未能保存全局翻译设置。';

	/// zh-CN: '翻译引擎尚未配置。请从引擎菜单配置后重试。'
	String get notConfigured => '翻译引擎尚未配置。请从引擎菜单配置后重试。';

	/// zh-CN: '无法写入系统安全存储，凭据仅在当前详情页有效。'
	String get credentialSaveFailed => '无法写入系统安全存储，凭据仅在当前详情页有效。';

	/// zh-CN: '请填写不含凭据和查询参数的本机 HTTP 地址及模型名称。'
	String get invalidLocal => '请填写不含凭据和查询参数的本机 HTTP 地址及模型名称。';

	/// zh-CN: '按滑动距离连续翻页'
	String get carouselDistancePaging => '按滑动距离连续翻页';

	/// zh-CN: '关闭时滑动一整屏最多翻 1 张；开启后按滑动距离连续翻多张'
	String get carouselDistancePagingHint => '关闭时滑动一整屏最多翻 1 张；开启后按滑动距离连续翻多张';

	/// zh-CN: '每翻一张所需滑动距离'
	String get carouselDistanceThreshold => '每翻一张所需滑动距离';

	/// zh-CN: '$percent% 屏宽/张'
	String carouselDistanceThresholdValue({required Object percent}) => '${percent}% 屏宽/张';

	/// zh-CN: '10% 灵敏'
	String get carouselDistanceFast => '10% 灵敏';

	/// zh-CN: '35% 默认'
	String get carouselDistanceDefault => '35% 默认';

	/// zh-CN: '100% 一屏一张'
	String get carouselDistanceOnePerScreen => '100% 一屏一张';

	/// zh-CN: '词典：$source'
	String tagOriginDictionary({required Object source}) => '词典：${source}';

	/// zh-CN: '站点官方译名'
	String get tagOriginOfficial => '站点官方译名';

	/// zh-CN: '翻译引擎：$engine'
	String tagOriginEngine({required Object engine}) => '翻译引擎：${engine}';

	/// zh-CN: '人工锁定'
	String get dictSourceLocked => '人工锁定';

	/// zh-CN: '人工译名'
	String get dictSourceManual => '人工译名';

	/// zh-CN: '站点原生'
	String get dictSourceSiteNative => '站点原生';

	/// zh-CN: '社区词典'
	String get dictSourceCommunity => '社区词典';

	/// zh-CN: '在线缓存'
	String get dictSourceOnlineCache => '在线缓存';

	/// zh-CN: '跨站继承'
	String get dictSourceCrossSite => '跨站继承';

	/// zh-CN: '词典 LLM 兜底'
	String get dictSourceLlm => '词典 LLM 兜底';

	/// zh-CN: '离线词典'
	String get dictSourceOffline => '离线词典';

	/// zh-CN: '翻译来源顺序'
	String get routeOrder => '翻译来源顺序';

	/// zh-CN: '选择内容类型，按从上到下的顺序尝试。移除全部来源后，这类内容只显示原文。'
	String get routeHint => '选择内容类型，按从上到下的顺序尝试。移除全部来源后，这类内容只显示原文。';

	/// zh-CN: '标题'
	String get routeTitle => '标题';

	/// zh-CN: '作者名'
	String get routeAuthor => '作者名';

	/// zh-CN: '标签'
	String get routeTag => '标签';

	/// zh-CN: '正文与评论'
	String get routeBody => '正文与评论';

	/// zh-CN: '翻译引擎'
	String get routeEngine => '翻译引擎';

	/// zh-CN: '恢复默认'
	String get routeReset => '恢复默认';

	/// zh-CN: '编辑顺序'
	String get routeEdit => '编辑顺序';

	/// zh-CN: '下移'
	String get moveDown => '下移';

	/// zh-CN: '此类内容的优先引擎'
	String get preferredEngine => '此类内容的优先引擎';

	/// zh-CN: '跟随全局设置'
	String get followGlobal => '跟随全局设置';

	/// zh-CN: '指定后先由该引擎翻译，失败时再按全局顺序回退。'
	String get preferredEngineHint => '指定后先由该引擎翻译，失败时再按全局顺序回退。';
}

/// The flat map containing all translations for locale <zh-CN>.
/// Only for edge cases! For simple maps, use the map function of this library.
///
/// The Dart AOT compiler has issues with very large switch statements,
/// so the map is split into smaller functions (512 entries each).
extension on Translations {
	dynamic _flatMapFunction(String path) {
		return switch (path) {
			'ptilo.workTabs' => '多标签',
			'ptilo.workTabsHint' => '切换已打开的作品',
			'ptilo.tabsInline' => '内联显示',
			'ptilo.tabsHover' => '悬停显示',
			'ptilo.tabsBelow' => '图片下方',
			'ptilo.tabsModule' => '作为模块排序',
			'ptilo.workWall' => '作品墙',
			'ptilo.hideWorkTabs' => '收起多标签',
			'ptilo.tabClose' => '关闭标签页',
			'ptilo.tabCloseOthers' => '关闭其他标签页',
			'ptilo.tabCloseToRight' => '关闭右侧标签页',
			'ptilo.tabCloseAll' => '关闭全部标签页',
			'ptilo.translate' => '翻译详情',
			'ptilo.translating' => '翻译中',
			'ptilo.original' => '显示原文',
			'ptilo.retry' => '重试翻译',
			'ptilo.engine' => '选择翻译引擎',
			'ptilo.google' => 'Google 网页翻译（免费，联网）',
			'ptilo.apple' => 'Apple 系统翻译（日语原文）',
			'ptilo.local' => '本地模型',
			'ptilo.configureLocal' => '配置本地模型',
			'ptilo.endpoint' => '本机 OpenAI 兼容服务地址',
			'ptilo.model' => '模型名称',
			'ptilo.localHint' => '请先启动本机推理服务。Ollama 可用 http://127.0.0.1:11434/v1。',
			'ptilo.cancel' => '取消',
			'ptilo.apply' => '翻译',
			'ptilo.languagePack' => ({required Object source, required Object target}) => 'Apple 系统翻译当前无法使用 ${source} → ${target} 的语言包。请检查这两个语言是否已下载，再重试。',
			'ptilo.unavailable' => '当前宿主无法调用 Apple 系统翻译（需 macOS 26 或更高版本）。',
			'ptilo.unsupported' => 'Apple 系统翻译不支持当前语言组合。',
			'ptilo.failed' => '翻译失败，仍显示原文。可重试或切换引擎。',
			'ptilo.indexTranslate' => 'Index Translate（在线，无需密钥）',
			'ptilo.baidu' => '百度翻译',
			'ptilo.microsoft' => '微软翻译（Azure）',
			'ptilo.cloudCredentials' => ({required Object engine}) => '配置 ${engine}',
			'ptilo.cloudCredentialsHint' => '凭据保存到此设备的系统安全存储，不随设置同步。使用此引擎时，原文会发给所选服务。',
			'ptilo.baiduAppId' => '百度 App ID',
			'ptilo.baiduSecret' => '百度密钥',
			'ptilo.microsoftKey' => 'Azure Translator 密钥',
			'ptilo.microsoftRegion' => 'Azure 区域（全球资源可留空）',
			'ptilo.requiredField' => '此项必填',
			'ptilo.credentialsRejected' => '翻译服务拒绝了凭据。请从引擎菜单重新配置。',
			'ptilo.rateLimited' => '请求过于频繁或额度不足。请稍后重试或切换引擎。',
			'ptilo.cloudUnsupported' => '所选翻译引擎不支持此语言。',
			'ptilo.automatic' => '自动翻译作品内容',
			'ptilo.automaticHint' => '在瀑布流、信息流和详情中自动翻译。使用在线引擎时，文本会发送到所选服务。',
			'ptilo.settings' => '全局翻译设置',
			'ptilo.authorIndicators' => '作者与关注标识',
			'ptilo.followCheck' => '关注对勾',
			'ptilo.followTint' => '关注底色',
			'ptilo.networkHint' => '在线引擎会接收作品文本。',
			'ptilo.sampleTitle' => '星辰坠落之夜的美术馆',
			'ptilo.displayMode' => '翻译显示方式',
			'ptilo.originalOnly' => '仅原文（不翻译）',
			'ptilo.translatedOnly' => '仅译文',
			'ptilo.translatedAbove' => '双语 · 译文在上',
			'ptilo.translatedBelow' => '双语 · 译文在下',
			'ptilo.defaultEngine' => '默认引擎',
			'ptilo.indexModel' => 'Index Translate 档位',
			'ptilo.fallbackOrder' => '回退顺序',
			'ptilo.fallbackHint' => '仅在失败时从上到下尝试。百度、微软和本地模型需先从引擎菜单配置。',
			'ptilo.addFallback' => '添加回退引擎',
			'ptilo.moveUp' => '上移',
			'ptilo.remove' => '移除',
			'ptilo.concurrency' => '最大并发数',
			'ptilo.serial' => '1（串行）',
			'ptilo.segmentLength' => '分段长度',
			'ptilo.wholeFields' => '不拆分单项',
			'ptilo.segmentChars' => ({required Object count}) => '每段最多 ${count} 字符',
			'ptilo.parallelEngines' => '分担并发的引擎',
			'ptilo.parallelHint' => '被选中的引擎和默认引擎轮流处理不同段。请先把引擎加入回退顺序；Apple 及其后的引擎只参与回退。',
			'ptilo.tagDictionaryTitle' => '标签词典（离线）',
			'ptilo.tagDictionaryHint' => '离线词典按各类内容设置的顺序参与翻译。',
			'ptilo.tagDictionaryStatus' => ({required Object sites, required Object rows}) => '已导入 ${sites} 个站点，共 ${rows} 条词条',
			'ptilo.tagDictionaryEmpty' => '尚未导入标签词典',
			'ptilo.tagDictionaryManage' => '管理标签词典',
			'ptilo.save' => '保存',
			'ptilo.saveFailed' => '未能保存全局翻译设置。',
			'ptilo.notConfigured' => '翻译引擎尚未配置。请从引擎菜单配置后重试。',
			'ptilo.credentialSaveFailed' => '无法写入系统安全存储，凭据仅在当前详情页有效。',
			'ptilo.invalidLocal' => '请填写不含凭据和查询参数的本机 HTTP 地址及模型名称。',
			'ptilo.carouselDistancePaging' => '按滑动距离连续翻页',
			'ptilo.carouselDistancePagingHint' => '关闭时滑动一整屏最多翻 1 张；开启后按滑动距离连续翻多张',
			'ptilo.carouselDistanceThreshold' => '每翻一张所需滑动距离',
			'ptilo.carouselDistanceThresholdValue' => ({required Object percent}) => '${percent}% 屏宽/张',
			'ptilo.carouselDistanceFast' => '10% 灵敏',
			'ptilo.carouselDistanceDefault' => '35% 默认',
			'ptilo.carouselDistanceOnePerScreen' => '100% 一屏一张',
			'ptilo.tagOriginDictionary' => ({required Object source}) => '词典：${source}',
			'ptilo.tagOriginOfficial' => '站点官方译名',
			'ptilo.tagOriginEngine' => ({required Object engine}) => '翻译引擎：${engine}',
			'ptilo.dictSourceLocked' => '人工锁定',
			'ptilo.dictSourceManual' => '人工译名',
			'ptilo.dictSourceSiteNative' => '站点原生',
			'ptilo.dictSourceCommunity' => '社区词典',
			'ptilo.dictSourceOnlineCache' => '在线缓存',
			'ptilo.dictSourceCrossSite' => '跨站继承',
			'ptilo.dictSourceLlm' => '词典 LLM 兜底',
			'ptilo.dictSourceOffline' => '离线词典',
			'ptilo.routeOrder' => '翻译来源顺序',
			'ptilo.routeHint' => '选择内容类型，按从上到下的顺序尝试。移除全部来源后，这类内容只显示原文。',
			'ptilo.routeTitle' => '标题',
			'ptilo.routeAuthor' => '作者名',
			'ptilo.routeTag' => '标签',
			'ptilo.routeBody' => '正文与评论',
			'ptilo.routeEngine' => '翻译引擎',
			'ptilo.routeReset' => '恢复默认',
			'ptilo.routeEdit' => '编辑顺序',
			'ptilo.moveDown' => '下移',
			'ptilo.preferredEngine' => '此类内容的优先引擎',
			'ptilo.followGlobal' => '跟随全局设置',
			'ptilo.preferredEngineHint' => '指定后先由该引擎翻译，失败时再按全局顺序回退。',
			_ => null,
		};
	}
}
