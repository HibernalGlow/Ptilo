import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/workspace/ptilo_unified_filter.dart';

/// 多条件优先级排序构建器（嵌入统一集合筛选面板，供全部 8 个局部集合页面共享）：
/// - 支持按优先级依次叠加多个排序维度（第 1 优先级相等时自动回落至第 2、第 3 优先级）；
/// - 点击已选规则可切换升序 / 降序，左右按钮可即时调整优先级顺序；
/// - 选中「综合公式」时内联展开权重滑杆（对齐 CMP `PresetRankingFormulaDialog`）。
class PtiloMultiPrioritySortEditor extends StatelessWidget {
  const PtiloMultiPrioritySortEditor({
    super.key,
    required this.rules,
    required this.formulaWeights,
    required this.onRulesChanged,
    required this.onFormulaWeightsChanged,
  });

  final List<PtiloSortRule> rules;
  final PtiloFormulaWeights formulaWeights;
  final ValueChanged<List<PtiloSortRule>> onRulesChanged;
  final ValueChanged<PtiloFormulaWeights> onFormulaWeightsChanged;

  static const _quickCombos = <(String, List<PtiloSortRule>)>[
    ('默认', []),
    (
      '高赞高转化',
      [
        PtiloSortRule(field: 'bookmarks', descending: true),
        PtiloSortRule(field: 'rate', descending: true),
      ],
    ),
    (
      '新作黑马',
      [
        PtiloSortRule(field: 'published', descending: true),
        PtiloSortRule(field: 'rate', descending: true),
      ],
    ),
    (
      '多图精选',
      [
        PtiloSortRule(field: 'pages', descending: true),
        PtiloSortRule(field: 'bookmarks', descending: true),
      ],
    ),
  ];

  void _toggleField(String field) {
    final idx = rules.indexWhere((r) => r.field == field);
    if (idx >= 0) {
      final next = [...rules]..removeAt(idx);
      onRulesChanged(next);
    } else {
      final defaultDesc = field != 'title';
      onRulesChanged([
        ...rules,
        PtiloSortRule(field: field, descending: defaultDesc),
      ]);
    }
  }

  void _flipDirection(int index) {
    final next = [...rules];
    next[index] = next[index].copyWith(descending: !next[index].descending);
    onRulesChanged(next);
  }

  void _moveRule(int from, int to) {
    if (to < 0 || to >= rules.length) return;
    final next = [...rules];
    final item = next.removeAt(from);
    next.insert(to, item);
    onRulesChanged(next);
  }

  void _removeAt(int index) {
    final next = [...rules]..removeAt(index);
    onRulesChanged(next);
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final usesFormula = rules.any((r) => r.field == 'formula');

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            Expanded(
              child: Text(
                ptiloL10n(context, '多条件优先级排序', 'Multi-Priority Sort'),
                style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
              ),
            ),
            if (rules.isNotEmpty)
              Text(
                '按 1 → ${rules.length} 依次排序',
                style: tt.labelSmall?.copyWith(color: scheme.primary),
              )
            else
              Text(
                '点选叠加优先级',
                style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
          ],
        ),
        const SizedBox(height: 8),
        // 快捷组合预设
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: Row(
            children: [
              for (var i = 0; i < _quickCombos.length; i++) ...[
                if (i > 0) const SizedBox(width: 6),
                _QuickComboPill(
                  label: _quickCombos[i].$1,
                  selected: _sameChain(rules, _quickCombos[i].$2),
                  onTap: () => onRulesChanged(_quickCombos[i].$2),
                ),
              ],
            ],
          ),
        ),
        const SizedBox(height: 8),
        // 已激活优先级链（带序号、方向切换、前后挪动、删除）
        if (rules.isNotEmpty) ...[
          Container(
            width: double.infinity,
            padding: const EdgeInsets.all(8),
            decoration: BoxDecoration(
              color: scheme.surfaceContainerHigh.withValues(alpha: 0.72),
              borderRadius: BorderRadius.circular(14),
            ),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                for (var i = 0; i < rules.length; i++) ...[
                  if (i > 0)
                    Icon(
                      Icons.chevron_right_rounded,
                      size: 16,
                      color: scheme.onSurfaceVariant,
                    ),
                  _ActivePriorityRuleChip(
                    key: ValueKey('ptilo_sort_rule_${rules[i].field}_$i'),
                    index: i,
                    total: rules.length,
                    rule: rules[i],
                    onToggleDir: () => _flipDirection(i),
                    onMoveLeft: i > 0 ? () => _moveRule(i, i - 1) : null,
                    onMoveRight:
                        i < rules.length - 1 ? () => _moveRule(i, i + 1) : null,
                    onRemove: () => _removeAt(i),
                  ),
                ],
              ],
            ),
          ),
          const SizedBox(height: 8),
        ],
        // 全部可选排序维度（点选加入或移除优先级链）
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            for (final (field, label) in PtiloSortRule.supportedFields)
              _CandidateSortChip(
                key: ValueKey('ptilo_sort_candidate_$field'),
                label: label,
                rankIndex: rules.indexWhere((r) => r.field == field),
                onTap: () => _toggleField(field),
              ),
          ],
        ),
        // 自定义公式权重面板（仅当选中 formula 时展开）
        if (usesFormula) ...[
          const SizedBox(height: 10),
          Container(
            padding: const EdgeInsets.all(10),
            decoration: BoxDecoration(
              color: scheme.secondaryContainer.withValues(alpha: 0.36),
              borderRadius: BorderRadius.circular(14),
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Text(
                      '综合公式权重',
                      style: tt.labelMedium?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    const Spacer(),
                    Wrap(
                      spacing: 4,
                      children: [
                        for (final (lbl, preset) in const [
                          ('均衡', PtiloFormulaWeights.balanced),
                          ('收藏', PtiloFormulaWeights.bookmarksOnly),
                          ('曝光', PtiloFormulaWeights.exposureOnly),
                          ('转化', PtiloFormulaWeights.conversionOnly),
                        ])
                          _QuickComboPill(
                            label: lbl,
                            selected: formulaWeights == preset,
                            onTap: () => onFormulaWeightsChanged(preset),
                          ),
                      ],
                    ),
                  ],
                ),
                const SizedBox(height: 6),
                _WeightSliderRow(
                  label: '收藏权重',
                  value: formulaWeights.bookmarks,
                  max: 10,
                  onChanged: (v) => onFormulaWeightsChanged(
                    formulaWeights.copyWith(bookmarks: v),
                  ),
                ),
                _WeightSliderRow(
                  label: '浏览权重',
                  value: formulaWeights.views,
                  max: 1,
                  onChanged: (v) => onFormulaWeightsChanged(
                    formulaWeights.copyWith(views: v),
                  ),
                ),
                _WeightSliderRow(
                  label: '收藏率百分点',
                  value: formulaWeights.rate,
                  max: 100,
                  onChanged: (v) => onFormulaWeightsChanged(
                    formulaWeights.copyWith(rate: v),
                  ),
                ),
              ],
            ),
          ),
        ],
      ],
    );
  }

  static bool _sameChain(List<PtiloSortRule> a, List<PtiloSortRule> b) {
    if (a.length != b.length) return false;
    for (var i = 0; i < a.length; i++) {
      if (a[i] != b[i]) return false;
    }
    return true;
  }
}

class _QuickComboPill extends StatelessWidget {
  const _QuickComboPill({
    required this.label,
    required this.selected,
    required this.onTap,
  });

  final String label;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Material(
      color: selected ? scheme.primaryContainer : scheme.surfaceContainerHigh,
      borderRadius: BorderRadius.circular(999),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
          child: Text(
            label,
            style: Theme.of(context).textTheme.labelSmall?.copyWith(
              fontWeight: selected ? FontWeight.w800 : FontWeight.w600,
              color: selected
                  ? scheme.onPrimaryContainer
                  : scheme.onSurfaceVariant,
            ),
          ),
        ),
      ),
    );
  }
}

class _ActivePriorityRuleChip extends StatelessWidget {
  const _ActivePriorityRuleChip({
    super.key,
    required this.index,
    required this.total,
    required this.rule,
    required this.onToggleDir,
    required this.onMoveLeft,
    required this.onMoveRight,
    required this.onRemove,
  });

  final int index;
  final int total;
  final PtiloSortRule rule;
  final VoidCallback onToggleDir;
  final VoidCallback? onMoveLeft;
  final VoidCallback? onMoveRight;
  final VoidCallback onRemove;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 4),
      decoration: BoxDecoration(
        color: scheme.primaryContainer,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Container(
            width: 18,
            height: 18,
            decoration: BoxDecoration(
              color: scheme.primary,
              shape: BoxShape.circle,
            ),
            alignment: Alignment.center,
            child: Text(
              '${index + 1}',
              style: tt.labelSmall?.copyWith(
                color: scheme.onPrimary,
                fontSize: 10,
                fontWeight: FontWeight.w800,
              ),
            ),
          ),
          const SizedBox(width: 5),
          InkWell(
            borderRadius: BorderRadius.circular(8),
            onTap: onToggleDir,
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 3, vertical: 1),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(
                    rule.fieldLabel,
                    style: tt.labelSmall?.copyWith(
                      color: scheme.onPrimaryContainer,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(width: 2),
                  Icon(
                    rule.descending
                        ? Icons.arrow_downward_rounded
                        : Icons.arrow_upward_rounded,
                    size: 13,
                    color: scheme.onPrimaryContainer,
                  ),
                ],
              ),
            ),
          ),
          if (onMoveLeft != null)
            InkWell(
              borderRadius: BorderRadius.circular(999),
              onTap: onMoveLeft,
              child: Padding(
                padding: const EdgeInsets.all(2),
                child: Icon(
                  Icons.chevron_left_rounded,
                  size: 14,
                  color: scheme.onPrimaryContainer,
                ),
              ),
            ),
          if (onMoveRight != null)
            InkWell(
              borderRadius: BorderRadius.circular(999),
              onTap: onMoveRight,
              child: Padding(
                padding: const EdgeInsets.all(2),
                child: Icon(
                  Icons.chevron_right_rounded,
                  size: 14,
                  color: scheme.onPrimaryContainer,
                ),
              ),
            ),
          InkWell(
            borderRadius: BorderRadius.circular(999),
            onTap: onRemove,
            child: Padding(
              padding: const EdgeInsets.all(2),
              child: Icon(
                Icons.close_rounded,
                size: 13,
                color: scheme.onPrimaryContainer.withValues(alpha: 0.85),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _CandidateSortChip extends StatelessWidget {
  const _CandidateSortChip({
    super.key,
    required this.label,
    required this.rankIndex,
    required this.onTap,
  });

  final String label;
  final int rankIndex;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final selected = rankIndex >= 0;
    return Material(
      color: selected ? scheme.secondaryContainer : scheme.surfaceContainerHigh,
      borderRadius: BorderRadius.circular(selected ? 999 : 11),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(
                selected ? Icons.check_rounded : Icons.add_rounded,
                size: 14,
                color: selected
                    ? scheme.onSecondaryContainer
                    : scheme.onSurfaceVariant,
              ),
              const SizedBox(width: 4),
              Text(
                selected ? '#${rankIndex + 1} $label' : label,
                style: Theme.of(context).textTheme.labelSmall?.copyWith(
                  fontWeight: selected ? FontWeight.w700 : FontWeight.w600,
                  color: selected
                      ? scheme.onSecondaryContainer
                      : scheme.onSurface,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _WeightSliderRow extends StatelessWidget {
  const _WeightSliderRow({
    required this.label,
    required this.value,
    required this.max,
    required this.onChanged,
  });

  final String label;
  final double value;
  final double max;
  final ValueChanged<double> onChanged;

  @override
  Widget build(BuildContext context) {
    final tt = Theme.of(context).textTheme;
    return Row(
      children: [
        SizedBox(
          width: 86,
          child: Text(
            '$label × ${value.toStringAsFixed(2)}',
            style: tt.labelSmall,
          ),
        ),
        Expanded(
          child: SliderTheme(
            data: SliderTheme.of(context).copyWith(
              trackHeight: 4,
              thumbShape: const RoundSliderThumbShape(enabledThumbRadius: 7),
              overlayShape: const RoundSliderOverlayShape(overlayRadius: 14),
            ),
            child: Slider(
              value: value.clamp(0, max),
              max: max,
              onChanged: onChanged,
            ),
          ),
        ),
      ],
    );
  }
}
