import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import 'package:ptilo_flutter/core/ptilo_lru_cache.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_dictionary_helper.dart';
import 'package:ptilo_flutter/features/detail/ptilo_tag_category_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_tag_meaning_sheet.dart';
import 'package:ptilo_flutter/features/detail/translation/ptilo_detail_translation_scope.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_engine_resolver.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 解析搜索图源 ID 对应的离线词典命名空间与可选子服务（如 `pawchive:fanbox`）。
({String siteNamespace, String? service}) ptiloResolveSearchDictionaryScope(
  String sourceId,
) {
  final raw = sourceId.trim().toLowerCase();
  if (raw.isEmpty || raw == 'pixiv' || raw == 'all_prisma') {
    return (siteNamespace: 'pixiv', service: null);
  }
  if (raw.contains(':')) {
    final parts = raw.split(':');
    final head = parts.first.trim();
    final tail = parts.sublist(1).join(':').trim();
    final mapped = ptiloResolveRustEngineForSource(head) ?? head;
    return (
      siteNamespace: mapped.isEmpty ? 'pixiv' : mapped,
      service: tail.isEmpty ? null : tail,
    );
  }
  final engine = ptiloResolveRustEngineForSource(raw);
  return (siteNamespace: engine ?? raw, service: null);
}

/// 去掉前导 `#` 与首尾空白，作为词典/翻译查询键。
String ptiloSearchCleanTerm(String raw) {
  final trimmed = raw.trim();
  if (trimmed.isEmpty) return '';
  final stripped = trimmed.replaceFirst(RegExp(r'^#+'), '').trim();
  return stripped.isEmpty ? trimmed : stripped;
}

typedef _SearchDictKey = (String site, String service, String tag);

@immutable
final class _SearchDictEntry {
  const _SearchDictEntry({
    this.displayName,
    this.origin,
    this.categories = const <String>[],
  });

  static const miss = _SearchDictEntry();

  final String? displayName;
  final String? origin;
  final List<String> categories;

  bool get hasTranslation => displayName != null && displayName!.isNotEmpty;
}

final class _SearchDictionarySession extends ChangeNotifier {
  final entries = PtiloLruMap<_SearchDictKey, _SearchDictEntry>(
    maxEntries: 4096,
  );
  final inFlight = <_SearchDictKey, Future<void>>{};

  void notifyUpdated() => notifyListeners();
}

@immutable
final class PtiloSearchDictionarySnapshot {
  const PtiloSearchDictionarySnapshot({
    required this.tagTranslations,
    required this.tagOrigins,
    required this.tagCategories,
    required this.fallbackTexts,
  });

  final Map<String, String> tagTranslations;
  final Map<String, PtiloTagTranslationOrigin> tagOrigins;
  final Map<String, List<String>> tagCategories;
  final List<String> fallbackTexts;
}

/// 搜索界面共享的离线标签词典缓存（按 `PtiloCoreClient` 维度跨页面/气泡复用）：
/// - 命中与未命中均写入 LRU 缓存，避免重建时重复请求 Rust；
/// - `syncTerms` 仅针对缓存缺失且未在途的词条发起增量批量查询；
/// - 词典百科覆写后支持单词条精准失效与增量刷新。
final class PtiloSearchDictionaryCache {
  PtiloSearchDictionaryCache._();

  static final _sessions = Expando<_SearchDictionarySession>();

  static _SearchDictionarySession _sessionFor(PtiloCoreClient client) =>
      _sessions[client] ??= _SearchDictionarySession();

  static Listenable listenableFor(PtiloCoreClient client) =>
      _sessionFor(client);

  static void clearCache(PtiloCoreClient client) {
    final session = _sessions[client];
    if (session == null) return;
    session.entries.clear();
    session.inFlight.clear();
    session.notifyUpdated();
  }

  /// 单个标签在词典中被用户修改或覆写时，仅驱逐该词条并增量拉取最新释义。
  static void invalidateTagForClient(
    PtiloCoreClient client, {
    required String siteNamespace,
    String? service,
    required String rawTag,
  }) {
    final clean = ptiloSearchCleanTerm(rawTag);
    if (clean.isEmpty) return;
    final session = _sessions[client];
    if (session == null) return;
    final svc = service?.trim() ?? '';
    session.entries.remove((siteNamespace, svc, clean));
    if (rawTag.trim() != clean) {
      session.entries.remove((siteNamespace, svc, rawTag.trim()));
    }
    session.notifyUpdated();
    syncTerms(
      client: client,
      siteNamespace: siteNamespace,
      service: service,
      terms: [clean],
    );
  }

  static final _whitespaceRe = RegExp(r'\s+');
  static const _operators = {'OR', 'AND', 'NOT', '(', ')', '-', '~', '+'};

  static String? _extractLookupSubToken(String token) {
    final t = token.trim();
    if (t.isEmpty || _operators.contains(t.toUpperCase())) return null;
    if (t.contains(':')) return null; // rating:safe / score:>100 / order:rank
    final stripped = t.replaceFirst(RegExp(r'^[-~+#]+'), '').trim();
    if (stripped.isEmpty || stripped.length <= 1 && RegExp(r'^[()]+$').hasMatch(stripped)) {
      return null;
    }
    return stripped;
  }

  static List<String> _expandTokensForLookup(Iterable<String> terms) {
    final seen = <String>{};
    final out = <String>[];
    void add(String value) {
      if (value.isNotEmpty && seen.add(value)) out.add(value);
    }

    for (final raw in terms) {
      final clean = ptiloSearchCleanTerm(raw);
      if (clean.isEmpty) continue;
      add(clean);
      if (_whitespaceRe.hasMatch(clean)) {
        for (final part in clean.split(_whitespaceRe)) {
          final sub = _extractLookupSubToken(part);
          if (sub != null) add(sub);
        }
      }
    }
    return out;
  }

  /// 增量同步缺失词条：仅把缓存未命中且未在途的标签送入离线词典查询。
  static Future<void> syncTerms({
    required PtiloCoreClient client,
    required String siteNamespace,
    String? service,
    required Iterable<String> terms,
  }) async {
    final session = _sessionFor(client);
    final svc = service?.trim() ?? '';
    final candidates = _expandTokensForLookup(terms);
    if (candidates.isEmpty) return;

    final missing = <String>[];
    final completed = Completer<void>();
    final awaiting = <Future<void>>{};
    for (final tag in candidates) {
      final key = (siteNamespace, svc, tag);
      if (session.entries.containsKey(key)) continue;
      if (session.inFlight[key] case final prior?) {
        awaiting.add(prior);
        continue;
      }
      session.inFlight[key] = completed.future;
      missing.add(tag);
    }
    if (missing.isEmpty) {
      await Future.wait(awaiting);
      return;
    }

    try {
      final res = await client.translateTagsBatch(
        site: siteNamespace,
        service: svc.isEmpty ? null : svc,
        tags: missing,
        allowOnlineLookup: false,
        allowLlmFallback: false,
      );
      final resolved = <String, _SearchDictEntry>{};
      for (final item in res.items) {
        final dn = item.displayName?.trim();
        final source = item.card?.preferredDisplay?.source.trim() ?? '';
        final cats = item.card?.categories ?? const <String>[];
        if ((dn != null && dn.isNotEmpty) || cats.isNotEmpty) {
          resolved[item.tag] = _SearchDictEntry(
            displayName: (dn != null && dn.isNotEmpty) ? dn : null,
            origin: source.isNotEmpty ? source : null,
            categories: cats,
          );
        }
      }
      for (final tag in missing) {
        final key = (siteNamespace, svc, tag);
        if (session.inFlight[key] != completed.future) continue;
        session.entries[key] = resolved[tag] ?? _SearchDictEntry.miss;
      }
    } catch (_) {
      // Leave failures uncached. Consumers may fall back to the next source.
    } finally {
      for (final tag in missing) {
        final key = (siteNamespace, svc, tag);
        if (session.inFlight[key] == completed.future) session.inFlight.remove(key);
      }
      completed.complete();
      session.notifyUpdated();
    }
    await Future.wait(awaiting);
  }

  /// 从缓存快照拼装供 [PtiloDetailTranslationScope] 使用的译名、来源、分类与回退翻译文本。
  static PtiloSearchDictionarySnapshot resolveSnapshot({
    required PtiloCoreClient client,
    required String siteNamespace,
    String? service,
    required Iterable<String> terms,
    Map<String, String> officialTranslations = const <String, String>{},
  }) {
    final session = _sessionFor(client);
    final svc = service?.trim() ?? '';
    final tagTranslations = <String, String>{};
    final tagOrigins = <String, PtiloTagTranslationOrigin>{};
    final tagCategories = <String, List<String>>{};
    final fallbackTexts = <String>[];
    final seenFallback = <String>{};

    void recordFallback(String text) {
      if (text.isNotEmpty && seenFallback.add(text)) {
        fallbackTexts.add(text);
      }
    }

    for (final raw in terms) {
      final clean = ptiloSearchCleanTerm(raw);
      if (clean.isEmpty) continue;
      final exact = session.entries[(siteNamespace, svc, clean)];
      if (exact != null && exact.categories.isNotEmpty) {
        tagCategories[clean] = exact.categories;
        if (raw != clean) tagCategories[raw] = exact.categories;
      }

      if (exact != null && exact.hasTranslation) {
        tagTranslations[clean] = exact.displayName!;
        if (raw != clean) tagTranslations[raw] = exact.displayName!;
        if (exact.origin != null) {
          final origin = PtiloTagTranslationOrigin.dictionary(exact.origin);
          tagOrigins[clean] = origin;
          if (raw != clean) tagOrigins[raw] = origin;
        }
        continue;
      }

      // 多词组合搜索（如 `blue_archive swimsuit`）：逐词尝试离线词典命中并拼装。
      if (_whitespaceRe.hasMatch(clean)) {
        final parts = clean.split(_whitespaceRe);
        var hitAny = false;
        String? firstOrigin;
        final mergedCats = <String>[];
        final seenCats = <String>{};
        final translatedParts = <String>[];
        for (final part in parts) {
          final sub = _extractLookupSubToken(part);
          if (sub == null) {
            translatedParts.add(part);
            continue;
          }
          final subEntry = session.entries[(siteNamespace, svc, sub)];
          if (subEntry != null) {
            for (final cat in subEntry.categories) {
              if (seenCats.add(cat)) mergedCats.add(cat);
            }
          }
          if (subEntry != null && subEntry.hasTranslation) {
            hitAny = true;
            firstOrigin ??= subEntry.origin;
            final prefixLen = part.length - sub.length;
            final prefix = prefixLen > 0 ? part.substring(0, prefixLen) : '';
            translatedParts.add('$prefix${subEntry.displayName!}');
          } else {
            translatedParts.add(part);
          }
        }
        if (mergedCats.isNotEmpty) {
          tagCategories[clean] = mergedCats;
          if (raw != clean) tagCategories[raw] = mergedCats;
        }
        if (hitAny) {
          final assembled = translatedParts.join(' ');
          tagTranslations[clean] = assembled;
          if (raw != clean) tagTranslations[raw] = assembled;
          if (firstOrigin != null) {
            final origin = PtiloTagTranslationOrigin.dictionary(firstOrigin);
            tagOrigins[clean] = origin;
            if (raw != clean) tagOrigins[raw] = origin;
          }
          continue;
        }
      }

      final official =
          (officialTranslations[clean] ?? officialTranslations[raw])?.trim();
      if (official != null && official.isNotEmpty && official != clean) {
        tagTranslations[clean] = official;
        if (raw != clean) tagTranslations[raw] = official;
        tagOrigins[clean] = const PtiloTagTranslationOrigin.official();
        if (raw != clean) {
          tagOrigins[raw] = const PtiloTagTranslationOrigin.official();
        }
        continue;
      }

      recordFallback(clean);
    }

    return PtiloSearchDictionarySnapshot(
      tagTranslations: tagTranslations,
      tagOrigins: tagOrigins,
      tagCategories: tagCategories,
      fallbackTexts: fallbackTexts,
    );
  }
}

/// 为搜索页（历史、置顶、预设、收藏标签、热门趋势、联想、已选标签胶囊及本地热度预设）
/// 统一提供与详情页一致的词典百科作用域与增量翻译作用域。
class PtiloSearchTranslationHost extends StatefulWidget {
  const PtiloSearchTranslationHost({
    super.key,
    required this.controller,
    this.settingsStore,
    this.extraTerms = const <String>[],
    required this.builder,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore? settingsStore;
  final Iterable<String> extraTerms;
  final WidgetBuilder builder;

  @override
  State<PtiloSearchTranslationHost> createState() =>
      _PtiloSearchTranslationHostState();
}

class _PtiloSearchTranslationHostState
    extends State<PtiloSearchTranslationHost> {
  Listenable? _dictListenable;
  String _lastSyncDigest = '';

  @override
  void initState() {
    super.initState();
    _attachDictListener();
  }

  @override
  void didUpdateWidget(covariant PtiloSearchTranslationHost oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.controller.client != widget.controller.client) {
      _detachDictListener();
      _attachDictListener();
      _lastSyncDigest = '';
    }
  }

  @override
  void dispose() {
    _detachDictListener();
    super.dispose();
  }

  void _attachDictListener() {
    final listenable = PtiloSearchDictionaryCache.listenableFor(
      widget.controller.client,
    );
    _dictListenable = listenable;
    listenable.addListener(_onDictionaryChanged);
  }

  void _detachDictListener() {
    _dictListenable?.removeListener(_onDictionaryChanged);
    _dictListenable = null;
  }

  void _onDictionaryChanged() {
    if (mounted) setState(() {});
  }

  ({List<String> terms, Map<String, String> official}) _collectSearchTerms() {
    final c = widget.controller;
    final terms = <String>[];
    final seen = <String>{};
    final official = <String, String>{};

    void addTerm(String raw) {
      final clean = ptiloSearchCleanTerm(raw);
      if (clean.isNotEmpty && seen.add(clean)) {
        terms.add(clean);
      }
    }

    for (final term in c.pinnedKeywords) {
      addTerm(term);
    }
    for (final term in c.searchHistory) {
      addTerm(term);
    }
    for (final preset in c.searchPresets) {
      addTerm(preset.name);
      if (preset.query.trim().isNotEmpty && preset.query != preset.name) {
        addTerm(preset.query);
      }
    }
    for (final tag in c.tagsForSite(c.activeSearchSourceId)) {
      addTerm(tag);
    }
    for (final trend in c.trendingTags) {
      addTerm(trend.tag);
      final tr = trend.translatedName?.trim();
      if (tr != null && tr.isNotEmpty && tr != trend.tag) {
        official[ptiloSearchCleanTerm(trend.tag)] = tr;
      }
    }
    for (final sug in c.autocompleteTagSuggestions) {
      addTerm(sug.name);
      final tr = sug.translatedName?.trim();
      if (tr != null && tr.isNotEmpty && tr != sug.name) {
        official[ptiloSearchCleanTerm(sug.name)] = tr;
      }
    }
    for (final sug in c.autocompleteSuggestions) {
      addTerm(sug);
    }
    for (final extra in widget.extraTerms) {
      addTerm(extra);
    }
    return (terms: terms, official: official);
  }

  void _scheduleIncrementalSync(
    ({String siteNamespace, String? service}) scope,
    List<String> terms,
  ) {
    final digest =
        '${scope.siteNamespace}:${scope.service ?? ''}::${terms.length}::${terms.join('\u001f')}';
    if (digest == _lastSyncDigest) return;
    _lastSyncDigest = digest;
    unawaited(
      PtiloSearchDictionaryCache.syncTerms(
        client: widget.controller.client,
        siteNamespace: scope.siteNamespace,
        service: scope.service,
        terms: terms,
      ),
    );
  }

  Future<void> _inspectTag(
    BuildContext context,
    ({String siteNamespace, String? service}) scope,
    String rawTag,
  ) async {
    final clean = ptiloSearchCleanTerm(rawTag);
    if (clean.isEmpty) return;
    final mutated = await showPtiloTagMeaningSheet(
      context,
      client: widget.controller.client,
      siteNamespace: scope.siteNamespace,
      service: scope.service,
      rawTag: clean,
      settingsStore: widget.settingsStore,
    );
    if (mutated == true) {
      PtiloSearchDictionaryCache.invalidateTagForClient(
        widget.controller.client,
        siteNamespace: scope.siteNamespace,
        service: scope.service,
        rawTag: clean,
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final c = widget.controller;
    final scope = ptiloResolveSearchDictionaryScope(c.activeSearchSourceId);
    final collected = _collectSearchTerms();
    _scheduleIncrementalSync(scope, collected.terms);

    final snapshot = PtiloSearchDictionaryCache.resolveSnapshot(
      client: c.client,
      siteNamespace: scope.siteNamespace,
      service: scope.service,
      terms: collected.terms,

    );

    final store = widget.settingsStore;
    final target =
        store?.stringValue('novelReader.translateTargetLang', 'zh-CN') ??
        'zh-CN';
    final bilingual =
        store?.stringValue('novelReader.translateDisplayStyle', 'REPLACE') ==
        'BILINGUAL';

    return PtiloDetailDictionaryScope(
      onInspectTag: (rawTag) => _inspectTag(context, scope, rawTag),
      child: PtiloDetailTranslationScope(
        workKey: ('search', scope.siteNamespace, scope.service ?? ''),
        client: c.client,
        settingsStore: store,
        target: target,
        bilingual: bilingual,
        tagTranslations: collected.official,
        dictionaryTranslations: snapshot.tagTranslations,
        dictionaryPending: PtiloSearchDictionaryCache._sessionFor(c.client).inFlight.keys.any(
          (key) => key.$1 == scope.siteNamespace && key.$2 == (scope.service ?? ''),
        ),
        tagOrigins: snapshot.tagOrigins,
        tagCategories: snapshot.tagCategories,
        fields: {PtiloTranslationContext.tag: collected.terms},
        child: Builder(builder: widget.builder),
      ),
    );
  }
}

/// 在搜索展示位按详情页同等规则渲染词条/标签（使用标签的来源顺序与全局显示设置）。
String ptiloSearchDisplayTerm(
  BuildContext context,
  String rawTerm, {
  String? officialTranslation,
  String separator = ' / ',
}) {
  final clean = ptiloSearchCleanTerm(rawTerm);
  if (clean.isEmpty) return rawTerm;
  final displayed = PtiloDetailTranslationScope.displayTag(context, clean);
  if (displayed != clean) return displayed;
  final official = officialTranslation?.trim();
  if (official != null && official.isNotEmpty && official != clean) {
    return PtiloDetailTranslationScope.display(
      context,
      clean,
      knownTranslation: official,
      kind: PtiloTranslationContext.tag,
      separator: separator,
    );
  }
  return clean;
}

/// 提取词条的纯译名部分（用于联想列表第二行、趋势封面副标题等双行位）；未翻译时返回 null。
String? ptiloSearchSubtitleTranslation(
  BuildContext context,
  String rawTerm, {
  String? officialTranslation,
}) {
  final clean = ptiloSearchCleanTerm(rawTerm);
  if (clean.isEmpty) return null;
  final displayed = ptiloSearchDisplayTerm(
    context,
    clean,
    officialTranslation: officialTranslation,
    separator: ' / ',
  );
  if (displayed == clean) return null;
  final bilingualPrefix = '$clean / ';
  if (displayed.startsWith(bilingualPrefix)) {
    final tr = displayed.substring(bilingualPrefix.length).trim();
    return tr.isEmpty || tr == clean ? null : tr;
  }
  final suffix = ' / $clean';
  if (displayed.endsWith(suffix)) {
    return displayed.substring(0, displayed.length - suffix.length).trim();
  }
  return displayed;
}

/// 打开搜索词条对应的 5 概念标签词典百科/覆写面板（与详情页一致）。
void ptiloSearchInspectTag(BuildContext context, String rawTerm) {
  final inspect = PtiloDetailDictionaryScope.maybeOf(context);
  if (inspect == null) return;
  final clean = ptiloSearchCleanTerm(rawTerm);
  if (clean.isEmpty) return;
  unawaited(inspect(clean));
}

/// 搜索胶囊内的紧凑词典分类 + 译名来源徽标（无数据时零占位）。
class PtiloSearchTagMetaIcons extends StatelessWidget {
  const PtiloSearchTagMetaIcons({
    super.key,
    required this.rawTerm,
    required this.color,
    this.size = 12,
    this.showCategory = true,
  });

  final String rawTerm;
  final Color color;
  final double size;

  /// 已按分类分组展示时关闭胶囊内分类图标，避免与分组标题重复（与详情页一致）。
  final bool showCategory;

  @override
  Widget build(BuildContext context) {
    final clean = ptiloSearchCleanTerm(rawTerm);
    if (clean.isEmpty) return const SizedBox.shrink();
    final categories = showCategory
        ? PtiloDetailTranslationScope.categoryTokens(context, clean)
        : const <String>[];
    final origin = PtiloDetailTranslationScope.originOf(context, clean);
    if (categories.isEmpty && origin == null) return const SizedBox.shrink();
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        if (categories.isNotEmpty) ...[
          const SizedBox(width: 4),
          PtiloTagCategoryMark(tokens: categories, color: color, size: size),
        ],
        if (origin != null) ...[
          const SizedBox(width: 3),
          PtiloTagOriginBadge(origin: origin, color: color, size: size),
        ],
      ],
    );
  }
}
