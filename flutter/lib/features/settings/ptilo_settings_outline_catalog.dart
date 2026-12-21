import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_schema_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

export 'package:ptilo_flutter/features/settings/ptilo_settings_detail_scaffold.dart';

/// 全局字段定位信箱：搜索命中具体 Schema 设置字段时通知对应分区展开并高亮该字段。
final ValueNotifier<String?> ptiloSchemaFieldFocusRequest =
    ValueNotifier<String?>(null);

enum PtiloNavigationEntry {
  workspaces,
  venire;

  String get id => 'navigation.$name';
}

/// 返回指定设置分区的页内二级分组元数据，统一供：
/// - 顶部吸顶目录胶囊（[VenireSettingStickyOutlineSliver] + Scroll Spy）
/// - 全局设置搜索引擎（[VenireSettingSearchEngine]）
/// 共享同一份分组 ID 与关键词表，避免两处漂移。
List<VenireSettingSectionSpec> ptiloSettingSubsectionsFor(
  BuildContext context,
  PtiloSettingSection section,
) {
  return switch (section) {
    PtiloSettingSection.navigation => [
      if (PtiloWorkspaceSwitcherScope.maybeOf(context) != null)
        VenireSettingSectionSpec(
          id: PtiloNavigationEntry.workspaces.id,
          title: t.ptilo.ws_switch_title,
          icon: Icons.workspaces_outline,
          keywords: const [
            'workspace',
            'switch',
            'reset',
            'restore',
            '工作空间',
            '预设',
            '恢复默认',
            '管理',
            'booruflow',
          ],
        ),
      if ((VenireShellScope.maybeOf(context)?.modules.length ?? 0) > 1 ||
          VenireHostSettings.maybeBuild(context) != null)
        VenireSettingSectionSpec(
          id: PtiloNavigationEntry.venire.id,
          title: t.ptilo.venire_workspace_switch,
          icon: Icons.apps_rounded,
          keywords: const [
            'venire',
            'rossi',
            'ptilo',
            'startup',
            'entry',
            '工作区',
            '默认入口',
            '启动入口',
            '启动',
            '切换',
          ],
        ),
    ],
    PtiloSettingSection.cards => [
      VenireSettingSectionSpec(
        id: 'cards.aspect',
        title: ptiloL10n(context, '裁剪比例与密度', 'Aspect & Density'),
        subtitle: ptiloL10n(
          context,
          '图片裁剪比例、列宽密度与信息样式',
          'Aspect ratio, column density & info style',
        ),
        icon: Icons.grid_view_rounded,
        keywords: const [
          '瀑布流',
          '方形',
          '竖图',
          '横图',
          '密度',
          '列宽',
          'masonry',
          'aspect',
          'density',
          'card',
          'layout',
        ],
      ),
      VenireSettingSectionSpec(
        id: 'cards.overlay',
        title: ptiloL10n(context, '信息叠层与轮播', 'Overlay & Carousel'),
        subtitle: ptiloL10n(
          context,
          '多图轮播、拖动跟随、标题画师与角标',
          'Multi-image carousel, drag motion, title & badges',
        ),
        icon: Icons.layers_rounded,
        keywords: const [
          '叠层',
          '轮播',
          '角标',
          'R18',
          'AI',
          '标签',
          '边框',
          '阴影',
          'overlay',
          'carousel',
          'badge',
          'title',
          'artist',
        ],
      ),
      VenireSettingSectionSpec(
        id: 'cards.artists',
        title: ptiloL10n(context, '推荐画师展示', 'Recommended Artists'),
        subtitle: ptiloL10n(
          context,
          '推荐画师预览作品数与画框圆角',
          'Artist preview count & corner radius',
        ),
        icon: Icons.people_rounded,
        keywords: const [
          '画师',
          '圆角',
          '预览',
          'artist',
          'radius',
          'corner',
          'recommended',
        ],
      ),
      VenireSettingSectionSpec(
        id: 'cards.reactions',
        title: t.ptilo.reaction_settings_title,
        subtitle: t.ptilo.reaction_settings_subtitle,
        icon: Icons.add_reaction_rounded,
        keywords: const [
          'emoji',
          'reaction',
          'wheel',
          '轮盘',
          '第二环',
          '自动收藏',
          '留存',
          '评价',
        ],
      ),
    ],
    PtiloSettingSection.theme => [
      VenireSettingSectionSpec(
        id: 'theme.preview',
        title: ptiloL10n(context, '实时主题预览', 'Live Theme Preview'),
        icon: Icons.palette_rounded,
        keywords: const ['主题', '预览', '色板', 'theme', 'preview', 'palette'],
      ),
      VenireSettingSectionSpec(
        id: 'theme.presets',
        title: ptiloL10n(context, '主题预设管理', 'Theme Presets'),
        icon: Icons.auto_awesome_rounded,
        keywords: const [
          '预设',
          '抚云间',
          '樱花',
          '抹茶',
          '薰衣草',
          'EnergyUI',
          'preset',
          'energy',
        ],
      ),
      VenireSettingSectionSpec(
        id: 'theme.contrast',
        title: ptiloL10n(context, '明暗与基础色彩', 'Light/Dark & Contrast'),
        icon: Icons.contrast_rounded,
        keywords: const [
          'AMOLED',
          '纯黑',
          '深色',
          '浅色',
          '对比度',
          'oled',
          'dark',
          'light',
          'contrast',
        ],
      ),
      VenireSettingSectionSpec(
        id: 'theme.palette',
        title: ptiloL10n(context, '动态配色引擎', 'Palette Engine'),
        icon: Icons.tune_rounded,
        keywords: const [
          '动态取色',
          '种子色',
          'HEX',
          'dynamic',
          'seed',
          'color',
          'motion',
        ],
      ),
    ],
    PtiloSettingSection.appearance => [
      VenireSettingSectionSpec(
        id: 'appearance.language',
        title: ptiloL10n(context, '界面语言', 'Language'),
        icon: Icons.language_rounded,
        keywords: const ['语言', '中文', '英文', 'language', 'locale', 'i18n'],
      ),
      VenireSettingSectionSpec(
        id: 'appearance.detail',
        title: ptiloL10n(context, '作品详情展开方式', 'Detail Presentation'),
        icon: Icons.view_sidebar_rounded,
        keywords: const ['详情', '停靠', '悬浮', 'detail', 'inspector', 'sheet'],
      ),
      VenireSettingSectionSpec(
        id: 'appearance.thumbnail',
        title: ptiloL10n(context, '缩略图底栏外观', 'Thumbnail Bar'),
        icon: Icons.view_carousel_rounded,
        keywords: const ['缩略图', '底栏', 'thumbnail', 'strip'],
      ),
      VenireSettingSectionSpec(
        id: 'appearance.danmaku',
        title: ptiloL10n(context, '弹幕数据源', 'Danmaku Sources'),
        icon: Icons.subtitles_rounded,
        keywords: const ['弹幕', '评论', '垃圾过滤', 'danmaku', 'comment', 'spam'],
      ),
      VenireSettingSectionSpec(
        id: 'appearance.shapes',
        title: ptiloL10n(context, 'Expressive 形状', 'Expressive Shapes'),
        icon: Icons.interests_rounded,
        keywords: const ['形状', '动效', '性能', 'shape', 'expressive', 'motion'],
      ),
    ],
    PtiloSettingSection.pulseHub => [
      VenireSettingSectionSpec(
        id: 'pulseHub.notifications',
        title: ptiloL10n(context, '应用内通知', 'In-App Notifications'),
        icon: Icons.notifications_active_rounded,
        keywords: const ['通知', '侧栏', '顶栏', 'notification', 'capsule'],
      ),
      VenireSettingSectionSpec(
        id: 'pulseHub.hub',
        title: ptiloL10n(context, '脉搏信息中枢', 'Pulse Hub'),
        icon: Icons.monitor_heart_rounded,
        keywords: const ['脉搏', '轮播', '间隔', 'pulse', 'hub', 'carousel'],
      ),
    ],
    PtiloSettingSection.reader => [
      VenireSettingSectionSpec(
        id: 'reader.image',
        title: ptiloL10n(context, '多图阅读与翻页', 'Image & Comic Reader'),
        icon: Icons.menu_book_rounded,
        keywords: const ['阅读器', '漫画', '翻页', '方向', 'reader', 'manga', 'comic'],
      ),
      VenireSettingSectionSpec(
        id: 'reader.novel',
        title: ptiloL10n(context, '小说阅读器', 'Novel Reader'),
        icon: Icons.article_rounded,
        keywords: const ['小说', '字号', '行距', 'EPUB', 'novel', 'font', 'spacing'],
      ),
    ],
    PtiloSettingSection.browse => [
      VenireSettingSectionSpec(
        id: 'browse.history',
        title: ptiloL10n(context, '足迹、收藏与关注', 'History & Bookmarks'),
        icon: Icons.favorite_rounded,
        keywords: const ['足迹', '历史', '私密收藏', 'history', 'bookmark', 'private'],
      ),
      VenireSettingSectionSpec(
        id: 'browse.filter',
        title: ptiloL10n(context, '已收藏作品过滤', 'Bookmarked Filter'),
        icon: Icons.filter_alt_rounded,
        keywords: const ['过滤', '已收藏', 'filter', 'bookmarked'],
      ),
      VenireSettingSectionSpec(
        id: 'browse.checkpoint',
        title: ptiloL10n(context, '瀑布流断点记忆', 'Feed Checkpoint'),
        icon: Icons.bookmark_added_rounded,
        keywords: const ['断点', '记忆', 'checkpoint', 'resume'],
      ),
      VenireSettingSectionSpec(
        id: 'browse.novel',
        title: ptiloL10n(context, '小说与评论过滤', 'Novel & Comments'),
        icon: Icons.forum_rounded,
        keywords: const ['小说', '评论', '过滤', 'novel', 'comment'],
      ),
    ],
    PtiloSettingSection.quickReview => [
      VenireSettingSectionSpec(
        id: 'quickReview.layout',
        title: ptiloL10n(context, '浏览与交互', 'Layout & Interaction'),
        icon: Icons.grid_view_rounded,
        keywords: const ['快速回顾', '布局', 'quick review', 'layout'],
      ),
      VenireSettingSectionSpec(
        id: 'quickReview.source',
        title: ptiloL10n(context, '作品来源与已读过滤', 'Source & Read Filter'),
        icon: Icons.bolt_rounded,
        keywords: const ['来源', '未读', 'source', 'unread'],
      ),
      VenireSettingSectionSpec(
        id: 'quickReview.batch',
        title: ptiloL10n(context, '批次数量', 'Batch Size'),
        icon: Icons.refresh_rounded,
        keywords: const ['批次', '数量', 'batch', 'size'],
      ),
      VenireSettingSectionSpec(
        id: 'quickReview.reset',
        title: ptiloL10n(context, '修复已读记录', 'Reset Read Records'),
        icon: Icons.restore_rounded,
        keywords: const ['重置', '已读', 'reset', 'read'],
      ),
    ],
    PtiloSettingSection.aiTranslate => [
      VenireSettingSectionSpec(
        id: 'aiTranslate.cloud',
        title: ptiloL10n(context, '云端翻译引擎', 'Cloud Translation'),
        icon: Icons.translate_rounded,
        keywords: const [
          '云端翻译',
          'Google',
          'OpenAI',
          'translate',
          'cloud',
          'openai',
        ],
      ),
      VenireSettingSectionSpec(
        id: 'aiTranslate.models',
        title: ptiloL10n(context, '端侧离线模型', 'On-Device Models'),
        icon: Icons.memory_rounded,
        keywords: const [
          '端侧',
          '离线模型',
          'Real-ESRGAN',
          'Real-CUGAN',
          'U2Net',
          'ISNet',
          'MediaAI',
          'model',
          'offline',
        ],
      ),
      VenireSettingSectionSpec(
        id: 'aiTranslate.bilingual',
        title: ptiloL10n(context, '双语对照与 AI 过滤', 'Bilingual & AI Filter'),
        icon: Icons.auto_awesome_rounded,
        keywords: const ['双语', '对照', 'AI 过滤', 'bilingual', 'ai', 'filter'],
      ),
      VenireSettingSectionSpec(
        id: 'aiTranslate.compare',
        title: ptiloL10n(context, '分屏对比预览', 'Compare Preview'),
        icon: Icons.compare_rounded,
        keywords: const ['分屏', '对比', 'compare', 'preview'],
      ),
      VenireSettingSectionSpec(
        id: 'aiTranslate.dictionary',
        title: context.t.ptilo.tag_dict_section_title,
        icon: Icons.translate_rounded,
        keywords: const [
          'tag',
          'dictionary',
          'override',
          'alias',
          'pawchive',
        ],
      ),
    ],
    PtiloSettingSection.download => [
      VenireSettingSectionSpec(
        id: 'download.basics',
        title: ptiloL10n(context, '基础与命名模板', 'Basics & Naming'),
        icon: Icons.download_rounded,
        keywords: const ['下载目录', '命名模板', '并发', 'download', 'template', 'path'],
      ),
      VenireSettingSectionSpec(
        id: 'download.storage_roots',
        title: ptiloL10n(context, '可见目录、迁移与相册', 'Storage, Migration & Gallery'),
        icon: Icons.folder_special_rounded,
        keywords: const [
          '可见下载',
          '目录切换',
          '交付模式',
          '一键迁移',
          '相册可见性',
          'nomedia',
          'SAF',
          'MediaStore',
          'migration',
          'gallery',
        ],
      ),
      VenireSettingSectionSpec(
        id: 'download.conflict',
        title: ptiloL10n(context, '同名与页码', 'Conflict & Page Index'),
        icon: Icons.checklist_rounded,
        keywords: const ['同名', '页码', 'conflict', 'page'],
      ),
      VenireSettingSectionSpec(
        id: 'download.ugoira',
        title: ptiloL10n(context, '动图与分类分流', 'Ugoira & Routing'),
        icon: Icons.folder_rounded,
        keywords: const ['动图', 'GIF', 'MP4', '分流', 'ugoira', 'routing'],
      ),
      VenireSettingSectionSpec(
        id: 'download.rollback',
        title: ptiloL10n(context, '模板回滚', 'Template Rollback'),
        icon: Icons.restore_rounded,
        keywords: const ['回滚', '迁移', 'rollback', 'migration'],
      ),
    ],
    PtiloSettingSection.network => [
      VenireSettingSectionSpec(
        id: 'network.transports',
        title: t.ptilo.connection_direct,
        icon: Icons.bolt_rounded,
        keywords: const ['直连', 'rhttp', 'QUIC', 'ECH', 'transport', 'direct'],
      ),
      VenireSettingSectionSpec(
        id: 'network.doh',
        title: t.ptilo.direct_doh_timeout,
        icon: Icons.dns_outlined,
        keywords: const ['DoH', 'DNS', '超时', 'SNI', 'timeout', 'dns'],
      ),
      VenireSettingSectionSpec(
        id: 'network.imageHost',
        title: t.ptilo.image_host_mirror,
        icon: Icons.photo_library_rounded,
        keywords: const ['图床', '镜像', 'pximg', 'pixiv.cat', 'pixiv.re', 'host'],
      ),
      VenireSettingSectionSpec(
        id: 'network.proxy',
        title: t.ptilo.proxy_network_diagnostics,
        icon: Icons.query_stats_rounded,
        keywords: const [
          '代理',
          'SOCKS5',
          'HTTP',
          '诊断',
          'proxy',
          'diagnostics',
          'github',
        ],
      ),
    ],
    PtiloSettingSection.backup => [
      VenireSettingSectionSpec(
        id: 'backup.export',
        title: t.ptilo.s_export,
        icon: Icons.exit_to_app_rounded,
        keywords: const ['导出', 'ZIP', '小组件', 'export', 'zip', 'backup'],
      ),
      VenireSettingSectionSpec(
        id: 'backup.import',
        title: t.ptilo.s_import,
        icon: Icons.restore_rounded,
        keywords: const ['导入', '恢复', 'import', 'restore'],
      ),
      VenireSettingSectionSpec(
        id: 'backup.sync',
        title: t.ptilo.sync_config,
        icon: Icons.cloud_sync_rounded,
        keywords: const [
          'WebDAV',
          'GitHub',
          '坚果云',
          'Nextcloud',
          'Alist',
          '云同步',
          'sync',
          'webdav',
          'github',
        ],
      ),
      VenireSettingSectionSpec(
        id: 'backup.json',
        title: t.ptilo.json_interop,
        icon: Icons.data_object_rounded,
        keywords: const ['JSON', '互导', '剪贴板', 'json'],
      ),
    ],
    PtiloSettingSection.fushiMedia => [
      VenireSettingSectionSpec(
        id: 'fushiMedia.source',
        title: ptiloL10n(context, '播放源与测试台', 'Media Source & Presets'),
        icon: Icons.link_rounded,
        keywords: const [
          'fushi',
          '流媒体',
          '本地视频',
          'hls',
          'm3u8',
          'mp4',
          'rtsp',
          'stream',
          'local',
          'video',
        ],
      ),
      VenireSettingSectionSpec(
        id: 'fushiMedia.stage',
        title: ptiloL10n(context, '实时播放画布', 'Live Player Stage'),
        icon: Icons.smart_display_rounded,
        keywords: const ['播放', '画布', '全屏', 'player', 'stage', 'fullscreen'],
      ),
      VenireSettingSectionSpec(
        id: 'fushiMedia.diagnostics',
        title: ptiloL10n(context, '视频专项测试台', 'Video Diagnostic Bench'),
        icon: Icons.biotech_rounded,
        keywords: const [
          '专项测试',
          '遥测',
          '音画同步',
          '帧步进',
          '跳转历史',
          '字幕延迟',
          '硬解',
          '去隔行',
          'libmpv',
          'media_kit',
          'backend',
          'diagnostics',
          'telemetry',
          'hardware',
          'deinterlace',
        ],
      ),
    ],
    _ => const <VenireSettingSectionSpec>[],
  };
}

/// 使用公共 [VenireSettingSearchEngine] 对 Ptilo 全量设置（一级分类 + 精选词条 + 二级分组 + Schema 字段）执行统一检索。
List<VenireSettingSearchHit<PtiloSettingSection>> ptiloSearchSettings(
  BuildContext context,
  String query,
) {
  final sectionByName = PtiloSettingSection.values.asNameMap();

  final categories = [
    for (final section in PtiloSettingSection.values)
      VenireSettingSearchCategory<PtiloSettingSection>(
        id: section,
        title: section.titleT,
        subtitle: section.subtitleT,
        icon: section.icon,
        keywords: [section.title, section.subtitle, section.name],
        sections: ptiloSettingSubsectionsFor(context, section),
      ),
  ];

  final curatedEntries = [
    for (final entry in kPtiloSettingSearchIndex)
      VenireSettingSearchFieldItem<PtiloSettingSection>(
        categoryId: entry.section,
        entryId: '',
        title: entry.title,
        subtitle: entry.description,
        keywords: entry.keywords
            .split(RegExp(r'\s+'))
            .where((k) => k.isNotEmpty)
            .toList(growable: false),
      ),
  ];

  final fieldItems = <VenireSettingSearchFieldItem<PtiloSettingSection>>[];
  for (final spec in kAllPtiloSettingFieldSpecs) {
    final section = sectionByName[spec.sectionName];
    if (section == null) continue;
    fieldItems.add(
      VenireSettingSearchFieldItem<PtiloSettingSection>(
        categoryId: section,
        entryId: spec.key,
        title: spec.label,
        subtitle: '${spec.key} · ${spec.ktType}',
        keywords: [spec.key, spec.fieldName, spec.groupKey, spec.ktType],
        sectionId: '${section.name}.schema',
      ),
    );
  }

  return VenireSettingSearchEngine.search<PtiloSettingSection>(
    query: query,
    categories: categories,
    curatedEntries: curatedEntries,
    fieldItems: fieldItems,
  );
}
