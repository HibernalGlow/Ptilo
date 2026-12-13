import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_widget_board/venire_widget_board.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';

export 'package:ptilo_flutter/features/me/ptilo_me_content_widgets.dart';
export 'package:ptilo_flutter/features/me/ptilo_me_control_widgets.dart';

/// 「我的」小组件卡片外框适配器：直接委托给 Venire 公共 [VenireWidgetCardShell]。
class PtiloMeWidgetCardShell extends StatelessWidget {
  const PtiloMeWidgetCardShell({
    super.key,
    required this.scope,
    required this.icon,
    required this.title,
    this.subtitle,
    this.badgeText,
    required this.accentRole,
    this.iconShape = M3EShapeKind.cookie7Sided,
    this.onCardTap,
    this.onOpenFullView,
    this.editControls,
    required this.child,
  });

  final VenireWidgetScope scope;
  final IconData icon;
  final String title;
  final String? subtitle;
  final String? badgeText;
  final WidgetAccentRole accentRole;
  final M3EShapeKind iconShape;
  final VoidCallback? onCardTap;
  final VoidCallback? onOpenFullView;
  final Widget? editControls;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return VenireWidgetCardShell(
      cardKey: ValueKey('me_widget_${scope.id}'),
      icon: icon,
      title: title,
      subtitle: subtitle,
      badgeText: badgeText,
      accentRole: accentRole,
      iconShape: iconShape,
      surfaceStyle: scope.surfaceStyle,
      chromeMode: scope.chromeMode,
      shapeToken: scope.shapeToken,
      seedKey: scope.id,
      isEditing: scope.isEditing,
      onCardTap: onCardTap,
      onOpenFullView: onOpenFullView,
      openFullViewTooltip: t.ptilo.expand_full_page,
      editControls: editControls,
      badgeUsesAccent: false,
      hideBadgeWhenEditing: true,
      expandBody: true,
      useCardLayoutScope: true,
      child: child,
    );
  }
}

class MeCountPill extends StatelessWidget {
  const MeCountPill({
    super.key,
    required this.icon,
    required this.label,
    required this.count,
    required this.bg,
    required this.fg,
    required this.onTap,
  });

  final IconData icon;
  final String label;
  final int count;
  final Color bg;
  final Color fg;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return M3ECard(
      variant: M3ECardVariant.filled,
      color: bg,
      borderRadius: BorderRadius.circular(14),
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
      elevation: 0,
      onPressed: onTap,
      child: Row(
        children: [
          VenireAutoGlyphIcon.fromIconData(icon, size: 16, color: fg),
          const SizedBox(width: 6),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(
                  '$count',
                  style: Theme.of(context).textTheme.titleSmall
                      ?.copyWith(color: fg, fontWeight: FontWeight.w800),
                ),
                Text(
                  label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelSmall
                      ?.copyWith(color: fg.withValues(alpha: 0.85)),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class MeSelectablePill extends StatelessWidget {
  const MeSelectablePill({
    super.key,
    required this.text,
    required this.selected,
    required this.onTap,
    this.leadingDotColor,
  });

  final String text;
  final bool selected;
  final VoidCallback onTap;
  final Color? leadingDotColor;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return FilledButton.tonal(
      onPressed: onTap,
      style: FilledButton.styleFrom(
        visualDensity: VisualDensity.standard,
        tapTargetSize: MaterialTapTargetSize.shrinkWrap,
        minimumSize: const Size(0, kPtiloCompactConnectedTabHeight),
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 0),
        backgroundColor: selected
            ? scheme.primaryContainer
            : scheme.surfaceContainerHigh,
        foregroundColor: selected
            ? scheme.onPrimaryContainer
            : scheme.onSurfaceVariant,
        shape: StadiumBorder(
          side: selected
              ? BorderSide(color: scheme.primary, width: 1.0)
              : BorderSide.none,
        ),
      ),
      child: Row(
        mainAxisAlignment: leadingDotColor != null
            ? MainAxisAlignment.start
            : MainAxisAlignment.center,
        mainAxisSize: MainAxisSize.min,
        children: [
          if (leadingDotColor != null) ...[
            Container(
              width: 10,
              height: 10,
              decoration: BoxDecoration(
                color: leadingDotColor,
                shape: BoxShape.circle,
              ),
            ),
            const SizedBox(width: 6),
          ],
          Flexible(
            child: Text(
              text,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: Theme.of(context).textTheme.labelMedium?.copyWith(
                color: selected
                    ? scheme.onPrimaryContainer
                    : scheme.onSurfaceVariant,
                fontWeight: selected ? FontWeight.w700 : FontWeight.w500,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class MeMiniToggle extends StatelessWidget {
  const MeMiniToggle({
    super.key,
    required this.label,
    required this.checked,
    required this.onToggle,
  });

  final String label;
  final bool checked;
  final ValueChanged<bool> onToggle;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Material(
      type: MaterialType.transparency,
      child: ListTile(
        dense: true,
        minTileHeight: 36,
        minVerticalPadding: 0,
        contentPadding: const EdgeInsets.symmetric(horizontal: 10),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
        tileColor: checked
            ? scheme.primaryContainer.withValues(alpha: 0.55)
            : scheme.surfaceContainerHigh,
        onTap: () => onToggle(!checked),
        // A resized card can be narrower than the switch's natural width.
        // Lay both out in the title slot so the switch cannot consume it.
        title: LayoutBuilder(
          builder: (context, constraints) => Row(
            children: [
              Expanded(
                child: Text(
                  label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelSmall
                      ?.copyWith(fontWeight: FontWeight.w600),
                ),
              ),
              ConstrainedBox(
                constraints: BoxConstraints(maxWidth: constraints.maxWidth / 2),
                child: SizedBox(
                  height: 36,
                  child: FittedBox(
                    fit: BoxFit.scaleDown,
                    alignment: AlignmentDirectional.centerEnd,
                    child: VenireSwitch(
                      value: checked,
                      onChanged: onToggle,
                      semanticLabel: label,
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class MeTinyBadge extends StatelessWidget {
  const MeTinyBadge(this.text, this.bg, this.fg, {super.key});

  final String text;
  final Color bg;
  final Color fg;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(999),
      ),
      alignment: Alignment.center,
      child: Text(
        text,
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
        style: Theme.of(context).textTheme.labelSmall
            ?.copyWith(color: fg, fontWeight: FontWeight.w600),
      ),
    );
  }
}

/// 收藏库分段胶囊按钮（复用 `VenireSelectablePill` 自动继承形变与弹性按压）。
class PtiloLibTabPill extends StatelessWidget {
  const PtiloLibTabPill({
    super.key,
    this.pillKey,
    required this.label,
    required this.icon,
    required this.selected,
    required this.onTap,
  });

  final Key? pillKey;
  final String label;
  final IconData icon;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return VenireSelectablePill(
      key: pillKey,
      selected: selected,
      label: label,
      icon: icon,
      onTap: onTap,
      minHeight: kPtiloConnectedTabHeight,
      selectedColor: scheme.primaryContainer,
      selectedForegroundColor: scheme.onPrimaryContainer,
    );
  }
}

/// Expressive 居中空状态卡片（1:1 复刻 CMP `ExpressiveEmptyCard`）。
class PtiloExpressiveEmptyCard extends StatelessWidget {
  const PtiloExpressiveEmptyCard({
    super.key,
    required this.title,
    required this.subtitle,
    this.actionLabel,
    this.onAction,
    this.icon = Icons.refresh_rounded,
    this.iconBackgroundColor,
    this.iconForegroundColor,
  });

  final String title;
  final String subtitle;
  final String? actionLabel;
  final VoidCallback? onAction;
  final IconData icon;
  final Color? iconBackgroundColor;
  final Color? iconForegroundColor;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return Center(
      child: Padding(
        padding: const EdgeInsets.symmetric(vertical: 40),
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 340),
          child: Material(
            color: scheme.surfaceContainerLow,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(24),
            ),
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 28),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  M3EShapeContainer(
                    kind: M3EShapeKind.clover4Leaf,
                    width: 48,
                    height: 48,
                    color: iconBackgroundColor ?? scheme.secondaryContainer,
                    child: VenireAutoGlyphIcon.fromIconData(icon, color: iconForegroundColor ?? scheme.onSecondaryContainer),
                  ),
                  const SizedBox(height: 14),
                  Text(
                    title,
                    textAlign: TextAlign.center,
                    style: textTheme.titleMedium?.copyWith(
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  const SizedBox(height: 6),
                  Text(
                    subtitle,
                    textAlign: TextAlign.center,
                    style: textTheme.bodySmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                  if (actionLabel != null && onAction != null) ...[
                    const SizedBox(height: 14),
                    FilledButton(
                      onPressed: onAction,
                      style: FilledButton.styleFrom(
                        shape: const StadiumBorder(),
                      ),
                      child: Text(actionLabel!),
                    ),
                  ],
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

/// 本地镜像紧凑双行控制条（1:1 复刻 CMP `PtiloMirrorControlBar`）。
class PtiloMirrorControlBar extends StatelessWidget {
  const PtiloMirrorControlBar({
    super.key,
    required this.local,
    required this.status,
    required this.lastSync,
    required this.onSwitch,
    required this.busy,
    required this.restrictIndex,
    required this.onRestrictChanged,
    required this.totalCount,
    required this.matchedCount,
    required this.sortValue,
    required this.onToggleSort,
    required this.searchController,
    required this.onSearchChanged,
    required this.onRefresh,
    required this.onClearFilters,
    this.showRestrict = true,
    this.siteLabel,
  });

  final int restrictIndex;
  final bool local;
  final bool busy;
  final String status;
  final String? lastSync;
  final VoidCallback? onSwitch;
  final ValueChanged<int> onRestrictChanged;
  final int totalCount;
  final int matchedCount;
  final String sortValue;
  final ValueChanged<String> onToggleSort;
  final TextEditingController searchController;
  final ValueChanged<String> onSearchChanged;
  final VoidCallback onRefresh;
  final VoidCallback onClearFilters;
  final bool showRestrict;
  final String? siteLabel;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final compact = VenireViewportScope.widthOf(context) < 520;
    final s = siteStrings(context);
    final destination = local ? s.mirrorCloud : s.mirrorLocal;
    final summary = Text(
      showRestrict ? status : s.mirrorSiteCount(site:siteLabel ?? '',count:matchedCount,total:totalCount),
      key:const ValueKey('ptilo_mirror_status'),
      maxLines:2,overflow:TextOverflow.ellipsis,
      style:textTheme.labelMedium?.copyWith(color:scheme.onSurfaceVariant),
    );

    return Material(
      key: const ValueKey('ptilo_mirror_control_bar'),
      color: scheme.surfaceContainerLow,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18)),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                if (showRestrict) ...[
                  ConnectedButtonGroup.singleSelect<int>(
                    size: ConnectedButtonSize.xs,
                    height: kPtiloCompactConnectedTabHeight,
                    selected: restrictIndex,
                    options: [
                      ConnectedButtonOption<int>(
                        value: 0,
                        label: Text(compact ? s.mirrorPublic : t.ptilo.public_bookmark),
                      ),
                      ConnectedButtonOption<int>(
                        value: 1,
                        key:const ValueKey('ptilo_mirror_private'),
                        label: Text(compact ? s.mirrorSecret : s.mirrorPrivate),
                      ),
                    ],
                    onChanged: onRestrictChanged,
                  ),
                  const SizedBox(width: 8),
                ],
                if(compact && showRestrict) const Spacer() else Expanded(child:summary),
                if (showRestrict && onSwitch != null && compact)
                  IconButton(
                    key:const ValueKey('ptilo_mirror_switch'),
                    onPressed:onSwitch,
                    tooltip:s.mirrorSwitch(mode:destination),
                    icon:Icon(local ? Icons.cloud_outlined : Icons.bookmarks_outlined,size:18),
                  )
                else if (showRestrict && onSwitch != null)
                  TextButton(
                    key:const ValueKey('ptilo_mirror_switch'),
                    onPressed: onSwitch,
                    style: TextButton.styleFrom(
                      visualDensity: VisualDensity.compact,
                      padding: const EdgeInsets.symmetric(horizontal: 8),
                    ),
                    child: Text(
                      destination,
                      style: textTheme.labelMedium?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                IconButton.filledTonal(
                  key:const ValueKey('ptilo_mirror_refresh'),
                  onPressed: busy ? null : onRefresh,
                  icon: const GlyphIcon(AppGlyphs.refresh, size: 16),
                  tooltip: local ? s.mirrorFullRefresh : t.ptilo.refresh,
                  constraints: const BoxConstraints.tightFor(
                    width: 30,
                    height: 30,
                  ),
                  padding: EdgeInsets.zero,
                ),
              ],
            ),
            if(compact && showRestrict) summary,
            if(lastSync != null && local && !busy) Text(lastSync!,style:textTheme.labelSmall?.copyWith(color:scheme.onSurfaceVariant)),
            if (busy) const LinearProgressIndicator(key: ValueKey('ptilo_mirror_progress'),minHeight:2),
            const SizedBox(height: 8),
            Row(
              children: [
                Expanded(
                  child: TextField(
                    key:const ValueKey('ptilo_mirror_search'),
                    controller: searchController,
                    onChanged: onSearchChanged,
                    decoration: InputDecoration(
                      isDense: true,
                      filled: true,
                      fillColor: scheme.surfaceContainerHigh,
                      prefixIcon: const GlyphIcon(AppGlyphs.search, size: 18),
                      hintText: s.mirrorHint,
                      contentPadding: const EdgeInsets.symmetric(
                        horizontal: 12,
                        vertical: 8,
                      ),
                    ),
                  ),
                ),
                const SizedBox(width: 6),
                OutlinedButton(
                  onPressed: () => onToggleSort(
                    sortValue == 'recent' ? 'oldest' : 'recent',
                  ),
                  style: OutlinedButton.styleFrom(
                    visualDensity: VisualDensity.compact,
                    shape: const StadiumBorder(),
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 8,
                    ),
                  ),
                  child: Text(sortValue == 'recent' ? s.mirrorNewest : s.mirrorOldest),
                ),
                const SizedBox(width: 6),
                FilledButton.tonalIcon(
                  onPressed: onClearFilters,
                  style: FilledButton.styleFrom(
                    visualDensity: VisualDensity.compact,
                    shape: const StadiumBorder(),
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 8,
                    ),
                  ),
                  icon: const GlyphIcon(AppGlyphs.sliders, size: 15),
                  label: Text(t.ptilo.all),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class PtiloStatsMetricTile extends StatelessWidget {
  const PtiloStatsMetricTile({
    super.key,
    required this.icon,
    required this.title,
    required this.value,
    required this.caption,
    required this.accentBg,
    required this.accentFg,
  });

  final IconData icon;
  final String title;
  final String value;
  final String caption;
  final Color accentBg;
  final Color accentFg;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return Material(
      color: scheme.surfaceContainerLow,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            Row(
              children: [
                M3EShapeContainer(
                  kind: M3EShapeKind.cookie7Sided,
                  width: 28,
                  height: 28,
                  color: accentBg,
                  child: VenireAutoGlyphIcon.fromIconData(icon, size: 15, color: accentFg),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    title,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: textTheme.labelLarge?.copyWith(fontWeight: FontWeight.w700),
                  ),
                ),
              ],
            ),
            Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  value,
                  style: textTheme.headlineSmall?.copyWith(
                    fontWeight: FontWeight.w800,
                    color: scheme.primary,
                  ),
                ),
                Text(
                  caption,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: textTheme.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class PtiloTrendLinePainter extends CustomPainter {
  const PtiloTrendLinePainter({required this.color, required this.gridColor});

  final Color color;
  final Color gridColor;

  @override
  void paint(Canvas canvas, Size size) {
    final gridPaint = Paint()..color = gridColor..strokeWidth = 1;
    for (var i = 1; i <= 3; i++) {
      final y = size.height * i / 4;
      canvas.drawLine(Offset(0, y), Offset(size.width, y), gridPaint);
    }
    final linePaint = Paint()
      ..color = color
      ..strokeWidth = 2.2
      ..style = PaintingStyle.stroke;
    final yBase = size.height * 0.78;
    canvas.drawLine(Offset(0, yBase), Offset(size.width, yBase), linePaint);
  }

  @override
  bool shouldRepaint(covariant PtiloTrendLinePainter oldDelegate) =>
      oldDelegate.color != color || oldDelegate.gridColor != gridColor;
}

class PtiloDownloadMetricCard extends StatelessWidget {
  const PtiloDownloadMetricCard({
    super.key,
    required this.label,
    required this.value,
    required this.bg,
    required this.fg,
    required this.selected,
    required this.onTap,
  });

  final String label;
  final int value;
  final Color bg;
  final Color fg;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return VenireInteractiveSurface(
      onTap: onTap,
      radius: 18,
      pressedRadius: 12,
      color: bg,
      side: selected ? BorderSide(color: fg, width: 1.5) : BorderSide.none,
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(label, style: textTheme.labelMedium?.copyWith(color: fg)),
          const SizedBox(height: 2),
          Text(
            '$value',
            style: textTheme.headlineSmall?.copyWith(
              color: fg,
              fontWeight: FontWeight.w800,
            ),
          ),
        ],
      ),
    );
  }
}
