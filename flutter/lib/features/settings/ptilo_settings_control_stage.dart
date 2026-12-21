import 'package:flutter/material.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

import 'ptilo_settings_l10n.dart';

typedef PtiloStagePanel = ({
  String id,
  IconData icon,
  String title,
  String value,
  Widget child,
});

/// Visual live-preview stage for settings sections.
///
/// Renders every panel directly as an always-visible Expressive Bento card
/// connected to the live preview stage — never behind a collapsed chevron or
/// bottom drawer.
class PtiloSettingsControlStage extends StatefulWidget {
  const PtiloSettingsControlStage({
    super.key,
    required this.name,
    required this.panels,
    this.preview,
    this.actions = const {},
    this.inline = const {},
    this.expandInline = false,
  });

  final String name;
  final List<PtiloStagePanel> panels;
  final Widget? preview;

  /// Compact always-visible interactive controls placed inside each Bento card.
  final Map<String, Widget> actions;

  /// Panel IDs whose [PtiloStagePanel.child] should render directly inside the
  /// Bento card slot (self-framed) instead of using the standard Bento chrome.
  final Set<String> inline;

  /// When true, panels that are not in [inline] also render their full
  /// [PtiloStagePanel.child] directly below the stage in natural flow (always
  /// visible, zero expand/collapse drawers).
  final bool expandInline;

  @override
  State<PtiloSettingsControlStage> createState() =>
      _PtiloSettingsControlStageState();
}

class _PtiloSettingsControlStageState extends State<PtiloSettingsControlStage> {
  final Map<String, GlobalKey> _sectionKeys = {};

  GlobalKey _keyFor(String id) =>
      _sectionKeys.putIfAbsent(id, () => GlobalKey());

  @override
  void initState() {
    super.initState();
    venireSettingSectionJumpRequest.addListener(_jump);
  }

  @override
  void dispose() {
    venireSettingSectionJumpRequest.removeListener(_jump);
    super.dispose();
  }

  void _jump() {
    final request = venireSettingSectionJumpRequest.value;
    if (request?.pageId != widget.name) return;
    final id = request!.sectionId;
    if (!widget.panels.any((p) => p.id == id)) return;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      final target = _sectionKeys[id]?.currentContext;
      if (target != null) Scrollable.ensureVisible(target, alignment: 0.06);
    });
  }

  Widget _buildBentoBody(BuildContext context, PtiloStagePanel panel) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final controls = widget.actions[panel.id];
    final hasValue = panel.value.trim().isNotEmpty;
    return Padding(
      padding: const EdgeInsets.only(top: 6),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 6,
        children: [
          if (hasValue)
            Align(
              alignment: Alignment.centerLeft,
              child: Container(
                padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
                decoration: BoxDecoration(
                  color: scheme.secondaryContainer.withValues(alpha: 0.72),
                  borderRadius: BorderRadius.circular(999),
                ),
                child: Text(
                  panel.value,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: tt.labelSmall?.copyWith(
                    color: scheme.onSecondaryContainer,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ),
            ),
          if (controls != null) controls else panel.child,
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final name = widget.name;
    final panels = widget.panels;
    final preview = widget.preview;
    final s = ptiloSettingTranslations(context).ptilo;
    final extraSections = widget.expandInline
        ? [
            for (final panel in panels)
              if (!widget.inline.contains(panel.id) &&
                  widget.actions.containsKey(panel.id))
                panel,
          ]
        : const <PtiloStagePanel>[];

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: 12,
      children: [
        VenireSettingsLivePreview(
          key: ValueKey('${name}_live_preview'),
          overflow: VenireLivePreviewOverflow.callout,
          calloutCardWidth: 288,
          minStageWidth: 320,
          strings: VenireLivePreviewStrings(
            show: s.enabled,
            hidden: s.not_enabled,
            close: s.close,
            modeCallout: s.settings_callout,
            modeCanvas: s.settings_canvas,
            modeList: s.settings_list,
            layerBreakdown: s.settings_layers,
            resetView: s.stage_reset,
            shuffleShapes: s.settings_shuffle,
            editLayout: s.settings_edit_layout,
            doneLayout: s.finish_layout,
            resetLayout: s.restore_defaults,
            stageWidgetTitle: s.settings_preview,
          ),
          items: [
            for (final panel in panels)
              VenireLivePreviewItem(
                id: panel.id,
                icon: panel.icon,
                label: panel.title,
                visible: true,
                selfFramed: widget.inline.contains(panel.id),
                editorBuilder: widget.inline.contains(panel.id)
                    ? (_) => panel.child
                    : (ctx) => _buildBentoBody(ctx, panel),
              ),
          ],
          stageBuilder: (context) =>
              preview ??
              VenireSettingsFlow(
                steps: [
                  for (final p in panels)
                    (
                      id: p.id,
                      icon: p.icon,
                      label: p.value.isEmpty ? p.title : p.value,
                    ),
                ],
              ),
        ),
        for (final panel in extraSections)
          Column(
            key: _keyFor(panel.id),
            crossAxisAlignment: CrossAxisAlignment.stretch,
            spacing: 6,
            children: [panel.child],
          ),
      ],
    );
  }
}
