import 'package:ptilo_flutter/workspace/ptilo_external_engine_resolver.dart';

/// 判断站点是否使用 Booru 标签搜索语义（下划线连接多词、空格分隔多标签）。
bool isBooruTagSearchSource(String sourceId) {
  final engine = ptiloResolveRustEngineForSource(sourceId);
  return engine == 'danbooru' || engine == 'gelbooru';
}

/// Booru 联想查询候选：包含发送给站点接口的词与用户原始输入的前缀操作符（`-` / `~`）。
final class PtiloBooruAutocompleteCandidate {
  const PtiloBooruAutocompleteCandidate({
    required this.query,
    this.operatorPrefix = '',
  });

  final String query;
  final String operatorPrefix;
}

/// 将 Booru 规范标签（如 `blue_eyes`、`-looking_at_viewer`）转换为可读展示文案（下划线显示为空格）。
/// 元标签（`order:score`、`rating:g,s`、`score:>=100`）与语法括号原样保留。
String formatBooruTagForDisplay(String rawTag) {
  final trimmed = rawTag.trim();
  if (trimmed.isEmpty) return rawTag;
  if (trimmed.contains(':') ||
      trimmed == '{' ||
      trimmed == '}' ||
      trimmed == '~' ||
      trimmed.startsWith('/')) {
    return trimmed;
  }
  return trimmed.replaceAll('_', ' ');
}

/// 将单个用户输入（可包含空格、前导 `-` / `~`）规范化为 Booru 协议标签（内部空格转为 `_`）。
String normalizeBooruSingleTagToken(String rawInput) {
  final trimmed = rawInput.trim().replaceFirst(RegExp(r'^#+'), '').trim();
  if (trimmed.isEmpty) return '';
  if (trimmed.startsWith('/')) return trimmed;
  final opMatch = RegExp(r'^([-~]+)\s*(.*)$').firstMatch(trimmed);
  final op = opMatch?.group(1) ?? '';
  final body = (opMatch?.group(2) ?? trimmed).trim();
  if (body.isEmpty) return '';
  if (body.contains(':')) return '$op$body';
  return '$op${body.replaceAll(RegExp(r'\s+'), '_')}';
}

/// 胶囊模式下解析单标签输入框内容：
/// - 若用户粘贴了完整的原始多标签/元标签语法（如 `1girl rating:g order:score`、`{ a ~ b }`、`blue_eyes blonde_hair`），
///   则按原始词元拆分保留；
/// - 否则按单个多词标签处理，将内部空格规范为下划线（如 `looking at viewer` → `['looking_at_viewer']`）。
List<String> parseBooruSingleTagInput(String rawInput) {
  final trimmed = rawInput.trim().replaceFirst(RegExp(r'^#+'), '').trim();
  if (trimmed.isEmpty) return const [];
  final parts = trimmed.split(RegExp(r'\s+')).where((e) => e.isNotEmpty).toList();
  if (parts.length <= 1) {
    final single = normalizeBooruSingleTagToken(trimmed);
    return single.isEmpty ? const [] : [single];
  }
  final looksLikeRawMultiTagQuery =
      trimmed.contains('{') ||
      trimmed.contains('}') ||
      parts.any((p) => p.contains(':')) ||
      parts.any((p) => p.contains('_')) ||
      parts.skip(1).any((p) => p.startsWith('-') || p.startsWith('~'));
  if (looksLikeRawMultiTagQuery) {
    return [
      for (final p in parts)
        if (p.trim().isNotEmpty) p.trim(),
    ];
  }
  final single = normalizeBooruSingleTagToken(trimmed);
  return single.isEmpty ? const [] : [single];
}

/// 将已提交胶囊列表与当前输入草稿合成为最终提交给站点的 Booru 查询串。
String composeBooruSearchQuery(
  List<String> committedChips, {
  String draft = '',
  bool chipMode = true,
}) {
  final tokens = <String>[];
  final seen = <String>{};
  void addToken(String token) {
    final clean = token.trim();
    if (clean.isNotEmpty && seen.add(clean)) {
      tokens.add(clean);
    }
  }

  for (final chip in committedChips) {
    addToken(chip);
  }
  if (draft.trim().isNotEmpty) {
    final parsed = chipMode
        ? parseBooruSingleTagInput(draft)
        : draft.trim().split(RegExp(r'\s+'));
    for (final t in parsed) {
      addToken(t);
    }
  }
  return tokens.join(' ');
}

/// 提取 Booru 站点联想候选词（支持胶囊模式与原始语法模式下的空格容错）：
/// - 胶囊模式：整段草稿作为单标签查询，内部空格自动转为 `_`（末尾空格补 `_` 如 `stirrup ` → `stirrup_`）；
/// - 原始语法模式：末尾空格时尝试 `lastWord_`；多词时优先尝试最后两词拼 `_`（`blue ey` → `blue_ey`），再回退末词 `ey`。
List<PtiloBooruAutocompleteCandidate> extractBooruAutocompleteCandidates(
  String rawInput, {
  required bool chipMode,
}) {
  if (rawInput.trim().isEmpty) return const [];
  final hasTrailingSpace = RegExp(r'\s$').hasMatch(rawInput);
  final trimmedLeft = rawInput.trimLeft().replaceFirst(RegExp(r'^#+'), '');
  if (trimmedLeft.trim().isEmpty) return const [];

  if (chipMode) {
    final opMatch = RegExp(r'^([-~]+)\s*(.*)$').firstMatch(trimmedLeft);
    final op = opMatch?.group(1) ?? '';
    final bodyRaw = opMatch?.group(2) ?? trimmedLeft;
    final bodyTrimmed = bodyRaw.trim();
    if (bodyTrimmed.isEmpty) return const [];
    if (bodyTrimmed.startsWith('/')) {
      return [PtiloBooruAutocompleteCandidate(query: bodyTrimmed, operatorPrefix: op)];
    }
    var normalized = bodyTrimmed.replaceAll(RegExp(r'\s+'), '_');
    if (hasTrailingSpace && !normalized.endsWith('_') && !normalized.contains(':')) {
      normalized = '${normalized}_';
    }
    return [PtiloBooruAutocompleteCandidate(query: normalized, operatorPrefix: op)];
  }

  final parts = trimmedLeft.trim().split(RegExp(r'\s+')).where((e) => e.isNotEmpty).toList();
  if (parts.isEmpty) return const [];

  (String op, String body) splitOp(String token) {
    final m = RegExp(r'^([-~]+)(.+)$').firstMatch(token);
    if (m != null) return (m.group(1)!, m.group(2)!);
    return ('', token);
  }

  if (hasTrailingSpace) {
    final (op, body) = splitOp(parts.last);
    if (body.isEmpty ||
        body.contains(':') ||
        body.contains('{') ||
        body.contains('}') ||
        RegExp(r'^\d+$').hasMatch(body)) {
      return const [];
    }
    final compound = body.endsWith('_') ? body : '${body}_';
    return [PtiloBooruAutocompleteCandidate(query: compound, operatorPrefix: op)];
  }

  final out = <PtiloBooruAutocompleteCandidate>[];
  final seen = <String>{};
  void add(String q, String op) {
    if (q.isNotEmpty && seen.add(q.toLowerCase())) {
      out.add(PtiloBooruAutocompleteCandidate(query: q, operatorPrefix: op));
    }
  }

  if (parts.length >= 2) {
    final prev = parts[parts.length - 2];
    final last = parts.last;
    final (prevOp, prevBody) = splitOp(prev);
    final (lastOp, lastBody) = splitOp(last);
    if (lastOp.isEmpty &&
        !prevBody.contains(':') &&
        !lastBody.contains(':') &&
        !prevBody.contains('{') &&
        !lastBody.contains('}')) {
      add('${prevBody}_$lastBody', prevOp);
    }
  }

  final (lastOp, lastBody) = splitOp(parts.last);
  add(lastBody, lastOp);
  return out;
}

/// 在原始语法模式下，将选中的联想标签替换进草稿：
/// 若末尾 2~3 个以空格分隔的词拼成 `_` 后匹配选中标签的前缀/子串（如 `1girl blue ey` 选中 `blue_eyes`），
/// 则整体替换这几个词，避免变成 `1girl blue blue_eyes`。
String replaceBooruAutocompleteInRawQuery(String rawInput, String selectedTag) {
  final cleanTag = selectedTag.trim().replaceFirst(RegExp(r'^#+'), '').trim();
  if (cleanTag.isEmpty) return rawInput.trim();
  final trimmed = rawInput.trim();
  if (trimmed.isEmpty) return cleanTag;

  final hasTrailingSpace = RegExp(r'\s$').hasMatch(rawInput);
  final parts = trimmed.split(RegExp(r'\s+')).where((e) => e.isNotEmpty).toList();
  if (parts.isEmpty) return cleanTag;

  final lowerTag = cleanTag.toLowerCase();
  final hasExplicitOp = cleanTag.startsWith('-') || cleanTag.startsWith('~');

  (String op, String body) splitOp(String token) {
    final m = RegExp(r'^([-~]+)(.+)$').firstMatch(token);
    if (m != null) return (m.group(1)!, m.group(2)!);
    return ('', token);
  }

  if (hasTrailingSpace) {
    final (op, body) = splitOp(parts.last);
    final probe = '${body}_'.toLowerCase();
    if (!body.contains(':') && lowerTag.contains(probe)) {
      final prefixTokens = parts.sublist(0, parts.length - 1);
      final inserted = hasExplicitOp ? cleanTag : '$op$cleanTag';
      return [...prefixTokens, inserted].join(' ');
    }
    return [...parts, cleanTag].join(' ');
  }

  final maxSpan = parts.length >= 3 ? 3 : parts.length;
  for (var span = maxSpan; span >= 2; span--) {
    final tail = parts.sublist(parts.length - span);
    final (firstOp, firstBody) = splitOp(tail.first);
    if (tail.any((t) => t.contains(':')) ||
        tail.skip(1).any((t) => t.startsWith('-') || t.startsWith('~'))) {
      continue;
    }
    final joined = [firstBody, ...tail.skip(1)].join('_').toLowerCase();
    if (lowerTag.contains(joined)) {
      final prefixTokens = parts.sublist(0, parts.length - span);
      final inserted = hasExplicitOp ? cleanTag : '$firstOp$cleanTag';
      return [...prefixTokens, inserted].join(' ');
    }
  }

  final (lastOp, _) = splitOp(parts.last);
  final prefixTokens = parts.sublist(0, parts.length - 1);
  final inserted = hasExplicitOp ? cleanTag : '$lastOp$cleanTag';
  return [...prefixTokens, inserted].join(' ');
}

/// 在胶囊模式下选中/追加联想标签：保留当前草稿里的前导 `-`/`~` 操作符并合并进已选胶囊。
List<String> commitBooruAutocompleteToChips({
  required List<String> committedChips,
  required String currentDraft,
  required String selectedTag,
}) {
  final cleanTag = selectedTag.trim().replaceFirst(RegExp(r'^#+'), '').trim();
  if (cleanTag.isEmpty) return List<String>.of(committedChips);
  final hasExplicitOp = cleanTag.startsWith('-') || cleanTag.startsWith('~');
  final opMatch = RegExp(r'^([-~]+)').firstMatch(currentDraft.trimLeft());
  final op = hasExplicitOp ? '' : (opMatch?.group(1) ?? '');
  final token = '$op$cleanTag';
  final next = List<String>.of(committedChips);
  if (!next.contains(token)) next.add(token);
  return next;
}
