part of 'ptilo_settings_sections.dart';

/// 1:1 复刻原版 `PtiloExpressiveDialog` 28dp 无边框纯色调弹窗外壳。
class PtiloExpressiveDialogShell extends StatelessWidget {
  const PtiloExpressiveDialogShell({
    super.key,
    required this.title,
    this.subtitle,
    this.badgeText,
    this.leading,
    this.showCloseButton = true,
    this.showHeaderDivider = false,
    this.showFooterDivider = false,
    this.maxWidth = 540,
    this.minHeight = 0,
    required this.child,
    this.footer,
  });

  final String title;
  final String? subtitle;
  final String? badgeText;
  final Widget? leading;
  final bool showCloseButton;
  final bool showHeaderDivider;
  final bool showFooterDivider;
  final double maxWidth;
  final double minHeight;
  final Widget child;
  final Widget? footer;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final energy = Theme.of(context).extension<VenireEnergyTheme>();
    final isEnergy = energy != null;
    final isDark = scheme.brightness == Brightness.dark;
    final energyFamily = VenireEnergyScope.of(context);
    final viewport = MediaQuery.sizeOf(context);
    final effectiveMinHeight =
        minHeight > 0 ? minHeight.clamp(0.0, viewport.height - 96) : 0.0;
    return VenireExpressiveThemeBridge(
      child: Dialog(
        backgroundColor: isEnergy
            ? (isDark ? const Color(0xFF101216) : Colors.white)
            : scheme.surfaceContainerLow,
        surfaceTintColor: Colors.transparent,
        clipBehavior: Clip.antiAlias,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(28),
          side: isEnergy
              ? BorderSide(color: scheme.outlineVariant)
              : BorderSide.none,
        ),
        insetPadding: const EdgeInsets.symmetric(horizontal: 20, vertical: 24),
        child: ConstrainedBox(
          constraints: BoxConstraints(
            maxWidth: maxWidth,
            minHeight: effectiveMinHeight,
            maxHeight: (viewport.height - 48).clamp(480.0, 780.0),
          ),
          child: Column(
            mainAxisSize: effectiveMinHeight > 0
                ? MainAxisSize.max
                : MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (isEnergy)
                Container(
                  height: 2.5,
                  decoration: BoxDecoration(
                    gradient: LinearGradient(
                      colors: [
                        Colors.transparent,
                        energyFamily.topColor,
                        energyFamily.midColor,
                        energyFamily.highlightColor,
                        Colors.transparent,
                      ],
                      stops: const [0.0, 0.18, 0.5, 0.82, 1.0],
                    ),
                  ),
                ),
              Flexible(
                fit: effectiveMinHeight > 0 ? FlexFit.tight : FlexFit.loose,
                child: Padding(
                  padding: EdgeInsets.fromLTRB(
                    22,
                    isEnergy ? 18 : 20,
                    22,
                    18,
                  ),
                  child: Column(
                    mainAxisSize: effectiveMinHeight > 0
                        ? MainAxisSize.max
                        : MainAxisSize.min,
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        crossAxisAlignment: CrossAxisAlignment.center,
                        children: [
                          if (leading != null) ...[
                            leading!,
                            const SizedBox(width: 12),
                          ],
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Wrap(
                                  spacing: 8,
                                  runSpacing: 4,
                                  crossAxisAlignment: WrapCrossAlignment.center,
                                  children: [
                                    Text(
                                      title,
                                      style: Theme.of(context)
                                          .textTheme
                                          .titleLarge
                                          ?.copyWith(
                                            fontWeight: FontWeight.w800,
                                          ),
                                    ),
                                    if (badgeText != null &&
                                        badgeText!.isNotEmpty)
                                      Container(
                                        padding: const EdgeInsets.symmetric(
                                          horizontal: 9,
                                          vertical: 3,
                                        ),
                                        decoration: BoxDecoration(
                                          color: scheme.surfaceContainerHighest,
                                          borderRadius:
                                              BorderRadius.circular(999),
                                        ),
                                        child: Text(
                                          badgeText!,
                                          style: Theme.of(context)
                                              .textTheme
                                              .labelSmall
                                              ?.copyWith(
                                                color: scheme.onSurfaceVariant,
                                                fontWeight: FontWeight.w700,
                                              ),
                                        ),
                                      ),
                                  ],
                                ),
                                if (subtitle != null &&
                                    subtitle!.isNotEmpty) ...[
                                  const SizedBox(height: 3),
                                  Text(
                                    subtitle!,
                                    style: Theme.of(context)
                                        .textTheme
                                        .bodySmall
                                        ?.copyWith(
                                          color: scheme.onSurfaceVariant,
                                        ),
                                  ),
                                ],
                              ],
                            ),
                          ),
                          if (showCloseButton) ...[
                            const SizedBox(width: 8),
                            M3EIconButton(
                              variant: M3EIconButtonVariant.tonal,
                              size: M3EIconButtonSize.sm,
                              shape: M3EIconButtonShapeVariant.round,
                              onPressed: () => Navigator.of(context).pop(),
                              icon: const GlyphIcon(AppGlyphs.close, size: 18),
                              tooltip: t.ptilo.close,
                            ),
                          ],
                        ],
                      ),
                      if (showHeaderDivider) ...[
                        const SizedBox(height: 12),
                        VenireDivider(
                          height: 1,
                          color: scheme.outlineVariant.withValues(alpha: 0.45),
                        ),
                      ],
                      const SizedBox(height: 14),
                      effectiveMinHeight > 0
                          ? Expanded(child: child)
                          : Flexible(child: SingleChildScrollView(child: child)),
                      if (footer != null) ...[
                        if (showFooterDivider) ...[
                          const SizedBox(height: 12),
                          VenireDivider(
                            height: 1,
                            color: scheme.outlineVariant.withValues(alpha: 0.45),
                          ),
                        ],
                        const SizedBox(height: 12),
                        footer!,
                      ],
                    ],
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
