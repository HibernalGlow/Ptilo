import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_side_detail/venire_side_detail.dart';
import 'package:ptilo_flutter/features/detail/ptilo_ai_compare_viewer.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_tabs_l10n.dart';
import 'package:ptilo_flutter/features/detail/ptilo_tag_meaning_sheet.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feature_dialogs.dart';
import 'package:ptilo_flutter/features/library/ptilo_bookmark_organize_sheet.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_translation_scope.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_engine_resolver.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 解析 [PtiloArtworkItem] 对应的词典命名空间与可选子服务（如 `pawchive/fanbox`）。
({String siteNamespace, String? service}) ptiloResolveDictionaryScope(
  PtiloArtworkItem art,
) {
  final rawSource = art.sourceId.trim().toLowerCase();
  if (rawSource.contains(':')) {
    final parts = rawSource.split(':');
    final head = parts.first.trim();
    final tail = parts.sublist(1).join(':').trim();
    final mapped = ptiloResolveRustEngineForSource(head) ?? head;
    return (siteNamespace: mapped, service: tail.isEmpty ? null : tail);
  }
  final engine = ptiloResolveRustEngineForSource(rawSource);
  if (engine == null) {
    return (
      siteNamespace: rawSource.isEmpty ? 'pixiv' : rawSource,
      service: null,
    );
  }
  return (siteNamespace: engine, service: null);
}

/// 通过 InheritedNotifier 为详情子卡片提供「点击查看词典 5 概念百科 / 覆写」与实时刷新的通道。
class PtiloDetailDictionaryScope extends InheritedWidget {
  const PtiloDetailDictionaryScope({
    super.key,
    required this.onInspectTag,
    required super.child,
  });

  final Future<void> Function(String rawTag) onInspectTag;

  static Future<void> Function(String rawTag)? maybeOf(BuildContext context) {
    return context
        .dependOnInheritedWidgetOfExactType<PtiloDetailDictionaryScope>()
        ?.onInspectTag;
  }

  @override
  bool updateShouldNotify(PtiloDetailDictionaryScope oldWidget) =>
      onInspectTag != oldWidget.onInspectTag;
}

/// 离线批量翻译缓存：
/// - 严格离线读取本地 3 层词典（`allowOnlineLookup: false, allowLlmFallback: false`）；
/// - 按作品签名去重，并与 Pixiv 原生 `tagDetails` 合并（词典锁定/手工/社区译名优先）。
class PtiloDetailDictionaryCache extends ChangeNotifier {
  String _signature = '';
  Map<String, String> _translations = const {};
  Map<String, List<String>> _categories = const {};
  Map<String, String> _origins = const {};

  Map<String, String> get translations => _translations;

  /// 词典为每个译名记录的来源（`user_manual` / `curated_community` …）。
  Map<String, String> get origins => _origins;

  /// 每个标签在词典里的分类 token（`character` / `game` / `anime` …）。
  /// 与译名同批返回，不额外发请求；未收录或未分类的标签不在此表中。
  Map<String, List<String>> get categories => _categories;

  void syncForArtwork({
    required PtiloCoreClient client,
    required PtiloArtworkItem artwork,
    bool force = false,
  }) {
    final cleanTags = artwork.tags
        .map((t) => t.trim())
        .where((t) => t.isNotEmpty)
        .toList(growable: false);
    final nextSig =
        '${artwork.sourceId}::${artwork.id}::${cleanTags.join('|')}';
    if (!force && nextSig == _signature) return;
    _signature = nextSig;
    if (cleanTags.isEmpty) {
      if (_translations.isNotEmpty ||
          _categories.isNotEmpty ||
          _origins.isNotEmpty) {
        _translations = const {};
        _categories = const {};
        _origins = const {};
        scheduleMicrotask(notifyListeners);
      }
      return;
    }
    final scope = ptiloResolveDictionaryScope(artwork);
    unawaited(
      _fetchOffline(
        client,
        scope.siteNamespace,
        scope.service,
        cleanTags,
        nextSig,
      ),
    );
  }

  Future<void> _fetchOffline(
    PtiloCoreClient client,
    String site,
    String? service,
    List<String> tags,
    String expectedSig,
  ) async {
    try {
      final res = await client.translateTagsBatch(
        site: site,
        service: service,
        tags: tags,
        allowOnlineLookup: false,
        allowLlmFallback: false,
      );
      if (expectedSig != _signature) return;
      final next = <String, String>{};
      final nextCategories = <String, List<String>>{};
      final nextOrigins = <String, String>{};
      for (final item in res.items) {
        final dn = item.displayName?.trim();
        if (dn != null && dn.isNotEmpty) {
          next[item.tag] = dn;
          final source = item.card?.preferredDisplay?.source.trim() ?? '';
          if (source.isNotEmpty) nextOrigins[item.tag] = source;
        }
        final tokens = item.card?.categories;
        if (tokens != null && tokens.isNotEmpty) {
          nextCategories[item.tag] = tokens;
        }
      }
      _translations = next;
      _categories = nextCategories;
      _origins = nextOrigins;
      notifyListeners();
    } catch (_) {
      // 离线词典尚未初始化或暂不可用时静默回退到 API 原生翻译。
    }
  }

  Map<String, String> mergeWithNative(Map<String, String> apiNative) => {
    ...apiNative,
    ..._translations,
  };
}

/// 打开详情标签百科并按需刷新详情离线译名缓存。
Future<void> openPtiloDetailTagMeaningSheet(
  BuildContext context, {
  required PtiloCoreClient client,
  required PtiloArtworkItem artwork,
  required String rawTag,
  PtiloSettingsStore? settingsStore,
  PtiloDetailDictionaryCache? cache,
}) async {
  final scope = ptiloResolveDictionaryScope(artwork);
  final mutated = await showPtiloTagMeaningSheet(
    context,
    client: client,
    siteNamespace: scope.siteNamespace,
    service: scope.service,
    rawTag: rawTag,
    settingsStore: settingsStore,
  );
  if (mutated == true) {
    cache?.syncForArtwork(client: client, artwork: artwork, force: true);
    PtiloSearchDictionaryCache.invalidateTagForClient(
      client,
      siteNamespace: scope.siteNamespace,
      service: scope.service,
      rawTag: rawTag,
    );
  }
}

/// 从作品详情打开收藏管理与 Agent 整理工作台弹窗。
Future<void> openPtiloDetailOrganizeSheet(
  BuildContext context,
  PtiloCoreClient client,
  PtiloArtworkItem artwork,
) {
  final scope = ptiloResolveDictionaryScope(artwork);
  return showPtiloBookmarkOrganizeSheet(
    context,
    client: client,
    sourceId: scope.siteNamespace,
    service: scope.service,
    workIds: [artwork.id],
    initialWorkTitle: artwork.title,
  );
}

/// 分发详情页扩展弹窗动作（AI 对比 / 以图搜图 / Agent 收藏整理），缩短宿主文件体积。
void ptiloDispatchDetailMoreDialogAction(
  BuildContext context, {
  required String action,
  required PtiloWorkspaceController controller,
  required PtiloArtworkItem artwork,
  required List<String> pageUrls,
  required int activePage,
  required void Function(PtiloArtworkItem work, {int page}) onOpenArtwork,
}) {
  final url = activePage >= 0 && activePage < pageUrls.length
      ? pageUrls[activePage]
      : artwork.previewUrl;
  switch (action) {
    case 'organize_bookmark':
      openPtiloDetailOrganizeSheet(context, controller.client, artwork);
    case 'ai_compare':
      showPtiloAiCompareDialog(
        context,
        title: artwork.displayTitle(
          controller.translationStyle,
          controller.translationEnabled,
        ),
        originalUrl: url,
        enhancedUrl: url,
        client: controller.client,
        fallbackTopColor: artwork.topColor,
        fallbackBottomColor: artwork.bottomColor,
      );
    case 'reverse_search':
      showPtiloReverseSearchDialog(
        context,
        artworkTitle: artwork.title,
        controller: controller,
        onOpenArtwork: (work) => onOpenArtwork(work, page: 0),
        authorName: artwork.artistName,
        dimensions: '${artwork.width} × ${artwork.height}',
        imageUrl: url,
      );
  }
}

List<VenireSideDetailTabMenuAction> ptiloBuildDetailTabMenuActions(
  BuildContext context, {
  required VenireSideDetailTab tab,
  required int index,
  required int total,
  required ValueChanged<String>? close,
  required ValueChanged<String>? closeOthers,
  required ValueChanged<String>? closeToRight,
  required VoidCallback? closeAll,
}) {
  final strings = context.detailStrings;
  return [
    if (close != null)
      VenireSideDetailTabMenuAction(
        id: 'close',
        label: strings.tabClose,
        icon: Icons.close_rounded,
        onInvoke: () => close(tab.id),
      ),
    if (closeOthers != null && total > 1)
      VenireSideDetailTabMenuAction(
        id: 'close_others',
        label: strings.tabCloseOthers,
        icon: Icons.close_fullscreen_rounded,
        dividerBefore: true,
        onInvoke: () => closeOthers(tab.id),
      ),
    if (closeToRight != null && index < total - 1)
      VenireSideDetailTabMenuAction(
        id: 'close_right',
        label: strings.tabCloseToRight,
        icon: Icons.keyboard_tab_rounded,
        onInvoke: () => closeToRight(tab.id),
      ),
    if (closeAll != null && total > 1)
      VenireSideDetailTabMenuAction(
        id: 'close_all',
        label: strings.tabCloseAll,
        icon: Icons.tab_unselected_rounded,
        danger: true,
        dividerBefore: true,
        onInvoke: closeAll,
      ),
  ];
}
