import 'package:flutter/material.dart';
import 'expressive_motion.dart';

class ExpressiveNavItem {
  const ExpressiveNavItem({
    required this.label,
    required this.icon,
    required this.selectedIcon,
  });

  final String label;
  final IconData icon;
  final IconData selectedIcon;
}

/// 统一自适应外壳：
/// - 宽屏（桌面/平板 >= 720dp）：左侧 MD3E NavigationRail
/// - 窄屏（移动 < 720dp，兼容 360dp 基线）：底部悬浮胶囊坞
class ExpressiveShell extends StatelessWidget {
  const ExpressiveShell({
    super.key,
    required this.items,
    required this.selectedIndex,
    required this.onSelect,
    required this.body,
    this.trailingAction,
  });

  final List<ExpressiveNavItem> items;
  final int selectedIndex;
  final ValueChanged<int> onSelect;
  final Widget body;
  final Widget? trailingAction;

  static const double desktopBreakpoint = 720.0;

  @override
  Widget build(BuildContext context) {
    final width = MediaQuery.sizeOf(context).width;
    final isWide = width >= desktopBreakpoint;
    final scheme = Theme.of(context).colorScheme;

    if (isWide) {
      return Scaffold(
        body: SafeArea(
          child: Row(
            children: [
              NavigationRail(
                selectedIndex: selectedIndex,
                onDestinationSelected: onSelect,
                labelType: NavigationRailLabelType.all,
                backgroundColor: scheme.surfaceContainerLowest,
                indicatorColor: scheme.secondaryContainer,
                leading: Padding(
                  padding: const EdgeInsets.symmetric(vertical: 12),
                  child: CircleAvatar(
                    radius: 20,
                    backgroundColor: scheme.primaryContainer,
                    child: Icon(Icons.auto_awesome, color: scheme.onPrimaryContainer),
                  ),
                ),
                trailing: trailingAction != null
                    ? Expanded(
                        child: Align(
                          alignment: Alignment.bottomCenter,
                          child: Padding(
                            padding: const EdgeInsets.only(bottom: 16),
                            child: trailingAction,
                          ),
                        ),
                      )
                    : null,
                destinations: [
                  for (final item in items)
                    NavigationRailDestination(
                      icon: Icon(item.icon),
                      selectedIcon: Icon(item.selectedIcon),
                      label: Text(item.label, overflow: TextOverflow.ellipsis),
                    ),
                ],
              ),
              VerticalDivider(width: 1, color: scheme.outlineVariant.withValues(alpha: 0.4)),
              Expanded(child: body),
            ],
          ),
        ),
      );
    }

    return Scaffold(
      body: SafeArea(
        bottom: false,
        child: Stack(
          children: [
            Positioned.fill(
              child: Padding(
                padding: const EdgeInsets.only(bottom: 84),
                child: body,
              ),
            ),
            Positioned(
              left: 16,
              right: 16,
              bottom: 14 + MediaQuery.paddingOf(context).bottom,
              child: _FloatingExpressiveDock(
                items: items,
                selectedIndex: selectedIndex,
                onSelect: onSelect,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _FloatingExpressiveDock extends StatelessWidget {
  const _FloatingExpressiveDock({
    required this.items,
    required this.selectedIndex,
    required this.onSelect,
  });

  final List<ExpressiveNavItem> items;
  final int selectedIndex;
  final ValueChanged<int> onSelect;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Material(
      elevation: 3,
      color: scheme.surfaceContainerHigh,
      borderRadius: BorderRadius.circular(32),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 6),
        child: Row(
          mainAxisAlignment: MainAxisAlignment.spaceAround,
          children: [
            for (var i = 0; i < items.length; i++)
              Expanded(
                child: ExpressiveTap(
                  borderRadius: BorderRadius.circular(24),
                  onTap: () => onSelect(i),
                  child: AnimatedContainer(
                    duration: PtiloExpressiveMotion.standardDuration,
                    curve: PtiloExpressiveMotion.standardCurve,
                    padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 8),
                    decoration: BoxDecoration(
                      color: i == selectedIndex ? scheme.secondaryContainer : Colors.transparent,
                      borderRadius: BorderRadius.circular(24),
                    ),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Icon(
                          i == selectedIndex ? items[i].selectedIcon : items[i].icon,
                          size: 20,
                          color: i == selectedIndex
                              ? scheme.onSecondaryContainer
                              : scheme.onSurfaceVariant,
                        ),
                        const SizedBox(height: 2),
                        Text(
                          items[i].label,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: Theme.of(context).textTheme.labelSmall?.copyWith(
                                fontWeight: i == selectedIndex ? FontWeight.w700 : FontWeight.w500,
                                color: i == selectedIndex
                                    ? scheme.onSecondaryContainer
                                    : scheme.onSurfaceVariant,
                              ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}
