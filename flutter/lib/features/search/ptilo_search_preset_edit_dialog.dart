import '../../shell/ptilo_local_site_picker.dart';
import '../../shell/ptilo_site_strings.dart';

import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 编辑搜索预设（对齐 CMP 预设菜单「编辑预设」）：名称、关键词、收藏下限、日期范围、自动监测。
Future<void> showPtiloSearchPresetEditDialog(
  BuildContext context,
  PtiloWorkspaceController controller,
  PtiloSearchPreset preset,
) {
  return showVenireOverlay<void>(
    context: context,
    builder: (_) =>
        _PtiloSearchPresetEditDialog(controller: controller, preset: preset),
  );
}

class _PtiloSearchPresetEditDialog extends StatefulWidget {
  const _PtiloSearchPresetEditDialog({
    required this.controller,
    required this.preset,
  });

  final PtiloWorkspaceController controller;
  final PtiloSearchPreset preset;

  @override
  State<_PtiloSearchPresetEditDialog> createState() =>
      _PtiloSearchPresetEditDialogState();
}

class _PtiloSearchPresetEditDialogState
    extends State<_PtiloSearchPresetEditDialog> {
  late final TextEditingController _name;
  late final TextEditingController _query;
  late final TextEditingController _minBm;
  late final TextEditingController _start;
  late final TextEditingController _end;
  late bool _autoCheck;
  late String _providerId;

  static final _datePattern = RegExp(r'^\d{4}-\d{2}-\d{2}$');

  @override
  void initState() {
    super.initState();
    final p = widget.preset;
    _name = TextEditingController(text: p.name);
    _query = TextEditingController(text: p.query);
    _minBm = TextEditingController(
      text: p.minBookmarks > 0 ? '${p.minBookmarks}' : '',
    );
    _start = TextEditingController(text: p.startDate ?? '');
    _end = TextEditingController(text: p.endDate ?? '');
    _autoCheck = p.autoCheckEnabled;
    _providerId = p.providerId;
  }

  @override
  void dispose() {
    for (final c in [_name, _query, _minBm, _start, _end]) {
      c.dispose();
    }
    super.dispose();
  }

  bool get _datesValid {
    final s = _start.text.trim();
    final e = _end.text.trim();
    return (s.isEmpty || _datePattern.hasMatch(s)) &&
        (e.isEmpty || _datePattern.hasMatch(e));
  }

  bool get _canSave => _query.text.trim().isNotEmpty && _datesValid;

  Future<void> _save() async {
    final start = _start.text.trim();
    final end = _end.text.trim();
    final query = _query.text.trim();
    final name = _name.text.trim();
    final updated = widget.preset.copyWith(
      name: name.isEmpty ? query : name,
      query: query,
      providerId: _providerId,
      minBookmarks: int.tryParse(_minBm.text.trim()) ?? 0,
      autoCheckEnabled: _autoCheck,
      clearDateRange: start.isEmpty,
      startDate: start.isEmpty ? null : start,
      endDate: start.isEmpty || end.isEmpty ? null : end,
    );
    Navigator.of(context).pop();
    await widget.controller.updateSearchPreset(updated);
  }

  InputDecoration _deco(BuildContext context, String label, {String? hint}) =>
      InputDecoration(
        isDense: true,
        filled: true,
        fillColor: Theme.of(context).colorScheme.surfaceContainerHigh,
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(14),
          borderSide: BorderSide.none,
        ),
        labelText: label,
        hintText: hint,
      );

  @override
  Widget build(BuildContext context) {
    return VenireDialogShell(
      title: '编辑预设',
      icon: Icons.tune_rounded,
      actions: [
        M3EButton.text(
          size: M3EButtonSize.sm,
          onPressed: () => Navigator.of(context).pop(),
          child: const Text('取消'),
        ),
        M3EButton.filled(
          key: const ValueKey('preset_edit_save'),
          shape: M3EButtonShape.round,
          size: M3EButtonSize.sm,
          onPressed: _canSave ? _save : null,
          child: const Text('保存'),
        ),
      ],
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              Expanded(child: Text(siteStrings(context).presetSite)),
              Flexible(
                child: PtiloSiteMenu(
                  key: const ValueKey('preset_edit_site'),
                  controller: widget.controller,
                  value: _providerId,
                  extraSites: widget.controller.searchPresets.map(
                    (p) => p.providerId,
                  ),
                  onChanged: (id) => setState(() => _providerId = id),
                ),
              ),
            ],
          ),
          const SizedBox(height: 10),
          TextField(
            key: const ValueKey('preset_edit_name'),
            controller: _name,
            decoration: _deco(context, '预设名称'),
          ),
          const SizedBox(height: 10),
          TextField(
            key: const ValueKey('preset_edit_query'),
            controller: _query,
            onChanged: (_) => setState(() {}),
            decoration: _deco(context, '搜索关键词'),
          ),
          const SizedBox(height: 10),
          TextField(
            key: const ValueKey('preset_edit_min_bookmarks'),
            controller: _minBm,
            keyboardType: TextInputType.number,
            decoration: _deco(context, '最低收藏数', hint: '留空表示不限'),
          ),
          const SizedBox(height: 10),
          Row(
            children: [
              Expanded(
                child: TextField(
                  key: const ValueKey('preset_edit_start_date'),
                  controller: _start,
                  onChanged: (_) => setState(() {}),
                  decoration: _deco(context, '开始日期', hint: 'YYYY-MM-DD'),
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: TextField(
                  key: const ValueKey('preset_edit_end_date'),
                  controller: _end,
                  onChanged: (_) => setState(() {}),
                  decoration: _deco(context, '结束日期', hint: 'YYYY-MM-DD'),
                ),
              ),
            ],
          ),
          if (!_datesValid)
            Padding(
              padding: const EdgeInsets.only(top: 6),
              child: Text(
                '日期格式应为 YYYY-MM-DD',
                style: TextStyle(
                  color: Theme.of(context).colorScheme.error,
                  fontSize: 12,
                ),
              ),
            ),
          const SizedBox(height: 14),
          VenireSettingsToggleList(
            toggles: [
              VenireSettingToggle(
                title: '自动监测更新',
                description: '定期在后台检测该预设的新增作品',
                leading: VenireTonalIconBadge(
                  active: _autoCheck,
                  child: GlyphIcon(
                    AppGlyphs.bell,
                    fill: _autoCheck ? 1.0 : 0.0,
                    size: 18,
                    color: VenireTonalIconBadge.foregroundColorOf(
                      context,
                      active: _autoCheck,
                    ),
                  ),
                ),
                value: _autoCheck,
                onChanged: (v) => setState(() => _autoCheck = v),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
