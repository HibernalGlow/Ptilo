import 'package:flutter/material.dart';
import 'package:ptilo_flutter/shell/ptilo_page_badge.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/workspace/ptilo_site_protocol.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 单个外站首页在 [PtiloTopBarPageHost] 中的专属顶部 Tab 规格。
///
/// 所有外站（Danbooru / Gelbooru / Yande.re / Wallhaven / Pawchive / Kemono 等）
/// 均复用同一套声明式数据模型，由 [resolvePtiloSiteHomeTabs] 按站点协议自动生成，
/// 避免各站点页面重复手写 Tab 列表与图标逻辑。
@immutable
final class PtiloSiteHomeTabSpec {
  const PtiloSiteHomeTabSpec({
    required this.id,
    required this.icon,
    this.popularRange,
    this.sort = 'date_desc',
    this.usesRankingLayout = false,
  });

  /// 稳定 Tab ID（同时用于 `ValueKey('site_home_$id')` 与缓存键）。
  final String id;
  final IconData icon;

  /// 非空时调用插件 `popular` 接口（`day` / `week` / `month`），为空时调用 `search` 接口。
  final String? popularRange;

  /// 调用 `search` 接口时透传的排序参数（如 `date_desc`、`score_desc`、`score`、`fav_desc`、`random`）。
  final String sort;

  /// 是否使用榜单式排序卡片布局（否则使用常规瀑布流卡片布局）。
  final bool usesRankingLayout;

  bool get supportsDate => popularRange != null;

  ValueKey<String> get key => ValueKey<String>('site_home_$id');

  String labelOf(BuildContext context) {
    final s = siteStrings(context);
    return switch (id) {
      'latest' => s.latest,
      'day' => s.day,
      'week' => s.week,
      'month' => s.month,
      'score' => s.highest,
      'favorites' => s.favorites,
      'random' => s.random,
      _ => id,
    };
  }

  @override
  bool operator ==(Object other) =>
      other is PtiloSiteHomeTabSpec &&
      other.id == id &&
      other.popularRange == popularRange &&
      other.sort == sort &&
      other.usesRankingLayout == usesRankingLayout;

  @override
  int get hashCode => Object.hash(id, popularRange, sort, usesRankingLayout);
}

/// 根据站点协议（[PtiloSiteProtocol.home] 与 [PtiloSiteProtocol.sorts]）声明式解析
/// 该站点首页在 [PtiloTopBarPageHost] 中应展示的专属顶部 Tab（上限 5 个）：
/// - 完整热门榜 + 随机（Danbooru / AIBooru / e621 / Yande.re / Konachan / Wallhaven）：
///   `[最新, 日榜, 周榜, 月榜, 随机]`
/// - 完整热门榜 + 评分（Sankaku）：`[最新, 日榜, 周榜, 月榜, 最高分]`
/// - 创作者归档热门榜（Pawchive / Kemono / Coomer）：`[最新, 日榜, 周榜, 月榜]`
/// - 双榜 + 排序（Zerochan / Philomena / Rule34.us）：按协议追加 `最高分` / `最多收藏` / `随机`
/// - 无热门榜但支持排序（Gelbooru / Safebooru / Rule34 / Anime-Pictures / Fapello 等）：
///   自动从 `sorts` 生成 `[最新, 最高分(, 随机)]`，告别无顶栏 Tab 的空白页头
List<PtiloSiteHomeTabSpec> resolvePtiloSiteHomeTabs({
  required String sourceId,
  List<PtiloHomeFeed>? feedsOverride,
  int maxTabs = 5,
}) {
  final protocol = PtiloSiteProtocol.forSource(sourceId);
  final feeds = (feedsOverride != null && feedsOverride.isNotEmpty)
      ? feedsOverride
      : (protocol.home.isNotEmpty
            ? protocol.home
            : const [PtiloHomeFeed.latest]);
  final sorts = protocol.sorts;
  final specs = <PtiloSiteHomeTabSpec>[];
  final seen = <String>{};

  void addSpec(PtiloSiteHomeTabSpec spec) {
    if (specs.length >= maxTabs) return;
    if (seen.add(spec.id)) specs.add(spec);
  }

  for (final feed in feeds) {
    addSpec(switch (feed) {
      PtiloHomeFeed.latest => const PtiloSiteHomeTabSpec(
        id: 'latest',
        icon: Icons.schedule_rounded,
      ),
      PtiloHomeFeed.day => const PtiloSiteHomeTabSpec(
        id: 'day',
        icon: Icons.today_rounded,
        popularRange: 'day',
        usesRankingLayout: true,
      ),
      PtiloHomeFeed.week => const PtiloSiteHomeTabSpec(
        id: 'week',
        icon: Icons.date_range_rounded,
        popularRange: 'week',
        usesRankingLayout: true,
      ),
      PtiloHomeFeed.month => const PtiloSiteHomeTabSpec(
        id: 'month',
        icon: Icons.calendar_month_rounded,
        popularRange: 'month',
        usesRankingLayout: true,
      ),
    });
  }

  final hasPopular = feeds.any((f) => f != PtiloHomeFeed.latest);
  final scoreSort = sorts.contains('score_desc')
      ? 'score_desc'
      : (sorts.contains('score') ? 'score' : null);
  final favSort = sorts.contains('fav_desc')
      ? 'fav_desc'
      : (sorts.contains('favorites') ? 'favorites' : null);
  final hasRandom = sorts.contains('random');

  // 无完整多周期榜单的站点，优先把站点真实支持的「最高分 / 最多收藏」提升为顶部专属 Tab。
  if (scoreSort != null && (!hasPopular || feeds.length <= 2 || !hasRandom)) {
    addSpec(
      PtiloSiteHomeTabSpec(
        id: 'score',
        icon: Icons.star_rounded,
        sort: scoreSort,
        usesRankingLayout: true,
      ),
    );
  }
  if (favSort != null && (!hasPopular || feeds.length <= 2)) {
    addSpec(
      PtiloSiteHomeTabSpec(
        id: 'favorites',
        icon: Icons.favorite_rounded,
        sort: favSort,
        usesRankingLayout: true,
      ),
    );
  }
  if (hasRandom) {
    addSpec(
      const PtiloSiteHomeTabSpec(
        id: 'random',
        icon: Icons.shuffle_rounded,
        sort: 'random',
      ),
    );
  }

  return List<PtiloSiteHomeTabSpec>.unmodifiable(specs);
}

/// 将 [PtiloSiteHomeTabSpec] 列表转换为 [PtiloTopBarPageHost] 可直接消费的共享 Tab 选项。
List<PtiloHeaderTabOption<String>>? buildPtiloSiteHomeTabOptions(
  BuildContext context,
  List<PtiloSiteHomeTabSpec> specs,
) {
  if (specs.length <= 1) return null;
  return [
    for (final spec in specs)
      PtiloHeaderTabOption<String>(
        key: spec.key,
        value: spec.id,
        label: spec.labelOf(context),
        iconBuilder: (_) =>
            VenireAutoGlyphIcon.fromIconData(spec.icon, size: 17),
      ),
  ];
}

/// 创作者归档站关注页的来源平台顶部 Tab 解析（如 `all`, `fanbox`, `patreon`, `fantia`）。
/// 仅在存在 2 个及以上来源平台时返回顶部 Tab 选项，避免单平台冗余占位。
List<String> resolvePtiloCreatorServiceTabs(Iterable<String> rawServices) {
  final normalized = <String>[];
  final seen = <String>{};
  for (final raw in rawServices) {
    final s = raw.trim().toLowerCase();
    if (s.isNotEmpty && seen.add(s)) {
      normalized.add(s);
    }
  }
  if (normalized.length < 2) return const <String>[];
  normalized.sort();
  return List<String>.unmodifiable(['all', ...normalized.take(4)]);
}

String formatPtiloCreatorServiceLabel(
  BuildContext context,
  String serviceId,
) {
  if (serviceId == 'all') {
    return Localizations.localeOf(context).languageCode == 'zh' ? '全部' : 'All';
  }
  return switch (serviceId.toLowerCase()) {
    'fanbox' => 'Fanbox',
    'patreon' => 'Patreon',
    'fantia' => 'Fantia',
    'gumroad' => 'Gumroad',
    'subscribestar' => 'SubscribeStar',
    'boosty' => 'Boosty',
    'afdian' => '爱发电',
    'onlyfans' => 'OnlyFans',
    'fansly' => 'Fansly',
    'candfans' => 'CandFans',
    'dlsite' => 'DLsite',
    'discord' => 'Discord',
    _ =>
      serviceId.isEmpty
          ? serviceId
          : '${serviceId[0].toUpperCase()}${serviceId.substring(1)}',
  };
}

IconData _creatorServiceIcon(String serviceId) => switch (serviceId) {
  'all' => Icons.apps_rounded,
  'fanbox' => Icons.palette_outlined,
  'patreon' => Icons.workspace_premium_outlined,
  'fantia' => Icons.auto_awesome_outlined,
  'gumroad' => Icons.storefront_outlined,
  'discord' => Icons.forum_outlined,
  _ => Icons.public_rounded,
};

List<PtiloHeaderTabOption<String>>? buildPtiloCreatorServiceTabOptions(
  BuildContext context,
  List<String> services,
) {
  if (services.length <= 1) return null;
  return [
    for (final service in services)
      PtiloHeaderTabOption<String>(
        key: ValueKey<String>('ptilo_creators_service_$service'),
        value: service,
        label: formatPtiloCreatorServiceLabel(context, service),
        iconBuilder: (_) => VenireAutoGlyphIcon.fromIconData(
          _creatorServiceIcon(service),
          size: 17,
        ),
      ),
  ];
}

/// 跨外站页面共享的顶部工作区标题组件（图标徽标 + 站点/页面标题 + 可选计数胶囊）。
class PtiloSiteTopBarTitle extends StatelessWidget {
  const PtiloSiteTopBarTitle({
    super.key,
    required this.pageId,
    required this.title,
    this.badgeLabel,
    this.badgeTone = VenireTone.secondary,
  });

  final String pageId;
  final String title;
  final String? badgeLabel;
  final VenireTone badgeTone;

  @override
  Widget build(BuildContext context) {
    final text = Theme.of(context).textTheme;
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        PtiloPageBadge(pageId),
        const SizedBox(width: 8),
        Flexible(
          child: Text(
            title,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: text.titleLarge?.copyWith(fontWeight: FontWeight.w800),
          ),
        ),
        if (badgeLabel != null && badgeLabel!.isNotEmpty) ...[
          const SizedBox(width: 8),
          VenireBadge(label: badgeLabel!, tone: badgeTone, compact: true),
        ],
      ],
    );
  }
}
