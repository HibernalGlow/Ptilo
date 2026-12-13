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

/// Use the actual settings panels as board items. Only the summary is built
/// twice in layer view, so forms and platform hosts keep a single owner.
class PtiloSettingsControlStage extends StatefulWidget {
  const PtiloSettingsControlStage({
    super.key,
    required this.name,
    required this.panels,
    this.preview,
    this.actions = const {},
    this.inline = const {},
  });

  final String name;
  final List<PtiloStagePanel> panels;
  final Widget? preview;

  final Map<String, Widget> actions;
  final Set<String> inline;

  @override
  State<PtiloSettingsControlStage> createState() =>
      _PtiloSettingsControlStageState();
}

class _PtiloSettingsControlStageState extends State<PtiloSettingsControlStage> {
  String? _active;
  final _detail = GlobalKey();
  final _board = GlobalKey();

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
    if (request?.pageId == widget.name &&
        widget.panels.any((p) => p.id == request!.sectionId)) {
      _open(request!.sectionId);
    }
  }

  void _open(String? id) {
    setState(() => _active = id);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      final target = (id == null ? _board : _detail).currentContext;
      if (target != null) Scrollable.ensureVisible(target, alignment: 0.06);
    });
  }

  @override
  Widget build(BuildContext context) {
    final name = widget.name;
    final panels = widget.panels;
    final preview = widget.preview;
    final selected = panels.where((p) => p.id == _active).firstOrNull;
    final scheme = Theme.of(context).colorScheme;
    final s = ptiloSettingTranslations(context).ptilo;
    return Column(
      key: _board,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: 8,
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
                label: panel.title,
                visible: true,
                selfFramed: true,
                onOpenEditor: widget.inline.contains(panel.id)
                    ? null
                    : () => _open(panel.id),
                editorBuilder: (_) => widget.inline.contains(panel.id)
                    ? panel.child
                    : VenireSettingsActionNode(
                        key: ValueKey('ptilo_stage_node_${panel.id}'),
                        title: panel.title,
                        icon: panel.icon,
                        value: panel.value,
                        selected: _active == panel.id,
                        controls: widget.actions[panel.id],
                        onOpen: () =>
                            _open(_active == panel.id ? null : panel.id),
                      ),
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
        if (selected != null)
          Center(
            child: ConstrainedBox(
              key: _detail,
              constraints: const BoxConstraints(maxWidth: 840),
              child: Column(
                key: ValueKey('ptilo_stage_detail_${selected.id}'),
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  ListTile(
                    leading: Icon(selected.icon, color: scheme.primary),
                    title: Text(
                      selected.title,
                      style: Theme.of(context).textTheme.titleMedium,
                    ),
                    trailing: IconButton.filledTonal(
                      tooltip: s.close,
                      onPressed: () => _open(null),
                      icon: const Icon(Icons.close_rounded),
                    ),
                  ),
                  selected.child,
                ],
              ),
            ),
          ),
      ],
    );
  }
}
