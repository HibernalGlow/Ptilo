import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

part 'ptilo_download_path_planner_models.dart';
part 'ptilo_download_path_planner_widgets.dart';

/// Material 3 Expressive 可视化下载路径规划器（移动端友好标签变量拼接 + 实时目录预览）。
class PtiloDownloadPathPlannerCard extends StatefulWidget {
  const PtiloDownloadPathPlannerCard({
    super.key,
    required this.template,
    required this.onApply,
    this.previousTemplate,
    this.onRollback,
    this.settingsStore,
    this.compact = false,
  });

  final String template;
  final ValueChanged<String> onApply;
  final String? previousTemplate;
  final VoidCallback? onRollback;
  final PtiloSettingsStore? settingsStore;
  final bool compact;

  @override
  State<PtiloDownloadPathPlannerCard> createState() =>
      _PtiloDownloadPathPlannerCardState();
}

class _PtiloDownloadPathPlannerCardState
    extends State<PtiloDownloadPathPlannerCard> {
  int _uidCounter = 0;
  late List<PtiloPathToken> _tokens;
  late TextEditingController _rawController;
  int? _selectedIndex;
  bool _showRawEditor = false;

  int _nextUid() => ++_uidCounter;

  String get _draftTemplate => serializePtiloPathTokens(_tokens);

  bool get _hasUnsavedChanges =>
      _draftTemplate.trim() != widget.template.trim();

  @override
  void initState() {
    super.initState();
    _tokens = parsePtiloPathTemplate(widget.template, nextUid: _nextUid);
    _rawController = TextEditingController(text: widget.template);
  }

  @override
  void didUpdateWidget(covariant PtiloDownloadPathPlannerCard oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.template != widget.template &&
        widget.template != _draftTemplate) {
      _syncFromExternalTemplate(widget.template);
    }
  }

  @override
  void dispose() {
    _rawController.dispose();
    super.dispose();
  }

  void _syncFromExternalTemplate(String template) {
    setState(() {
      _tokens = parsePtiloPathTemplate(template, nextUid: _nextUid);
      _rawController.text = template;
      _selectedIndex = null;
    });
  }

  void _commitTokensChanged({int? nextSelection}) {
    final serialized = serializePtiloPathTokens(_tokens);
    if (_rawController.text != serialized) {
      _rawController.value = TextEditingValue(
        text: serialized,
        selection: TextSelection.collapsed(offset: serialized.length),
      );
    }
    setState(() {
      if (nextSelection != null) {
        _selectedIndex = nextSelection.clamp(0, _tokens.length - 1);
      } else if (_selectedIndex != null && _selectedIndex! >= _tokens.length) {
        _selectedIndex = _tokens.isEmpty ? null : _tokens.length - 1;
      }
    });
  }

  /// 智能插入 Token：
  /// - 若当前选中了某个标签，则紧跟在其后插入（并将焦点顺延至新标签，便于连续拼接）；
  /// - 否则若末尾是 `.{ext}`，且插入的不是 `{ext}` / `.`，则自动插在 `.{ext}` 之前。
  void _insertToken(PtiloPathTokenKind kind, String raw) {
    HapticFeedback.selectionClick();
    final token = PtiloPathToken(uid: _nextUid(), kind: kind, raw: raw);
    int insertAt;
    if (_selectedIndex != null &&
        _selectedIndex! >= 0 &&
        _selectedIndex! < _tokens.length) {
      insertAt = _selectedIndex! + 1;
    } else if (raw != '{ext}' &&
        raw != '.' &&
        _tokens.length >= 2 &&
        _tokens[_tokens.length - 2].raw == '.' &&
        _tokens.last.raw == '{ext}') {
      insertAt = _tokens.length - 2;
    } else {
      insertAt = _tokens.length;
    }
    _tokens = [
      ..._tokens.sublist(0, insertAt),
      token,
      ..._tokens.sublist(insertAt),
    ];
    _commitTokensChanged(nextSelection: insertAt);
  }

  void _moveSelected(int delta) {
    final idx = _selectedIndex;
    if (idx == null) return;
    final target = idx + delta;
    if (target < 0 || target >= _tokens.length) return;
    HapticFeedback.selectionClick();
    final updated = List<PtiloPathToken>.of(_tokens);
    final item = updated.removeAt(idx);
    updated.insert(target, item);
    _tokens = updated;
    _commitTokensChanged(nextSelection: target);
  }

  void _deleteAt(int index) {
    if (index < 0 || index >= _tokens.length) return;
    HapticFeedback.lightImpact();
    final updated = List<PtiloPathToken>.of(_tokens)..removeAt(index);
    _tokens = updated;
    final nextIdx = updated.isEmpty
        ? null
        : (index < updated.length ? index : updated.length - 1);
    final serialized = serializePtiloPathTokens(_tokens);
    _rawController.text = serialized;
    setState(() => _selectedIndex = nextIdx);
  }

  void _insertFolderBeforeSelected() {
    final idx = _selectedIndex;
    if (idx == null) {
      _insertToken(PtiloPathTokenKind.folder, '/');
      return;
    }
    HapticFeedback.selectionClick();
    final token = PtiloPathToken(
      uid: _nextUid(),
      kind: PtiloPathTokenKind.folder,
      raw: '/',
    );
    _tokens = [..._tokens.sublist(0, idx), token, ..._tokens.sublist(idx)];
    _commitTokensChanged(nextSelection: idx + 1);
  }

  Future<void> _showCustomTextDialog({int? editIndex}) async {
    final initial = editIndex != null ? _tokens[editIndex].raw : '';
    final ctrl = TextEditingController(text: initial);
    final result = await showVenireDialog<String>(
      context: context,
      title: editIndex != null
          ? ptiloL10n(context, '编辑固定文本', 'Edit Literal Text')
          : ptiloL10n(context, '插入固定文本', 'Insert Literal Text'),
      icon: Icons.text_fields_rounded,
      builder: (ctx) {
        final scheme = Theme.of(ctx).colorScheme;
        return TextField(
          controller: ctrl,
          autofocus: true,
          decoration: InputDecoration(
            filled: true,
            fillColor: scheme.surfaceContainerHigh,
            hintText: ptiloL10n(ctx, '例如：p、[Pixiv]、_原图', 'e.g. p, [Pixiv]'),
          ),
          onSubmitted: (v) => Navigator.of(ctx).pop(v),
        );
      },
      actionsBuilder: (ctx) => [
        TextButton(
          onPressed: () => Navigator.of(ctx).pop(),
          child: Text(ptiloL10n(ctx, '取消', 'Cancel')),
        ),
        FilledButton(
          style: FilledButton.styleFrom(shape: const StadiumBorder()),
          onPressed: () => Navigator.of(ctx).pop(ctrl.text),
          child: Text(ptiloL10n(ctx, '确定', 'Confirm')),
        ),
      ],
    );
    ctrl.dispose();
    if (result == null || result.isEmpty || !mounted) return;
    if (editIndex != null && editIndex < _tokens.length) {
      final updated = List<PtiloPathToken>.of(_tokens);
      updated[editIndex] = updated[editIndex].copyWith(raw: result);
      _tokens = updated;
      _commitTokensChanged(nextSelection: editIndex);
    } else {
      _insertToken(PtiloPathTokenKind.literal, result);
    }
  }

  void _applyDraft() {
    final trimmed = _draftTemplate.trim();
    if (trimmed.isEmpty) return;
    HapticFeedback.mediumImpact();
    widget.onApply(trimmed);
    setState(() => _selectedIndex = null);
  }

  @override
  Widget build(BuildContext context) {
    final store = widget.settingsStore;
    if (store != null) {
      return ListenableBuilder(
        listenable: store,
        builder: (context, _) => _buildCard(context),
      );
    }
    return _buildCard(context);
  }

  Widget _buildCard(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final width = VenireViewportScope.widthOf(context);
    final isPhone = width < 600;
    final preview = buildPtiloPathPreview(
      _draftTemplate,
      settingsStore: widget.settingsStore,
    );
    final selectedToken =
        (_selectedIndex != null &&
            _selectedIndex! >= 0 &&
            _selectedIndex! < _tokens.length)
        ? _tokens[_selectedIndex!]
        : null;

    return M3ECard(
      key: const ValueKey('ptilo_download_path_planner_card'),
      variant: M3ECardVariant.filled,
      color: scheme.surfaceContainerLow,
      borderRadius: BorderRadius.circular(28),
      elevation: 0,
      padding: EdgeInsets.all(isPhone ? 14 : 18),
      child: Material(
        type: MaterialType.transparency,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            _buildHeader(context, scheme, tt, isPhone),
            const SizedBox(height: 12),
            _buildLivePreviewPanel(context, scheme, tt, preview),
            const SizedBox(height: 12),
            _buildPresetStrip(context, scheme, tt),
            const SizedBox(height: 12),
            _buildComposerCanvas(context, scheme, tt, selectedToken, isPhone),
            VenireAutoSize(
              role: VenireMotionRole.surfaceBento,
              alignment: Alignment.topCenter,
              child: selectedToken == null
                  ? const SizedBox.shrink()
                  : Padding(
                      padding: const EdgeInsets.only(top: 10),
                      child: _buildSelectedActionBar(
                        context,
                        scheme,
                        tt,
                        selectedToken,
                      ),
                    ),
            ),
            const SizedBox(height: 14),
            _buildVariablePalette(context, scheme, tt, isPhone),
            const SizedBox(height: 10),
            _buildSeparatorPalette(context, scheme, tt),
            VenireAutoSize(
              role: VenireMotionRole.surfaceBento,
              alignment: Alignment.topCenter,
              child: !_showRawEditor
                  ? const SizedBox.shrink()
                  : Padding(
                      padding: const EdgeInsets.only(top: 12),
                      child: _buildRawTemplateEditor(context, scheme, tt),
                    ),
            ),
            const SizedBox(height: 14),
            _buildFooterActions(context, scheme, tt),
          ],
        ),
      ),
    );
  }

  Widget _buildHeader(
    BuildContext context,
    ColorScheme scheme,
    TextTheme tt,
    bool isPhone,
  ) {
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        M3EShapeContainer(
          kind: M3EShapeKind.clover4Leaf,
          width: isPhone ? 38 : 42,
          height: isPhone ? 38 : 42,
          color: scheme.primaryContainer,
          child: Center(
            child: VenireAutoGlyphIcon.fromIconData(
              Icons.route_rounded,
              size: isPhone ? 19 : 21,
              color: scheme.onPrimaryContainer,
            ),
          ),
        ),
        const SizedBox(width: 12),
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
                    ptiloL10n(context, '下载路径规划器', 'Download Path Planner'),
                    style: tt.titleMedium?.copyWith(
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  AnimatedContainer(
                    duration: context
                        .venireMotionRole(VenireMotionRole.microEffect)
                        .duration,
                    curve: context
                        .venireMotionRole(VenireMotionRole.microEffect)
                        .curve,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 8,
                      vertical: 2.5,
                    ),
                    decoration: BoxDecoration(
                      color: _hasUnsavedChanges
                          ? scheme.tertiaryContainer
                          : scheme.secondaryContainer,
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(
                      _hasUnsavedChanges
                          ? ptiloL10n(context, '未应用', 'Draft')
                          : ptiloL10n(context, '已生效', 'Active'),
                      style: tt.labelSmall?.copyWith(
                        fontWeight: FontWeight.w800,
                        color: _hasUnsavedChanges
                            ? scheme.onTertiaryContainer
                            : scheme.onSecondaryContainer,
                      ),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 3),
              Text(
                ptiloL10n(
                  context,
                  '点选变量标签即可拼接目录与文件名，移动端无需手敲花括号',
                  'Tap variable pills to compose folders & filenames effortlessly',
                ),
                style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
            ],
          ),
        ),
        const SizedBox(width: 6),
        Tooltip(
          message: ptiloL10n(context, '切换模板源码编辑', 'Toggle Raw Template'),
          child: Material(
            color: _showRawEditor
                ? scheme.primaryContainer
                : scheme.surfaceContainerHigh,
            shape: const StadiumBorder(),
            clipBehavior: Clip.antiAlias,
            child: InkWell(
              key: const ValueKey('path_planner_toggle_raw_btn'),
              onTap: () {
                HapticFeedback.selectionClick();
                setState(() => _showRawEditor = !_showRawEditor);
              },
              child: Padding(
                padding: const EdgeInsets.symmetric(
                  horizontal: 10,
                  vertical: 7,
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    GlyphIcon(
                      AppGlyphs.code,
                      size: 16,
                      color: _showRawEditor
                          ? scheme.onPrimaryContainer
                          : scheme.onSurfaceVariant,
                    ),
                    if (!isPhone) ...[
                      const SizedBox(width: 4),
                      Text(
                        ptiloL10n(context, '源码', 'Raw'),
                        style: tt.labelSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                          color: _showRawEditor
                              ? scheme.onPrimaryContainer
                              : scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ],
                ),
              ),
            ),
          ),
        ),
      ],
    );
  }

  Widget _buildLivePreviewPanel(
    BuildContext context,
    ColorScheme scheme,
    TextTheme tt,
    PtiloPathPreviewResult preview,
  ) {
    final allFolders = [
      for (final f in preview.autoPrefixFolders) (name: f, auto: true),
      for (final f in preview.templateFolders) (name: f, auto: false),
    ];

    return Container(
      width: double.infinity,
      padding: const EdgeInsets.fromLTRB(12, 10, 12, 11),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerHigh,
        borderRadius: BorderRadius.circular(20),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              VenireAutoGlyphIcon.fromIconData(
                Icons.visibility_outlined,
                size: 14,
                color: scheme.primary,
              ),
              const SizedBox(width: 5),
              Text(
                ptiloL10n(context, '实时落盘路径预览', 'Live Output Path Preview'),
                style: tt.labelSmall?.copyWith(
                  color: scheme.primary,
                  fontWeight: FontWeight.w800,
                ),
              ),
            ],
          ),
          const SizedBox(height: 8),
          Wrap(
            key: const ValueKey('path_planner_live_preview'),
            spacing: 4,
            runSpacing: 6,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              _PreviewSegmentPill(
                icon: Icons.home_work_outlined,
                label: 'downloads',
                bg: scheme.surfaceContainerHighest,
                fg: scheme.onSurfaceVariant,
              ),
              for (final folder in allFolders) ...[
                Icon(
                  Icons.chevron_right_rounded,
                  size: 15,
                  color: scheme.onSurfaceVariant.withValues(alpha: 0.7),
                ),
                _PreviewSegmentPill(
                  icon: Icons.folder_rounded,
                  label: folder.name,
                  bg: folder.auto
                      ? scheme.tertiaryContainer.withValues(alpha: 0.72)
                      : scheme.secondaryContainer,
                  fg: folder.auto
                      ? scheme.onTertiaryContainer
                      : scheme.onSecondaryContainer,
                ),
              ],
              Icon(
                Icons.chevron_right_rounded,
                size: 15,
                color: scheme.onSurfaceVariant.withValues(alpha: 0.7),
              ),
              _PreviewSegmentPill(
                icon: Icons.image_outlined,
                label: preview.fileName,
                bg: scheme.primaryContainer,
                fg: scheme.onPrimaryContainer,
                bold: true,
              ),
            ],
          ),
        ],
      ),
    );
  }

  Widget _buildPresetStrip(
    BuildContext context,
    ColorScheme scheme,
    TextTheme tt,
  ) {
    final current = _draftTemplate.trim();
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          ptiloL10n(context, '快捷预设', 'Quick Presets'),
          style: tt.labelSmall?.copyWith(
            color: scheme.onSurfaceVariant,
            fontWeight: FontWeight.w700,
          ),
        ),
        const SizedBox(height: 6),
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: Row(
            children: [
              for (var i = 0; i < kPtiloPathPresets.length; i++) ...[
                if (i > 0) const SizedBox(width: 6),
                _PresetPillButton(
                  preset: kPtiloPathPresets[i],
                  selected: current == kPtiloPathPresets[i].template,
                  onTap: () {
                    HapticFeedback.selectionClick();
                    _syncFromExternalTemplate(kPtiloPathPresets[i].template);
                  },
                ),
              ],
            ],
          ),
        ),
      ],
    );
  }

  Widget _buildComposerCanvas(
    BuildContext context,
    ColorScheme scheme,
    TextTheme tt,
    PtiloPathToken? selectedToken,
    bool isPhone,
  ) {
    return Container(
      width: double.infinity,
      padding: EdgeInsets.all(isPhone ? 10 : 12),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerLowest,
        borderRadius: BorderRadius.circular(20),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (isPhone)
            Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  ptiloL10n(context, '路径结构编排', 'Path Structure Composer'),
                  style: tt.labelMedium?.copyWith(fontWeight: FontWeight.w800),
                ),
                const SizedBox(height: 2),
                Text(
                  selectedToken == null
                      ? ptiloL10n(
                          context,
                          '点选标签排序或删除',
                          'Tap any chip to reorder or remove',
                        )
                      : ptiloL10n(
                          context,
                          '已选中第 ${_selectedIndex! + 1} 项 · 点击下方标签将紧随插入',
                          'Selected #${_selectedIndex! + 1} · next tap inserts after',
                        ),
                  style: tt.labelSmall?.copyWith(
                    color: selectedToken == null
                        ? scheme.onSurfaceVariant
                        : scheme.primary,
                    fontWeight: selectedToken == null
                        ? FontWeight.w500
                        : FontWeight.w700,
                  ),
                ),
              ],
            )
          else
            Row(
              children: [
                Text(
                  ptiloL10n(context, '路径结构编排', 'Path Structure Composer'),
                  style: tt.labelMedium?.copyWith(fontWeight: FontWeight.w800),
                ),
                const Spacer(),
                Text(
                  selectedToken == null
                      ? ptiloL10n(
                          context,
                          '点选标签排序或删除',
                          'Tap any chip to reorder or remove',
                        )
                      : ptiloL10n(
                          context,
                          '已选中第 ${_selectedIndex! + 1} 项 · 点击下方标签将紧随插入',
                          'Selected #${_selectedIndex! + 1} · next tap inserts after',
                        ),
                  style: tt.labelSmall?.copyWith(
                    color: selectedToken == null
                        ? scheme.onSurfaceVariant
                        : scheme.primary,
                    fontWeight: selectedToken == null
                        ? FontWeight.w500
                        : FontWeight.w700,
                  ),
                ),
              ],
            ),
          const SizedBox(height: 10),
          if (_tokens.isEmpty)
            Container(
              width: double.infinity,
              padding: const EdgeInsets.symmetric(vertical: 16),
              alignment: Alignment.center,
              decoration: BoxDecoration(
                color: scheme.surfaceContainerLow,
                borderRadius: BorderRadius.circular(14),
              ),
              child: Text(
                ptiloL10n(
                  context,
                  '还没有路径标签，点击下方变量或快捷预设开始组合',
                  'No tokens yet — tap variables or presets below',
                ),
                style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
            )
          else
            Wrap(
              key: const ValueKey('path_planner_token_canvas'),
              spacing: 6,
              runSpacing: 8,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                for (var i = 0; i < _tokens.length; i++)
                  _ComposerTokenChip(
                    key: ValueKey('path_token_${_tokens[i].uid}'),
                    token: _tokens[i],
                    selected: _selectedIndex == i,
                    onTap: () {
                      HapticFeedback.selectionClick();
                      setState(() {
                        _selectedIndex = _selectedIndex == i ? null : i;
                      });
                    },
                    onDelete: () => _deleteAt(i),
                  ),
              ],
            ),
        ],
      ),
    );
  }

  Widget _buildSelectedActionBar(
    BuildContext context,
    ColorScheme scheme,
    TextTheme tt,
    PtiloPathToken token,
  ) {
    final idx = _selectedIndex!;
    final canMoveLeft = idx > 0;
    final canMoveRight = idx < _tokens.length - 1;
    final isLiteral = token.kind == PtiloPathTokenKind.literal;

    return Container(
      width: double.infinity,
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
      decoration: BoxDecoration(
        color: scheme.primaryContainer.withValues(alpha: 0.45),
        borderRadius: BorderRadius.circular(18),
      ),
      child: Wrap(
        spacing: 6,
        runSpacing: 6,
        crossAxisAlignment: WrapCrossAlignment.center,
        children: [
          _ActionPill(
            key: const ValueKey('path_token_move_left'),
            icon: Icons.arrow_back_rounded,
            label: ptiloL10n(context, '左移', 'Left'),
            enabled: canMoveLeft,
            onTap: () => _moveSelected(-1),
          ),
          _ActionPill(
            key: const ValueKey('path_token_move_right'),
            icon: Icons.arrow_forward_rounded,
            label: ptiloL10n(context, '右移', 'Right'),
            enabled: canMoveRight,
            onTap: () => _moveSelected(1),
          ),
          _ActionPill(
            key: const ValueKey('path_token_insert_slash'),
            icon: Icons.create_new_folder_outlined,
            label: ptiloL10n(context, '前插 /', 'Split /'),
            onTap: _insertFolderBeforeSelected,
          ),
          if (isLiteral)
            _ActionPill(
              icon: Icons.edit_outlined,
              label: ptiloL10n(context, '编辑', 'Edit'),
              onTap: () => _showCustomTextDialog(editIndex: idx),
            ),
          _ActionPill(
            key: const ValueKey('path_token_delete'),
            icon: Icons.delete_outline_rounded,
            label: ptiloL10n(context, '删除', 'Remove'),
            destructive: true,
            onTap: () => _deleteAt(idx),
          ),
          _ActionPill(
            icon: Icons.check_rounded,
            label: ptiloL10n(context, '完成', 'Done'),
            onTap: () => setState(() => _selectedIndex = null),
          ),
        ],
      ),
    );
  }

  Widget _buildVariablePalette(
    BuildContext context,
    ColorScheme scheme,
    TextTheme tt,
    bool isPhone,
  ) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          ptiloL10n(context, '点击添加变量标签', 'Tap to Add Variable Tags'),
          style: tt.labelSmall?.copyWith(
            color: scheme.onSurfaceVariant,
            fontWeight: FontWeight.w700,
          ),
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            for (final spec in kPtiloPathVariables)
              _VariablePaletteChip(
                key: ValueKey('path_var_${spec.raw}'),
                spec: spec,
                compact: isPhone,
                onTap: () =>
                    _insertToken(PtiloPathTokenKind.variable, spec.raw),
              ),
          ],
        ),
      ],
    );
  }

  Widget _buildSeparatorPalette(
    BuildContext context,
    ColorScheme scheme,
    TextTheme tt,
  ) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          ptiloL10n(context, '目录层级与连接符', 'Folder & Separators'),
          style: tt.labelSmall?.copyWith(
            color: scheme.onSurfaceVariant,
            fontWeight: FontWeight.w700,
          ),
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            _SeparatorPaletteChip(
              key: const ValueKey('path_sep_folder'),
              icon: Icons.create_new_folder_rounded,
              label: ptiloL10n(context, '分目录 /', 'Folder /'),
              emphasized: true,
              onTap: () => _insertToken(PtiloPathTokenKind.folder, '/'),
            ),
            _SeparatorPaletteChip(
              label: '_',
              onTap: () => _insertToken(PtiloPathTokenKind.separator, '_'),
            ),
            _SeparatorPaletteChip(
              label: '-',
              onTap: () => _insertToken(PtiloPathTokenKind.separator, '-'),
            ),
            _SeparatorPaletteChip(
              label: '.',
              onTap: () => _insertToken(PtiloPathTokenKind.separator, '.'),
            ),
            _SeparatorPaletteChip(
              label: 'p',
              onTap: () => _insertToken(PtiloPathTokenKind.literal, 'p'),
            ),
            _SeparatorPaletteChip(
              key: const ValueKey('path_sep_custom_text'),
              icon: Icons.text_fields_rounded,
              label: ptiloL10n(context, '自定义文本', 'Custom Text'),
              onTap: () => _showCustomTextDialog(),
            ),
          ],
        ),
      ],
    );
  }

  Widget _buildRawTemplateEditor(
    BuildContext context,
    ColorScheme scheme,
    TextTheme tt,
  ) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          ptiloL10n(
            context,
            '模板源码（高级：支持补零 {page:000} 与条件块 {?_p=1:_p{page}}）',
            'Raw Template (supports {page:000} and conditional blocks)',
          ),
          style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
        ),
        const SizedBox(height: 6),
        TextField(
          key: const ValueKey('path_planner_raw_input'),
          controller: _rawController,
          onChanged: (value) {
            setState(() {
              _tokens = parsePtiloPathTemplate(value, nextUid: _nextUid);
              _selectedIndex = null;
            });
          },
          onSubmitted: (_) => _applyDraft(),
          style: tt.bodyMedium?.copyWith(fontFamily: 'monospace'),
          decoration: InputDecoration(
            isDense: true,
            filled: true,
            fillColor: scheme.surfaceContainerHigh,
            hintText: kPtiloDefaultPathTemplate,
            contentPadding: const EdgeInsets.symmetric(
              horizontal: 14,
              vertical: 12,
            ),
          ),
        ),
      ],
    );
  }

  Widget _buildFooterActions(
    BuildContext context,
    ColorScheme scheme,
    TextTheme tt,
  ) {
    final isDefault = _draftTemplate.trim() == kPtiloDefaultPathTemplate;
    return Wrap(
      spacing: 8,
      runSpacing: 8,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        FilledButton.icon(
          key: const ValueKey('path_planner_apply_btn'),
          style: FilledButton.styleFrom(
            shape: const StadiumBorder(),
            padding: const EdgeInsets.symmetric(horizontal: 18, vertical: 11),
          ),
          onPressed: _draftTemplate.trim().isEmpty ? null : _applyDraft,
          icon: GlyphIcon(AppGlyphs.check, size: 16, color: scheme.onPrimary),
          label: Text(
            _hasUnsavedChanges
                ? t.ptilo.apply_template
                : ptiloL10n(context, '已应用当前模板', 'Template Applied'),
          ),
        ),
        if (widget.previousTemplate != null && widget.onRollback != null)
          FilledButton.tonalIcon(
            key: const ValueKey('path_planner_rollback_btn'),
            style: FilledButton.styleFrom(
              shape: const StadiumBorder(),
              backgroundColor: scheme.tertiaryContainer,
              foregroundColor: scheme.onTertiaryContainer,
              padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 11),
            ),
            onPressed: () {
              HapticFeedback.lightImpact();
              widget.onRollback!();
            },
            icon: GlyphIcon(
              AppGlyphs.reset,
              size: 16,
              color: scheme.onTertiaryContainer,
            ),
            label: Text(ptiloL10n(context, '撤回上一版', t.ptilo.rollback)),
          ),
        if (!isDefault)
          TextButton.icon(
            key: const ValueKey('path_planner_reset_default_btn'),
            style: TextButton.styleFrom(shape: const StadiumBorder()),
            onPressed: () {
              HapticFeedback.selectionClick();
              _syncFromExternalTemplate(kPtiloDefaultPathTemplate);
            },
            icon: const GlyphIcon(AppGlyphs.refresh, size: 16),
            label: Text(ptiloL10n(context, '恢复默认', 'Reset Default')),
          ),
      ],
    );
  }
}
