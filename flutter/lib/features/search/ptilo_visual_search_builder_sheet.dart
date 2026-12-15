import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'ptilo_visual_search_builder.dart';

/// 打开跨站共用的可视化搜索生成器弹窗/抽屉（自动按站点 Schema 适配控件）。
Future<void> showPtiloVisualSearchBuilderSheet(
  BuildContext context, {
  required String sourceId,
  required String initialQuery,
  required ValueChanged<String> onApplyQuery,
  bool isAuthenticated = false,
}) {
  final schema = ptiloVisualSearchSchemaFor(sourceId);
  if (schema == null) return Future<void>.value();
  return VenireAdaptiveSheet.show<void>(
    context: context,
    title: schema.title,
    detents: const [0.78, 0.94],
    fitsContent: true,
    builder: (sheetContext, scrollController) => PtiloVisualSearchBuilderPanel(
      schema: schema,
      initialQuery: initialQuery,
      isAuthenticated: isAuthenticated,
      scrollController: scrollController,
      onApplyQuery: (query) {
        Navigator.of(sheetContext).pop();
        onApplyQuery(query);
      },
    ),
  );
}

/// 跨站共用的可视化搜索生成器面板，可嵌入抽屉或直接用于组件测试。
class PtiloVisualSearchBuilderPanel extends StatefulWidget {
  const PtiloVisualSearchBuilderPanel({
    super.key,
    required this.schema,
    required this.initialQuery,
    required this.onApplyQuery,
    this.isAuthenticated = false,
    this.scrollController,
  });

  final PtiloVisualSearchSchema schema;
  final String initialQuery;
  final ValueChanged<String> onApplyQuery;
  final bool isAuthenticated;
  final ScrollController? scrollController;

  @override
  State<PtiloVisualSearchBuilderPanel> createState() =>
      _PtiloVisualSearchBuilderPanelState();
}

class _PtiloVisualSearchBuilderPanelState
    extends State<PtiloVisualSearchBuilderPanel> {
  late PtiloVisualSearchDraft _draft;
  late final TextEditingController _keywordsController;
  final TextEditingController _includeInput = TextEditingController();
  final TextEditingController _excludeInput = TextEditingController();
  final TextEditingController _orInput = TextEditingController();
  final TextEditingController _archiveTagInput = TextEditingController();

  @override
  void initState() {
    super.initState();
    _draft = PtiloVisualSearchCodec.parseQuery(
      widget.schema,
      widget.initialQuery,
    );
    _keywordsController = TextEditingController(text: _draft.keywords);
  }

  @override
  void dispose() {
    _keywordsController.dispose();
    _includeInput.dispose();
    _excludeInput.dispose();
    _orInput.dispose();
    _archiveTagInput.dispose();
    super.dispose();
  }

  String get _compiledQuery =>
      PtiloVisualSearchCodec.buildQuery(widget.schema, _draft);

  void _update(PtiloVisualSearchDraft next) => setState(() => _draft = next);

  void _reset() {
    _keywordsController.clear();
    _includeInput.clear();
    _excludeInput.clear();
    _orInput.clear();
    _archiveTagInput.clear();
    _update(const PtiloVisualSearchDraft());
  }

  void _addTag(
    TextEditingController input,
    List<String> current,
    ValueChanged<List<String>> commit, {
    bool booruNormalize = true,
  }) {
    final raw = input.text.trim();
    if (raw.isEmpty) return;
    final next = List<String>.from(current);
    for (final token in raw.split(RegExp(r'[,，\s]+')).where((e) => e.isNotEmpty)) {
      final clean = booruNormalize
          ? PtiloVisualSearchCodec.normalizeBooruTag(token)
          : token.trim();
      if (clean.isNotEmpty && !next.contains(clean)) {
        next.add(clean);
      }
    }
    input.clear();
    commit(next);
  }

  void _toggleQuickTag(String tag) {
    if (widget.schema.isArchive) {
      final next = List<String>.from(_draft.archiveTags);
      if (next.contains(tag)) {
        next.remove(tag);
      } else {
        next.add(tag);
      }
      _update(_draft.copyWith(archiveTags: next));
      return;
    }
    final next = List<String>.from(_draft.includeTags);
    if (next.contains(tag)) {
      next.remove(tag);
    } else {
      next.add(tag);
    }
    _update(_draft.copyWith(includeTags: next));
  }

  @override
  Widget build(BuildContext context) {
    final schema = widget.schema;
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final preview = _compiledQuery;
    final limit = schema.anonymousTagLimit;
    final billableCount = limit != null && !widget.isAuthenticated
        ? PtiloVisualSearchCodec.countDanbooruBillableTerms(preview)
        : null;
    final overLimit = billableCount != null && limit != null && billableCount > limit;

    return ListView(
      key: ValueKey('ptilo_visual_builder_${schema.siteKey}'),
      controller: widget.scrollController,
      padding: const EdgeInsets.fromLTRB(16, 4, 16, 24),
      children: [
        // 顶部实时原生语法预览卡片（跨站共用）
        Container(
          padding: const EdgeInsets.all(12),
          decoration: BoxDecoration(
            color: overLimit
                ? scheme.errorContainer.withValues(alpha: 0.45)
                : scheme.surfaceContainerHigh,
            borderRadius: BorderRadius.circular(14),
            border: Border.all(
              color: overLimit
                  ? scheme.error.withValues(alpha: 0.6)
                  : scheme.outlineVariant.withValues(alpha: 0.4),
            ),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 8,
                      vertical: 2,
                    ),
                    decoration: ShapeDecoration(
                      color: scheme.primaryContainer,
                      shape: const StadiumBorder(),
                    ),
                    child: Text(
                      schema.engineBadge,
                      style: textTheme.labelSmall?.copyWith(
                        color: scheme.onPrimaryContainer,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Text(
                    '实时生成的站点语法',
                    style: textTheme.labelLarge?.copyWith(
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const Spacer(),
                  if (billableCount != null && limit != null)
                    Container(
                      key: const ValueKey('ptilo_visual_builder_tag_meter'),
                      padding: const EdgeInsets.symmetric(
                        horizontal: 8,
                        vertical: 2,
                      ),
                      decoration: ShapeDecoration(
                        color: overLimit
                            ? scheme.error
                            : scheme.secondaryContainer,
                        shape: const StadiumBorder(),
                      ),
                      child: Text(
                        '未登录计费标签 $billableCount/$limit',
                        style: textTheme.labelSmall?.copyWith(
                          color: overLimit
                              ? scheme.onError
                              : scheme.onSecondaryContainer,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                ],
              ),
              const SizedBox(height: 8),
              SelectableText(
                preview.isEmpty ? '（尚未选择条件，将浏览站点最新内容）' : preview,
                key: const ValueKey('ptilo_visual_builder_preview'),
                style: textTheme.bodyMedium?.copyWith(
                  fontFamily: 'monospace',
                  color: preview.isEmpty
                      ? scheme.onSurfaceVariant
                      : scheme.onSurface,
                  fontWeight: FontWeight.w600,
                ),
              ),
              if (schema.dialectTip.isNotEmpty) ...[
                const SizedBox(height: 6),
                Text(
                  overLimit
                      ? '当前已超过 Danbooru 匿名 2 标签限额（order: 计入限额），请精简标签或登录账号。'
                      : schema.dialectTip,
                  style: textTheme.bodySmall?.copyWith(
                    color: overLimit ? scheme.error : scheme.onSurfaceVariant,
                  ),
                ),
              ],
            ],
          ),
        ),
        const SizedBox(height: 14),

        // 按站点方言装配共用控件块
        if (schema.isBooru) ...[
          _VisualTagInputSection(
            fieldKey: const ValueKey('ptilo_visual_include_input'),
            title: '必须包含标签（AND）',
            hintText: '输入标签后回车添加，如 1girl、blue_eyes',
            controller: _includeInput,
            tags: _draft.includeTags,
            onSubmit: () => _addTag(
              _includeInput,
              _draft.includeTags,
              (next) => _update(_draft.copyWith(includeTags: next)),
            ),
            onRemove: (tag) => _update(
              _draft.copyWith(
                includeTags: _draft.includeTags
                    .where((t) => t != tag)
                    .toList(growable: false),
              ),
            ),
          ),
          if (schema.quickTagChips.isNotEmpty) ...[
            const SizedBox(height: 8),
            Text(
              schema.quickTagSectionTitle,
              style: textTheme.labelMedium?.copyWith(
                color: scheme.onSurfaceVariant,
                fontWeight: FontWeight.w600,
              ),
            ),
            const SizedBox(height: 6),
            Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                for (final tag in schema.quickTagChips)
                  VenireSelectablePill(
                    key: ValueKey('ptilo_visual_quick_tag_$tag'),
                    selected: _draft.includeTags.contains(tag),
                    label: tag,
                    onTap: () => _toggleQuickTag(tag),
                  ),
              ],
            ),
          ],
          const SizedBox(height: 14),
          _VisualTagInputSection(
            fieldKey: const ValueKey('ptilo_visual_exclude_input'),
            title: '排除标签（NOT · 自动加 -）',
            hintText: '输入要排除的标签，如 comic、sketch',
            controller: _excludeInput,
            tags: _draft.excludeTags,
            prefixDisplay: '-',
            onSubmit: () => _addTag(
              _excludeInput,
              _draft.excludeTags,
              (next) => _update(_draft.copyWith(excludeTags: next)),
            ),
            onRemove: (tag) => _update(
              _draft.copyWith(
                excludeTags: _draft.excludeTags
                    .where((t) => t != tag)
                    .toList(growable: false),
              ),
            ),
          ),
          const SizedBox(height: 14),
          _VisualTagInputSection(
            fieldKey: const ValueKey('ptilo_visual_or_input'),
            title: schema.dialect == PtiloVisualSearchDialect.gelbooru
                ? '任选其一（OR · 自动生成 { a ~ b }）'
                : '任选其一（OR · 自动生成 ~a ~b）',
            hintText: '添加 2 个以上标签自动组成 OR 组，如 red_hair、blue_hair',
            controller: _orInput,
            tags: _draft.orTags,
            prefixDisplay: '~',
            onSubmit: () => _addTag(
              _orInput,
              _draft.orTags,
              (next) => _update(_draft.copyWith(orTags: next)),
            ),
            onRemove: (tag) => _update(
              _draft.copyWith(
                orTags: _draft.orTags
                    .where((t) => t != tag)
                    .toList(growable: false),
              ),
            ),
          ),
          if (schema.ratingOptions.isNotEmpty) ...[
            const SizedBox(height: 14),
            _VisualMultiPillGroup(
              title: '内容分级（可多选，不选为全部）',
              keyPrefix: 'ptilo_visual_rating_',
              options: schema.ratingOptions,
              selectedValues: _draft.ratings,
              onToggle: (value) {
                final next = Set<String>.from(_draft.ratings);
                if (!next.add(value)) next.remove(value);
                _update(_draft.copyWith(ratings: next));
              },
            ),
          ],
          if (schema.sortOptions.isNotEmpty) ...[
            const SizedBox(height: 14),
            _VisualSinglePillGroup(
              title: schema.dialect == PtiloVisualSearchDialect.gelbooru
                  ? '排序方式（sort:）'
                  : '排序方式（order:）',
              keyPrefix: 'ptilo_visual_sort_',
              options: schema.sortOptions,
              selectedValue: _draft.sort,
              onSelect: (v) => _update(_draft.copyWith(sort: v)),
            ),
          ],
          if (schema.scorePresets.isNotEmpty) ...[
            const SizedBox(height: 14),
            _VisualSinglePillGroup(
              title: '最低分数（score:）',
              keyPrefix: 'ptilo_visual_score_',
              options: schema.scorePresets,
              selectedValue: _draft.minScore,
              onSelect: (v) => _update(_draft.copyWith(minScore: v)),
            ),
          ],
          if (schema.widthPresets.isNotEmpty) ...[
            const SizedBox(height: 14),
            _VisualSinglePillGroup(
              title: '最小宽度（width:）',
              keyPrefix: 'ptilo_visual_width_',
              options: schema.widthPresets,
              selectedValue: _draft.minWidth,
              onSelect: (v) => _update(_draft.copyWith(minWidth: v)),
            ),
          ],
          if (schema.agePresets.isNotEmpty) ...[
            const SizedBox(height: 14),
            _VisualSinglePillGroup(
              title: '发布时间（age:）',
              keyPrefix: 'ptilo_visual_age_',
              options: schema.agePresets,
              selectedValue: _draft.age,
              onSelect: (v) => _update(_draft.copyWith(age: v)),
            ),
          ],
          if (schema.ratioPresets.isNotEmpty) ...[
            const SizedBox(height: 14),
            _VisualSinglePillGroup(
              title: '画面比例（ratio:）',
              keyPrefix: 'ptilo_visual_ratio_',
              options: schema.ratioPresets,
              selectedValue: _draft.ratio,
              onSelect: (v) => _update(_draft.copyWith(ratio: v)),
            ),
          ],
          if (schema.supportsAnimatedToggle) ...[
            const SizedBox(height: 12),
            Align(
              alignment: AlignmentDirectional.centerStart,
              child: VenireSelectablePill(
                key: const ValueKey('ptilo_visual_animated_toggle'),
                selected: _draft.animatedOnly,
                icon: Icons.movie_outlined,
                label: '仅看动图 / 视频（is:animated）',
                onTap: () =>
                    _update(_draft.copyWith(animatedOnly: !_draft.animatedOnly)),
              ),
            ),
          ],
        ] else if (schema.isArchive) ...[
          Text(
            '标题 / 正文关键词（q）',
            style: textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700),
          ),
          const SizedBox(height: 6),
          TextField(
            key: const ValueKey('ptilo_visual_archive_keywords'),
            controller: _keywordsController,
            decoration: const InputDecoration(
              isDense: true,
              hintText: '输入关键词，如 sketch pack、animation',
              border: OutlineInputBorder(),
            ),
            onChanged: (v) => _update(_draft.copyWith(keywords: v)),
          ),
          const SizedBox(height: 14),
          _VisualTagInputSection(
            fieldKey: const ValueKey('ptilo_visual_archive_tag_input'),
            title: '投稿标签过滤（自动生成 tag:）',
            hintText: '输入标签后回车添加，如 psd、highres、wip',
            controller: _archiveTagInput,
            tags: _draft.archiveTags,
            prefixDisplay: 'tag:',
            onSubmit: () => _addTag(
              _archiveTagInput,
              _draft.archiveTags,
              (next) => _update(_draft.copyWith(archiveTags: next)),
              booruNormalize: false,
            ),
            onRemove: (tag) => _update(
              _draft.copyWith(
                archiveTags: _draft.archiveTags
                    .where((t) => t != tag)
                    .toList(growable: false),
              ),
            ),
          ),
          if (schema.quickTagChips.isNotEmpty) ...[
            const SizedBox(height: 8),
            Text(
              schema.quickTagSectionTitle,
              style: textTheme.labelMedium?.copyWith(
                color: scheme.onSurfaceVariant,
                fontWeight: FontWeight.w600,
              ),
            ),
            const SizedBox(height: 6),
            Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                for (final tag in schema.quickTagChips)
                  VenireSelectablePill(
                    key: ValueKey('ptilo_visual_quick_tag_$tag'),
                    selected: _draft.archiveTags.contains(tag),
                    label: 'tag:$tag',
                    onTap: () => _toggleQuickTag(tag),
                  ),
              ],
            ),
          ],
          if (schema.serviceOptions.isNotEmpty) ...[
            const SizedBox(height: 14),
            _VisualSinglePillGroup(
              title: '来源创作者平台（service:）',
              keyPrefix: 'ptilo_visual_service_',
              options: schema.serviceOptions,
              selectedValue: _draft.service,
              onSelect: (v) => _update(_draft.copyWith(service: v)),
            ),
          ],
        ],

        if (_draft.extraTokens.isNotEmpty) ...[
          const SizedBox(height: 14),
          Row(
            children: [
              Text(
                '已保留的高级词元',
                style: textTheme.labelMedium?.copyWith(
                  color: scheme.onSurfaceVariant,
                  fontWeight: FontWeight.w600,
                ),
              ),
              const Spacer(),
              TextButton(
                onPressed: () => _update(_draft.copyWith(extraTokens: const [])),
                child: const Text('清除'),
              ),
            ],
          ),
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: [
              for (final token in _draft.extraTokens)
                InputChip(
                  label: Text(token),
                  onDeleted: () => _update(
                    _draft.copyWith(
                      extraTokens: _draft.extraTokens
                          .where((t) => t != token)
                          .toList(growable: false),
                    ),
                  ),
                ),
            ],
          ),
        ],

        const SizedBox(height: 18),
        VenireDivider(
          height: 1,
          color: scheme.outlineVariant.withValues(alpha: 0.35),
        ),
        const SizedBox(height: 12),
        Row(
          children: [
            TextButton.icon(
              key: const ValueKey('ptilo_visual_builder_reset'),
              onPressed: _reset,
              icon: const Icon(Icons.restart_alt_rounded, size: 18),
              label: const Text('清空'),
            ),
            TextButton.icon(
              key: const ValueKey('ptilo_visual_builder_copy'),
              onPressed: preview.isEmpty
                  ? null
                  : () {
                      Clipboard.setData(ClipboardData(text: preview));
                      ScaffoldMessenger.of(context).showSnackBar(
                        const SnackBar(content: Text('已复制搜索语法')),
                      );
                    },
              icon: const Icon(Icons.copy_rounded, size: 16),
              label: const Text('复制'),
            ),
            const Spacer(),
            FilledButton.icon(
              key: const ValueKey('ptilo_visual_builder_apply'),
              onPressed: () => widget.onApplyQuery(preview),
              icon: const Icon(Icons.search_rounded, size: 18),
              label: const Text('应用并搜索'),
            ),
          ],
        ),
      ],
    );
  }
}

/// 共用组件：带输入框与已选标签胶囊的词元编辑器（用于 AND / NOT / OR / Archive tag:）。
class _VisualTagInputSection extends StatelessWidget {
  const _VisualTagInputSection({
    required this.fieldKey,
    required this.title,
    required this.hintText,
    required this.controller,
    required this.tags,
    required this.onSubmit,
    required this.onRemove,
    this.prefixDisplay = '',
  });

  final Key fieldKey;
  final String title;
  final String hintText;
  final TextEditingController controller;
  final List<String> tags;
  final VoidCallback onSubmit;
  final ValueChanged<String> onRemove;
  final String prefixDisplay;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          title,
          style: textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700),
        ),
        const SizedBox(height: 6),
        Row(
          children: [
            Expanded(
              child: TextField(
                key: fieldKey,
                controller: controller,
                decoration: InputDecoration(
                  isDense: true,
                  hintText: hintText,
                  border: const OutlineInputBorder(),
                ),
                onSubmitted: (_) => onSubmit(),
              ),
            ),
            const SizedBox(width: 8),
            FilledButton.tonal(
              onPressed: onSubmit,
              child: const Text('添加'),
            ),
          ],
        ),
        if (tags.isNotEmpty) ...[
          const SizedBox(height: 8),
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: [
              for (final tag in tags)
                InputChip(
                  label: Text('$prefixDisplay$tag'),
                  onDeleted: () => onRemove(tag),
                ),
            ],
          ),
        ],
      ],
    );
  }
}

/// 共用组件：单选胶囊组（排序、分数、宽度、时间、比例、平台）。
class _VisualSinglePillGroup extends StatelessWidget {
  const _VisualSinglePillGroup({
    required this.title,
    required this.keyPrefix,
    required this.options,
    required this.selectedValue,
    required this.onSelect,
  });

  final String title;
  final String keyPrefix;
  final List<PtiloVisualOption> options;
  final String selectedValue;
  final ValueChanged<String> onSelect;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          title,
          style: Theme.of(
            context,
          ).textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700),
        ),
        const SizedBox(height: 6),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            for (final opt in options)
              VenireSelectablePill(
                key: ValueKey('$keyPrefix${opt.value.isEmpty ? 'none' : opt.value}'),
                selected: selectedValue == opt.value,
                label: opt.label,
                onTap: () => onSelect(opt.value),
              ),
          ],
        ),
      ],
    );
  }
}

/// 共用组件：多选胶囊组（内容分级等）。
class _VisualMultiPillGroup extends StatelessWidget {
  const _VisualMultiPillGroup({
    required this.title,
    required this.keyPrefix,
    required this.options,
    required this.selectedValues,
    required this.onToggle,
  });

  final String title;
  final String keyPrefix;
  final List<PtiloVisualOption> options;
  final Set<String> selectedValues;
  final ValueChanged<String> onToggle;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          title,
          style: Theme.of(
            context,
          ).textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700),
        ),
        const SizedBox(height: 6),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            for (final opt in options)
              VenireSelectablePill(
                key: ValueKey('$keyPrefix${opt.value}'),
                selected: selectedValues.contains(opt.value),
                label: opt.label,
                onTap: () => onToggle(opt.value),
              ),
          ],
        ),
      ],
    );
  }
}
