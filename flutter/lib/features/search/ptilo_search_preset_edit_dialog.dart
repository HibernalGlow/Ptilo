import 'package:flutter/material.dart';

import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 编辑搜索预设（对齐 CMP 预设菜单「编辑预设」）：名称、关键词、收藏下限、日期范围、自动监测。
Future<void> showPtiloSearchPresetEditDialog(
  BuildContext context,
  PtiloWorkspaceController controller,
  PtiloSearchPreset preset,
) {
  return showDialog<void>(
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
      minBookmarks: int.tryParse(_minBm.text.trim()) ?? 0,
      autoCheckEnabled: _autoCheck,
      clearDateRange: start.isEmpty,
      startDate: start.isEmpty ? null : start,
      endDate: start.isEmpty || end.isEmpty ? null : end,
    );
    Navigator.of(context).pop();
    await widget.controller.updateSearchPreset(updated);
  }

  InputDecoration _deco(String label, {String? hint}) => InputDecoration(
    isDense: true,
    labelText: label,
    hintText: hint,
    border: OutlineInputBorder(borderRadius: BorderRadius.circular(14)),
  );

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: const Text('编辑预设'),
      content: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            TextField(
              key: const ValueKey('preset_edit_name'),
              controller: _name,
              decoration: _deco('预设名称'),
            ),
            const SizedBox(height: 10),
            TextField(
              key: const ValueKey('preset_edit_query'),
              controller: _query,
              onChanged: (_) => setState(() {}),
              decoration: _deco('搜索关键词'),
            ),
            const SizedBox(height: 10),
            TextField(
              key: const ValueKey('preset_edit_min_bookmarks'),
              controller: _minBm,
              keyboardType: TextInputType.number,
              decoration: _deco('最低收藏数', hint: '留空表示不限'),
            ),
            const SizedBox(height: 10),
            Row(
              children: [
                Expanded(
                  child: TextField(
                    key: const ValueKey('preset_edit_start_date'),
                    controller: _start,
                    onChanged: (_) => setState(() {}),
                    decoration: _deco('开始日期', hint: 'YYYY-MM-DD'),
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: TextField(
                    key: const ValueKey('preset_edit_end_date'),
                    controller: _end,
                    onChanged: (_) => setState(() {}),
                    decoration: _deco('结束日期', hint: '留空表示至今'),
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
            SwitchListTile(
              contentPadding: EdgeInsets.zero,
              title: const Text('自动监测更新'),
              value: _autoCheck,
              onChanged: (v) => setState(() => _autoCheck = v),
            ),
          ],
        ),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: const Text('取消'),
        ),
        FilledButton(
          key: const ValueKey('preset_edit_save'),
          onPressed: _canSave ? _save : null,
          child: const Text('保存'),
        ),
      ],
    );
  }
}
