part of 'ptilo_direct_test_pane.dart';

class _TunerTierChip extends StatelessWidget {
  const _TunerTierChip({required this.label});

  final String label;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return Material(
      color: scheme.secondaryContainer,
      borderRadius: BorderRadius.circular(999),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
        child: Text(
          label,
          style: textTheme.labelMedium?.copyWith(
            color: scheme.onSecondaryContainer,
            fontWeight: FontWeight.w600,
          ),
        ),
      ),
    );
  }
}

class _DirectTestCheckboxRow extends StatelessWidget {
  const _DirectTestCheckboxRow({
    super.key,
    required this.checked,
    required this.enabled,
    required this.title,
    required this.description,
    required this.onChanged,
  });

  final bool checked;
  final bool enabled;
  final String title;
  final String description;
  final ValueChanged<bool> onChanged;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return InkWell(
      borderRadius: BorderRadius.circular(16),
      onTap: enabled ? () => onChanged(!checked) : null,
      child: ConstrainedBox(
        constraints: const BoxConstraints(minHeight: 64),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
          child: Row(
            children: [
              VenireCheckbox(
                value: checked,
                onChanged: enabled ? (v) => onChanged(v ?? false) : null,
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(title, style: textTheme.bodyLarge),
                    const SizedBox(height: 2),
                    Text(
                      description,
                      style: textTheme.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _DirectStepView {
  const _DirectStepView({
    required this.statusLabel,
    required this.label,
    this.detail,
    this.isError = false,
  });

  final String statusLabel;
  final String label;
  final String? detail;
  final bool isError;
}

class _DirectTargetReportView {
  const _DirectTargetReportView({
    required this.title,
    required this.statusLabel,
    required this.subtitle,
    required this.steps,
  });

  final String title;
  final String statusLabel;
  final String subtitle;
  final List<_DirectStepView> steps;
}

class _DirectTargetResultCard extends StatefulWidget {
  const _DirectTargetResultCard({required this.report});

  final _DirectTargetReportView report;

  @override
  State<_DirectTargetResultCard> createState() =>
      _DirectTargetResultCardState();
}

class _DirectTargetResultCardState extends State<_DirectTargetResultCard> {
  bool _expanded = true;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final report = widget.report;
    return Material(
      color: scheme.surfaceContainerHigh,
      borderRadius: BorderRadius.circular(28),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            InkWell(
              borderRadius: BorderRadius.circular(14),
              onTap: () => setState(() => _expanded = !_expanded),
              child: Padding(
                padding: const EdgeInsets.symmetric(vertical: 4),
                child: Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(report.title, style: textTheme.titleMedium),
                          const SizedBox(height: 2),
                          Text(
                            report.statusLabel,
                            style: textTheme.labelLarge?.copyWith(
                              color: report.statusLabel == t.ptilo.failed
                                  ? scheme.error
                                  : scheme.primary,
                            ),
                          ),
                        ],
                      ),
                    ),
                    VenireAutoGlyphIcon.fromIconData(
                      _expanded
                          ? Icons.keyboard_arrow_up_rounded
                          : Icons.keyboard_arrow_down_rounded,
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(height: 4),
            Text(
              report.subtitle,
              style: textTheme.bodySmall?.copyWith(
                color: scheme.onSurfaceVariant,
              ),
            ),
            if (_expanded) ...[
              const SizedBox(height: 8),
              for (final step in report.steps) ...[
                Text(
                  '${step.statusLabel} · ${step.label}',
                  style: textTheme.labelLarge?.copyWith(
                    color: step.isError ? scheme.error : scheme.onSurface,
                  ),
                ),
                if (step.detail != null) ...[
                  const SizedBox(height: 2),
                  SelectableText(step.detail!, style: textTheme.bodyMedium),
                ],
                const SizedBox(height: 6),
              ],
            ],
          ],
        ),
      ),
    );
  }
}
