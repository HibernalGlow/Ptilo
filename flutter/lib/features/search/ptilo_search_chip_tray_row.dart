import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 宽屏搜索结果态的整行上下文条：左侧为激活筛选 / 存为预设 / 标签胶囊（从最左侧起排，
/// 不再缩进到搜索框下方），右侧为结果计数标题与尾部操作（快速回顾 / 移交 Rossi），
/// 合并原先分散的三行，减少首屏空白。
class PtiloSearchChipTrayRow extends StatelessWidget {
  const PtiloSearchChipTrayRow({
    super.key,
    required this.chips,
    required this.onRemoveChip,
    required this.resultTitle,
    this.leadingChips = const <Widget>[],
    this.onSavePreset,
    this.onHandoff,
    this.handoffLabel = '',
    this.onQuickReview,
    this.quickReviewLabel = '',
  });

  final List<String> chips;
  final ValueChanged<String> onRemoveChip;
  final String resultTitle;
  final List<Widget> leadingChips;
  final VoidCallback? onSavePreset;

  /// 非空时在结果标题右侧显示「移交给 Rossi」紧凑按钮。
  final VoidCallback? onHandoff;
  final String handoffLabel;

  /// 非空时在结果标题右侧显示「快速回顾」紧凑按钮。
  final VoidCallback? onQuickReview;
  final String quickReviewLabel;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Row(
      crossAxisAlignment: CrossAxisAlignment.center,
      children: [
        Expanded(
          child: Wrap(
            spacing: 6,
            runSpacing: 6,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              ...leadingChips,
              if (onSavePreset != null)
                VenireSelectablePill(
                  key: const ValueKey('ptilo_search_save_preset_chip'),
                  selected: true,
                  icon: Icons.bookmark_add_outlined,
                  label: '存为预设',
                  selectedColor: scheme.primaryContainer,
                  selectedForegroundColor: scheme.onPrimaryContainer,
                  onTap: onSavePreset!,
                ),
              for (final chip in chips)
                VenireSelectablePill(
                  selected: false,
                  label: chip,
                  unselectedColor: scheme.secondaryContainer,
                  unselectedForegroundColor: scheme.onSecondaryContainer,
                  trailing: Icon(
                    Icons.close_rounded,
                    size: 16,
                    color: scheme.onSecondaryContainer,
                  ),
                  onTap: () => onRemoveChip(chip),
                ),
            ],
          ),
        ),
        if (resultTitle.isNotEmpty) ...[
          const SizedBox(width: 12),
          Text(
            resultTitle,
            key: const ValueKey('ptilo_search_results_title'),
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: Theme.of(context).textTheme.titleSmall
                ?.copyWith(fontWeight: FontWeight.w700),
          ),
        ],
        if (onQuickReview != null) ...[
          const SizedBox(width: 6),
          Tooltip(
            message: quickReviewLabel,
            child: FilledButton.tonal(
              key: const ValueKey('ptilo_search_quick_review_btn'),
              style: FilledButton.styleFrom(
                minimumSize: const Size(34, 34),
                padding: const EdgeInsets.symmetric(horizontal: 10),
                tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                visualDensity: VisualDensity.compact,
              ),
              onPressed: onQuickReview,
              child: const Icon(Icons.style_rounded, size: 17),
            ),
          ),
        ],
        if (onHandoff != null) ...[
          const SizedBox(width: 6),
          Tooltip(
            message: handoffLabel,
            child: FilledButton.tonal(
              key: const ValueKey('ptilo_search_handoff_rossi'),
              style: FilledButton.styleFrom(
                minimumSize: const Size(34, 34),
                padding: const EdgeInsets.symmetric(horizontal: 10),
                tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                visualDensity: VisualDensity.compact,
              ),
              onPressed: onHandoff,
              child: const Icon(Icons.collections_bookmark_outlined, size: 17),
            ),
          ),
        ],
      ],
    );
  }
}

/// 紧凑布局下单独一行的结果标题，右侧可选「快速回顾」「移交给 Rossi」紧凑图标按钮。
class PtiloSearchResultsTitleRow extends StatelessWidget {
  const PtiloSearchResultsTitleRow({
    super.key,
    required this.title,
    this.onHandoff,
    this.handoffLabel = '',
    this.onQuickReview,
    this.quickReviewLabel = '',
  });

  final String title;
  final VoidCallback? onHandoff;
  final String handoffLabel;
  final VoidCallback? onQuickReview;
  final String quickReviewLabel;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Expanded(
          child: Text(
            title,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: Theme.of(context).textTheme.titleSmall
                ?.copyWith(fontWeight: FontWeight.w700),
          ),
        ),
        if (onQuickReview != null) ...[
          Tooltip(
            message: quickReviewLabel,
            child: FilledButton.tonal(
              key: const ValueKey('ptilo_search_quick_review_btn'),
              style: FilledButton.styleFrom(
                minimumSize: const Size(34, 34),
                padding: const EdgeInsets.symmetric(horizontal: 10),
                tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                visualDensity: VisualDensity.compact,
              ),
              onPressed: onQuickReview,
              child: const Icon(Icons.style_rounded, size: 17),
            ),
          ),
          if (onHandoff != null) const SizedBox(width: 6),
        ],
        if (onHandoff != null)
          Tooltip(
            message: handoffLabel,
            child: FilledButton.tonal(
              key: const ValueKey('ptilo_search_handoff_rossi'),
              style: FilledButton.styleFrom(
                minimumSize: const Size(34, 34),
                padding: const EdgeInsets.symmetric(horizontal: 10),
                tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                visualDensity: VisualDensity.compact,
              ),
              onPressed: onHandoff,
              child: const Icon(Icons.collections_bookmark_outlined, size: 17),
            ),
          ),
      ],
    );
  }
}
