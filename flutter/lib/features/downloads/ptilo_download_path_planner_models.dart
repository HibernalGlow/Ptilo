part of 'ptilo_download_path_planner_card.dart';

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

const kPtiloDefaultPathTemplate =
    '{source}/{artist}/{id}_{title}_p{page}.{ext}';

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
      PtiloPathToken(uid: uid, kind: kind ?? this.kind, raw: raw ?? this.raw);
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
    final parts = [
      ...autoPrefixFolders,
      ...templateFolders,
      fileName,
    ].where((s) => s.isNotEmpty).toList(growable: false);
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
  final r18Split =
      settingsStore?.boolValue('download.r18DivideSave', false) ?? false;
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
