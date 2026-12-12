import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';

/// 宿主泳道内的 Ptilo 紧凑形态（ADR-0003 / ADR-0011）。
///
/// 泳道宽度从 360pt 起、上限 1400pt，原版三形态侧栏（80/200/228pt）会把内容挤死。
/// 这里换成**顶部可横向滚动的标签条**：
/// - 不画侧栏，标签条本身即导航；
/// - 标签条随泳道宽度自适应，窄时横向滚动、宽时居中铺开；
/// - 内容区不加额外圆角画布，由宿主泳道容器统一接管留白。
class PtiloEmbeddedFrame extends StatelessWidget {
  const PtiloEmbeddedFrame({
    super.key,
    required this.activeTab,
    required this.onTabSelect,
    required this.body,
  });

  final PtiloTab activeTab;
  final ValueChanged<PtiloTab> onTabSelect;
  final Widget body;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Column(
      children: [
        Material(
          color: scheme.surface,
          child: SizedBox(
            height: 48,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
              itemCount: PtiloTab.values.length,
              separatorBuilder: (_, _) => const SizedBox(width: 4),
              itemBuilder: (context, index) {
                final tab = PtiloTab.values[index];
                final selected = tab == activeTab;
                return _PtiloEmbeddedTabChip(
                  tab: tab,
                  selected: selected,
                  onTap: () => onTabSelect(tab),
                );
              },
            ),
          ),
        ),
        VenireDivider(height: 1, thickness: 1, color: scheme.outlineVariant),
        Expanded(child: body),
      ],
    );
  }
}

class _PtiloEmbeddedTabChip extends StatelessWidget {
  const _PtiloEmbeddedTabChip({
    required this.tab,
    required this.selected,
    required this.onTap,
  });

  final PtiloTab tab;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return M3EButton(
      style: M3EButtonStyle.text,
      size: M3EButtonSize.xs,
      isSelected: selected,
      semanticLabel: tab.label,
      onPressed: onTap,
      icon: PtiloVectorIcon(tab.icon, size: 16),
      selectedIcon: PtiloVectorIcon(tab.selectedIcon, size: 16),
      label: Text(tab.label),
      decoration: M3EButtonDecoration(
        tapTargetSize: venireCompactM3ETapTarget,
        backgroundColor: WidgetStatePropertyAll(
          selected ? scheme.secondaryContainer : Colors.transparent,
        ),
        foregroundColor: WidgetStatePropertyAll(
          selected ? scheme.onSecondaryContainer : scheme.onSurfaceVariant,
        ),
      ),
    );
  }
}
