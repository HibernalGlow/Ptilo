import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

/// 标签分类（作品 / 角色 / 动作 / 服装 …）的展示元数据。
///
/// 数据真源在 Rust `ptilo-dictionary`：`ResolvedTagCard.categories` 输出规范化
/// 后的稳定 token（Pixiv 的 `Character,Manga,Anime` 与 Danbooru 的
/// `general|artist|copyright|character|meta` 都会收敛到同一词表）。
/// 这里只负责 token → 本地化文案 / 图标 / 色板角色，不再解析原始字符串。
@immutable
final class PtiloTagCategoryInfo {
  const PtiloTagCategoryInfo({
    required this.token,
    required this.label,
    required this.icon,
    required this.tone,
  });

  final String token;
  final String label;
  final IconData icon;
  final PtiloTagCategoryTone tone;
}

enum PtiloTagCategoryTone { character, work, medium, craft, meta, general }

/// 展示优先级：角色 > 真人 > 作品 > 载体（动画/漫画/小说/游戏…）> 画师 > 创作类 > 其他。
/// 只影响徽标排序，不改变词典里保存的原始多标签顺序。
const List<String> ptiloTagCategoryDisplayOrder = [
  'character',
  'person',
  'copyright',
  'anime',
  'manga',
  'novel',
  'game',
  'doujin',
  'figure',
  'original',
  'artist',
  'design',
  'art',
  'music',
  'event',
  'quote',
  'meta',
  'general',
];

int _priority(String token) {
  final idx = ptiloTagCategoryDisplayOrder.indexOf(token);
  return idx < 0 ? ptiloTagCategoryDisplayOrder.length : idx;
}

/// 按展示优先级排序并去重；未知 token 保留在末尾。
List<String> ptiloSortTagCategories(List<String> tokens) {
  final seen = <String>{};
  final out = <String>[];
  for (final raw in tokens) {
    final token = raw.trim().toLowerCase();
    if (token.isEmpty || !seen.add(token)) continue;
    out.add(token);
  }
  final indexed = [for (var i = 0; i < out.length; i++) (i, out[i])];
  indexed.sort((a, b) {
    final byPriority = _priority(a.$2) - _priority(b.$2);
    return byPriority != 0 ? byPriority : a.$1 - b.$1;
  });
  return [for (final e in indexed) e.$2];
}

/// token → 文案 / 图标。未知 token 回退为原始文本 + 中性图标（不丢数据）。
PtiloTagCategoryInfo ptiloTagCategoryInfo(BuildContext context, String token) {
  final l10n = context.t.ptilo;
  return switch (token) {
    'character' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_character,
      icon: Icons.theater_comedy_rounded,
      tone: PtiloTagCategoryTone.character,
    ),
    'person' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_person,
      icon: Icons.badge_rounded,
      tone: PtiloTagCategoryTone.character,
    ),
    'copyright' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_copyright,
      icon: Icons.copyright_rounded,
      tone: PtiloTagCategoryTone.work,
    ),
    'anime' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_anime,
      icon: Icons.live_tv_rounded,
      tone: PtiloTagCategoryTone.medium,
    ),
    'manga' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_manga,
      icon: Icons.menu_book_rounded,
      tone: PtiloTagCategoryTone.medium,
    ),
    'novel' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_novel,
      icon: Icons.auto_stories_rounded,
      tone: PtiloTagCategoryTone.medium,
    ),
    'game' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_game,
      icon: Icons.sports_esports_rounded,
      tone: PtiloTagCategoryTone.medium,
    ),
    'doujin' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_doujin,
      icon: Icons.local_library_rounded,
      tone: PtiloTagCategoryTone.medium,
    ),
    'figure' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_figure,
      icon: Icons.threed_rotation_rounded,
      tone: PtiloTagCategoryTone.medium,
    ),
    'original' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_original,
      icon: Icons.lightbulb_rounded,
      tone: PtiloTagCategoryTone.work,
    ),
    'artist' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_artist,
      icon: Icons.brush_rounded,
      tone: PtiloTagCategoryTone.craft,
    ),
    'design' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_design,
      icon: Icons.design_services_rounded,
      tone: PtiloTagCategoryTone.craft,
    ),
    'art' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_art,
      icon: Icons.palette_rounded,
      tone: PtiloTagCategoryTone.craft,
    ),
    'music' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_music,
      icon: Icons.music_note_rounded,
      tone: PtiloTagCategoryTone.craft,
    ),
    'event' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_event,
      icon: Icons.event_rounded,
      tone: PtiloTagCategoryTone.craft,
    ),
    'quote' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_quote,
      icon: Icons.format_quote_rounded,
      tone: PtiloTagCategoryTone.craft,
    ),
    'meta' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_meta,
      icon: Icons.info_outline_rounded,
      tone: PtiloTagCategoryTone.meta,
    ),
    'general' => PtiloTagCategoryInfo(
      token: token,
      label: l10n.tag_dict_category_general,
      icon: Icons.tag_rounded,
      tone: PtiloTagCategoryTone.general,
    ),
    _ => PtiloTagCategoryInfo(
      token: token,
      label: token,
      icon: Icons.sell_outlined,
      tone: PtiloTagCategoryTone.meta,
    ),
  };
}

Color ptiloTagCategoryColor(ColorScheme scheme, PtiloTagCategoryTone tone) =>
    switch (tone) {
      PtiloTagCategoryTone.character => scheme.tertiary,
      PtiloTagCategoryTone.work => scheme.primary,
      PtiloTagCategoryTone.medium => scheme.secondary,
      PtiloTagCategoryTone.craft => scheme.tertiary,
      PtiloTagCategoryTone.meta => scheme.onSurfaceVariant,
      PtiloTagCategoryTone.general => scheme.onSurfaceVariant,
    };

/// 标签 chip 右侧的极小分类徽标：只显示最高优先级的那一类，悬停/长按给出完整文案。
class PtiloTagCategoryMark extends StatelessWidget {
  const PtiloTagCategoryMark({
    super.key,
    required this.tokens,
    required this.color,
    this.size = 12,
    this.debugKeySuffix,
  });

  final List<String> tokens;
  final Color color;
  final double size;
  final String? debugKeySuffix;

  @override
  Widget build(BuildContext context) {
    if (tokens.isEmpty) return const SizedBox.shrink();
    final sorted = ptiloSortTagCategories(tokens);
    if (sorted.isEmpty) return const SizedBox.shrink();
    final info = ptiloTagCategoryInfo(context, sorted.first);
    final mark = Icon(
      info.icon,
      size: size,
      color: color.withValues(alpha: 0.72),
    );
    return Tooltip(
      message: sorted
          .map((t) => ptiloTagCategoryInfo(context, t).label)
          .join(' · '),
      child: Semantics(
        label: info.label,
        child: debugKeySuffix == null
            ? mark
            : KeyedSubtree(
                key: ValueKey('ptilo_tag_category_mark_$debugKeySuffix'),
                child: mark,
              ),
      ),
    );
  }
}

/// 百科卡里的完整分类列表（多标签全部展示，不做截断）。
class PtiloTagCategoryChips extends StatelessWidget {
  const PtiloTagCategoryChips({
    super.key,
    required this.tokens,
    this.postCount,
    this.alignment = WrapAlignment.start,
    this.keyPrefix = '',
  });

  final List<String> tokens;
  final int? postCount;
  final WrapAlignment alignment;

  /// Prefixes widget keys so several cards can render the same tokens in one
  /// dialog (e.g. source card vs. cross-site card) without key collisions.
  final String keyPrefix;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final sorted = ptiloSortTagCategories(tokens);
    final count = postCount;
    return Wrap(
      alignment: alignment,
      spacing: 6,
      runSpacing: 6,
      children: [
        for (final token in sorted)
          Builder(
            builder: (context) {
              final info = ptiloTagCategoryInfo(context, token);
              final color = ptiloTagCategoryColor(scheme, info.tone);
              return Chip(
                key: ValueKey('${keyPrefix}ptilo_tag_category_chip_$token'),
                visualDensity: VisualDensity.compact,
                avatar: Icon(info.icon, size: 14, color: color),
                label: Text(
                  info.label,
                  style: tt.labelSmall?.copyWith(color: scheme.onSurface),
                ),
              );
            },
          ),
        if (count != null)
          Chip(
            key: ValueKey('${keyPrefix}ptilo_tag_category_posts_chip'),
            visualDensity: VisualDensity.compact,
            avatar: Icon(
              Icons.collections_bookmark_outlined,
              size: 14,
              color: scheme.onSurfaceVariant,
            ),
            label: Text(
              context.t.ptilo.tag_dict_category_posts(count: count),
              style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
          ),
      ],
    );
  }
}
