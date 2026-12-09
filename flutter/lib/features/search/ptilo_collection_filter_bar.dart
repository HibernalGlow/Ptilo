import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/dialogs/ptilo_unified_collection_filter_sheet.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 统一的集合筛选触发按钮：点击唤出共享搜索筛选全部能力的 `showPtiloCollectionFilterSheet`。
class PtiloCollectionFilterButton extends StatelessWidget {
  const PtiloCollectionFilterButton({
    super.key,
    required this.controller,
    required this.scopeKey,
    this.title,
    this.subtitle,
    this.totalCount,
    this.compact = false,
    this.label = '筛选',
    this.onChanged,
  });

  final PtiloWorkspaceController controller;
  final String scopeKey;
  final String? title;
  final String? subtitle;
  final int? totalCount;
  final bool compact;
  final String label;
  final VoidCallback? onChanged;

  void _openSheet(BuildContext context) {
    final current = controller.collectionFilterFor(scopeKey);
    showPtiloCollectionFilterSheet(
      context,
      initialFilter: current,
      title: title,
      subtitle: subtitle,
      totalCount: totalCount,
      onApply: (next) {
        controller.setCollectionFilter(scopeKey, next);
        onChanged?.call();
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final activeCount = controller.collectionFilterFor(scopeKey).activeCount;
    final active = activeCount > 0;
    final text = active ? '$label ($activeCount)' : label;

    if (compact) {
      return Tooltip(
        message: text,
        child: Badge(
          isLabelVisible: active,
          label: Text('$activeCount'),
          child: IconButton.filledTonal(
            key: ValueKey('ptilo_collection_filter_btn_$scopeKey'),
            style: active
                ? IconButton.styleFrom(
                    backgroundColor: scheme.primaryContainer,
                    foregroundColor: scheme.onPrimaryContainer,
                  )
                : null,
            onPressed: () => _openSheet(context),
            icon: const Icon(Icons.tune_rounded, size: 18),
          ),
        ),
      );
    }

    return VenireSelectablePill(
      key: ValueKey('ptilo_collection_filter_btn_$scopeKey'),
      selected: active,
      icon: Icons.tune_rounded,
      label: text,
      selectedColor: scheme.primaryContainer,
      selectedForegroundColor: scheme.onPrimaryContainer,
      onTap: () => _openSheet(context),
    );
  }
}

/// 展示指定局部集合当前激活的全部筛选维度胶囊，支持单项点叉清除与一键重置。
class PtiloCollectionActiveFilterChips extends StatelessWidget {
  const PtiloCollectionActiveFilterChips({
    super.key,
    required this.controller,
    required this.scopeKey,
    this.title,
    this.totalCount,
    this.filteredCount,
    this.onChanged,
  });

  final PtiloWorkspaceController controller;
  final String scopeKey;
  final String? title;
  final int? totalCount;
  final int? filteredCount;
  final VoidCallback? onChanged;

  @override
  Widget build(BuildContext context) {
    final filter = controller.collectionFilterFor(scopeKey);
    final chips = filter.summaryChips;
    if (chips.isEmpty) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;

    return Wrap(
      spacing: 6,
      runSpacing: 6,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        if (filteredCount != null && totalCount != null)
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
            decoration: BoxDecoration(
              color: scheme.secondaryContainer,
              borderRadius: BorderRadius.circular(999),
            ),
            child: Text(
              '$filteredCount / $totalCount',
              style: Theme.of(context).textTheme.labelSmall?.copyWith(
                color: scheme.onSecondaryContainer,
                fontWeight: FontWeight.w700,
              ),
            ),
          ),
        for (final (dimKey, label) in chips)
          VenireSelectablePill(
            key: ValueKey('ptilo_collection_chip_${scopeKey}_$dimKey'),
            selected: true,
            label: label,
            selectedColor: scheme.primaryContainer,
            selectedForegroundColor: scheme.onPrimaryContainer,
            trailing: Icon(
              Icons.close_rounded,
              size: 14,
              color: scheme.onPrimaryContainer,
            ),
            onTap: () {
              controller.updateCollectionFilter(
                scopeKey,
                (f) => f.clearDimension(dimKey),
              );
              onChanged?.call();
            },
          ),
        VenireSelectablePill(
          key: ValueKey('ptilo_collection_reset_$scopeKey'),
          selected: false,
          icon: Icons.restart_alt_rounded,
          label: t.ptilo.reset,
          onTap: () {
            controller.clearCollectionFilter(scopeKey);
            onChanged?.call();
          },
        ),
      ],
    );
  }
}
