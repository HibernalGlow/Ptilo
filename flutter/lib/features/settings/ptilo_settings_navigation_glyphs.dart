part of 'ptilo_settings_navigation_live_stage.dart';

class _MiniWorkspaceEntryGlyph extends StatelessWidget {
  const _MiniWorkspaceEntryGlyph({
    required this.placement,
    required this.selected,
  });

  final PtiloWorkspaceEntryPlacement placement;
  final bool selected;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final accent = selected ? scheme.primary : scheme.onSurfaceVariant;
    final showHeader = placement.showsHeader;
    final showDock = placement.showsDock;
    return Container(
      width: 20,
      height: 16,
      padding: const EdgeInsets.all(2),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerLowest,
        borderRadius: BorderRadius.circular(4),
        border: Border.all(
          color: selected ? accent : scheme.outlineVariant,
          width: selected ? 1.2 : 0.9,
        ),
      ),
      child: Stack(
        children: [
          if (showHeader)
            Align(alignment: Alignment.topLeft, child: _dot(accent)),
          if (showDock)
            Align(alignment: Alignment.bottomRight, child: _dot(accent)),
        ],
      ),
    );
  }

  Widget _dot(Color accent) => Container(
    width: 5.5,
    height: 5.5,
    decoration: BoxDecoration(
      color: accent.withValues(alpha: selected ? 0.95 : 0.6),
      shape: BoxShape.circle,
    ),
  );
}

class _MiniDockMorphGlyph extends StatelessWidget {
  const _MiniDockMorphGlyph({required this.style, required this.selected});

  final PtiloDockStyle style;
  final bool selected;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final accent = selected ? scheme.primary : scheme.onSurfaceVariant;
    return Container(
      width: 24,
      height: 18,
      padding: const EdgeInsets.all(2),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerLowest,
        borderRadius: BorderRadius.circular(4),
        border: Border.all(
          color: selected ? accent : scheme.outlineVariant,
          width: selected ? 1.2 : 0.9,
        ),
      ),
      child: switch (style) {
        PtiloDockStyle.floatingBottom => Align(
          alignment: Alignment.bottomCenter,
          child: Container(
            width: 14,
            height: 4.5,
            margin: const EdgeInsets.only(bottom: 1),
            decoration: BoxDecoration(
              color: accent.withValues(alpha: selected ? 0.9 : 0.55),
              borderRadius: BorderRadius.circular(999),
            ),
          ),
        ),
        PtiloDockStyle.dockedBottom => Align(
          alignment: Alignment.bottomCenter,
          child: Container(
            width: double.infinity,
            height: 4.5,
            decoration: BoxDecoration(
              color: accent.withValues(alpha: selected ? 0.9 : 0.55),
              borderRadius: BorderRadius.circular(1.5),
            ),
          ),
        ),
        PtiloDockStyle.sideRail => Align(
          alignment: Alignment.centerLeft,
          child: Container(
            width: 5,
            height: double.infinity,
            decoration: BoxDecoration(
              color: accent.withValues(alpha: selected ? 0.9 : 0.55),
              borderRadius: BorderRadius.circular(1.5),
            ),
          ),
        ),
      },
    );
  }
}

class _MiniBubblePlacementGlyph extends StatelessWidget {
  const _MiniBubblePlacementGlyph({
    required this.placement,
    required this.selected,
  });

  final MobileBubblePlacement placement;
  final bool selected;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final accent = selected ? scheme.secondary : scheme.onSurfaceVariant;
    final align = switch (placement) {
      MobileBubblePlacement.inTopBar => Alignment.topRight,
      MobileBubblePlacement.inBottomDock => Alignment.bottomCenter,
      MobileBubblePlacement.floatingAboveDock => Alignment.centerRight,
    };
    return Container(
      width: 20,
      height: 16,
      padding: const EdgeInsets.all(2),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerLowest,
        borderRadius: BorderRadius.circular(4),
        border: Border.all(
          color: selected ? accent : scheme.outlineVariant,
          width: selected ? 1.2 : 0.9,
        ),
      ),
      child: Align(
        alignment: align,
        child: Container(
          width: 5.5,
          height: 5.5,
          decoration: BoxDecoration(
            color: accent.withValues(alpha: selected ? 0.95 : 0.6),
            shape: BoxShape.circle,
          ),
        ),
      ),
    );
  }
}

class _MiniStageStyleGlyph extends StatelessWidget {
  const _MiniStageStyleGlyph({required this.mode, required this.selected});

  final String mode;
  final bool selected;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final accent = selected ? scheme.tertiary : scheme.onSurfaceVariant;
    final fused = mode == 'fused';
    final sidebar = mode == 'sidebar';
    return Container(
      width: 20,
      height: 16,
      padding: EdgeInsets.all(fused ? 1 : (sidebar ? 1.5 : 2.5)),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerLowest,
        borderRadius: BorderRadius.circular(4),
        border: Border.all(
          color: selected ? accent : scheme.outlineVariant,
          width: selected ? 1.2 : 0.9,
        ),
      ),
      child: sidebar
          ? Row(
              children: [
                Container(
                  width: 4.5,
                  height: double.infinity,
                  decoration: BoxDecoration(
                    color: accent.withValues(alpha: selected ? 0.92 : 0.6),
                    borderRadius: BorderRadius.circular(1.5),
                  ),
                ),
                const SizedBox(width: 2),
                Expanded(
                  child: Container(
                    decoration: BoxDecoration(
                      color: accent.withValues(alpha: selected ? 0.28 : 0.14),
                      borderRadius: BorderRadius.circular(2.5),
                      border: Border.all(
                        color: accent.withValues(alpha: selected ? 0.75 : 0.4),
                        width: 0.8,
                      ),
                    ),
                  ),
                ),
              ],
            )
          : Container(
              decoration: BoxDecoration(
                color: accent.withValues(alpha: selected ? 0.45 : 0.25),
                borderRadius: BorderRadius.circular(fused ? 1.5 : 3.5),
                border: Border.all(
                  color: accent.withValues(alpha: selected ? 0.9 : 0.5),
                  width: 0.9,
                ),
              ),
            ),
    );
  }
}
