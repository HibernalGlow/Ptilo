import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 单条站内搜索语法说明。
@immutable
final class PtiloSearchSyntaxRule {
  const PtiloSearchSyntaxRule(this.syntax, this.description);

  final String syntax;
  final String description;
}

/// 单条可一键填入执行的搜索示例。
@immutable
final class PtiloSearchSyntaxExample {
  const PtiloSearchSyntaxExample(this.label, this.query);

  final String label;
  final String query;
}

/// 单个外站的搜索语法方向说明与示例集合。
@immutable
final class PtiloSearchSyntaxSpec {
  const PtiloSearchSyntaxSpec({
    required this.siteKey,
    required this.title,
    required this.engineBadge,
    required this.hintText,
    required this.directionNote,
    required this.authNote,
    required this.rules,
    required this.examples,
  });

  final String siteKey;
  final String title;
  final String engineBadge;
  final String hintText;
  final String directionNote;
  final String authNote;
  final List<PtiloSearchSyntaxRule> rules;
  final List<PtiloSearchSyntaxExample> examples;
}

String _normalizeSyntaxSiteKey(String sourceId) {
  final raw = sourceId.trim().toLowerCase();
  if (raw == 'danbooru' || raw == 'booru.danbooru') return 'danbooru';
  if (raw == 'gelbooru' || raw == 'booru.gelbooru') return 'gelbooru';
  if (raw == 'aibooru' || raw == 'booru.aibooru') return 'aibooru';
  if (raw == 'pawchive' || raw == 'pawarchive' || raw == 'prisma.pawchive') {
    return 'pawchive';
  }
  if (raw == 'kemono' || raw == 'prisma.kemono') return 'kemono';
  return raw;
}

/// 返回五个重点外站的站内搜索语法规范；其它站点返回 `null`。
PtiloSearchSyntaxSpec? ptiloSearchSyntaxSpecFor(String sourceId) {
  return switch (_normalizeSyntaxSiteKey(sourceId)) {
    'danbooru' => const PtiloSearchSyntaxSpec(
      siteKey: 'danbooru',
      title: 'Danbooru 搜索语法',
      engineBadge: 'Danbooru2',
      hintText: 'Danbooru 标签，如 1girl rating:g order:score（空格分隔、-排除）',
      directionNote:
          '胶囊模式下直接打空格输入多词标签（blue eyes → blue_eyes），点「语法」可切回单行语法；未登录最多 2 个计费标签。',
      authNote: '在站点「My Account → API Key」获取用户名 + API Key 登录后可突破 2 标签限制。',
      rules: [
        PtiloSearchSyntaxRule('tag1 tag2', 'AND 组合；多词标签用下划线（如 blue_eyes）'),
        PtiloSearchSyntaxRule('-tag', '排除指定标签（如 -comic -sketch）'),
        PtiloSearchSyntaxRule('~a ~b / a or b', 'OR 组合，可配合 ( ... ) 分组与 * 通配符'),
        PtiloSearchSyntaxRule(
          'order:score / favcount / random',
          '排序元标签（注意：与 Gelbooru 的 sort: 不同，且占 1 个标签限额）',
        ),
        PtiloSearchSyntaxRule(
          'rating:g / s / q / e',
          '分级筛选，支持逗号多选 rating:g,s 或排除 -rating:e',
        ),
        PtiloSearchSyntaxRule(
          'score:>=100 / width:>=1920 / age:<7d',
          '免费数值与时间元标签（不计入 2 标签限额）',
        ),
      ],
      examples: [
        PtiloSearchSyntaxExample('高分全年龄', '1girl rating:g order:score'),
        PtiloSearchSyntaxExample('高清风景壁纸', 'scenery width:>=1920 ratio:16:9'),
        PtiloSearchSyntaxExample('近一周热门动图', 'is:animated age:<7d order:favcount'),
        PtiloSearchSyntaxExample('排除漫画草图', 'original -comic -sketch rating:g,s'),
      ],
    ),
    'gelbooru' => const PtiloSearchSyntaxSpec(
      siteKey: 'gelbooru',
      title: 'Gelbooru 搜索语法',
      engineBadge: 'Gelbooru',
      hintText: 'Gelbooru 标签，如 1girl sort:score:desc { red_hair ~ blue_hair }',
      directionNote:
          '胶囊模式可直接打空格输多词标签；语法与 Danbooru 不同：排序用 sort:score:desc，OR 用 { a ~ b }，分级用完整词。',
      authNote: '在站点「My Account → Options」底部查看 User ID 与 API Key，填完后走高速 JSON 接口。',
      rules: [
        PtiloSearchSyntaxRule('tag1 tag2', 'AND 组合；无 Danbooru 匿名 2 标签限制'),
        PtiloSearchSyntaxRule('-tag', '排除标签（如 -monochrome -comic）'),
        PtiloSearchSyntaxRule(
          '{ tag1 ~ tag2 }',
          'OR 分组（花括号与 ~ 两侧必须保留空格）',
        ),
        PtiloSearchSyntaxRule(
          'sort:score:desc / id:asc / random',
          '排序语法为 sort:<字段>:<方向> 或 sort:random',
        ),
        PtiloSearchSyntaxRule(
          'rating:general / sensitive / explicit',
          '使用完整英文词；排除分级写 -rating:explicit（不支持逗号多选）',
        ),
        PtiloSearchSyntaxRule(
          'score:>=50 / width:>=1920 / user:name',
          '按分数、尺寸或上传者过滤',
        ),
      ],
      examples: [
        PtiloSearchSyntaxExample('高分全年龄', '1girl rating:general sort:score:desc'),
        PtiloSearchSyntaxExample('随机风景', 'scenery -rating:explicit sort:random'),
        PtiloSearchSyntaxExample(
          'OR 发色组合',
          '{ blue_hair ~ silver_hair } highres sort:score:desc',
        ),
        PtiloSearchSyntaxExample('高清大图', 'landscape width:>=1920 score:>=20'),
      ],
    ),
    'aibooru' => const PtiloSearchSyntaxSpec(
      siteKey: 'aibooru',
      title: 'AIBooru 搜索语法',
      engineBadge: 'Danbooru2 · AI',
      hintText: 'AIBooru（Danbooru2 语法），如 novelai 1girl rating:g order:score',
      directionNote:
          '胶囊模式可直接打空格输多词标签；AIBooru 兼容 Danbooru2 语法（order:、rating:g,s、~OR），支持 AI 底模标签。',
      authNote: '与 Danbooru 相同，使用用户名 + API Key 登录（可在站点个人账户页生成）。',
      rules: [
        PtiloSearchSyntaxRule(
          'novelai / stable_diffusion / flux',
          '直接用生成器或底模标签筛选 AI 作品，可配合自动补全',
        ),
        PtiloSearchSyntaxRule('tag1 tag2 / -tag', '空格表示 AND，前缀 - 表示排除'),
        PtiloSearchSyntaxRule('~a ~b / nai_diffusion*', 'OR 组合与 * 通配符'),
        PtiloSearchSyntaxRule(
          'order:score / favcount / random',
          'Danbooru2 排序语法（不是 Gelbooru 的 sort:）',
        ),
        PtiloSearchSyntaxRule(
          'rating:g,s / -rating:e',
          '单字母分级，支持逗号多选或负向排除',
        ),
        PtiloSearchSyntaxRule('score:>=20 / age:<7d', '按分数与发布时间筛选'),
      ],
      examples: [
        PtiloSearchSyntaxExample('NovelAI 高分', 'novelai rating:g order:score'),
        PtiloSearchSyntaxExample('SD 风景作品', 'stable_diffusion scenery order:favcount'),
        PtiloSearchSyntaxExample('近一周非 R18', 'age:<7d -rating:e order:score'),
        PtiloSearchSyntaxExample('多模型 OR 检索', '~novelai ~flux 1girl'),
      ],
    ),
    'pawchive' => const PtiloSearchSyntaxSpec(
      siteKey: 'pawchive',
      title: 'Pawchive 搜索语法',
      engineBadge: '创作者归档',
      hintText: '输入投稿关键词，或组合 tag:psd service:fanbox',
      directionNote:
          '创作者归档站按标题/正文关键词全文检索（非 Booru 标签引擎），支持 tag:<标签> 与 service:<平台> 组合过滤。',
      authNote: '通过「Pawchive 账号」面板登录或填入会话 Cookie，可同步关注创作者与收藏投稿。',
      rules: [
        PtiloSearchSyntaxRule('sketch pack', '按投稿标题与正文进行全文关键词检索'),
        PtiloSearchSyntaxRule('tag:psd / tag:wip', '按投稿标签精确过滤（可写多个 tag:）'),
        PtiloSearchSyntaxRule(
          'service:fanbox / patreon / fantia',
          '按来源平台筛选（支持 patreon、fanbox、fantia、gumroad、afdian 等）',
        ),
        PtiloSearchSyntaxRule(
          'commission tag:psd service:fanbox',
          '关键词 + 标签 + 平台可自由混排',
        ),
      ],
      examples: [
        PtiloSearchSyntaxExample('关键词搜索', 'sketch pack'),
        PtiloSearchSyntaxExample('Fanbox PSD 投稿', 'tag:psd service:fanbox'),
        PtiloSearchSyntaxExample('Patreon 高清图包', 'wallpaper tag:highres service:patreon'),
      ],
    ),
    'kemono' => const PtiloSearchSyntaxSpec(
      siteKey: 'kemono',
      title: 'Kemono 搜索语法',
      engineBadge: 'Kemono API v1',
      hintText: '输入投稿关键词，或组合 tag:highres service:patreon',
      directionNote:
          'Kemono 按投稿关键词全文搜索，不支持 order:/sort:/rating:；可用 tag:<标签> 与 service:<平台> 精准筛选。',
      authNote: '在站点登录后复制会话 Cookie 填入账号弹窗，保存时会自动通过收藏接口验证登录态。',
      rules: [
        PtiloSearchSyntaxRule('animation loop', '按投稿标题与正文关键词检索（q 参数）'),
        PtiloSearchSyntaxRule('tag:highres / tag:psd', '提取为可重复的 tag 查询参数'),
        PtiloSearchSyntaxRule(
          'service:patreon / fanbox / fantia',
          '按来源平台过滤结果（支持 patreon、fanbox、fantia、discord、afdian 等）',
        ),
        PtiloSearchSyntaxRule(
          'sketch tag:psd service:patreon',
          '关键词、标签与平台可同时组合使用',
        ),
      ],
      examples: [
        PtiloSearchSyntaxExample('关键词搜索', 'sketch pack'),
        PtiloSearchSyntaxExample('Patreon 高清', 'tag:highres service:patreon'),
        PtiloSearchSyntaxExample('Fanbox 源文件', 'psd tag:fanbox service:fanbox'),
      ],
    ),
    _ => null,
  };
}

/// 返回指定外站的搜索框占位提示词（未配置则返回 `null` 回退默认提示）。
String? ptiloExternalSearchHint(String sourceId) =>
    ptiloSearchSyntaxSpecFor(sourceId)?.hintText;

/// 打开完整的站内搜索语法与示例速查表。
Future<void> showPtiloSearchSyntaxSheet(
  BuildContext context, {
  required String sourceId,
  required ValueChanged<String> onApplyQuery,
  VoidCallback? onOpenVisualBuilder,
}) {
  final spec = ptiloSearchSyntaxSpecFor(sourceId);
  if (spec == null) return Future<void>.value();
  return VenireAdaptiveSheet.show<void>(
    context: context,
    title: spec.title,
    detents: const [0.68, 0.92],
    fitsContent: true,
    builder: (sheetContext, scrollController) {
      final scheme = Theme.of(sheetContext).colorScheme;
      final textTheme = Theme.of(sheetContext).textTheme;
      return ListView(
        key: ValueKey('ptilo_search_syntax_sheet_${spec.siteKey}'),
        controller: scrollController,
        padding: const EdgeInsets.fromLTRB(16, 4, 16, 24),
        children: [
          Container(
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(
              color: scheme.secondaryContainer.withValues(alpha: 0.55),
              borderRadius: BorderRadius.circular(14),
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Icon(
                      Icons.explore_outlined,
                      size: 16,
                      color: scheme.onSecondaryContainer,
                    ),
                    const SizedBox(width: 6),
                    Text(
                      '${spec.engineBadge} · 搜索方向',
                      style: textTheme.labelLarge?.copyWith(
                        fontWeight: FontWeight.w700,
                        color: scheme.onSecondaryContainer,
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 6),
                Text(
                  spec.directionNote,
                  style: textTheme.bodySmall?.copyWith(
                    color: scheme.onSecondaryContainer,
                  ),
                ),
                const SizedBox(height: 6),
                Text(
                  '账号提示：${spec.authNote}',
                  style: textTheme.bodySmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
                if (onOpenVisualBuilder != null) ...[
                  const SizedBox(height: 10),
                  FilledButton.tonalIcon(
                    key: const ValueKey('ptilo_syntax_sheet_open_visual_btn'),
                    onPressed: () {
                      Navigator.of(sheetContext).pop();
                      onOpenVisualBuilder();
                    },
                    icon: const Icon(Icons.tune_rounded, size: 16),
                    label: const Text('打开可视化搜索生成器'),
                  ),
                ],
              ],
            ),
          ),
          const SizedBox(height: 14),
          Text(
            '点击示例立即搜索',
            style: textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700),
          ),
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              for (final ex in spec.examples)
                ActionChip(
                  key: ValueKey(
                    'ptilo_syntax_sheet_example_${spec.siteKey}_${ex.label}',
                  ),
                  avatar: const Icon(Icons.play_arrow_rounded, size: 16),
                  label: Text('${ex.label}：${ex.query}'),
                  onPressed: () {
                    Navigator.of(sheetContext).pop();
                    onApplyQuery(ex.query);
                  },
                ),
            ],
          ),
          const SizedBox(height: 16),
          Text(
            '常用语法速查',
            style: textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700),
          ),
          const SizedBox(height: 8),
          M3EList(
            itemCount: spec.rules.length,
            outerRadius: 16,
            innerRadius: 4,
            itemBuilder: (_, i) {
              final rule = spec.rules[i];
              return M3EListItem(
                headline: rule.syntax,
                supportingText: rule.description,
              );
            },
          ),
        ],
      );
    },
  );
}

/// 嵌入在外部搜索结果页顶部的紧凑语法方向条与一键示例胶囊。
class PtiloExternalSearchSyntaxStrip extends StatelessWidget {
  const PtiloExternalSearchSyntaxStrip({
    super.key,
    required this.sourceId,
    required this.onApplyQuery,
    this.onOpenVisualBuilder,
  });

  final String sourceId;
  final ValueChanged<String> onApplyQuery;
  final VoidCallback? onOpenVisualBuilder;

  @override
  Widget build(BuildContext context) {
    final spec = ptiloSearchSyntaxSpecFor(sourceId);
    if (spec == null) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    return Container(
      key: ValueKey('ptilo_ext_syntax_strip_${spec.siteKey}'),
      margin: const EdgeInsets.only(top: 6, bottom: 8),
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerLow,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(
          color: scheme.outlineVariant.withValues(alpha: 0.35),
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          LayoutBuilder(
            builder: (context, constraints) {
              final badge = Container(
                padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
                decoration: ShapeDecoration(
                  color: scheme.primaryContainer,
                  shape: const StadiumBorder(),
                ),
                child: Text(
                  spec.engineBadge,
                  style: textTheme.labelSmall?.copyWith(
                    color: scheme.onPrimaryContainer,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              );
              final note = Text(
                spec.directionNote,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: textTheme.bodySmall?.copyWith(
                  color: scheme.onSurfaceVariant,
                ),
              );
              final visualBtn = onOpenVisualBuilder != null
                  ? FilledButton.tonalIcon(
                      key: const ValueKey('ptilo_ext_visual_builder_btn'),
                      style: FilledButton.styleFrom(
                        visualDensity: VisualDensity.compact,
                        padding: const EdgeInsets.symmetric(horizontal: 10),
                      ),
                      onPressed: onOpenVisualBuilder,
                      icon: const Icon(Icons.tune_rounded, size: 15),
                      label: const Text('可视化构建'),
                    )
                  : null;
              final guideBtn = TextButton.icon(
                key: const ValueKey('ptilo_ext_syntax_guide_btn'),
                style: TextButton.styleFrom(
                  visualDensity: VisualDensity.compact,
                  padding: const EdgeInsets.symmetric(horizontal: 8),
                ),
                onPressed: () => showPtiloSearchSyntaxSheet(
                  context,
                  sourceId: sourceId,
                  onApplyQuery: onApplyQuery,
                  onOpenVisualBuilder: onOpenVisualBuilder,
                ),
                icon: const Icon(Icons.menu_book_outlined, size: 15),
                label: const Text('语法说明'),
              );
              if (constraints.maxWidth < 560) {
                return Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Wrap(
                      crossAxisAlignment: WrapCrossAlignment.center,
                      spacing: 6,
                      runSpacing: 4,
                      children: [badge, ?visualBtn, guideBtn],
                    ),
                    const SizedBox(height: 4),
                    note,
                  ],
                );
              }
              return Row(
                children: [
                  badge,
                  const SizedBox(width: 8),
                  Expanded(child: note),
                  const SizedBox(width: 4),
                  ?visualBtn,
                  guideBtn,
                ],
              );
            },
          ),
          const SizedBox(height: 6),
          SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: Row(
              spacing: 6,
              children: [
                for (final ex in spec.examples)
                  VenireSelectablePill(
                    key: ValueKey(
                      'ptilo_ext_syntax_example_${spec.siteKey}_${ex.label}',
                    ),
                    selected: false,
                    icon: Icons.bolt_rounded,
                    label: '${ex.label} · ${ex.query}',
                    onTap: () => onApplyQuery(ex.query),
                  ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
