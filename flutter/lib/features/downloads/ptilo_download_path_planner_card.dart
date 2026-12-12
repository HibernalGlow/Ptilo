import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

/// 路径模板中单个可视化 Token 的类型。
enum PtiloPathTokenKind { variable, folder, separator, literal }

/// 路径模板变量元信息。
class PtiloPathVariableSpec {
  const PtiloPathVariableSpec({
    required this.raw,
    required this.labelZh,
    required this.labelEn,
    required this.sampleValue,
    required this.icon,
    required this.toneIndex,
  });

  final String raw;
  final String labelZh;
  final String labelEn;
  final String sampleValue;
  final IconData icon;
  /// 0 = primary, 1 = secondary, 2 = tertiary
  final int toneIndex;

  String label(BuildContext context) => ptiloL10n(context, labelZh, labelEn);
}

/// 路径规划器支持的标准变量目录（与 Dart/Rust 路径解析保持 1:1 对齐）。
const kPtiloPathVariables = <PtiloPathVariableSpec>[
  PtiloPathVariableSpec(
    raw: '{source}',
    labelZh: '来源',
    labelEn: 'Source',
    sampleValue: 'pixiv',
    icon: Icons.public_rounded,
    toneIndex: 0,
  ),
  PtiloPathVariableSpec(
    raw: '{artist}',
    labelZh: '画师',
    labelEn: 'Artist',
    sampleValue: '白面鸮画师',
    icon: Icons.brush_rounded,
    toneIndex: 1,
  ),
  PtiloPathVariableSpec(
    raw: '{artist_id}',
    labelZh: '画师ID',
    labelEn: 'Artist ID',
    sampleValue: '29371886',
    icon: Icons.badge_outlined,
    toneIndex: 1,
  ),
  PtiloPathVariableSpec(
    raw: '{id}',
    labelZh: '作品ID',
    labelEn: 'Work ID',
    sampleValue: '123456',
    icon: Icons.tag_rounded,
    toneIndex: 2,
  ),
  PtiloPathVariableSpec(
    raw: '{title}',
    labelZh: '标题',
    labelEn: 'Title',
    sampleValue: '夏夜星轨',
    icon: Icons.title_rounded,
    toneIndex: 0,
  ),
  PtiloPathVariableSpec(
    raw: '{page}',
    labelZh: '页码',
    labelEn: 'Page',
    sampleValue: '1',
    icon: Icons.layers_outlined,
    toneIndex: 2,
  ),
  PtiloPathVariableSpec(
    raw: '{ext}',
    labelZh: '后缀',
    labelEn: 'Ext',
    sampleValue: 'png',
    icon: Icons.insert_drive_file_outlined,
    toneIndex: 1,
  ),
];

/// 常用一键预设模板。
class PtiloPathPreset {
  const PtiloPathPreset({
    required this.id,
    required this.labelZh,
    required this.labelEn,
    required this.template,
    required this.icon,
  });

  final String id;
  final String labelZh;
  final String labelEn;
  final String template;
  final IconData icon;

  String label(BuildContext context) => ptiloL10n(context, labelZh, labelEn);
}

const kPtiloPathPresets = <PtiloPathPreset>[
  PtiloPathPreset(
    id: 'source_artist',
    labelZh: '来源 / 画师',
    labelEn: 'Source / Artist',
    template: '{source}/{artist}/{id}_{title}_p{page}.{ext}',
    icon: Icons.account_tree_outlined,
  ),
  PtiloPathPreset(
    id: 'artist_folder',
    labelZh: '画师目录',
    labelEn: 'By Artist',
    template: '{artist}_{artist_id}/{id}_{title}_p{page}.{ext}',
    icon: Icons.folder_shared_outlined,
  ),
  PtiloPathPreset(
    id: 'flat_clean',
    labelZh: '扁平极简',
    labelEn: 'Flat Clean',
    template: '{id}_{title}_p{page}.{ext}',
    icon: Icons.view_stream_outlined,
  ),
  PtiloPathPreset(
    id: 'id_only',
    labelZh: '纯 ID 归档',
    labelEn: 'ID Only',
    template: '{source}/{id}_p{page}.{ext}',
    icon: Icons.pin_outlined,
  ),
];

const kPtiloDefaultPathTemplate = '{source}/{artist}/{id}_{title}_p{page}.{ext}';

/// 单个路径 Token 模型（支持精确无损往返序列化）。
class PtiloPathToken {
  const PtiloPathToken({
    required this.uid,
    required this.kind,
    required this.raw,
  });

  final int uid;
  final PtiloPathTokenKind kind;
  final String raw;

  PtiloPathToken copyWith({String? raw, PtiloPathTokenKind? kind}) =>
      PtiloPathToken(
        uid: uid,
        kind: kind ?? this.kind,
        raw: raw ?? this.raw,
      );
}

/// 查找变量定义（兼容 `{author}` / `{work_id}` 等历史别名）。
PtiloPathVariableSpec? findPtiloPathVariableSpec(String raw) {
  final normalized = switch (raw) {
    '{author}' => '{artist}',
    '{work_id}' => '{id}',
    _ => raw,
  };
  for (final spec in kPtiloPathVariables) {
    if (spec.raw == normalized) return spec;
  }
  return null;
}

/// 将模板字符串解析为有序 Token 列表。
List<PtiloPathToken> parsePtiloPathTemplate(
  String template, {
  required int Function() nextUid,
}) {
  final tokens = <PtiloPathToken>[];
  final buffer = StringBuffer();

  void flushLiteral() {
    if (buffer.isEmpty) return;
    tokens.add(
      PtiloPathToken(
        uid: nextUid(),
        kind: PtiloPathTokenKind.literal,
        raw: buffer.toString(),
      ),
    );
    buffer.clear();
  }

  var i = 0;
  while (i < template.length) {
    final ch = template[i];
    if (ch == '{') {
      // 支持嵌套大括号（如条件块 `{?_p=1:_p{page}}`）
      var depth = 0;
      var end = -1;
      for (var j = i; j < template.length; j++) {
        if (template[j] == '{') depth++;
        if (template[j] == '}') {
          depth--;
          if (depth == 0) {
            end = j;
            break;
          }
        }
      }
      if (end > i) {
        flushLiteral();
        tokens.add(
          PtiloPathToken(
            uid: nextUid(),
            kind: PtiloPathTokenKind.variable,
            raw: template.substring(i, end + 1),
          ),
        );
        i = end + 1;
        continue;
      }
    }
    if (ch == '/') {
      flushLiteral();
      tokens.add(
        PtiloPathToken(
          uid: nextUid(),
          kind: PtiloPathTokenKind.folder,
          raw: '/',
        ),
      );
      i++;
      continue;
    }
    if (ch == '_' || ch == '-' || ch == '.') {
      flushLiteral();
      tokens.add(
        PtiloPathToken(
          uid: nextUid(),
          kind: PtiloPathTokenKind.separator,
          raw: ch,
        ),
      );
      i++;
      continue;
    }
    buffer.write(ch);
    i++;
  }
  flushLiteral();
  return tokens;
}

String serializePtiloPathTokens(List<PtiloPathToken> tokens) =>
    tokens.map((t) => t.raw).join();

/// 预览路径解析结果（拆分自动前缀目录、模板目录与最终文件名）。
class PtiloPathPreviewResult {
  const PtiloPathPreviewResult({
    required this.autoPrefixFolders,
    required this.templateFolders,
    required this.fileName,
  });

  final List<String> autoPrefixFolders;
  final List<String> templateFolders;
  final String fileName;

  String get fullPath {
    final parts = [...autoPrefixFolders, ...templateFolders, fileName]
        .where((s) => s.isNotEmpty)
        .toList(growable: false);
    return parts.join('/');
  }
}

/// 根据当前模板与可选下载设置实时生成路径预览。
PtiloPathPreviewResult buildPtiloPathPreview(
  String template, {
  PtiloSettingsStore? settingsStore,
  bool pageFrom1 = true,
  bool padZero = false,
}) {
  final effectivePageFrom1 =
      settingsStore?.boolValue('download.pageIndexFrom1', pageFrom1) ??
      pageFrom1;
  final effectivePadZero =
      settingsStore?.boolValue('download.padPageNumber', padZero) ?? padZero;
  final r18Split = settingsStore?.boolValue('download.r18DivideSave', false) ??
      false;
  final aiSplit =
      settingsStore?.boolValue(
        'download.AIDivideSave',
        settingsStore.boolValue('download.aiDivideSave', false),
      ) ??
      false;
  final dateMode =
      settingsStore?.stringValue('download.dateGroupingMode', 'NONE') ?? 'NONE';
  final dateSource =
      settingsStore?.stringValue('download.dateGroupingSource', 'DOWNLOADED') ??
      'DOWNLOADED';
  final subfolder =
      settingsStore?.boolValue('download.createIllustSubfolder', false) ??
      false;

  final autoPrefixes = <String>[];
  if (r18Split) autoPrefixes.add('R18');
  if (aiSplit) autoPrefixes.add('AI');
  final dateParts = dateSource == 'CREATED'
      ? ('2026', '11', '28')
      : ('2026', '12', '11');
  switch (dateMode) {
    case 'YEAR':
      autoPrefixes.add(dateParts.$1);
    case 'YEAR_MONTH':
      autoPrefixes.addAll([dateParts.$1, dateParts.$2]);
    case 'YEAR_MONTH_DAY':
      autoPrefixes.addAll([dateParts.$1, dateParts.$2, dateParts.$3]);
  }
  if (subfolder) autoPrefixes.add('123456_夏夜星轨');

  final pageNum = effectivePageFrom1 ? 1 : 0;
  final pageStr = effectivePadZero
      ? pageNum.toString().padLeft(2, '0')
      : '$pageNum';

  final effectiveTemplate = template.trim().isEmpty
      ? kPtiloDefaultPathTemplate
      : template.trim();

  var resolved = effectiveTemplate
      .replaceAll('{source}', 'pixiv')
      .replaceAll('{artist}', '白面鸮画师')
      .replaceAll('{author}', '白面鸮画师')
      .replaceAll('{artist_id}', '29371886')
      .replaceAll('{id}', '123456')
      .replaceAll('{work_id}', '123456')
      .replaceAll('{title}', '夏夜星轨')
      .replaceAll('{page:000}', pageNum.toString().padLeft(3, '0'))
      .replaceAll('{page}', pageStr)
      .replaceAll('{ext}', 'png');

  // 简单预览条件块 `{?_p=1:_p1}` -> `_p1`
  resolved = resolved.replaceAllMapped(
    RegExp(r'\{\?[^:}]+:([^}]+)\}'),
    (m) => m.group(1) ?? '',
  );

  final segments = resolved
      .split('/')
      .map((s) => s.trim())
      .where((s) => s.isNotEmpty)
      .toList(growable: false);

  if (segments.isEmpty) {
    return PtiloPathPreviewResult(
      autoPrefixFolders: autoPrefixes,
      templateFolders: const [],
      fileName: '123456_p$pageStr.png',
    );
  }
  return PtiloPathPreviewResult(
    autoPrefixFolders: autoPrefixes,
    templateFolders: segments.length > 1
        ? segments.sublist(0, segments.length - 1)
        : const [],
    fileName: segments.last,
  );
}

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
    _tokens = [
      ..._tokens.sublist(0, idx),
      token,
      ..._tokens.sublist(idx),
    ];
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
            AnimatedSize(
              duration: const Duration(milliseconds: 220),
              curve: Curves.easeOutCubic,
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
            AnimatedSize(
              duration: const Duration(milliseconds: 220),
              curve: Curves.easeOutCubic,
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
      crossAxisAlignment: CrossAxisAlignment.center,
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
              Row(
                children: [
                  Flexible(
                    child: Text(
                      ptiloL10n(
                        context,
                        '下载路径规划器',
                        'Download Path Planner',
                      ),
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: tt.titleMedium?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  AnimatedContainer(
                    duration: const Duration(milliseconds: 180),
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
              const SizedBox(height: 2),
              Text(
                ptiloL10n(
                  context,
                  '点选变量标签即可拼接目录与文件名，移动端无需手敲花括号',
                  'Tap variable pills to compose folders & filenames effortlessly',
                ),
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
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
                onTap: () => _insertToken(PtiloPathTokenKind.variable, spec.raw),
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
          icon: GlyphIcon(
            AppGlyphs.check,
            size: 16,
            color: scheme.onPrimary,
          ),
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

class _PreviewSegmentPill extends StatelessWidget {
  const _PreviewSegmentPill({
    required this.icon,
    required this.label,
    required this.bg,
    required this.fg,
    this.bold = false,
  });

  final IconData icon;
  final String label;
  final Color bg;
  final Color fg;
  final bool bold;

  @override
  Widget build(BuildContext context) {
    final tt = Theme.of(context).textTheme;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(10),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          VenireAutoGlyphIcon.fromIconData(icon, size: 13, color: fg),
          const SizedBox(width: 4),
          Flexible(
            child: Text(
              label,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: tt.labelSmall?.copyWith(
                color: fg,
                fontWeight: bold ? FontWeight.w800 : FontWeight.w700,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _PresetPillButton extends StatelessWidget {
  const _PresetPillButton({
    required this.preset,
    required this.selected,
    required this.onTap,
  });

  final PtiloPathPreset preset;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final bg = selected
        ? scheme.primaryContainer
        : scheme.surfaceContainerHigh;
    final fg = selected
        ? scheme.onPrimaryContainer
        : scheme.onSurfaceVariant;

    return AnimatedContainer(
      duration: const Duration(milliseconds: 180),
      curve: Curves.easeOutCubic,
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(selected ? 14 : 999),
      ),
      child: Material(
        type: MaterialType.transparency,
        child: InkWell(
          borderRadius: BorderRadius.circular(selected ? 14 : 999),
          onTap: onTap,
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 7),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                VenireAutoGlyphIcon.fromIconData(
                  preset.icon,
                  size: 14,
                  color: fg,
                ),
                const SizedBox(width: 5),
                Text(
                  preset.label(context),
                  style: tt.labelMedium?.copyWith(
                    color: fg,
                    fontWeight: selected ? FontWeight.w800 : FontWeight.w600,
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _ComposerTokenChip extends StatelessWidget {
  const _ComposerTokenChip({
    super.key,
    required this.token,
    required this.selected,
    required this.onTap,
    required this.onDelete,
  });

  final PtiloPathToken token;
  final bool selected;
  final VoidCallback onTap;
  final VoidCallback onDelete;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    late final Color bg;
    late final Color fg;
    IconData? icon;
    late final String title;
    String? subTag;

    switch (token.kind) {
      case PtiloPathTokenKind.variable:
        final spec = findPtiloPathVariableSpec(token.raw);
        icon = spec?.icon ?? Icons.data_object_rounded;
        title = spec?.label(context) ?? token.raw;
        subTag = spec != null ? token.raw : null;
        if (selected) {
          bg = scheme.primary;
          fg = scheme.onPrimary;
        } else {
          switch (spec?.toneIndex ?? 0) {
            case 1:
              bg = scheme.secondaryContainer;
              fg = scheme.onSecondaryContainer;
            case 2:
              bg = scheme.tertiaryContainer;
              fg = scheme.onTertiaryContainer;
            default:
              bg = scheme.primaryContainer;
              fg = scheme.onPrimaryContainer;
          }
        }
      case PtiloPathTokenKind.folder:
        icon = Icons.folder_open_rounded;
        title = '/';
        bg = selected ? scheme.tertiary : scheme.tertiaryContainer;
        fg = selected ? scheme.onTertiary : scheme.onTertiaryContainer;
      case PtiloPathTokenKind.separator:
        title = token.raw;
        bg = selected ? scheme.primary : scheme.surfaceContainerHigh;
        fg = selected ? scheme.onPrimary : scheme.onSurface;
      case PtiloPathTokenKind.literal:
        title = token.raw;
        bg = selected ? scheme.secondary : scheme.surfaceContainerHighest;
        fg = selected ? scheme.onSecondary : scheme.onSurface;
    }

    // M3E 选中形态变形：pill -> squircle (12px)
    final radius = BorderRadius.circular(
      selected
          ? 12
          : token.kind == PtiloPathTokenKind.separator
          ? 10
          : 999,
    );

    return AnimatedContainer(
      duration: const Duration(milliseconds: 180),
      curve: Curves.easeOutCubic,
      decoration: BoxDecoration(color: bg, borderRadius: radius),
      child: Material(
        type: MaterialType.transparency,
        child: InkWell(
          borderRadius: radius,
          onTap: onTap,
          child: Padding(
            padding: EdgeInsets.symmetric(
              horizontal: token.kind == PtiloPathTokenKind.separator ? 10 : 11,
              vertical: 8,
            ),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                if (icon != null) ...[
                  VenireAutoGlyphIcon.fromIconData(icon, size: 14, color: fg),
                  const SizedBox(width: 5),
                ],
                Text(
                  title,
                  style: tt.labelMedium?.copyWith(
                    color: fg,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                if (subTag != null) ...[
                  const SizedBox(width: 4),
                  Text(
                    subTag,
                    style: tt.labelSmall?.copyWith(
                      color: fg.withValues(alpha: 0.72),
                      fontSize: 10,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ],
                if (selected) ...[
                  const SizedBox(width: 6),
                  GestureDetector(
                    behavior: HitTestBehavior.opaque,
                    onTap: onDelete,
                    child: GlyphIcon(AppGlyphs.close, size: 14, color: fg),
                  ),
                ],
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _ActionPill extends StatelessWidget {
  const _ActionPill({
    super.key,
    required this.icon,
    required this.label,
    required this.onTap,
    this.enabled = true,
    this.destructive = false,
  });

  final IconData icon;
  final String label;
  final VoidCallback onTap;
  final bool enabled;
  final bool destructive;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final bg = !enabled
        ? scheme.surfaceContainerHigh.withValues(alpha: 0.45)
        : destructive
        ? scheme.errorContainer
        : scheme.surfaceContainerLowest;
    final fg = !enabled
        ? scheme.onSurfaceVariant.withValues(alpha: 0.45)
        : destructive
        ? scheme.onErrorContainer
        : scheme.onSurface;

    return Material(
      color: bg,
      shape: const StadiumBorder(),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: enabled ? onTap : null,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 11, vertical: 7),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              VenireAutoGlyphIcon.fromIconData(icon, size: 14, color: fg),
              const SizedBox(width: 4),
              Text(
                label,
                style: tt.labelSmall?.copyWith(
                  color: fg,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _VariablePaletteChip extends StatelessWidget {
  const _VariablePaletteChip({
    super.key,
    required this.spec,
    required this.compact,
    required this.onTap,
  });

  final PtiloPathVariableSpec spec;
  final bool compact;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final (bg, fg) = switch (spec.toneIndex) {
      1 => (
        scheme.secondaryContainer.withValues(alpha: 0.72),
        scheme.onSecondaryContainer,
      ),
      2 => (
        scheme.tertiaryContainer.withValues(alpha: 0.72),
        scheme.onTertiaryContainer,
      ),
      _ => (
        scheme.primaryContainer.withValues(alpha: 0.72),
        scheme.onPrimaryContainer,
      ),
    };

    return Material(
      color: bg,
      shape: const StadiumBorder(),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: EdgeInsets.symmetric(
            horizontal: compact ? 11 : 12,
            vertical: compact ? 8 : 7,
          ),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              GlyphIcon(AppGlyphs.add, size: 14, color: fg),
              const SizedBox(width: 3),
              Text(
                spec.label(context),
                style: tt.labelMedium?.copyWith(
                  color: fg,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(width: 4),
              Text(
                spec.raw,
                style: tt.labelSmall?.copyWith(
                  color: fg.withValues(alpha: 0.72),
                  fontSize: 10,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _SeparatorPaletteChip extends StatelessWidget {
  const _SeparatorPaletteChip({
    super.key,
    required this.label,
    required this.onTap,
    this.icon,
    this.emphasized = false,
  });

  final String label;
  final VoidCallback onTap;
  final IconData? icon;
  final bool emphasized;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final bg = emphasized
        ? scheme.tertiaryContainer
        : scheme.surfaceContainerHigh;
    final fg = emphasized
        ? scheme.onTertiaryContainer
        : scheme.onSurface;

    return Material(
      color: bg,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (icon != null) ...[
                VenireAutoGlyphIcon.fromIconData(icon!, size: 14, color: fg),
                const SizedBox(width: 5),
              ],
              Text(
                label,
                style: tt.labelMedium?.copyWith(
                  color: fg,
                  fontWeight: FontWeight.w800,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
