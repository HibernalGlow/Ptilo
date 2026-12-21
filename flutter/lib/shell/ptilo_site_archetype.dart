import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';

/// 站点信息架构原型（站点即空间 + 分型导航 + 全局资产脊柱）：
/// - [messaging]：独立会话首页与消息搜索，不绑定图库来源。
/// - [pixiv]：社交算法流（推荐 / 发现 / 动态 / 榜单 / 搜索），100% 保持原版 Ptilo CMP 体验；
/// - [creatorArchive]：创作者归档流（Pawchive / Kemono / Coomer：关注创作者 / 投稿与搜索）；
/// - [booru]：标签帖子流（Danbooru / Yande.re / Gelbooru / Konachan / e621 / Wallhaven：帖子与搜索）。
enum PtiloSiteArchetype {
  pixiv(
    id: 'pixiv',
    categoryId: 'pixiv',
    label: 'Pixiv 原型',
    shortBadge: 'Pixiv',
    subtitle: '社交算法流',
    defaultHomeTabName: 'RECOMMEND',
  ),
  creatorArchive(
    id: 'creator_archive',
    categoryId: 'creator_archive',
    label: '创作者归档',
    shortBadge: '归档',
    subtitle: '创作者目录 · 关注 · 投稿',
    defaultHomeTabName: 'SEARCH',
  ),
  booru(
    id: 'booru',
    categoryId: 'booru',
    label: 'Booru 原型',
    shortBadge: 'Booru',
    subtitle: '标签帖子流',
    defaultHomeTabName: 'SEARCH',
  ),
  comic(
    id: 'comic',
    categoryId: 'comic',
    label: '漫画插件',
    shortBadge: 'Breeze',
    subtitle: 'Rossi · Breeze 漫画插件',
    defaultHomeTabName: 'RECOMMEND',
  ),
  messaging(
    id: 'messaging',
    categoryId: 'social',
    label: 'Telegram',
    shortBadge: '社交',
    subtitle: '',
    defaultHomeTabName: 'CHATS',
  ),
  social(
    id: 'social',
    categoryId: 'social',
    label: 'X',
    shortBadge: '社交',
    subtitle: '',
    defaultHomeTabName: 'FEED',
  );

  bool get isStandaloneSite => this == messaging || this == social;

  const PtiloSiteArchetype({
    required this.id,
    required this.categoryId,
    required this.label,
    required this.shortBadge,
    required this.subtitle,
    required this.defaultHomeTabName,
  });

  final String id;
  final String categoryId;
  final String label;
  final String shortBadge;
  final String subtitle;
  final String defaultHomeTabName;

  /// 全局资产与工具脊柱 Tab（跨站统一，不随当前站点变化）。
  static const Set<String> globalSpineTabNames = {
    'LIBRARY',
    'QUICKREVIEW',
    'STATS',
    'ME',
    'DOWNLOADS',
    'SETTINGS',
    'BROWSER',
  };

  static bool isGlobalSpineTab(PtiloTab tab) =>
      globalSpineTabNames.contains(tab.name.toUpperCase());

  static bool isGlobalSpineTabName(String tabName) =>
      globalSpineTabNames.contains(tabName.trim().toUpperCase());

  /// 当前原型在「站点浏览区」允许展示的 Tab。
  /// 全局资产脊柱 Tab 永远放行；站点浏览 Tab 按原型声明式门控，消灭硬编码站名特判。
  bool allowsTabName(String tabName, {bool allowDiscoverForLegacy = false}) {
    final upper = tabName.trim().toUpperCase();
    if (!isStandaloneSite && globalSpineTabNames.contains(upper)) {
      return true;
    }
    return switch (this) {
      PtiloSiteArchetype.messaging => upper == defaultHomeTabName,
      PtiloSiteArchetype.social => upper == defaultHomeTabName,
      PtiloSiteArchetype.pixiv => true,
      PtiloSiteArchetype.creatorArchive =>
        upper == 'FOLLOWING' ||
            upper == 'SEARCH' ||
            (allowDiscoverForLegacy && upper == 'DISCOVER'),
      PtiloSiteArchetype.booru =>
        upper == 'SEARCH' || (allowDiscoverForLegacy && upper == 'DISCOVER'),
      PtiloSiteArchetype.comic =>
        upper == 'RECOMMEND' ||
            upper == 'SEARCH' ||
            (allowDiscoverForLegacy && upper == 'DISCOVER'),
    };
  }

  /// 当前原型下导航 Tab 的上下文语义标签（Pixiv 保持 100% 原版文案）。
  String tabLabel(PtiloTab tab) {
    return switch ((this, tab)) {
      (PtiloSiteArchetype.creatorArchive, PtiloTab.following) => '关注创作者',
      (PtiloSiteArchetype.creatorArchive, PtiloTab.search) => '搜索',
      (PtiloSiteArchetype.booru, PtiloTab.search) => '搜索',
      (PtiloSiteArchetype.comic, PtiloTab.search) => '搜索',
      _ => tab.labelT,
    };
  }

  /// 判断某 Tab 在当前原型下是否归属侧栏上半区「站点浏览」。
  bool isSiteBrowseTab(PtiloTab tab) => switch (this) {
    PtiloSiteArchetype.messaging => false,
    PtiloSiteArchetype.social => false,
    PtiloSiteArchetype.pixiv => tab.isBrowseGroup,
    PtiloSiteArchetype.creatorArchive =>
      tab == PtiloTab.following || tab == PtiloTab.search,
    PtiloSiteArchetype.booru =>
      tab == PtiloTab.search || tab == PtiloTab.discover,
    PtiloSiteArchetype.comic =>
      tab == PtiloTab.recommend || tab == PtiloTab.search,
  };
}

/// 根据图源实例 ID 推断其所属的 [PtiloSiteArchetype]。
PtiloSiteArchetype resolvePtiloSiteArchetypeForInstance(String instanceId) {
  final normalized = instanceId.trim().toLowerCase();
  if (normalized == 'telegram') return PtiloSiteArchetype.messaging;
  if (normalized == 'x') return PtiloSiteArchetype.social;
  if (normalized.startsWith('breeze.')) return PtiloSiteArchetype.comic;
  if (normalized.isEmpty || normalized == 'pixiv') {
    return PtiloSiteArchetype.pixiv;
  }
  if (normalized == 'pawchive' ||
      normalized == 'pawarchive' ||
      normalized == 'prisma.pawchive' ||
      normalized == 'kemono' ||
      normalized == 'prisma.kemono' ||
      normalized == 'coomer' ||
      normalized == 'prisma.coomer' ||
      normalized == 'fapello' ||
      normalized == 'booru.fapello' ||
      normalized == 'prisma.fapello' ||
      normalized == 'creator_archive') {
    return PtiloSiteArchetype.creatorArchive;
  }
  return PtiloSiteArchetype.booru;
}

/// 根据工作空间启用的图源实例列表解析其主导原型：
/// - 含 Pixiv 时归属 [PtiloSiteArchetype.pixiv]；
/// - 否则按首个启用实例归属 [PtiloSiteArchetype.creatorArchive] 或 [PtiloSiteArchetype.booru]。
PtiloSiteArchetype resolvePtiloSiteArchetypeFromInstances(
  Iterable<String> enabledInstanceIds,
) {
  final list = [
    for (final id in enabledInstanceIds)
      if (id.trim().isNotEmpty) id.trim(),
  ];
  if (list.isEmpty) return PtiloSiteArchetype.pixiv;
  if (list.any((id) => id.toLowerCase() == 'pixiv')) {
    return PtiloSiteArchetype.pixiv;
  }
  return resolvePtiloSiteArchetypeForInstance(list.first);
}

/// 主站点分类模块的默认展示顺序（用户可在管理弹窗中调整）。
const List<String> kPtiloSiteCategoryOrder = [
  'pixiv',
  'creator_archive',
  'booru',
  'comic',
  'social',
  'custom_multi',
];

String ptiloSiteCategoryLabel(String categoryId) => switch (categoryId) {
  'pixiv' => 'Pixiv',
  'creator_archive' => '创作者归档',
  'booru' => 'Booru',
  'comic' => '漫画 / Breeze',
  'social' => '社交',
  'custom_multi' => '多源聚合',
  _ => categoryId,
};

/// 单站快速模板：供「站点即空间」一键添加站点使用（零配置）。
final class PtiloSitePresetTemplate {
  const PtiloSitePresetTemplate({
    required this.id,
    required this.name,
    required this.icon,
    required this.subtitle,
    required this.providerId,
    required this.instanceId,
    required this.accentColorArgb,
    required this.archetype,
  });

  final String id;
  final String name;
  final String icon;
  final String subtitle;
  final String providerId;
  final String instanceId;
  final int accentColorArgb;
  final PtiloSiteArchetype archetype;
}

const List<PtiloSitePresetTemplate> kPtiloQuickSiteTemplates = [
  PtiloSitePresetTemplate(
    id: 'ptilo',
    name: 'Pixiv',
    icon: 'PX',
    subtitle: '插画 · 漫画 · 轻小说 · 榜单',
    providerId: 'pixiv',
    instanceId: 'pixiv',
    accentColorArgb: 0xFF3E6B48,
    archetype: PtiloSiteArchetype.pixiv,
  ),
  PtiloSitePresetTemplate(
    id: 'pawchive',
    name: 'Pawchive',
    icon: 'PW',
    subtitle: '创作者归档 · Fanbox / Patreon',
    providerId: 'pawchive',
    instanceId: 'pawchive',
    accentColorArgb: 0xFFC05621,
    archetype: PtiloSiteArchetype.creatorArchive,
  ),
  PtiloSitePresetTemplate(
    id: 'danbooru',
    name: 'Danbooru',
    icon: 'DB',
    subtitle: '高精度标签 · 图集池',
    providerId: 'danbooru_v2',
    instanceId: 'booru.danbooru',
    accentColorArgb: 0xFF2B6CB0,
    archetype: PtiloSiteArchetype.booru,
  ),
  PtiloSitePresetTemplate(
    id: 'yandere',
    name: 'Yande.re',
    icon: 'YD',
    subtitle: '高清原图 · 扫图归档',
    providerId: 'moebooru',
    instanceId: 'booru.yandere',
    accentColorArgb: 0xFFB83254,
    archetype: PtiloSiteArchetype.booru,
  ),
  PtiloSitePresetTemplate(
    id: 'telegram',
    name: 'Telegram',
    icon: 'TG',
    subtitle: '',
    providerId: 'telegram',
    instanceId: 'telegram',
    accentColorArgb: 0,
    archetype: PtiloSiteArchetype.messaging,
  ),
  PtiloSitePresetTemplate(
    id: 'x',
    name: 'X',
    icon: 'X',
    subtitle: '',
    providerId: 'x',
    instanceId: 'x',
    accentColorArgb: 0,
    archetype: PtiloSiteArchetype.social,
  ),
  PtiloSitePresetTemplate(
    id: 'gelbooru',
    name: 'Gelbooru',
    icon: 'GB',
    subtitle: '全量标签帖子流',
    providerId: 'gelbooru_dapi',
    instanceId: 'booru.gelbooru',
    accentColorArgb: 0xFF0E7490,
    archetype: PtiloSiteArchetype.booru,
  ),
  PtiloSitePresetTemplate(
    id: 'aibooru',
    name: 'AIBooru',
    icon: 'AI',
    subtitle: 'AI 绘画图站 · Danbooru2',
    providerId: 'danbooru_v2',
    instanceId: 'aibooru',
    accentColorArgb: 0xFF6D28D9,
    archetype: PtiloSiteArchetype.booru,
  ),
  PtiloSitePresetTemplate(
    id: 'konachan',
    name: 'Konachan',
    icon: 'KC',
    subtitle: '高清壁纸 · Moebooru',
    providerId: 'moebooru',
    instanceId: 'booru.konachan',
    accentColorArgb: 0xFF8B4F9E,
    archetype: PtiloSiteArchetype.booru,
  ),
  PtiloSitePresetTemplate(
    id: 'wallhaven',
    name: 'Wallhaven',
    icon: 'WH',
    subtitle: '高分辨率桌面壁纸',
    providerId: 'wallhaven',
    instanceId: 'booru.wallhaven',
    accentColorArgb: 0xFF2B6CB0,
    archetype: PtiloSiteArchetype.booru,
  ),
  PtiloSitePresetTemplate(
    id: 'kemono',
    name: 'Kemono',
    icon: 'KM',
    subtitle: '创作者归档 · Patreon / Pixiv Fanbox',
    providerId: 'kemono',
    instanceId: 'kemono',
    accentColorArgb: 0xFFC05621,
    archetype: PtiloSiteArchetype.creatorArchive,
  ),
];
