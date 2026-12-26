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
	/// Returns the current translations of the given [context].
	///
	/// Usage:
	/// final t = Translations.of(context);
	static Translations of(BuildContext context) => InheritedLocaleData.of<AppLocale, Translations>(context).translations;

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
	late final Translations$ptilo$zh_CN ptilo = Translations$ptilo$zh_CN.internal(_root);
	late final Translations$novelDownloadStudio$zh_CN novelDownloadStudio = Translations$novelDownloadStudio$zh_CN.internal(_root);
	late final Translations$searchDatePreview$zh_CN searchDatePreview = Translations$searchDatePreview$zh_CN.internal(_root);
}

// Path: ptilo
class Translations$ptilo$zh_CN {
	Translations$ptilo$zh_CN.internal(this._root);

	final Translations _root; // ignore: unused_field

	// Translations

	/// zh-CN: '已创建并检查 $path'
	String download_folder_ready({required Object path}) => '已创建并检查 ${path}';

	/// zh-CN: '已准备好 $path。迁移旧文件还需要在系统设置中允许访问所有文件。'
	String download_migration_needs_access({required Object path}) => '已准备好 ${path}。迁移旧文件还需要在系统设置中允许访问所有文件。';

	/// zh-CN: '无法创建下载目录，请检查存储权限和可用空间。'
	String get download_folder_unavailable => '无法创建下载目录，请检查存储权限和可用空间。';

	/// zh-CN: '没有找到可迁移的旧下载文件。'
	String get download_migration_no_files => '没有找到可迁移的旧下载文件。';

	/// zh-CN: '并发任务'
	String get stage_queue => '并发任务';

	/// zh-CN: '输出示例'
	String get stage_output => '输出示例';

	/// zh-CN: '默认目录'
	String get stage_folder => '默认目录';

	/// zh-CN: '覆盖'
	String get stage_overwrite => '覆盖';

	/// zh-CN: '跳过'
	String get stage_skip => '跳过';

	/// zh-CN: '另存'
	String get stage_rename => '另存';

	/// zh-CN: '路径模板'
	String get stage_path => '路径模板';

	/// zh-CN: '本机'
	String get stage_device => '本机';

	/// zh-CN: '已授予'
	String get stage_granted => '已授予';

	/// zh-CN: '无需申请'
	String get stage_unavailable => '无需申请';

	/// zh-CN: '尚未读取'
	String get stage_pending => '尚未读取';

	/// zh-CN: '未授予'
	String get stage_denied => '未授予';

	/// zh-CN: '文件'
	String get stage_files => '文件';

	/// zh-CN: '媒体'
	String get stage_media => '媒体';

	/// zh-CN: '通知'
	String get stage_notify => '通知';

	/// zh-CN: '后台'
	String get stage_battery => '后台';

	/// zh-CN: '安装'
	String get stage_install => '安装';

	/// zh-CN: '网络路径'
	String get stage_route => '网络路径';

	/// zh-CN: '测试直连'
	String get stage_diagnostics => '测试直连';

	/// zh-CN: '手动'
	String get stage_manual => '手动';

	/// zh-CN: '同步内容'
	String get stage_domains => '同步内容';

	/// zh-CN: '页码'
	String get stage_pages => '页码';

	/// zh-CN: '目标刷新率'
	String get stage_rate => '目标刷新率';

	/// zh-CN: '同步方向'
	String get stage_peers => '同步方向';

	/// zh-CN: '站点设置'
	String get stage_source_settings => '站点设置';

	/// zh-CN: '登录账号'
	String get stage_login => '登录账号';

	/// zh-CN: '导入过盾 Cookie'
	String get stage_import_cookie => '导入过盾 Cookie';

	/// zh-CN: '引线'
	String get settings_callout => '引线';

	/// zh-CN: '画布'
	String get settings_canvas => '画布';

	/// zh-CN: '列表'
	String get settings_list => '列表';

	/// zh-CN: '图层拆解'
	String get settings_layers => '图层拆解';

	/// zh-CN: '换形'
	String get settings_shuffle => '换形';

	/// zh-CN: '定制布局'
	String get settings_edit_layout => '定制布局';

	/// zh-CN: '实时预览'
	String get settings_preview => '实时预览';

	/// zh-CN: '存储与文件访问'
	String get settings_storage => '存储与文件访问';

	/// zh-CN: '系统与后台运行'
	String get settings_background => '系统与后台运行';

	/// zh-CN: '图源'
	String get settings_sites => '图源';

	/// zh-CN: 'Night 电子书阅读器'
	String get settings_night => 'Night 电子书阅读器';

	/// zh-CN: '刷新率'
	String get settings_profile => '刷新率';

	/// zh-CN: '视频播放器'
	String get video_player_backend => '视频播放器';

	/// zh-CN: 'WebView 直接在内嵌网页中播放网络视频，不启动 mpv。'
	String get video_player_backend_description => 'WebView 直接在内嵌网页中播放网络视频，不启动 mpv。';

	/// zh-CN: 'Fushi'
	String get video_player_fushi => 'Fushi';

	/// zh-CN: 'WebView（应急）'
	String get video_player_webview => 'WebView（应急）';

	/// zh-CN: '上一部作品'
	String get reader_handoff_previous => '上一部作品';

	/// zh-CN: '下一部作品'
	String get reader_handoff_next => '下一部作品';

	/// zh-CN: '未能加载作品，请重试。'
	String get reader_handoff_failed => '未能加载作品，请重试。';

	/// zh-CN: '将搜索结果移交给 Rossi'
	String get reader_handoff_search => '将搜索结果移交给 Rossi';

	/// zh-CN: '将画师作品移交给 Rossi'
	String get reader_handoff_artist => '将画师作品移交给 Rossi';

	/// zh-CN: '将本批回顾移交给 Rossi'
	String get reader_handoff_review => '将本批回顾移交给 Rossi';

	/// zh-CN: '将相关作品移交给 Rossi'
	String get reader_handoff_related => '将相关作品移交给 Rossi';

	/// zh-CN: '知道了'
	String get web_media_acknowledge => '知道了';

	/// zh-CN: '动图'
	String get web_media_animated_image => '动图';

	/// zh-CN: '网页媒体'
	String get web_media_browser_title => '网页媒体';

	/// zh-CN: '网页浏览器尚未接入'
	String get web_media_browser_unavailable => '网页浏览器尚未接入';

	/// zh-CN: 'Otoban 浏览器适配器暂不可用，请稍后重试。'
	String get web_media_browser_unavailable_detail => 'Otoban 浏览器适配器暂不可用，请稍后重试。';

	/// zh-CN: '请输入有效的 HTTP 或 HTTPS 网页地址。'
	String get web_media_invalid_page_url => '请输入有效的 HTTP 或 HTTPS 网页地址。';

	/// zh-CN: '已跳过无法移交的媒体：${ph1}'
	String web_media_rejected_item({required Object ph1}) => '已跳过无法移交的媒体：${ph1}';

	/// zh-CN: '无法移交的媒体'
	String get web_media_rejections_title => '无法移交的媒体';

	/// zh-CN: '第 ${ph1} 项 · ${ph2}'
	String web_media_rejected_indexed({required Object ph1, required Object ph2}) => '第 ${ph1} 项 · ${ph2}';

	/// zh-CN: '图片'
	String get web_media_image => '图片';

	/// zh-CN: '视频'
	String get web_media_video => '视频';

	/// zh-CN: 'blob 地址只能在来源网页中使用，无法交给 Reader。'
	String get web_media_reason_blob => 'blob 地址只能在来源网页中使用，无法交给 Reader。';

	/// zh-CN: '该媒体受 DRM 保护，无法交给 Reader。'
	String get web_media_reason_drm => '该媒体受 DRM 保护，无法交给 Reader。';

	/// zh-CN: '该媒体仅由 MSE 提供，没有可直接交付的媒体地址。'
	String get web_media_reason_mse => '该媒体仅由 MSE 提供，没有可直接交付的媒体地址。';

	/// zh-CN: 'MediaStream 只能在来源网页中使用，无法交给 Reader。'
	String get web_media_reason_media_stream => 'MediaStream 只能在来源网页中使用，无法交给 Reader。';

	/// zh-CN: 'Data URL 不能作为 Reader 媒体来源。'
	String get web_media_reason_data_url => 'Data URL 不能作为 Reader 媒体来源。';

	/// zh-CN: '该媒体地址协议不受 Reader 支持。'
	String get web_media_reason_unsupported_scheme => '该媒体地址协议不受 Reader 支持。';

	/// zh-CN: '网页没有提供可交付的媒体地址。'
	String get web_media_reason_empty => '网页没有提供可交付的媒体地址。';

	/// zh-CN: '该媒体无法交付给 Reader。'
	String get web_media_reason_unavailable => '该媒体无法交付给 Reader。';

	/// zh-CN: '性能模式'
	String get performance_title => '性能模式';

	/// zh-CN: '屏幕为 60 Hz 或更低，或 Android 开启系统省电时，会自动启用省电档。省电档减少信息流缩略图的解码内存。'
	String get performance_description => '屏幕为 60 Hz 或更低，或 Android 开启系统省电时，会自动启用省电档。省电档减少信息流缩略图的解码内存。';

	/// zh-CN: '120 Hz 流畅'
	String get performance_smooth => '120 Hz 流畅';

	/// zh-CN: '60 Hz 省电'
	String get performance_efficient => '60 Hz 省电';

	/// zh-CN: '当前自动使用 60 Hz 省电档，保留 120 Hz 流畅偏好。'
	String get performance_auto_saver => '当前自动使用 60 Hz 省电档，保留 120 Hz 流畅偏好。';

	/// zh-CN: '未能保存性能模式，请重试。'
	String get performance_save_failed => '未能保存性能模式，请重试。';

	/// zh-CN: '松手进入全屏阅读器'
	String get detail_reader_release => '松手进入全屏阅读器';

	/// zh-CN: '继续左滑进入阅读器'
	String get detail_reader_swipe => '继续左滑进入阅读器';

	/// zh-CN: '下一条评论'
	String get detail_comment_next => '下一条评论';

	/// zh-CN: '同步推荐历史（WebDAV）'
	String get recommend_history_sync => '同步推荐历史（WebDAV）';

	/// zh-CN: '推荐历史'
	String get recommend_history => '推荐历史';

	/// zh-CN: '画师推荐'
	String get recommend_history_artist_type => '画师推荐';

	/// zh-CN: '小说推荐'
	String get recommend_history_novel_type => '小说推荐';

	/// zh-CN: '漫画推荐'
	String get recommend_history_manga_type => '漫画推荐';

	/// zh-CN: '插画推荐'
	String get recommend_history_illust_type => '插画推荐';

	/// zh-CN: '部分加载 · ${count} 页'
	String recommend_history_pages({required Object count}) => '部分加载 · ${count} 页';

	/// zh-CN: '${count} 位'
	String recommend_history_artist_count({required Object count}) => '${count} 位';

	/// zh-CN: '${count} 篇'
	String recommend_history_novel_count({required Object count}) => '${count} 篇';

	/// zh-CN: '${count} 批'
	String recommend_history_batches({required Object count}) => '${count} 批';

	/// zh-CN: '批次 #${id}'
	String recommend_history_short_id({required Object id}) => '批次 #${id}';

	/// zh-CN: '另有 +${count} 篇'
	String recommend_history_other_novels({required Object count}) => '另有 +${count} 篇';

	/// zh-CN: '读取更多已保存画师'
	String get recommend_history_load_artists => '读取更多已保存画师';

	/// zh-CN: '读取更多已保存小说'
	String get recommend_history_load_novels => '读取更多已保存小说';

	/// zh-CN: '加载更多批次'
	String get recommend_history_more_batches => '加载更多批次';

	/// zh-CN: '重新读取'
	String get recommend_history_reload => '重新读取';

	/// zh-CN: '批次详情'
	String get recommend_history_batch_detail => '批次详情';

	/// zh-CN: '复制批次 ID'
	String get recommend_history_copy_id => '复制批次 ID';

	/// zh-CN: '复制毫秒时间戳'
	String get recommend_history_copy_time => '复制毫秒时间戳';

	/// zh-CN: '筛选条件：${query}'
	String recommend_history_filter({required Object query}) => '筛选条件：${query}';

	/// zh-CN: '查看全部'
	String get recommend_history_view_all => '查看全部';

	/// zh-CN: '还没有推荐历史'
	String get recommend_history_no_batches => '还没有推荐历史';

	/// zh-CN: '成功加载的推荐会按账号、按批次独立保存在本机。'
	String get recommend_history_local_hint => '成功加载的推荐会按账号、按批次独立保存在本机。';

	/// zh-CN: '仅同步了 ID，需联网读取内容'
	String get recommend_history_cloud_item => '仅同步了 ID，需联网读取内容';

	/// zh-CN: '在当前账号的全部本地历史中查找。唯一匹配会直接打开；多个匹配会列出供选择。'
	String get recommend_history_locate_scope => '在当前账号的全部本地历史中查找。唯一匹配会直接打开；多个匹配会列出供选择。';

	/// zh-CN: 'ID 可输入至少 4 位，纯数字 ID 可加 #。支持秒／毫秒时间戳或 UTC 日期时间，例如 2026-11-20 12:30。'
	String get recommend_history_locate_examples => 'ID 可输入至少 4 位，纯数字 ID 可加 #。支持秒／毫秒时间戳或 UTC 日期时间，例如 2026-11-20 12:30。';

	/// zh-CN: '查找并跳转'
	String get recommend_history_locate_submit => '查找并跳转';

	/// zh-CN: '每个账号分别保留最近的批次；达到数量或时间限制时自动清理。'
	String get recommend_history_retention_hint => '每个账号分别保留最近的批次；达到数量或时间限制时自动清理。';

	/// zh-CN: '最多保留 ${count} 批'
	String recommend_history_retention_count({required Object count}) => '最多保留 ${count} 批';

	/// zh-CN: '保留 ${days} 天'
	String recommend_history_retention_age({required Object days}) => '保留 ${days} 天';

	/// zh-CN: '不限'
	String get recommend_history_unlimited => '不限';

	/// zh-CN: '${days} 天'
	String recommend_history_days({required Object days}) => '${days} 天';

	/// zh-CN: '保存并清理'
	String get recommend_history_save_prune => '保存并清理';

	/// zh-CN: 'Shaft 首屏快照'
	String get recommend_history_shaft_snapshot => 'Shaft 首屏快照';

	/// zh-CN: '已导入 Shaft 首屏快照（不是完整推荐历史）'
	String get recommend_history_shaft_imported => '已导入 Shaft 首屏快照（不是完整推荐历史）';

	/// zh-CN: '仅删除当前账号的此批次，不影响原作品与收藏。'
	String get recommend_history_delete_scope => '仅删除当前账号的此批次，不影响原作品与收藏。';

	/// zh-CN: '仅删除当前账号的推荐历史，不影响收藏、稍后再看和浏览历史。'
	String get recommend_history_clear_scope => '仅删除当前账号的推荐历史，不影响收藏、稍后再看和浏览历史。';

	/// zh-CN: '仅删除当前账号的插画、漫画与画师推荐历史，不影响小说。'
	String get recommend_history_clear_picture_scope => '仅删除当前账号的插画、漫画与画师推荐历史，不影响小说。';

	/// zh-CN: '仅删除当前账号的小说推荐历史，不影响其他类型或收藏。'
	String get recommend_history_clear_novel_scope => '仅删除当前账号的小说推荐历史，不影响其他类型或收藏。';

	/// zh-CN: '仅删除当前账号的画师推荐历史，不影响作品推荐历史或收藏。'
	String get recommend_history_clear_artist_scope => '仅删除当前账号的画师推荐历史，不影响作品推荐历史或收藏。';

	/// zh-CN: '批次作品布局'
	String get recommend_history_layout => '批次作品布局';

	/// zh-CN: '瀑布流'
	String get recommend_history_layout_masonry => '瀑布流';

	/// zh-CN: '等高网格'
	String get recommend_history_layout_grid => '等高网格';

	/// zh-CN: '单列信息流'
	String get recommend_history_layout_stream => '单列信息流';

	/// zh-CN: '定位批次'
	String get recommend_history_locate => '定位批次';

	/// zh-CN: '批次 ID 或时间'
	String get recommend_history_locate_hint => '批次 ID 或时间';

	/// zh-CN: '保留策略'
	String get recommend_history_retention => '保留策略';

	/// zh-CN: '最多保留批次（1–5000）'
	String get recommend_history_max_batches => '最多保留批次（1–5000）';

	/// zh-CN: '最多保留天数（0 表示不限）'
	String get recommend_history_max_age => '最多保留天数（0 表示不限）';

	/// zh-CN: '导入 Shaft 快照'
	String get recommend_history_shaft => '导入 Shaft 快照';

	/// zh-CN: '清空推荐历史'
	String get recommend_history_clear => '清空推荐历史';

	/// zh-CN: '删除批次'
	String get recommend_history_delete => '删除批次';

	/// zh-CN: '插画 · 漫画 · 画师'
	String get recommend_history_illust => '插画 · 漫画 · 画师';

	/// zh-CN: '画师'
	String get recommend_history_artist => '画师';

	/// zh-CN: '小说'
	String get recommend_history_novel => '小说';

	/// zh-CN: '${count} 件'
	String recommend_history_count({required Object count}) => '${count} 件';

	/// zh-CN: '已完整加载'
	String get recommend_history_complete => '已完整加载';

	/// zh-CN: '部分保存'
	String get recommend_history_partial => '部分保存';

	/// zh-CN: '没有匹配的推荐批次'
	String get recommend_history_empty => '没有匹配的推荐批次';

	/// zh-CN: '读取更多已保存作品'
	String get recommend_history_load_saved => '读取更多已保存作品';

	/// zh-CN: '尝试联网继续此批次'
	String get recommend_history_continue => '尝试联网继续此批次';

	/// zh-CN: '登录后查看推荐历史'
	String get recommend_history_sign_in => '登录后查看推荐历史';

	/// zh-CN: '推荐历史操作失败：${error}'
	String recommend_history_failed({required Object error}) => '推荐历史操作失败：${error}';

	/// zh-CN: '复制批次 ID 与时间戳'
	String get recommend_history_copy => '复制批次 ID 与时间戳';

	/// zh-CN: '此快照已导入'
	String get recommend_history_shaft_duplicate => '此快照已导入';

	/// zh-CN: '未导入：快照过期、格式不支持或不属于当前账号'
	String get recommend_history_shaft_ignored => '未导入：快照过期、格式不支持或不属于当前账号';

	/// zh-CN: '源自《${title}》推荐'
	String recommend_related_source({required Object title}) => '源自《${title}》推荐';

	/// zh-CN: '已插入 ${count} 条相关推荐'
	String recommend_related_inserted({required Object count}) => '已插入 ${count} 条相关推荐';

	/// zh-CN: '推荐画师'
	String get recommend_artists => '推荐画师';

	/// zh-CN: '进入动态时不自动刷新推荐画师'
	String get recommend_artists_no_refresh => '进入动态时不自动刷新推荐画师';

	/// zh-CN: '先恢复上次的画师；只在没有记录或手动刷新时联网'
	String get recommend_artists_no_refresh_hint => '先恢复上次的画师；只在没有记录或手动刷新时联网';

	/// zh-CN: '关注'
	String get recommend_artists_follow => '关注';

	/// zh-CN: '折叠已关注画师'
	String get recommend_artists_collapse_followed => '折叠已关注画师';

	/// zh-CN: '展开已关注画师'
	String get recommend_artists_expand_followed => '展开已关注画师';

	/// zh-CN: '推荐画师都已关注，可在下方展开查看'
	String get recommend_artists_all_followed => '推荐画师都已关注，可在下方展开查看';

	/// zh-CN: '自动加载更多推荐'
	String get recommend_auto_more => '自动加载更多推荐';

	/// zh-CN: '滚动接近列表底部时继续加载'
	String get recommend_auto_more_hint => '滚动接近列表底部时继续加载';

	/// zh-CN: '推荐小说'
	String get recommend_novels => '推荐小说';

	/// zh-CN: '作品详情'
	String get detail_title => '作品详情';

	/// zh-CN: '无题'
	String get detail_untitled => '无题';

	/// zh-CN: '第 ${n} 页'
	String detail_page_n({required Object n}) => '第 ${n} 页';

	/// zh-CN: '作者·推荐'
	String get detail_artist_related => '作者·推荐';

	/// zh-CN: '相关作品推荐'
	String get detail_related => '相关作品推荐';

	/// zh-CN: '阅读'
	String get detail_read => '阅读';

	/// zh-CN: '拖出'
	String get drag_out => '拖出';

	/// zh-CN: '按住「拖出」拖到 Finder 或编辑器，松手取消'
	String get drag_out_hint => '按住「拖出」拖到 Finder 或编辑器，松手取消';

	/// zh-CN: '+ 关注'
	String get detail_follow => '+ 关注';

	/// zh-CN: '展开主图'
	String get detail_restore_image => '展开主图';

	/// zh-CN: '展开详情面板'
	String get detail_restore_panels => '展开详情面板';

	/// zh-CN: '展开或收起详情'
	String get detail_toggle_panels => '展开或收起详情';

	/// zh-CN: '作品评论'
	String get detail_comments => '作品评论';

	/// zh-CN: '暂无评论 · 点击发表第一条评论'
	String get detail_comments_empty => '暂无评论 · 点击发表第一条评论';

	/// zh-CN: '收藏 ${count}'
	String detail_bookmark_count({required Object count}) => '收藏 ${count}';

	/// zh-CN: '浏览 ${count}'
	String detail_view_count({required Object count}) => '浏览 ${count}';

	/// zh-CN: '弹幕数据源与过滤抽屉'
	String get detail_danmaku => '弹幕数据源与过滤抽屉';

	/// zh-CN: 'AI 增强分屏对比'
	String get detail_ai_compare => 'AI 增强分屏对比';

	/// zh-CN: '以图搜图 (SauceNAO / IQDB)'
	String get detail_reverse_search => '以图搜图 (SauceNAO / IQDB)';

	/// zh-CN: '关闭作品详情'
	String get detail_close => '关闭作品详情';

	/// zh-CN: '已保存当前外观'
	String get current_appearance_saved => '已保存当前外观';

	/// zh-CN: '无法保存外观，请重试。'
	String get current_appearance_save_failed => '无法保存外观，请重试。';

	/// zh-CN: '保存当前外观'
	String get save_current_appearance => '保存当前外观';

	/// zh-CN: '检测到 HTTP 明文地址，存在凭据泄露风险，强烈建议改用 HTTPS。'
	String get a_plaintext_http_address_was_detected_credentials_could_leak_https_is_strongly_recommended => '检测到 HTTP 明文地址，存在凭据泄露风险，强烈建议改用 HTTPS。';

	/// zh-CN: '关于 Ptilo'
	String get about_ptilo => '关于 Ptilo';

	/// zh-CN: '已保存账号（直连 Kotlin AccountRepository）'
	String get account_saved_direct_kotlin_accountrepository => '已保存账号（直连 Kotlin AccountRepository）';

	/// zh-CN: '已开 ${ph1} 项'
	String activefiltercount_filters_on({required Object ph1}) => '已开 ${ph1} 项';

	/// zh-CN: '自适应'
	String get adaptive => '自适应';

	/// zh-CN: '自适应长条'
	String get adaptive_long_strip => '自适应长条';

	/// zh-CN: '添加'
	String get add => '添加';

	/// zh-CN: '添加屏蔽'
	String get add_mute => '添加屏蔽';

	/// zh-CN: '添加新账号（Refresh Token / PKCE OAuth）'
	String get add_new_account_refresh_token_pkce_oauth => '添加新账号（Refresh Token / PKCE OAuth）';

	/// zh-CN: '加入收藏'
	String get add_to_bookmarks => '加入收藏';

	/// zh-CN: '加入本地留存 Keep'
	String get add_to_local_keep => '加入本地留存 Keep';

	/// zh-CN: '加入稍后再看'
	String get add_to_watch_later => '加入稍后再看';

	/// zh-CN: '已加稍后再看'
	String get added_to_watch_later => '已加稍后再看';

	/// zh-CN: '添加或删除屏蔽标签将实时同步至 Kotlin 后端与所有信息流'
	String get adding_or_removing_muted_tags_syncs_to_the_kotlin_backend_and_all_feeds_in_real_time => '添加或删除屏蔽标签将实时同步至 Kotlin 后端与所有信息流';

	/// zh-CN: 'AI 作品过滤'
	String get ai_artwork_filter => 'AI 作品过滤';

	/// zh-CN: '仅看 AI'
	String get ai_only => '仅看 AI';

	/// zh-CN: '对齐原版 PtiloCardsSettingsPane（叠层 / 下方栏 / 纯图）'
	String get aligned_with_original_ptilocardssettingspane_overlay_bottom_bar_pure_image => '对齐原版 PtiloCardsSettingsPane（叠层 / 下方栏 / 纯图）';

	/// zh-CN: '对齐原版 PtiloBrowseSettingsPane 核心开关'
	String get aligned_with_the_original_ptilobrowsesettingspane_core_switches => '对齐原版 PtiloBrowseSettingsPane 核心开关';

	/// zh-CN: '全部'
	String get all => '全部';

	/// zh-CN: '仅全年龄'
	String get all_ages_only => '仅全年龄';

	/// zh-CN: '全部 ${ph1}'
	String all_allcount({required Object ph1}) => '全部 ${ph1}';

	/// zh-CN: '全部评论'
	String get all_comments => '全部评论';

	/// zh-CN: '全部评论（${ph1}）'
	String all_comments_total({required Object ph1}) => '全部评论（${ph1}）';

	/// zh-CN: '搜索面板允许以气泡工作区打开'
	String get allow_the_search_panel_to_open_as_a_bubble_workspace => '搜索面板允许以气泡工作区打开';

	/// zh-CN: 'AMOLED 纯黑'
	String get amoled_pure_black => 'AMOLED 纯黑';

	/// zh-CN: 'AMOLED 纯黑背景'
	String get amoled_pure_black_background => 'AMOLED 纯黑背景';

	/// zh-CN: 'Android Kotlin 桥接调用失败'
	String get android_kotlin_bridge_call_failed => 'Android Kotlin 桥接调用失败';

	/// zh-CN: 'Android Kotlin 桥接请求超时: ${ph1}'
	String android_kotlin_bridge_request_timed_out_method({required Object ph1}) => 'Android Kotlin 桥接请求超时: ${ph1}';

	/// zh-CN: 'Android Kotlin 桥接返回空响应'
	String get android_kotlin_bridge_returned_an_empty_response => 'Android Kotlin 桥接返回空响应';

	/// zh-CN: 'App API 自定义代理 (PxveAPI / appApiProxy)'
	String get app_api_custom_proxy_pxveapi_appapiproxy => 'App API 自定义代理 (PxveAPI / appApiProxy)';

	/// zh-CN: '外观与详情'
	String get appearance_details => '外观与详情';

	/// zh-CN: '外观与主题'
	String get appearance_theme => '外观与主题';

	/// zh-CN: '应用'
	String get apply => '应用';

	/// zh-CN: '应用筛选'
	String get apply_filters => '应用筛选';

	/// zh-CN: '应用模板'
	String get apply_template => '应用模板';

	/// zh-CN: '明日方舟'
	String get arknights => '明日方舟';

	/// zh-CN: '画'
	String get art => '画';

	/// zh-CN: '${ph1} 作品'
	String art_artistname_artworks({required Object ph1}) => '${ph1} 作品';

	/// zh-CN: '${ph1} · 下滑切换 / 深拉展开（${ph2}）'
	String art_artistname_swipe_down_to_switch_pull_deep_to_expand_phase_name({required Object ph1, required Object ph2}) => '${ph1} · 下滑切换 / 深拉展开（${ph2}）';

	/// zh-CN: '画师主页'
	String get artist_homepage => '画师主页';

	/// zh-CN: '画师主页与作品集'
	String get artist_homepage_portfolio => '画师主页与作品集';

	/// zh-CN: '画师工作区'
	String get artist_workspace => '画师工作区';

	/// zh-CN: '公开收藏'
	String get artist_workspace_bookmarks => '公开收藏';

	/// zh-CN: '资料'
	String get artist_workspace_info => '资料';

	/// zh-CN: '$label $count'
	String artist_workspace_count({required Object label, required Object count}) => '${label} ${count}';

	/// zh-CN: '切换作品布局'
	String get artist_workspace_layout => '切换作品布局';

	/// zh-CN: '瀑布流'
	String get artist_workspace_masonry => '瀑布流';

	/// zh-CN: '多选作品'
	String get artist_workspace_select => '多选作品';

	/// zh-CN: '退出多选'
	String get artist_workspace_finish_selection => '退出多选';

	/// zh-CN: '下载'
	String get artist_workspace_download => '下载';

	/// zh-CN: '在该画师作品中搜索'
	String get artist_workspace_search => '在该画师作品中搜索';

	/// zh-CN: '关注画师'
	String get artist_workspace_follow => '关注画师';

	/// zh-CN: '取消关注画师'
	String get artist_workspace_unfollow => '取消关注画师';

	/// zh-CN: '切换悬浮窗口'
	String get artist_workspace_float => '切换悬浮窗口';

	/// zh-CN: '这一栏暂无公开内容'
	String get artist_workspace_empty => '这一栏暂无公开内容';

	/// zh-CN: '部分画师内容加载失败'
	String get artist_workspace_error => '部分画师内容加载失败';

	/// zh-CN: '关注'
	String get artist_workspace_following => '关注';

	/// zh-CN: '作者简介'
	String get artist_workspace_bio => '作者简介';

	/// zh-CN: '展开全部简介'
	String get artist_workspace_bio_expand => '展开全部简介';

	/// zh-CN: '收起简介'
	String get artist_workspace_bio_collapse => '收起简介';

	/// zh-CN: '基础资料'
	String get artist_workspace_basics => '基础资料';

	/// zh-CN: '帖子'
	String get artist_workspace_posts => '帖子';

	/// zh-CN: '链接'
	String get artist_workspace_links => '链接';

	/// zh-CN: '公告'
	String get artist_workspace_announcements => '公告';

	/// zh-CN: '账号'
	String get artist_workspace_account => '账号';

	/// zh-CN: '地区'
	String get artist_workspace_region => '地区';

	/// zh-CN: '个人网站'
	String get artist_workspace_website => '个人网站';

	/// zh-CN: '屏蔽该作者的作品'
	String get artist_workspace_mute => '屏蔽该作者的作品';

	/// zh-CN: '在信息流与搜索结果中隐藏该作者的作品'
	String get artist_workspace_mute_description => '在信息流与搜索结果中隐藏该作者的作品';

	/// zh-CN: '跳转 Pixiv'
	String get artist_open_pixiv => '跳转 Pixiv';

	/// zh-CN: '跳转 Pixiv (UID: $uid)'
	String artist_open_pixiv_uid({required Object uid}) => '跳转 Pixiv (UID: ${uid})';

	/// zh-CN: '在 Pixiv 搜索该画师'
	String get artist_search_on_pixiv => '在 Pixiv 搜索该画师';

	/// zh-CN: '关联平台与身份 ID'
	String get artist_platform_identities => '关联平台与身份 ID';

	/// zh-CN: '暂未采集到其他平台账号，点击上方图标可前往 Pixiv 检索'
	String get artist_platform_identities_empty => '暂未采集到其他平台账号，点击上方图标可前往 Pixiv 检索';

	/// zh-CN: '已知别名'
	String get artist_aliases => '已知别名';

	/// zh-CN: '已停用/不活跃'
	String get artist_platform_inactive => '已停用/不活跃';

	/// zh-CN: '复制平台 ID'
	String get artist_copy_platform_id => '复制平台 ID';

	/// zh-CN: '已复制 $platform ID：$id'
	String artist_copied_platform_id({required Object platform, required Object id}) => '已复制 ${platform} ID：${id}';

	/// zh-CN: '作品 API 探测'
	String get artwork_api_probe => '作品 API 探测';

	/// zh-CN: '作品 API 探测 · #${ph1}'
	String artwork_api_probe_illustid({required Object ph1}) => '作品 API 探测 · #${ph1}';

	/// zh-CN: '作品评论弹幕数据源与垃圾过滤'
	String get artwork_comment_danmaku_sources_spam_filter => '作品评论弹幕数据源与垃圾过滤';

	/// zh-CN: '作品详情展开方式与 Expressive 动效'
	String get artwork_detail_expansion_expressive_motion => '作品详情展开方式与 Expressive 动效';

	/// zh-CN: '已成功获取作品详情响应'
	String get artwork_detail_response_fetched_successfully => '已成功获取作品详情响应';

	/// zh-CN: '作品 ID（选填，需登录）'
	String get artwork_id_optional_sign_in_required => '作品 ID（选填，需登录）';

	/// zh-CN: '已载入作品'
	String get artworks_loaded => '已载入作品';

	/// zh-CN: '每批作品数量'
	String get artworks_per_batch => '每批作品数量';

	/// zh-CN: '资产与行为分布'
	String get assets_behavior_distribution => '资产与行为分布';

	/// zh-CN: '授权码交换失败：${ph1}'
	String authorization_code_exchange_failed_err({required Object ph1}) => '授权码交换失败：${ph1}';

	/// zh-CN: '${ph1} · 共 ${ph2} 话'
	String authorname_chapters_length_chapters({required Object ph1, required Object ph2}) => '${ph1} · 共 ${ph2} 话';

	/// zh-CN: '完成当前批次后自动前进至下一批'
	String get auto_advance_to_the_next_batch_after_the_current_one_completes => '完成当前批次后自动前进至下一批';

	/// zh-CN: '自动轮播通知与快捷组件'
	String get auto_carousel_notifications_quick_components => '自动轮播通知与快捷组件';

	/// zh-CN: '自动跟随工作空间'
	String get auto_follow_workspace => '自动跟随工作空间';

	/// zh-CN: '完成后自动下一批'
	String get auto_next_batch_after_completion => '完成后自动下一批';

	/// zh-CN: '图片加载卡顿时自动重试'
	String get auto_retry_when_image_loading_stalls => '图片加载卡顿时自动重试';

	/// zh-CN: '${ph1} · 关注动态与未读积压清理'
	String autotext_following_feed_unread_backlog_cleanup({required Object ph1}) => '${ph1} · 关注动态与未读积压清理';

	/// zh-CN: '返回'
	String get back => '返回';

	/// zh-CN: '返回上一层'
	String get back_one_level => '返回上一层';

	/// zh-CN: '返回上一级'
	String get back_one_level_2 => '返回上一级';

	/// zh-CN: '返回分类'
	String get back_to_category => '返回分类';

	/// zh-CN: '返回网络设置'
	String get back_to_network_settings => '返回网络设置';

	/// zh-CN: '回到上一批'
	String get back_to_previous_batch => '回到上一批';

	/// zh-CN: '回到顶部'
	String get back_to_top => '回到顶部';

	/// zh-CN: '后端响应成功'
	String get backend_responded_successfully => '后端响应成功';

	/// zh-CN: '批次 ${ph1}/${ph2}'
	String batch_controller_batchindex_controller_batchhistorycount({required Object ph1, required Object ph2}) => '批次 ${ph1}/${ph2}';

	/// zh-CN: '批量小说合并工作室'
	String get batch_novel_merge_studio => '批量小说合并工作室';

	/// zh-CN: '批量小说合并工作室（${ph1} 篇）'
	String batch_novel_merge_studio_ordered_length_works({required Object ph1}) => '批量小说合并工作室（${ph1} 篇）';

	/// zh-CN: '${ph1} 张'
	String batchsize_images({required Object ph1}) => '${ph1} 张';

	/// zh-CN: '便当详情（居中轮播 + 弹幕 + 零外滚求解）'
	String get bento_detail_center_carousel_danmaku_zero_outer_scroll_solving => '便当详情（居中轮播 + 弹幕 + 零外滚求解）';

	/// zh-CN: '正文字号'
	String get body_font_size => '正文字号';

	/// zh-CN: '收藏'
	String get bookmark => '收藏';

	/// zh-CN: '默认以私密方式收藏作品'
	String get bookmark_artworks_privately_by_default => '默认以私密方式收藏作品';

	/// zh-CN: '○ 收藏 · > 回顶 · V 稍后再看 · ← 返回 · 测试与录制'
	String get bookmark_back_to_top_v_watch_later_back_test_record => '○ 收藏 · > 回顶 · V 稍后再看 · ← 返回 · 测试与录制';

	/// zh-CN: '收藏当前作品'
	String get bookmark_this_artwork => '收藏当前作品';

	/// zh-CN: '已收藏'
	String get bookmarked => '已收藏';

	/// zh-CN: '收藏 ${ph1} · ${ph2} 张'
	String bookmarked_art_bookmarkcount_art_pagecount_images({required Object ph1, required Object ph2}) => '收藏 ${ph1} · ${ph2} 张';

	/// zh-CN: '收藏 ${ph1} · 稍后再看 ${ph2}'
	String bookmarked_controller_bookmarkedids_length_watch_later_controller_watchlateritems_length({required Object ph1, required Object ph2}) => '收藏 ${ph1} · 稍后再看 ${ph2}';

	/// zh-CN: '收藏 ${ph1}'
	String bookmarks_bookmarks_length({required Object ph1}) => '收藏 ${ph1}';

	/// zh-CN: '藏 ${ph1}'
	String bookmarks_controller_activebookmarklist_length({required Object ph1}) => '藏 ${ph1}';

	/// zh-CN: '收藏与足迹'
	String get bookmarks_footprints => '收藏与足迹';

	/// zh-CN: '收藏 · 本地留存 Keep · 稍后再看 · 屏蔽'
	String get bookmarks_local_keep_watch_later_muted => '收藏 · 本地留存 Keep · 稍后再看 · 屏蔽';

	/// zh-CN: '收藏与屏蔽'
	String get bookmarks_mutes => '收藏与屏蔽';

	/// zh-CN: '收藏 · 稍后再看 · 浏览历史'
	String get bookmarks_watch_later_browse_history => '收藏 · 稍后再看 · 浏览历史';

	/// zh-CN: '已绑 ${ph1} 项'
	String bound_controller_gesturebindings_length({required Object ph1}) => '已绑 ${ph1} 项';

	/// zh-CN: '分支'
	String get branch => '分支';

	/// zh-CN: 'Bridge RPC 诊断输出'
	String get bridge_rpc_diagnostic_output => 'Bridge RPC 诊断输出';

	/// zh-CN: '浏览行为、标签偏好与内核状态'
	String get browse_behavior_tag_preferences_and_engine_status => '浏览行为、标签偏好与内核状态';

	/// zh-CN: '浏览过滤'
	String get browse_filter => '浏览过滤';

	/// zh-CN: '浏览历史'
	String get browse_history => '浏览历史';

	/// zh-CN: '浏览历史 (${ph1})'
	String browse_history_c_browsehistory_length({required Object ph1}) => '浏览历史 (${ph1})';

	/// zh-CN: '浏览历史共 ${ph1} 项'
	String browse_history_c_browsehistory_length_2({required Object ph1}) => '浏览历史共 ${ph1} 项';

	/// zh-CN: '当前浏览公开导览流'
	String get browsing_the_public_tour_feed => '当前浏览公开导览流';

	/// zh-CN: '气泡工作区「${ph1}」保活运行中 · 回退栈深度：${ph2}'
	String bubble_workspace_current_displaytitle_keep_alive_running_back_stack_depth_c_bubbles_focusstack_length({required Object ph1, required Object ph2}) => '气泡工作区「${ph1}」保活运行中 · 回退栈深度：${ph2}';

	/// zh-CN: '气泡工作区「${ph1}」保活运行中 · 点击小说条目后将自动经纯血 Kotlin 后端拉取完整正文。'
	String bubble_workspace_current_displaytitle_keep_alive_running_tapping_a_novel_entry_fetches_the_full_text_via_the_pure_kotlin_backend({required Object ph1}) => '气泡工作区「${ph1}」保活运行中 · 点击小说条目后将自动经纯血 Kotlin 后端拉取完整正文。';

	/// zh-CN: '绕过应用和系统代理'
	String get bypass_app_and_system_proxies => '绕过应用和系统代理';

	/// zh-CN: '通过自定义 DoH + SNI 绕过直连，复用 PixEz-Flutter 方案。'
	String get bypass_direct_via_custom_doh_sni_reusing_the_pixez_flutter_scheme => '通过自定义 DoH + SNI 绕过直连，复用 PixEz-Flutter 方案。';

	/// zh-CN: '调用失败'
	String get call_failed => '调用失败';

	/// zh-CN: '取消'
	String get cancel => '取消';

	/// zh-CN: '取消留存 Keep'
	String get cancel_keep => '取消留存 Keep';

	/// zh-CN: '候选直连 IP 池'
	String get candidate_direct_ip_pool => '候选直连 IP 池';

	/// zh-CN: '卡片信息叠层与多图轮播'
	String get card_info_overlay_multi_image_carousel => '卡片信息叠层与多图轮播';

	/// zh-CN: '卡片比例'
	String get card_ratio => '卡片比例';

	/// zh-CN: '卡片栈'
	String get card_stack => '卡片栈';

	/// zh-CN: '卡片栈手感实时测试区'
	String get card_stack_feel_live_test_area => '卡片栈手感实时测试区';

	/// zh-CN: '卡片栈回顾'
	String get card_stack_review => '卡片栈回顾';

	/// zh-CN: '卡片栈空间回顾引擎（StackReviewEngine）'
	String get card_stack_spatial_review_engine_stackreviewengine => '卡片栈空间回顾引擎（StackReviewEngine）';

	/// zh-CN: '切卡阈值'
	String get card_switch_threshold => '切卡阈值';

	/// zh-CN: '轮播间隔'
	String get carousel_interval => '轮播间隔';

	/// zh-CN: '轮播中 · ${ph1}s'
	String carousel_pulseinterval_s({required Object ph1}) => '轮播中 · ${ph1}s';

	/// zh-CN: '补看关注画师更新与历史收藏'
	String get catch_up_on_followed_artist_updates_and_historical_bookmarks => '补看关注画师更新与历史收藏';

	/// zh-CN: '已开启分类分流保存'
	String get category_routing_save_enabled => '已开启分类分流保存';

	/// zh-CN: '=== 第 ${ph1} 章：${ph2}（${ph3}）==='
	String chapter_i_1_item_title_item_authorname({required Object ph1, required Object ph2, required Object ph3}) => '=== 第 ${ph1} 章：${ph2}（${ph3}）===';

	/// zh-CN: '中文'
	String get chinese => '中文';

	/// zh-CN: '选择 WebDAV 或自有 GitHub 仓库，数据不经过第三方中转'
	String get choose_webdav_or_your_own_github_repo_data_never_passes_through_a_third_party => '选择 WebDAV 或自有 GitHub 仓库，数据不经过第三方中转';

	/// zh-CN: '清空搜索文字'
	String get clear_search_text => '清空搜索文字';

	/// zh-CN: '清空设置搜索'
	String get clear_settings_search => '清空设置搜索';

	/// zh-CN: '点击任意卡片即可聚焦并回到堆叠'
	String get click_any_card_to_focus_and_return_to_the_stack => '点击任意卡片即可聚焦并回到堆叠';

	/// zh-CN: '点击「导出 JSON」查看，或粘贴配置 JSON 后点击「导入恢复」'
	String get click_export_json_to_view_or_paste_a_config_json_and_click_import_restore => '点击「导出 JSON」查看，或粘贴配置 JSON 后点击「导入恢复」';

	/// zh-CN: '剪贴板 JSON'
	String get clipboard_json => '剪贴板 JSON';

	/// zh-CN: '关闭'
	String get close => '关闭';

	/// zh-CN: '关闭此气泡'
	String get close_this_bubble => '关闭此气泡';

	/// zh-CN: '已关闭'
	String get closed => '已关闭';

	/// zh-CN: '云端收藏'
	String get cloud_bookmark => '云端收藏';

	/// zh-CN: '云端收藏 (${ph1})'
	String cloud_bookmarks_bookmarked_length({required Object ph1}) => '云端收藏 (${ph1})';

	/// zh-CN: '云同步'
	String get cloud_sync => '云同步';

	/// zh-CN: '正在云同步…'
	String get cloud_sync_syncing => '正在云同步…';

	/// zh-CN: '云同步成功'
	String get cloud_sync_succeeded => '云同步成功';

	/// zh-CN: '云同步失败'
	String get cloud_sync_failed_short => '云同步失败';

	/// zh-CN: '${ph1} 条待同步'
	String cloud_sync_pending_n({required Object ph1}) => '${ph1} 条待同步';

	/// zh-CN: '云端同步覆盖了本地设置'
	String get cloud_sync_overwrote_local_title => '云端同步覆盖了本地设置';

	/// zh-CN: '${ph1} 等 ${ph2} 项已被云端值替换（冲突策略：以云端为准）'
	String cloud_sync_overwrote_local_detail({required Object ph1, required Object ph2}) => '${ph1} 等 ${ph2} 项已被云端值替换（冲突策略：以云端为准）';

	/// zh-CN: '，另有 ${ph1} 次同类提示'
	String notify_merged_suffix({required Object ph1}) => '，另有 ${ph1} 次同类提示';

	/// zh-CN: '云同步失败：${ph1}'
	String cloud_sync_failed_e({required Object ph1}) => '云同步失败：${ph1}';

	/// zh-CN: '当前未启用云端同步。请在上方选择 WebDAV（兼容坚果云 / Nextcloud / Alist）或 GitHub 私有仓库。'
	String get cloud_sync_is_not_enabled_choose_webdav_jianguoyun_nextcloud_alist_compatible_or_a_github_private_repo_above => '当前未启用云端同步。请在上方选择 WebDAV（兼容坚果云 / Nextcloud / Alist）或 GitHub 私有仓库。';

	/// zh-CN: '收起全部 ${ph1} 项字段'
	String collapse_all_widget_fields_length_fields({required Object ph1}) => '收起全部 ${ph1} 项字段';

	/// zh-CN: '收起原始日志'
	String get collapse_raw_logs => '收起原始日志';

	/// zh-CN: '收起堆叠'
	String get collapse_stack => '收起堆叠';

	/// zh-CN: '列密度：'
	String get column_density => '列密度：';

	/// zh-CN: '舒适'
	String get comfortable => '舒适';

	/// zh-CN: '评论（${ph1}）'
	String comments_comments_length_localcomments_length({required Object ph1}) => '评论（${ph1}）';

	/// zh-CN: '紧凑'
	String get compact => '紧凑';

	/// zh-CN: '紧凑图标模式'
	String get compact_icon_mode => '紧凑图标模式';

	/// zh-CN: '紧凑图标'
	String get compact_icons => '紧凑图标';

	/// zh-CN: '共完成 ${ph1} 项直连与后端探测'
	String completed_reports_length_direct_backend_probes({required Object ph1}) => '共完成 ${ph1} 项直连与后端探测';

	/// zh-CN: '${ph1} 线程'
	String concurrent_threads({required Object ph1}) => '${ph1} 线程';

	/// zh-CN: '并发线程、动图格式与分类分流'
	String get concurrent_threads_animated_format_category_routing => '并发线程、动图格式与分类分流';

	/// zh-CN: '${ph1} 线程 · ${ph2}'
	String concurrent_threads_ugoirafmt({required Object ph1, required Object ph2}) => '${ph1} 线程 · ${ph2}';

	/// zh-CN: '已复制配置 JSON 到剪贴板'
	String get config_json_copied_to_clipboard => '已复制配置 JSON 到剪贴板';

	/// zh-CN: '冲突合并策略'
	String get conflict_merge_strategy => '冲突合并策略';

	/// zh-CN: '连接方式与直连'
	String get connection_direct => '连接方式与直连';

	/// zh-CN: '连接方式'
	String get connection_method => '连接方式';

	/// zh-CN: '连接、存储与系统'
	String get connection_storage_system => '连接、存储与系统';

	/// zh-CN: '连接测试失败：${ph1}'
	String connection_test_failed_e({required Object ph1}) => '连接测试失败：${ph1}';

	/// zh-CN: '连通性、DNS 与 TLS 诊断'
	String get connectivity_dns_tls_diagnostics => '连通性、DNS 与 TLS 诊断';

	/// zh-CN: '控制详情页滚动弹幕来源与 Shaft 垃圾评论拦截'
	String get control_detail_page_scrolling_danmaku_sources_and_shaft_spam_interception => '控制详情页滚动弹幕来源与 Shaft 垃圾评论拦截';

	/// zh-CN: '控制搜索、快速回顾等特殊面板以单实例悬浮气泡打开'
	String get control_search_quick_review_and_other_special_panels_opening_as_single_instance_floating_bubbles => '控制搜索、快速回顾等特殊面板以单实例悬浮气泡打开';

	/// zh-CN: '${ph1} 条屏蔽'
	String controller_mutedtags_length_mutes({required Object ph1}) => '${ph1} 条屏蔽';

	/// zh-CN: '${ph1} 篇插画精选特辑'
	String controller_spotlightarticles_length_featured_illustration_specials({required Object ph1}) => '${ph1} 篇插画精选特辑';

	/// zh-CN: '已复制 ${ph1} 检索链接'
	String copied_e_1_search_link({required Object ph1}) => '已复制 ${ph1} 检索链接';

	/// zh-CN: '复制'
	String get copy => '复制';

	/// zh-CN: '复制日志'
	String get copy_logs => '复制日志';

	/// zh-CN: '复制检索链接'
	String get copy_search_link => '复制检索链接';

	/// zh-CN: '复制登录链接'
	String get copy_sign_in_link => '复制登录链接';

	/// zh-CN: '圆角 ${ph1}dp · ${ph2}'
	String corner_radius_cornerdp_dp_controller_cardaspectmode_label({required Object ph1, required Object ph2}) => '圆角 ${ph1}dp · ${ph2}';

	/// zh-CN: '新建默认私有仓库'
	String get create_default_private_repo => '新建默认私有仓库';

	/// zh-CN: '创建标签池'
	String get create_tag_pool => '创建标签池';

	/// zh-CN: '正在创建默认私有仓库...'
	String get creating_default_private_repo => '正在创建默认私有仓库...';

	/// zh-CN: '凭据仅保存在本机受限存储中，永不随配置导出；坚果云自动启用清单指纹保护。'
	String get credentials_are_stored_only_in_local_restricted_storage_and_never_exported_with_config_jianguoyun_enables_manifest_fingerprint_protection_automatically => '凭据仅保存在本机受限存储中，永不随配置导出；坚果云自动启用清单指纹保护。';

	/// zh-CN: '致谢与开源协议'
	String get credits_open_source_license => '致谢与开源协议';

	/// zh-CN: '临界阻尼弹簧（dampingRatio ≥ 1.0）与双阈值展开调节'
	String get critically_damped_spring_dampingratio_1_0_and_dual_threshold_expand_tuning => '临界阻尼弹簧（dampingRatio ≥ 1.0）与双阈值展开调节';

	/// zh-CN: '跨站图源（Pixiv + Prisma 继承 ${ph1} 站）'
	String cross_site_sources_pixiv_prisma_c_enabledexternalsources_length_sites_inherited({required Object ph1}) => '跨站图源（Pixiv + Prisma 继承 ${ph1} 站）';

	/// zh-CN: '站长推荐 · 月度高质量精选 · ${ph1} 张'
	String curator_picks_monthly_high_quality_selection_monthlyworks_length({required Object ph1}) => '站长推荐 · 月度高质量精选 · ${ph1} 张';

	/// zh-CN: '当前'
	String get current => '当前';

	/// zh-CN: '当前：深色'
	String get current_dark => '当前：深色';

	/// zh-CN: '当前：浅色'
	String get current_light => '当前：浅色';

	/// zh-CN: '当前：${ph1}'
	String current_widget_currentbinding({required Object ph1}) => '当前：${ph1}';

	/// zh-CN: '当前激活'
	String get currently_active => '当前激活';

	/// zh-CN: '当前处于协议回环模式（离线测试/无守护进程）'
	String get currently_in_protocol_loopback_mode_offline_test_no_daemon => '当前处于协议回环模式（离线测试/无守护进程）';

	/// zh-CN: '自定义图片反代前缀 (customImageHost)'
	String get custom_image_reverse_proxy_prefix_customimagehost => '自定义图片反代前缀 (customImageHost)';

	/// zh-CN: '自定义路径模板，支持一键回滚至上一模板'
	String get custom_path_templates_with_one_click_rollback_to_the_previous_template => '自定义路径模板，支持一键回滚至上一模板';

	/// zh-CN: '自定义反代'
	String get custom_reverse_proxy => '自定义反代';

	/// zh-CN: 'Danbooru / Gelbooru / Moebooru / e621 · 独立代理与黑名单'
	String get danbooru_gelbooru_moebooru_e621_independent_proxies_blacklists => 'Danbooru / Gelbooru / Moebooru / e621 · 独立代理与黑名单';

	/// zh-CN: '弹幕数据源与过滤控制'
	String get danmaku_sources_filter_controls => '弹幕数据源与过滤控制';

	/// zh-CN: '弹幕·${ph1}'
	String danmaku_src_label({required Object ph1}) => '弹幕·${ph1}';

	/// zh-CN: '弹幕开关'
	String get danmaku_switch => '弹幕开关';

	/// zh-CN: '深色'
	String get dark => '深色';

	/// zh-CN: '深色模式'
	String get dark_mode => '深色模式';

	/// zh-CN: '数据中心'
	String get data_center => '数据中心';

	/// zh-CN: '数据统计与性能监控中心'
	String get data_statistics_performance_monitoring_center => '数据统计与性能监控中心';

	/// zh-CN: '减小字号'
	String get decrease_font_size => '减小字号';

	/// zh-CN: '缩小字号'
	String get decrease_font_size_2 => '缩小字号';

	/// zh-CN: '由 Kotlin 领域模型自动派生，所有改动实时回写 Kotlin 后端持久化'
	String get derived_from_the_kotlin_domain_model_every_change_is_written_back_to_the_kotlin_backend_in_real_time => '由 Kotlin 领域模型自动派生，所有改动实时回写 Kotlin 后端持久化';

	/// zh-CN: '桌面侧栏中部通知、移动端顶栏微胶囊与自动轮播节奏'
	String get desktop_sidebar_middle_notifications_mobile_top_bar_micro_capsules_and_auto_carousel_rhythm => '桌面侧栏中部通知、移动端顶栏微胶囊与自动轮播节奏';

	/// zh-CN: '桌面侧栏中部通知 · 移动端顶栏微胶囊与按钮堆叠'
	String get desktop_sidebar_middle_notifications_mobile_top_bar_micro_capsules_and_button_stacks => '桌面侧栏中部通知 · 移动端顶栏微胶囊与按钮堆叠';

	/// zh-CN: '桌面/平板三形态侧栏（ADR-0009）'
	String get desktop_tablet_three_form_sidebar_adr_0009 => '桌面/平板三形态侧栏（ADR-0009）';

	/// zh-CN: '${ph1} · 形状动效'
	String detaillabel_shape_motion({required Object ph1}) => '${ph1} · 形状动效';

	/// zh-CN: '检测到 ${ph1} 已配置 WebDAV 账户'
	String detected_a_webdav_account_configured_for_sharedwebdav_sourcedisplayname({required Object ph1}) => '检测到 ${ph1} 已配置 WebDAV 账户';

	/// zh-CN: '诊断调用失败：${ph1}'
	String diagnostic_call_failed_e({required Object ph1}) => '诊断调用失败：${ph1}';

	/// zh-CN: '方言转译：${ph1}'
	String dialect_translation_c_activetranslatedquery_requestpreview({required Object ph1}) => '方言转译：${ph1}';

	/// zh-CN: '直连'
	String get direct => '直连';

	/// zh-CN: '直连、DoH 与超时'
	String get direct_doh_timeout => '直连、DoH 与超时';

	/// zh-CN: '直连 ${ph1}'
	String direct_effectivedirect_on_off({required Object ph1}) => '直连 ${ph1}';

	/// zh-CN: '仅对 Pixiv 官方域名启用直连回退，不影响自定义代理'
	String get direct_fallback_only_for_official_pixiv_domains_custom_proxies_unaffected => '仅对 Pixiv 官方域名启用直连回退，不影响自定义代理';

	/// zh-CN: '直连已关闭，使用标准 HTTPS。'
	String get direct_is_off_using_standard_https => '直连已关闭，使用标准 HTTPS。';

	/// zh-CN: '直连已开启，按请求自动选择可用传输。'
	String get direct_is_on_available_transport_is_chosen_per_request => '直连已开启，按请求自动选择可用传输。';

	/// zh-CN: '免翻直连模式 (autoFuckChina)'
	String get direct_mode_autofuckchina => '免翻直连模式 (autoFuckChina)';

	/// zh-CN: '直连（无代理）'
	String get direct_no_proxy => '直连（无代理）';

	/// zh-CN: '直连关'
	String get direct_off => '直连关';

	/// zh-CN: '直连路由求解'
	String get direct_route_solving => '直连路由求解';

	/// zh-CN: '目录、命名模板与动图'
	String get directory_naming_templates_ugoira => '目录、命名模板与动图';

	/// zh-CN: 'DNS 污染、QUIC/TLS、CDN 节点、图片下载与作品 API'
	String get dns_pollution_quic_tls_cdn_nodes_image_download_artwork_api => 'DNS 污染、QUIC/TLS、CDN 节点、图片下载与作品 API';

	/// zh-CN: '左侧停靠'
	String get dock_left => '左侧停靠';

	/// zh-CN: 'Dock 与导航'
	String get dock_navigation => 'Dock 与导航';

	/// zh-CN: 'Dock 与导航栏定制'
	String get dock_navigation_bar_customization => 'Dock 与导航栏定制';

	/// zh-CN: '右侧停靠'
	String get dock_right => '右侧停靠';

	/// zh-CN: '圆顶展开'
	String get dome_expand => '圆顶展开';

	/// zh-CN: '完成'
	String get done => '完成';

	/// zh-CN: '完成 ${ph1}'
	String done_completed({required Object ph1}) => '完成 ${ph1}';

	/// zh-CN: '完成 ${ph1} · 进行中 ${ph2} · 失败 ${ph3}'
	String done_completed_active_active_failed_failed({required Object ph1, required Object ph2, required Object ph3}) => '完成 ${ph1} · 进行中 ${ph2} · 失败 ${ph3}';

	/// zh-CN: '下载中心 · 可逆模板迁移'
	String get download_center_reversible_template_migration => '下载中心 · 可逆模板迁移';

	/// zh-CN: '下载配置'
	String get download_config => '下载配置';

	/// zh-CN: '下载原图'
	String get download_original => '下载原图';

	/// zh-CN: '下载队列'
	String get download_queue => '下载队列';

	/// zh-CN: '下载中 ${ph1}'
	String downloading_active({required Object ph1}) => '下载中 ${ph1}';

	/// zh-CN: 'DownloadPathPlanner 命名模板与可逆迁移'
	String get downloadpathplanner_naming_templates_reversible_migration => 'DownloadPathPlanner 命名模板与可逆迁移';

	/// zh-CN: 'DownloadPathPlanner 路径模板'
	String get downloadpathplanner_path_template => 'DownloadPathPlanner 路径模板';

	/// zh-CN: '下 ${ph1}'
	String downloads_controller_downloadtasks_length({required Object ph1}) => '下 ${ph1}';

	/// zh-CN: '上下拖拽测试栈物理手感（上次落点：${ph1}）'
	String drag_up_down_to_test_stack_physics_last_target_lasttarget_name({required Object ph1}) => '上下拖拽测试栈物理手感（上次落点：${ph1}）';

	/// zh-CN: '拖拽中'
	String get dragging => '拖拽中';

	/// zh-CN: '请绘制轨迹或按下快捷键...'
	String get draw_a_trajectory_or_press_a_shortcut_key => '请绘制轨迹或按下快捷键...';

	/// zh-CN: '例如 i.pixiv.re'
	String get e_g_i_pixiv_re => '例如 i.pixiv.re';

	/// zh-CN: '编辑图源站点 · ${ph1}'
	String edit_source_site_sitename({required Object ph1}) => '编辑图源站点 · ${ph1}';

	/// zh-CN: '编辑小组件'
	String get edit_widgets => '编辑小组件';

	/// zh-CN: '启用自动后台同步'
	String get enable_automatic_background_sync => '启用自动后台同步';

	/// zh-CN: '启用卡片栈空间回顾模式'
	String get enable_card_stack_spatial_review_mode => '启用卡片栈空间回顾模式';

	/// zh-CN: '启用 DoH 安全 DNS 解析 (useSecureDns)'
	String get enable_doh_secure_dns_resolution_usesecuredns => '启用 DoH 安全 DNS 解析 (useSecureDns)';

	/// zh-CN: '直连时绕过系统代理 (bypassSystemProxy)'
	String get bypass_system_proxy_bypasssystemproxy => '直连时绕过系统代理 (bypassSystemProxy)';

	/// zh-CN: '开启后 ECH / No-SNI 直连不经系统或环境代理，避开 TUN 假 IP；关闭则走系统代理隧道并由代理解析域名'
	String get bypass_system_proxy_desc => '开启后 ECH / No-SNI 直连不经系统或环境代理，避开 TUN 假 IP；关闭则走系统代理隧道并由代理解析域名';

	/// zh-CN: '启用全局单笔手势命令'
	String get enable_global_single_stroke_gesture_command => '启用全局单笔手势命令';

	/// zh-CN: '启用端侧轻量翻译'
	String get enable_lightweight_on_device_translation => '启用端侧轻量翻译';

	/// zh-CN: '启用预测性返回手势（Predictive Back）'
	String get enable_predictive_back_gesture_predictive_back => '启用预测性返回手势（Predictive Back）';

	/// zh-CN: '启用脉搏中枢（Pulse Hub）'
	String get enable_pulse_hub => '启用脉搏中枢（Pulse Hub）';

	/// zh-CN: '深色模式下启用纯黑底层表面'
	String get enable_pure_black_base_surfaces_in_dark_mode => '深色模式下启用纯黑底层表面';

	/// zh-CN: '启用 Shaft 垃圾评论过滤'
	String get enable_shaft_spam_comment_filter => '启用 Shaft 垃圾评论过滤';

	/// zh-CN: '启用 Shaft 垃圾评论与非文字评论过滤'
	String get enable_shaft_spam_non_text_comment_filter => '启用 Shaft 垃圾评论与非文字评论过滤';

	/// zh-CN: '已开启'
	String get enabled => '已开启';

	/// zh-CN: '已启用'
	String get enabled_2 => '已启用';

	/// zh-CN: '已启用 ${ph1} 站 · 独立代理/直连'
	String enabledboorucount_sites_enabled_independent_proxy_direct({required Object ph1}) => '已启用 ${ph1} 站 · 独立代理/直连';

	/// zh-CN: '已启用 ${ph1} 站'
	String enabledexternalcount_sites_enabled({required Object ph1}) => '已启用 ${ph1} 站';

	/// zh-CN: '结束批次'
	String get end_batch => '结束批次';

	/// zh-CN: '结束当前批次？'
	String get end_the_current_batch => '结束当前批次？';

	/// zh-CN: '引擎'
	String get engine => '引擎';

	/// zh-CN: '请输入正整数 ID'
	String get enter_a_positive_integer_id => '请输入正整数 ID';

	/// zh-CN: '输入种子标签（如 ptilopsis_(arknights)）'
	String get enter_a_seed_tag_e_g_ptilopsis_arknights => '输入种子标签（如 ptilopsis_(arknights)）';

	/// zh-CN: '输入要屏蔽的标签（自动同步至 Kotlin 后端）'
	String get enter_tags_to_mute_auto_synced_to_the_kotlin_backend => '输入要屏蔽的标签（自动同步至 Kotlin 后端）';

	/// zh-CN: '输入要屏蔽的标签名'
	String get enter_the_tag_name_to_mute => '输入要屏蔽的标签名';

	/// zh-CN: '入口:${ph1}'
	String entry_mode_label({required Object ph1}) => '入口:${ph1}';

	/// zh-CN: '展开全部 ${ph1} 项字段'
	String expand_all_widget_fields_length_fields({required Object ph1}) => '展开全部 ${ph1} 项字段';

	/// zh-CN: '展开桌面侧栏文字标签'
	String get expand_desktop_sidebar_text_labels => '展开桌面侧栏文字标签';

	/// zh-CN: '展开完整页面'
	String get expand_full_page => '展开完整页面';

	/// zh-CN: '展开原始日志'
	String get expand_raw_logs => '展开原始日志';

	/// zh-CN: '展开空间'
	String get expand_space => '展开空间';

	/// zh-CN: '导出数据（ZIP）'
	String get export_data_zip => '导出数据（ZIP）';

	/// zh-CN: '导出失败：${ph1}'
	String export_failed_e({required Object ph1}) => '导出失败：${ph1}';

	/// zh-CN: '导出关注画师清单'
	String get export_followed_artist_list => '导出关注画师清单';

	/// zh-CN: '导出 JSON'
	String get export_json => '导出 JSON';

	/// zh-CN: '仅导出我的 / 发现 / 数据中心 / 推荐画师的排布配置（JSON）'
	String get export_only_the_me_discover_data_center_recommended_artists_arrangement_json => '仅导出我的 / 发现 / 数据中心 / 推荐画师的排布配置（JSON）';

	/// zh-CN: '单独导出小组件布局'
	String get export_widget_layout_only => '单独导出小组件布局';

	/// zh-CN: '正在导出小组件布局 JSON...'
	String get exporting_widget_layout_json => '正在导出小组件布局 JSON...';

	/// zh-CN: '从独立小组件 JSON 或完整 Ptilo 设置 JSON 中提取并恢复排布'
	String get extract_and_restore_the_arrangement_from_a_standalone_widget_json_or_a_full_ptilo_settings_json => '从独立小组件 JSON 或完整 Ptilo 设置 JSON 中提取并恢复排布';

	/// zh-CN: '正在从 JSON 提取并恢复小组件布局...'
	String get extracting_and_restoring_widget_layout_from_json => '正在从 JSON 提取并恢复小组件布局...';

	/// zh-CN: '失败'
	String get failed => '失败';

	/// zh-CN: '下载中'
	String get download_strip_downloading => '下载中';

	/// zh-CN: '已暂停'
	String get download_strip_paused => '已暂停';

	/// zh-CN: '已完成，点击打开'
	String get download_strip_completed => '已完成，点击打开';

	/// zh-CN: '打开'
	String get download_strip_open => '打开';

	/// zh-CN: '全部'
	String get download_center_all => '全部';

	/// zh-CN: '下载中'
	String get download_center_downloading => '下载中';

	/// zh-CN: '等待中'
	String get download_center_waiting => '等待中';

	/// zh-CN: '已暂停'
	String get download_center_paused => '已暂停';

	/// zh-CN: '失败'
	String get download_center_failed => '失败';

	/// zh-CN: '剩余'
	String get download_center_remaining => '剩余';

	/// zh-CN: '已下载'
	String get download_center_downloaded => '已下载';

	/// zh-CN: '占用'
	String get download_center_storage => '占用';

	/// zh-CN: '不分组'
	String get download_center_group_none => '不分组';

	/// zh-CN: '按作品'
	String get download_center_group_work => '按作品';

	/// zh-CN: '按来源'
	String get download_center_group_source => '按来源';

	/// zh-CN: '全部开始'
	String get download_center_resume_all => '全部开始';

	/// zh-CN: '全部暂停'
	String get download_center_pause_all => '全部暂停';

	/// zh-CN: '全部取消'
	String get download_center_cancel_all => '全部取消';

	/// zh-CN: '重试失败'
	String get download_center_retry_failed => '重试失败';

	/// zh-CN: '清理已完成'
	String get download_center_clear_completed => '清理已完成';

	/// zh-CN: '打开'
	String get download_center_open => '打开';

	/// zh-CN: '打开所在目录'
	String get download_center_open_folder => '打开所在目录';

	/// zh-CN: '复制路径'
	String get download_center_copy_path => '复制路径';

	/// zh-CN: '删除记录'
	String get download_center_delete_record => '删除记录';

	/// zh-CN: '删除记录和文件'
	String get download_center_delete_with_files => '删除记录和文件';

	/// zh-CN: '失败详情'
	String get download_center_error_detail => '失败详情';

	/// zh-CN: '已复制路径'
	String get download_center_copied => '已复制路径';

	/// zh-CN: '速度'
	String get download_center_speed => '速度';

	/// zh-CN: '删除记录和文件？'
	String get download_center_delete_confirm_title => '删除记录和文件？';

	/// zh-CN: '本地文件（目录会连同内容）将被永久删除，无法恢复：'
	String get download_center_delete_confirm_body => '本地文件（目录会连同内容）将被永久删除，无法恢复：';

	/// zh-CN: '取消'
	String get download_center_cancel => '取消';

	/// zh-CN: '删除'
	String get download_center_confirm_delete => '删除';

	/// zh-CN: '清理已完成任务记录？'
	String get download_center_clear_completed_confirm_title => '清理已完成任务记录？';

	/// zh-CN: '将从当前队列移除 ${count} 条已完成任务记录。本地已下载的文件不会被删除，所有记录仍会保留在「下载记录」中供随时查看或重新下载。'
	String download_center_clear_completed_confirm_body({required Object count}) => '将从当前队列移除 ${count} 条已完成任务记录。本地已下载的文件不会被删除，所有记录仍会保留在「下载记录」中供随时查看或重新下载。';

	/// zh-CN: '确认清理'
	String get download_center_clear_completed_confirm_action => '确认清理';

	/// zh-CN: '已清理已完成记录'
	String get download_center_cleared_notice_title => '已清理已完成记录';

	/// zh-CN: '共移除 ${count} 项，本地文件已保留，可在「下载记录」中查看或重下'
	String download_center_cleared_notice_body({required Object count}) => '共移除 ${count} 项，本地文件已保留，可在「下载记录」中查看或重下';

	/// zh-CN: '重新下载'
	String get download_center_redownload => '重新下载';

	/// zh-CN: '下载记录'
	String get download_history_tab => '下载记录';

	/// zh-CN: '记录 ${count}'
	String download_history_stats_pill({required Object count}) => '记录 ${count}';

	/// zh-CN: '搜索标题、ID、来源或路径'
	String get download_history_search_hint => '搜索标题、ID、来源或路径';

	/// zh-CN: '全部'
	String get download_history_filter_all => '全部';

	/// zh-CN: '本地可用'
	String get download_history_filter_exists => '本地可用';

	/// zh-CN: '文件缺失'
	String get download_history_filter_missing => '文件缺失';

	/// zh-CN: '清空记录'
	String get download_history_clear_action => '清空记录';

	/// zh-CN: '清空下载记录？'
	String get download_history_clear_confirm_title => '清空下载记录？';

	/// zh-CN: '将清空 ${count} 条下载记录。本地已下载的文件不会被删除，但清空后将无法再从此列表查找或一键重新下载。'
	String download_history_clear_confirm_body({required Object count}) => '将清空 ${count} 条下载记录。本地已下载的文件不会被删除，但清空后将无法再从此列表查找或一键重新下载。';

	/// zh-CN: '确认清空'
	String get download_history_clear_confirm_action => '确认清空';

	/// zh-CN: '已清空 ${count} 条下载记录（本地文件已保留）'
	String download_history_cleared_notice({required Object count}) => '已清空 ${count} 条下载记录（本地文件已保留）';

	/// zh-CN: '本地文件可用'
	String get download_history_status_exists => '本地文件可用';

	/// zh-CN: '本地文件已移除'
	String get download_history_status_missing => '本地文件已移除';

	/// zh-CN: '上次失败'
	String get download_history_status_failed => '上次失败';

	/// zh-CN: '已取消'
	String get download_history_status_cancelled => '已取消';

	/// zh-CN: '已下 ${count} 次'
	String download_history_count_badge({required Object count}) => '已下 ${count} 次';

	/// zh-CN: '暂无匹配的下载记录'
	String get download_history_empty => '暂无匹配的下载记录';

	/// zh-CN: '查看下载记录 (${count})'
	String download_history_empty_shortcut({required Object count}) => '查看下载记录 (${count})';

	/// zh-CN: '删除此条记录'
	String get download_history_delete_entry => '删除此条记录';

	/// zh-CN: '查看作品详情'
	String get download_history_view_detail => '查看作品详情';

	/// zh-CN: '该条目为本地合并小说导出产物，无法从单一远端源直接重新下载'
	String get download_history_merged_local_only => '该条目为本地合并小说导出产物，无法从单一远端源直接重新下载';

	/// zh-CN: '正在重新下载'
	String get download_history_redownload_started => '正在重新下载';

	/// zh-CN: '重新下载完成'
	String get download_history_redownload_completed => '重新下载完成';

	/// zh-CN: '重新下载失败'
	String get download_history_redownload_failed => '重新下载失败';

	/// zh-CN: '已移出队列'
	String get download_history_cleared_from_queue => '已移出队列';

	/// zh-CN: '刚刚'
	String get download_history_just_now => '刚刚';

	/// zh-CN: '${count} 分钟前'
	String download_history_minutes_ago({required Object count}) => '${count} 分钟前';

	/// zh-CN: '${count} 小时前'
	String download_history_hours_ago({required Object count}) => '${count} 小时前';

	/// zh-CN: '昨天 ${time}'
	String download_history_yesterday({required Object time}) => '昨天 ${time}';

	/// zh-CN: '失败 ${ph1}'
	String failed_failed({required Object ph1}) => '失败 ${ph1}';

	/// zh-CN: '复用 ${ph1} WebDAV 账户失败：${ph2}'
	String failed_to_reuse_the_creds_sourcedisplayname_webdav_account_e({required Object ph1, required Object ph2}) => '复用 ${ph1} WebDAV 账户失败：${ph2}';

	/// zh-CN: '收藏标签（${ph1}）'
	String favorite_tags_controller_favoritetags_length({required Object ph1}) => '收藏标签（${ph1}）';

	/// zh-CN: '精选评论（${ph1}）'
	String featured_comments_widget_comments_length({required Object ph1}) => '精选评论（${ph1}）';

	/// zh-CN: '信息流'
	String get feed => '信息流';

	/// zh-CN: '文件不存在'
	String get file_does_not_exist => '文件不存在';

	/// zh-CN: '列表就地过滤 AI 生成作品'
	String get filter_ai_generated_artworks_in_place => '列表就地过滤 AI 生成作品';

	/// zh-CN: '筛选字段名或类型...'
	String get filter_field_name_or_type => '筛选字段名或类型...';

	/// zh-CN: '完成布局'
	String get finish_layout => '完成布局';

	/// zh-CN: '完成录制'
	String get finish_recording => '完成录制';

	/// zh-CN: '完成登录'
	String get finish_sign_in => '完成登录';

	/// zh-CN: '悬浮居中'
	String get floating_center => '悬浮居中';

	/// zh-CN: '移动端默认悬浮居中，桌面支持停靠侧栏与 Bento 翼展'
	String get floating_center_by_default_on_mobile_desktop_supports_docked_sidebar_and_bento_wingspan => '移动端默认悬浮居中，桌面支持停靠侧栏与 Bento 翼展';

	/// zh-CN: '流式布局与卡片比例'
	String get flow_layout_card_ratio => '流式布局与卡片比例';

	/// zh-CN: '关注更多创作者后即可在此接收最新插画与小说动态'
	String get follow_more_creators_to_receive_their_latest_illustration_and_novel_updates_here => '关注更多创作者后即可在此接收最新插画与小说动态';

	/// zh-CN: '跟随系统'
	String get follow_system => '跟随系统';

	/// zh-CN: '在主题设置中可跟随系统配色'
	String get follow_system_colors_in_theme_settings => '在主题设置中可跟随系统配色';

	/// zh-CN: '跟随系统代理'
	String get follow_system_proxy => '跟随系统代理';

	/// zh-CN: '已导出关注画师清单到剪贴板'
	String get followed_artist_list_copied_to_clipboard => '已导出关注画师清单到剪贴板';

	/// zh-CN: '关注画师管理（${ph1}）'
	String followed_artist_management_filtered_length({required Object ph1}) => '关注画师管理（${ph1}）';

	/// zh-CN: '关注画师'
	String get followed_artists => '关注画师';

	/// zh-CN: '已关注'
	String get following => '已关注';

	/// zh-CN: '关注动态'
	String get following_feed => '关注动态';

	/// zh-CN: '已载入关注流作品：${ph1} 项'
	String following_feed_loaded_controller_activefollowinglist_length({required Object ph1}) => '已载入关注流作品：${ph1} 项';

	/// zh-CN: '遵循 PixEz-Flutter / ADR-0010 路由策略'
	String get follows_the_pixez_flutter_adr_0010_routing_policy => '遵循 PixEz-Flutter / ADR-0010 路由策略';

	/// zh-CN: '${ph1}sp · 九宫格与轮盘'
	String fontsize_sp_grid_wheel({required Object ph1}) => '${ph1}sp · 九宫格与轮盘';

	/// zh-CN: '足迹历史、收藏与已收藏过滤'
	String get footprint_history_bookmarks_bookmarked_filter => '足迹历史、收藏与已收藏过滤';

	/// zh-CN: '足迹与收藏'
	String get footprints_bookmarks => '足迹与收藏';

	/// zh-CN: '针对作品标题、画师名、标签与评论，支持直接替换或双语对照'
	String get for_artwork_titles_artist_names_tags_and_comments_supports_direct_replacement_or_bilingual_comparison => '针对作品标题、画师名、标签与评论，支持直接替换或双语对照';

	/// zh-CN: '强制隐藏'
	String get force_hide => '强制隐藏';

	/// zh-CN: '强制显示'
	String get force_show => '强制显示';

	/// zh-CN: '画框与卡片'
	String get frame_cards => '画框与卡片';

	/// zh-CN: '已从 Kotlin 后端导出完整配置（${ph1} 字符）'
	String full_config_exported_from_the_kotlin_backend_raw_length_chars({required Object ph1}) => '已从 Kotlin 后端导出完整配置（${ph1} 字符）';

	/// zh-CN: 'ZIP 备份文件完整路径'
	String get full_path_of_the_zip_backup_file => 'ZIP 备份文件完整路径';

	/// zh-CN: 'Fushi 分组侧栏 / 双悬浮岛 / 经典左侧轨实时切换'
	String get fushi_grouped_sidebar_dual_floating_islands_classic_left_rail_switchable_live => 'Fushi 分组侧栏 / 双悬浮岛 / 经典左侧轨实时切换';

	/// zh-CN: '抚云间设定集'
	String get fuyun_jian_artbook => '抚云间设定集';

	/// zh-CN: '生成 PKCE OAuth 登录链接'
	String get generate_pkce_oauth_sign_in_link => '生成 PKCE OAuth 登录链接';

	/// zh-CN: '手势命令'
	String get gesture_commands => '手势命令';

	/// zh-CN: '女孩子'
	String get girls => '女孩子';

	/// zh-CN: '#女の子'
	String get girls_2 => '#女の子';

	/// zh-CN: 'GitHub 资源加速前缀 (githubProxy)'
	String get github_asset_accelerator_prefix_githubproxy => 'GitHub 资源加速前缀 (githubProxy)';

	/// zh-CN: 'GitHub Personal Access Token (需 repo 权限)'
	String get github_personal_access_token_repo_scope_required => 'GitHub Personal Access Token (需 repo 权限)';

	/// zh-CN: 'GitHub Personal Access Token（已保存，留空不变）'
	String get github_personal_access_token_saved_leave_blank_to_keep => 'GitHub Personal Access Token（已保存，留空不变）';

	/// zh-CN: 'GitHub 仓库'
	String get github_repository => 'GitHub 仓库';

	/// zh-CN: '网格'
	String get grid => '网格';

	/// zh-CN: '访客'
	String get guest => '访客';

	/// zh-CN: '移交 Fushi 小说阅读器'
	String get hand_off_to_fushi_novel_reader => '移交 Fushi 小说阅读器';

	/// zh-CN: '移交 Rossi 阅读器全屏无损看图'
	String get hand_off_to_the_rossi_reader_for_lossless_full_screen_viewing => '移交 Rossi 阅读器全屏无损看图';

	/// zh-CN: '已通过跨模块契约移交 ${ph1} 小说阅读器打开「${ph2}」'
	String handed_off_to_res_handledbymoduleid_novel_reader_opened_title({required Object ph1, required Object ph2}) => '已通过跨模块契约移交 ${ph1} 小说阅读器打开「${ph2}」';

	/// zh-CN: '已通过跨模块契约移交 ${ph1} 阅读器无损打开「${ph2}」第 ${ph3} 页'
	String handed_off_to_res_handledbymoduleid_reader_opened_art_title_page_page_1_losslessly({required Object ph1, required Object ph2, required Object ph3}) => '已通过跨模块契约移交 ${ph1} 阅读器无损打开「${ph2}」第 ${ph3} 页';

	/// zh-CN: '隐藏 AI'
	String get hide_ai => '隐藏 AI';

	/// zh-CN: '隐藏已收藏'
	String get hide_bookmarked => '隐藏已收藏';

	/// zh-CN: '隐藏已收藏作品'
	String get hide_bookmarked_artworks => '隐藏已收藏作品';

	/// zh-CN: '榜单中隐藏已收藏作品'
	String get hide_bookmarked_artworks_in_rankings => '榜单中隐藏已收藏作品';

	/// zh-CN: '推荐流中隐藏已收藏作品'
	String get hide_bookmarked_artworks_in_the_recommendation_feed => '推荐流中隐藏已收藏作品';

	/// zh-CN: '隐藏频道'
	String get hide_channel => '隐藏频道';

	/// zh-CN: '高对比度'
	String get high_contrast => '高对比度';

	/// zh-CN: '历史'
	String get history => '历史';

	/// zh-CN: '历史 ${ph1}'
	String history_history_length({required Object ph1}) => '历史 ${ph1}';

	/// zh-CN: '主页'
	String get homepage => '主页';

	/// zh-CN: '多图作品卡片内横向轮播（Espresso Carousel）'
	String get horizontal_carousel_inside_multi_artwork_cards_espresso_carousel => '多图作品卡片内横向轮播（Espresso Carousel）';

	/// zh-CN: '热门标签'
	String get hot_tags => '热门标签';

	/// zh-CN: '当前最热'
	String get hottest_now => '当前最热';

	/// zh-CN: 'HTTP 代理'
	String get http_proxy => 'HTTP 代理';

	/// zh-CN: '插画卡片'
	String get illustration_card => '插画卡片';

	/// zh-CN: '插画卡片与画框定制'
	String get illustration_cards_frame_customization => '插画卡片与画框定制';

	/// zh-CN: '插画作品'
	String get illustrations => '插画作品';

	/// zh-CN: '插画·漫画'
	String get illustrations_manga => '插画·漫画';

	/// zh-CN: '插画·漫画 ${ph1}'
	String illustrations_manga_illustcount({required Object ph1}) => '插画·漫画 ${ph1}';

	/// zh-CN: '插画 ${ph1} · 漫画 ${ph2} · 小说 ${ph3} · 关注 ${ph4}'
	String illustrations_profile_totalillusts_manga_profile_totalmanga_novels_profile_totalnovels_follows_profile_totalfollowusers({required Object ph1, required Object ph2, required Object ph3, required Object ph4}) => '插画 ${ph1} · 漫画 ${ph2} · 小说 ${ph3} · 关注 ${ph4}';

	/// zh-CN: '图床镜像'
	String get image_host_mirror => '图床镜像';

	/// zh-CN: '图床与系统'
	String get image_host_system => '图床与系统';

	/// zh-CN: '图片读取超时'
	String get image_read_timeout => '图片读取超时';

	/// zh-CN: '识图与规则'
	String get image_recognition_rules => '识图与规则';

	/// zh-CN: '图片请求不支持 QUIC。'
	String get image_requests_do_not_support_quic => '图片请求不支持 QUIC。';

	/// zh-CN: '图片源 · ${ph1}'
	String image_source_imagehostdisplayname_effectiveimagehost({required Object ph1}) => '图片源 · ${ph1}';

	/// zh-CN: '厚涂'
	String get impasto => '厚涂';

	/// zh-CN: '导入数据（ZIP）'
	String get import_data_zip => '导入数据（ZIP）';

	/// zh-CN: '从本地 JSON 文件导入'
	String get import_from_local_json_file => '从本地 JSON 文件导入';

	/// zh-CN: '导入恢复'
	String get import_restore => '导入恢复';

	/// zh-CN: '已从${ph1}导入并写回 Kotlin 后端${ph2}'
	String imported_from_sourcelabel_and_written_back_to_the_kotlin_backend_accountnote({required Object ph1, required Object ph2}) => '已从${ph1}导入并写回 Kotlin 后端${ph2}';

	/// zh-CN: '正在导入${ph1}…'
	String importing_sourcelabel({required Object ph1}) => '正在导入${ph1}…';

	/// zh-CN: '正在导入 ${ph1} 的 WebDAV 账户…'
	String importing_the_webdav_account_for_creds_sourcedisplayname({required Object ph1}) => '正在导入 ${ph1} 的 WebDAV 账户…';

	/// zh-CN: '包含下载的作品文件'
	String get include_downloaded_artwork_files => '包含下载的作品文件';

	/// zh-CN: '包含当前 Pixiv 账号'
	String get include_the_current_pixiv_account => '包含当前 Pixiv 账号';

	/// zh-CN: '同步与导出时包含「我的 / 发现 / 数据中心 / 推荐画师」小组件排布'
	String get include_the_me_discover_data_center_recommended_artists_widget_arrangement_on_sync_and_export => '同步与导出时包含「我的 / 发现 / 数据中心 / 推荐画师」小组件排布';

	/// zh-CN: '包含小组件布局'
	String get include_widget_layout => '包含小组件布局';

	/// zh-CN: '增大字号'
	String get increase_font_size => '增大字号';

	/// zh-CN: '放大字号'
	String get increase_font_size_2 => '放大字号';

	/// zh-CN: '信息呈现方式'
	String get info_presentation => '信息呈现方式';

	/// zh-CN: '界面语言（Language）'
	String get interface_language_language => '界面语言（Language）';

	/// zh-CN: '${ph1} 分钟'
	String intervalminutes_min({required Object ph1}) => '${ph1} 分钟';

	/// zh-CN: '隔离兼容：图片通道允许 No-SNI TLS（有风险）'
	String get isolation_compatibility_image_channel_allows_no_sni_tls_risky => '隔离兼容：图片通道允许 No-SNI TLS（有风险）';

	/// zh-CN: '${ph1} 件匹配'
	String items_length_matches({required Object ph1}) => '${ph1} 件匹配';

	/// zh-CN: '日本語'
	String get japanese => '日本語';

	/// zh-CN: 'JSON 剪贴板互导（兼容 Ptilo / Shaft）'
	String get json_clipboard_interop_ptilo_shaft_compatible => 'JSON 剪贴板互导（兼容 Ptilo / Shaft）';

	/// zh-CN: 'JSON 文件导入失败：${ph1}'
	String json_file_import_failed_e({required Object ph1}) => 'JSON 文件导入失败：${ph1}';

	/// zh-CN: 'JSON 互导'
	String get json_interop => 'JSON 互导';

	/// zh-CN: '刚刚'
	String get just_now => '刚刚';

	/// zh-CN: '留存 Keep'
	String get keep => '留存 Keep';

	/// zh-CN: '留存 ${ph1} · 历史 ${ph2}'
	String keep_controller_keptids_length_history_controller_browsehistory_length({required Object ph1, required Object ph2}) => '留存 ${ph1} · 历史 ${ph2}';

	/// zh-CN: '已留存 Keep'
	String get kept => '已留存 Keep';

	/// zh-CN: 'Kotlin 后端链路诊断 (system.diagnostics)'
	String get kotlin_backend_link_diagnostics_system_diagnostics => 'Kotlin 后端链路诊断 (system.diagnostics)';

	/// zh-CN: 'Kotlin 守护进程'
	String get kotlin_daemon => 'Kotlin 守护进程';

	/// zh-CN: 'Kotlin 实时内核'
	String get kotlin_realtime_engine => 'Kotlin 实时内核';

	/// zh-CN: '风景'
	String get landscape => '风景';

	/// zh-CN: '#風景'
	String get landscape_2 => '#風景';

	/// zh-CN: '已是最后一张 · 松手回弹'
	String get last_card_release_to_rebound => '已是最后一张 · 松手回弹';

	/// zh-CN: '上次同步：${ph1} · ${ph2}'
	String last_sync_formattimestamp_lasttimestamp_lastsummary({required Object ph1, required Object ph2}) => '上次同步：${ph1} · ${ph2}';

	/// zh-CN: '稍后 ${ph1}'
	String later_watchlater_length({required Object ph1}) => '稍后 ${ph1}';

	/// zh-CN: '最新作品'
	String get latest_artworks => '最新作品';

	/// zh-CN: '居左'
	String get left => '居左';

	/// zh-CN: '浅色'
	String get light => '浅色';

	/// zh-CN: '明暗模式与主题色板预设'
	String get light_dark_mode_theme_palette_presets => '明暗模式与主题色板预设';

	/// zh-CN: '${ph1} 个精选热门标签'
	String livetags_isnotempty_livetags_length_fallbackhottags_length_featured_hot_tags({required Object ph1}) => '${ph1} 个精选热门标签';

	/// zh-CN: '加载更多插画'
	String get load_more_illustrations => '加载更多插画';

	/// zh-CN: '加载更多榜单作品'
	String get load_more_ranking_artworks => '加载更多榜单作品';

	/// zh-CN: '加载更多推荐作品'
	String get load_more_recommended_artworks => '加载更多推荐作品';

	/// zh-CN: '加载中...'
	String get loading => '加载中...';

	/// zh-CN: '正在加载更多...'
	String get loading_more => '正在加载更多...';

	/// zh-CN: '本地已存 ${ph1} 个账号 · 后端：${ph2}'
	String local_accounts_c_accounts_length_backend_c_client_transport_transportname({required Object ph1, required Object ph2}) => '本地已存 ${ph1} 个账号 · 后端：${ph2}';

	/// zh-CN: '本地 JSON 文件'
	String get local_json_file => '本地 JSON 文件';

	/// zh-CN: '本地留存'
	String get local_keep => '本地留存';

	/// zh-CN: '本地留存 Keep'
	String get local_keep_2 => '本地留存 Keep';

	/// zh-CN: '本地留存 Keep (${ph1})'
	String local_keep_c_keptids_length({required Object ph1}) => '本地留存 Keep (${ph1})';

	/// zh-CN: '本地留存（Keep）完全独立于 Pixiv 收藏与稍后再看，无评分字段，由纯血 Kotlin 持久化'
	String get local_keep_is_fully_independent_of_pixiv_bookmarks_and_watch_later_has_no_rating_field_and_is_persisted_by_pure_kotlin => '本地留存（Keep）完全独立于 Pixiv 收藏与稍后再看，无评分字段，由纯血 Kotlin 持久化';

	/// zh-CN: '日志已复制'
	String get logs_copied => '日志已复制';

	/// zh-CN: '宽松'
	String get loose => '宽松';

	/// zh-CN: '无损二次筛选（仅过滤当前结果，不改动采集预设）'
	String get lossless_secondary_filter_only_filters_current_results_collection_presets_unchanged => '无损二次筛选（仅过滤当前结果，不改动采集预设）';

	/// zh-CN: 'M3E 形变'
	String get m3e_morph => 'M3E 形变';

	/// zh-CN: '漫画'
	String get manga => '漫画';

	/// zh-CN: '手动切批'
	String get manual_batch_switch => '手动切批';

	/// zh-CN: '最大并发下载数'
	String get max_concurrent_downloads => '最大并发下载数';

	/// zh-CN: 'MCP / 手势模板'
	String get mcp_gesture_templates => 'MCP / 手势模板';

	/// zh-CN: 'MD3E 形状形变动效'
	String get md3e_shape_morphing_motion => 'MD3E 形状形变动效';

	/// zh-CN: 'MD5 去重'
	String get md5_dedupe => 'MD5 去重';

	/// zh-CN: '我的 · 多账号与云同步'
	String get me_multi_account_cloud_sync => '我的 · 多账号与云同步';

	/// zh-CN: '中等对比度'
	String get medium_contrast => '中等对比度';

	/// zh-CN: '合并并复制'
	String get merge_and_copy => '合并并复制';

	/// zh-CN: '本月收藏'
	String get most_bookmarked_this_month => '本月收藏';

	/// zh-CN: '后移'
	String get move_back => '后移';

	/// zh-CN: '前移'
	String get move_forward => '前移';

	/// zh-CN: '多卡展开视图 · 剩余 ${ph1} 张'
	String multi_card_expand_view_remaining_length_left({required Object ph1}) => '多卡展开视图 · 剩余 ${ph1} 张';

	/// zh-CN: '多图与漫画阅读器引擎（独立回退）'
	String get multi_image_manga_reader_engine_independent_fallback => '多图与漫画阅读器引擎（独立回退）';

	/// zh-CN: '多图缩略图底栏定制'
	String get multi_image_thumbnail_bar_customization => '多图缩略图底栏定制';

	/// zh-CN: '多图源与 Booru'
	String get multi_source_booru => '多图源与 Booru';

	/// zh-CN: '多图源站点账号与独立网络配置'
	String get multi_source_site_accounts_independent_network_config => '多图源站点账号与独立网络配置';

	/// zh-CN: '屏蔽管理 (${ph1})'
	String mute_management_c_mutedtags_length({required Object ph1}) => '屏蔽管理 (${ph1})';

	/// zh-CN: '已屏蔽 #${ph1}'
	String muted_tag({required Object ph1}) => '已屏蔽 #${ph1}';

	/// zh-CN: '已屏蔽标签（${ph1}）'
	String muted_tags_controller_mutedtags_length({required Object ph1}) => '已屏蔽标签（${ph1}）';

	/// zh-CN: '导航与气泡'
	String get navigation_bubbles => '导航与气泡';

	/// zh-CN: '网络与直连'
	String get network_direct => '网络与直连';

	/// zh-CN: '网络通畅'
	String get network_healthy => '网络通畅';

	/// zh-CN: '网络测试'
	String get network_test => '网络测试';

	/// zh-CN: '下一张'
	String get next => '下一张';

	/// zh-CN: '当前分类暂无作品（气泡工作区保活运行中）'
	String get no_artworks_in_this_category_yet_bubble_workspace_keep_alive_running => '当前分类暂无作品（气泡工作区保活运行中）';

	/// zh-CN: '暂无可回顾作品，请先刷新推荐流'
	String get no_artworks_to_review_refresh_the_recommendation_feed_first => '暂无可回顾作品，请先刷新推荐流';

	/// zh-CN: '暂无收藏作品（登录 Pixiv 账号后将同步云端收藏）'
	String get no_bookmarked_artworks_yet_cloud_bookmarks_sync_after_signing_in_to_pixiv => '暂无收藏作品（登录 Pixiv 账号后将同步云端收藏）';

	/// zh-CN: '暂无浏览历史'
	String get no_browse_history_yet => '暂无浏览历史';

	/// zh-CN: '暂无评论'
	String get no_comments_yet => '暂无评论';

	/// zh-CN: '暂无下载任务，可在作品卡片或详情页点击下载原图'
	String get no_download_tasks_yet_tap_download_original_on_an_artwork_card_or_detail_page => '暂无下载任务，可在作品卡片或详情页点击下载原图';

	/// zh-CN: '当前未装配外部扩展图源，可通过 Venire Unified 启动加载全部 Prisma 13 站。'
	String get no_external_extension_sources_loaded_launch_venire_unified_to_load_all_13_prisma_sites => '当前未装配外部扩展图源，可通过 Venire Unified 启动加载全部 Prisma 13 站。';

	/// zh-CN: '暂无关注画师记录'
	String get no_followed_artists_yet => '暂无关注画师记录';

	/// zh-CN: '暂无关注动态'
	String get no_following_feed_yet => '暂无关注动态';

	/// zh-CN: '暂无已留存作品，可在任意作品详情中点击「留存 Keep」'
	String get no_kept_artworks_yet_click_keep_on_any_artwork_detail => '暂无已留存作品，可在任意作品详情中点击「留存 Keep」';

	/// zh-CN: '收藏暂无本地缓存预览'
	String get no_local_cache_preview_for_bookmarks_yet => '收藏暂无本地缓存预览';

	/// zh-CN: '暂无本地标签池，可在搜索页输入种子标签创建'
	String get no_local_tag_pools_yet_enter_a_seed_tag_on_the_search_page_to_create_one => '暂无本地标签池，可在搜索页输入种子标签创建';

	/// zh-CN: '当前榜单暂无匹配作品'
	String get no_matching_artworks_in_this_ranking => '当前榜单暂无匹配作品';

	/// zh-CN: '暂无屏蔽标签'
	String get no_muted_tags_yet => '暂无屏蔽标签';

	/// zh-CN: '暂无小说推荐作品，可在推荐流切换「小说」透镜拉取'
	String get no_novel_recommendations_yet_switch_to_the_novel_lens_in_the_recommendation_feed => '暂无小说推荐作品，可在推荐流切换「小说」透镜拉取';

	/// zh-CN: '暂无系列章节'
	String get no_series_chapters_yet => '暂无系列章节';

	/// zh-CN: '未找到包含「${ph1}」的设置项'
	String no_settings_item_matching_searchquery_found({required Object ph1}) => '未找到包含「${ph1}」的设置项';

	/// zh-CN: '不启用特殊直连策略。'
	String get no_special_direct_policy_enabled => '不启用特殊直连策略。';

	/// zh-CN: '正常'
	String get normal => '正常';

	/// zh-CN: '未启用'
	String get not_enabled => '未启用';

	/// zh-CN: '未命中：${ph1}'
	String not_recognized_rec_rejectionreason({required Object ph1}) => '未命中：${ph1}';

	/// zh-CN: '未登录'
	String get not_signed_in => '未登录';

	/// zh-CN: '未登录访客'
	String get not_signed_in_guest => '未登录访客';

	/// zh-CN: '未登录 Pixiv 账号'
	String get not_signed_in_to_pixiv => '未登录 Pixiv 账号';

	/// zh-CN: '未登录 Pixiv 账号（当前浏览公开导览流）'
	String get not_signed_in_to_pixiv_browsing_the_public_tour_feed => '未登录 Pixiv 账号（当前浏览公开导览流）';

	/// zh-CN: '注意'
	String get note => '注意';

	/// zh-CN: '通知与脉搏中枢'
	String get notifications_pulse_hub => '通知与脉搏中枢';

	/// zh-CN: '通知与脉搏中枢配置'
	String get notifications_pulse_hub_config => '通知与脉搏中枢配置';

	/// zh-CN: '小说'
	String get novel => '小说';

	/// zh-CN: '未装配小说阅读器模块：${ph1}'
	String novel_reader_module_not_loaded_res_errormessage({required Object ph1}) => '未装配小说阅读器模块：${ph1}';

	/// zh-CN: '小说阅读器排版（独立回退）'
	String get novel_reader_typography_independent_fallback => '小说阅读器排版（独立回退）';

	/// zh-CN: '小说推荐流（${ph1}）'
	String novel_recommendation_feed_novels_length({required Object ph1}) => '小说推荐流（${ph1}）';

	/// zh-CN: '小说作品'
	String get novels => '小说作品';

	/// zh-CN: '小说 ${ph1}'
	String novels_novelcount({required Object ph1}) => '小说 ${ph1}';

	/// zh-CN: 'OAuth 登录成功，已激活账号'
	String get oauth_sign_in_succeeded_account_activated => 'OAuth 登录成功，已激活账号';

	/// zh-CN: '默认关闭。仅在直连 + 官方图片源不通时作为兜底兼容'
	String get off_by_default_fallback_only_when_direct_official_image_hosts_are_unreachable => '默认关闭。仅在直连 + 官方图片源不通时作为兜底兼容';

	/// zh-CN: '官方收藏标签与关注画师'
	String get official_favorite_tags_followed_artists => '官方收藏标签与关注画师';

	/// zh-CN: '官方图床 (i.pximg.net)'
	String get official_image_host_i_pximg_net => '官方图床 (i.pximg.net)';

	/// zh-CN: '官方原生 (i.pximg.net)'
	String get official_native_i_pximg_net => '官方原生 (i.pximg.net)';

	/// zh-CN: '按需标签池'
	String get on_demand_tag_pool => '按需标签池';

	/// zh-CN: '按需标签池小库（${ph1}）'
	String on_demand_tag_pool_library_controller_localpools_length({required Object ph1}) => '按需标签池小库（${ph1}）';

	/// zh-CN: '按需标签池小库（纯血 Kotlin 5 表倒排索引 · 绕开 Danbooru/Moebooru 标签上限）'
	String get on_demand_tag_pool_library_pure_kotlin_5_table_inverted_index_bypasses_danbooru_moebooru_tag_limits => '按需标签池小库（纯血 Kotlin 5 表倒排索引 · 绕开 Danbooru/Moebooru 标签上限）';

	/// zh-CN: '按需标签池订阅：${ph1} 个'
	String on_demand_tag_pool_subscriptions_controller_localpools_length({required Object ph1}) => '按需标签池订阅：${ph1} 个';

	/// zh-CN: '端侧已开'
	String get on_device_on => '端侧已开';

	/// zh-CN: '端侧翻译与双语对照样式'
	String get on_device_translation_bilingual_style => '端侧翻译与双语对照样式';

	/// zh-CN: '一键转存为纯血 Kotlin 本地标签池'
	String get one_click_save_as_a_pure_kotlin_local_tag_pool => '一键转存为纯血 Kotlin 本地标签池';

	/// zh-CN: '仅检查 DNS、API 与握手连通性'
	String get only_check_dns_api_and_handshake_connectivity => '仅检查 DNS、API 与握手连通性';

	/// zh-CN: '打开画师工作区'
	String get open_artist_workspace => '打开画师工作区';

	/// zh-CN: '在气泡中打开'
	String get open_in_bubble => '在气泡中打开';

	/// zh-CN: '打开收藏库'
	String get open_bookmark_library => '打开收藏库';

	/// zh-CN: '打开上下文菜单'
	String get open_context_menu => '打开上下文菜单';

	/// zh-CN: '打开主页'
	String get open_homepage => '打开主页';

	/// zh-CN: '在气泡打开回顾'
	String get open_review_in_bubble => '在气泡打开回顾';

	/// zh-CN: '原地打开回顾'
	String get open_review_in_place => '原地打开回顾';

	/// zh-CN: '原创'
	String get original => '原创';

	/// zh-CN: '导出时一并打包已下载的插画与漫画文件'
	String get package_downloaded_illustration_and_manga_files_on_export => '导出时一并打包已下载的插画与漫画文件';

	/// zh-CN: '将设置、小组件布局、预设、历史与数据打包为 zip'
	String get package_settings_widget_layout_presets_history_and_data_into_a_zip => '将设置、小组件布局、预设、历史与数据打包为 zip';

	/// zh-CN: '正在打包导出 ZIP...'
	String get packaging_export_zip => '正在打包导出 ZIP...';

	/// zh-CN: '页码数字按钮位置'
	String get page_number_button_position => '页码数字按钮位置';

	/// zh-CN: '分页'
	String get paged => '分页';

	/// zh-CN: '分页浏览'
	String get paged_browsing => '分页浏览';

	/// zh-CN: '通过'
	String get pass => '通过';

	/// zh-CN: '弹出到气泡'
	String get pop_out_to_bubble => '弹出到气泡';

	/// zh-CN: '密码 / 应用密码'
	String get password_app_password => '密码 / 应用密码';

	/// zh-CN: '密码 / 应用密码（已保存，留空不变）'
	String get password_app_password_saved_leave_blank_to_keep => '密码 / 应用密码（已保存，留空不变）';

	/// zh-CN: '粘贴 Pixiv Refresh Token 快速登录'
	String get paste_a_pixiv_refresh_token_for_quick_sign_in => '粘贴 Pixiv Refresh Token 快速登录';

	/// zh-CN: '从剪贴板粘贴'
	String get paste_from_clipboard => '从剪贴板粘贴';

	/// zh-CN: '粘贴浏览器回调 URL 或授权 code'
	String get paste_the_browser_callback_url_or_authorization_code => '粘贴浏览器回调 URL 或授权 code';

	/// zh-CN: '粘贴浏览器通过 Cloudflare 验证后的 Cookie'
	String get paste_the_cookie_after_passing_cloudflare_verification_in_the_browser => '粘贴浏览器通过 Cloudflare 验证后的 Cookie';

	/// zh-CN: '周期同步间隔'
	String get periodic_sync_interval => '周期同步间隔';

	/// zh-CN: '点选请求类型，切换 PiPixiv 的 ECH 或 Shaft 的 QUIC。'
	String get pick_a_request_type_to_switch_between_pipixiv_ech_and_shaft_quic => '点选请求类型，切换 PiPixiv 的 ECH 或 Shaft 的 QUIC。';

	/// zh-CN: 'PiPixiv / rhttp 路线 · 要求服务端接受加密握手。'
	String get pipixiv_rhttp_route_requires_the_server_to_accept_an_encrypted_handshake => 'PiPixiv / rhttp 路线 · 要求服务端接受加密握手。';

	/// zh-CN: 'Pixiv / Booru 发现 · 纯血 Kotlin 后端 · 三态侧栏与气泡工作区 · 便当详情 · 快速回顾'
	String get pixiv_booru_discovery_pure_kotlin_backend_tri_form_sidebar_bubble_workspace_bento_detail_quick_review => 'Pixiv / Booru 发现 · 纯血 Kotlin 后端 · 三态侧栏与气泡工作区 · 便当详情 · 快速回顾';

	/// zh-CN: 'pixiv.cat 镜像'
	String get pixiv_cat_mirror => 'pixiv.cat 镜像';

	/// zh-CN: 'Pixiv 多账号与登录管理'
	String get pixiv_multi_account_sign_in_management => 'Pixiv 多账号与登录管理';

	/// zh-CN: 'Pixiv 原生'
	String get pixiv_native => 'Pixiv 原生';

	/// zh-CN: 'pixiv.nl 镜像'
	String get pixiv_nl_mirror => 'pixiv.nl 镜像';

	/// zh-CN: '已生成 Pixiv OAuth 链接，请在浏览器完成登录后粘贴回调 URL 或 code'
	String get pixiv_oauth_link_generated_complete_sign_in_in_the_browser_and_paste_the_callback_url_or_code => '已生成 Pixiv OAuth 链接，请在浏览器完成登录后粘贴回调 URL 或 code';

	/// zh-CN: '已生成 Pixiv OAuth 链接，请在浏览器登录并粘贴回调 code'
	String get pixiv_oauth_link_generated_sign_in_in_the_browser_and_paste_the_callback_code => '已生成 Pixiv OAuth 链接，请在浏览器登录并粘贴回调 code';

	/// zh-CN: 'pixiv.re 镜像'
	String get pixiv_re_mirror => 'pixiv.re 镜像';

	/// zh-CN: 'Pixiv 传输策略、代理与诊断'
	String get pixiv_transfer_policy_proxy_diagnostics => 'Pixiv 传输策略、代理与诊断';

	/// zh-CN: 'Pixiv 用户'
	String get pixiv_user => 'Pixiv 用户';

	/// zh-CN: '端口 (Port)'
	String get port_port => '端口 (Port)';

	/// zh-CN: '位活跃'
	String get positions_active => '位活跃';

	/// zh-CN: '发表评论…'
	String get post_a_comment => '发表评论…';

	/// zh-CN: '发表评论并同步弹幕...'
	String get post_a_comment_and_sync_danmaku => '发表评论并同步弹幕...';

	/// zh-CN: '以云端为准'
	String get prefer_cloud => '以云端为准';

	/// zh-CN: '以本地为准'
	String get prefer_local => '以本地为准';

	/// zh-CN: 'Primary / Secondary / Tertiary 语义色块实时联动'
	String get primary_secondary_tertiary_semantic_swatches_update_live => 'Primary / Secondary / Tertiary 语义色块实时联动';

	/// zh-CN: 'Prisma 跨站聚合'
	String get prisma_cross_site_aggregation => 'Prisma 跨站聚合';

	/// zh-CN: 'Prisma 扩展站点与多图源适配（已继承 ${ph1} 站）'
	String prisma_extension_sites_multi_source_adapters_sources_length_sites_inherited({required Object ph1}) => 'Prisma 扩展站点与多图源适配（已继承 ${ph1} 站）';

	/// zh-CN: 'Prisma 继承站点结果（${ph1}）'
	String prisma_inherited_site_results_c_activeexternalworks_length({required Object ph1}) => 'Prisma 继承站点结果（${ph1}）';

	/// zh-CN: '悄悄关注'
	String get private_follow => '悄悄关注';

	/// zh-CN: '创建私有仓库失败：${ph1}'
	String private_repo_creation_failed_e({required Object ph1}) => '创建私有仓库失败：${ph1}';

	/// zh-CN: '依次探测 App API、Web API、图床握手与真实样本下载吞吐'
	String get probe_app_api_web_api_image_host_handshake_and_real_sample_download_throughput_in_order => '依次探测 App API、Web API、图床握手与真实样本下载吞吐';

	/// zh-CN: '探测失败'
	String get probe_failed => '探测失败';

	/// zh-CN: '正在通过 Venire 直连引擎与 Kotlin 后端探测链路'
	String get probing_the_link_via_the_venire_direct_engine_and_kotlin_backend => '正在通过 Venire 直连引擎与 Kotlin 后端探测链路';

	/// zh-CN: '协议回环'
	String get protocol_loopback => '协议回环';

	/// zh-CN: '代理主机 (Host)'
	String get proxy_host_host => '代理主机 (Host)';

	/// zh-CN: '代理与网络诊断'
	String get proxy_network_diagnostics => '代理与网络诊断';

	/// zh-CN: '代理 · ${ph1}'
	String proxy_proxydisplayname_effectiveproxytype({required Object ph1}) => '代理 · ${ph1}';

	/// zh-CN: 'Ptilo 暂不处理 ${ph1}'
	String ptilo_does_not_handle_request_runtimetype_yet({required Object ph1}) => 'Ptilo 暂不处理 ${ph1}';

	/// zh-CN: 'Ptilo / Shaft 设置 JSON 文件路径'
	String get ptilo_shaft_settings_json_file_path => 'Ptilo / Shaft 设置 JSON 文件路径';

	/// zh-CN: '白面鸮'
	String get ptilopsis => '白面鸮';

	/// zh-CN: '白面鸮画师'
	String get ptilopsis_artist => '白面鸮画师';

	/// zh-CN: '公开收藏'
	String get public_bookmark => '公开收藏';

	/// zh-CN: '公开关注'
	String get public_follow => '公开关注';

	/// zh-CN: '公开与私密关注画师管理'
	String get public_private_followed_artist_management => '公开与私密关注画师管理';

	/// zh-CN: '公开 · 私密管理'
	String get public_private_management => '公开 · 私密管理';

	/// zh-CN: '公开导览流（点击「我的」登录）'
	String get public_tour_feed_tap_me_to_sign_in => '公开导览流（点击「我的」登录）';

	/// zh-CN: '下拉切卡 (${ph1}%)'
	String pull_down_to_switch_card_pct({required Object ph1}) => '下拉切卡 (${ph1}%)';

	/// zh-CN: '纯血 Kotlin 5 表倒排索引'
	String get pure_kotlin_5_table_inverted_index => '纯血 Kotlin 5 表倒排索引';

	/// zh-CN: '纯血 Kotlin 后端直连已就绪（ADR-0011）'
	String get pure_kotlin_backend_direct_connection_ready_adr_0011 => '纯血 Kotlin 后端直连已就绪（ADR-0011）';

	/// zh-CN: '纯血 Kotlin/CMP 核心引擎 + Flutter MD3E 跨平台前端'
	String get pure_kotlin_cmp_core_engine_flutter_md3e_cross_platform_frontend => '纯血 Kotlin/CMP 核心引擎 + Flutter MD3E 跨平台前端';

	/// zh-CN: 'PxveAPI ${ph1}'
	String pxveapi_effectiveappproxy_isempty_off_on({required Object ph1}) => 'PxveAPI ${ph1}';

	/// zh-CN: '队列'
	String get queue => '队列';

	/// zh-CN: '队列任务 ${ph1} 项'
	String queue_tasks_activetasks({required Object ph1}) => '队列任务 ${ph1} 项';

	/// zh-CN: '快捷下载'
	String get quick_download => '快捷下载';

	/// zh-CN: '卡片右上角快捷下载按钮'
	String get quick_download_button_at_the_card_s_top_right => '卡片右上角快捷下载按钮';

	/// zh-CN: '快速回顾'
	String get quick_review => '快速回顾';

	/// zh-CN: '快速回顾批次与已读流控'
	String get quick_review_batch_read_flow_control => '快速回顾批次与已读流控';

	/// zh-CN: '快速回顾默认在悬浮气泡中打开'
	String get quick_review_opens_in_a_floating_bubble_by_default => '快速回顾默认在悬浮气泡中打开';

	/// zh-CN: '快速回顾 · ${ph1}/${ph2}'
	String quick_review_safeidx_1_widget_artworks_length({required Object ph1, required Object ph2}) => '快速回顾 · ${ph1}/${ph2}';

	/// zh-CN: 'R-18 精选频道（${ph1}）'
	String r_18_featured_channel_items_length({required Object ph1}) => 'R-18 精选频道（${ph1}）';

	/// zh-CN: '仅 R-18'
	String get r_18_only => '仅 R-18';

	/// zh-CN: 'R-18 专区'
	String get r18_channel => 'R-18 专区';

	/// zh-CN: '今日 R-18'
	String get r18_today => '今日 R-18';

	/// zh-CN: '本周 R-18'
	String get r18_week => '本周 R-18';

	/// zh-CN: '男性向 R-18'
	String get r18_male => '男性向 R-18';

	/// zh-CN: '女性向 R-18'
	String get r18_female => '女性向 R-18';

	/// zh-CN: 'R-18 专区加载失败'
	String get r18_load_failed => 'R-18 专区加载失败';

	/// zh-CN: '这个分区暂无作品'
	String get r18_empty => '这个分区暂无作品';

	/// zh-CN: '退出应用'
	String get confirm_exit_title => '退出应用';

	/// zh-CN: '确定要退出应用吗？'
	String get confirm_exit_message => '确定要退出应用吗？';

	/// zh-CN: '退出'
	String get confirm_exit_action => '退出';

	/// zh-CN: '返回退出前确认'
	String get confirm_exit_setting => '返回退出前确认';

	/// zh-CN: '在主页面按返回键时先询问是否退出。'
	String get confirm_exit_setting_description => '在主页面按返回键时先询问是否退出。';

	/// zh-CN: '雨夜'
	String get rainy_night => '雨夜';

	/// zh-CN: '排行榜'
	String get ranking => '排行榜';

	/// zh-CN: '分级过滤'
	String get rating_filter => '分级过滤';

	/// zh-CN: '重新拉取榜单'
	String get re_fetch_ranking => '重新拉取榜单';

	/// zh-CN: '重新录制'
	String get re_record => '重新录制';

	/// zh-CN: '重新测试'
	String get re_test => '重新测试';

	/// zh-CN: '直接读取本地 Ptilo / Shaft 设置 JSON 文件并写入 Kotlin 后端'
	String get read_a_local_ptilo_shaft_settings_json_file_directly_and_write_it_to_the_kotlin_backend => '直接读取本地 Ptilo / Shaft 设置 JSON 文件并写入 Kotlin 后端';

	/// zh-CN: '未装配阅读器模块：${ph1}'
	String reader_module_not_loaded_res_errormessage({required Object ph1}) => '未装配阅读器模块：${ph1}';

	/// zh-CN: '就绪'
	String get ready => '就绪';

	/// zh-CN: '实时主题色阶预览'
	String get real_time_theme_scale_preview => '实时主题色阶预览';

	/// zh-CN: '回弹中'
	String get rebounding => '回弹中';

	/// zh-CN: '识别命中：${ph1} (${ph2}) · 置信度 ${ph3}%'
	String recognized_rec_symbol_rec_displayname_confidence_rec_score_100_tostringasfixed_0({required Object ph1, required Object ph2, required Object ph3}) => '识别命中：${ph1} (${ph2}) · 置信度 ${ph3}%';

	/// zh-CN: '推荐批次历史（${ph1}）'
	String recommendation_batch_history_items_length({required Object ph1}) => '推荐批次历史（${ph1}）';

	/// zh-CN: '推荐池'
	String get recommendation_pool => '推荐池';

	/// zh-CN: '推荐内容'
	String get recommended => '推荐内容';

	/// zh-CN: '推荐'
	String get recommended_2 => '推荐';

	/// zh-CN: '推荐 ${ph1} · 榜单 ${ph2}'
	String recommended_controller_recommenditems_length_ranking_controller_rankingitems_length({required Object ph1, required Object ph2}) => '推荐 ${ph1} · 榜单 ${ph2}';

	/// zh-CN: '记录浏览足迹历史'
	String get record_browse_footprint_history => '记录浏览足迹历史';

	/// zh-CN: '减弱动态效果（Reduced Motion）'
	String get reduce_motion_reduced_motion => '减弱动态效果（Reduced Motion）';

	/// zh-CN: '刷新'
	String get refresh => '刷新';

	/// zh-CN: '刷新画师作品'
	String get refresh_artist_artworks => '刷新画师作品';

	/// zh-CN: '刷新关注动态'
	String get refresh_following_feed => '刷新关注动态';

	/// zh-CN: '刷新镜像'
	String get refresh_mirror => '刷新镜像';

	/// zh-CN: 'Refresh Token 登录成功，已刷新全部实时数据流'
	String get refresh_token_sign_in_succeeded_all_realtime_data_streams_refreshed => 'Refresh Token 登录成功，已刷新全部实时数据流';

	/// zh-CN: '相关推荐（${ph1}）'
	String related_related_length({required Object ph1}) => '相关推荐（${ph1}）';

	/// zh-CN: '松手展开多卡 (${ph1}%)'
	String release_to_expand_multi_card_pct({required Object ph1}) => '松手展开多卡 (${ph1}%)';

	/// zh-CN: '松手切换下一张 · 继续下拉展开'
	String get release_to_switch_to_the_next_keep_pulling_to_expand => '松手切换下一张 · 继续下拉展开';

	/// zh-CN: '记住瀑布流浏览进度与断点接力'
	String get remember_waterfall_browse_progress_and_checkpoint_relay => '记住瀑布流浏览进度与断点接力';

	/// zh-CN: '远端文件路径'
	String get remote_file_path => '远端文件路径';

	/// zh-CN: '取消收藏'
	String get remove_bookmark => '取消收藏';

	/// zh-CN: '移出本地留存 Keep'
	String get remove_from_local_keep => '移出本地留存 Keep';

	/// zh-CN: '移出稍后再看'
	String get remove_from_watch_later => '移出稍后再看';

	/// zh-CN: '仓库 (owner/repo)'
	String get repository_owner_repo => '仓库 (owner/repo)';

	/// zh-CN: '${ph1} · 小组件面板 ${ph2}'
	String res_message_widget_panels_res_widgetboardcount({required Object ph1, required Object ph2}) => '${ph1} · 小组件面板 ${ph2}';

	/// zh-CN: '重置'
	String get reset => '重置';

	/// zh-CN: '通过 Cloudflare / DNS.SB / AliDNS 解析官方域名，抵御污染'
	String get resolve_official_domains_via_cloudflare_dns_sb_alidns_against_pollution => '通过 Cloudflare / DNS.SB / AliDNS 解析官方域名，抵御污染';

	/// zh-CN: '从原版 Ptilo 或 Venire 导出的 zip 备份文件恢复全部设置与数据'
	String get restore_all_settings_and_data_from_a_zip_backup_exported_by_original_ptilo_or_venire => '从原版 Ptilo 或 Venire 导出的 zip 备份文件恢复全部设置与数据';

	/// zh-CN: '从 ZIP 恢复数据'
	String get restore_data_from_zip => '从 ZIP 恢复数据';

	/// zh-CN: '恢复默认'
	String get restore_defaults => '恢复默认';

	/// zh-CN: '恢复小组件布局 JSON'
	String get restore_widget_layout_json => '恢复小组件布局 JSON';

	/// zh-CN: '单独恢复小组件布局'
	String get restore_widget_layout_only => '单独恢复小组件布局';

	/// zh-CN: '仅恢复小组件'
	String get restore_widgets_only => '仅恢复小组件';

	/// zh-CN: '正在从 ZIP 恢复设置与元数据...'
	String get restoring_settings_and_metadata_from_zip => '正在从 ZIP 恢复设置与元数据...';

	/// zh-CN: '正在恢复小组件布局...'
	String get restoring_widget_layout => '正在恢复小组件布局...';

	/// zh-CN: '重试'
	String get retry => '重试';

	/// zh-CN: '重试加载图片'
	String get retry_loading_images => '重试加载图片';

	/// zh-CN: '复用 ${ph1} 账户'
	String reuse_the_sharedwebdav_sourcedisplayname_account({required Object ph1}) => '复用 ${ph1} 账户';

	/// zh-CN: '已复用 ${ph1} 的 WebDAV 账户（远端路径 ${ph2}），可点击「保存并测试」或「立即同步」'
	String reused_the_webdav_account_for_creds_sourcedisplayname_remote_path_webdavpathctrl_text_trim_tap_save_test_or_sync_now({required Object ph1, required Object ph2}) => '已复用 ${ph1} 的 WebDAV 账户（远端路径 ${ph2}），可点击「保存并测试」或「立即同步」';

	/// zh-CN: '回顾设置'
	String get review_settings => '回顾设置';

	/// zh-CN: '回顾当前关注动态'
	String get review_the_current_following_feed => '回顾当前关注动态';

	/// zh-CN: '已回顾 ${ph1}'
	String reviewed_historyindices_length({required Object ph1}) => '已回顾 ${ph1}';

	/// zh-CN: '居右'
	String get right => '居右';

	/// zh-CN: '右开漫画阅读方向（RTL）'
	String get right_open_manga_reading_direction_rtl => '右开漫画阅读方向（RTL）';

	/// zh-CN: '回滚'
	String get rollback => '回滚';

	/// zh-CN: '执行四维网络连通性与测速诊断'
	String get run_four_dimensional_connectivity_speed_diagnostics => '执行四维网络连通性与测速诊断';

	/// zh-CN: '正在执行云端双向同步…'
	String get running_cloud_two_way_sync => '正在执行云端双向同步…';

	/// zh-CN: '正在执行四维网络诊断...'
	String get running_four_dimensional_network_diagnostics => '正在执行四维网络诊断...';

	/// zh-CN: '正在执行双向同步...'
	String get running_two_way_sync => '正在执行双向同步...';

	/// zh-CN: '运行内核'
	String get runtime_engine => '运行内核';

	/// zh-CN: '12 维榜单与本地热度榜'
	String get s_12_dimension_rankings_local_popularity_ranking => '12 维榜单与本地热度榜';

	/// zh-CN: '导出'
	String get s_export => '导出';

	/// zh-CN: '导入'
	String get s_import => '导入';

	/// zh-CN: '切换'
	String get s_switch => '切换';

	/// zh-CN: 'AI 作品单独分目录保存'
	String get save_ai_artworks_in_a_separate_directory => 'AI 作品单独分目录保存';

	/// zh-CN: '保存 Cookie'
	String get save_cookie => '保存 Cookie';

	/// zh-CN: 'R-18 作品单独分目录保存'
	String get save_r_18_artworks_in_a_separate_directory => 'R-18 作品单独分目录保存';

	/// zh-CN: '保存并测试'
	String get save_test => '保存并测试';

	/// zh-CN: '保存至 Kotlin 后端'
	String get save_to_the_kotlin_backend => '保存至 Kotlin 后端';

	/// zh-CN: '正在保存并测试连接...'
	String get saving_and_testing_connection => '正在保存并测试连接...';

	/// zh-CN: '搜索'
	String get search => '搜索';

	/// zh-CN: '搜索画师名或 UID'
	String get search_artist_name_or_uid => '搜索画师名或 UID';

	/// zh-CN: '前往'
	String get search_go_to => '前往';

	/// zh-CN: '插画'
	String get search_media_illust => '插画';

	/// zh-CN: '动图'
	String get search_media_ugoira => '动图';

	/// zh-CN: '以图搜图 · ${ph1}'
	String search_by_image_artworktitle({required Object ph1}) => '以图搜图 · ${ph1}';

	/// zh-CN: '搜索结果（${ph1}）'
	String search_results_results_length({required Object ph1}) => '搜索结果（${ph1}）';

	/// zh-CN: '搜索设置（主题、画框、WebDAV、手势...）'
	String get search_settings_theme_frame_webdav_gestures => '搜索设置（主题、画框、WebDAV、手势...）';

	/// zh-CN: '搜索标签、标题、画师或布尔表达式（支持 ugoira 原生筛选）'
	String get search_tags_titles_artists_or_boolean_expressions_ugoira_native_filter_supported => '搜索标签、标题、画师或布尔表达式（支持 ugoira 原生筛选）';

	/// zh-CN: 'Search V3 与本地镜像高级筛选'
	String get search_v3_local_mirror_advanced_filters => 'Search V3 与本地镜像高级筛选';

	/// zh-CN: '${ph1}完整高级字段'
	String section_title_full_advanced_fields({required Object ph1}) => '${ph1}完整高级字段';

	/// zh-CN: '安全 DNS ${ph1}'
	String secure_dns_effectivesecuredns_on_off({required Object ph1}) => '安全 DNS ${ph1}';

	/// zh-CN: '种子: ${ph1} · 状态: ${ph2} · 已采 ${ph3} 件'
	String seed_pool_seedquery_status_pool_status_collected_pool_artworkcount({required Object ph1, required Object ph2, required Object ph3}) => '种子: ${ph1} · 状态: ${ph2} · 已采 ${ph3} 件';

	/// zh-CN: '发送'
	String get send => '发送';

	/// zh-CN: '系列'
	String get series => '系列';

	/// zh-CN: '系列：${ph1}'
	String series_item_seriestitle({required Object ph1}) => '系列：${ph1}';

	/// zh-CN: '设置'
	String get settings => '设置';

	/// zh-CN: ' · 设置已导入，但账号恢复失败（${ph1}）'
	String settings_imported_but_account_restore_failed_loginerr({required Object ph1}) => ' · 设置已导入，但账号恢复失败（${ph1}）';

	/// zh-CN: 'Shaft 完整直连测试'
	String get shaft_full_direct_test => 'Shaft 完整直连测试';

	/// zh-CN: 'Shaft 路线 · 优先尝试 HTTP/3，不可用时回退。'
	String get shaft_route_prefers_http_3_and_falls_back_when_unavailable => 'Shaft 路线 · 优先尝试 HTTP/3，不可用时回退。';

	/// zh-CN: '${ph1} · 共用凭据但自动隔离远端路径（/Ptilo/ptilo-sync.json）'
	String sharedwebdav_host_shared_credentials_with_isolated_remote_path_ptilo_ptilo_sync_json({required Object ph1}) => '${ph1} · 共用凭据但自动隔离远端路径（/Ptilo/ptilo-sync.json）';

	/// zh-CN: '与桌面端 / CLI 共用多账号登录态（${ph1}）'
	String shares_multi_account_sign_in_with_desktop_cli_controller_client_transport_transportname({required Object ph1}) => '与桌面端 / CLI 共用多账号登录态（${ph1}）';

	/// zh-CN: '过盾 Cookie 同步 · ${ph1}'
	String shield_passing_cookie_sync_sitename({required Object ph1}) => '过盾 Cookie 同步 · ${ph1}';

	/// zh-CN: '显示画师名称'
	String get show_artist_name => '显示画师名称';

	/// zh-CN: '显示作品标题'
	String get show_artwork_title => '显示作品标题';

	/// zh-CN: '显示分组标签与文字标题'
	String get show_group_labels_and_text_titles => '显示分组标签与文字标题';

	/// zh-CN: '在发现页中显示 R-18 频道'
	String get show_the_r_18_channel_on_the_discover_page => '在发现页中显示 R-18 频道';

	/// zh-CN: '登录失败：${ph1}'
	String sign_in_failed_err({required Object ph1}) => '登录失败：${ph1}';

	/// zh-CN: '立即登录'
	String get sign_in_now => '立即登录';

	/// zh-CN: '登录新 Pixiv 账号（纯血 Kotlin AuthUseCases）'
	String get sign_in_to_a_new_pixiv_account_pure_kotlin_authusecases => '登录新 Pixiv 账号（纯血 Kotlin AuthUseCases）';

	/// zh-CN: '登录 Pixiv 后即可在同一时间线查看关注画师的插画与小说更新。'
	String get sign_in_to_pixiv_to_see_followed_artists_illustration_and_novel_updates_in_one_timeline => '登录 Pixiv 后即可在同一时间线查看关注画师的插画与小说更新。';

	/// zh-CN: '登录后查看关注动态'
	String get sign_in_to_view_the_following_feed => '登录后查看关注动态';

	/// zh-CN: '已登录'
	String get signed_in => '已登录';

	/// zh-CN: '每次静默自动恢复上次阅读进度'
	String get silently_restore_the_last_reading_progress_each_time => '每次静默自动恢复上次阅读进度';

	/// zh-CN: '简体中文'
	String get simplified_chinese => '简体中文';

	/// zh-CN: '单笔手势命令（纯血 Kotlin `:gesture-engine:core`）'
	String get single_stroke_gesture_command_pure_kotlin_gesture_engine_core => '单笔手势命令（纯血 Kotlin `:gesture-engine:core`）';

	/// zh-CN: '站点 Base URL'
	String get site_base_url => '站点 Base URL';

	/// zh-CN: '全站实时投稿流 · ${ph1} 张'
	String site_wide_realtime_submission_feed_newworks_length({required Object ph1}) => '全站实时投稿流 · ${ph1} 张';

	/// zh-CN: '跳过图片下载'
	String get skip_image_download => '跳过图片下载';

	/// zh-CN: '智能排序'
	String get smart_sort => '智能排序';

	/// zh-CN: '智能三路合并'
	String get smart_three_way_merge => '智能三路合并';

	/// zh-CN: 'SOCKS5 代理'
	String get socks5_proxy => 'SOCKS5 代理';

	/// zh-CN: '部分链路异常'
	String get some_links_abnormal => '部分链路异常';

	/// zh-CN: '部分探测项返回异常，请展开下方卡片查看详情'
	String get some_probe_items_returned_abnormal_results_expand_the_cards_below_for_details => '部分探测项返回异常，请展开下方卡片查看详情';

	/// zh-CN: '图源搜索入口与历史可见性'
	String get source_search_entry_history_visibility => '图源搜索入口与历史可见性';

	/// zh-CN: '${ph1}导入失败：${ph2}'
	String sourcelabel_import_failed_e({required Object ph1, required Object ph2}) => '${ph1}导入失败：${ph2}';

	/// zh-CN: '空间堆叠浏览、双阈值展开与物理参数设置'
	String get spatial_stacked_browsing_dual_threshold_expand_and_physics_parameters => '空间堆叠浏览、双阈值展开与物理参数设置';

	/// zh-CN: '特辑 Pixivision'
	String get special_pixivision => '特辑 Pixivision';

	/// zh-CN: '展开栈阈值'
	String get stack_expand_threshold => '展开栈阈值';

	/// zh-CN: '卡堆态'
	String get stack_state => '卡堆态';

	/// zh-CN: '标准对比度'
	String get standard_contrast => '标准对比度';

	/// zh-CN: '标准流'
	String get standard_feed => '标准流';

	/// zh-CN: '开始'
	String get start => '开始';

	/// zh-CN: '开始一批快速回顾'
	String get start_a_quick_review_batch => '开始一批快速回顾';

	/// zh-CN: '开始导入'
	String get start_import => '开始导入';

	/// zh-CN: '开始恢复'
	String get start_restore => '开始恢复';

	/// zh-CN: '开始回顾'
	String get start_review => '开始回顾';

	/// zh-CN: '开始测试'
	String get start_test => '开始测试';

	/// zh-CN: '逐级回退上一层气泡'
	String get step_back_to_the_previous_bubble => '逐级回退上一层气泡';

	/// zh-CN: '订阅中心与关注画师导出'
	String get subscription_center_followed_artist_export => '订阅中心与关注画师导出';

	/// zh-CN: '支持方法 ${ph1} 项'
	String supported_methods_cap_supportedmethods_length_0({required Object ph1}) => '支持方法 ${ph1} 项';

	/// zh-CN: '支持与原版 Ptilo `ptilo_settings_v2` 及 Shaft JSON 完整双向互导。'
	String get supports_full_two_way_interop_with_original_ptilo_ptilo_settings_v2_and_shaft_json => '支持与原版 Ptilo `ptilo_settings_v2` 及 Shaft JSON 完整双向互导。';

	/// zh-CN: '支持定时双向同步（变更防抖自动推送）'
	String get supports_scheduled_two_way_sync_debounced_auto_push_on_change => '支持定时双向同步（变更防抖自动推送）';

	/// zh-CN: '切换账号'
	String get switch_account => '切换账号';

	/// zh-CN: '在聚合壳内切换 Rossi / Ptilo（macOS 也支持 ⌘1 / ⌘2）'
	String get switch_rossi_ptilo_inside_the_unified_shell_1_2_on_macos_too => '在聚合壳内切换 Rossi / Ptilo（macOS 也支持 ⌘1 / ⌘2）';

	/// zh-CN: '切换为${ph1}'
	String switch_to_label({required Object ph1}) => '切换为${ph1}';

	/// zh-CN: '切换中'
	String get switching => '切换中';

	/// zh-CN: '同步与备份'
	String get sync_backup => '同步与备份';

	/// zh-CN: '同步配置'
	String get sync_config => '同步配置';

	/// zh-CN: '同步控制快速回顾页批次大小与自动前进策略'
	String get sync_controls_for_quick_review_batch_size_and_auto_advance_policy => '同步控制快速回顾页批次大小与自动前进策略';

	/// zh-CN: '同步失败：${ph1}'
	String sync_failed_e({required Object ph1}) => '同步失败：${ph1}';

	/// zh-CN: '同步文件路径'
	String get sync_file_path => '同步文件路径';

	/// zh-CN: '立即同步'
	String get sync_now => '立即同步';

	/// zh-CN: '同步服务'
	String get sync_service => '同步服务';

	/// zh-CN: '同步中...'
	String get syncing => '同步中...';

	/// zh-CN: '系统配色应用到整个 Venire；不支持取色时使用苔青绿'
	String get system_colors_apply_across_venire_moss_green_is_used_when_color_extraction_is_unsupported => '系统配色应用到整个 Venire；不支持取色时使用苔青绿';

	/// zh-CN: '系统 VPN 或 TUN 仍可能转发流量，请结合设备路由判断。'
	String get system_vpn_or_tun_may_still_forward_traffic_judge_together_with_device_routing => '系统 VPN 或 TUN 仍可能转发流量，请结合设备路由判断。';

	/// zh-CN: '标签屏蔽规则（直连 Kotlin `mute.tag.add / remove`）'
	String get tag_mute_rules_direct_kotlin_mute_tag_add_remove => '标签屏蔽规则（直连 Kotlin `mute.tag.add / remove`）';

	/// zh-CN: '标签池 · ${ph1}'
	String tag_pool_seed({required Object ph1}) => '标签池 · ${ph1}';

	/// zh-CN: '标签池 · ${ph1} · ${ph2}'
	String tag_pool_srcid_seed({required Object ph1, required Object ph2}) => '标签池 · ${ph1} · ${ph2}';

	/// zh-CN: '标签工作台（收藏标签 / 屏蔽规则）'
	String get tag_workbench_favorite_tags_mute_rules => '标签工作台（收藏标签 / 屏蔽规则）';

	/// zh-CN: '标签'
	String get tags => '标签';

	/// zh-CN: '标签、画师与作品'
	String get tags_artists_artworks => '标签、画师与作品';

	/// zh-CN: '立即生效并同步持久化至 Kotlin PtiloSettings'
	String get takes_effect_immediately_and_persists_to_kotlin_ptilosettings_in_sync => '立即生效并同步持久化至 Kotlin PtiloSettings';

	/// zh-CN: '点「回顾设置」可调整内容类型、来源与每批作品数。'
	String get tap_review_settings_to_adjust_content_type_source_and_artworks_per_batch => '点「回顾设置」可调整内容类型、来源与每批作品数。';

	/// zh-CN: '${ph1} · 连接方式'
	String target_displayname_connection_method({required Object ph1}) => '${ph1} · 连接方式';

	/// zh-CN: '测试作品 API'
	String get test_artwork_api => '测试作品 API';

	/// zh-CN: '测试失败 · ${ph1}'
	String test_failed_e({required Object ph1}) => '测试失败 · ${ph1}';

	/// zh-CN: '测试 ○ 手势识别'
	String get test_gesture_recognition => '测试 ○ 手势识别';

	/// zh-CN: '使用官方地址、直连与安全 DNS 测试'
	String get test_with_official_addresses_direct_connection_and_secure_dns => '使用官方地址、直连与安全 DNS 测试';

	/// zh-CN: '测试中…'
	String get testing => '测试中…';

	/// zh-CN: '当前 Android 宿主未注册 org.venire.ptilo/bridge 通道'
	String get the_current_android_host_has_not_registered_the_org_venire_ptilo_bridge_channel => '当前 Android 宿主未注册 org.venire.ptilo/bridge 通道';

	/// zh-CN: 'JSON 根节点必须是对象（Map）'
	String get the_json_root_node_must_be_an_object_map => 'JSON 根节点必须是对象（Map）';

	/// zh-CN: '光影层次太绝了！'
	String get the_lighting_is_stunning => '光影层次太绝了！';

	/// zh-CN: 'R-18 频道当前处于隐藏状态'
	String get the_r_18_channel_is_currently_hidden => 'R-18 频道当前处于隐藏状态';

	/// zh-CN: '稍后再看列表为空'
	String get the_watch_later_list_is_empty => '稍后再看列表为空';

	/// zh-CN: '主题配色'
	String get theme_colors => '主题配色';

	/// zh-CN: '第三种气泡（特殊界面）与返回手势'
	String get third_bubble_special_surface_back_gesture => '第三种气泡（特殊界面）与返回手势';

	/// zh-CN: '该作品尚未取到原图地址，暂时无法打开阅读器'
	String get this_artwork_has_no_original_image_url_yet_the_reader_cannot_be_opened => '该作品尚未取到原图地址，暂时无法打开阅读器';

	/// zh-CN: '会退出当前批次视图，已读记录与历史批次仍会保留。'
	String get this_exits_the_current_batch_view_read_records_and_history_batches_are_kept => '会退出当前批次视图，已读记录与历史批次仍会保留。';

	/// zh-CN: '该小说尚未加载正文，暂时无法移交小说阅读器'
	String get this_novel_has_not_loaded_its_body_text_the_novel_reader_cannot_be_handed_off_yet => '该小说尚未加载正文，暂时无法移交小说阅读器';

	/// zh-CN: '此请求暂不支持 ECH。'
	String get this_request_does_not_support_ech_yet => '此请求暂不支持 ECH。';

	/// zh-CN: '此回顾沿用当前浏览来源；可在「回顾设置」调整每批数量和已读过滤。'
	String get this_review_follows_the_current_browse_source_adjust_batch_size_and_read_filter_in_review_settings => '此回顾沿用当前浏览来源；可在「回顾设置」调整每批数量和已读过滤。';

	/// zh-CN: '显示缩略图数量：${ph1}'
	String thumbnails_shown_visiblecount({required Object ph1}) => '显示缩略图数量：${ph1}';

	/// zh-CN: '${ph1} 秒'
	String timeoutsec_s({required Object ph1}) => '${ph1} 秒';

	/// zh-CN: '今日排行榜'
	String get today_s_ranking => '今日排行榜';

	/// zh-CN: 'Token 登录'
	String get token_sign_in => 'Token 登录';

	/// zh-CN: '翻译与 AI'
	String get translation_ai => '翻译与 AI';

	/// zh-CN: '实时被大量收藏的人气作品 · ${ph1} 张'
	String trending_artworks_bookmarked_in_real_time_hotworks_length({required Object ph1}) => '实时被大量收藏的人气作品 · ${ph1} 张';

	/// zh-CN: '热度标签'
	String get trending_tags => '热度标签';

	/// zh-CN: '桌面端右键拖动触发，短按透传右键菜单；移动端单指/双指可配'
	String get triggered_by_right_drag_on_desktop_short_press_passes_through_the_context_menu_single_double_finger_configurable_on_mobile => '桌面端右键拖动触发，短按透传右键菜单；移动端单指/双指可配';

	/// zh-CN: 'UID ${ph1} · 已载入 ${ph2} 件作品'
	String uid_entry_key_loaded_entry_value_2_artworks({required Object ph1, required Object ph2}) => 'UID ${ph1} · 已载入 ${ph2} 件作品';

	/// zh-CN: '超密'
	String get ultra_dense => '超密';

	/// zh-CN: '无法生成 PKCE 登录链接'
	String get unable_to_generate_the_pkce_sign_in_link => '无法生成 PKCE 登录链接';

	/// zh-CN: '撤销上一次切卡'
	String get undo_last_card_switch => '撤销上一次切卡';

	/// zh-CN: '统一搜索 V3 · 按需标签池小库'
	String get unified_search_v3_on_demand_tag_pool_library => '统一搜索 V3 · 按需标签池小库';

	/// zh-CN: '未知作者'
	String get unknown_author => '未知作者';

	/// zh-CN: '不限数量'
	String get unlimited => '不限数量';

	/// zh-CN: '最多 ${ph1} 件'
	String up_to_controller_preferences_batchsize({required Object ph1}) => '最多 ${ph1} 件';

	/// zh-CN: '用户名'
	String get username => '用户名';

	/// zh-CN: '用户名 / Login'
	String get username_login => '用户名 / Login';

	/// zh-CN: '当前未装配 Fushi 模块时使用 Ptilo 本地回退配置'
	String get uses_the_ptilo_local_fallback_config_when_the_fushi_module_is_not_loaded => '当前未装配 Fushi 模块时使用 Ptilo 本地回退配置';

	/// zh-CN: '当前未装配 Rossi 模块时使用 Ptilo 本地回退配置'
	String get uses_the_ptilo_local_fallback_config_when_the_rossi_module_is_not_loaded => '当前未装配 Rossi 模块时使用 Ptilo 本地回退配置';

	/// zh-CN: 'V3 阅读器'
	String get v3_reader => 'V3 阅读器';

	/// zh-CN: 'Venire 工作区切换'
	String get venire_workspace_switch => 'Venire 工作区切换';

	/// zh-CN: '走系统 DNS / 代理路由'
	String get via_system_dns_proxy_routing => '走系统 DNS / 代理路由';

	/// zh-CN: '查看详情'
	String get view_details => '查看详情';

	/// zh-CN: '查看更多 >'
	String get view_more => '查看更多 >';

	/// zh-CN: '稍后再看'
	String get watch_later => '稍后再看';

	/// zh-CN: '稍后再看 (${ph1})'
	String watch_later_c_watchlateritems_length({required Object ph1}) => '稍后再看 (${ph1})';

	/// zh-CN: '稍后再看共 ${ph1} 项'
	String watch_later_c_watchlateritems_length_2({required Object ph1}) => '稍后再看共 ${ph1} 项';

	/// zh-CN: '瀑布流'
	String get waterfall => '瀑布流';

	/// zh-CN: '瀑布流列密度偏移'
	String get waterfall_column_density_offset => '瀑布流列密度偏移';

	/// zh-CN: '瀑布流布局与卡片外观（1:1 复刻原版长按密度面板）'
	String get waterfall_layout_card_appearance_1_1_replica_of_the_original_long_press_density_panel => '瀑布流布局与卡片外观（1:1 复刻原版长按密度面板）';

	/// zh-CN: '瀑布流多图轮播（Espresso Carousel）'
	String get waterfall_multi_image_carousel_espresso_carousel => '瀑布流多图轮播（Espresso Carousel）';

	/// zh-CN: 'WebDAV 服务器地址（如 https://dav.jianguoyun.com/dav/）'
	String get webdav_server_address_e_g_https_dav_jianguoyun_com_dav => 'WebDAV 服务器地址（如 https://dav.jianguoyun.com/dav/）';

	/// zh-CN: '${ph1} · 进度 ${ph2}%'
	String widget_authorname_progress_progress_100_round({required Object ph1, required Object ph2}) => '${ph1} · 进度 ${ph2}%';

	/// zh-CN: '${ph1} + Kotlin 图床'
	String widget_controller_directnetworkconfig_mode_label_kotlin_image_host({required Object ph1}) => '${ph1} + Kotlin 图床';

	/// zh-CN: '小组件布局或完整设置 JSON 文件路径'
	String get widget_layout_or_full_settings_json_file_path => '小组件布局或完整设置 JSON 文件路径';

	/// zh-CN: '小组件布局恢复失败：${ph1}'
	String widget_layout_restore_failed_e({required Object ph1}) => '小组件布局恢复失败：${ph1}';

	/// zh-CN: '${ph1}完整高级字段'
	String widget_section_title_full_advanced_fields({required Object ph1}) => '${ph1}完整高级字段';

	/// zh-CN: '${ph1}（${ph2} 项全量字段）'
	String widget_title_widget_fields_length_full_fields({required Object ph1, required Object ph2}) => '${ph1}（${ph2} 项全量字段）';

	/// zh-CN: ' · ${ph1} 话'
	String work_chapters_length_chapters({required Object ph1}) => ' · ${ph1} 话';

	/// zh-CN: '将当前账号 Token 写入备份，换设备导入后可免登录恢复'
	String get write_the_current_account_token_into_the_backup_so_it_can_be_restored_on_another_device_without_sign_in => '将当前账号 Token 写入备份，换设备导入后可免登录恢复';

	/// zh-CN: '同步写入 Kotlin `download.concurrent` 与分类规则'
	String get writes_to_kotlin_download_concurrent_and_routing_rules_in_sync => '同步写入 Kotlin `download.concurrent` 与分类规则';

	/// zh-CN: '同步写入 Kotlin `ui.language`'
	String get writes_to_kotlin_ui_language_in_sync => '同步写入 Kotlin `ui.language`';

	/// zh-CN: '通过 venire_source_contracts 零耦合继承，所有请求统一走免代理直连通道'
	String get zero_coupling_inheritance_via_venire_source_contracts_all_requests_go_through_the_proxy_free_direct_channel => '通过 venire_source_contracts 零耦合继承，所有请求统一走免代理直连通道';

	/// zh-CN: '已导出 ZIP 备份（含 ${ph1} 个小组件面板）：${ph2}'
	String zip_backup_exported_with_res_widgetboardcount_widget_panels_res_path({required Object ph1, required Object ph2}) => '已导出 ZIP 备份（含 ${ph1} 个小组件面板）：${ph2}';

	/// zh-CN: 'ZIP 恢复失败：${ph1}'
	String zip_restore_failed_e({required Object ph1}) => 'ZIP 恢复失败：${ph1}';

	/// zh-CN: '推荐'
	String get tab_recommend => '推荐';

	/// zh-CN: '发现'
	String get tab_discover => '发现';

	/// zh-CN: '榜单'
	String get tab_ranking => '榜单';

	/// zh-CN: '动态'
	String get tab_following => '动态';

	/// zh-CN: '搜索'
	String get tab_search => '搜索';

	/// zh-CN: '收藏'
	String get tab_library => '收藏';

	/// zh-CN: '回顾'
	String get tab_review => '回顾';

	/// zh-CN: '数据'
	String get tab_data => '数据';

	/// zh-CN: '我的'
	String get tab_me => '我的';

	/// zh-CN: '下载'
	String get tab_downloads => '下载';

	/// zh-CN: '设置'
	String get tab_settings => '设置';

	/// zh-CN: '浏览器'
	String get tab_browser => '浏览器';

	/// zh-CN: '网络与直连'
	String get network_direct_2 => '网络与直连';

	/// zh-CN: '免代理直连、ECH/QUIC、DoH、图床镜像与网络诊断'
	String get proxy_free_direct_ech_quic_doh_image_host_mirrors_and_network_diagnostics => '免代理直连、ECH/QUIC、DoH、图床镜像与网络诊断';

	/// zh-CN: '多图源与 Booru'
	String get multi_source_booru_2 => '多图源与 Booru';

	/// zh-CN: 'Danbooru / Gelbooru / Moebooru / e621 / Prisma 站点适配与黑名单'
	String get danbooru_gelbooru_moebooru_e621_prisma_site_adapters_and_blacklists => 'Danbooru / Gelbooru / Moebooru / e621 / Prisma 站点适配与黑名单';

	/// zh-CN: '主题与配色'
	String get theme_colors_2 => '主题与配色';

	/// zh-CN: '实时主题预览、6 套色板预设、AMOLED 纯黑与对比度'
	String get real_time_theme_preview_6_palette_presets_amoled_pure_black_and_contrast => '实时主题预览、6 套色板预设、AMOLED 纯黑与对比度';

	/// zh-CN: '外观与详情'
	String get appearance_details_2 => '外观与详情';

	/// zh-CN: '界面语言、作品详情展开方式、多图缩略图底栏与弹幕样式'
	String get interface_language_artwork_detail_expansion_multi_image_thumbnail_bar_and_danmaku_style => '界面语言、作品详情展开方式、多图缩略图底栏与弹幕样式';

	/// zh-CN: '导航与气泡'
	String get navigation_bubbles_2 => '导航与气泡';

	/// zh-CN: '三形态侧栏、Dock 布局、顶栏策略、第三种气泡与返回手势'
	String get three_form_sidebar_dock_layout_top_bar_policy_third_bubble_and_back_gesture => '三形态侧栏、Dock 布局、顶栏策略、第三种气泡与返回手势';

	/// zh-CN: '通知与脉搏中枢'
	String get notifications_pulse_hub_2 => '通知与脉搏中枢';

	/// zh-CN: '桌面侧栏中部通知、移动端顶栏微胶囊、轮播间隔与启用组件'
	String get desktop_sidebar_middle_notifications_mobile_top_bar_micro_capsules_carousel_interval_and_enabled_components => '桌面侧栏中部通知、移动端顶栏微胶囊、轮播间隔与启用组件';

	/// zh-CN: '画框与卡片'
	String get frame_cards_2 => '画框与卡片';

	/// zh-CN: '画框比例、信息叠层、密度、多图轮播与推荐画师配置'
	String get frame_ratio_info_overlay_density_multi_image_carousel_and_recommended_artist_config => '画框比例、信息叠层、密度、多图轮播与推荐画师配置';

	/// zh-CN: '阅读器与操作'
	String get reader_controls => '阅读器与操作';

	/// zh-CN: '多图查看引擎、阅读方向、操作绑定与小说阅读器排版'
	String get multi_image_viewer_engine_reading_direction_action_bindings_and_novel_reader_typography => '多图查看引擎、阅读方向、操作绑定与小说阅读器排版';

	/// zh-CN: '浏览与过滤'
	String get browse_filter_2 => '浏览与过滤';

	/// zh-CN: '足迹历史、私密收藏、已收藏过滤、瀑布流断点记忆与小说评论过滤'
	String get footprint_history_private_bookmarks_bookmarked_filter_waterfall_checkpoint_memory_and_novel_comment_filter => '足迹历史、私密收藏、已收藏过滤、瀑布流断点记忆与小说评论过滤';

	/// zh-CN: '快速回顾'
	String get quick_review_2 => '快速回顾';

	/// zh-CN: '浏览布局、作品来源、未读过滤、批次数量与已读记录重置'
	String get browse_layout_artwork_source_unread_filter_batch_size_and_read_record_reset => '浏览布局、作品来源、未读过滤、批次数量与已读记录重置';

	/// zh-CN: '卡片栈回顾'
	String get card_stack_review_2 => '卡片栈回顾';

	/// zh-CN: '卡片栈空间回顾开关、双阈值展开与弹簧物理阻尼参数'
	String get card_stack_spatial_review_switch_dual_threshold_expand_and_spring_damping_parameters => '卡片栈空间回顾开关、双阈值展开与弹簧物理阻尼参数';

	/// zh-CN: '手势命令'
	String get gesture_commands_2 => '手势命令';

	/// zh-CN: '纯血 Kotlin 单笔轨迹手势、右键无冲突触发、实时测试与绑定'
	String get pure_kotlin_single_stroke_trajectory_gestures_conflict_free_right_click_trigger_real_time_test_and_binding => '纯血 Kotlin 单笔轨迹手势、右键无冲突触发、实时测试与绑定';

	/// zh-CN: '翻译与 AI'
	String get translation_ai_2 => '翻译与 AI';

	/// zh-CN: '端侧/云端翻译引擎、直接替换/对照风格与 AI 标签识别规则'
	String get on_device_cloud_translation_engine_replace_compare_style_and_ai_tag_recognition_rules => '端侧/云端翻译引擎、直接替换/对照风格与 AI 标签识别规则';

	/// zh-CN: '收藏与屏蔽'
	String get bookmarks_mutes_2 => '收藏与屏蔽';

	/// zh-CN: '收藏标签、关注画师、屏蔽标签/画师/作品规则管理'
	String get favorite_tags_followed_artists_muted_tag_artist_artwork_rule_management => '收藏标签、关注画师、屏蔽标签/画师/作品规则管理';

	/// zh-CN: '同步与备份'
	String get sync_backup_2 => '同步与备份';

	/// zh-CN: 'WebDAV / GitHub 仓库云同步、JSON 导出与导入恢复'
	String get webdav_github_repo_cloud_sync_json_export_and_import_restore => 'WebDAV / GitHub 仓库云同步、JSON 导出与导入恢复';

	/// zh-CN: '下载配置'
	String get download_config_2 => '下载配置';

	/// zh-CN: '下载目录、命名模板可逆迁移、并发线程、动图格式与分类分流'
	String get download_directory_naming_template_reversible_migration_concurrent_threads_animated_format_and_category_routing => '下载目录、命名模板可逆迁移、并发线程、动图格式与分类分流';

	/// zh-CN: '关于 Ptilo'
	String get about_ptilo_2 => '关于 Ptilo';

	/// zh-CN: '版本号、Venire 工作区切换、致谢与 GPL-3.0 开源协议'
	String get version_venire_workspace_switch_credits_and_gpl_3_0_license => '版本号、Venire 工作区切换、致谢与 GPL-3.0 开源协议';

	/// zh-CN: 'App API'
	String get net_target_app_api => 'App API';

	/// zh-CN: 'OAuth'
	String get net_target_oauth => 'OAuth';

	/// zh-CN: 'Web API'
	String get net_target_web => 'Web API';

	/// zh-CN: '图片'
	String get net_target_image => '图片';

	/// zh-CN: '作品详情、推荐和收藏等 Pixiv 应用请求'
	String get net_purpose_app_api => '作品详情、推荐和收藏等 Pixiv 应用请求';

	/// zh-CN: '登录后的令牌交换与刷新'
	String get net_purpose_oauth => '登录后的令牌交换与刷新';

	/// zh-CN: '使用 Pixiv 网页接口的请求'
	String get net_purpose_web => '使用 Pixiv 网页接口的请求';

	/// zh-CN: '缩略图与原图的下载请求'
	String get net_purpose_image => '缩略图与原图的下载请求';

	/// zh-CN: '自动选择'
	String get net_mode_auto => '自动选择';

	/// zh-CN: 'ECH 加密连接'
	String get net_mode_enhanced => 'ECH 加密连接';

	/// zh-CN: 'HTTP/3 / QUIC'
	String get net_mode_quic => 'HTTP/3 / QUIC';

	/// zh-CN: '兼容直连'
	String get net_mode_compatible => '兼容直连';

	/// zh-CN: '标准 HTTPS'
	String get net_mode_standard => '标准 HTTPS';

	/// zh-CN: 'PiPixiv 路线 · 要求服务端接受加密握手。'
	String get net_summary_enhanced => 'PiPixiv 路线 · 要求服务端接受加密握手。';

	/// zh-CN: 'Shaft 路线 · 优先尝试 HTTP/3，不可用时回退。'
	String get net_summary_quic => 'Shaft 路线 · 优先尝试 HTTP/3，不可用时回退。';

	/// zh-CN: '通过自定义 DNS 直连，仍验证 HTTPS 证书。'
	String get net_summary_compatible => '通过自定义 DNS 直连，仍验证 HTTPS 证书。';

	/// zh-CN: '不启用特殊直连策略。'
	String get net_summary_standard => '不启用特殊直连策略。';

	/// zh-CN: '外部站点网络策略'
	String get site_network_title => '外部站点网络策略';

	/// zh-CN: '为 Ptilo Rust 外站请求分别设置连接方式、DNS 和代理。Pixiv 的 API、网页与图片策略仍由上方目标设置控制。'
	String get site_network_description => '为 Ptilo Rust 外站请求分别设置连接方式、DNS 和代理。Pixiv 的 API、网页与图片策略仍由上方目标设置控制。';

	/// zh-CN: '当前没有已注册的 Rust 外部站点。'
	String get site_network_empty => '当前没有已注册的 Rust 外部站点。';

	/// zh-CN: '站点网络配置格式无效，请修复 network.sitePolicies 后再保存。'
	String get site_network_invalid_profiles => '站点网络配置格式无效，请修复 network.sitePolicies 后再保存。';

	/// zh-CN: '站点'
	String get site_network_source => '站点';

	/// zh-CN: '连接方式'
	String get site_network_mode => '连接方式';

	/// zh-CN: '跟随系统代理'
	String get site_network_mode_system => '跟随系统代理';

	/// zh-CN: '绕过代理直连'
	String get site_network_mode_direct => '绕过代理直连';

	/// zh-CN: '使用站点代理'
	String get site_network_mode_custom => '使用站点代理';

	/// zh-CN: '启用站点 DoH'
	String get site_network_doh => '启用站点 DoH';

	/// zh-CN: '优先通过此站点配置的 DoH 解析目标域名，失败时回退系统 DNS。'
	String get site_network_doh_hint => '优先通过此站点配置的 DoH 解析目标域名，失败时回退系统 DNS。';

	/// zh-CN: 'DoH 地址'
	String get site_network_doh_endpoint => 'DoH 地址';

	/// zh-CN: '代理地址'
	String get site_network_proxy => '代理地址';

	/// zh-CN: '例如 http://127.0.0.1:7890 或 socks5h://127.0.0.1:1080'
	String get site_network_proxy_hint => '例如 http://127.0.0.1:7890 或 socks5h://127.0.0.1:1080';

	/// zh-CN: '不发送 TLS SNI'
	String get site_network_sni => '不发送 TLS SNI';

	/// zh-CN: '仅关闭 SNI 扩展，仍保留 HTTPS 证书验证。'
	String get site_network_sni_hint => '仅关闭 SNI 扩展，仍保留 HTTPS 证书验证。';

	/// zh-CN: '域名 IP 覆盖'
	String get site_network_hosts => '域名 IP 覆盖';

	/// zh-CN: 'cdn.example.com=192.0.2.10, 2001:db8::10'
	String get site_network_hosts_hint => 'cdn.example.com=192.0.2.10, 2001:db8::10';

	/// zh-CN: '每行填写一个域名与 IP 列表。覆盖只作用于当前站点。'
	String get site_network_hosts_help => '每行填写一个域名与 IP 列表。覆盖只作用于当前站点。';

	/// zh-CN: '保存站点策略'
	String get site_network_save => '保存站点策略';

	/// zh-CN: '恢复默认'
	String get site_network_reset => '恢复默认';

	/// zh-CN: '探索'
	String get explore => '探索';

	/// zh-CN: '个人资产'
	String get personal_assets => '个人资产';

	/// zh-CN: '工具'
	String get tools => '工具';

	/// zh-CN: '收起'
	String get collapse => '收起';

	/// zh-CN: '收起侧栏（长按/右键切换三形态）'
	String get collapse_sidebar_long_press_right_click_to_switch_forms => '收起侧栏（长按/右键切换三形态）';

	/// zh-CN: '展开侧栏（长按/右键切换三形态）'
	String get expand_sidebar_long_press_right_click_to_switch_forms => '展开侧栏（长按/右键切换三形态）';

	/// zh-CN: '暂无可阅读图片页'
	String get no_readable_image_pages_yet => '暂无可阅读图片页';

	/// zh-CN: '右开 RTL'
	String get right_open_rtl => '右开 RTL';

	/// zh-CN: '左开 LTR'
	String get left_open_ltr => '左开 LTR';

	/// zh-CN: 'Rossi 看图'
	String get rossi_viewer => 'Rossi 看图';

	/// zh-CN: '更多操作'
	String get more_actions => '更多操作';

	/// zh-CN: '切换侧栏形态（${ph1}）'
	String switch_sidebar_style_current({required Object ph1}) => '切换侧栏形态（${ph1}）';

	/// zh-CN: 'Fushi 侧栏'
	String get sidebar_style_fushi_expressive => 'Fushi 侧栏';

	/// zh-CN: '双悬浮岛'
	String get sidebar_style_floating_islands => '双悬浮岛';

	/// zh-CN: '经典左侧轨'
	String get sidebar_style_classic_rail => '经典左侧轨';

	/// zh-CN: '实时'
	String get stage_live_badge => '实时';

	/// zh-CN: '可测试'
	String get stage_test_badge => '可测试';

	/// zh-CN: '点按舞台即可测试当前设置'
	String get stage_tap_to_test => '点按舞台即可测试当前设置';

	/// zh-CN: '重置'
	String get stage_reset => '重置';

	/// zh-CN: '示例作品'
	String get stage_sample_artwork => '示例作品';

	/// zh-CN: '多图阅读试读台'
	String get reader_stage_title => '多图阅读试读台';

	/// zh-CN: '点按左右半区翻页，阅读模式与方向即时生效'
	String get reader_stage_subtitle => '点按左右半区翻页，阅读模式与方向即时生效';

	/// zh-CN: '第 ${ph1} / ${ph2} 页'
	String reader_stage_page_of({required Object ph1, required Object ph2}) => '第 ${ph1} / ${ph2} 页';

	/// zh-CN: '分页翻阅'
	String get reader_stage_paged => '分页翻阅';

	/// zh-CN: '长条连读'
	String get reader_stage_adaptive => '长条连读';

	/// zh-CN: '点左侧'
	String get reader_stage_tap_left => '点左侧';

	/// zh-CN: '点右侧'
	String get reader_stage_tap_right => '点右侧';

	/// zh-CN: '下一页'
	String get reader_stage_next_page => '下一页';

	/// zh-CN: '上一页'
	String get reader_stage_prev_page => '上一页';

	/// zh-CN: '默认查看器'
	String get reader_stage_viewer => '默认查看器';

	/// zh-CN: '小说排版实时预览'
	String get novel_stage_title => '小说排版实时预览';

	/// zh-CN: '字号与行距改动直接作用于下方正文'
	String get novel_stage_subtitle => '字号与行距改动直接作用于下方正文';

	/// zh-CN: '夏夜的港口风很轻，远处灯塔一明一灭。她把画板靠在栏杆上，铅笔在纸面停了很久，才落下第一笔。'
	String get novel_stage_sample => '夏夜的港口风很轻，远处灯塔一明一灭。她把画板靠在栏杆上，铅笔在纸面停了很久，才落下第一笔。';

	/// zh-CN: '每行约 ${ph1} 字'
	String novel_stage_chars_per_line({required Object ph1}) => '每行约 ${ph1} 字';

	/// zh-CN: '浏览行为沙盒'
	String get browse_stage_title => '浏览行为沙盒';

	/// zh-CN: '点按卡片留下足迹，点按爱心测试收藏、私密、关注与相关推荐插入'
	String get browse_stage_subtitle => '点按卡片留下足迹，点按爱心测试收藏、私密、关注与相关推荐插入';

	/// zh-CN: '当前场景'
	String get browse_stage_context => '当前场景';

	/// zh-CN: '榜单'
	String get browse_stage_ctx_rank => '榜单';

	/// zh-CN: '推荐流'
	String get browse_stage_ctx_recommend => '推荐流';

	/// zh-CN: '搜索结果'
	String get browse_stage_ctx_search => '搜索结果';

	/// zh-CN: '已记入足迹'
	String get browse_stage_footprint => '已记入足迹';

	/// zh-CN: '未记录足迹'
	String get browse_stage_footprint_off => '未记录足迹';

	/// zh-CN: '私密'
	String get browse_stage_private => '私密';

	/// zh-CN: '公开'
	String get browse_stage_public => '公开';

	/// zh-CN: '已关注画师'
	String get browse_stage_followed => '已关注画师';

	/// zh-CN: '已插入相关推荐'
	String get browse_stage_related_inserted => '已插入相关推荐';

	/// zh-CN: '当前设置禁止取消收藏'
	String get browse_stage_unbookmark_blocked => '当前设置禁止取消收藏';

	/// zh-CN: '已按设置隐藏 ${ph1} 张已收藏作品'
	String browse_stage_filtered_out({required Object ph1}) => '已按设置隐藏 ${ph1} 张已收藏作品';

	/// zh-CN: '当前场景下没有可展示的作品'
	String get browse_stage_empty => '当前场景下没有可展示的作品';

	/// zh-CN: '收藏'
	String get browse_stage_bookmark_action => '收藏';

	/// zh-CN: '取消收藏'
	String get browse_stage_unbookmark_action => '取消收藏';

	/// zh-CN: '通知试弹舞台'
	String get pulse_stage_title => '通知试弹舞台';

	/// zh-CN: '点「试弹一条」按当前方位与停留时长真实弹出'
	String get pulse_stage_subtitle => '点「试弹一条」按当前方位与停留时长真实弹出';

	/// zh-CN: '试弹一条'
	String get pulse_stage_fire => '试弹一条';

	/// zh-CN: '阅读进度已保存，可一键恢复'
	String get pulse_stage_message => '阅读进度已保存，可一键恢复';

	/// zh-CN: '本次运行已静音，试弹不会弹出'
	String get pulse_stage_muted => '本次运行已静音，试弹不会弹出';

	/// zh-CN: '应用内通知已关闭'
	String get pulse_stage_disabled => '应用内通知已关闭';

	/// zh-CN: '常驻直到手动关闭'
	String get pulse_stage_sticky => '常驻直到手动关闭';

	/// zh-CN: '${ph1} 秒后自动收起'
	String pulse_stage_dismiss_in({required Object ph1}) => '${ph1} 秒后自动收起';

	/// zh-CN: '快速回顾批次预览'
	String get qr_stage_title => '快速回顾批次预览';

	/// zh-CN: '布局、批次数量与已读过滤即时反映在下方批次'
	String get qr_stage_subtitle => '布局、批次数量与已读过滤即时反映在下方批次';

	/// zh-CN: '本批 ${ph1} 张 · 未读 ${ph2} 张'
	String qr_stage_batch_of({required Object ph1, required Object ph2}) => '本批 ${ph1} 张 · 未读 ${ph2} 张';

	/// zh-CN: '已读'
	String get qr_stage_read => '已读';

	/// zh-CN: '未读'
	String get qr_stage_unread => '未读';

	/// zh-CN: '原生查看器'
	String get stage_viewer_native => '原生查看器';

	/// zh-CN: '漫画 V3'
	String get stage_viewer_comic_v3 => '漫画 V3';

	/// zh-CN: '多图自动 V3'
	String get stage_viewer_auto_v3 => '多图自动 V3';

	/// zh-CN: '多图查看方式'
	String get stage_multi_image_mode => '多图查看方式';

	/// zh-CN: '翻页阅读方向'
	String get stage_reading_direction => '翻页阅读方向';

	/// zh-CN: '小说正文字号'
	String get stage_novel_font_size => '小说正文字号';

	/// zh-CN: '小说行距倍数'
	String get stage_novel_line_height => '小说行距倍数';

	/// zh-CN: '自动恢复进度'
	String get stage_auto_restore => '自动恢复进度';

	/// zh-CN: '手动恢复进度'
	String get stage_manual_restore => '手动恢复进度';

	/// zh-CN: '覆盖顶栏'
	String get stage_notif_pos_overlay => '覆盖顶栏';

	/// zh-CN: '顶栏下方'
	String get stage_notif_pos_below => '顶栏下方';

	/// zh-CN: '右上角'
	String get stage_notif_pos_top_end => '右上角';

	/// zh-CN: '展开'
	String get expand => '展开';

	/// zh-CN: '设置侧栏顺序'
	String get settings_sidebar_order_title => '设置侧栏顺序';

	/// zh-CN: '拖动调整顺序，默认与设置首页一致。'
	String get settings_sidebar_order_hint => '拖动调整顺序，默认与设置首页一致。';

	/// zh-CN: '导航定制'
	String get nav_customize_title => '导航定制';

	/// zh-CN: '侧栏系统材质'
	String get sidebar_material => '侧栏系统材质';

	/// zh-CN: '背景不透明度'
	String get sidebar_material_opacity => '背景不透明度';

	/// zh-CN: '${ph1}%'
	String sidebar_material_percent({required Object ph1}) => '${ph1}%';

	/// zh-CN: '拖动调整顺序，点击隐藏或移动快捷动作。'
	String get nav_customize_hint => '拖动调整顺序，点击隐藏或移动快捷动作。';

	/// zh-CN: '桌面侧栏'
	String get nav_customize_desktop_tab => '桌面侧栏';

	/// zh-CN: '移动端 Dock'
	String get nav_customize_mobile_tab => '移动端 Dock';

	/// zh-CN: '主导航区'
	String get nav_customize_main_section => '主导航区';

	/// zh-CN: '底部快捷区'
	String get nav_customize_actions_section => '底部快捷区';

	/// zh-CN: '仅放置快捷动作，可全部隐藏。'
	String get nav_customize_actions_hint => '仅放置快捷动作，可全部隐藏。';

	/// zh-CN: '待添加'
	String get nav_customize_available => '待添加';

	/// zh-CN: '动作'
	String get nav_customize_action_tag => '动作';

	/// zh-CN: '移到底部快捷区'
	String get nav_customize_move_to_actions => '移到底部快捷区';

	/// zh-CN: '移到主导航区'
	String get nav_customize_move_to_main => '移到主导航区';

	/// zh-CN: '隐藏'
	String get nav_customize_hide => '隐藏';

	/// zh-CN: '重置默认'
	String get nav_customize_reset => '重置默认';

	/// zh-CN: '保存'
	String get nav_customize_save => '保存';

	/// zh-CN: '无法保存导航设置，请重试。'
	String get nav_customize_save_failed => '无法保存导航设置，请重试。';

	/// zh-CN: '快捷中枢'
	String get nav_action_quick_hub => '快捷中枢';

	/// zh-CN: '定制'
	String get nav_action_customize => '定制';

	/// zh-CN: '切换侧栏形态'
	String get nav_action_switch_style => '切换侧栏形态';

	/// zh-CN: '确定'
	String get confirm => '确定';

	/// zh-CN: '全选'
	String get select_all => '全选';

	/// zh-CN: '全不选'
	String get deselect_all => '全不选';

	/// zh-CN: '加载失败'
	String get load_failed => '加载失败';

	/// zh-CN: '已经到底啦'
	String get no_more => '已经到底啦';

	/// zh-CN: '快捷操作'
	String get quick_actions => '快捷操作';

	/// zh-CN: '{count} 项已选'
	String get selected_count => '{count} 项已选';

	/// zh-CN: '已选 {selected} / {total} 项'
	String get selected_ratio => '已选 {selected} / {total} 项';

	/// zh-CN: '刷新重试'
	String get refresh_retry => '刷新重试';

	/// zh-CN: '点按舞台即可测试'
	String get test_hint => '点按舞台即可测试';

	/// zh-CN: '实时'
	String get live_badge => '实时';

	/// zh-CN: '动效等级（性能与质感）'
	String get motion_tier_title => '动效等级（性能与质感）';

	/// zh-CN: '关闭或精简后不加载重型弹簧、弹性按压与着色器，节省 CPU 与内存'
	String get motion_tier_subtitle => '关闭或精简后不加载重型弹簧、弹性按压与着色器，节省 CPU 与内存';

	/// zh-CN: '关闭'
	String get motion_tier_off => '关闭';

	/// zh-CN: '精简'
	String get motion_tier_reduced => '精简';

	/// zh-CN: '标准'
	String get motion_tier_standard => '标准';

	/// zh-CN: '丰富'
	String get motion_tier_rich => '丰富';

	/// zh-CN: '零动效控制器与着色器，极致省电低占用'
	String get motion_tier_desc_off => '零动效控制器与着色器，极致省电低占用';

	/// zh-CN: '仅保留必要状态切换，关闭弹性与着色器'
	String get motion_tier_desc_reduced => '仅保留必要状态切换，关闭弹性与着色器';

	/// zh-CN: '启用弹簧物理与拖拽开关，不加载 GPU 着色器与整帧快照'
	String get motion_tier_desc_standard => '启用弹簧物理与拖拽开关，不加载 GPU 着色器与整帧快照';

	/// zh-CN: '全量 FlClash 物理动效：拖拽开关、弹性按压、流光着色器、主题快照淡入'
	String get motion_tier_desc_rich => '全量 FlClash 物理动效：拖拽开关、弹性按压、流光着色器、主题快照淡入';

	/// zh-CN: '全部'
	String get artist_filter_all => '全部';

	/// zh-CN: '相关画师'
	String get artist_related_title => '相关画师';

	/// zh-CN: '正在加载相关画师...'
	String get artist_related_loading => '正在加载相关画师...';

	/// zh-CN: '暂无相关画师推荐'
	String get artist_related_empty => '暂无相关画师推荐';

	/// zh-CN: '自动择优 (Parfait 竞速)'
	String get image_host_auto_race => '自动择优 (Parfait 竞速)';

	/// zh-CN: '图片源自动测速'
	String get image_host_race_action => '图片源自动测速';

	/// zh-CN: '并发探测官方源与公共镜像的实时延迟与吞吐，自动推荐最快线路'
	String get image_host_race_subtitle => '并发探测官方源与公共镜像的实时延迟与吞吐，自动推荐最快线路';

	/// zh-CN: '正在并发测速图片线路...'
	String get image_host_race_running => '正在并发测速图片线路...';

	/// zh-CN: '应用自动择优 (AUTO)'
	String get image_host_apply_auto => '应用自动择优 (AUTO)';

	/// zh-CN: '五层连通性探测'
	String get layered_probe_action => '五层连通性探测';

	/// zh-CN: '依次定位系统 DNS、DoH/ECH、TCP 443、TLS 握手与图片源瓶颈并给出设置建议'
	String get layered_probe_subtitle => '依次定位系统 DNS、DoH/ECH、TCP 443、TLS 握手与图片源瓶颈并给出设置建议';

	/// zh-CN: '正在逐层探测 DNS / DoH / TCP / TLS...'
	String get layered_probe_running => '正在逐层探测 DNS / DoH / TCP / TLS...';

	/// zh-CN: '切换工作空间'
	String get ws_switch_title => '切换工作空间';

	/// zh-CN: '管理 / 新建工作空间…'
	String get ws_manage_entry => '管理 / 新建工作空间…';

	/// zh-CN: '工作空间管理（Workspace）'
	String get ws_manage_title => '工作空间管理（Workspace）';

	/// zh-CN: '每个工作空间自由组合全局已注册的 Pixiv / Booru 图源实例，切换空间时各自保留导航与搜索状态。'
	String get ws_manage_desc => '每个工作空间自由组合全局已注册的 Pixiv / Booru 图源实例，切换空间时各自保留导航与搜索状态。';

	/// zh-CN: '当前'
	String get ws_current_badge => '当前';

	/// zh-CN: '置顶'
	String get ws_pin => '置顶';

	/// zh-CN: '取消置顶'
	String get ws_unpin => '取消置顶';

	/// zh-CN: '新建自定义空间'
	String get ws_create_new => '新建自定义空间';

	/// zh-CN: '编辑工作空间'
	String get ws_edit_title => '编辑工作空间';

	/// zh-CN: '空间名称（如 Anime / 壁纸精选）'
	String get ws_name_label => '空间名称（如 Anime / 壁纸精选）';

	/// zh-CN: '图标缩写'
	String get ws_icon_label => '图标缩写';

	/// zh-CN: '副标题说明'
	String get ws_subtitle_label => '副标题说明';

	/// zh-CN: '绑定图源实例（自由组合）'
	String get ws_bind_providers => '绑定图源实例（自由组合）';

	/// zh-CN: '已绑定 $ph1 个图源实例'
	String ws_provider_count({required Object ph1}) => '已绑定 ${ph1} 个图源实例';

	/// zh-CN: '编辑'
	String get ws_edit => '编辑';

	/// zh-CN: '删除'
	String get ws_delete => '删除';

	/// zh-CN: '保存'
	String get ws_save => '保存';

	/// zh-CN: '最新'
	String get artist_mix_sort_date_desc => '最新';

	/// zh-CN: '最早'
	String get artist_mix_sort_date_asc => '最早';

	/// zh-CN: '热门'
	String get artist_mix_sort_popular => '热门';

	/// zh-CN: '评分'
	String get artist_mix_sort_score => '评分';

	/// zh-CN: '标题'
	String get artist_mix_sort_title => '标题';

	/// zh-CN: '在作品中搜索'
	String get artist_mix_search_hint => '在作品中搜索';

	/// zh-CN: '仅收藏'
	String get artist_mix_favorites_only => '仅收藏';

	/// zh-CN: '加载更多作品'
	String get artist_mix_load_more => '加载更多作品';

	/// zh-CN: '第 ${page} / ${total} 页'
	String artist_mix_page({required Object page, required Object total}) => '第 ${page} / ${total} 页';

	/// zh-CN: '也见于 ${sites}'
	String artist_mix_also_on({required Object sites}) => '也见于 ${sites}';

	/// zh-CN: 'Pawchive 账号'
	String get pawchive_account_title => 'Pawchive 账号';

	/// zh-CN: '未登录。登录后可导入或推送收藏的创作者。'
	String get pawchive_logged_out => '未登录。登录后可导入或推送收藏的创作者。';

	/// zh-CN: '已登录 ${user} · 本地 ${count} 位创作者'
	String pawchive_logged_in({required Object user, required Object count}) => '已登录 ${user} · 本地 ${count} 位创作者';

	/// zh-CN: '粘贴 Cookie'
	String get pawchive_mode_cookie => '粘贴 Cookie';

	/// zh-CN: '账号密码'
	String get pawchive_mode_password => '账号密码';

	/// zh-CN: '用户名'
	String get pawchive_username => '用户名';

	/// zh-CN: 'session Cookie'
	String get pawchive_cookie => 'session Cookie';

	/// zh-CN: '密码'
	String get pawchive_password => '密码';

	/// zh-CN: '登录'
	String get pawchive_login => '登录';

	/// zh-CN: '退出登录'
	String get pawchive_logout => '退出登录';

	/// zh-CN: '从 Pawchive 导入收藏'
	String get pawchive_import => '从 Pawchive 导入收藏';

	/// zh-CN: '推送本地收藏'
	String get pawchive_push => '推送本地收藏';

	/// zh-CN: '新导入 ${count} 位创作者'
	String pawchive_imported({required Object count}) => '新导入 ${count} 位创作者';

	/// zh-CN: '已推送 ${count} 位创作者'
	String pawchive_pushed({required Object count}) => '已推送 ${count} 位创作者';

	/// zh-CN: '请填写完整'
	String get pawchive_err_empty => '请填写完整';

	/// zh-CN: '用户名或密码错误'
	String get pawchive_err_credentials => '用户名或密码错误';

	/// zh-CN: '会话已过期，请重新登录'
	String get pawchive_err_expired => '会话已过期，请重新登录';

	/// zh-CN: 'Pawchive 服务器错误'
	String get pawchive_err_server => 'Pawchive 服务器错误';

	/// zh-CN: '网络错误'
	String get pawchive_err_network => '网络错误';

	/// zh-CN: '列表'
	String get preset_gallery_layout_list => '列表';

	/// zh-CN: '瀑布流'
	String get preset_gallery_layout_masonry => '瀑布流';

	/// zh-CN: '信息流'
	String get preset_gallery_layout_feed => '信息流';

	/// zh-CN: '已采集最热门'
	String get preset_gallery_carousel_title => '已采集最热门';

	/// zh-CN: '暂无已采集作品'
	String get preset_gallery_carousel_empty => '暂无已采集作品';

	/// zh-CN: '轮播 ${ph1} 张'
	String preset_gallery_carousel_count({required Object ph1}) => '轮播 ${ph1} 张';

	/// zh-CN: '减少轮播数量'
	String get preset_gallery_carousel_decrease => '减少轮播数量';

	/// zh-CN: '增加轮播数量'
	String get preset_gallery_carousel_increase => '增加轮播数量';

	/// zh-CN: '已采集 ${ph1} 篇'
	String preset_gallery_collected({required Object ph1}) => '已采集 ${ph1} 篇';

	/// zh-CN: '切换布局'
	String get preset_gallery_layout_switch => '切换布局';

	/// zh-CN: '切换布局（长按调整密度）'
	String get preset_gallery_layout_switch_tooltip => '切换布局（长按调整密度）';

	/// zh-CN: '多站点标签词典与手工覆写'
	String get tag_dict_section_title => '多站点标签词典与手工覆写';

	/// zh-CN: '离线 3 层存储（公共词典 / 锁定覆写 / 别名），支持预设同步、版本回滚与 Pawchive 标签采集'
	String get tag_dict_section_subtitle => '离线 3 层存储（公共词典 / 锁定覆写 / 别名），支持预设同步、版本回滚与 Pawchive 标签采集';

	/// zh-CN: 'tag dictionary override alias pawchive 标签 词典 覆写 别名 同步 回滚'
	String get tag_dict_search_keywords => 'tag dictionary override alias pawchive 标签 词典 覆写 别名 同步 回滚';

	/// zh-CN: '标签词典手工覆写/别名/本地标注'
	String get tag_dict_sync_include_chip => '标签词典手工覆写/别名/本地标注';

	/// zh-CN: '站点词库 $count'
	String tag_dict_stat_sites({required Object count}) => '站点词库 ${count}';

	/// zh-CN: '手工覆写 $count'
	String tag_dict_stat_overrides({required Object count}) => '手工覆写 ${count}';

	/// zh-CN: '用户别名 $count'
	String tag_dict_stat_aliases({required Object count}) => '用户别名 ${count}';

	/// zh-CN: 'Archive 采集 $count'
	String tag_dict_stat_observed({required Object count}) => 'Archive 采集 ${count}';

	/// zh-CN: '官方推荐预设词库'
	String get tag_dict_presets_title => '官方推荐预设词库';

	/// zh-CN: '在线同步'
	String get tag_dict_sync_preset => '在线同步';

	/// zh-CN: '正在下载并校验同步词库…'
	String get tag_dict_syncing => '正在下载并校验同步词库…';

	/// zh-CN: '本地/自定义导入'
	String get tag_dict_import_local => '本地/自定义导入';

	/// zh-CN: '版本与回滚'
	String get tag_dict_versions => '版本与回滚';

	/// zh-CN: '派生跨站标签映射（Pixiv → Danbooru）'
	String get tag_dict_crosslink_title => '派生跨站标签映射（Pixiv → Danbooru）';

	/// zh-CN: '读取已激活的 Pixiv / Danbooru / Wiki Other names / 别名词典，重建 cross_links 对应关系（离线，可重复执行）'
	String get tag_dict_crosslink_subtitle => '读取已激活的 Pixiv / Danbooru / Wiki Other names / 别名词典，重建 cross_links 对应关系（离线，可重复执行）';

	/// zh-CN: '重建映射表'
	String get tag_dict_crosslink_build => '重建映射表';

	/// zh-CN: '正在重建跨站标签映射…'
	String get tag_dict_crosslink_building => '正在重建跨站标签映射…';

	/// zh-CN: '跨站映射已派生：$links 条（名称 $names · 别名 $aliases · Other names $other）'
	String tag_dict_crosslink_success({required Object links, required Object names, required Object aliases, required Object other}) => '跨站映射已派生：${links} 条（名称 ${names} · 别名 ${aliases} · Other names ${other}）';

	/// zh-CN: '当前映射：$count 条'
	String tag_dict_crosslink_current({required Object count}) => '当前映射：${count} 条';

	/// zh-CN: '尚未派生映射表'
	String get tag_dict_crosslink_none => '尚未派生映射表';

	/// zh-CN: '允许在线补充查询未收录标签'
	String get tag_dict_online_lookup_title => '允许在线补充查询未收录标签';

	/// zh-CN: '默认关闭；仅当离线词典未命中且显式触发时访问 Pixiv Web 翻译接口并写入可清理缓存'
	String get tag_dict_online_lookup_subtitle => '默认关闭；仅当离线词典未命中且显式触发时访问 Pixiv Web 翻译接口并写入可清理缓存';

	/// zh-CN: '允许端侧/AI 兜底翻译低频标签'
	String get tag_dict_llm_fallback_title => '允许端侧/AI 兜底翻译低频标签';

	/// zh-CN: '默认关闭；优先级最低，绝不会覆盖社区词典或手工锁定译名'
	String get tag_dict_llm_fallback_subtitle => '默认关闭；优先级最低，绝不会覆盖社区词典或手工锁定译名';

	/// zh-CN: '查词与检索'
	String get tag_dict_tab_lookup => '查词与检索';

	/// zh-CN: '手工覆写与别名'
	String get tag_dict_tab_user_layer => '手工覆写与别名';

	/// zh-CN: 'Archive 采集'
	String get tag_dict_tab_observed => 'Archive 采集';

	/// zh-CN: '站点命名空间'
	String get tag_dict_site_label => '站点命名空间';

	/// zh-CN: '子服务 (可选)'
	String get tag_dict_service_label => '子服务 (可选)';

	/// zh-CN: '输入原始标签、别名或中文译名进行查询'
	String get tag_dict_query_hint => '输入原始标签、别名或中文译名进行查询';

	/// zh-CN: '查询词条'
	String get tag_dict_search_action => '查询词条';

	/// zh-CN: '未找到匹配词条，可先同步预设词典或直接查看标签释义卡片新建手工覆写。'
	String get tag_dict_empty_search => '未找到匹配词条，可先同步预设词典或直接查看标签释义卡片新建手工覆写。';

	/// zh-CN: '手工覆写规则'
	String get tag_dict_overrides_title => '手工覆写规则';

	/// zh-CN: '用户检索别名'
	String get tag_dict_aliases_title => '用户检索别名';

	/// zh-CN: '新建覆写'
	String get tag_dict_add_override => '新建覆写';

	/// zh-CN: '新建别名'
	String get tag_dict_add_alias => '新建别名';

	/// zh-CN: '编辑'
	String get tag_dict_edit => '编辑';

	/// zh-CN: '删除'
	String get tag_dict_delete => '删除';

	/// zh-CN: '已锁定'
	String get tag_dict_locked_badge => '已锁定';

	/// zh-CN: '未锁定'
	String get tag_dict_unlocked_badge => '未锁定';

	/// zh-CN: '暂无手工覆写，点击标签菜单「查看中文含义 / 百科解释」即可添加。'
	String get tag_dict_no_overrides => '暂无手工覆写，点击标签菜单「查看中文含义 / 百科解释」即可添加。';

	/// zh-CN: '暂无自定义别名；别名仅用于搜索召回，不会提交为远端标签。'
	String get tag_dict_no_aliases => '暂无自定义别名；别名仅用于搜索召回，不会提交为远端标签。';

	/// zh-CN: '被动记录 Pawchive / Kemono 等站点实际出现的帖子标签（按服务严格隔离）。'
	String get tag_dict_observed_hint => '被动记录 Pawchive / Kemono 等站点实际出现的帖子标签（按服务严格隔离）。';

	/// zh-CN: '当前服务下暂无已采集标签。'
	String get tag_dict_observed_empty => '当前服务下暂无已采集标签。';

	/// zh-CN: '$count 次出现'
	String tag_dict_observed_posts({required Object count}) => '${count} 次出现';

	/// zh-CN: '设为覆写'
	String get tag_dict_create_override_for_tag => '设为覆写';

	/// zh-CN: '导入或同步站点标签词典'
	String get tag_dict_import_dialog_title => '导入或同步站点标签词典';

	/// zh-CN: '下载路线'
	String get tag_dict_import_mirror => '下载路线';

	/// zh-CN: '官方直连 / CDN'
	String get tag_dict_mirror_direct => '官方直连 / CDN';

	/// zh-CN: 'GH-Proxy 镜像'
	String get tag_dict_mirror_gh_proxy => 'GH-Proxy 镜像';

	/// zh-CN: 'GHFast 镜像'
	String get tag_dict_mirror_ghfast => 'GHFast 镜像';

	/// zh-CN: '数据格式'
	String get tag_dict_input_format => '数据格式';

	/// zh-CN: '本地文件路径（可选）'
	String get tag_dict_local_path => '本地文件路径（可选）';

	/// zh-CN: '自定义下载 URL（可选）'
	String get tag_dict_custom_url => '自定义下载 URL（可选）';

	/// zh-CN: '词库已激活：$site ($rev) · $rows 条标签'
	String tag_dict_import_success({required Object site, required Object rev, required Object rows}) => '词库已激活：${site} (${rev}) · ${rows} 条标签';

	/// zh-CN: '词典发布版本与回滚'
	String get tag_dict_versions_dialog_title => '词典发布版本与回滚';

	/// zh-CN: '当前版本：$rev'
	String tag_dict_active_rev({required Object rev}) => '当前版本：${rev}';

	/// zh-CN: '回滚到此版本'
	String get tag_dict_rollback_btn => '回滚到此版本';

	/// zh-CN: '已回滚 $site 至版本 $rev'
	String tag_dict_rollback_done({required Object site, required Object rev}) => '已回滚 ${site} 至版本 ${rev}';

	/// zh-CN: '尚未导入任何版本化公共词典。'
	String get tag_dict_no_versions => '尚未导入任何版本化公共词典。';

	/// zh-CN: '编辑手工标签覆写'
	String get tag_dict_override_dialog_title => '编辑手工标签覆写';

	/// zh-CN: '原始标签 (Raw Tag)'
	String get tag_dict_raw_tag_label => '原始标签 (Raw Tag)';

	/// zh-CN: '中文显示译名'
	String get tag_dict_display_name_label => '中文显示译名';

	/// zh-CN: '备注说明 (可选)'
	String get tag_dict_note_label => '备注说明 (可选)';

	/// zh-CN: '锁定该译名（最高优先级）'
	String get tag_dict_lock_override_title => '锁定该译名（最高优先级）';

	/// zh-CN: '启用后公共词典更新或在线查询都不会覆盖你的手工翻译'
	String get tag_dict_lock_override_subtitle => '启用后公共词典更新或在线查询都不会覆盖你的手工翻译';

	/// zh-CN: '新增标签检索别名'
	String get tag_dict_alias_dialog_title => '新增标签检索别名';

	/// zh-CN: '别名关键词 (仅用于检索)'
	String get tag_dict_alias_label => '别名关键词 (仅用于检索)';

	/// zh-CN: '指向规范标签 (Canonical Tag)'
	String get tag_dict_target_canonical_label => '指向规范标签 (Canonical Tag)';

	/// zh-CN: '保存'
	String get tag_dict_save => '保存';

	/// zh-CN: '取消'
	String get tag_dict_cancel => '取消';

	/// zh-CN: '关闭'
	String get tag_dict_close => '关闭';

	/// zh-CN: '标签五概念百科与覆写'
	String get tag_dict_meaning_title => '标签五概念百科与覆写';

	/// zh-CN: '原始标签 Raw Tag'
	String get tag_dict_concept_raw => '原始标签 Raw Tag';

	/// zh-CN: '规范标签 Canonical Tag'
	String get tag_dict_concept_canonical => '规范标签 Canonical Tag';

	/// zh-CN: '$category · $count 作品'
	String tag_dict_concept_category_posts({required Object category, required Object count}) => '${category} · ${count} 作品';

	/// zh-CN: '别名 (仅召回，不提交远端)'
	String get tag_dict_concept_aliases => '别名 (仅召回，不提交远端)';

	/// zh-CN: '多来源译名列表'
	String get tag_dict_concept_translations => '多来源译名列表';

	/// zh-CN: '百科释义 / 说明'
	String get tag_dict_concept_description => '百科释义 / 说明';

	/// zh-CN: '离线词典暂未收录该标签的中文译名。'
	String get tag_dict_no_translation_yet => '离线词典暂未收录该标签的中文译名。';

	/// zh-CN: '在线补充查询'
	String get tag_dict_online_lookup_now => '在线补充查询';

	/// zh-CN: '隐私保护：当前在线补充默认关闭，点击「在线补充查询」才发起请求。'
	String get tag_dict_online_opt_in_hint => '隐私保护：当前在线补充默认关闭，点击「在线补充查询」才发起请求。';

	/// zh-CN: '移除覆写'
	String get tag_dict_remove_override => '移除覆写';

	/// zh-CN: 'P$rank · $source'
	String tag_dict_priority_badge({required Object rank, required Object source}) => 'P${rank} · ${source}';

	/// zh-CN: '标签分类'
	String get tag_dict_categories_title => '标签分类';

	/// zh-CN: '$count 作品'
	String tag_dict_category_posts({required Object count}) => '${count} 作品';

	/// zh-CN: '通用'
	String get tag_dict_category_general => '通用';

	/// zh-CN: '角色'
	String get tag_dict_category_character => '角色';

	/// zh-CN: '真人'
	String get tag_dict_category_person => '真人';

	/// zh-CN: '画师'
	String get tag_dict_category_artist => '画师';

	/// zh-CN: '作品'
	String get tag_dict_category_copyright => '作品';

	/// zh-CN: '动画'
	String get tag_dict_category_anime => '动画';

	/// zh-CN: '漫画'
	String get tag_dict_category_manga => '漫画';

	/// zh-CN: '小说'
	String get tag_dict_category_novel => '小说';

	/// zh-CN: '游戏'
	String get tag_dict_category_game => '游戏';

	/// zh-CN: '原创'
	String get tag_dict_category_original => '原创';

	/// zh-CN: '设计'
	String get tag_dict_category_design => '设计';

	/// zh-CN: '美术'
	String get tag_dict_category_art => '美术';

	/// zh-CN: '音乐'
	String get tag_dict_category_music => '音乐';

	/// zh-CN: '活动'
	String get tag_dict_category_event => '活动';

	/// zh-CN: '台词'
	String get tag_dict_category_quote => '台词';

	/// zh-CN: '同人'
	String get tag_dict_category_doujin => '同人';

	/// zh-CN: '手办'
	String get tag_dict_category_figure => '手办';

	/// zh-CN: '元标签'
	String get tag_dict_category_meta => '元标签';

	/// zh-CN: '本地标注与 Agent 整理'
	String get bookmark_org_menu_entry => '本地标注与 Agent 整理';

	/// zh-CN: '整理收藏与标签'
	String get bookmark_org_library_btn => '整理收藏与标签';

	/// zh-CN: '收藏管理与 Agent 整理工作台'
	String get bookmark_org_sheet_title => '收藏管理与 Agent 整理工作台';

	/// zh-CN: '本地私有标签'
	String get bookmark_org_tab_local => '本地私有标签';

	/// zh-CN: 'Agent 批量整理'
	String get bookmark_org_tab_agent => 'Agent 批量整理';

	/// zh-CN: '审计日志与回滚'
	String get bookmark_org_tab_audit => '审计日志与回滚';

	/// zh-CN: '已选 $count 项作品 ($source)'
	String bookmark_org_work_count({required Object count, required Object source}) => '已选 ${count} 项作品 (${source})';

	/// zh-CN: '远端站点标签（只读提交，仅使用原始标签）'
	String get bookmark_org_remote_tags_readonly => '远端站点标签（只读提交，仅使用原始标签）';

	/// zh-CN: '本地私有标签（跨设备云同步，不上传站点）'
	String get bookmark_org_local_tags_title => '本地私有标签（跨设备云同步，不上传站点）';

	/// zh-CN: '输入新增本地标签（支持中文或英文短语）'
	String get bookmark_org_add_local_hint => '输入新增本地标签（支持中文或英文短语）';

	/// zh-CN: '添加'
	String get bookmark_org_add_btn => '添加';

	/// zh-CN: '暂无标签'
	String get bookmark_org_empty_tags => '暂无标签';

	/// zh-CN: '作用范围'
	String get bookmark_org_target_scope => '作用范围';

	/// zh-CN: 'Pixiv 远端收藏标签'
	String get bookmark_org_scope_remote_tags => 'Pixiv 远端收藏标签';

	/// zh-CN: '本地私有标签'
	String get bookmark_org_scope_local_tags => '本地私有标签';

	/// zh-CN: '外站远端收藏状态'
	String get bookmark_org_scope_remote_favorite => '外站远端收藏状态';

	/// zh-CN: '远端标签安全解析策略'
	String get bookmark_org_resolution_mode => '远端标签安全解析策略';

	/// zh-CN: '严格原始标签 (阻止中文译名)'
	String get bookmark_org_mode_strict => '严格原始标签 (阻止中文译名)';

	/// zh-CN: '唯一反查规范标签'
	String get bookmark_org_mode_canonical => '唯一反查规范标签';

	/// zh-CN: '计划添加标签（逗号分隔）'
	String get bookmark_org_add_tags_input => '计划添加标签（逗号分隔）';

	/// zh-CN: '计划移除标签（逗号分隔）'
	String get bookmark_org_remove_tags_input => '计划移除标签（逗号分隔）';

	/// zh-CN: '生成预览计划 (Dry-Run)'
	String get bookmark_org_preview_plan => '生成预览计划 (Dry-Run)';

	/// zh-CN: '远端标签防护已拦截：检测到未解析的展示译名'
	String get bookmark_org_guard_blocked_title => '远端标签防护已拦截：检测到未解析的展示译名';

	/// zh-CN: '展示译名不可直接提交至站点收藏接口；请改用候选原始标签或切换至「本地私有标签」。'
	String get bookmark_org_guard_blocked_hint => '展示译名不可直接提交至站点收藏接口；请改用候选原始标签或切换至「本地私有标签」。';

	/// zh-CN: '候选原始标签：$candidates'
	String bookmark_org_guard_candidates({required Object candidates}) => '候选原始标签：${candidates}';

	/// zh-CN: '计划校验摘要：$hash'
	String bookmark_org_plan_hash({required Object hash}) => '计划校验摘要：${hash}';

	/// zh-CN: '变更前：$tags'
	String bookmark_org_diff_before({required Object tags}) => '变更前：${tags}';

	/// zh-CN: '计划新增：$add · 计划移除：$remove'
	String bookmark_org_diff_after({required Object add, required Object remove}) => '计划新增：${add} · 计划移除：${remove}';

	/// zh-CN: '我已核对以上 Dry-Run 差异，授权核心按此计划执行变更'
	String get bookmark_org_confirm_checkbox => '我已核对以上 Dry-Run 差异，授权核心按此计划执行变更';

	/// zh-CN: '确认并执行计划'
	String get bookmark_org_apply_btn => '确认并执行计划';

	/// zh-CN: '执行完成：成功 $ok，幂等跳过 $skip，失败 $fail'
	String bookmark_org_applied_summary({required Object ok, required Object skip, required Object fail}) => '执行完成：成功 ${ok}，幂等跳过 ${skip}，失败 ${fail}';

	/// zh-CN: '刷新审计记录'
	String get bookmark_org_refresh_logs => '刷新审计记录';

	/// zh-CN: '暂无 Agent 整理执行记录。'
	String get bookmark_org_no_logs => '暂无 Agent 整理执行记录。';

	/// zh-CN: '重试'
	String get bookmark_org_retry_btn => '重试';

	/// zh-CN: '一键回滚'
	String get bookmark_org_rollback_btn => '一键回滚';

	/// zh-CN: '回滚完成：已恢复 $ok 项（失败 $fail）'
	String bookmark_org_rollback_done({required Object ok, required Object fail}) => '回滚完成：已恢复 ${ok} 项（失败 ${fail}）';

	/// zh-CN: '跨站对应（Danbooru）'
	String get tag_dict_cross_site_title => '跨站对应（Danbooru）';

	/// zh-CN: '置信度 $percent%'
	String tag_dict_cross_site_confidence({required Object percent}) => '置信度 ${percent}%';

	/// zh-CN: '名称匹配'
	String get tag_dict_cross_site_via_name => '名称匹配';

	/// zh-CN: '别名匹配'
	String get tag_dict_cross_site_via_alias => '别名匹配';

	/// zh-CN: 'Wiki Other names'
	String get tag_dict_cross_site_via_other_name => 'Wiki Other names';

	/// zh-CN: '还有 $count 个对应词条'
	String tag_dict_cross_site_more({required Object count}) => '还有 ${count} 个对应词条';

	/// zh-CN: '其他名称'
	String get tag_dict_cross_site_other_names => '其他名称';

	/// zh-CN: '按分类'
	String get tag_dict_group_by_category => '按分类';

	/// zh-CN: '分类中'
	String get tag_dict_grouping_on => '分类中';

	/// zh-CN: '未分类'
	String get tag_dict_group_uncategorized => '未分类';

	/// zh-CN: 'Emoji 评价'
	String get reaction_menu_action => 'Emoji 评价';

	/// zh-CN: '添加评价'
	String get reaction_add => '添加评价';

	/// zh-CN: '更多'
	String get reaction_more => '更多';

	/// zh-CN: '关闭'
	String get reaction_close => '关闭';

	/// zh-CN: '取消'
	String get reaction_cancel => '取消';

	/// zh-CN: '保存'
	String get reaction_save => '保存';

	/// zh-CN: '我的评价'
	String get reaction_artist_section_title => '我的评价';

	/// zh-CN: '评价'
	String get reaction_detail_section_label => '评价';

	/// zh-CN: '仅留存（未贴 Emoji）'
	String get reaction_plain_keep_tooltip => '仅留存（未贴 Emoji）';

	/// zh-CN: '为作品添加 Emoji 评价'
	String get reaction_picker_title_artwork => '为作品添加 Emoji 评价';

	/// zh-CN: '为画师添加 Emoji 评价'
	String get reaction_picker_title_artist => '为画师添加 Emoji 评价';

	/// zh-CN: '搜索名称、Emoji 或等价标签'
	String get reaction_picker_search_hint => '搜索名称、Emoji 或等价标签';

	/// zh-CN: '最近使用'
	String get reaction_picker_recent => '最近使用';

	/// zh-CN: '没有匹配的 Emoji'
	String get reaction_picker_empty_search => '没有匹配的 Emoji';

	/// zh-CN: '已选 ${count} 项'
	String reaction_picker_selected_count({required Object count}) => '已选 ${count} 项';

	/// zh-CN: '自定义 Emoji'
	String get reaction_picker_create_custom => '自定义 Emoji';

	/// zh-CN: '新建自定义 Emoji'
	String get reaction_custom_dialog_title => '新建自定义 Emoji';

	/// zh-CN: 'Emoji 字符（如 🌟）'
	String get reaction_custom_glyph_hint => 'Emoji 字符（如 🌟）';

	/// zh-CN: '必填展示名称'
	String get reaction_custom_name_hint => '必填展示名称';

	/// zh-CN: '可选等价标签（与搜索/收藏标签互通）'
	String get reaction_custom_tag_hint => '可选等价标签（与搜索/收藏标签互通）';

	/// zh-CN: '喜爱'
	String get reaction_group_love => '喜爱';

	/// zh-CN: '画风'
	String get reaction_group_style => '画风';

	/// zh-CN: '构图'
	String get reaction_group_composition => '构图';

	/// zh-CN: '色彩'
	String get reaction_group_color => '色彩';

	/// zh-CN: '情绪'
	String get reaction_group_mood => '情绪';

	/// zh-CN: '用途'
	String get reaction_group_utility => '用途';

	/// zh-CN: '其他'
	String get reaction_group_other => '其他';

	/// zh-CN: '已移除 ${emoji} 并移出本地留存'
	String reaction_removed_with_keep_exit({required Object emoji}) => '已移除 ${emoji} 并移出本地留存';

	/// zh-CN: '已移除 ${emoji}'
	String reaction_removed({required Object emoji}) => '已移除 ${emoji}';

	/// zh-CN: '撤销'
	String get reaction_undo => '撤销';

	/// zh-CN: '已撤销评价变更'
	String get reaction_undone => '已撤销评价变更';

	/// zh-CN: 'Emoji 评价与轮盘'
	String get reaction_settings_title => 'Emoji 评价与轮盘';

	/// zh-CN: '固定方位肌肉记忆轮盘、可选第二环与留存联动'
	String get reaction_settings_subtitle => '固定方位肌肉记忆轮盘、可选第二环与留存联动';

	/// zh-CN: '打 Emoji 时同步远端收藏'
	String get reaction_settings_auto_bookmark_title => '打 Emoji 时同步远端收藏';

	/// zh-CN: '默认关闭（仅纳入本地留存）。开启后添加 Emoji 会同步收藏，移除 Emoji 不会取消收藏。'
	String get reaction_settings_auto_bookmark_desc => '默认关闭（仅纳入本地留存）。开启后添加 Emoji 会同步收藏，移除 Emoji 不会取消收藏。';

	/// zh-CN: '内圈固定槽位'
	String get reaction_settings_inner_ring => '内圈固定槽位';

	/// zh-CN: '外圈固定槽位'
	String get reaction_settings_outer_ring => '外圈固定槽位';

	/// zh-CN: '启用第二环（外圈）'
	String get reaction_settings_second_ring_title => '启用第二环（外圈）';

	/// zh-CN: '按住拖过外圈边界可触发固定方位第二环槽位'
	String get reaction_settings_second_ring_desc => '按住拖过外圈边界可触发固定方位第二环槽位';

	/// zh-CN: '槽位数量'
	String get reaction_settings_slot_count => '槽位数量';

	/// zh-CN: '扇区与越环触觉反馈'
	String get reaction_settings_haptics => '扇区与越环触觉反馈';

	/// zh-CN: '轮盘下方显示含义'
	String get reaction_settings_show_labels => '轮盘下方显示含义';

	/// zh-CN: '下方含义'
	String get reaction_settings_show_labels_short => '下方含义';

	/// zh-CN: '推特 Emoji 字体'
	String get reaction_settings_twitter_font => '推特 Emoji 字体';

	/// zh-CN: '推特字体'
	String get reaction_settings_twitter_font_short => '推特字体';

	/// zh-CN: '同步收藏'
	String get reaction_settings_auto_bookmark_short => '同步收藏';

	/// zh-CN: '第二环'
	String get reaction_settings_second_ring_short => '第二环';

	/// zh-CN: '触感'
	String get reaction_settings_haptics_short => '触感';

	/// zh-CN: '槽位与管理'
	String get reaction_settings_customize_slots => '槽位与管理';

	/// zh-CN: '试滑轮盘'
	String get reaction_settings_preview_wheel => '试滑轮盘';

	/// zh-CN: '恢复默认槽位'
	String get reaction_settings_reset => '恢复默认槽位';

	/// zh-CN: '选择槽位 #${index} 的 Emoji'
	String reaction_settings_pick_slot_title({required Object index}) => '选择槽位 #${index} 的 Emoji';

	/// zh-CN: 'Emoji 评价筛选'
	String get reaction_filter_section_title => 'Emoji 评价筛选';

	/// zh-CN: '作品评价'
	String get reaction_filter_artwork_scope => '作品评价';

	/// zh-CN: '画师评价'
	String get reaction_filter_artist_scope => '画师评价';

	/// zh-CN: '任一'
	String get reaction_filter_mode_any => '任一';

	/// zh-CN: '全部'
	String get reaction_filter_mode_all => '全部';

	/// zh-CN: '排除'
	String get reaction_filter_mode_exclude => '排除';

	/// zh-CN: '留存范围'
	String get reaction_filter_keep_scope => '留存范围';

	/// zh-CN: '全部'
	String get reaction_filter_keep_all => '全部';

	/// zh-CN: '仅留存 / 未贴 Emoji'
	String get reaction_filter_keep_plain_only => '仅留存 / 未贴 Emoji';

	/// zh-CN: '已贴 Emoji'
	String get reaction_filter_keep_reacted_only => '已贴 Emoji';

	/// zh-CN: '仅本地留存'
	String get reaction_filter_keep_only => '仅本地留存';

	/// zh-CN: '全部留存'
	String get reaction_vault_all_kept => '全部留存';

	/// zh-CN: '仅留存 / 未贴 Emoji'
	String get reaction_vault_plain_keep => '仅留存 / 未贴 Emoji';

	/// zh-CN: '动态视图'
	String get reaction_saved_views_title => '动态视图';

	/// zh-CN: '保存当前筛选为视图'
	String get reaction_saved_view_save => '保存当前筛选为视图';

	/// zh-CN: '保存视图'
	String get reaction_saved_view_save_short => '保存视图';

	/// zh-CN: '管理视图'
	String get reaction_saved_view_manage => '管理视图';

	/// zh-CN: '视图名称'
	String get reaction_saved_view_name_label => '视图名称';

	/// zh-CN: '重命名'
	String get reaction_saved_view_rename => '重命名';

	/// zh-CN: '更新为当前筛选'
	String get reaction_saved_view_update_conditions => '更新为当前筛选';

	/// zh-CN: '删除视图'
	String get reaction_saved_view_delete => '删除视图';

	/// zh-CN: '尚未保存动态视图'
	String get reaction_saved_view_empty => '尚未保存动态视图';

	/// zh-CN: '仅删除动态视图，不会影响任何 Emoji 评价或本地留存数据。'
	String get reaction_saved_view_delete_hint => '仅删除动态视图，不会影响任何 Emoji 评价或本地留存数据。';

	/// zh-CN: '已保存动态视图「${name}」'
	String reaction_saved_view_saved_toast({required Object name}) => '已保存动态视图「${name}」';

	/// zh-CN: 'Emoji 筛选视图'
	String get reaction_saved_view_default_name => 'Emoji 筛选视图';

	/// zh-CN: '批量评价'
	String get reaction_batch_add => '批量评价';

	/// zh-CN: '批量移除评价'
	String get reaction_batch_remove => '批量移除评价';

	/// zh-CN: '为已选 ${count} 件作品追加 Emoji'
	String reaction_batch_add_title({required Object count}) => '为已选 ${count} 件作品追加 Emoji';

	/// zh-CN: '追加所选 Emoji，不会覆盖各作品已有的其他评价。'
	String get reaction_batch_add_hint => '追加所选 Emoji，不会覆盖各作品已有的其他评价。';

	/// zh-CN: '从已选 ${count} 件作品移除 Emoji'
	String reaction_batch_remove_title({required Object count}) => '从已选 ${count} 件作品移除 Emoji';

	/// zh-CN: '仅显示当前选中作品已有的 Emoji 并集。'
	String get reaction_batch_remove_hint => '仅显示当前选中作品已有的 Emoji 并集。';

	/// zh-CN: '已选作品当前没有任何 Emoji 评价。'
	String get reaction_batch_remove_empty => '已选作品当前没有任何 Emoji 评价。';

	/// zh-CN: '已更新 ${count} 件作品的评价'
	String reaction_batch_apply_done({required Object count}) => '已更新 ${count} 件作品的评价';

	/// zh-CN: '多选'
	String get reaction_select_mode => '多选';

	/// zh-CN: 'Emoji 评价'
	String get reaction_quick_review_dial_label => 'Emoji 评价';

	/// zh-CN: 'Emoji 评价'
	String get reaction_sync_include_chip => 'Emoji 评价';

	/// zh-CN: '编辑自定义 Emoji'
	String get reaction_custom_edit_title => '编辑自定义 Emoji';

	/// zh-CN: 'Unicode 字符'
	String get reaction_custom_mode_unicode => 'Unicode 字符';

	/// zh-CN: '本地图片'
	String get reaction_custom_mode_image => '本地图片';

	/// zh-CN: '本地图片路径（PNG / WebP / JPG）'
	String get reaction_custom_image_ref_hint => '本地图片路径（PNG / WebP / JPG）';

	/// zh-CN: '请输入展示名称'
	String get reaction_custom_name_required => '请输入展示名称';

	/// zh-CN: '请输入 Emoji 字符或本地图片路径'
	String get reaction_custom_visual_required => '请输入 Emoji 字符或本地图片路径';

	/// zh-CN: 'Emoji 词表与展示优先级'
	String get reaction_catalog_manage_title => 'Emoji 词表与展示优先级';

	/// zh-CN: '调整排序决定卡片右上角前 3 枚展示优先级；支持自建、编辑与删除自定义 Emoji'
	String get reaction_catalog_manage_subtitle => '调整排序决定卡片右上角前 3 枚展示优先级；支持自建、编辑与删除自定义 Emoji';

	/// zh-CN: '上移'
	String get reaction_catalog_move_up => '上移';

	/// zh-CN: '下移'
	String get reaction_catalog_move_down => '下移';

	/// zh-CN: '编辑'
	String get reaction_catalog_edit => '编辑';

	/// zh-CN: '删除'
	String get reaction_catalog_delete => '删除';

	/// zh-CN: '内置'
	String get reaction_catalog_builtin_badge => '内置';

	/// zh-CN: '应用到全部作品'
	String get reaction_artist_apply_all_btn => '应用到全部作品';

	/// zh-CN: '一键应用到该画师全部作品'
	String get reaction_artist_apply_all_title => '一键应用到该画师全部作品';

	/// zh-CN: '将把画师当前的 ${emojis} 追加到已加载的 ${count} 件作品（不覆盖各作品已有评价，并自动纳入本地留存）。操作可在 5 秒内撤销。'
	String reaction_artist_apply_all_body({required Object emojis, required Object count}) => '将把画师当前的 ${emojis} 追加到已加载的 ${count} 件作品（不覆盖各作品已有评价，并自动纳入本地留存）。操作可在 5 秒内撤销。';

	/// zh-CN: '已将画师评价应用到 ${count} 件作品'
	String reaction_artist_apply_all_done({required Object count}) => '已将画师评价应用到 ${count} 件作品';

	/// zh-CN: '评分'
	String get reaction_rating_label => '评分';

	/// zh-CN: '清除评分'
	String get reaction_rating_clear => '清除评分';

	/// zh-CN: '未评分'
	String get reaction_rating_unrated => '未评分';

	/// zh-CN: '已评分 ${score}'
	String reaction_rating_set_toast({required Object score}) => '已评分 ${score}';

	/// zh-CN: '已清除评分'
	String get reaction_rating_cleared_toast => '已清除评分';

	/// zh-CN: '已清除评分并移出留存'
	String get reaction_rating_cleared_with_keep_exit => '已清除评分并移出留存';

	/// zh-CN: '已评分'
	String get reaction_vault_rated_only => '已评分';

	/// zh-CN: '评分筛选'
	String get reaction_filter_rating_title => '评分筛选';

	/// zh-CN: '全部'
	String get reaction_filter_rating_all => '全部';

	/// zh-CN: '已评分'
	String get reaction_filter_rating_rated => '已评分';

	/// zh-CN: '未评分'
	String get reaction_filter_rating_unrated => '未评分';

	/// zh-CN: '评分区间 ${min}–${max}'
	String reaction_filter_rating_range({required Object min, required Object max}) => '评分区间 ${min}–${max}';

	/// zh-CN: '按评分'
	String get reaction_sort_rating => '按评分';

	/// zh-CN: '评分'
	String get reaction_sort_rating_short => '评分';

	/// zh-CN: '评分 ${score}（点击调整）'
	String reaction_rating_badge_tooltip({required Object score}) => '评分 ${score}（点击调整）';

	/// zh-CN: '点击打分（0–10）'
	String get reaction_rating_unrated_tooltip => '点击打分（0–10）';

	/// zh-CN: '视频'
	String get x_video_label => '视频';

	/// zh-CN: '播放视频'
	String get x_video_play => '播放视频';

	/// zh-CN: '暂停'
	String get x_video_pause => '暂停';

	/// zh-CN: '后退 10 秒'
	String get x_video_backward => '后退 10 秒';

	/// zh-CN: '前进 10 秒'
	String get x_video_forward => '前进 10 秒';

	/// zh-CN: '音量'
	String get x_video_volume => '音量';

	/// zh-CN: '字幕'
	String get x_video_subtitles => '字幕';

	/// zh-CN: '播放速度'
	String get x_video_speed => '播放速度';

	/// zh-CN: '更多'
	String get x_video_more => '更多';

	/// zh-CN: '媒体信息'
	String get x_video_info => '媒体信息';

	/// zh-CN: '全屏'
	String get x_video_fullscreen => '全屏';

	/// zh-CN: '视频加载失败'
	String get x_video_error => '视频加载失败';

	/// zh-CN: '重试'
	String get x_video_retry => '重试';

	/// zh-CN: '缓冲中…'
	String get x_video_buffering => '缓冲中…';

	/// zh-CN: '站点网络策略未能保存，请检查后端连接后重试。'
	String get site_network_save_failed => '站点网络策略未能保存，请检查后端连接后重试。';

	/// zh-CN: '测速并应用最快方案'
	String get site_network_benchmark => '测速并应用最快方案';

	/// zh-CN: '正在并行测速…'
	String get site_network_benchmark_running => '正在并行测速…';

	/// zh-CN: '网络组合测速结果'
	String get site_network_benchmark_results => '网络组合测速结果';

	/// zh-CN: 'DoH'
	String get site_network_benchmark_doh => 'DoH';

	/// zh-CN: '系统 DNS'
	String get site_network_benchmark_system_dns => '系统 DNS';

	/// zh-CN: '不发送 SNI'
	String get site_network_benchmark_omit_sni => '不发送 SNI';

	/// zh-CN: '发送 SNI'
	String get site_network_benchmark_keep_sni => '发送 SNI';

	/// zh-CN: '可连接 · ${latency} 毫秒'
	String site_network_benchmark_reachable({required Object latency}) => '可连接 · ${latency} 毫秒';

	/// zh-CN: '连接失败'
	String get site_network_benchmark_unreachable => '连接失败';

	/// zh-CN: '优选'
	String get site_network_benchmark_recommended => '优选';

	/// zh-CN: '已应用'
	String get site_network_benchmark_applied_label => '已应用';

	/// zh-CN: '已应用最快方案 · ${latency} 毫秒'
	String site_network_benchmark_applied({required Object latency}) => '已应用最快方案 · ${latency} 毫秒';

	/// zh-CN: '所有网络组合均未连接成功，已保留当前策略。'
	String get site_network_benchmark_failed => '所有网络组合均未连接成功，已保留当前策略。';

	/// zh-CN: '代理地址无效，请使用 http、https 或 socks5 URL。'
	String get site_network_invalid_proxy => '代理地址无效，请使用 http、https 或 socks5 URL。';

	/// zh-CN: 'DoH 地址无效，请填写有效的 HTTPS URL。'
	String get site_network_invalid_doh => 'DoH 地址无效，请填写有效的 HTTPS URL。';
}

// Path: novelDownloadStudio
class Translations$novelDownloadStudio$zh_CN {
	Translations$novelDownloadStudio$zh_CN.internal(this._root);

	final Translations _root; // ignore: unused_field

	// Translations

	/// zh-CN: '合并为一本'
	String get merge => '合并为一本';

	/// zh-CN: '逐篇下载'
	String get individual => '逐篇下载';

	/// zh-CN: '合并下载'
	String get mergeDownload => '合并下载';

	/// zh-CN: '批量下载'
	String get batchDownload => '批量下载';

	/// zh-CN: '下载系列'
	String get downloadSeries => '下载系列';

	/// zh-CN: '书名（留空自动命名）'
	String get bookTitle => '书名（留空自动命名）';

	/// zh-CN: '智能排序'
	String get smartOrder => '智能排序';

	/// zh-CN: '按系列分组'
	String get seriesOrder => '按系列分组';

	/// zh-CN: '按作者分组'
	String get authorOrder => '按作者分组';

	/// zh-CN: '标题升序'
	String get titleAscending => '标题升序';

	/// zh-CN: '标题降序'
	String get titleDescending => '标题降序';

	/// zh-CN: '最早发布'
	String get oldestFirst => '最早发布';

	/// zh-CN: '最新发布'
	String get newestFirst => '最新发布';

	/// zh-CN: '收藏数降序'
	String get mostBookmarked => '收藏数降序';

	/// zh-CN: '字数升序'
	String get shortestFirst => '字数升序';

	/// zh-CN: '字数降序'
	String get longestFirst => '字数降序';

	/// zh-CN: '手动顺序'
	String get manualOrder => '手动顺序';

	/// zh-CN: '上移'
	String get moveUp => '上移';

	/// zh-CN: '下移'
	String get moveDown => '下移';

	/// zh-CN: '筛选小说'
	String get search => '筛选小说';

	/// zh-CN: '全选'
	String get selectAll => '全选';

	/// zh-CN: '全不选'
	String get selectNone => '全不选';

	/// zh-CN: '已选 $count / $total 篇'
	String selected({required Object count, required Object total}) => '已选 ${count} / ${total} 篇';

	/// zh-CN: '已完成 $done / $total 篇'
	String completed({required Object done, required Object total}) => '已完成 ${done} / ${total} 篇';

	/// zh-CN: '操作失败：$error'
	String failed({required Object error}) => '操作失败：${error}';

	/// zh-CN: '没有可下载的小说'
	String get empty => '没有可下载的小说';

	/// zh-CN: '重试'
	String get retry => '重试';
}

// Path: searchDatePreview
class Translations$searchDatePreview$zh_CN {
	Translations$searchDatePreview$zh_CN.internal(this._root);

	final Translations _root; // ignore: unused_field

	// Translations

	/// zh-CN: '已自动禁用预览与非会员热度排序，并切换为「最新」'
	String get dialogAutoSwitchedNonPremiumTitle => '已自动禁用预览与非会员热度排序，并切换为「最新」';

	/// zh-CN: '已自动禁用「预览」，并切换为「最新」'
	String get dialogAutoSwitchedPreviewTitle => '已自动禁用「预览」，并切换为「最新」';

	/// zh-CN: '按日期筛选时已禁用「预览」及非会员热度排序'
	String get dialogDisabledNonPremiumTitle => '按日期筛选时已禁用「预览」及非会员热度排序';

	/// zh-CN: '按日期筛选时已禁用「预览」'
	String get dialogDisabledPreviewTitle => '按日期筛选时已禁用「预览」';

	/// zh-CN: 'Pixiv 热度预览接口不支持投稿时间过滤，且非会员无法使用按热度/男女性向排序；已保留「最新」与「最早」排序。'
	String get dialogDisabledNonPremiumSubtitle => 'Pixiv 热度预览接口不支持投稿时间过滤，且非会员无法使用按热度/男女性向排序；已保留「最新」与「最早」排序。';

	/// zh-CN: 'Pixiv 热度预览接口不支持投稿时间过滤，已保留标准热度与时间排序。'
	String get dialogDisabledPreviewSubtitle => 'Pixiv 热度预览接口不支持投稿时间过滤，已保留标准热度与时间排序。';

	/// zh-CN: '按投稿时间筛选时不支持「预览」，请先将投稿时间设为不限'
	String get disabledPreviewToast => '按投稿时间筛选时不支持「预览」，请先将投稿时间设为不限';

	/// zh-CN: '按投稿时间筛选时，非会员账户不支持该热度排序，已改为使用时间排序'
	String get disabledNonPremiumPopularToast => '按投稿时间筛选时，非会员账户不支持该热度排序，已改为使用时间排序';

	/// zh-CN: '日期格式无效，请使用 YYYY-MM-DD（例如 2026-10-01）'
	String get invalidDateFormat => '日期格式无效，请使用 YYYY-MM-DD（例如 2026-10-01）';

	/// zh-CN: '开始日期不能晚于结束日期'
	String get startDateAfterEndDate => '开始日期不能晚于结束日期';

	/// zh-CN: 'Pixiv 搜索的投稿时间跨度不能超过 1 年'
	String get dateRangeExceedsOneYear => 'Pixiv 搜索的投稿时间跨度不能超过 1 年';

	/// zh-CN: '已自动屏蔽「预览」，改为按「最新」排序搜索'
	String get resultsPreviewDisabledTitle => '已自动屏蔽「预览」，改为按「最新」排序搜索';

	/// zh-CN: 'Pixiv 热度预览不支持按投稿时间筛选；如需使用预览排序，请先清除投稿时间限制。'
	String get resultsPreviewDisabledSubtitle => 'Pixiv 热度预览不支持按投稿时间筛选；如需使用预览排序，请先清除投稿时间限制。';

	/// zh-CN: '按日期筛选时已自动切换为「最新」排序'
	String get resultsNonPremiumFallbackTitle => '按日期筛选时已自动切换为「最新」排序';

	/// zh-CN: '当前非会员账号在使用投稿时间筛选时会自动绕过热度预览接口，避免日期筛选失效。'
	String get resultsNonPremiumFallbackSubtitle => '当前非会员账号在使用投稿时间筛选时会自动绕过热度预览接口，避免日期筛选失效。';

	/// zh-CN: '调整筛选'
	String get adjustFilters => '调整筛选';

	/// zh-CN: '清除投稿时间'
	String get clearDateFilter => '清除投稿时间';

	/// zh-CN: '没有找到符合条件的作品'
	String get emptyTitle => '没有找到符合条件的作品';

	/// zh-CN: '试试调整关键词、切换搜索模式或放宽筛选条件'
	String get emptySubtitle => '试试调整关键词、切换搜索模式或放宽筛选条件';

	/// zh-CN: '当前限定投稿时间「$range」下暂无匹配结果；可清除投稿时间或放宽筛选后重试'
	String emptyWithDateRange({required Object range}) => '当前限定投稿时间「${range}」下暂无匹配结果；可清除投稿时间或放宽筛选后重试';

	/// zh-CN: '返回小组件看板'
	String get backToBoard => '返回小组件看板';
}

/// The flat map containing all translations for locale <zh-CN>.
/// Only for edge cases! For simple maps, use the map function of this library.
///
/// The Dart AOT compiler has issues with very large switch statements,
/// so the map is split into smaller functions (512 entries each).
extension on Translations {
	dynamic _flatMapFunction(String path) {
		return switch (path) {
			'ptilo.download_folder_ready' => ({required Object path}) => '已创建并检查 ${path}',
			'ptilo.download_migration_needs_access' => ({required Object path}) => '已准备好 ${path}。迁移旧文件还需要在系统设置中允许访问所有文件。',
			'ptilo.download_folder_unavailable' => '无法创建下载目录，请检查存储权限和可用空间。',
			'ptilo.download_migration_no_files' => '没有找到可迁移的旧下载文件。',
			'ptilo.stage_queue' => '并发任务',
			'ptilo.stage_output' => '输出示例',
			'ptilo.stage_folder' => '默认目录',
			'ptilo.stage_overwrite' => '覆盖',
			'ptilo.stage_skip' => '跳过',
			'ptilo.stage_rename' => '另存',
			'ptilo.stage_path' => '路径模板',
			'ptilo.stage_device' => '本机',
			'ptilo.stage_granted' => '已授予',
			'ptilo.stage_unavailable' => '无需申请',
			'ptilo.stage_pending' => '尚未读取',
			'ptilo.stage_denied' => '未授予',
			'ptilo.stage_files' => '文件',
			'ptilo.stage_media' => '媒体',
			'ptilo.stage_notify' => '通知',
			'ptilo.stage_battery' => '后台',
			'ptilo.stage_install' => '安装',
			'ptilo.stage_route' => '网络路径',
			'ptilo.stage_diagnostics' => '测试直连',
			'ptilo.stage_manual' => '手动',
			'ptilo.stage_domains' => '同步内容',
			'ptilo.stage_pages' => '页码',
			'ptilo.stage_rate' => '目标刷新率',
			'ptilo.stage_peers' => '同步方向',
			'ptilo.stage_source_settings' => '站点设置',
			'ptilo.stage_login' => '登录账号',
			'ptilo.stage_import_cookie' => '导入过盾 Cookie',
			'ptilo.settings_callout' => '引线',
			'ptilo.settings_canvas' => '画布',
			'ptilo.settings_list' => '列表',
			'ptilo.settings_layers' => '图层拆解',
			'ptilo.settings_shuffle' => '换形',
			'ptilo.settings_edit_layout' => '定制布局',
			'ptilo.settings_preview' => '实时预览',
			'ptilo.settings_storage' => '存储与文件访问',
			'ptilo.settings_background' => '系统与后台运行',
			'ptilo.settings_sites' => '图源',
			'ptilo.settings_night' => 'Night 电子书阅读器',
			'ptilo.settings_profile' => '刷新率',
			'ptilo.video_player_backend' => '视频播放器',
			'ptilo.video_player_backend_description' => 'WebView 直接在内嵌网页中播放网络视频，不启动 mpv。',
			'ptilo.video_player_fushi' => 'Fushi',
			'ptilo.video_player_webview' => 'WebView（应急）',
			'ptilo.reader_handoff_previous' => '上一部作品',
			'ptilo.reader_handoff_next' => '下一部作品',
			'ptilo.reader_handoff_failed' => '未能加载作品，请重试。',
			'ptilo.reader_handoff_search' => '将搜索结果移交给 Rossi',
			'ptilo.reader_handoff_artist' => '将画师作品移交给 Rossi',
			'ptilo.reader_handoff_review' => '将本批回顾移交给 Rossi',
			'ptilo.reader_handoff_related' => '将相关作品移交给 Rossi',
			'ptilo.web_media_acknowledge' => '知道了',
			'ptilo.web_media_animated_image' => '动图',
			'ptilo.web_media_browser_title' => '网页媒体',
			'ptilo.web_media_browser_unavailable' => '网页浏览器尚未接入',
			'ptilo.web_media_browser_unavailable_detail' => 'Otoban 浏览器适配器暂不可用，请稍后重试。',
			'ptilo.web_media_invalid_page_url' => '请输入有效的 HTTP 或 HTTPS 网页地址。',
			'ptilo.web_media_rejected_item' => ({required Object ph1}) => '已跳过无法移交的媒体：${ph1}',
			'ptilo.web_media_rejections_title' => '无法移交的媒体',
			'ptilo.web_media_rejected_indexed' => ({required Object ph1, required Object ph2}) => '第 ${ph1} 项 · ${ph2}',
			'ptilo.web_media_image' => '图片',
			'ptilo.web_media_video' => '视频',
			'ptilo.web_media_reason_blob' => 'blob 地址只能在来源网页中使用，无法交给 Reader。',
			'ptilo.web_media_reason_drm' => '该媒体受 DRM 保护，无法交给 Reader。',
			'ptilo.web_media_reason_mse' => '该媒体仅由 MSE 提供，没有可直接交付的媒体地址。',
			'ptilo.web_media_reason_media_stream' => 'MediaStream 只能在来源网页中使用，无法交给 Reader。',
			'ptilo.web_media_reason_data_url' => 'Data URL 不能作为 Reader 媒体来源。',
			'ptilo.web_media_reason_unsupported_scheme' => '该媒体地址协议不受 Reader 支持。',
			'ptilo.web_media_reason_empty' => '网页没有提供可交付的媒体地址。',
			'ptilo.web_media_reason_unavailable' => '该媒体无法交付给 Reader。',
			'ptilo.performance_title' => '性能模式',
			'ptilo.performance_description' => '屏幕为 60 Hz 或更低，或 Android 开启系统省电时，会自动启用省电档。省电档减少信息流缩略图的解码内存。',
			'ptilo.performance_smooth' => '120 Hz 流畅',
			'ptilo.performance_efficient' => '60 Hz 省电',
			'ptilo.performance_auto_saver' => '当前自动使用 60 Hz 省电档，保留 120 Hz 流畅偏好。',
			'ptilo.performance_save_failed' => '未能保存性能模式，请重试。',
			'ptilo.detail_reader_release' => '松手进入全屏阅读器',
			'ptilo.detail_reader_swipe' => '继续左滑进入阅读器',
			'ptilo.detail_comment_next' => '下一条评论',
			'ptilo.recommend_history_sync' => '同步推荐历史（WebDAV）',
			'ptilo.recommend_history' => '推荐历史',
			'ptilo.recommend_history_artist_type' => '画师推荐',
			'ptilo.recommend_history_novel_type' => '小说推荐',
			'ptilo.recommend_history_manga_type' => '漫画推荐',
			'ptilo.recommend_history_illust_type' => '插画推荐',
			'ptilo.recommend_history_pages' => ({required Object count}) => '部分加载 · ${count} 页',
			'ptilo.recommend_history_artist_count' => ({required Object count}) => '${count} 位',
			'ptilo.recommend_history_novel_count' => ({required Object count}) => '${count} 篇',
			'ptilo.recommend_history_batches' => ({required Object count}) => '${count} 批',
			'ptilo.recommend_history_short_id' => ({required Object id}) => '批次 #${id}',
			'ptilo.recommend_history_other_novels' => ({required Object count}) => '另有 +${count} 篇',
			'ptilo.recommend_history_load_artists' => '读取更多已保存画师',
			'ptilo.recommend_history_load_novels' => '读取更多已保存小说',
			'ptilo.recommend_history_more_batches' => '加载更多批次',
			'ptilo.recommend_history_reload' => '重新读取',
			'ptilo.recommend_history_batch_detail' => '批次详情',
			'ptilo.recommend_history_copy_id' => '复制批次 ID',
			'ptilo.recommend_history_copy_time' => '复制毫秒时间戳',
			'ptilo.recommend_history_filter' => ({required Object query}) => '筛选条件：${query}',
			'ptilo.recommend_history_view_all' => '查看全部',
			'ptilo.recommend_history_no_batches' => '还没有推荐历史',
			'ptilo.recommend_history_local_hint' => '成功加载的推荐会按账号、按批次独立保存在本机。',
			'ptilo.recommend_history_cloud_item' => '仅同步了 ID，需联网读取内容',
			'ptilo.recommend_history_locate_scope' => '在当前账号的全部本地历史中查找。唯一匹配会直接打开；多个匹配会列出供选择。',
			'ptilo.recommend_history_locate_examples' => 'ID 可输入至少 4 位，纯数字 ID 可加 #。支持秒／毫秒时间戳或 UTC 日期时间，例如 2026-11-20 12:30。',
			'ptilo.recommend_history_locate_submit' => '查找并跳转',
			'ptilo.recommend_history_retention_hint' => '每个账号分别保留最近的批次；达到数量或时间限制时自动清理。',
			'ptilo.recommend_history_retention_count' => ({required Object count}) => '最多保留 ${count} 批',
			'ptilo.recommend_history_retention_age' => ({required Object days}) => '保留 ${days} 天',
			'ptilo.recommend_history_unlimited' => '不限',
			'ptilo.recommend_history_days' => ({required Object days}) => '${days} 天',
			'ptilo.recommend_history_save_prune' => '保存并清理',
			'ptilo.recommend_history_shaft_snapshot' => 'Shaft 首屏快照',
			'ptilo.recommend_history_shaft_imported' => '已导入 Shaft 首屏快照（不是完整推荐历史）',
			'ptilo.recommend_history_delete_scope' => '仅删除当前账号的此批次，不影响原作品与收藏。',
			'ptilo.recommend_history_clear_scope' => '仅删除当前账号的推荐历史，不影响收藏、稍后再看和浏览历史。',
			'ptilo.recommend_history_clear_picture_scope' => '仅删除当前账号的插画、漫画与画师推荐历史，不影响小说。',
			'ptilo.recommend_history_clear_novel_scope' => '仅删除当前账号的小说推荐历史，不影响其他类型或收藏。',
			'ptilo.recommend_history_clear_artist_scope' => '仅删除当前账号的画师推荐历史，不影响作品推荐历史或收藏。',
			'ptilo.recommend_history_layout' => '批次作品布局',
			'ptilo.recommend_history_layout_masonry' => '瀑布流',
			'ptilo.recommend_history_layout_grid' => '等高网格',
			'ptilo.recommend_history_layout_stream' => '单列信息流',
			'ptilo.recommend_history_locate' => '定位批次',
			'ptilo.recommend_history_locate_hint' => '批次 ID 或时间',
			'ptilo.recommend_history_retention' => '保留策略',
			'ptilo.recommend_history_max_batches' => '最多保留批次（1–5000）',
			'ptilo.recommend_history_max_age' => '最多保留天数（0 表示不限）',
			'ptilo.recommend_history_shaft' => '导入 Shaft 快照',
			'ptilo.recommend_history_clear' => '清空推荐历史',
			'ptilo.recommend_history_delete' => '删除批次',
			'ptilo.recommend_history_illust' => '插画 · 漫画 · 画师',
			'ptilo.recommend_history_artist' => '画师',
			'ptilo.recommend_history_novel' => '小说',
			'ptilo.recommend_history_count' => ({required Object count}) => '${count} 件',
			'ptilo.recommend_history_complete' => '已完整加载',
			'ptilo.recommend_history_partial' => '部分保存',
			'ptilo.recommend_history_empty' => '没有匹配的推荐批次',
			'ptilo.recommend_history_load_saved' => '读取更多已保存作品',
			'ptilo.recommend_history_continue' => '尝试联网继续此批次',
			'ptilo.recommend_history_sign_in' => '登录后查看推荐历史',
			'ptilo.recommend_history_failed' => ({required Object error}) => '推荐历史操作失败：${error}',
			'ptilo.recommend_history_copy' => '复制批次 ID 与时间戳',
			'ptilo.recommend_history_shaft_duplicate' => '此快照已导入',
			'ptilo.recommend_history_shaft_ignored' => '未导入：快照过期、格式不支持或不属于当前账号',
			'ptilo.recommend_related_source' => ({required Object title}) => '源自《${title}》推荐',
			'ptilo.recommend_related_inserted' => ({required Object count}) => '已插入 ${count} 条相关推荐',
			'ptilo.recommend_artists' => '推荐画师',
			'ptilo.recommend_artists_no_refresh' => '进入动态时不自动刷新推荐画师',
			'ptilo.recommend_artists_no_refresh_hint' => '先恢复上次的画师；只在没有记录或手动刷新时联网',
			'ptilo.recommend_artists_follow' => '关注',
			'ptilo.recommend_artists_collapse_followed' => '折叠已关注画师',
			'ptilo.recommend_artists_expand_followed' => '展开已关注画师',
			'ptilo.recommend_artists_all_followed' => '推荐画师都已关注，可在下方展开查看',
			'ptilo.recommend_auto_more' => '自动加载更多推荐',
			'ptilo.recommend_auto_more_hint' => '滚动接近列表底部时继续加载',
			'ptilo.recommend_novels' => '推荐小说',
			'ptilo.detail_title' => '作品详情',
			'ptilo.detail_untitled' => '无题',
			'ptilo.detail_page_n' => ({required Object n}) => '第 ${n} 页',
			'ptilo.detail_artist_related' => '作者·推荐',
			'ptilo.detail_related' => '相关作品推荐',
			'ptilo.detail_read' => '阅读',
			'ptilo.drag_out' => '拖出',
			'ptilo.drag_out_hint' => '按住「拖出」拖到 Finder 或编辑器，松手取消',
			'ptilo.detail_follow' => '+ 关注',
			'ptilo.detail_restore_image' => '展开主图',
			'ptilo.detail_restore_panels' => '展开详情面板',
			'ptilo.detail_toggle_panels' => '展开或收起详情',
			'ptilo.detail_comments' => '作品评论',
			'ptilo.detail_comments_empty' => '暂无评论 · 点击发表第一条评论',
			'ptilo.detail_bookmark_count' => ({required Object count}) => '收藏 ${count}',
			'ptilo.detail_view_count' => ({required Object count}) => '浏览 ${count}',
			'ptilo.detail_danmaku' => '弹幕数据源与过滤抽屉',
			'ptilo.detail_ai_compare' => 'AI 增强分屏对比',
			'ptilo.detail_reverse_search' => '以图搜图 (SauceNAO / IQDB)',
			'ptilo.detail_close' => '关闭作品详情',
			'ptilo.current_appearance_saved' => '已保存当前外观',
			'ptilo.current_appearance_save_failed' => '无法保存外观，请重试。',
			'ptilo.save_current_appearance' => '保存当前外观',
			'ptilo.a_plaintext_http_address_was_detected_credentials_could_leak_https_is_strongly_recommended' => '检测到 HTTP 明文地址，存在凭据泄露风险，强烈建议改用 HTTPS。',
			'ptilo.about_ptilo' => '关于 Ptilo',
			'ptilo.account_saved_direct_kotlin_accountrepository' => '已保存账号（直连 Kotlin AccountRepository）',
			'ptilo.activefiltercount_filters_on' => ({required Object ph1}) => '已开 ${ph1} 项',
			'ptilo.adaptive' => '自适应',
			'ptilo.adaptive_long_strip' => '自适应长条',
			'ptilo.add' => '添加',
			'ptilo.add_mute' => '添加屏蔽',
			'ptilo.add_new_account_refresh_token_pkce_oauth' => '添加新账号（Refresh Token / PKCE OAuth）',
			'ptilo.add_to_bookmarks' => '加入收藏',
			'ptilo.add_to_local_keep' => '加入本地留存 Keep',
			'ptilo.add_to_watch_later' => '加入稍后再看',
			'ptilo.added_to_watch_later' => '已加稍后再看',
			'ptilo.adding_or_removing_muted_tags_syncs_to_the_kotlin_backend_and_all_feeds_in_real_time' => '添加或删除屏蔽标签将实时同步至 Kotlin 后端与所有信息流',
			'ptilo.ai_artwork_filter' => 'AI 作品过滤',
			'ptilo.ai_only' => '仅看 AI',
			'ptilo.aligned_with_original_ptilocardssettingspane_overlay_bottom_bar_pure_image' => '对齐原版 PtiloCardsSettingsPane（叠层 / 下方栏 / 纯图）',
			'ptilo.aligned_with_the_original_ptilobrowsesettingspane_core_switches' => '对齐原版 PtiloBrowseSettingsPane 核心开关',
			'ptilo.all' => '全部',
			'ptilo.all_ages_only' => '仅全年龄',
			'ptilo.all_allcount' => ({required Object ph1}) => '全部 ${ph1}',
			'ptilo.all_comments' => '全部评论',
			'ptilo.all_comments_total' => ({required Object ph1}) => '全部评论（${ph1}）',
			'ptilo.allow_the_search_panel_to_open_as_a_bubble_workspace' => '搜索面板允许以气泡工作区打开',
			'ptilo.amoled_pure_black' => 'AMOLED 纯黑',
			'ptilo.amoled_pure_black_background' => 'AMOLED 纯黑背景',
			'ptilo.android_kotlin_bridge_call_failed' => 'Android Kotlin 桥接调用失败',
			'ptilo.android_kotlin_bridge_request_timed_out_method' => ({required Object ph1}) => 'Android Kotlin 桥接请求超时: ${ph1}',
			'ptilo.android_kotlin_bridge_returned_an_empty_response' => 'Android Kotlin 桥接返回空响应',
			'ptilo.app_api_custom_proxy_pxveapi_appapiproxy' => 'App API 自定义代理 (PxveAPI / appApiProxy)',
			'ptilo.appearance_details' => '外观与详情',
			'ptilo.appearance_theme' => '外观与主题',
			'ptilo.apply' => '应用',
			'ptilo.apply_filters' => '应用筛选',
			'ptilo.apply_template' => '应用模板',
			'ptilo.arknights' => '明日方舟',
			'ptilo.art' => '画',
			'ptilo.art_artistname_artworks' => ({required Object ph1}) => '${ph1} 作品',
			'ptilo.art_artistname_swipe_down_to_switch_pull_deep_to_expand_phase_name' => ({required Object ph1, required Object ph2}) => '${ph1} · 下滑切换 / 深拉展开（${ph2}）',
			'ptilo.artist_homepage' => '画师主页',
			'ptilo.artist_homepage_portfolio' => '画师主页与作品集',
			'ptilo.artist_workspace' => '画师工作区',
			'ptilo.artist_workspace_bookmarks' => '公开收藏',
			'ptilo.artist_workspace_info' => '资料',
			'ptilo.artist_workspace_count' => ({required Object label, required Object count}) => '${label} ${count}',
			'ptilo.artist_workspace_layout' => '切换作品布局',
			'ptilo.artist_workspace_masonry' => '瀑布流',
			'ptilo.artist_workspace_select' => '多选作品',
			'ptilo.artist_workspace_finish_selection' => '退出多选',
			'ptilo.artist_workspace_download' => '下载',
			'ptilo.artist_workspace_search' => '在该画师作品中搜索',
			'ptilo.artist_workspace_follow' => '关注画师',
			'ptilo.artist_workspace_unfollow' => '取消关注画师',
			'ptilo.artist_workspace_float' => '切换悬浮窗口',
			'ptilo.artist_workspace_empty' => '这一栏暂无公开内容',
			'ptilo.artist_workspace_error' => '部分画师内容加载失败',
			'ptilo.artist_workspace_following' => '关注',
			'ptilo.artist_workspace_bio' => '作者简介',
			'ptilo.artist_workspace_bio_expand' => '展开全部简介',
			'ptilo.artist_workspace_bio_collapse' => '收起简介',
			'ptilo.artist_workspace_basics' => '基础资料',
			'ptilo.artist_workspace_posts' => '帖子',
			'ptilo.artist_workspace_links' => '链接',
			'ptilo.artist_workspace_announcements' => '公告',
			'ptilo.artist_workspace_account' => '账号',
			'ptilo.artist_workspace_region' => '地区',
			'ptilo.artist_workspace_website' => '个人网站',
			'ptilo.artist_workspace_mute' => '屏蔽该作者的作品',
			'ptilo.artist_workspace_mute_description' => '在信息流与搜索结果中隐藏该作者的作品',
			'ptilo.artist_open_pixiv' => '跳转 Pixiv',
			'ptilo.artist_open_pixiv_uid' => ({required Object uid}) => '跳转 Pixiv (UID: ${uid})',
			'ptilo.artist_search_on_pixiv' => '在 Pixiv 搜索该画师',
			'ptilo.artist_platform_identities' => '关联平台与身份 ID',
			'ptilo.artist_platform_identities_empty' => '暂未采集到其他平台账号，点击上方图标可前往 Pixiv 检索',
			'ptilo.artist_aliases' => '已知别名',
			'ptilo.artist_platform_inactive' => '已停用/不活跃',
			'ptilo.artist_copy_platform_id' => '复制平台 ID',
			'ptilo.artist_copied_platform_id' => ({required Object platform, required Object id}) => '已复制 ${platform} ID：${id}',
			'ptilo.artwork_api_probe' => '作品 API 探测',
			'ptilo.artwork_api_probe_illustid' => ({required Object ph1}) => '作品 API 探测 · #${ph1}',
			'ptilo.artwork_comment_danmaku_sources_spam_filter' => '作品评论弹幕数据源与垃圾过滤',
			'ptilo.artwork_detail_expansion_expressive_motion' => '作品详情展开方式与 Expressive 动效',
			'ptilo.artwork_detail_response_fetched_successfully' => '已成功获取作品详情响应',
			'ptilo.artwork_id_optional_sign_in_required' => '作品 ID（选填，需登录）',
			'ptilo.artworks_loaded' => '已载入作品',
			'ptilo.artworks_per_batch' => '每批作品数量',
			'ptilo.assets_behavior_distribution' => '资产与行为分布',
			'ptilo.authorization_code_exchange_failed_err' => ({required Object ph1}) => '授权码交换失败：${ph1}',
			'ptilo.authorname_chapters_length_chapters' => ({required Object ph1, required Object ph2}) => '${ph1} · 共 ${ph2} 话',
			'ptilo.auto_advance_to_the_next_batch_after_the_current_one_completes' => '完成当前批次后自动前进至下一批',
			'ptilo.auto_carousel_notifications_quick_components' => '自动轮播通知与快捷组件',
			'ptilo.auto_follow_workspace' => '自动跟随工作空间',
			'ptilo.auto_next_batch_after_completion' => '完成后自动下一批',
			'ptilo.auto_retry_when_image_loading_stalls' => '图片加载卡顿时自动重试',
			'ptilo.autotext_following_feed_unread_backlog_cleanup' => ({required Object ph1}) => '${ph1} · 关注动态与未读积压清理',
			'ptilo.back' => '返回',
			'ptilo.back_one_level' => '返回上一层',
			'ptilo.back_one_level_2' => '返回上一级',
			'ptilo.back_to_category' => '返回分类',
			'ptilo.back_to_network_settings' => '返回网络设置',
			'ptilo.back_to_previous_batch' => '回到上一批',
			'ptilo.back_to_top' => '回到顶部',
			'ptilo.backend_responded_successfully' => '后端响应成功',
			'ptilo.batch_controller_batchindex_controller_batchhistorycount' => ({required Object ph1, required Object ph2}) => '批次 ${ph1}/${ph2}',
			'ptilo.batch_novel_merge_studio' => '批量小说合并工作室',
			'ptilo.batch_novel_merge_studio_ordered_length_works' => ({required Object ph1}) => '批量小说合并工作室（${ph1} 篇）',
			'ptilo.batchsize_images' => ({required Object ph1}) => '${ph1} 张',
			'ptilo.bento_detail_center_carousel_danmaku_zero_outer_scroll_solving' => '便当详情（居中轮播 + 弹幕 + 零外滚求解）',
			'ptilo.body_font_size' => '正文字号',
			'ptilo.bookmark' => '收藏',
			'ptilo.bookmark_artworks_privately_by_default' => '默认以私密方式收藏作品',
			'ptilo.bookmark_back_to_top_v_watch_later_back_test_record' => '○ 收藏 · > 回顶 · V 稍后再看 · ← 返回 · 测试与录制',
			'ptilo.bookmark_this_artwork' => '收藏当前作品',
			'ptilo.bookmarked' => '已收藏',
			'ptilo.bookmarked_art_bookmarkcount_art_pagecount_images' => ({required Object ph1, required Object ph2}) => '收藏 ${ph1} · ${ph2} 张',
			'ptilo.bookmarked_controller_bookmarkedids_length_watch_later_controller_watchlateritems_length' => ({required Object ph1, required Object ph2}) => '收藏 ${ph1} · 稍后再看 ${ph2}',
			'ptilo.bookmarks_bookmarks_length' => ({required Object ph1}) => '收藏 ${ph1}',
			'ptilo.bookmarks_controller_activebookmarklist_length' => ({required Object ph1}) => '藏 ${ph1}',
			'ptilo.bookmarks_footprints' => '收藏与足迹',
			'ptilo.bookmarks_local_keep_watch_later_muted' => '收藏 · 本地留存 Keep · 稍后再看 · 屏蔽',
			'ptilo.bookmarks_mutes' => '收藏与屏蔽',
			'ptilo.bookmarks_watch_later_browse_history' => '收藏 · 稍后再看 · 浏览历史',
			'ptilo.bound_controller_gesturebindings_length' => ({required Object ph1}) => '已绑 ${ph1} 项',
			'ptilo.branch' => '分支',
			'ptilo.bridge_rpc_diagnostic_output' => 'Bridge RPC 诊断输出',
			'ptilo.browse_behavior_tag_preferences_and_engine_status' => '浏览行为、标签偏好与内核状态',
			'ptilo.browse_filter' => '浏览过滤',
			'ptilo.browse_history' => '浏览历史',
			'ptilo.browse_history_c_browsehistory_length' => ({required Object ph1}) => '浏览历史 (${ph1})',
			'ptilo.browse_history_c_browsehistory_length_2' => ({required Object ph1}) => '浏览历史共 ${ph1} 项',
			'ptilo.browsing_the_public_tour_feed' => '当前浏览公开导览流',
			'ptilo.bubble_workspace_current_displaytitle_keep_alive_running_back_stack_depth_c_bubbles_focusstack_length' => ({required Object ph1, required Object ph2}) => '气泡工作区「${ph1}」保活运行中 · 回退栈深度：${ph2}',
			'ptilo.bubble_workspace_current_displaytitle_keep_alive_running_tapping_a_novel_entry_fetches_the_full_text_via_the_pure_kotlin_backend' => ({required Object ph1}) => '气泡工作区「${ph1}」保活运行中 · 点击小说条目后将自动经纯血 Kotlin 后端拉取完整正文。',
			'ptilo.bypass_app_and_system_proxies' => '绕过应用和系统代理',
			'ptilo.bypass_direct_via_custom_doh_sni_reusing_the_pixez_flutter_scheme' => '通过自定义 DoH + SNI 绕过直连，复用 PixEz-Flutter 方案。',
			'ptilo.call_failed' => '调用失败',
			'ptilo.cancel' => '取消',
			'ptilo.cancel_keep' => '取消留存 Keep',
			'ptilo.candidate_direct_ip_pool' => '候选直连 IP 池',
			'ptilo.card_info_overlay_multi_image_carousel' => '卡片信息叠层与多图轮播',
			'ptilo.card_ratio' => '卡片比例',
			'ptilo.card_stack' => '卡片栈',
			'ptilo.card_stack_feel_live_test_area' => '卡片栈手感实时测试区',
			'ptilo.card_stack_review' => '卡片栈回顾',
			'ptilo.card_stack_spatial_review_engine_stackreviewengine' => '卡片栈空间回顾引擎（StackReviewEngine）',
			'ptilo.card_switch_threshold' => '切卡阈值',
			'ptilo.carousel_interval' => '轮播间隔',
			'ptilo.carousel_pulseinterval_s' => ({required Object ph1}) => '轮播中 · ${ph1}s',
			'ptilo.catch_up_on_followed_artist_updates_and_historical_bookmarks' => '补看关注画师更新与历史收藏',
			'ptilo.category_routing_save_enabled' => '已开启分类分流保存',
			'ptilo.chapter_i_1_item_title_item_authorname' => ({required Object ph1, required Object ph2, required Object ph3}) => '=== 第 ${ph1} 章：${ph2}（${ph3}）===',
			'ptilo.chinese' => '中文',
			'ptilo.choose_webdav_or_your_own_github_repo_data_never_passes_through_a_third_party' => '选择 WebDAV 或自有 GitHub 仓库，数据不经过第三方中转',
			'ptilo.clear_search_text' => '清空搜索文字',
			'ptilo.clear_settings_search' => '清空设置搜索',
			'ptilo.click_any_card_to_focus_and_return_to_the_stack' => '点击任意卡片即可聚焦并回到堆叠',
			'ptilo.click_export_json_to_view_or_paste_a_config_json_and_click_import_restore' => '点击「导出 JSON」查看，或粘贴配置 JSON 后点击「导入恢复」',
			'ptilo.clipboard_json' => '剪贴板 JSON',
			'ptilo.close' => '关闭',
			'ptilo.close_this_bubble' => '关闭此气泡',
			'ptilo.closed' => '已关闭',
			'ptilo.cloud_bookmark' => '云端收藏',
			'ptilo.cloud_bookmarks_bookmarked_length' => ({required Object ph1}) => '云端收藏 (${ph1})',
			'ptilo.cloud_sync' => '云同步',
			'ptilo.cloud_sync_syncing' => '正在云同步…',
			'ptilo.cloud_sync_succeeded' => '云同步成功',
			'ptilo.cloud_sync_failed_short' => '云同步失败',
			'ptilo.cloud_sync_pending_n' => ({required Object ph1}) => '${ph1} 条待同步',
			'ptilo.cloud_sync_overwrote_local_title' => '云端同步覆盖了本地设置',
			'ptilo.cloud_sync_overwrote_local_detail' => ({required Object ph1, required Object ph2}) => '${ph1} 等 ${ph2} 项已被云端值替换（冲突策略：以云端为准）',
			'ptilo.notify_merged_suffix' => ({required Object ph1}) => '，另有 ${ph1} 次同类提示',
			'ptilo.cloud_sync_failed_e' => ({required Object ph1}) => '云同步失败：${ph1}',
			'ptilo.cloud_sync_is_not_enabled_choose_webdav_jianguoyun_nextcloud_alist_compatible_or_a_github_private_repo_above' => '当前未启用云端同步。请在上方选择 WebDAV（兼容坚果云 / Nextcloud / Alist）或 GitHub 私有仓库。',
			'ptilo.collapse_all_widget_fields_length_fields' => ({required Object ph1}) => '收起全部 ${ph1} 项字段',
			'ptilo.collapse_raw_logs' => '收起原始日志',
			'ptilo.collapse_stack' => '收起堆叠',
			'ptilo.column_density' => '列密度：',
			'ptilo.comfortable' => '舒适',
			'ptilo.comments_comments_length_localcomments_length' => ({required Object ph1}) => '评论（${ph1}）',
			'ptilo.compact' => '紧凑',
			'ptilo.compact_icon_mode' => '紧凑图标模式',
			'ptilo.compact_icons' => '紧凑图标',
			'ptilo.completed_reports_length_direct_backend_probes' => ({required Object ph1}) => '共完成 ${ph1} 项直连与后端探测',
			'ptilo.concurrent_threads' => ({required Object ph1}) => '${ph1} 线程',
			'ptilo.concurrent_threads_animated_format_category_routing' => '并发线程、动图格式与分类分流',
			'ptilo.concurrent_threads_ugoirafmt' => ({required Object ph1, required Object ph2}) => '${ph1} 线程 · ${ph2}',
			'ptilo.config_json_copied_to_clipboard' => '已复制配置 JSON 到剪贴板',
			'ptilo.conflict_merge_strategy' => '冲突合并策略',
			'ptilo.connection_direct' => '连接方式与直连',
			'ptilo.connection_method' => '连接方式',
			'ptilo.connection_storage_system' => '连接、存储与系统',
			'ptilo.connection_test_failed_e' => ({required Object ph1}) => '连接测试失败：${ph1}',
			'ptilo.connectivity_dns_tls_diagnostics' => '连通性、DNS 与 TLS 诊断',
			'ptilo.control_detail_page_scrolling_danmaku_sources_and_shaft_spam_interception' => '控制详情页滚动弹幕来源与 Shaft 垃圾评论拦截',
			'ptilo.control_search_quick_review_and_other_special_panels_opening_as_single_instance_floating_bubbles' => '控制搜索、快速回顾等特殊面板以单实例悬浮气泡打开',
			'ptilo.controller_mutedtags_length_mutes' => ({required Object ph1}) => '${ph1} 条屏蔽',
			'ptilo.controller_spotlightarticles_length_featured_illustration_specials' => ({required Object ph1}) => '${ph1} 篇插画精选特辑',
			'ptilo.copied_e_1_search_link' => ({required Object ph1}) => '已复制 ${ph1} 检索链接',
			'ptilo.copy' => '复制',
			'ptilo.copy_logs' => '复制日志',
			'ptilo.copy_search_link' => '复制检索链接',
			'ptilo.copy_sign_in_link' => '复制登录链接',
			'ptilo.corner_radius_cornerdp_dp_controller_cardaspectmode_label' => ({required Object ph1, required Object ph2}) => '圆角 ${ph1}dp · ${ph2}',
			'ptilo.create_default_private_repo' => '新建默认私有仓库',
			'ptilo.create_tag_pool' => '创建标签池',
			'ptilo.creating_default_private_repo' => '正在创建默认私有仓库...',
			'ptilo.credentials_are_stored_only_in_local_restricted_storage_and_never_exported_with_config_jianguoyun_enables_manifest_fingerprint_protection_automatically' => '凭据仅保存在本机受限存储中，永不随配置导出；坚果云自动启用清单指纹保护。',
			'ptilo.credits_open_source_license' => '致谢与开源协议',
			'ptilo.critically_damped_spring_dampingratio_1_0_and_dual_threshold_expand_tuning' => '临界阻尼弹簧（dampingRatio ≥ 1.0）与双阈值展开调节',
			'ptilo.cross_site_sources_pixiv_prisma_c_enabledexternalsources_length_sites_inherited' => ({required Object ph1}) => '跨站图源（Pixiv + Prisma 继承 ${ph1} 站）',
			'ptilo.curator_picks_monthly_high_quality_selection_monthlyworks_length' => ({required Object ph1}) => '站长推荐 · 月度高质量精选 · ${ph1} 张',
			'ptilo.current' => '当前',
			'ptilo.current_dark' => '当前：深色',
			'ptilo.current_light' => '当前：浅色',
			'ptilo.current_widget_currentbinding' => ({required Object ph1}) => '当前：${ph1}',
			'ptilo.currently_active' => '当前激活',
			'ptilo.currently_in_protocol_loopback_mode_offline_test_no_daemon' => '当前处于协议回环模式（离线测试/无守护进程）',
			'ptilo.custom_image_reverse_proxy_prefix_customimagehost' => '自定义图片反代前缀 (customImageHost)',
			'ptilo.custom_path_templates_with_one_click_rollback_to_the_previous_template' => '自定义路径模板，支持一键回滚至上一模板',
			'ptilo.custom_reverse_proxy' => '自定义反代',
			'ptilo.danbooru_gelbooru_moebooru_e621_independent_proxies_blacklists' => 'Danbooru / Gelbooru / Moebooru / e621 · 独立代理与黑名单',
			'ptilo.danmaku_sources_filter_controls' => '弹幕数据源与过滤控制',
			'ptilo.danmaku_src_label' => ({required Object ph1}) => '弹幕·${ph1}',
			'ptilo.danmaku_switch' => '弹幕开关',
			'ptilo.dark' => '深色',
			'ptilo.dark_mode' => '深色模式',
			'ptilo.data_center' => '数据中心',
			'ptilo.data_statistics_performance_monitoring_center' => '数据统计与性能监控中心',
			'ptilo.decrease_font_size' => '减小字号',
			'ptilo.decrease_font_size_2' => '缩小字号',
			'ptilo.derived_from_the_kotlin_domain_model_every_change_is_written_back_to_the_kotlin_backend_in_real_time' => '由 Kotlin 领域模型自动派生，所有改动实时回写 Kotlin 后端持久化',
			'ptilo.desktop_sidebar_middle_notifications_mobile_top_bar_micro_capsules_and_auto_carousel_rhythm' => '桌面侧栏中部通知、移动端顶栏微胶囊与自动轮播节奏',
			'ptilo.desktop_sidebar_middle_notifications_mobile_top_bar_micro_capsules_and_button_stacks' => '桌面侧栏中部通知 · 移动端顶栏微胶囊与按钮堆叠',
			'ptilo.desktop_tablet_three_form_sidebar_adr_0009' => '桌面/平板三形态侧栏（ADR-0009）',
			'ptilo.detaillabel_shape_motion' => ({required Object ph1}) => '${ph1} · 形状动效',
			'ptilo.detected_a_webdav_account_configured_for_sharedwebdav_sourcedisplayname' => ({required Object ph1}) => '检测到 ${ph1} 已配置 WebDAV 账户',
			'ptilo.diagnostic_call_failed_e' => ({required Object ph1}) => '诊断调用失败：${ph1}',
			'ptilo.dialect_translation_c_activetranslatedquery_requestpreview' => ({required Object ph1}) => '方言转译：${ph1}',
			'ptilo.direct' => '直连',
			'ptilo.direct_doh_timeout' => '直连、DoH 与超时',
			'ptilo.direct_effectivedirect_on_off' => ({required Object ph1}) => '直连 ${ph1}',
			'ptilo.direct_fallback_only_for_official_pixiv_domains_custom_proxies_unaffected' => '仅对 Pixiv 官方域名启用直连回退，不影响自定义代理',
			'ptilo.direct_is_off_using_standard_https' => '直连已关闭，使用标准 HTTPS。',
			'ptilo.direct_is_on_available_transport_is_chosen_per_request' => '直连已开启，按请求自动选择可用传输。',
			'ptilo.direct_mode_autofuckchina' => '免翻直连模式 (autoFuckChina)',
			'ptilo.direct_no_proxy' => '直连（无代理）',
			'ptilo.direct_off' => '直连关',
			'ptilo.direct_route_solving' => '直连路由求解',
			'ptilo.directory_naming_templates_ugoira' => '目录、命名模板与动图',
			'ptilo.dns_pollution_quic_tls_cdn_nodes_image_download_artwork_api' => 'DNS 污染、QUIC/TLS、CDN 节点、图片下载与作品 API',
			'ptilo.dock_left' => '左侧停靠',
			'ptilo.dock_navigation' => 'Dock 与导航',
			'ptilo.dock_navigation_bar_customization' => 'Dock 与导航栏定制',
			'ptilo.dock_right' => '右侧停靠',
			'ptilo.dome_expand' => '圆顶展开',
			'ptilo.done' => '完成',
			'ptilo.done_completed' => ({required Object ph1}) => '完成 ${ph1}',
			'ptilo.done_completed_active_active_failed_failed' => ({required Object ph1, required Object ph2, required Object ph3}) => '完成 ${ph1} · 进行中 ${ph2} · 失败 ${ph3}',
			'ptilo.download_center_reversible_template_migration' => '下载中心 · 可逆模板迁移',
			'ptilo.download_config' => '下载配置',
			'ptilo.download_original' => '下载原图',
			'ptilo.download_queue' => '下载队列',
			'ptilo.downloading_active' => ({required Object ph1}) => '下载中 ${ph1}',
			'ptilo.downloadpathplanner_naming_templates_reversible_migration' => 'DownloadPathPlanner 命名模板与可逆迁移',
			'ptilo.downloadpathplanner_path_template' => 'DownloadPathPlanner 路径模板',
			'ptilo.downloads_controller_downloadtasks_length' => ({required Object ph1}) => '下 ${ph1}',
			'ptilo.drag_up_down_to_test_stack_physics_last_target_lasttarget_name' => ({required Object ph1}) => '上下拖拽测试栈物理手感（上次落点：${ph1}）',
			'ptilo.dragging' => '拖拽中',
			'ptilo.draw_a_trajectory_or_press_a_shortcut_key' => '请绘制轨迹或按下快捷键...',
			'ptilo.e_g_i_pixiv_re' => '例如 i.pixiv.re',
			'ptilo.edit_source_site_sitename' => ({required Object ph1}) => '编辑图源站点 · ${ph1}',
			'ptilo.edit_widgets' => '编辑小组件',
			'ptilo.enable_automatic_background_sync' => '启用自动后台同步',
			'ptilo.enable_card_stack_spatial_review_mode' => '启用卡片栈空间回顾模式',
			'ptilo.enable_doh_secure_dns_resolution_usesecuredns' => '启用 DoH 安全 DNS 解析 (useSecureDns)',
			'ptilo.bypass_system_proxy_bypasssystemproxy' => '直连时绕过系统代理 (bypassSystemProxy)',
			'ptilo.bypass_system_proxy_desc' => '开启后 ECH / No-SNI 直连不经系统或环境代理，避开 TUN 假 IP；关闭则走系统代理隧道并由代理解析域名',
			'ptilo.enable_global_single_stroke_gesture_command' => '启用全局单笔手势命令',
			'ptilo.enable_lightweight_on_device_translation' => '启用端侧轻量翻译',
			'ptilo.enable_predictive_back_gesture_predictive_back' => '启用预测性返回手势（Predictive Back）',
			'ptilo.enable_pulse_hub' => '启用脉搏中枢（Pulse Hub）',
			'ptilo.enable_pure_black_base_surfaces_in_dark_mode' => '深色模式下启用纯黑底层表面',
			'ptilo.enable_shaft_spam_comment_filter' => '启用 Shaft 垃圾评论过滤',
			'ptilo.enable_shaft_spam_non_text_comment_filter' => '启用 Shaft 垃圾评论与非文字评论过滤',
			'ptilo.enabled' => '已开启',
			'ptilo.enabled_2' => '已启用',
			'ptilo.enabledboorucount_sites_enabled_independent_proxy_direct' => ({required Object ph1}) => '已启用 ${ph1} 站 · 独立代理/直连',
			'ptilo.enabledexternalcount_sites_enabled' => ({required Object ph1}) => '已启用 ${ph1} 站',
			'ptilo.end_batch' => '结束批次',
			'ptilo.end_the_current_batch' => '结束当前批次？',
			'ptilo.engine' => '引擎',
			'ptilo.enter_a_positive_integer_id' => '请输入正整数 ID',
			'ptilo.enter_a_seed_tag_e_g_ptilopsis_arknights' => '输入种子标签（如 ptilopsis_(arknights)）',
			'ptilo.enter_tags_to_mute_auto_synced_to_the_kotlin_backend' => '输入要屏蔽的标签（自动同步至 Kotlin 后端）',
			'ptilo.enter_the_tag_name_to_mute' => '输入要屏蔽的标签名',
			'ptilo.entry_mode_label' => ({required Object ph1}) => '入口:${ph1}',
			'ptilo.expand_all_widget_fields_length_fields' => ({required Object ph1}) => '展开全部 ${ph1} 项字段',
			'ptilo.expand_desktop_sidebar_text_labels' => '展开桌面侧栏文字标签',
			'ptilo.expand_full_page' => '展开完整页面',
			'ptilo.expand_raw_logs' => '展开原始日志',
			'ptilo.expand_space' => '展开空间',
			'ptilo.export_data_zip' => '导出数据（ZIP）',
			'ptilo.export_failed_e' => ({required Object ph1}) => '导出失败：${ph1}',
			'ptilo.export_followed_artist_list' => '导出关注画师清单',
			'ptilo.export_json' => '导出 JSON',
			'ptilo.export_only_the_me_discover_data_center_recommended_artists_arrangement_json' => '仅导出我的 / 发现 / 数据中心 / 推荐画师的排布配置（JSON）',
			'ptilo.export_widget_layout_only' => '单独导出小组件布局',
			'ptilo.exporting_widget_layout_json' => '正在导出小组件布局 JSON...',
			'ptilo.extract_and_restore_the_arrangement_from_a_standalone_widget_json_or_a_full_ptilo_settings_json' => '从独立小组件 JSON 或完整 Ptilo 设置 JSON 中提取并恢复排布',
			'ptilo.extracting_and_restoring_widget_layout_from_json' => '正在从 JSON 提取并恢复小组件布局...',
			'ptilo.failed' => '失败',
			'ptilo.download_strip_downloading' => '下载中',
			'ptilo.download_strip_paused' => '已暂停',
			'ptilo.download_strip_completed' => '已完成，点击打开',
			'ptilo.download_strip_open' => '打开',
			'ptilo.download_center_all' => '全部',
			'ptilo.download_center_downloading' => '下载中',
			'ptilo.download_center_waiting' => '等待中',
			'ptilo.download_center_paused' => '已暂停',
			'ptilo.download_center_failed' => '失败',
			'ptilo.download_center_remaining' => '剩余',
			'ptilo.download_center_downloaded' => '已下载',
			'ptilo.download_center_storage' => '占用',
			'ptilo.download_center_group_none' => '不分组',
			'ptilo.download_center_group_work' => '按作品',
			'ptilo.download_center_group_source' => '按来源',
			'ptilo.download_center_resume_all' => '全部开始',
			'ptilo.download_center_pause_all' => '全部暂停',
			'ptilo.download_center_cancel_all' => '全部取消',
			_ => null,
		} ?? switch (path) {
			'ptilo.download_center_retry_failed' => '重试失败',
			'ptilo.download_center_clear_completed' => '清理已完成',
			'ptilo.download_center_open' => '打开',
			'ptilo.download_center_open_folder' => '打开所在目录',
			'ptilo.download_center_copy_path' => '复制路径',
			'ptilo.download_center_delete_record' => '删除记录',
			'ptilo.download_center_delete_with_files' => '删除记录和文件',
			'ptilo.download_center_error_detail' => '失败详情',
			'ptilo.download_center_copied' => '已复制路径',
			'ptilo.download_center_speed' => '速度',
			'ptilo.download_center_delete_confirm_title' => '删除记录和文件？',
			'ptilo.download_center_delete_confirm_body' => '本地文件（目录会连同内容）将被永久删除，无法恢复：',
			'ptilo.download_center_cancel' => '取消',
			'ptilo.download_center_confirm_delete' => '删除',
			'ptilo.download_center_clear_completed_confirm_title' => '清理已完成任务记录？',
			'ptilo.download_center_clear_completed_confirm_body' => ({required Object count}) => '将从当前队列移除 ${count} 条已完成任务记录。本地已下载的文件不会被删除，所有记录仍会保留在「下载记录」中供随时查看或重新下载。',
			'ptilo.download_center_clear_completed_confirm_action' => '确认清理',
			'ptilo.download_center_cleared_notice_title' => '已清理已完成记录',
			'ptilo.download_center_cleared_notice_body' => ({required Object count}) => '共移除 ${count} 项，本地文件已保留，可在「下载记录」中查看或重下',
			'ptilo.download_center_redownload' => '重新下载',
			'ptilo.download_history_tab' => '下载记录',
			'ptilo.download_history_stats_pill' => ({required Object count}) => '记录 ${count}',
			'ptilo.download_history_search_hint' => '搜索标题、ID、来源或路径',
			'ptilo.download_history_filter_all' => '全部',
			'ptilo.download_history_filter_exists' => '本地可用',
			'ptilo.download_history_filter_missing' => '文件缺失',
			'ptilo.download_history_clear_action' => '清空记录',
			'ptilo.download_history_clear_confirm_title' => '清空下载记录？',
			'ptilo.download_history_clear_confirm_body' => ({required Object count}) => '将清空 ${count} 条下载记录。本地已下载的文件不会被删除，但清空后将无法再从此列表查找或一键重新下载。',
			'ptilo.download_history_clear_confirm_action' => '确认清空',
			'ptilo.download_history_cleared_notice' => ({required Object count}) => '已清空 ${count} 条下载记录（本地文件已保留）',
			'ptilo.download_history_status_exists' => '本地文件可用',
			'ptilo.download_history_status_missing' => '本地文件已移除',
			'ptilo.download_history_status_failed' => '上次失败',
			'ptilo.download_history_status_cancelled' => '已取消',
			'ptilo.download_history_count_badge' => ({required Object count}) => '已下 ${count} 次',
			'ptilo.download_history_empty' => '暂无匹配的下载记录',
			'ptilo.download_history_empty_shortcut' => ({required Object count}) => '查看下载记录 (${count})',
			'ptilo.download_history_delete_entry' => '删除此条记录',
			'ptilo.download_history_view_detail' => '查看作品详情',
			'ptilo.download_history_merged_local_only' => '该条目为本地合并小说导出产物，无法从单一远端源直接重新下载',
			'ptilo.download_history_redownload_started' => '正在重新下载',
			'ptilo.download_history_redownload_completed' => '重新下载完成',
			'ptilo.download_history_redownload_failed' => '重新下载失败',
			'ptilo.download_history_cleared_from_queue' => '已移出队列',
			'ptilo.download_history_just_now' => '刚刚',
			'ptilo.download_history_minutes_ago' => ({required Object count}) => '${count} 分钟前',
			'ptilo.download_history_hours_ago' => ({required Object count}) => '${count} 小时前',
			'ptilo.download_history_yesterday' => ({required Object time}) => '昨天 ${time}',
			'ptilo.failed_failed' => ({required Object ph1}) => '失败 ${ph1}',
			'ptilo.failed_to_reuse_the_creds_sourcedisplayname_webdav_account_e' => ({required Object ph1, required Object ph2}) => '复用 ${ph1} WebDAV 账户失败：${ph2}',
			'ptilo.favorite_tags_controller_favoritetags_length' => ({required Object ph1}) => '收藏标签（${ph1}）',
			'ptilo.featured_comments_widget_comments_length' => ({required Object ph1}) => '精选评论（${ph1}）',
			'ptilo.feed' => '信息流',
			'ptilo.file_does_not_exist' => '文件不存在',
			'ptilo.filter_ai_generated_artworks_in_place' => '列表就地过滤 AI 生成作品',
			'ptilo.filter_field_name_or_type' => '筛选字段名或类型...',
			'ptilo.finish_layout' => '完成布局',
			'ptilo.finish_recording' => '完成录制',
			'ptilo.finish_sign_in' => '完成登录',
			'ptilo.floating_center' => '悬浮居中',
			'ptilo.floating_center_by_default_on_mobile_desktop_supports_docked_sidebar_and_bento_wingspan' => '移动端默认悬浮居中，桌面支持停靠侧栏与 Bento 翼展',
			'ptilo.flow_layout_card_ratio' => '流式布局与卡片比例',
			'ptilo.follow_more_creators_to_receive_their_latest_illustration_and_novel_updates_here' => '关注更多创作者后即可在此接收最新插画与小说动态',
			'ptilo.follow_system' => '跟随系统',
			'ptilo.follow_system_colors_in_theme_settings' => '在主题设置中可跟随系统配色',
			'ptilo.follow_system_proxy' => '跟随系统代理',
			'ptilo.followed_artist_list_copied_to_clipboard' => '已导出关注画师清单到剪贴板',
			'ptilo.followed_artist_management_filtered_length' => ({required Object ph1}) => '关注画师管理（${ph1}）',
			'ptilo.followed_artists' => '关注画师',
			'ptilo.following' => '已关注',
			'ptilo.following_feed' => '关注动态',
			'ptilo.following_feed_loaded_controller_activefollowinglist_length' => ({required Object ph1}) => '已载入关注流作品：${ph1} 项',
			'ptilo.follows_the_pixez_flutter_adr_0010_routing_policy' => '遵循 PixEz-Flutter / ADR-0010 路由策略',
			'ptilo.fontsize_sp_grid_wheel' => ({required Object ph1}) => '${ph1}sp · 九宫格与轮盘',
			'ptilo.footprint_history_bookmarks_bookmarked_filter' => '足迹历史、收藏与已收藏过滤',
			'ptilo.footprints_bookmarks' => '足迹与收藏',
			'ptilo.for_artwork_titles_artist_names_tags_and_comments_supports_direct_replacement_or_bilingual_comparison' => '针对作品标题、画师名、标签与评论，支持直接替换或双语对照',
			'ptilo.force_hide' => '强制隐藏',
			'ptilo.force_show' => '强制显示',
			'ptilo.frame_cards' => '画框与卡片',
			'ptilo.full_config_exported_from_the_kotlin_backend_raw_length_chars' => ({required Object ph1}) => '已从 Kotlin 后端导出完整配置（${ph1} 字符）',
			'ptilo.full_path_of_the_zip_backup_file' => 'ZIP 备份文件完整路径',
			'ptilo.fushi_grouped_sidebar_dual_floating_islands_classic_left_rail_switchable_live' => 'Fushi 分组侧栏 / 双悬浮岛 / 经典左侧轨实时切换',
			'ptilo.fuyun_jian_artbook' => '抚云间设定集',
			'ptilo.generate_pkce_oauth_sign_in_link' => '生成 PKCE OAuth 登录链接',
			'ptilo.gesture_commands' => '手势命令',
			'ptilo.girls' => '女孩子',
			'ptilo.girls_2' => '#女の子',
			'ptilo.github_asset_accelerator_prefix_githubproxy' => 'GitHub 资源加速前缀 (githubProxy)',
			'ptilo.github_personal_access_token_repo_scope_required' => 'GitHub Personal Access Token (需 repo 权限)',
			'ptilo.github_personal_access_token_saved_leave_blank_to_keep' => 'GitHub Personal Access Token（已保存，留空不变）',
			'ptilo.github_repository' => 'GitHub 仓库',
			'ptilo.grid' => '网格',
			'ptilo.guest' => '访客',
			'ptilo.hand_off_to_fushi_novel_reader' => '移交 Fushi 小说阅读器',
			'ptilo.hand_off_to_the_rossi_reader_for_lossless_full_screen_viewing' => '移交 Rossi 阅读器全屏无损看图',
			'ptilo.handed_off_to_res_handledbymoduleid_novel_reader_opened_title' => ({required Object ph1, required Object ph2}) => '已通过跨模块契约移交 ${ph1} 小说阅读器打开「${ph2}」',
			'ptilo.handed_off_to_res_handledbymoduleid_reader_opened_art_title_page_page_1_losslessly' => ({required Object ph1, required Object ph2, required Object ph3}) => '已通过跨模块契约移交 ${ph1} 阅读器无损打开「${ph2}」第 ${ph3} 页',
			'ptilo.hide_ai' => '隐藏 AI',
			'ptilo.hide_bookmarked' => '隐藏已收藏',
			'ptilo.hide_bookmarked_artworks' => '隐藏已收藏作品',
			'ptilo.hide_bookmarked_artworks_in_rankings' => '榜单中隐藏已收藏作品',
			'ptilo.hide_bookmarked_artworks_in_the_recommendation_feed' => '推荐流中隐藏已收藏作品',
			'ptilo.hide_channel' => '隐藏频道',
			'ptilo.high_contrast' => '高对比度',
			'ptilo.history' => '历史',
			'ptilo.history_history_length' => ({required Object ph1}) => '历史 ${ph1}',
			'ptilo.homepage' => '主页',
			'ptilo.horizontal_carousel_inside_multi_artwork_cards_espresso_carousel' => '多图作品卡片内横向轮播（Espresso Carousel）',
			'ptilo.hot_tags' => '热门标签',
			'ptilo.hottest_now' => '当前最热',
			'ptilo.http_proxy' => 'HTTP 代理',
			'ptilo.illustration_card' => '插画卡片',
			'ptilo.illustration_cards_frame_customization' => '插画卡片与画框定制',
			'ptilo.illustrations' => '插画作品',
			'ptilo.illustrations_manga' => '插画·漫画',
			'ptilo.illustrations_manga_illustcount' => ({required Object ph1}) => '插画·漫画 ${ph1}',
			'ptilo.illustrations_profile_totalillusts_manga_profile_totalmanga_novels_profile_totalnovels_follows_profile_totalfollowusers' => ({required Object ph1, required Object ph2, required Object ph3, required Object ph4}) => '插画 ${ph1} · 漫画 ${ph2} · 小说 ${ph3} · 关注 ${ph4}',
			'ptilo.image_host_mirror' => '图床镜像',
			'ptilo.image_host_system' => '图床与系统',
			'ptilo.image_read_timeout' => '图片读取超时',
			'ptilo.image_recognition_rules' => '识图与规则',
			'ptilo.image_requests_do_not_support_quic' => '图片请求不支持 QUIC。',
			'ptilo.image_source_imagehostdisplayname_effectiveimagehost' => ({required Object ph1}) => '图片源 · ${ph1}',
			'ptilo.impasto' => '厚涂',
			'ptilo.import_data_zip' => '导入数据（ZIP）',
			'ptilo.import_from_local_json_file' => '从本地 JSON 文件导入',
			'ptilo.import_restore' => '导入恢复',
			'ptilo.imported_from_sourcelabel_and_written_back_to_the_kotlin_backend_accountnote' => ({required Object ph1, required Object ph2}) => '已从${ph1}导入并写回 Kotlin 后端${ph2}',
			'ptilo.importing_sourcelabel' => ({required Object ph1}) => '正在导入${ph1}…',
			'ptilo.importing_the_webdav_account_for_creds_sourcedisplayname' => ({required Object ph1}) => '正在导入 ${ph1} 的 WebDAV 账户…',
			'ptilo.include_downloaded_artwork_files' => '包含下载的作品文件',
			'ptilo.include_the_current_pixiv_account' => '包含当前 Pixiv 账号',
			'ptilo.include_the_me_discover_data_center_recommended_artists_widget_arrangement_on_sync_and_export' => '同步与导出时包含「我的 / 发现 / 数据中心 / 推荐画师」小组件排布',
			'ptilo.include_widget_layout' => '包含小组件布局',
			'ptilo.increase_font_size' => '增大字号',
			'ptilo.increase_font_size_2' => '放大字号',
			'ptilo.info_presentation' => '信息呈现方式',
			'ptilo.interface_language_language' => '界面语言（Language）',
			'ptilo.intervalminutes_min' => ({required Object ph1}) => '${ph1} 分钟',
			'ptilo.isolation_compatibility_image_channel_allows_no_sni_tls_risky' => '隔离兼容：图片通道允许 No-SNI TLS（有风险）',
			'ptilo.items_length_matches' => ({required Object ph1}) => '${ph1} 件匹配',
			'ptilo.japanese' => '日本語',
			'ptilo.json_clipboard_interop_ptilo_shaft_compatible' => 'JSON 剪贴板互导（兼容 Ptilo / Shaft）',
			'ptilo.json_file_import_failed_e' => ({required Object ph1}) => 'JSON 文件导入失败：${ph1}',
			'ptilo.json_interop' => 'JSON 互导',
			'ptilo.just_now' => '刚刚',
			'ptilo.keep' => '留存 Keep',
			'ptilo.keep_controller_keptids_length_history_controller_browsehistory_length' => ({required Object ph1, required Object ph2}) => '留存 ${ph1} · 历史 ${ph2}',
			'ptilo.kept' => '已留存 Keep',
			'ptilo.kotlin_backend_link_diagnostics_system_diagnostics' => 'Kotlin 后端链路诊断 (system.diagnostics)',
			'ptilo.kotlin_daemon' => 'Kotlin 守护进程',
			'ptilo.kotlin_realtime_engine' => 'Kotlin 实时内核',
			'ptilo.landscape' => '风景',
			'ptilo.landscape_2' => '#風景',
			'ptilo.last_card_release_to_rebound' => '已是最后一张 · 松手回弹',
			'ptilo.last_sync_formattimestamp_lasttimestamp_lastsummary' => ({required Object ph1, required Object ph2}) => '上次同步：${ph1} · ${ph2}',
			'ptilo.later_watchlater_length' => ({required Object ph1}) => '稍后 ${ph1}',
			'ptilo.latest_artworks' => '最新作品',
			'ptilo.left' => '居左',
			'ptilo.light' => '浅色',
			'ptilo.light_dark_mode_theme_palette_presets' => '明暗模式与主题色板预设',
			'ptilo.livetags_isnotempty_livetags_length_fallbackhottags_length_featured_hot_tags' => ({required Object ph1}) => '${ph1} 个精选热门标签',
			'ptilo.load_more_illustrations' => '加载更多插画',
			'ptilo.load_more_ranking_artworks' => '加载更多榜单作品',
			'ptilo.load_more_recommended_artworks' => '加载更多推荐作品',
			'ptilo.loading' => '加载中...',
			'ptilo.loading_more' => '正在加载更多...',
			'ptilo.local_accounts_c_accounts_length_backend_c_client_transport_transportname' => ({required Object ph1, required Object ph2}) => '本地已存 ${ph1} 个账号 · 后端：${ph2}',
			'ptilo.local_json_file' => '本地 JSON 文件',
			'ptilo.local_keep' => '本地留存',
			'ptilo.local_keep_2' => '本地留存 Keep',
			'ptilo.local_keep_c_keptids_length' => ({required Object ph1}) => '本地留存 Keep (${ph1})',
			'ptilo.local_keep_is_fully_independent_of_pixiv_bookmarks_and_watch_later_has_no_rating_field_and_is_persisted_by_pure_kotlin' => '本地留存（Keep）完全独立于 Pixiv 收藏与稍后再看，无评分字段，由纯血 Kotlin 持久化',
			'ptilo.logs_copied' => '日志已复制',
			'ptilo.loose' => '宽松',
			'ptilo.lossless_secondary_filter_only_filters_current_results_collection_presets_unchanged' => '无损二次筛选（仅过滤当前结果，不改动采集预设）',
			'ptilo.m3e_morph' => 'M3E 形变',
			'ptilo.manga' => '漫画',
			'ptilo.manual_batch_switch' => '手动切批',
			'ptilo.max_concurrent_downloads' => '最大并发下载数',
			'ptilo.mcp_gesture_templates' => 'MCP / 手势模板',
			'ptilo.md3e_shape_morphing_motion' => 'MD3E 形状形变动效',
			'ptilo.md5_dedupe' => 'MD5 去重',
			'ptilo.me_multi_account_cloud_sync' => '我的 · 多账号与云同步',
			'ptilo.medium_contrast' => '中等对比度',
			'ptilo.merge_and_copy' => '合并并复制',
			'ptilo.most_bookmarked_this_month' => '本月收藏',
			'ptilo.move_back' => '后移',
			'ptilo.move_forward' => '前移',
			'ptilo.multi_card_expand_view_remaining_length_left' => ({required Object ph1}) => '多卡展开视图 · 剩余 ${ph1} 张',
			'ptilo.multi_image_manga_reader_engine_independent_fallback' => '多图与漫画阅读器引擎（独立回退）',
			'ptilo.multi_image_thumbnail_bar_customization' => '多图缩略图底栏定制',
			'ptilo.multi_source_booru' => '多图源与 Booru',
			'ptilo.multi_source_site_accounts_independent_network_config' => '多图源站点账号与独立网络配置',
			'ptilo.mute_management_c_mutedtags_length' => ({required Object ph1}) => '屏蔽管理 (${ph1})',
			'ptilo.muted_tag' => ({required Object ph1}) => '已屏蔽 #${ph1}',
			'ptilo.muted_tags_controller_mutedtags_length' => ({required Object ph1}) => '已屏蔽标签（${ph1}）',
			'ptilo.navigation_bubbles' => '导航与气泡',
			'ptilo.network_direct' => '网络与直连',
			'ptilo.network_healthy' => '网络通畅',
			'ptilo.network_test' => '网络测试',
			'ptilo.next' => '下一张',
			'ptilo.no_artworks_in_this_category_yet_bubble_workspace_keep_alive_running' => '当前分类暂无作品（气泡工作区保活运行中）',
			'ptilo.no_artworks_to_review_refresh_the_recommendation_feed_first' => '暂无可回顾作品，请先刷新推荐流',
			'ptilo.no_bookmarked_artworks_yet_cloud_bookmarks_sync_after_signing_in_to_pixiv' => '暂无收藏作品（登录 Pixiv 账号后将同步云端收藏）',
			'ptilo.no_browse_history_yet' => '暂无浏览历史',
			'ptilo.no_comments_yet' => '暂无评论',
			'ptilo.no_download_tasks_yet_tap_download_original_on_an_artwork_card_or_detail_page' => '暂无下载任务，可在作品卡片或详情页点击下载原图',
			'ptilo.no_external_extension_sources_loaded_launch_venire_unified_to_load_all_13_prisma_sites' => '当前未装配外部扩展图源，可通过 Venire Unified 启动加载全部 Prisma 13 站。',
			'ptilo.no_followed_artists_yet' => '暂无关注画师记录',
			'ptilo.no_following_feed_yet' => '暂无关注动态',
			'ptilo.no_kept_artworks_yet_click_keep_on_any_artwork_detail' => '暂无已留存作品，可在任意作品详情中点击「留存 Keep」',
			'ptilo.no_local_cache_preview_for_bookmarks_yet' => '收藏暂无本地缓存预览',
			'ptilo.no_local_tag_pools_yet_enter_a_seed_tag_on_the_search_page_to_create_one' => '暂无本地标签池，可在搜索页输入种子标签创建',
			'ptilo.no_matching_artworks_in_this_ranking' => '当前榜单暂无匹配作品',
			'ptilo.no_muted_tags_yet' => '暂无屏蔽标签',
			'ptilo.no_novel_recommendations_yet_switch_to_the_novel_lens_in_the_recommendation_feed' => '暂无小说推荐作品，可在推荐流切换「小说」透镜拉取',
			'ptilo.no_series_chapters_yet' => '暂无系列章节',
			'ptilo.no_settings_item_matching_searchquery_found' => ({required Object ph1}) => '未找到包含「${ph1}」的设置项',
			'ptilo.no_special_direct_policy_enabled' => '不启用特殊直连策略。',
			'ptilo.normal' => '正常',
			'ptilo.not_enabled' => '未启用',
			'ptilo.not_recognized_rec_rejectionreason' => ({required Object ph1}) => '未命中：${ph1}',
			'ptilo.not_signed_in' => '未登录',
			'ptilo.not_signed_in_guest' => '未登录访客',
			'ptilo.not_signed_in_to_pixiv' => '未登录 Pixiv 账号',
			'ptilo.not_signed_in_to_pixiv_browsing_the_public_tour_feed' => '未登录 Pixiv 账号（当前浏览公开导览流）',
			'ptilo.note' => '注意',
			'ptilo.notifications_pulse_hub' => '通知与脉搏中枢',
			'ptilo.notifications_pulse_hub_config' => '通知与脉搏中枢配置',
			'ptilo.novel' => '小说',
			'ptilo.novel_reader_module_not_loaded_res_errormessage' => ({required Object ph1}) => '未装配小说阅读器模块：${ph1}',
			'ptilo.novel_reader_typography_independent_fallback' => '小说阅读器排版（独立回退）',
			'ptilo.novel_recommendation_feed_novels_length' => ({required Object ph1}) => '小说推荐流（${ph1}）',
			'ptilo.novels' => '小说作品',
			'ptilo.novels_novelcount' => ({required Object ph1}) => '小说 ${ph1}',
			'ptilo.oauth_sign_in_succeeded_account_activated' => 'OAuth 登录成功，已激活账号',
			'ptilo.off_by_default_fallback_only_when_direct_official_image_hosts_are_unreachable' => '默认关闭。仅在直连 + 官方图片源不通时作为兜底兼容',
			'ptilo.official_favorite_tags_followed_artists' => '官方收藏标签与关注画师',
			'ptilo.official_image_host_i_pximg_net' => '官方图床 (i.pximg.net)',
			'ptilo.official_native_i_pximg_net' => '官方原生 (i.pximg.net)',
			'ptilo.on_demand_tag_pool' => '按需标签池',
			'ptilo.on_demand_tag_pool_library_controller_localpools_length' => ({required Object ph1}) => '按需标签池小库（${ph1}）',
			'ptilo.on_demand_tag_pool_library_pure_kotlin_5_table_inverted_index_bypasses_danbooru_moebooru_tag_limits' => '按需标签池小库（纯血 Kotlin 5 表倒排索引 · 绕开 Danbooru/Moebooru 标签上限）',
			'ptilo.on_demand_tag_pool_subscriptions_controller_localpools_length' => ({required Object ph1}) => '按需标签池订阅：${ph1} 个',
			'ptilo.on_device_on' => '端侧已开',
			'ptilo.on_device_translation_bilingual_style' => '端侧翻译与双语对照样式',
			'ptilo.one_click_save_as_a_pure_kotlin_local_tag_pool' => '一键转存为纯血 Kotlin 本地标签池',
			'ptilo.only_check_dns_api_and_handshake_connectivity' => '仅检查 DNS、API 与握手连通性',
			'ptilo.open_artist_workspace' => '打开画师工作区',
			'ptilo.open_in_bubble' => '在气泡中打开',
			'ptilo.open_bookmark_library' => '打开收藏库',
			'ptilo.open_context_menu' => '打开上下文菜单',
			'ptilo.open_homepage' => '打开主页',
			'ptilo.open_review_in_bubble' => '在气泡打开回顾',
			'ptilo.open_review_in_place' => '原地打开回顾',
			'ptilo.original' => '原创',
			'ptilo.package_downloaded_illustration_and_manga_files_on_export' => '导出时一并打包已下载的插画与漫画文件',
			'ptilo.package_settings_widget_layout_presets_history_and_data_into_a_zip' => '将设置、小组件布局、预设、历史与数据打包为 zip',
			'ptilo.packaging_export_zip' => '正在打包导出 ZIP...',
			'ptilo.page_number_button_position' => '页码数字按钮位置',
			'ptilo.paged' => '分页',
			'ptilo.paged_browsing' => '分页浏览',
			'ptilo.pass' => '通过',
			'ptilo.pop_out_to_bubble' => '弹出到气泡',
			'ptilo.password_app_password' => '密码 / 应用密码',
			'ptilo.password_app_password_saved_leave_blank_to_keep' => '密码 / 应用密码（已保存，留空不变）',
			'ptilo.paste_a_pixiv_refresh_token_for_quick_sign_in' => '粘贴 Pixiv Refresh Token 快速登录',
			'ptilo.paste_from_clipboard' => '从剪贴板粘贴',
			'ptilo.paste_the_browser_callback_url_or_authorization_code' => '粘贴浏览器回调 URL 或授权 code',
			'ptilo.paste_the_cookie_after_passing_cloudflare_verification_in_the_browser' => '粘贴浏览器通过 Cloudflare 验证后的 Cookie',
			'ptilo.periodic_sync_interval' => '周期同步间隔',
			'ptilo.pick_a_request_type_to_switch_between_pipixiv_ech_and_shaft_quic' => '点选请求类型，切换 PiPixiv 的 ECH 或 Shaft 的 QUIC。',
			'ptilo.pipixiv_rhttp_route_requires_the_server_to_accept_an_encrypted_handshake' => 'PiPixiv / rhttp 路线 · 要求服务端接受加密握手。',
			'ptilo.pixiv_booru_discovery_pure_kotlin_backend_tri_form_sidebar_bubble_workspace_bento_detail_quick_review' => 'Pixiv / Booru 发现 · 纯血 Kotlin 后端 · 三态侧栏与气泡工作区 · 便当详情 · 快速回顾',
			'ptilo.pixiv_cat_mirror' => 'pixiv.cat 镜像',
			'ptilo.pixiv_multi_account_sign_in_management' => 'Pixiv 多账号与登录管理',
			'ptilo.pixiv_native' => 'Pixiv 原生',
			'ptilo.pixiv_nl_mirror' => 'pixiv.nl 镜像',
			'ptilo.pixiv_oauth_link_generated_complete_sign_in_in_the_browser_and_paste_the_callback_url_or_code' => '已生成 Pixiv OAuth 链接，请在浏览器完成登录后粘贴回调 URL 或 code',
			'ptilo.pixiv_oauth_link_generated_sign_in_in_the_browser_and_paste_the_callback_code' => '已生成 Pixiv OAuth 链接，请在浏览器登录并粘贴回调 code',
			'ptilo.pixiv_re_mirror' => 'pixiv.re 镜像',
			'ptilo.pixiv_transfer_policy_proxy_diagnostics' => 'Pixiv 传输策略、代理与诊断',
			'ptilo.pixiv_user' => 'Pixiv 用户',
			'ptilo.port_port' => '端口 (Port)',
			'ptilo.positions_active' => '位活跃',
			'ptilo.post_a_comment' => '发表评论…',
			'ptilo.post_a_comment_and_sync_danmaku' => '发表评论并同步弹幕...',
			'ptilo.prefer_cloud' => '以云端为准',
			'ptilo.prefer_local' => '以本地为准',
			'ptilo.primary_secondary_tertiary_semantic_swatches_update_live' => 'Primary / Secondary / Tertiary 语义色块实时联动',
			'ptilo.prisma_cross_site_aggregation' => 'Prisma 跨站聚合',
			'ptilo.prisma_extension_sites_multi_source_adapters_sources_length_sites_inherited' => ({required Object ph1}) => 'Prisma 扩展站点与多图源适配（已继承 ${ph1} 站）',
			'ptilo.prisma_inherited_site_results_c_activeexternalworks_length' => ({required Object ph1}) => 'Prisma 继承站点结果（${ph1}）',
			'ptilo.private_follow' => '悄悄关注',
			'ptilo.private_repo_creation_failed_e' => ({required Object ph1}) => '创建私有仓库失败：${ph1}',
			'ptilo.probe_app_api_web_api_image_host_handshake_and_real_sample_download_throughput_in_order' => '依次探测 App API、Web API、图床握手与真实样本下载吞吐',
			'ptilo.probe_failed' => '探测失败',
			'ptilo.probing_the_link_via_the_venire_direct_engine_and_kotlin_backend' => '正在通过 Venire 直连引擎与 Kotlin 后端探测链路',
			'ptilo.protocol_loopback' => '协议回环',
			'ptilo.proxy_host_host' => '代理主机 (Host)',
			'ptilo.proxy_network_diagnostics' => '代理与网络诊断',
			'ptilo.proxy_proxydisplayname_effectiveproxytype' => ({required Object ph1}) => '代理 · ${ph1}',
			'ptilo.ptilo_does_not_handle_request_runtimetype_yet' => ({required Object ph1}) => 'Ptilo 暂不处理 ${ph1}',
			'ptilo.ptilo_shaft_settings_json_file_path' => 'Ptilo / Shaft 设置 JSON 文件路径',
			'ptilo.ptilopsis' => '白面鸮',
			'ptilo.ptilopsis_artist' => '白面鸮画师',
			'ptilo.public_bookmark' => '公开收藏',
			'ptilo.public_follow' => '公开关注',
			'ptilo.public_private_followed_artist_management' => '公开与私密关注画师管理',
			'ptilo.public_private_management' => '公开 · 私密管理',
			'ptilo.public_tour_feed_tap_me_to_sign_in' => '公开导览流（点击「我的」登录）',
			'ptilo.pull_down_to_switch_card_pct' => ({required Object ph1}) => '下拉切卡 (${ph1}%)',
			'ptilo.pure_kotlin_5_table_inverted_index' => '纯血 Kotlin 5 表倒排索引',
			'ptilo.pure_kotlin_backend_direct_connection_ready_adr_0011' => '纯血 Kotlin 后端直连已就绪（ADR-0011）',
			'ptilo.pure_kotlin_cmp_core_engine_flutter_md3e_cross_platform_frontend' => '纯血 Kotlin/CMP 核心引擎 + Flutter MD3E 跨平台前端',
			'ptilo.pxveapi_effectiveappproxy_isempty_off_on' => ({required Object ph1}) => 'PxveAPI ${ph1}',
			'ptilo.queue' => '队列',
			'ptilo.queue_tasks_activetasks' => ({required Object ph1}) => '队列任务 ${ph1} 项',
			'ptilo.quick_download' => '快捷下载',
			'ptilo.quick_download_button_at_the_card_s_top_right' => '卡片右上角快捷下载按钮',
			'ptilo.quick_review' => '快速回顾',
			'ptilo.quick_review_batch_read_flow_control' => '快速回顾批次与已读流控',
			'ptilo.quick_review_opens_in_a_floating_bubble_by_default' => '快速回顾默认在悬浮气泡中打开',
			'ptilo.quick_review_safeidx_1_widget_artworks_length' => ({required Object ph1, required Object ph2}) => '快速回顾 · ${ph1}/${ph2}',
			'ptilo.r_18_featured_channel_items_length' => ({required Object ph1}) => 'R-18 精选频道（${ph1}）',
			'ptilo.r_18_only' => '仅 R-18',
			'ptilo.r18_channel' => 'R-18 专区',
			'ptilo.r18_today' => '今日 R-18',
			'ptilo.r18_week' => '本周 R-18',
			'ptilo.r18_male' => '男性向 R-18',
			'ptilo.r18_female' => '女性向 R-18',
			'ptilo.r18_load_failed' => 'R-18 专区加载失败',
			'ptilo.r18_empty' => '这个分区暂无作品',
			'ptilo.confirm_exit_title' => '退出应用',
			'ptilo.confirm_exit_message' => '确定要退出应用吗？',
			'ptilo.confirm_exit_action' => '退出',
			'ptilo.confirm_exit_setting' => '返回退出前确认',
			'ptilo.confirm_exit_setting_description' => '在主页面按返回键时先询问是否退出。',
			'ptilo.rainy_night' => '雨夜',
			'ptilo.ranking' => '排行榜',
			'ptilo.rating_filter' => '分级过滤',
			'ptilo.re_fetch_ranking' => '重新拉取榜单',
			'ptilo.re_record' => '重新录制',
			'ptilo.re_test' => '重新测试',
			'ptilo.read_a_local_ptilo_shaft_settings_json_file_directly_and_write_it_to_the_kotlin_backend' => '直接读取本地 Ptilo / Shaft 设置 JSON 文件并写入 Kotlin 后端',
			'ptilo.reader_module_not_loaded_res_errormessage' => ({required Object ph1}) => '未装配阅读器模块：${ph1}',
			'ptilo.ready' => '就绪',
			'ptilo.real_time_theme_scale_preview' => '实时主题色阶预览',
			'ptilo.rebounding' => '回弹中',
			'ptilo.recognized_rec_symbol_rec_displayname_confidence_rec_score_100_tostringasfixed_0' => ({required Object ph1, required Object ph2, required Object ph3}) => '识别命中：${ph1} (${ph2}) · 置信度 ${ph3}%',
			'ptilo.recommendation_batch_history_items_length' => ({required Object ph1}) => '推荐批次历史（${ph1}）',
			'ptilo.recommendation_pool' => '推荐池',
			'ptilo.recommended' => '推荐内容',
			'ptilo.recommended_2' => '推荐',
			'ptilo.recommended_controller_recommenditems_length_ranking_controller_rankingitems_length' => ({required Object ph1, required Object ph2}) => '推荐 ${ph1} · 榜单 ${ph2}',
			'ptilo.record_browse_footprint_history' => '记录浏览足迹历史',
			'ptilo.reduce_motion_reduced_motion' => '减弱动态效果（Reduced Motion）',
			'ptilo.refresh' => '刷新',
			'ptilo.refresh_artist_artworks' => '刷新画师作品',
			'ptilo.refresh_following_feed' => '刷新关注动态',
			'ptilo.refresh_mirror' => '刷新镜像',
			'ptilo.refresh_token_sign_in_succeeded_all_realtime_data_streams_refreshed' => 'Refresh Token 登录成功，已刷新全部实时数据流',
			'ptilo.related_related_length' => ({required Object ph1}) => '相关推荐（${ph1}）',
			'ptilo.release_to_expand_multi_card_pct' => ({required Object ph1}) => '松手展开多卡 (${ph1}%)',
			'ptilo.release_to_switch_to_the_next_keep_pulling_to_expand' => '松手切换下一张 · 继续下拉展开',
			'ptilo.remember_waterfall_browse_progress_and_checkpoint_relay' => '记住瀑布流浏览进度与断点接力',
			'ptilo.remote_file_path' => '远端文件路径',
			'ptilo.remove_bookmark' => '取消收藏',
			'ptilo.remove_from_local_keep' => '移出本地留存 Keep',
			'ptilo.remove_from_watch_later' => '移出稍后再看',
			'ptilo.repository_owner_repo' => '仓库 (owner/repo)',
			'ptilo.res_message_widget_panels_res_widgetboardcount' => ({required Object ph1, required Object ph2}) => '${ph1} · 小组件面板 ${ph2}',
			'ptilo.reset' => '重置',
			'ptilo.resolve_official_domains_via_cloudflare_dns_sb_alidns_against_pollution' => '通过 Cloudflare / DNS.SB / AliDNS 解析官方域名，抵御污染',
			'ptilo.restore_all_settings_and_data_from_a_zip_backup_exported_by_original_ptilo_or_venire' => '从原版 Ptilo 或 Venire 导出的 zip 备份文件恢复全部设置与数据',
			'ptilo.restore_data_from_zip' => '从 ZIP 恢复数据',
			'ptilo.restore_defaults' => '恢复默认',
			'ptilo.restore_widget_layout_json' => '恢复小组件布局 JSON',
			'ptilo.restore_widget_layout_only' => '单独恢复小组件布局',
			'ptilo.restore_widgets_only' => '仅恢复小组件',
			'ptilo.restoring_settings_and_metadata_from_zip' => '正在从 ZIP 恢复设置与元数据...',
			'ptilo.restoring_widget_layout' => '正在恢复小组件布局...',
			'ptilo.retry' => '重试',
			'ptilo.retry_loading_images' => '重试加载图片',
			'ptilo.reuse_the_sharedwebdav_sourcedisplayname_account' => ({required Object ph1}) => '复用 ${ph1} 账户',
			'ptilo.reused_the_webdav_account_for_creds_sourcedisplayname_remote_path_webdavpathctrl_text_trim_tap_save_test_or_sync_now' => ({required Object ph1, required Object ph2}) => '已复用 ${ph1} 的 WebDAV 账户（远端路径 ${ph2}），可点击「保存并测试」或「立即同步」',
			'ptilo.review_settings' => '回顾设置',
			'ptilo.review_the_current_following_feed' => '回顾当前关注动态',
			'ptilo.reviewed_historyindices_length' => ({required Object ph1}) => '已回顾 ${ph1}',
			'ptilo.right' => '居右',
			'ptilo.right_open_manga_reading_direction_rtl' => '右开漫画阅读方向（RTL）',
			'ptilo.rollback' => '回滚',
			'ptilo.run_four_dimensional_connectivity_speed_diagnostics' => '执行四维网络连通性与测速诊断',
			'ptilo.running_cloud_two_way_sync' => '正在执行云端双向同步…',
			'ptilo.running_four_dimensional_network_diagnostics' => '正在执行四维网络诊断...',
			'ptilo.running_two_way_sync' => '正在执行双向同步...',
			'ptilo.runtime_engine' => '运行内核',
			'ptilo.s_12_dimension_rankings_local_popularity_ranking' => '12 维榜单与本地热度榜',
			'ptilo.s_export' => '导出',
			'ptilo.s_import' => '导入',
			'ptilo.s_switch' => '切换',
			'ptilo.save_ai_artworks_in_a_separate_directory' => 'AI 作品单独分目录保存',
			'ptilo.save_cookie' => '保存 Cookie',
			'ptilo.save_r_18_artworks_in_a_separate_directory' => 'R-18 作品单独分目录保存',
			'ptilo.save_test' => '保存并测试',
			'ptilo.save_to_the_kotlin_backend' => '保存至 Kotlin 后端',
			'ptilo.saving_and_testing_connection' => '正在保存并测试连接...',
			'ptilo.search' => '搜索',
			'ptilo.search_artist_name_or_uid' => '搜索画师名或 UID',
			'ptilo.search_go_to' => '前往',
			'ptilo.search_media_illust' => '插画',
			'ptilo.search_media_ugoira' => '动图',
			'ptilo.search_by_image_artworktitle' => ({required Object ph1}) => '以图搜图 · ${ph1}',
			'ptilo.search_results_results_length' => ({required Object ph1}) => '搜索结果（${ph1}）',
			'ptilo.search_settings_theme_frame_webdav_gestures' => '搜索设置（主题、画框、WebDAV、手势...）',
			'ptilo.search_tags_titles_artists_or_boolean_expressions_ugoira_native_filter_supported' => '搜索标签、标题、画师或布尔表达式（支持 ugoira 原生筛选）',
			'ptilo.search_v3_local_mirror_advanced_filters' => 'Search V3 与本地镜像高级筛选',
			'ptilo.section_title_full_advanced_fields' => ({required Object ph1}) => '${ph1}完整高级字段',
			'ptilo.secure_dns_effectivesecuredns_on_off' => ({required Object ph1}) => '安全 DNS ${ph1}',
			'ptilo.seed_pool_seedquery_status_pool_status_collected_pool_artworkcount' => ({required Object ph1, required Object ph2, required Object ph3}) => '种子: ${ph1} · 状态: ${ph2} · 已采 ${ph3} 件',
			'ptilo.send' => '发送',
			'ptilo.series' => '系列',
			'ptilo.series_item_seriestitle' => ({required Object ph1}) => '系列：${ph1}',
			'ptilo.settings' => '设置',
			'ptilo.settings_imported_but_account_restore_failed_loginerr' => ({required Object ph1}) => ' · 设置已导入，但账号恢复失败（${ph1}）',
			'ptilo.shaft_full_direct_test' => 'Shaft 完整直连测试',
			'ptilo.shaft_route_prefers_http_3_and_falls_back_when_unavailable' => 'Shaft 路线 · 优先尝试 HTTP/3，不可用时回退。',
			'ptilo.sharedwebdav_host_shared_credentials_with_isolated_remote_path_ptilo_ptilo_sync_json' => ({required Object ph1}) => '${ph1} · 共用凭据但自动隔离远端路径（/Ptilo/ptilo-sync.json）',
			'ptilo.shares_multi_account_sign_in_with_desktop_cli_controller_client_transport_transportname' => ({required Object ph1}) => '与桌面端 / CLI 共用多账号登录态（${ph1}）',
			'ptilo.shield_passing_cookie_sync_sitename' => ({required Object ph1}) => '过盾 Cookie 同步 · ${ph1}',
			'ptilo.show_artist_name' => '显示画师名称',
			'ptilo.show_artwork_title' => '显示作品标题',
			'ptilo.show_group_labels_and_text_titles' => '显示分组标签与文字标题',
			'ptilo.show_the_r_18_channel_on_the_discover_page' => '在发现页中显示 R-18 频道',
			'ptilo.sign_in_failed_err' => ({required Object ph1}) => '登录失败：${ph1}',
			'ptilo.sign_in_now' => '立即登录',
			'ptilo.sign_in_to_a_new_pixiv_account_pure_kotlin_authusecases' => '登录新 Pixiv 账号（纯血 Kotlin AuthUseCases）',
			'ptilo.sign_in_to_pixiv_to_see_followed_artists_illustration_and_novel_updates_in_one_timeline' => '登录 Pixiv 后即可在同一时间线查看关注画师的插画与小说更新。',
			'ptilo.sign_in_to_view_the_following_feed' => '登录后查看关注动态',
			'ptilo.signed_in' => '已登录',
			'ptilo.silently_restore_the_last_reading_progress_each_time' => '每次静默自动恢复上次阅读进度',
			'ptilo.simplified_chinese' => '简体中文',
			'ptilo.single_stroke_gesture_command_pure_kotlin_gesture_engine_core' => '单笔手势命令（纯血 Kotlin `:gesture-engine:core`）',
			'ptilo.site_base_url' => '站点 Base URL',
			'ptilo.site_wide_realtime_submission_feed_newworks_length' => ({required Object ph1}) => '全站实时投稿流 · ${ph1} 张',
			'ptilo.skip_image_download' => '跳过图片下载',
			'ptilo.smart_sort' => '智能排序',
			'ptilo.smart_three_way_merge' => '智能三路合并',
			'ptilo.socks5_proxy' => 'SOCKS5 代理',
			'ptilo.some_links_abnormal' => '部分链路异常',
			'ptilo.some_probe_items_returned_abnormal_results_expand_the_cards_below_for_details' => '部分探测项返回异常，请展开下方卡片查看详情',
			'ptilo.source_search_entry_history_visibility' => '图源搜索入口与历史可见性',
			'ptilo.sourcelabel_import_failed_e' => ({required Object ph1, required Object ph2}) => '${ph1}导入失败：${ph2}',
			'ptilo.spatial_stacked_browsing_dual_threshold_expand_and_physics_parameters' => '空间堆叠浏览、双阈值展开与物理参数设置',
			'ptilo.special_pixivision' => '特辑 Pixivision',
			'ptilo.stack_expand_threshold' => '展开栈阈值',
			'ptilo.stack_state' => '卡堆态',
			'ptilo.standard_contrast' => '标准对比度',
			'ptilo.standard_feed' => '标准流',
			'ptilo.start' => '开始',
			'ptilo.start_a_quick_review_batch' => '开始一批快速回顾',
			'ptilo.start_import' => '开始导入',
			'ptilo.start_restore' => '开始恢复',
			'ptilo.start_review' => '开始回顾',
			'ptilo.start_test' => '开始测试',
			'ptilo.step_back_to_the_previous_bubble' => '逐级回退上一层气泡',
			'ptilo.subscription_center_followed_artist_export' => '订阅中心与关注画师导出',
			'ptilo.supported_methods_cap_supportedmethods_length_0' => ({required Object ph1}) => '支持方法 ${ph1} 项',
			'ptilo.supports_full_two_way_interop_with_original_ptilo_ptilo_settings_v2_and_shaft_json' => '支持与原版 Ptilo `ptilo_settings_v2` 及 Shaft JSON 完整双向互导。',
			'ptilo.supports_scheduled_two_way_sync_debounced_auto_push_on_change' => '支持定时双向同步（变更防抖自动推送）',
			'ptilo.switch_account' => '切换账号',
			'ptilo.switch_rossi_ptilo_inside_the_unified_shell_1_2_on_macos_too' => '在聚合壳内切换 Rossi / Ptilo（macOS 也支持 ⌘1 / ⌘2）',
			'ptilo.switch_to_label' => ({required Object ph1}) => '切换为${ph1}',
			'ptilo.switching' => '切换中',
			'ptilo.sync_backup' => '同步与备份',
			'ptilo.sync_config' => '同步配置',
			'ptilo.sync_controls_for_quick_review_batch_size_and_auto_advance_policy' => '同步控制快速回顾页批次大小与自动前进策略',
			'ptilo.sync_failed_e' => ({required Object ph1}) => '同步失败：${ph1}',
			'ptilo.sync_file_path' => '同步文件路径',
			'ptilo.sync_now' => '立即同步',
			'ptilo.sync_service' => '同步服务',
			'ptilo.syncing' => '同步中...',
			'ptilo.system_colors_apply_across_venire_moss_green_is_used_when_color_extraction_is_unsupported' => '系统配色应用到整个 Venire；不支持取色时使用苔青绿',
			'ptilo.system_vpn_or_tun_may_still_forward_traffic_judge_together_with_device_routing' => '系统 VPN 或 TUN 仍可能转发流量，请结合设备路由判断。',
			'ptilo.tag_mute_rules_direct_kotlin_mute_tag_add_remove' => '标签屏蔽规则（直连 Kotlin `mute.tag.add / remove`）',
			'ptilo.tag_pool_seed' => ({required Object ph1}) => '标签池 · ${ph1}',
			'ptilo.tag_pool_srcid_seed' => ({required Object ph1, required Object ph2}) => '标签池 · ${ph1} · ${ph2}',
			'ptilo.tag_workbench_favorite_tags_mute_rules' => '标签工作台（收藏标签 / 屏蔽规则）',
			'ptilo.tags' => '标签',
			'ptilo.tags_artists_artworks' => '标签、画师与作品',
			'ptilo.takes_effect_immediately_and_persists_to_kotlin_ptilosettings_in_sync' => '立即生效并同步持久化至 Kotlin PtiloSettings',
			'ptilo.tap_review_settings_to_adjust_content_type_source_and_artworks_per_batch' => '点「回顾设置」可调整内容类型、来源与每批作品数。',
			'ptilo.target_displayname_connection_method' => ({required Object ph1}) => '${ph1} · 连接方式',
			'ptilo.test_artwork_api' => '测试作品 API',
			'ptilo.test_failed_e' => ({required Object ph1}) => '测试失败 · ${ph1}',
			'ptilo.test_gesture_recognition' => '测试 ○ 手势识别',
			'ptilo.test_with_official_addresses_direct_connection_and_secure_dns' => '使用官方地址、直连与安全 DNS 测试',
			'ptilo.testing' => '测试中…',
			'ptilo.the_current_android_host_has_not_registered_the_org_venire_ptilo_bridge_channel' => '当前 Android 宿主未注册 org.venire.ptilo/bridge 通道',
			'ptilo.the_json_root_node_must_be_an_object_map' => 'JSON 根节点必须是对象（Map）',
			'ptilo.the_lighting_is_stunning' => '光影层次太绝了！',
			'ptilo.the_r_18_channel_is_currently_hidden' => 'R-18 频道当前处于隐藏状态',
			'ptilo.the_watch_later_list_is_empty' => '稍后再看列表为空',
			'ptilo.theme_colors' => '主题配色',
			'ptilo.third_bubble_special_surface_back_gesture' => '第三种气泡（特殊界面）与返回手势',
			'ptilo.this_artwork_has_no_original_image_url_yet_the_reader_cannot_be_opened' => '该作品尚未取到原图地址，暂时无法打开阅读器',
			'ptilo.this_exits_the_current_batch_view_read_records_and_history_batches_are_kept' => '会退出当前批次视图，已读记录与历史批次仍会保留。',
			'ptilo.this_novel_has_not_loaded_its_body_text_the_novel_reader_cannot_be_handed_off_yet' => '该小说尚未加载正文，暂时无法移交小说阅读器',
			'ptilo.this_request_does_not_support_ech_yet' => '此请求暂不支持 ECH。',
			_ => null,
		} ?? switch (path) {
			'ptilo.this_review_follows_the_current_browse_source_adjust_batch_size_and_read_filter_in_review_settings' => '此回顾沿用当前浏览来源；可在「回顾设置」调整每批数量和已读过滤。',
			'ptilo.thumbnails_shown_visiblecount' => ({required Object ph1}) => '显示缩略图数量：${ph1}',
			'ptilo.timeoutsec_s' => ({required Object ph1}) => '${ph1} 秒',
			'ptilo.today_s_ranking' => '今日排行榜',
			'ptilo.token_sign_in' => 'Token 登录',
			'ptilo.translation_ai' => '翻译与 AI',
			'ptilo.trending_artworks_bookmarked_in_real_time_hotworks_length' => ({required Object ph1}) => '实时被大量收藏的人气作品 · ${ph1} 张',
			'ptilo.trending_tags' => '热度标签',
			'ptilo.triggered_by_right_drag_on_desktop_short_press_passes_through_the_context_menu_single_double_finger_configurable_on_mobile' => '桌面端右键拖动触发，短按透传右键菜单；移动端单指/双指可配',
			'ptilo.uid_entry_key_loaded_entry_value_2_artworks' => ({required Object ph1, required Object ph2}) => 'UID ${ph1} · 已载入 ${ph2} 件作品',
			'ptilo.ultra_dense' => '超密',
			'ptilo.unable_to_generate_the_pkce_sign_in_link' => '无法生成 PKCE 登录链接',
			'ptilo.undo_last_card_switch' => '撤销上一次切卡',
			'ptilo.unified_search_v3_on_demand_tag_pool_library' => '统一搜索 V3 · 按需标签池小库',
			'ptilo.unknown_author' => '未知作者',
			'ptilo.unlimited' => '不限数量',
			'ptilo.up_to_controller_preferences_batchsize' => ({required Object ph1}) => '最多 ${ph1} 件',
			'ptilo.username' => '用户名',
			'ptilo.username_login' => '用户名 / Login',
			'ptilo.uses_the_ptilo_local_fallback_config_when_the_fushi_module_is_not_loaded' => '当前未装配 Fushi 模块时使用 Ptilo 本地回退配置',
			'ptilo.uses_the_ptilo_local_fallback_config_when_the_rossi_module_is_not_loaded' => '当前未装配 Rossi 模块时使用 Ptilo 本地回退配置',
			'ptilo.v3_reader' => 'V3 阅读器',
			'ptilo.venire_workspace_switch' => 'Venire 工作区切换',
			'ptilo.via_system_dns_proxy_routing' => '走系统 DNS / 代理路由',
			'ptilo.view_details' => '查看详情',
			'ptilo.view_more' => '查看更多 >',
			'ptilo.watch_later' => '稍后再看',
			'ptilo.watch_later_c_watchlateritems_length' => ({required Object ph1}) => '稍后再看 (${ph1})',
			'ptilo.watch_later_c_watchlateritems_length_2' => ({required Object ph1}) => '稍后再看共 ${ph1} 项',
			'ptilo.waterfall' => '瀑布流',
			'ptilo.waterfall_column_density_offset' => '瀑布流列密度偏移',
			'ptilo.waterfall_layout_card_appearance_1_1_replica_of_the_original_long_press_density_panel' => '瀑布流布局与卡片外观（1:1 复刻原版长按密度面板）',
			'ptilo.waterfall_multi_image_carousel_espresso_carousel' => '瀑布流多图轮播（Espresso Carousel）',
			'ptilo.webdav_server_address_e_g_https_dav_jianguoyun_com_dav' => 'WebDAV 服务器地址（如 https://dav.jianguoyun.com/dav/）',
			'ptilo.widget_authorname_progress_progress_100_round' => ({required Object ph1, required Object ph2}) => '${ph1} · 进度 ${ph2}%',
			'ptilo.widget_controller_directnetworkconfig_mode_label_kotlin_image_host' => ({required Object ph1}) => '${ph1} + Kotlin 图床',
			'ptilo.widget_layout_or_full_settings_json_file_path' => '小组件布局或完整设置 JSON 文件路径',
			'ptilo.widget_layout_restore_failed_e' => ({required Object ph1}) => '小组件布局恢复失败：${ph1}',
			'ptilo.widget_section_title_full_advanced_fields' => ({required Object ph1}) => '${ph1}完整高级字段',
			'ptilo.widget_title_widget_fields_length_full_fields' => ({required Object ph1, required Object ph2}) => '${ph1}（${ph2} 项全量字段）',
			'ptilo.work_chapters_length_chapters' => ({required Object ph1}) => ' · ${ph1} 话',
			'ptilo.write_the_current_account_token_into_the_backup_so_it_can_be_restored_on_another_device_without_sign_in' => '将当前账号 Token 写入备份，换设备导入后可免登录恢复',
			'ptilo.writes_to_kotlin_download_concurrent_and_routing_rules_in_sync' => '同步写入 Kotlin `download.concurrent` 与分类规则',
			'ptilo.writes_to_kotlin_ui_language_in_sync' => '同步写入 Kotlin `ui.language`',
			'ptilo.zero_coupling_inheritance_via_venire_source_contracts_all_requests_go_through_the_proxy_free_direct_channel' => '通过 venire_source_contracts 零耦合继承，所有请求统一走免代理直连通道',
			'ptilo.zip_backup_exported_with_res_widgetboardcount_widget_panels_res_path' => ({required Object ph1, required Object ph2}) => '已导出 ZIP 备份（含 ${ph1} 个小组件面板）：${ph2}',
			'ptilo.zip_restore_failed_e' => ({required Object ph1}) => 'ZIP 恢复失败：${ph1}',
			'ptilo.tab_recommend' => '推荐',
			'ptilo.tab_discover' => '发现',
			'ptilo.tab_ranking' => '榜单',
			'ptilo.tab_following' => '动态',
			'ptilo.tab_search' => '搜索',
			'ptilo.tab_library' => '收藏',
			'ptilo.tab_review' => '回顾',
			'ptilo.tab_data' => '数据',
			'ptilo.tab_me' => '我的',
			'ptilo.tab_downloads' => '下载',
			'ptilo.tab_settings' => '设置',
			'ptilo.tab_browser' => '浏览器',
			'ptilo.network_direct_2' => '网络与直连',
			'ptilo.proxy_free_direct_ech_quic_doh_image_host_mirrors_and_network_diagnostics' => '免代理直连、ECH/QUIC、DoH、图床镜像与网络诊断',
			'ptilo.multi_source_booru_2' => '多图源与 Booru',
			'ptilo.danbooru_gelbooru_moebooru_e621_prisma_site_adapters_and_blacklists' => 'Danbooru / Gelbooru / Moebooru / e621 / Prisma 站点适配与黑名单',
			'ptilo.theme_colors_2' => '主题与配色',
			'ptilo.real_time_theme_preview_6_palette_presets_amoled_pure_black_and_contrast' => '实时主题预览、6 套色板预设、AMOLED 纯黑与对比度',
			'ptilo.appearance_details_2' => '外观与详情',
			'ptilo.interface_language_artwork_detail_expansion_multi_image_thumbnail_bar_and_danmaku_style' => '界面语言、作品详情展开方式、多图缩略图底栏与弹幕样式',
			'ptilo.navigation_bubbles_2' => '导航与气泡',
			'ptilo.three_form_sidebar_dock_layout_top_bar_policy_third_bubble_and_back_gesture' => '三形态侧栏、Dock 布局、顶栏策略、第三种气泡与返回手势',
			'ptilo.notifications_pulse_hub_2' => '通知与脉搏中枢',
			'ptilo.desktop_sidebar_middle_notifications_mobile_top_bar_micro_capsules_carousel_interval_and_enabled_components' => '桌面侧栏中部通知、移动端顶栏微胶囊、轮播间隔与启用组件',
			'ptilo.frame_cards_2' => '画框与卡片',
			'ptilo.frame_ratio_info_overlay_density_multi_image_carousel_and_recommended_artist_config' => '画框比例、信息叠层、密度、多图轮播与推荐画师配置',
			'ptilo.reader_controls' => '阅读器与操作',
			'ptilo.multi_image_viewer_engine_reading_direction_action_bindings_and_novel_reader_typography' => '多图查看引擎、阅读方向、操作绑定与小说阅读器排版',
			'ptilo.browse_filter_2' => '浏览与过滤',
			'ptilo.footprint_history_private_bookmarks_bookmarked_filter_waterfall_checkpoint_memory_and_novel_comment_filter' => '足迹历史、私密收藏、已收藏过滤、瀑布流断点记忆与小说评论过滤',
			'ptilo.quick_review_2' => '快速回顾',
			'ptilo.browse_layout_artwork_source_unread_filter_batch_size_and_read_record_reset' => '浏览布局、作品来源、未读过滤、批次数量与已读记录重置',
			'ptilo.card_stack_review_2' => '卡片栈回顾',
			'ptilo.card_stack_spatial_review_switch_dual_threshold_expand_and_spring_damping_parameters' => '卡片栈空间回顾开关、双阈值展开与弹簧物理阻尼参数',
			'ptilo.gesture_commands_2' => '手势命令',
			'ptilo.pure_kotlin_single_stroke_trajectory_gestures_conflict_free_right_click_trigger_real_time_test_and_binding' => '纯血 Kotlin 单笔轨迹手势、右键无冲突触发、实时测试与绑定',
			'ptilo.translation_ai_2' => '翻译与 AI',
			'ptilo.on_device_cloud_translation_engine_replace_compare_style_and_ai_tag_recognition_rules' => '端侧/云端翻译引擎、直接替换/对照风格与 AI 标签识别规则',
			'ptilo.bookmarks_mutes_2' => '收藏与屏蔽',
			'ptilo.favorite_tags_followed_artists_muted_tag_artist_artwork_rule_management' => '收藏标签、关注画师、屏蔽标签/画师/作品规则管理',
			'ptilo.sync_backup_2' => '同步与备份',
			'ptilo.webdav_github_repo_cloud_sync_json_export_and_import_restore' => 'WebDAV / GitHub 仓库云同步、JSON 导出与导入恢复',
			'ptilo.download_config_2' => '下载配置',
			'ptilo.download_directory_naming_template_reversible_migration_concurrent_threads_animated_format_and_category_routing' => '下载目录、命名模板可逆迁移、并发线程、动图格式与分类分流',
			'ptilo.about_ptilo_2' => '关于 Ptilo',
			'ptilo.version_venire_workspace_switch_credits_and_gpl_3_0_license' => '版本号、Venire 工作区切换、致谢与 GPL-3.0 开源协议',
			'ptilo.net_target_app_api' => 'App API',
			'ptilo.net_target_oauth' => 'OAuth',
			'ptilo.net_target_web' => 'Web API',
			'ptilo.net_target_image' => '图片',
			'ptilo.net_purpose_app_api' => '作品详情、推荐和收藏等 Pixiv 应用请求',
			'ptilo.net_purpose_oauth' => '登录后的令牌交换与刷新',
			'ptilo.net_purpose_web' => '使用 Pixiv 网页接口的请求',
			'ptilo.net_purpose_image' => '缩略图与原图的下载请求',
			'ptilo.net_mode_auto' => '自动选择',
			'ptilo.net_mode_enhanced' => 'ECH 加密连接',
			'ptilo.net_mode_quic' => 'HTTP/3 / QUIC',
			'ptilo.net_mode_compatible' => '兼容直连',
			'ptilo.net_mode_standard' => '标准 HTTPS',
			'ptilo.net_summary_enhanced' => 'PiPixiv 路线 · 要求服务端接受加密握手。',
			'ptilo.net_summary_quic' => 'Shaft 路线 · 优先尝试 HTTP/3，不可用时回退。',
			'ptilo.net_summary_compatible' => '通过自定义 DNS 直连，仍验证 HTTPS 证书。',
			'ptilo.net_summary_standard' => '不启用特殊直连策略。',
			'ptilo.site_network_title' => '外部站点网络策略',
			'ptilo.site_network_description' => '为 Ptilo Rust 外站请求分别设置连接方式、DNS 和代理。Pixiv 的 API、网页与图片策略仍由上方目标设置控制。',
			'ptilo.site_network_empty' => '当前没有已注册的 Rust 外部站点。',
			'ptilo.site_network_invalid_profiles' => '站点网络配置格式无效，请修复 network.sitePolicies 后再保存。',
			'ptilo.site_network_source' => '站点',
			'ptilo.site_network_mode' => '连接方式',
			'ptilo.site_network_mode_system' => '跟随系统代理',
			'ptilo.site_network_mode_direct' => '绕过代理直连',
			'ptilo.site_network_mode_custom' => '使用站点代理',
			'ptilo.site_network_doh' => '启用站点 DoH',
			'ptilo.site_network_doh_hint' => '优先通过此站点配置的 DoH 解析目标域名，失败时回退系统 DNS。',
			'ptilo.site_network_doh_endpoint' => 'DoH 地址',
			'ptilo.site_network_proxy' => '代理地址',
			'ptilo.site_network_proxy_hint' => '例如 http://127.0.0.1:7890 或 socks5h://127.0.0.1:1080',
			'ptilo.site_network_sni' => '不发送 TLS SNI',
			'ptilo.site_network_sni_hint' => '仅关闭 SNI 扩展，仍保留 HTTPS 证书验证。',
			'ptilo.site_network_hosts' => '域名 IP 覆盖',
			'ptilo.site_network_hosts_hint' => 'cdn.example.com=192.0.2.10, 2001:db8::10',
			'ptilo.site_network_hosts_help' => '每行填写一个域名与 IP 列表。覆盖只作用于当前站点。',
			'ptilo.site_network_save' => '保存站点策略',
			'ptilo.site_network_reset' => '恢复默认',
			'ptilo.explore' => '探索',
			'ptilo.personal_assets' => '个人资产',
			'ptilo.tools' => '工具',
			'ptilo.collapse' => '收起',
			'ptilo.collapse_sidebar_long_press_right_click_to_switch_forms' => '收起侧栏（长按/右键切换三形态）',
			'ptilo.expand_sidebar_long_press_right_click_to_switch_forms' => '展开侧栏（长按/右键切换三形态）',
			'ptilo.no_readable_image_pages_yet' => '暂无可阅读图片页',
			'ptilo.right_open_rtl' => '右开 RTL',
			'ptilo.left_open_ltr' => '左开 LTR',
			'ptilo.rossi_viewer' => 'Rossi 看图',
			'ptilo.more_actions' => '更多操作',
			'ptilo.switch_sidebar_style_current' => ({required Object ph1}) => '切换侧栏形态（${ph1}）',
			'ptilo.sidebar_style_fushi_expressive' => 'Fushi 侧栏',
			'ptilo.sidebar_style_floating_islands' => '双悬浮岛',
			'ptilo.sidebar_style_classic_rail' => '经典左侧轨',
			'ptilo.stage_live_badge' => '实时',
			'ptilo.stage_test_badge' => '可测试',
			'ptilo.stage_tap_to_test' => '点按舞台即可测试当前设置',
			'ptilo.stage_reset' => '重置',
			'ptilo.stage_sample_artwork' => '示例作品',
			'ptilo.reader_stage_title' => '多图阅读试读台',
			'ptilo.reader_stage_subtitle' => '点按左右半区翻页，阅读模式与方向即时生效',
			'ptilo.reader_stage_page_of' => ({required Object ph1, required Object ph2}) => '第 ${ph1} / ${ph2} 页',
			'ptilo.reader_stage_paged' => '分页翻阅',
			'ptilo.reader_stage_adaptive' => '长条连读',
			'ptilo.reader_stage_tap_left' => '点左侧',
			'ptilo.reader_stage_tap_right' => '点右侧',
			'ptilo.reader_stage_next_page' => '下一页',
			'ptilo.reader_stage_prev_page' => '上一页',
			'ptilo.reader_stage_viewer' => '默认查看器',
			'ptilo.novel_stage_title' => '小说排版实时预览',
			'ptilo.novel_stage_subtitle' => '字号与行距改动直接作用于下方正文',
			'ptilo.novel_stage_sample' => '夏夜的港口风很轻，远处灯塔一明一灭。她把画板靠在栏杆上，铅笔在纸面停了很久，才落下第一笔。',
			'ptilo.novel_stage_chars_per_line' => ({required Object ph1}) => '每行约 ${ph1} 字',
			'ptilo.browse_stage_title' => '浏览行为沙盒',
			'ptilo.browse_stage_subtitle' => '点按卡片留下足迹，点按爱心测试收藏、私密、关注与相关推荐插入',
			'ptilo.browse_stage_context' => '当前场景',
			'ptilo.browse_stage_ctx_rank' => '榜单',
			'ptilo.browse_stage_ctx_recommend' => '推荐流',
			'ptilo.browse_stage_ctx_search' => '搜索结果',
			'ptilo.browse_stage_footprint' => '已记入足迹',
			'ptilo.browse_stage_footprint_off' => '未记录足迹',
			'ptilo.browse_stage_private' => '私密',
			'ptilo.browse_stage_public' => '公开',
			'ptilo.browse_stage_followed' => '已关注画师',
			'ptilo.browse_stage_related_inserted' => '已插入相关推荐',
			'ptilo.browse_stage_unbookmark_blocked' => '当前设置禁止取消收藏',
			'ptilo.browse_stage_filtered_out' => ({required Object ph1}) => '已按设置隐藏 ${ph1} 张已收藏作品',
			'ptilo.browse_stage_empty' => '当前场景下没有可展示的作品',
			'ptilo.browse_stage_bookmark_action' => '收藏',
			'ptilo.browse_stage_unbookmark_action' => '取消收藏',
			'ptilo.pulse_stage_title' => '通知试弹舞台',
			'ptilo.pulse_stage_subtitle' => '点「试弹一条」按当前方位与停留时长真实弹出',
			'ptilo.pulse_stage_fire' => '试弹一条',
			'ptilo.pulse_stage_message' => '阅读进度已保存，可一键恢复',
			'ptilo.pulse_stage_muted' => '本次运行已静音，试弹不会弹出',
			'ptilo.pulse_stage_disabled' => '应用内通知已关闭',
			'ptilo.pulse_stage_sticky' => '常驻直到手动关闭',
			'ptilo.pulse_stage_dismiss_in' => ({required Object ph1}) => '${ph1} 秒后自动收起',
			'ptilo.qr_stage_title' => '快速回顾批次预览',
			'ptilo.qr_stage_subtitle' => '布局、批次数量与已读过滤即时反映在下方批次',
			'ptilo.qr_stage_batch_of' => ({required Object ph1, required Object ph2}) => '本批 ${ph1} 张 · 未读 ${ph2} 张',
			'ptilo.qr_stage_read' => '已读',
			'ptilo.qr_stage_unread' => '未读',
			'ptilo.stage_viewer_native' => '原生查看器',
			'ptilo.stage_viewer_comic_v3' => '漫画 V3',
			'ptilo.stage_viewer_auto_v3' => '多图自动 V3',
			'ptilo.stage_multi_image_mode' => '多图查看方式',
			'ptilo.stage_reading_direction' => '翻页阅读方向',
			'ptilo.stage_novel_font_size' => '小说正文字号',
			'ptilo.stage_novel_line_height' => '小说行距倍数',
			'ptilo.stage_auto_restore' => '自动恢复进度',
			'ptilo.stage_manual_restore' => '手动恢复进度',
			'ptilo.stage_notif_pos_overlay' => '覆盖顶栏',
			'ptilo.stage_notif_pos_below' => '顶栏下方',
			'ptilo.stage_notif_pos_top_end' => '右上角',
			'ptilo.expand' => '展开',
			'ptilo.settings_sidebar_order_title' => '设置侧栏顺序',
			'ptilo.settings_sidebar_order_hint' => '拖动调整顺序，默认与设置首页一致。',
			'ptilo.nav_customize_title' => '导航定制',
			'ptilo.sidebar_material' => '侧栏系统材质',
			'ptilo.sidebar_material_opacity' => '背景不透明度',
			'ptilo.sidebar_material_percent' => ({required Object ph1}) => '${ph1}%',
			'ptilo.nav_customize_hint' => '拖动调整顺序，点击隐藏或移动快捷动作。',
			'ptilo.nav_customize_desktop_tab' => '桌面侧栏',
			'ptilo.nav_customize_mobile_tab' => '移动端 Dock',
			'ptilo.nav_customize_main_section' => '主导航区',
			'ptilo.nav_customize_actions_section' => '底部快捷区',
			'ptilo.nav_customize_actions_hint' => '仅放置快捷动作，可全部隐藏。',
			'ptilo.nav_customize_available' => '待添加',
			'ptilo.nav_customize_action_tag' => '动作',
			'ptilo.nav_customize_move_to_actions' => '移到底部快捷区',
			'ptilo.nav_customize_move_to_main' => '移到主导航区',
			'ptilo.nav_customize_hide' => '隐藏',
			'ptilo.nav_customize_reset' => '重置默认',
			'ptilo.nav_customize_save' => '保存',
			'ptilo.nav_customize_save_failed' => '无法保存导航设置，请重试。',
			'ptilo.nav_action_quick_hub' => '快捷中枢',
			'ptilo.nav_action_customize' => '定制',
			'ptilo.nav_action_switch_style' => '切换侧栏形态',
			'ptilo.confirm' => '确定',
			'ptilo.select_all' => '全选',
			'ptilo.deselect_all' => '全不选',
			'ptilo.load_failed' => '加载失败',
			'ptilo.no_more' => '已经到底啦',
			'ptilo.quick_actions' => '快捷操作',
			'ptilo.selected_count' => '{count} 项已选',
			'ptilo.selected_ratio' => '已选 {selected} / {total} 项',
			'ptilo.refresh_retry' => '刷新重试',
			'ptilo.test_hint' => '点按舞台即可测试',
			'ptilo.live_badge' => '实时',
			'ptilo.motion_tier_title' => '动效等级（性能与质感）',
			'ptilo.motion_tier_subtitle' => '关闭或精简后不加载重型弹簧、弹性按压与着色器，节省 CPU 与内存',
			'ptilo.motion_tier_off' => '关闭',
			'ptilo.motion_tier_reduced' => '精简',
			'ptilo.motion_tier_standard' => '标准',
			'ptilo.motion_tier_rich' => '丰富',
			'ptilo.motion_tier_desc_off' => '零动效控制器与着色器，极致省电低占用',
			'ptilo.motion_tier_desc_reduced' => '仅保留必要状态切换，关闭弹性与着色器',
			'ptilo.motion_tier_desc_standard' => '启用弹簧物理与拖拽开关，不加载 GPU 着色器与整帧快照',
			'ptilo.motion_tier_desc_rich' => '全量 FlClash 物理动效：拖拽开关、弹性按压、流光着色器、主题快照淡入',
			'ptilo.artist_filter_all' => '全部',
			'ptilo.artist_related_title' => '相关画师',
			'ptilo.artist_related_loading' => '正在加载相关画师...',
			'ptilo.artist_related_empty' => '暂无相关画师推荐',
			'ptilo.image_host_auto_race' => '自动择优 (Parfait 竞速)',
			'ptilo.image_host_race_action' => '图片源自动测速',
			'ptilo.image_host_race_subtitle' => '并发探测官方源与公共镜像的实时延迟与吞吐，自动推荐最快线路',
			'ptilo.image_host_race_running' => '正在并发测速图片线路...',
			'ptilo.image_host_apply_auto' => '应用自动择优 (AUTO)',
			'ptilo.layered_probe_action' => '五层连通性探测',
			'ptilo.layered_probe_subtitle' => '依次定位系统 DNS、DoH/ECH、TCP 443、TLS 握手与图片源瓶颈并给出设置建议',
			'ptilo.layered_probe_running' => '正在逐层探测 DNS / DoH / TCP / TLS...',
			'ptilo.ws_switch_title' => '切换工作空间',
			'ptilo.ws_manage_entry' => '管理 / 新建工作空间…',
			'ptilo.ws_manage_title' => '工作空间管理（Workspace）',
			'ptilo.ws_manage_desc' => '每个工作空间自由组合全局已注册的 Pixiv / Booru 图源实例，切换空间时各自保留导航与搜索状态。',
			'ptilo.ws_current_badge' => '当前',
			'ptilo.ws_pin' => '置顶',
			'ptilo.ws_unpin' => '取消置顶',
			'ptilo.ws_create_new' => '新建自定义空间',
			'ptilo.ws_edit_title' => '编辑工作空间',
			'ptilo.ws_name_label' => '空间名称（如 Anime / 壁纸精选）',
			'ptilo.ws_icon_label' => '图标缩写',
			'ptilo.ws_subtitle_label' => '副标题说明',
			'ptilo.ws_bind_providers' => '绑定图源实例（自由组合）',
			'ptilo.ws_provider_count' => ({required Object ph1}) => '已绑定 ${ph1} 个图源实例',
			'ptilo.ws_edit' => '编辑',
			'ptilo.ws_delete' => '删除',
			'ptilo.ws_save' => '保存',
			'ptilo.artist_mix_sort_date_desc' => '最新',
			'ptilo.artist_mix_sort_date_asc' => '最早',
			'ptilo.artist_mix_sort_popular' => '热门',
			'ptilo.artist_mix_sort_score' => '评分',
			'ptilo.artist_mix_sort_title' => '标题',
			'ptilo.artist_mix_search_hint' => '在作品中搜索',
			'ptilo.artist_mix_favorites_only' => '仅收藏',
			'ptilo.artist_mix_load_more' => '加载更多作品',
			'ptilo.artist_mix_page' => ({required Object page, required Object total}) => '第 ${page} / ${total} 页',
			'ptilo.artist_mix_also_on' => ({required Object sites}) => '也见于 ${sites}',
			'ptilo.pawchive_account_title' => 'Pawchive 账号',
			'ptilo.pawchive_logged_out' => '未登录。登录后可导入或推送收藏的创作者。',
			'ptilo.pawchive_logged_in' => ({required Object user, required Object count}) => '已登录 ${user} · 本地 ${count} 位创作者',
			'ptilo.pawchive_mode_cookie' => '粘贴 Cookie',
			'ptilo.pawchive_mode_password' => '账号密码',
			'ptilo.pawchive_username' => '用户名',
			'ptilo.pawchive_cookie' => 'session Cookie',
			'ptilo.pawchive_password' => '密码',
			'ptilo.pawchive_login' => '登录',
			'ptilo.pawchive_logout' => '退出登录',
			'ptilo.pawchive_import' => '从 Pawchive 导入收藏',
			'ptilo.pawchive_push' => '推送本地收藏',
			'ptilo.pawchive_imported' => ({required Object count}) => '新导入 ${count} 位创作者',
			'ptilo.pawchive_pushed' => ({required Object count}) => '已推送 ${count} 位创作者',
			'ptilo.pawchive_err_empty' => '请填写完整',
			'ptilo.pawchive_err_credentials' => '用户名或密码错误',
			'ptilo.pawchive_err_expired' => '会话已过期，请重新登录',
			'ptilo.pawchive_err_server' => 'Pawchive 服务器错误',
			'ptilo.pawchive_err_network' => '网络错误',
			'ptilo.preset_gallery_layout_list' => '列表',
			'ptilo.preset_gallery_layout_masonry' => '瀑布流',
			'ptilo.preset_gallery_layout_feed' => '信息流',
			'ptilo.preset_gallery_carousel_title' => '已采集最热门',
			'ptilo.preset_gallery_carousel_empty' => '暂无已采集作品',
			'ptilo.preset_gallery_carousel_count' => ({required Object ph1}) => '轮播 ${ph1} 张',
			'ptilo.preset_gallery_carousel_decrease' => '减少轮播数量',
			'ptilo.preset_gallery_carousel_increase' => '增加轮播数量',
			'ptilo.preset_gallery_collected' => ({required Object ph1}) => '已采集 ${ph1} 篇',
			'ptilo.preset_gallery_layout_switch' => '切换布局',
			'ptilo.preset_gallery_layout_switch_tooltip' => '切换布局（长按调整密度）',
			'ptilo.tag_dict_section_title' => '多站点标签词典与手工覆写',
			'ptilo.tag_dict_section_subtitle' => '离线 3 层存储（公共词典 / 锁定覆写 / 别名），支持预设同步、版本回滚与 Pawchive 标签采集',
			'ptilo.tag_dict_search_keywords' => 'tag dictionary override alias pawchive 标签 词典 覆写 别名 同步 回滚',
			'ptilo.tag_dict_sync_include_chip' => '标签词典手工覆写/别名/本地标注',
			'ptilo.tag_dict_stat_sites' => ({required Object count}) => '站点词库 ${count}',
			'ptilo.tag_dict_stat_overrides' => ({required Object count}) => '手工覆写 ${count}',
			'ptilo.tag_dict_stat_aliases' => ({required Object count}) => '用户别名 ${count}',
			'ptilo.tag_dict_stat_observed' => ({required Object count}) => 'Archive 采集 ${count}',
			'ptilo.tag_dict_presets_title' => '官方推荐预设词库',
			'ptilo.tag_dict_sync_preset' => '在线同步',
			'ptilo.tag_dict_syncing' => '正在下载并校验同步词库…',
			'ptilo.tag_dict_import_local' => '本地/自定义导入',
			'ptilo.tag_dict_versions' => '版本与回滚',
			'ptilo.tag_dict_crosslink_title' => '派生跨站标签映射（Pixiv → Danbooru）',
			'ptilo.tag_dict_crosslink_subtitle' => '读取已激活的 Pixiv / Danbooru / Wiki Other names / 别名词典，重建 cross_links 对应关系（离线，可重复执行）',
			'ptilo.tag_dict_crosslink_build' => '重建映射表',
			'ptilo.tag_dict_crosslink_building' => '正在重建跨站标签映射…',
			'ptilo.tag_dict_crosslink_success' => ({required Object links, required Object names, required Object aliases, required Object other}) => '跨站映射已派生：${links} 条（名称 ${names} · 别名 ${aliases} · Other names ${other}）',
			'ptilo.tag_dict_crosslink_current' => ({required Object count}) => '当前映射：${count} 条',
			'ptilo.tag_dict_crosslink_none' => '尚未派生映射表',
			'ptilo.tag_dict_online_lookup_title' => '允许在线补充查询未收录标签',
			'ptilo.tag_dict_online_lookup_subtitle' => '默认关闭；仅当离线词典未命中且显式触发时访问 Pixiv Web 翻译接口并写入可清理缓存',
			'ptilo.tag_dict_llm_fallback_title' => '允许端侧/AI 兜底翻译低频标签',
			'ptilo.tag_dict_llm_fallback_subtitle' => '默认关闭；优先级最低，绝不会覆盖社区词典或手工锁定译名',
			'ptilo.tag_dict_tab_lookup' => '查词与检索',
			'ptilo.tag_dict_tab_user_layer' => '手工覆写与别名',
			'ptilo.tag_dict_tab_observed' => 'Archive 采集',
			'ptilo.tag_dict_site_label' => '站点命名空间',
			'ptilo.tag_dict_service_label' => '子服务 (可选)',
			'ptilo.tag_dict_query_hint' => '输入原始标签、别名或中文译名进行查询',
			'ptilo.tag_dict_search_action' => '查询词条',
			'ptilo.tag_dict_empty_search' => '未找到匹配词条，可先同步预设词典或直接查看标签释义卡片新建手工覆写。',
			'ptilo.tag_dict_overrides_title' => '手工覆写规则',
			'ptilo.tag_dict_aliases_title' => '用户检索别名',
			'ptilo.tag_dict_add_override' => '新建覆写',
			'ptilo.tag_dict_add_alias' => '新建别名',
			'ptilo.tag_dict_edit' => '编辑',
			'ptilo.tag_dict_delete' => '删除',
			'ptilo.tag_dict_locked_badge' => '已锁定',
			'ptilo.tag_dict_unlocked_badge' => '未锁定',
			'ptilo.tag_dict_no_overrides' => '暂无手工覆写，点击标签菜单「查看中文含义 / 百科解释」即可添加。',
			'ptilo.tag_dict_no_aliases' => '暂无自定义别名；别名仅用于搜索召回，不会提交为远端标签。',
			'ptilo.tag_dict_observed_hint' => '被动记录 Pawchive / Kemono 等站点实际出现的帖子标签（按服务严格隔离）。',
			'ptilo.tag_dict_observed_empty' => '当前服务下暂无已采集标签。',
			'ptilo.tag_dict_observed_posts' => ({required Object count}) => '${count} 次出现',
			'ptilo.tag_dict_create_override_for_tag' => '设为覆写',
			'ptilo.tag_dict_import_dialog_title' => '导入或同步站点标签词典',
			'ptilo.tag_dict_import_mirror' => '下载路线',
			'ptilo.tag_dict_mirror_direct' => '官方直连 / CDN',
			'ptilo.tag_dict_mirror_gh_proxy' => 'GH-Proxy 镜像',
			'ptilo.tag_dict_mirror_ghfast' => 'GHFast 镜像',
			'ptilo.tag_dict_input_format' => '数据格式',
			'ptilo.tag_dict_local_path' => '本地文件路径（可选）',
			'ptilo.tag_dict_custom_url' => '自定义下载 URL（可选）',
			'ptilo.tag_dict_import_success' => ({required Object site, required Object rev, required Object rows}) => '词库已激活：${site} (${rev}) · ${rows} 条标签',
			'ptilo.tag_dict_versions_dialog_title' => '词典发布版本与回滚',
			'ptilo.tag_dict_active_rev' => ({required Object rev}) => '当前版本：${rev}',
			'ptilo.tag_dict_rollback_btn' => '回滚到此版本',
			'ptilo.tag_dict_rollback_done' => ({required Object site, required Object rev}) => '已回滚 ${site} 至版本 ${rev}',
			'ptilo.tag_dict_no_versions' => '尚未导入任何版本化公共词典。',
			'ptilo.tag_dict_override_dialog_title' => '编辑手工标签覆写',
			'ptilo.tag_dict_raw_tag_label' => '原始标签 (Raw Tag)',
			'ptilo.tag_dict_display_name_label' => '中文显示译名',
			'ptilo.tag_dict_note_label' => '备注说明 (可选)',
			'ptilo.tag_dict_lock_override_title' => '锁定该译名（最高优先级）',
			'ptilo.tag_dict_lock_override_subtitle' => '启用后公共词典更新或在线查询都不会覆盖你的手工翻译',
			'ptilo.tag_dict_alias_dialog_title' => '新增标签检索别名',
			'ptilo.tag_dict_alias_label' => '别名关键词 (仅用于检索)',
			'ptilo.tag_dict_target_canonical_label' => '指向规范标签 (Canonical Tag)',
			'ptilo.tag_dict_save' => '保存',
			'ptilo.tag_dict_cancel' => '取消',
			'ptilo.tag_dict_close' => '关闭',
			'ptilo.tag_dict_meaning_title' => '标签五概念百科与覆写',
			'ptilo.tag_dict_concept_raw' => '原始标签 Raw Tag',
			'ptilo.tag_dict_concept_canonical' => '规范标签 Canonical Tag',
			'ptilo.tag_dict_concept_category_posts' => ({required Object category, required Object count}) => '${category} · ${count} 作品',
			'ptilo.tag_dict_concept_aliases' => '别名 (仅召回，不提交远端)',
			'ptilo.tag_dict_concept_translations' => '多来源译名列表',
			'ptilo.tag_dict_concept_description' => '百科释义 / 说明',
			'ptilo.tag_dict_no_translation_yet' => '离线词典暂未收录该标签的中文译名。',
			'ptilo.tag_dict_online_lookup_now' => '在线补充查询',
			'ptilo.tag_dict_online_opt_in_hint' => '隐私保护：当前在线补充默认关闭，点击「在线补充查询」才发起请求。',
			'ptilo.tag_dict_remove_override' => '移除覆写',
			'ptilo.tag_dict_priority_badge' => ({required Object rank, required Object source}) => 'P${rank} · ${source}',
			'ptilo.tag_dict_categories_title' => '标签分类',
			'ptilo.tag_dict_category_posts' => ({required Object count}) => '${count} 作品',
			'ptilo.tag_dict_category_general' => '通用',
			'ptilo.tag_dict_category_character' => '角色',
			'ptilo.tag_dict_category_person' => '真人',
			'ptilo.tag_dict_category_artist' => '画师',
			'ptilo.tag_dict_category_copyright' => '作品',
			'ptilo.tag_dict_category_anime' => '动画',
			'ptilo.tag_dict_category_manga' => '漫画',
			'ptilo.tag_dict_category_novel' => '小说',
			'ptilo.tag_dict_category_game' => '游戏',
			'ptilo.tag_dict_category_original' => '原创',
			'ptilo.tag_dict_category_design' => '设计',
			'ptilo.tag_dict_category_art' => '美术',
			'ptilo.tag_dict_category_music' => '音乐',
			'ptilo.tag_dict_category_event' => '活动',
			'ptilo.tag_dict_category_quote' => '台词',
			'ptilo.tag_dict_category_doujin' => '同人',
			'ptilo.tag_dict_category_figure' => '手办',
			'ptilo.tag_dict_category_meta' => '元标签',
			'ptilo.bookmark_org_menu_entry' => '本地标注与 Agent 整理',
			'ptilo.bookmark_org_library_btn' => '整理收藏与标签',
			'ptilo.bookmark_org_sheet_title' => '收藏管理与 Agent 整理工作台',
			'ptilo.bookmark_org_tab_local' => '本地私有标签',
			'ptilo.bookmark_org_tab_agent' => 'Agent 批量整理',
			'ptilo.bookmark_org_tab_audit' => '审计日志与回滚',
			'ptilo.bookmark_org_work_count' => ({required Object count, required Object source}) => '已选 ${count} 项作品 (${source})',
			'ptilo.bookmark_org_remote_tags_readonly' => '远端站点标签（只读提交，仅使用原始标签）',
			'ptilo.bookmark_org_local_tags_title' => '本地私有标签（跨设备云同步，不上传站点）',
			'ptilo.bookmark_org_add_local_hint' => '输入新增本地标签（支持中文或英文短语）',
			'ptilo.bookmark_org_add_btn' => '添加',
			'ptilo.bookmark_org_empty_tags' => '暂无标签',
			'ptilo.bookmark_org_target_scope' => '作用范围',
			'ptilo.bookmark_org_scope_remote_tags' => 'Pixiv 远端收藏标签',
			'ptilo.bookmark_org_scope_local_tags' => '本地私有标签',
			'ptilo.bookmark_org_scope_remote_favorite' => '外站远端收藏状态',
			'ptilo.bookmark_org_resolution_mode' => '远端标签安全解析策略',
			'ptilo.bookmark_org_mode_strict' => '严格原始标签 (阻止中文译名)',
			'ptilo.bookmark_org_mode_canonical' => '唯一反查规范标签',
			'ptilo.bookmark_org_add_tags_input' => '计划添加标签（逗号分隔）',
			'ptilo.bookmark_org_remove_tags_input' => '计划移除标签（逗号分隔）',
			'ptilo.bookmark_org_preview_plan' => '生成预览计划 (Dry-Run)',
			'ptilo.bookmark_org_guard_blocked_title' => '远端标签防护已拦截：检测到未解析的展示译名',
			'ptilo.bookmark_org_guard_blocked_hint' => '展示译名不可直接提交至站点收藏接口；请改用候选原始标签或切换至「本地私有标签」。',
			'ptilo.bookmark_org_guard_candidates' => ({required Object candidates}) => '候选原始标签：${candidates}',
			'ptilo.bookmark_org_plan_hash' => ({required Object hash}) => '计划校验摘要：${hash}',
			'ptilo.bookmark_org_diff_before' => ({required Object tags}) => '变更前：${tags}',
			'ptilo.bookmark_org_diff_after' => ({required Object add, required Object remove}) => '计划新增：${add} · 计划移除：${remove}',
			'ptilo.bookmark_org_confirm_checkbox' => '我已核对以上 Dry-Run 差异，授权核心按此计划执行变更',
			'ptilo.bookmark_org_apply_btn' => '确认并执行计划',
			'ptilo.bookmark_org_applied_summary' => ({required Object ok, required Object skip, required Object fail}) => '执行完成：成功 ${ok}，幂等跳过 ${skip}，失败 ${fail}',
			'ptilo.bookmark_org_refresh_logs' => '刷新审计记录',
			'ptilo.bookmark_org_no_logs' => '暂无 Agent 整理执行记录。',
			'ptilo.bookmark_org_retry_btn' => '重试',
			'ptilo.bookmark_org_rollback_btn' => '一键回滚',
			'ptilo.bookmark_org_rollback_done' => ({required Object ok, required Object fail}) => '回滚完成：已恢复 ${ok} 项（失败 ${fail}）',
			'ptilo.tag_dict_cross_site_title' => '跨站对应（Danbooru）',
			'ptilo.tag_dict_cross_site_confidence' => ({required Object percent}) => '置信度 ${percent}%',
			'ptilo.tag_dict_cross_site_via_name' => '名称匹配',
			'ptilo.tag_dict_cross_site_via_alias' => '别名匹配',
			'ptilo.tag_dict_cross_site_via_other_name' => 'Wiki Other names',
			'ptilo.tag_dict_cross_site_more' => ({required Object count}) => '还有 ${count} 个对应词条',
			'ptilo.tag_dict_cross_site_other_names' => '其他名称',
			'ptilo.tag_dict_group_by_category' => '按分类',
			'ptilo.tag_dict_grouping_on' => '分类中',
			'ptilo.tag_dict_group_uncategorized' => '未分类',
			'ptilo.reaction_menu_action' => 'Emoji 评价',
			'ptilo.reaction_add' => '添加评价',
			'ptilo.reaction_more' => '更多',
			'ptilo.reaction_close' => '关闭',
			'ptilo.reaction_cancel' => '取消',
			'ptilo.reaction_save' => '保存',
			'ptilo.reaction_artist_section_title' => '我的评价',
			'ptilo.reaction_detail_section_label' => '评价',
			'ptilo.reaction_plain_keep_tooltip' => '仅留存（未贴 Emoji）',
			'ptilo.reaction_picker_title_artwork' => '为作品添加 Emoji 评价',
			'ptilo.reaction_picker_title_artist' => '为画师添加 Emoji 评价',
			'ptilo.reaction_picker_search_hint' => '搜索名称、Emoji 或等价标签',
			'ptilo.reaction_picker_recent' => '最近使用',
			'ptilo.reaction_picker_empty_search' => '没有匹配的 Emoji',
			'ptilo.reaction_picker_selected_count' => ({required Object count}) => '已选 ${count} 项',
			'ptilo.reaction_picker_create_custom' => '自定义 Emoji',
			'ptilo.reaction_custom_dialog_title' => '新建自定义 Emoji',
			'ptilo.reaction_custom_glyph_hint' => 'Emoji 字符（如 🌟）',
			'ptilo.reaction_custom_name_hint' => '必填展示名称',
			'ptilo.reaction_custom_tag_hint' => '可选等价标签（与搜索/收藏标签互通）',
			'ptilo.reaction_group_love' => '喜爱',
			'ptilo.reaction_group_style' => '画风',
			'ptilo.reaction_group_composition' => '构图',
			'ptilo.reaction_group_color' => '色彩',
			'ptilo.reaction_group_mood' => '情绪',
			'ptilo.reaction_group_utility' => '用途',
			'ptilo.reaction_group_other' => '其他',
			'ptilo.reaction_removed_with_keep_exit' => ({required Object emoji}) => '已移除 ${emoji} 并移出本地留存',
			'ptilo.reaction_removed' => ({required Object emoji}) => '已移除 ${emoji}',
			'ptilo.reaction_undo' => '撤销',
			'ptilo.reaction_undone' => '已撤销评价变更',
			'ptilo.reaction_settings_title' => 'Emoji 评价与轮盘',
			'ptilo.reaction_settings_subtitle' => '固定方位肌肉记忆轮盘、可选第二环与留存联动',
			'ptilo.reaction_settings_auto_bookmark_title' => '打 Emoji 时同步远端收藏',
			'ptilo.reaction_settings_auto_bookmark_desc' => '默认关闭（仅纳入本地留存）。开启后添加 Emoji 会同步收藏，移除 Emoji 不会取消收藏。',
			'ptilo.reaction_settings_inner_ring' => '内圈固定槽位',
			'ptilo.reaction_settings_outer_ring' => '外圈固定槽位',
			'ptilo.reaction_settings_second_ring_title' => '启用第二环（外圈）',
			'ptilo.reaction_settings_second_ring_desc' => '按住拖过外圈边界可触发固定方位第二环槽位',
			'ptilo.reaction_settings_slot_count' => '槽位数量',
			'ptilo.reaction_settings_haptics' => '扇区与越环触觉反馈',
			_ => null,
		} ?? switch (path) {
			'ptilo.reaction_settings_show_labels' => '轮盘下方显示含义',
			'ptilo.reaction_settings_show_labels_short' => '下方含义',
			'ptilo.reaction_settings_twitter_font' => '推特 Emoji 字体',
			'ptilo.reaction_settings_twitter_font_short' => '推特字体',
			'ptilo.reaction_settings_auto_bookmark_short' => '同步收藏',
			'ptilo.reaction_settings_second_ring_short' => '第二环',
			'ptilo.reaction_settings_haptics_short' => '触感',
			'ptilo.reaction_settings_customize_slots' => '槽位与管理',
			'ptilo.reaction_settings_preview_wheel' => '试滑轮盘',
			'ptilo.reaction_settings_reset' => '恢复默认槽位',
			'ptilo.reaction_settings_pick_slot_title' => ({required Object index}) => '选择槽位 #${index} 的 Emoji',
			'ptilo.reaction_filter_section_title' => 'Emoji 评价筛选',
			'ptilo.reaction_filter_artwork_scope' => '作品评价',
			'ptilo.reaction_filter_artist_scope' => '画师评价',
			'ptilo.reaction_filter_mode_any' => '任一',
			'ptilo.reaction_filter_mode_all' => '全部',
			'ptilo.reaction_filter_mode_exclude' => '排除',
			'ptilo.reaction_filter_keep_scope' => '留存范围',
			'ptilo.reaction_filter_keep_all' => '全部',
			'ptilo.reaction_filter_keep_plain_only' => '仅留存 / 未贴 Emoji',
			'ptilo.reaction_filter_keep_reacted_only' => '已贴 Emoji',
			'ptilo.reaction_filter_keep_only' => '仅本地留存',
			'ptilo.reaction_vault_all_kept' => '全部留存',
			'ptilo.reaction_vault_plain_keep' => '仅留存 / 未贴 Emoji',
			'ptilo.reaction_saved_views_title' => '动态视图',
			'ptilo.reaction_saved_view_save' => '保存当前筛选为视图',
			'ptilo.reaction_saved_view_save_short' => '保存视图',
			'ptilo.reaction_saved_view_manage' => '管理视图',
			'ptilo.reaction_saved_view_name_label' => '视图名称',
			'ptilo.reaction_saved_view_rename' => '重命名',
			'ptilo.reaction_saved_view_update_conditions' => '更新为当前筛选',
			'ptilo.reaction_saved_view_delete' => '删除视图',
			'ptilo.reaction_saved_view_empty' => '尚未保存动态视图',
			'ptilo.reaction_saved_view_delete_hint' => '仅删除动态视图，不会影响任何 Emoji 评价或本地留存数据。',
			'ptilo.reaction_saved_view_saved_toast' => ({required Object name}) => '已保存动态视图「${name}」',
			'ptilo.reaction_saved_view_default_name' => 'Emoji 筛选视图',
			'ptilo.reaction_batch_add' => '批量评价',
			'ptilo.reaction_batch_remove' => '批量移除评价',
			'ptilo.reaction_batch_add_title' => ({required Object count}) => '为已选 ${count} 件作品追加 Emoji',
			'ptilo.reaction_batch_add_hint' => '追加所选 Emoji，不会覆盖各作品已有的其他评价。',
			'ptilo.reaction_batch_remove_title' => ({required Object count}) => '从已选 ${count} 件作品移除 Emoji',
			'ptilo.reaction_batch_remove_hint' => '仅显示当前选中作品已有的 Emoji 并集。',
			'ptilo.reaction_batch_remove_empty' => '已选作品当前没有任何 Emoji 评价。',
			'ptilo.reaction_batch_apply_done' => ({required Object count}) => '已更新 ${count} 件作品的评价',
			'ptilo.reaction_select_mode' => '多选',
			'ptilo.reaction_quick_review_dial_label' => 'Emoji 评价',
			'ptilo.reaction_sync_include_chip' => 'Emoji 评价',
			'ptilo.reaction_custom_edit_title' => '编辑自定义 Emoji',
			'ptilo.reaction_custom_mode_unicode' => 'Unicode 字符',
			'ptilo.reaction_custom_mode_image' => '本地图片',
			'ptilo.reaction_custom_image_ref_hint' => '本地图片路径（PNG / WebP / JPG）',
			'ptilo.reaction_custom_name_required' => '请输入展示名称',
			'ptilo.reaction_custom_visual_required' => '请输入 Emoji 字符或本地图片路径',
			'ptilo.reaction_catalog_manage_title' => 'Emoji 词表与展示优先级',
			'ptilo.reaction_catalog_manage_subtitle' => '调整排序决定卡片右上角前 3 枚展示优先级；支持自建、编辑与删除自定义 Emoji',
			'ptilo.reaction_catalog_move_up' => '上移',
			'ptilo.reaction_catalog_move_down' => '下移',
			'ptilo.reaction_catalog_edit' => '编辑',
			'ptilo.reaction_catalog_delete' => '删除',
			'ptilo.reaction_catalog_builtin_badge' => '内置',
			'ptilo.reaction_artist_apply_all_btn' => '应用到全部作品',
			'ptilo.reaction_artist_apply_all_title' => '一键应用到该画师全部作品',
			'ptilo.reaction_artist_apply_all_body' => ({required Object emojis, required Object count}) => '将把画师当前的 ${emojis} 追加到已加载的 ${count} 件作品（不覆盖各作品已有评价，并自动纳入本地留存）。操作可在 5 秒内撤销。',
			'ptilo.reaction_artist_apply_all_done' => ({required Object count}) => '已将画师评价应用到 ${count} 件作品',
			'ptilo.reaction_rating_label' => '评分',
			'ptilo.reaction_rating_clear' => '清除评分',
			'ptilo.reaction_rating_unrated' => '未评分',
			'ptilo.reaction_rating_set_toast' => ({required Object score}) => '已评分 ${score}',
			'ptilo.reaction_rating_cleared_toast' => '已清除评分',
			'ptilo.reaction_rating_cleared_with_keep_exit' => '已清除评分并移出留存',
			'ptilo.reaction_vault_rated_only' => '已评分',
			'ptilo.reaction_filter_rating_title' => '评分筛选',
			'ptilo.reaction_filter_rating_all' => '全部',
			'ptilo.reaction_filter_rating_rated' => '已评分',
			'ptilo.reaction_filter_rating_unrated' => '未评分',
			'ptilo.reaction_filter_rating_range' => ({required Object min, required Object max}) => '评分区间 ${min}–${max}',
			'ptilo.reaction_sort_rating' => '按评分',
			'ptilo.reaction_sort_rating_short' => '评分',
			'ptilo.reaction_rating_badge_tooltip' => ({required Object score}) => '评分 ${score}（点击调整）',
			'ptilo.reaction_rating_unrated_tooltip' => '点击打分（0–10）',
			'ptilo.x_video_label' => '视频',
			'ptilo.x_video_play' => '播放视频',
			'ptilo.x_video_pause' => '暂停',
			'ptilo.x_video_backward' => '后退 10 秒',
			'ptilo.x_video_forward' => '前进 10 秒',
			'ptilo.x_video_volume' => '音量',
			'ptilo.x_video_subtitles' => '字幕',
			'ptilo.x_video_speed' => '播放速度',
			'ptilo.x_video_more' => '更多',
			'ptilo.x_video_info' => '媒体信息',
			'ptilo.x_video_fullscreen' => '全屏',
			'ptilo.x_video_error' => '视频加载失败',
			'ptilo.x_video_retry' => '重试',
			'ptilo.x_video_buffering' => '缓冲中…',
			'ptilo.site_network_save_failed' => '站点网络策略未能保存，请检查后端连接后重试。',
			'ptilo.site_network_benchmark' => '测速并应用最快方案',
			'ptilo.site_network_benchmark_running' => '正在并行测速…',
			'ptilo.site_network_benchmark_results' => '网络组合测速结果',
			'ptilo.site_network_benchmark_doh' => 'DoH',
			'ptilo.site_network_benchmark_system_dns' => '系统 DNS',
			'ptilo.site_network_benchmark_omit_sni' => '不发送 SNI',
			'ptilo.site_network_benchmark_keep_sni' => '发送 SNI',
			'ptilo.site_network_benchmark_reachable' => ({required Object latency}) => '可连接 · ${latency} 毫秒',
			'ptilo.site_network_benchmark_unreachable' => '连接失败',
			'ptilo.site_network_benchmark_recommended' => '优选',
			'ptilo.site_network_benchmark_applied_label' => '已应用',
			'ptilo.site_network_benchmark_applied' => ({required Object latency}) => '已应用最快方案 · ${latency} 毫秒',
			'ptilo.site_network_benchmark_failed' => '所有网络组合均未连接成功，已保留当前策略。',
			'ptilo.site_network_invalid_proxy' => '代理地址无效，请使用 http、https 或 socks5 URL。',
			'ptilo.site_network_invalid_doh' => 'DoH 地址无效，请填写有效的 HTTPS URL。',
			'novelDownloadStudio.merge' => '合并为一本',
			'novelDownloadStudio.individual' => '逐篇下载',
			'novelDownloadStudio.mergeDownload' => '合并下载',
			'novelDownloadStudio.batchDownload' => '批量下载',
			'novelDownloadStudio.downloadSeries' => '下载系列',
			'novelDownloadStudio.bookTitle' => '书名（留空自动命名）',
			'novelDownloadStudio.smartOrder' => '智能排序',
			'novelDownloadStudio.seriesOrder' => '按系列分组',
			'novelDownloadStudio.authorOrder' => '按作者分组',
			'novelDownloadStudio.titleAscending' => '标题升序',
			'novelDownloadStudio.titleDescending' => '标题降序',
			'novelDownloadStudio.oldestFirst' => '最早发布',
			'novelDownloadStudio.newestFirst' => '最新发布',
			'novelDownloadStudio.mostBookmarked' => '收藏数降序',
			'novelDownloadStudio.shortestFirst' => '字数升序',
			'novelDownloadStudio.longestFirst' => '字数降序',
			'novelDownloadStudio.manualOrder' => '手动顺序',
			'novelDownloadStudio.moveUp' => '上移',
			'novelDownloadStudio.moveDown' => '下移',
			'novelDownloadStudio.search' => '筛选小说',
			'novelDownloadStudio.selectAll' => '全选',
			'novelDownloadStudio.selectNone' => '全不选',
			'novelDownloadStudio.selected' => ({required Object count, required Object total}) => '已选 ${count} / ${total} 篇',
			'novelDownloadStudio.completed' => ({required Object done, required Object total}) => '已完成 ${done} / ${total} 篇',
			'novelDownloadStudio.failed' => ({required Object error}) => '操作失败：${error}',
			'novelDownloadStudio.empty' => '没有可下载的小说',
			'novelDownloadStudio.retry' => '重试',
			'searchDatePreview.dialogAutoSwitchedNonPremiumTitle' => '已自动禁用预览与非会员热度排序，并切换为「最新」',
			'searchDatePreview.dialogAutoSwitchedPreviewTitle' => '已自动禁用「预览」，并切换为「最新」',
			'searchDatePreview.dialogDisabledNonPremiumTitle' => '按日期筛选时已禁用「预览」及非会员热度排序',
			'searchDatePreview.dialogDisabledPreviewTitle' => '按日期筛选时已禁用「预览」',
			'searchDatePreview.dialogDisabledNonPremiumSubtitle' => 'Pixiv 热度预览接口不支持投稿时间过滤，且非会员无法使用按热度/男女性向排序；已保留「最新」与「最早」排序。',
			'searchDatePreview.dialogDisabledPreviewSubtitle' => 'Pixiv 热度预览接口不支持投稿时间过滤，已保留标准热度与时间排序。',
			'searchDatePreview.disabledPreviewToast' => '按投稿时间筛选时不支持「预览」，请先将投稿时间设为不限',
			'searchDatePreview.disabledNonPremiumPopularToast' => '按投稿时间筛选时，非会员账户不支持该热度排序，已改为使用时间排序',
			'searchDatePreview.invalidDateFormat' => '日期格式无效，请使用 YYYY-MM-DD（例如 2026-10-01）',
			'searchDatePreview.startDateAfterEndDate' => '开始日期不能晚于结束日期',
			'searchDatePreview.dateRangeExceedsOneYear' => 'Pixiv 搜索的投稿时间跨度不能超过 1 年',
			'searchDatePreview.resultsPreviewDisabledTitle' => '已自动屏蔽「预览」，改为按「最新」排序搜索',
			'searchDatePreview.resultsPreviewDisabledSubtitle' => 'Pixiv 热度预览不支持按投稿时间筛选；如需使用预览排序，请先清除投稿时间限制。',
			'searchDatePreview.resultsNonPremiumFallbackTitle' => '按日期筛选时已自动切换为「最新」排序',
			'searchDatePreview.resultsNonPremiumFallbackSubtitle' => '当前非会员账号在使用投稿时间筛选时会自动绕过热度预览接口，避免日期筛选失效。',
			'searchDatePreview.adjustFilters' => '调整筛选',
			'searchDatePreview.clearDateFilter' => '清除投稿时间',
			'searchDatePreview.emptyTitle' => '没有找到符合条件的作品',
			'searchDatePreview.emptySubtitle' => '试试调整关键词、切换搜索模式或放宽筛选条件',
			'searchDatePreview.emptyWithDateRange' => ({required Object range}) => '当前限定投稿时间「${range}」下暂无匹配结果；可清除投稿时间或放宽筛选后重试',
			'searchDatePreview.backToBoard' => '返回小组件看板',
			_ => null,
		};
	}
}
