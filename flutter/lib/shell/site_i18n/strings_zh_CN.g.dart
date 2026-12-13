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

	/// zh-CN: '收藏标签'
	String get tagFavorites => '收藏标签';

	/// zh-CN: '屏蔽标签'
	String get tagMutes => '屏蔽标签';

	/// zh-CN: '筛选或添加标签'
	String get tagInput => '筛选或添加标签';

	/// zh-CN: '跨站同步预览'
	String get tagSync => '跨站同步预览';

	/// zh-CN: '合并到本地'
	String get tagLocal => '合并到本地';

	/// zh-CN: '待确认'
	String get tagNoMatch => '待确认';

	/// zh-CN: '查询 Danbooru Wiki'
	String get tagWiki => '查询 Danbooru Wiki';

	/// zh-CN: '已保存'
	String get tagSaved => '已保存';

	/// zh-CN: '操作未完成，请检查连接或账号后重试'
	String get tagFailed => '操作未完成，请检查连接或账号后重试';

	/// zh-CN: '写入 Danbooru 保存搜索'
	String get tagRemote => '写入 Danbooru 保存搜索';

	/// zh-CN: '网站账号'
	String get tagAccount => '网站账号';

	/// zh-CN: '此站需手动保存，可复制匹配结果'
	String get tagManual => '此站需手动保存，可复制匹配结果';

	/// zh-CN: '请先配置 Danbooru 账号和 API Key'
	String get tagLogin => '请先配置 Danbooru 账号和 API Key';

	/// zh-CN: '目标标签'
	String get tagMatch => '目标标签';

	/// zh-CN: '本地已有'
	String get tagSame => '本地已有';

	/// zh-CN: '已合并'
	String get tagDone => '已合并';

	/// zh-CN: '复制标签'
	String get tagCopy => '复制标签';

	/// zh-CN: '没有匹配的标签'
	String get tagEmpty => '没有匹配的标签';

	/// zh-CN: '按站点管理收藏标签和屏蔽规则'
	String get tagSummary => '按站点管理收藏标签和屏蔽规则';

	/// zh-CN: '选择要同步的标签'
	String get tagSelect => '选择要同步的标签';

	/// zh-CN: '搜索标签'
	String get tagSearch => '搜索标签';

	/// zh-CN: '保存结果未确认，请先核对网站账号'
	String get tagError => '保存结果未确认，请先核对网站账号';

	/// zh-CN: '收藏镜像'
	String get mirrorLocal => '收藏镜像';

	/// zh-CN: '在线列表'
	String get mirrorCloud => '在线列表';

	/// zh-CN: '私密收藏'
	String get mirrorPrivate => '私密收藏';

	/// zh-CN: '公开'
	String get mirrorPublic => '公开';

	/// zh-CN: '私密'
	String get mirrorSecret => '私密';

	/// zh-CN: '全量校准中 · 已核对 ${count} 件'
	String mirrorFull({required Object count}) => '全量校准中 · 已核对 ${count} 件';

	/// zh-CN: '检查新增 · 已核对 ${count} 件'
	String mirrorChecking({required Object count}) => '检查新增 · 已核对 ${count} 件';

	/// zh-CN: '已校准 · 本地 ${count} 件'
	String mirrorReady({required Object count}) => '已校准 · 本地 ${count} 件';

	/// zh-CN: '上次同步 ${time}'
	String mirrorLast({required Object time}) => '上次同步 ${time}';

	/// zh-CN: '尚未校准 · 本地 ${count} 件'
	String mirrorIdle({required Object count}) => '尚未校准 · 本地 ${count} 件';

	/// zh-CN: '在线 · 已加载 ${count} 件'
	String mirrorOnlineCount({required Object count}) => '在线 · 已加载 ${count} 件';

	/// zh-CN: '同步失败 · 保留 ${count} 件 · 点刷新重试'
	String mirrorFailed({required Object count}) => '同步失败 · 保留 ${count} 件 · 点刷新重试';

	/// zh-CN: '空列表待确认 · 保留 ${count} 件'
	String mirrorPending({required Object count}) => '空列表待确认 · 保留 ${count} 件';

	/// zh-CN: '未校准完 · 本地 ${count} 件'
	String mirrorPartial({required Object count}) => '未校准完 · 本地 ${count} 件';

	/// zh-CN: '正在读取收藏…'
	String get mirrorBusy => '正在读取收藏…';

	/// zh-CN: '读取失败，请刷新重试'
	String get mirrorReadError => '读取失败，请刷新重试';

	/// zh-CN: '登录 Pixiv 后查看收藏'
	String get mirrorLogin => '登录 Pixiv 后查看收藏';

	/// zh-CN: '没有匹配的收藏'
	String get mirrorNoResults => '没有匹配的收藏';

	/// zh-CN: '暂无收藏'
	String get mirrorEmpty => '暂无收藏';

	/// zh-CN: '加载更多'
	String get mirrorMore => '加载更多';

	/// zh-CN: '最近收藏'
	String get mirrorNewest => '最近收藏';

	/// zh-CN: '最早收藏'
	String get mirrorOldest => '最早收藏';

	/// zh-CN: '搜索标题、画师、标签或作品 / 画师 ID'
	String get mirrorHint => '搜索标题、画师、标签或作品 / 画师 ID';

	/// zh-CN: '全量校准收藏镜像'
	String get mirrorFullRefresh => '全量校准收藏镜像';

	/// zh-CN: '${site} 收藏 · ${count} / ${total} 件'
	String mirrorSiteCount({required Object site, required Object count, required Object total}) => '${site} 收藏 · ${count} / ${total} 件';

	/// zh-CN: '切换到${mode}'
	String mirrorSwitch({required Object mode}) => '切换到${mode}';

	/// zh-CN: '匹配 ${count} 件'
	String mirrorMatched({required Object count}) => '匹配 ${count} 件';

	/// zh-CN: '图标叠色'
	String get navLayeredIcons => '图标叠色';

	/// zh-CN: '单形'
	String get navSingleShape => '单形';

	/// zh-CN: '双形叠加'
	String get navDoubleShape => '双形叠加';

	/// zh-CN: '后层'
	String get navLayerBack => '后层';

	/// zh-CN: '前层'
	String get navLayerFront => '前层';

	/// zh-CN: '随机换形'
	String get navLayerShuffle => '随机换形';

	/// zh-CN: '每次选中时随机'
	String get navRandomOnSelect => '每次选中时随机';

	/// zh-CN: '背景形状'
	String get navLayerEdit => '背景形状';

	/// zh-CN: '收藏查重'
	String get similarTitle => '收藏查重';

	/// zh-CN: '待核对'
	String get similarReview => '待核对';

	/// zh-CN: '本地聚合'
	String get similarLibrary => '本地聚合';

	/// zh-CN: '已处理'
	String get similarDone => '已处理';

	/// zh-CN: '归为同组'
	String get similarGroup => '归为同组';

	/// zh-CN: '仅留左图'
	String get similarLeft => '仅留左图';

	/// zh-CN: '仅留右图'
	String get similarRight => '仅留右图';

	/// zh-CN: '都保留'
	String get similarBoth => '都保留';

	/// zh-CN: '标为无关'
	String get similarUnrelated => '标为无关';

	/// zh-CN: '重新核对'
	String get similarUndo => '重新核对';

	/// zh-CN: '发现相似收藏'
	String get similarFound => '发现相似收藏';

	/// zh-CN: '同步与索引收藏'
	String get similarSync => '同步与索引收藏';

	/// zh-CN: '已全部核对'
	String get similarEmpty => '已全部核对';

	/// zh-CN: '还没有索引图片'
	String get similarStart => '还没有索引图片';

	/// zh-CN: '还没有处理记录'
	String get similarNoHistory => '还没有处理记录';

	/// zh-CN: '暂无可显示的图片'
	String get similarNoLibrary => '暂无可显示的图片';

	/// zh-CN: '上一对'
	String get similarPrevious => '上一对';

	/// zh-CN: '下一对'
	String get similarNext => '下一对';

	/// zh-CN: '图片指纹相同'
	String get similarSameHash => '图片指纹相同';

	/// zh-CN: '图片指纹相近'
	String get similarCloseHash => '图片指纹相近';

	/// zh-CN: '放大查看 $label'
	String similarZoom({required Object label}) => '放大查看 ${label}';

	/// zh-CN: '未能保存处理结果，请刷新后核对'
	String get similarSavingError => '未能保存处理结果，请刷新后核对';

	/// zh-CN: '部分图片未能索引，请稍后重试'
	String get similarFailure => '部分图片未能索引，请稍后重试';

	/// zh-CN: '重试'
	String get similarRetry => '重试';

	/// zh-CN: '正在索引 $count 件'
	String similarScan({required Object count}) => '正在索引 ${count} 件';

	/// zh-CN: '已索引 $count 张 · 待核对 $pending 对'
	String similarCount({required Object count, required Object pending}) => '已索引 ${count} 张 · 待核对 ${pending} 对';

	/// zh-CN: '第 $number 页'
	String similarPage({required Object number}) => '第 ${number} 页';

	/// zh-CN: '仅影响本地聚合，云端收藏不变'
	String get similarLocal => '仅影响本地聚合，云端收藏不变';

	/// zh-CN: '同组图片 · $count 张'
	String similarMembers({required Object count}) => '同组图片 · ${count} 张';

	/// zh-CN: '未能加载相似收藏'
	String get similarError => '未能加载相似收藏';

	/// zh-CN: '已处理 $count 件'
	String similarComplete({required Object count}) => '已处理 ${count} 件';

	/// zh-CN: '首页'
	String get home => '首页';

	/// zh-CN: '作品标签'
	String get tags => '作品标签';

	/// zh-CN: '切换布局'
	String get layout => '切换布局';

	/// zh-CN: '附件'
	String get files => '附件';

	/// zh-CN: '下载全部原件'
	String get downloadAll => '下载全部原件';

	/// zh-CN: '仅下载图片'
	String get imagesOnly => '仅下载图片';

	/// zh-CN: '仅预览'
	String get previewOnly => '仅预览';

	/// zh-CN: '发布于'
	String get published => '发布于';

	/// zh-CN: '尺寸'
	String get dimensions => '尺寸';

	/// zh-CN: '最新'
	String get latest => '最新';

	/// zh-CN: '日榜'
	String get day => '日榜';

	/// zh-CN: '周榜'
	String get week => '周榜';

	/// zh-CN: '月榜'
	String get month => '月榜';

	/// zh-CN: '加载失败'
	String get error => '加载失败';

	/// zh-CN: '暂无作品'
	String get empty => '暂无作品';

	/// zh-CN: '加载更多'
	String get more => '加载更多';

	/// zh-CN: '刷新'
	String get refresh => '刷新';

	/// zh-CN: '重试'
	String get retry => '重试';

	/// zh-CN: '采集当前结果'
	String get collect => '采集当前结果';

	/// zh-CN: '已处理 ${count} 条，池内共 ${total} 条'
	String collected({required Object count, required Object total}) => '已处理 ${count} 条，池内共 ${total} 条';

	/// zh-CN: '未找到原文件'
	String get missingOriginal => '未找到原文件';

	/// zh-CN: '最早'
	String get oldest => '最早';

	/// zh-CN: '最近更新'
	String get updated => '最近更新';

	/// zh-CN: '查询超出 Danbooru 的标签上限，请减少标签或改用最新排序。'
	String get tagLimit => '查询超出 Danbooru 的标签上限，请减少标签或改用最新排序。';

	/// zh-CN: '画师'
	String get artist => '画师';

	/// zh-CN: '作品'
	String get copyright => '作品';

	/// zh-CN: '角色'
	String get character => '角色';

	/// zh-CN: '一般'
	String get general => '一般';

	/// zh-CN: '元数据'
	String get meta => '元数据';

	/// zh-CN: '上传者'
	String get uploader => '上传者';

	/// zh-CN: '本地关注上传者'
	String get followUploader => '本地关注上传者';

	/// zh-CN: '已在本地关注'
	String get followingUploader => '已在本地关注';

	/// zh-CN: '取消关注上传者'
	String get unfollowUploader => '取消关注上传者';

	/// zh-CN: '已关注的上传者'
	String get followedUploaders => '已关注的上传者';

	/// zh-CN: '还没有关注本站上传者'
	String get noUploaders => '还没有关注本站上传者';

	/// zh-CN: '无法保存关注状态，请重试'
	String get uploaderError => '无法保存关注状态，请重试';

	/// zh-CN: '出处'
	String get origin => '出处';

	/// zh-CN: '评分'
	String get score => '评分';

	/// zh-CN: '文件大小'
	String get size => '文件大小';

	/// zh-CN: '分级'
	String get rating => '分级';

	/// zh-CN: '其他'
	String get other => '其他';

	/// zh-CN: '在官网登录'
	String get login => '在官网登录';

	/// zh-CN: '站点账号'
	String get account => '站点账号';

	/// zh-CN: 'API 配置已保存到系统钥匙串'
	String get keySaved => 'API 配置已保存到系统钥匙串';

	/// zh-CN: '无法验证 API 配置，请检查站点地址和账号信息。'
	String get keyError => '无法验证 API 配置，请检查站点地址和账号信息。';

	/// zh-CN: '敏感'
	String get sensitive => '敏感';

	/// zh-CN: '存疑'
	String get questionable => '存疑';

	/// zh-CN: '限制级'
	String get explicit => '限制级';

	/// zh-CN: '全分级'
	String get allRatings => '全分级';

	/// zh-CN: '排序'
	String get sort => '排序';

	/// zh-CN: '最高分'
	String get highest => '最高分';

	/// zh-CN: '最多收藏'
	String get favorites => '最多收藏';

	/// zh-CN: '随机'
	String get random => '随机';

	/// zh-CN: '采集失败，请重试'
	String get collectFailed => '采集失败，请重试';

	/// zh-CN: '图源'
	String get sources => '图源';

	/// zh-CN: '跨源统一'
	String get acrossSources => '跨源统一';

	/// zh-CN: '换站重搜'
	String get searchElsewhere => '换站重搜';

	/// zh-CN: '图源与搜索工具'
	String get sourceTools => '图源与搜索工具';

	/// zh-CN: '媒体类型'
	String get media => '媒体类型';

	/// zh-CN: '${count} 个结果'
	String results({required Object count}) => '${count} 个结果';

	/// zh-CN: '站点排序'
	String get siteOrder => '站点排序';

	/// zh-CN: '已加载的结果'
	String get localOrder => '已加载的结果';

	/// zh-CN: '本地 · ${order}'
	String localSort({required Object order}) => '本地 · ${order}';

	/// zh-CN: '恢复站点顺序'
	String get restoreOrder => '恢复站点顺序';

	/// zh-CN: '多条件排序'
	String get advancedOrder => '多条件排序';

	/// zh-CN: '排序方式'
	String get orderBy => '排序方式';

	/// zh-CN: '收藏'
	String get byBookmarks => '收藏';

	/// zh-CN: '发布时间'
	String get byPublished => '发布时间';

	/// zh-CN: '浏览'
	String get byViews => '浏览';

	/// zh-CN: '收藏率'
	String get byRate => '收藏率';

	/// zh-CN: '页数'
	String get byPages => '页数';

	/// zh-CN: '标题'
	String get byTitle => '标题';

	/// zh-CN: '公式'
	String get byFormula => '公式';

	/// zh-CN: '热门'
	String get popular => '热门';

	/// zh-CN: '相关度'
	String get relevance => '相关度';

	/// zh-CN: '${days} 天榜'
	String popularDays({required Object days}) => '${days} 天榜';

	/// zh-CN: '${months} 月榜'
	String popularMonths({required Object months}) => '${months} 月榜';

	/// zh-CN: '年榜'
	String get yearly => '年榜';

	/// zh-CN: '历史排行'
	String get history => '历史排行';

	/// zh-CN: '清除日期'
	String get clearDate => '清除日期';

	/// zh-CN: '筛选'
	String get filter => '筛选';

	/// zh-CN: '结果内筛选'
	String get filterResults => '结果内筛选';

	/// zh-CN: '作品'
	String get worksMode => '作品';

	/// zh-CN: 'Pixiv 搜索条件'
	String get pixivFilter => 'Pixiv 搜索条件';

	/// zh-CN: '按新条件重新搜索'
	String get pixivFilterHint => '按新条件重新搜索';

	/// zh-CN: '返回搜索看板'
	String get searchBoard => '返回搜索看板';

	/// zh-CN: '在浏览器中打开'
	String get openBrowser => '在浏览器中打开';

	/// zh-CN: '仅筛选已加载的作品'
	String get filterSubtitle => '仅筛选已加载的作品';

	/// zh-CN: '更多操作'
	String get moreActions => '更多操作';

	/// zh-CN: '打开原站'
	String get openSite => '打开原站';

	/// zh-CN: '原站看标签'
	String get openTag => '原站看标签';

	/// zh-CN: '网页过盾'
	String get webCheck => '网页过盾';

	/// zh-CN: '下载队列'
	String get queue => '下载队列';

	/// zh-CN: '批量下载 (${count})'
	String bulk({required Object count}) => '批量下载 (${count})';

	/// zh-CN: '存为预设'
	String get savePreset => '存为预设';

	/// zh-CN: '切换布局，长按调密度'
	String get layoutDensity => '切换布局，长按调密度';

	/// zh-CN: '没有符合条件的作品'
	String get emptyResults => '没有符合条件的作品';

	/// zh-CN: '已屏蔽 ${count} 项'
	String hiddenItems({required Object count}) => '已屏蔽 ${count} 项';

	/// zh-CN: '已重试'
	String get retryLabel => '已重试';

	/// zh-CN: '${count} 附件'
	String attachments({required Object count}) => '${count} 附件';

	/// zh-CN: '切换预设'
	String get pickPreset => '切换预设';

	/// zh-CN: '预设列表'
	String get presetList => '预设列表';

	/// zh-CN: '编辑预设'
	String get editPreset => '编辑预设';

	/// zh-CN: '用当前搜索条件更新预设'
	String get saveCurrent => '用当前搜索条件更新预设';

	/// zh-CN: '${count} 篇'
	String rankCount({required Object count}) => '${count} 篇';

	/// zh-CN: '显示 ${count} 篇'
	String rankShown({required Object count}) => '显示 ${count} 篇';

	/// zh-CN: '预设与采集操作'
	String get rankMore => '预设与采集操作';

	/// zh-CN: '已加载作品统计'
	String get rankStats => '已加载作品统计';

	/// zh-CN: '收藏中位数'
	String get median => '收藏中位数';

	/// zh-CN: '总浏览量'
	String get viewsTotal => '总浏览量';

	/// zh-CN: '平均收藏率'
	String get avgRate => '平均收藏率';

	/// zh-CN: '更新于 ${day}'
	String rankUpdated({required Object day}) => '更新于 ${day}';

	/// zh-CN: '首次补采'
	String get rankStart => '首次补采';

	/// zh-CN: '继续采集'
	String get rankResume => '继续采集';

	/// zh-CN: '立即更新'
	String get rankRefresh => '立即更新';

	/// zh-CN: '暂停'
	String get rankPause => '暂停';

	/// zh-CN: '取消任务'
	String get rankStop => '取消任务';

	/// zh-CN: '自定义补采'
	String get rankBackfill => '自定义补采';

	/// zh-CN: '采集设置'
	String get rankConfig => '采集设置';

	/// zh-CN: '自定义采集范围'
	String get rankRange => '自定义采集范围';

	/// zh-CN: '开始补采'
	String get rankConfirm => '开始补采';

	/// zh-CN: '历史版本'
	String get rankRevisions => '历史版本';

	/// zh-CN: '暂无历史版本'
	String get rankNone => '暂无历史版本';

	/// zh-CN: '当前版本'
	String get rankCurrent => '当前版本';

	/// zh-CN: '归档于 ${day}'
	String rankArchived({required Object day}) => '归档于 ${day}';

	/// zh-CN: '创建于 ${day}'
	String rankCreated({required Object day}) => '创建于 ${day}';

	/// zh-CN: '复制排行榜 ${format}'
	String rankCopy({required Object format}) => '复制排行榜 ${format}';

	/// zh-CN: '已复制 ${count} 条排行数据'
	String rankCopied({required Object count}) => '已复制 ${count} 条排行数据';

	/// zh-CN: '清空本预设本地榜'
	String get rankClear => '清空本预设本地榜';

	/// zh-CN: '发现作品中'
	String get rankScanning => '发现作品中';

	/// zh-CN: '更新热度中'
	String get rankUpdating => '更新热度中';

	/// zh-CN: '等待采集'
	String get rankWaiting => '等待采集';

	/// zh-CN: '已暂停'
	String get rankPaused => '已暂停';

	/// zh-CN: '部分完成'
	String get rankPartial => '部分完成';

	/// zh-CN: '上次采集失败'
	String get rankFailed => '上次采集失败';

	/// zh-CN: '已扫描 ${pages} 页'
	String rankScanned({required Object pages}) => '已扫描 ${pages} 页';

	/// zh-CN: '新增 ${count}'
	String rankAdded({required Object count}) => '新增 ${count}';

	/// zh-CN: '更新 ${count}'
	String rankChanged({required Object count}) => '更新 ${count}';

	/// zh-CN: '其他预设采集中'
	String get rankOther => '其他预设采集中';

	/// zh-CN: '榜内搜索'
	String get rankKeyword => '榜内搜索';

	/// zh-CN: '投稿时间'
	String get rankDates => '投稿时间';

	/// zh-CN: '全部时间'
	String get rankAnytime => '全部时间';

	/// zh-CN: '近一周'
	String get rankWeek => '近一周';

	/// zh-CN: '近一月'
	String get rankMonth => '近一月';

	/// zh-CN: '近半年'
	String get rankHalfYear => '近半年';

	/// zh-CN: '近一年'
	String get rankYear => '近一年';

	/// zh-CN: '自定义日期'
	String get rankCustom => '自定义日期';

	/// zh-CN: '默认排序'
	String get rankDefault => '默认排序';

	/// zh-CN: '重置全部'
	String get rankReset => '重置全部';

	/// zh-CN: '此预设暂无作品'
	String get rankEmpty => '此预设暂无作品';

	/// zh-CN: '第 ${rank} 名 · 查看数据'
	String rankMetrics({required Object rank}) => '第 ${rank} 名 · 查看数据';

	/// zh-CN: '查看作品'
	String get rankOpen => '查看作品';

	/// zh-CN: '应用范围'
	String get rankDateApply => '应用范围';

	/// zh-CN: '多条件排序与公式'
	String get rankRule => '多条件排序与公式';

	/// zh-CN: '已同步'
	String get rankDone => '已同步';

	/// zh-CN: '未采集'
	String get rankIdle => '未采集';

	/// zh-CN: '关闭'
	String get rankClose => '关闭';

	/// zh-CN: '已加载 ${count} 篇'
	String rankAvailable({required Object count}) => '已加载 ${count} 篇';
}

/// The flat map containing all translations for locale <zh-CN>.
/// Only for edge cases! For simple maps, use the map function of this library.
///
/// The Dart AOT compiler has issues with very large switch statements,
/// so the map is split into smaller functions (512 entries each).
extension on Translations {
	dynamic _flatMapFunction(String path) {
		return switch (path) {
			'tagFavorites' => '收藏标签',
			'tagMutes' => '屏蔽标签',
			'tagInput' => '筛选或添加标签',
			'tagSync' => '跨站同步预览',
			'tagLocal' => '合并到本地',
			'tagNoMatch' => '待确认',
			'tagWiki' => '查询 Danbooru Wiki',
			'tagSaved' => '已保存',
			'tagFailed' => '操作未完成，请检查连接或账号后重试',
			'tagRemote' => '写入 Danbooru 保存搜索',
			'tagAccount' => '网站账号',
			'tagManual' => '此站需手动保存，可复制匹配结果',
			'tagLogin' => '请先配置 Danbooru 账号和 API Key',
			'tagMatch' => '目标标签',
			'tagSame' => '本地已有',
			'tagDone' => '已合并',
			'tagCopy' => '复制标签',
			'tagEmpty' => '没有匹配的标签',
			'tagSummary' => '按站点管理收藏标签和屏蔽规则',
			'tagSelect' => '选择要同步的标签',
			'tagSearch' => '搜索标签',
			'tagError' => '保存结果未确认，请先核对网站账号',
			'mirrorLocal' => '收藏镜像',
			'mirrorCloud' => '在线列表',
			'mirrorPrivate' => '私密收藏',
			'mirrorPublic' => '公开',
			'mirrorSecret' => '私密',
			'mirrorFull' => ({required Object count}) => '全量校准中 · 已核对 ${count} 件',
			'mirrorChecking' => ({required Object count}) => '检查新增 · 已核对 ${count} 件',
			'mirrorReady' => ({required Object count}) => '已校准 · 本地 ${count} 件',
			'mirrorLast' => ({required Object time}) => '上次同步 ${time}',
			'mirrorIdle' => ({required Object count}) => '尚未校准 · 本地 ${count} 件',
			'mirrorOnlineCount' => ({required Object count}) => '在线 · 已加载 ${count} 件',
			'mirrorFailed' => ({required Object count}) => '同步失败 · 保留 ${count} 件 · 点刷新重试',
			'mirrorPending' => ({required Object count}) => '空列表待确认 · 保留 ${count} 件',
			'mirrorPartial' => ({required Object count}) => '未校准完 · 本地 ${count} 件',
			'mirrorBusy' => '正在读取收藏…',
			'mirrorReadError' => '读取失败，请刷新重试',
			'mirrorLogin' => '登录 Pixiv 后查看收藏',
			'mirrorNoResults' => '没有匹配的收藏',
			'mirrorEmpty' => '暂无收藏',
			'mirrorMore' => '加载更多',
			'mirrorNewest' => '最近收藏',
			'mirrorOldest' => '最早收藏',
			'mirrorHint' => '搜索标题、画师、标签或作品 / 画师 ID',
			'mirrorFullRefresh' => '全量校准收藏镜像',
			'mirrorSiteCount' => ({required Object site, required Object count, required Object total}) => '${site} 收藏 · ${count} / ${total} 件',
			'mirrorSwitch' => ({required Object mode}) => '切换到${mode}',
			'mirrorMatched' => ({required Object count}) => '匹配 ${count} 件',
			'navLayeredIcons' => '图标叠色',
			'navSingleShape' => '单形',
			'navDoubleShape' => '双形叠加',
			'navLayerBack' => '后层',
			'navLayerFront' => '前层',
			'navLayerShuffle' => '随机换形',
			'navRandomOnSelect' => '每次选中时随机',
			'navLayerEdit' => '背景形状',
			'similarTitle' => '收藏查重',
			'similarReview' => '待核对',
			'similarLibrary' => '本地聚合',
			'similarDone' => '已处理',
			'similarGroup' => '归为同组',
			'similarLeft' => '仅留左图',
			'similarRight' => '仅留右图',
			'similarBoth' => '都保留',
			'similarUnrelated' => '标为无关',
			'similarUndo' => '重新核对',
			'similarFound' => '发现相似收藏',
			'similarSync' => '同步与索引收藏',
			'similarEmpty' => '已全部核对',
			'similarStart' => '还没有索引图片',
			'similarNoHistory' => '还没有处理记录',
			'similarNoLibrary' => '暂无可显示的图片',
			'similarPrevious' => '上一对',
			'similarNext' => '下一对',
			'similarSameHash' => '图片指纹相同',
			'similarCloseHash' => '图片指纹相近',
			'similarZoom' => ({required Object label}) => '放大查看 ${label}',
			'similarSavingError' => '未能保存处理结果，请刷新后核对',
			'similarFailure' => '部分图片未能索引，请稍后重试',
			'similarRetry' => '重试',
			'similarScan' => ({required Object count}) => '正在索引 ${count} 件',
			'similarCount' => ({required Object count, required Object pending}) => '已索引 ${count} 张 · 待核对 ${pending} 对',
			'similarPage' => ({required Object number}) => '第 ${number} 页',
			'similarLocal' => '仅影响本地聚合，云端收藏不变',
			'similarMembers' => ({required Object count}) => '同组图片 · ${count} 张',
			'similarError' => '未能加载相似收藏',
			'similarComplete' => ({required Object count}) => '已处理 ${count} 件',
			'home' => '首页',
			'tags' => '作品标签',
			'layout' => '切换布局',
			'files' => '附件',
			'downloadAll' => '下载全部原件',
			'imagesOnly' => '仅下载图片',
			'previewOnly' => '仅预览',
			'published' => '发布于',
			'dimensions' => '尺寸',
			'latest' => '最新',
			'day' => '日榜',
			'week' => '周榜',
			'month' => '月榜',
			'error' => '加载失败',
			'empty' => '暂无作品',
			'more' => '加载更多',
			'refresh' => '刷新',
			'retry' => '重试',
			'collect' => '采集当前结果',
			'collected' => ({required Object count, required Object total}) => '已处理 ${count} 条，池内共 ${total} 条',
			'missingOriginal' => '未找到原文件',
			'oldest' => '最早',
			'updated' => '最近更新',
			'tagLimit' => '查询超出 Danbooru 的标签上限，请减少标签或改用最新排序。',
			'artist' => '画师',
			'copyright' => '作品',
			'character' => '角色',
			'general' => '一般',
			'meta' => '元数据',
			'uploader' => '上传者',
			'followUploader' => '本地关注上传者',
			'followingUploader' => '已在本地关注',
			'unfollowUploader' => '取消关注上传者',
			'followedUploaders' => '已关注的上传者',
			'noUploaders' => '还没有关注本站上传者',
			'uploaderError' => '无法保存关注状态，请重试',
			'origin' => '出处',
			'score' => '评分',
			'size' => '文件大小',
			'rating' => '分级',
			'other' => '其他',
			'login' => '在官网登录',
			'account' => '站点账号',
			'keySaved' => 'API 配置已保存到系统钥匙串',
			'keyError' => '无法验证 API 配置，请检查站点地址和账号信息。',
			'sensitive' => '敏感',
			'questionable' => '存疑',
			'explicit' => '限制级',
			'allRatings' => '全分级',
			'sort' => '排序',
			'highest' => '最高分',
			'favorites' => '最多收藏',
			'random' => '随机',
			'collectFailed' => '采集失败，请重试',
			'sources' => '图源',
			'acrossSources' => '跨源统一',
			'searchElsewhere' => '换站重搜',
			'sourceTools' => '图源与搜索工具',
			'media' => '媒体类型',
			'results' => ({required Object count}) => '${count} 个结果',
			'siteOrder' => '站点排序',
			'localOrder' => '已加载的结果',
			'localSort' => ({required Object order}) => '本地 · ${order}',
			'restoreOrder' => '恢复站点顺序',
			'advancedOrder' => '多条件排序',
			'orderBy' => '排序方式',
			'byBookmarks' => '收藏',
			'byPublished' => '发布时间',
			'byViews' => '浏览',
			'byRate' => '收藏率',
			'byPages' => '页数',
			'byTitle' => '标题',
			'byFormula' => '公式',
			'popular' => '热门',
			'relevance' => '相关度',
			'popularDays' => ({required Object days}) => '${days} 天榜',
			'popularMonths' => ({required Object months}) => '${months} 月榜',
			'yearly' => '年榜',
			'history' => '历史排行',
			'clearDate' => '清除日期',
			'filter' => '筛选',
			'filterResults' => '结果内筛选',
			'worksMode' => '作品',
			'pixivFilter' => 'Pixiv 搜索条件',
			'pixivFilterHint' => '按新条件重新搜索',
			'searchBoard' => '返回搜索看板',
			'openBrowser' => '在浏览器中打开',
			'filterSubtitle' => '仅筛选已加载的作品',
			'moreActions' => '更多操作',
			'openSite' => '打开原站',
			'openTag' => '原站看标签',
			'webCheck' => '网页过盾',
			'queue' => '下载队列',
			'bulk' => ({required Object count}) => '批量下载 (${count})',
			'savePreset' => '存为预设',
			'layoutDensity' => '切换布局，长按调密度',
			'emptyResults' => '没有符合条件的作品',
			'hiddenItems' => ({required Object count}) => '已屏蔽 ${count} 项',
			'retryLabel' => '已重试',
			'attachments' => ({required Object count}) => '${count} 附件',
			'pickPreset' => '切换预设',
			'presetList' => '预设列表',
			'editPreset' => '编辑预设',
			'saveCurrent' => '用当前搜索条件更新预设',
			'rankCount' => ({required Object count}) => '${count} 篇',
			'rankShown' => ({required Object count}) => '显示 ${count} 篇',
			'rankMore' => '预设与采集操作',
			'rankStats' => '已加载作品统计',
			'median' => '收藏中位数',
			'viewsTotal' => '总浏览量',
			'avgRate' => '平均收藏率',
			'rankUpdated' => ({required Object day}) => '更新于 ${day}',
			'rankStart' => '首次补采',
			'rankResume' => '继续采集',
			'rankRefresh' => '立即更新',
			'rankPause' => '暂停',
			'rankStop' => '取消任务',
			'rankBackfill' => '自定义补采',
			'rankConfig' => '采集设置',
			'rankRange' => '自定义采集范围',
			'rankConfirm' => '开始补采',
			'rankRevisions' => '历史版本',
			'rankNone' => '暂无历史版本',
			'rankCurrent' => '当前版本',
			'rankArchived' => ({required Object day}) => '归档于 ${day}',
			'rankCreated' => ({required Object day}) => '创建于 ${day}',
			'rankCopy' => ({required Object format}) => '复制排行榜 ${format}',
			'rankCopied' => ({required Object count}) => '已复制 ${count} 条排行数据',
			'rankClear' => '清空本预设本地榜',
			'rankScanning' => '发现作品中',
			'rankUpdating' => '更新热度中',
			'rankWaiting' => '等待采集',
			'rankPaused' => '已暂停',
			'rankPartial' => '部分完成',
			'rankFailed' => '上次采集失败',
			'rankScanned' => ({required Object pages}) => '已扫描 ${pages} 页',
			'rankAdded' => ({required Object count}) => '新增 ${count}',
			'rankChanged' => ({required Object count}) => '更新 ${count}',
			'rankOther' => '其他预设采集中',
			'rankKeyword' => '榜内搜索',
			'rankDates' => '投稿时间',
			'rankAnytime' => '全部时间',
			'rankWeek' => '近一周',
			'rankMonth' => '近一月',
			'rankHalfYear' => '近半年',
			'rankYear' => '近一年',
			'rankCustom' => '自定义日期',
			'rankDefault' => '默认排序',
			'rankReset' => '重置全部',
			'rankEmpty' => '此预设暂无作品',
			'rankMetrics' => ({required Object rank}) => '第 ${rank} 名 · 查看数据',
			'rankOpen' => '查看作品',
			'rankDateApply' => '应用范围',
			'rankRule' => '多条件排序与公式',
			'rankDone' => '已同步',
			'rankIdle' => '未采集',
			'rankClose' => '关闭',
			'rankAvailable' => ({required Object count}) => '已加载 ${count} 篇',
			_ => null,
		};
	}
}
