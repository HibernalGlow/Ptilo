import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_outline_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

enum PtiloSettingFieldKind {
  toggle,
  integer,
  decimal,
  text,
  choice,
  collection,
}

/// 声明式设置字段契约（对齐原版 `docs/SETTINGS_SCHEMA_PLAN.md` 的 `SettingNode`）。
class PtiloSettingFieldSpec {
  const PtiloSettingFieldSpec({
    required this.key,
    required this.groupKey,
    required this.sectionName,
    required this.fieldName,
    required this.label,
    required this.ktType,
    required this.kind,
    required this.defaultValue,
  });

  final String key;
  final String groupKey;
  final String sectionName;
  final String fieldName;
  final String label;
  final String ktType;
  final PtiloSettingFieldKind kind;
  final String defaultValue;

  bool matchesQuery(String query) {
    final q = query.trim().toLowerCase();
    if (q.isEmpty) return false;
    return key.toLowerCase().contains(q) ||
        fieldName.toLowerCase().contains(q) ||
        label.toLowerCase().contains(q) ||
        ktType.toLowerCase().contains(q);
  }
}

/// 开发者高级字段调试检查器（保留 `schema_toggle_*` 与 `schema_field_*` 契约，
/// 配合上方可视化 Venire Design 预览舞台，提供差异高亮、仅看已修改筛选与单字段重置）。
class PtiloSchemaSettingsSection extends StatefulWidget {
  const PtiloSchemaSettingsSection({
    super.key,
    required this.title,
    required this.fields,
    required this.settingsStore,
    this.initiallyExpanded = false,
  });

  final String title;
  final List<PtiloSettingFieldSpec> fields;
  final PtiloSettingsStore settingsStore;
  final bool initiallyExpanded;

  @override
  State<PtiloSchemaSettingsSection> createState() =>
      _PtiloSchemaSettingsSectionState();
}

class _PtiloSchemaSettingsSectionState
    extends State<PtiloSchemaSettingsSection> {
  late bool _expanded;
  String _filter = '';
  bool _onlyModified = false;
  late final TextEditingController _filterCtrl = TextEditingController();

  @override
  void initState() {
    super.initState();
    _expanded = widget.initiallyExpanded;
    ptiloSchemaFieldFocusRequest.addListener(_maybeClaimFieldFocus);
    WidgetsBinding.instance.addPostFrameCallback((_) => _maybeClaimFieldFocus());
  }

  @override
  void dispose() {
    ptiloSchemaFieldFocusRequest.removeListener(_maybeClaimFieldFocus);
    _filterCtrl.dispose();
    super.dispose();
  }

  void _maybeClaimFieldFocus() {
    final targetKey = ptiloSchemaFieldFocusRequest.value;
    if (targetKey == null || !mounted) return;
    final matched = widget.fields.any((f) => f.key == targetKey);
    if (!matched) return;
    ptiloSchemaFieldFocusRequest.value = null;
    setState(() {
      _expanded = true;
      _onlyModified = false;
      _filter = targetKey;
      _filterCtrl.text = targetKey;
    });
  }

  bool _isModified(PtiloSettingFieldSpec spec) {
    if (!widget.settingsStore.hasKey(spec.key)) return false;
    final current = widget.settingsStore.stringValue(
      spec.key,
      spec.defaultValue,
    );
    return current != spec.defaultValue;
  }

  void _resetField(PtiloSettingFieldSpec spec) {
    switch (spec.kind) {
      case PtiloSettingFieldKind.toggle:
        widget.settingsStore.setValue(spec.key, spec.defaultValue == 'true');
      case PtiloSettingFieldKind.integer:
        widget.settingsStore.setValue(
          spec.key,
          int.tryParse(spec.defaultValue) ?? 0,
        );
      case PtiloSettingFieldKind.decimal:
        widget.settingsStore.setValue(
          spec.key,
          double.tryParse(spec.defaultValue) ?? 0.0,
        );
      case PtiloSettingFieldKind.text:
      case PtiloSettingFieldKind.choice:
      case PtiloSettingFieldKind.collection:
        widget.settingsStore.setValue(spec.key, spec.defaultValue);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (widget.fields.isEmpty) return const SizedBox.shrink();
    final modifiedCount = widget.fields.where(_isModified).length;
    final visible = widget.fields
        .where((f) {
          if (_onlyModified && !_isModified(f)) return false;
          if (_filter.trim().isNotEmpty && !f.matchesQuery(_filter)) {
            return false;
          }
          return true;
        })
        .toList(growable: false);

    return PtiloSettingsGroupCard(
      title: t.ptilo.widget_title_widget_fields_length_full_fields(
        ph1: widget.title,
        ph2: widget.fields.length,
      ),
      subtitle: ptiloL10n(
        context,
        '开发者字段调试检查器 · 上方已提供完整可视化预览 UI，此处用于原始键值核验与重置',
        'Developer Field Inspector · visual studio UI is above; inspect or reset raw keys here',
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Wrap(
            spacing: 8,
            runSpacing: 8,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              FilledButton.tonalIcon(
                key: ValueKey(
                  'schema_toggle_${widget.fields.first.sectionName}',
                ),
                onPressed: () => setState(() => _expanded = !_expanded),
                icon: Icon(
                  _expanded ? Icons.expand_less_rounded : Icons.tune_rounded,
                  size: 16,
                ),
                label: Text(
                  _expanded
                      ? t.ptilo.collapse_all_widget_fields_length_fields(
                          ph1: widget.fields.length,
                        )
                      : t.ptilo.expand_all_widget_fields_length_fields(
                          ph1: widget.fields.length,
                        ),
                ),
              ),
              VenireStageStatusChip(
                label: ptiloL10n(
                  context,
                  '已修改 $modifiedCount',
                  'Modified $modifiedCount',
                ),
                icon: Icons.edit_note_rounded,
                emphasized: modifiedCount > 0,
              ),
              if (_expanded)
                VenireAnimatedPill(
                  label: ptiloL10n(context, '仅看已修改', 'Modified Only'),
                  selected: _onlyModified,
                  onTap: () => setState(() => _onlyModified = !_onlyModified),
                ),
            ],
          ),
          if (_expanded) ...[
            const SizedBox(height: 10),
            TextField(
              controller: _filterCtrl,
              onChanged: (v) => setState(() => _filter = v),
              decoration: InputDecoration(
                isDense: true,
                prefixIcon: const Icon(Icons.search_rounded, size: 16),
                suffixIcon: _filter.isEmpty
                    ? null
                    : IconButton(
                        onPressed: () {
                          _filterCtrl.clear();
                          setState(() => _filter = '');
                        },
                        icon: const Icon(Icons.close_rounded, size: 16),
                      ),
                hintText: t.ptilo.filter_field_name_or_type,
                border: OutlineInputBorder(
                  borderRadius: BorderRadius.circular(14),
                ),
              ),
            ),
            const SizedBox(height: 10),
            for (final spec in visible)
              _SchemaFieldRow(
                spec: spec,
                store: widget.settingsStore,
                modified: _isModified(spec),
                onReset: () => _resetField(spec),
              ),
          ],
        ],
      ),
    );
  }
}

class _SchemaFieldRow extends StatelessWidget {
  const _SchemaFieldRow({
    required this.spec,
    required this.store,
    required this.modified,
    required this.onReset,
  });

  final PtiloSettingFieldSpec spec;
  final PtiloSettingsStore store;
  final bool modified;
  final VoidCallback onReset;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    switch (spec.kind) {
      case PtiloSettingFieldKind.toggle:
        final def = spec.defaultValue == 'true';
        final val = store.boolValue(spec.key, def);
        final isExitConfirmation = spec.key == 'navigation.confirmExitEnabled';
        final strings = ptiloSettingTranslations(context).ptilo;
        return Row(
          children: [
            Expanded(
              child: VenireSwitchListTile(
                key: ValueKey('schema_field_${spec.key}'),
                dense: true,
                contentPadding: EdgeInsets.zero,
                title: Text(
                  isExitConfirmation
                      ? strings.confirm_exit_setting
                      : spec.label,
                ),
                subtitle: Text(
                  isExitConfirmation
                      ? strings.confirm_exit_setting_description
                      : '${spec.key} · ${spec.ktType}',
                  style: Theme.of(context).textTheme.labelSmall
                      ?.copyWith(color: scheme.onSurfaceVariant),
                ),
                value: val,
                onChanged: (v) => store.setValue(spec.key, v),
              ),
            ),
            if (modified)
              IconButton(
                tooltip: ptiloL10n(context, '恢复默认', 'Reset Default'),
                onPressed: onReset,
                icon: const Icon(Icons.restart_alt_rounded, size: 16),
              ),
          ],
        );

      case PtiloSettingFieldKind.integer:
      case PtiloSettingFieldKind.decimal:
      case PtiloSettingFieldKind.text:
      case PtiloSettingFieldKind.choice:
      case PtiloSettingFieldKind.collection:
        final current = store.stringValue(spec.key, spec.defaultValue);
        return Padding(
          padding: const EdgeInsets.only(bottom: 8),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Expanded(
                child: _InlineSchemaTextField(
                  fieldKey: ValueKey('schema_field_${spec.key}'),
                  label: '${spec.label} (${spec.ktType})',
                  helper: spec.key,
                  initialValue: current,
                  isNumber:
                      spec.kind == PtiloSettingFieldKind.integer ||
                      spec.kind == PtiloSettingFieldKind.decimal,
                  onCommit: (raw) {
                    if (spec.kind == PtiloSettingFieldKind.integer) {
                      final n = int.tryParse(raw.trim());
                      if (n != null) store.setValue(spec.key, n);
                    } else if (spec.kind == PtiloSettingFieldKind.decimal) {
                      final d = double.tryParse(raw.trim());
                      if (d != null) store.setValue(spec.key, d);
                    } else {
                      store.setValue(spec.key, raw.trim());
                    }
                  },
                ),
              ),
              if (modified)
                IconButton(
                  tooltip: ptiloL10n(context, '恢复默认', 'Reset Default'),
                  onPressed: onReset,
                  icon: const Icon(Icons.restart_alt_rounded, size: 16),
                ),
            ],
          ),
        );
    }
  }
}

class _InlineSchemaTextField extends StatefulWidget {
  const _InlineSchemaTextField({
    required this.fieldKey,
    required this.label,
    required this.helper,
    required this.initialValue,
    required this.isNumber,
    required this.onCommit,
  });

  final Key fieldKey;
  final String label;
  final String helper;
  final String initialValue;
  final bool isNumber;
  final ValueChanged<String> onCommit;

  @override
  State<_InlineSchemaTextField> createState() => _InlineSchemaTextFieldState();
}

class _InlineSchemaTextFieldState extends State<_InlineSchemaTextField> {
  late final TextEditingController _ctrl;

  @override
  void initState() {
    super.initState();
    _ctrl = TextEditingController(text: widget.initialValue);
  }

  @override
  void didUpdateWidget(covariant _InlineSchemaTextField oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.initialValue != widget.initialValue &&
        _ctrl.text != widget.initialValue) {
      _ctrl.text = widget.initialValue;
    }
  }

  @override
  void dispose() {
    _ctrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return TextField(
      key: widget.fieldKey,
      controller: _ctrl,
      keyboardType: widget.isNumber
          ? const TextInputType.numberWithOptions(decimal: true)
          : TextInputType.text,
      onChanged: widget.onCommit,
      onSubmitted: widget.onCommit,
      decoration: InputDecoration(
        isDense: true,
        labelText: widget.label,
        helperText: widget.helper,
        border: OutlineInputBorder(borderRadius: BorderRadius.circular(14)),
      ),
    );
  }
}
