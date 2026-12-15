import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_sources_mixin.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 统一站点作用域信号（Single Source of Truth）：
/// 随当前激活的 [PtiloWorkspaceDef] 自动锁定到对应站点，供所有侧栏 Tab
/// （我的 / 收藏库 / 关注创作者 / 快速回顾 / 下载中心 / 数据中心）零复制地复用同一套组件。
@immutable
final class PtiloActiveSiteContext {
  const PtiloActiveSiteContext({
    required this.workspaceId,
    required this.sourceId,
    required this.engine,
    required this.displayName,
    this.subtitle = '',
    this.baseUrl = '',
    required this.archetype,
    this.accentColor,
    this.hasCredentials = false,
    this.credentialSummary = '',
    this.isMultiSource = false,
  });

  static const PtiloActiveSiteContext pixivDefault = PtiloActiveSiteContext(
    workspaceId: 'ptilo',
    sourceId: 'pixiv',
    engine: 'pixiv',
    displayName: 'Ptilo',
    subtitle: 'Pixiv 独立空间',
    baseUrl: 'https://www.pixiv.net',
    archetype: PtiloSiteArchetype.pixiv,
  );

  final String workspaceId;
  final String sourceId;
  final String engine;
  final String displayName;
  final String subtitle;
  final String baseUrl;
  final PtiloSiteArchetype archetype;
  final Color? accentColor;
  final bool hasCredentials;
  final String credentialSummary;
  final bool isMultiSource;

  bool get isPixiv =>
      archetype == PtiloSiteArchetype.pixiv && !isMultiSource;

  bool get isExternal => !isMultiSource && (isCreatorArchive || isBooru);

  bool get isCreatorArchive => archetype == PtiloSiteArchetype.creatorArchive;

  bool get isBooru => archetype == PtiloSiteArchetype.booru;

  bool get isRossi => shortSourceKey == 'rossi' || workspaceId == 'rossi';

  /// 标准化短键（例如 `booru.danbooru` -> `danbooru`，`pawchive` -> `pawchive`）。
  String get shortSourceKey => normalizeSourceKey(sourceId);

  static String normalizeSourceKey(String? raw) {
    var lower = (raw ?? '').trim().toLowerCase();
    if (lower.isEmpty || lower == 'pixiv') return 'pixiv';
    if (lower.startsWith('booru.')) lower = lower.substring('booru.'.length);
    if (lower.startsWith('prisma.')) lower = lower.substring('prisma.'.length);
    if (lower == 'pawarchive') return 'pawchive';
    return lower;
  }

  /// 判断任意 `sourceId` 是否属于当前激活站点。
  bool matchesSourceId(String? rawSourceId) {
    if (isMultiSource) return true;
    final incoming = normalizeSourceKey(rawSourceId);
    if (isPixiv) {
      return incoming == 'pixiv' || incoming.isEmpty;
    }
    final selfKey = shortSourceKey;
    final selfEngine = engine.trim().toLowerCase();
    if (incoming == selfKey) return true;
    if (selfEngine.isNotEmpty && incoming == selfEngine) return true;
    // 兼容 booru.danbooru / danbooru / danbooru_v2 等别名映射。
    final incomingEngine =
        PtiloExternalSourcesMixin.resolveRustEngineForSource(
          (rawSourceId ?? '').trim(),
        )?.toLowerCase();
    if (incomingEngine != null &&
        selfEngine.isNotEmpty &&
        incomingEngine == selfEngine &&
        (incoming == selfKey || incoming == selfEngine)) {
      return true;
    }
    return false;
  }

  /// 判断画师 ID（如 `artist:123`、`booru:pawchive:fanbox:99`、`booru:danbooru:tag`）
  /// 是否属于当前激活站点。
  bool matchesArtistId(String artistId) {
    final trimmed = artistId.trim();
    if (trimmed.isEmpty) return false;
    if (isMultiSource) return true;
    if (isPixiv) {
      if (trimmed.startsWith('booru:')) return false;
      return true;
    }
    if (!trimmed.toLowerCase().startsWith('booru:')) return false;
    final stripped = trimmed.substring('booru:'.length);
    final firstSegment = stripped.split(':').first.trim();
    return matchesSourceId(firstSegment);
  }

  bool matchesArtwork(PtiloArtworkItem art) => matchesSourceId(art.sourceId);

  bool matchesHistory(PtiloBrowseHistoryItem item) =>
      matchesSourceId(item.sourceId);

  bool matchesDownload(PtiloDownloadTaskSummary task) {
    if (isRossi) {
      return task.isFromRossi || matchesSourceId(task.sourceId);
    }
    return matchesSourceId(task.sourceId);
  }

  bool matchesKeepKey(String keepKey) {
    if (isMultiSource) return true;
    final idx = keepKey.indexOf(':');
    if (idx <= 0) return isPixiv;
    return matchesSourceId(keepKey.substring(0, idx));
  }

  /// 从当前激活的工作空间与控制器状态解析站点上下文。
  factory PtiloActiveSiteContext.resolve({
    required PtiloWorkspaceDef? workspace,
    required PtiloWorkspaceController controller,
  }) {
    if (workspace == null) {
      final profile = controller.resolvedActiveAccountProfile;
      return PtiloActiveSiteContext(
        workspaceId: 'ptilo',
        sourceId: 'pixiv',
        engine: 'pixiv',
        displayName: 'Ptilo',
        subtitle: 'Pixiv 独立空间',
        baseUrl: 'https://www.pixiv.net',
        archetype: PtiloSiteArchetype.pixiv,
        hasCredentials: profile.authenticated,
        credentialSummary: profile.authenticated ? '已登录 Pixiv' : '未登录 Pixiv',
      );
    }

    if (workspace.isStandaloneSite) {
      return PtiloActiveSiteContext(
        workspaceId: workspace.id,
        sourceId: workspace.id,
        engine: workspace.id,
        displayName: workspace.name,
        archetype: workspace.archetype,
      );
    }

    final enabled = workspace.enabledInstanceIds;
    final isMulti = enabled.length > 1;
    final rawSourceId =
        workspace.resolveDefaultSearchInstanceId() ??
        (enabled.isNotEmpty ? enabled.first : 'pixiv');
    final arch = workspace.archetype;

    if (arch == PtiloSiteArchetype.pixiv && !isMulti) {
      final profile = controller.resolvedActiveAccountProfile;
      return PtiloActiveSiteContext(
        workspaceId: workspace.id,
        sourceId: 'pixiv',
        engine: 'pixiv',
        displayName: workspace.name.isNotEmpty ? workspace.name : 'Ptilo',
        subtitle: workspace.subtitle.isNotEmpty
            ? workspace.subtitle
            : arch.subtitle,
        baseUrl: 'https://www.pixiv.net',
        archetype: PtiloSiteArchetype.pixiv,
        accentColor: workspace.resolvedAccentColor,
        hasCredentials: profile.authenticated,
        credentialSummary: profile.authenticated ? '已登录 Pixiv' : '未登录 Pixiv',
        isMultiSource: false,
      );
    }

    final source = controller.sourceRegistry.byId(rawSourceId);
    final creds = controller.sourceRegistry.credentialsFor(rawSourceId);
    final engine =
        PtiloExternalSourcesMixin.resolveRustEngineForSource(rawSourceId) ??
        rawSourceId;
    final resolvedBaseUrl = creds.customBaseUrl.trim().isNotEmpty
        ? creds.customBaseUrl.trim()
        : (source?.descriptor.baseUrl ?? '');
    final hasCookie = creds.cookie.trim().isNotEmpty;
    final hasApiKey = creds.apiKey.trim().isNotEmpty;
    final hasUser = creds.username.trim().isNotEmpty;
    final hasCreds = hasCookie || hasApiKey || hasUser;

    final credSummary = isMulti
        ? '聚合 ${enabled.length} 个图源'
        : hasCookie && (hasApiKey || hasUser)
        ? '已配置账号与 Cookie'
        : hasCookie
        ? '已配置 Cookie / 过盾会话'
        : (hasApiKey || hasUser)
        ? (hasUser ? '已登录 @${creds.username.trim()}' : '已配置 API Key')
        : '匿名浏览（可配置凭据解锁收藏/关注同步）';

    return PtiloActiveSiteContext(
      workspaceId: workspace.id,
      sourceId: rawSourceId,
      engine: engine,
      displayName: workspace.name.isNotEmpty
          ? workspace.name
          : (source?.descriptor.displayName ?? rawSourceId),
      subtitle: workspace.subtitle.isNotEmpty
          ? workspace.subtitle
          : arch.subtitle,
      baseUrl: resolvedBaseUrl,
      archetype: arch,
      accentColor: workspace.resolvedAccentColor,
      hasCredentials: hasCreds,
      credentialSummary: credSummary,
      isMultiSource: isMulti,
    );
  }

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is PtiloActiveSiteContext &&
          workspaceId == other.workspaceId &&
          sourceId == other.sourceId &&
          engine == other.engine &&
          displayName == other.displayName &&
          subtitle == other.subtitle &&
          baseUrl == other.baseUrl &&
          archetype == other.archetype &&
          accentColor == other.accentColor &&
          hasCredentials == other.hasCredentials &&
          credentialSummary == other.credentialSummary &&
          isMultiSource == other.isMultiSource;

  @override
  int get hashCode => Object.hash(
    workspaceId,
    sourceId,
    engine,
    displayName,
    subtitle,
    baseUrl,
    archetype,
    accentColor,
    hasCredentials,
    credentialSummary,
    isMultiSource,
  );
}

/// 挂载在工作台根部的站点上下文信号，任何子页面/小组件通过
/// `PtiloActiveSiteScope.of(context)` 自动获取并订阅当前激活站点。
class PtiloActiveSiteScope extends InheritedWidget {
  const PtiloActiveSiteScope({
    super.key,
    required this.site,
    required super.child,
  });

  final PtiloActiveSiteContext site;

  static PtiloActiveSiteContext? maybeOf(BuildContext context) => context
      .dependOnInheritedWidgetOfExactType<PtiloActiveSiteScope>()
      ?.site;

  static PtiloActiveSiteContext of(BuildContext context) =>
      maybeOf(context) ?? PtiloActiveSiteContext.pixivDefault;

  @override
  bool updateShouldNotify(PtiloActiveSiteScope oldWidget) =>
      site != oldWidget.site;
}

/// 统一的「仅看当前站点 / 全部站点」锁定胶囊，供收藏库、下载中心、数据中心等
/// 全局资产脊柱 Tab 复用，避免为每个站点重复开发页面。
class PtiloSiteScopeLockPill extends StatelessWidget {
  const PtiloSiteScopeLockPill({
    super.key,
    required this.site,
    required this.lockedToSite,
    required this.onToggle,
    this.compact = false,
  });

  final PtiloActiveSiteContext site;
  final bool lockedToSite;
  final VoidCallback onToggle;
  final bool compact;

  @override
  Widget build(BuildContext context) {
    if (site.isMultiSource) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    final accent = site.accentColor ?? scheme.primary;
    return VenireSelectablePill(
      key: const ValueKey('ptilo_site_scope_lock_pill'),
      selected: lockedToSite,
      icon: lockedToSite ? Icons.filter_alt_rounded : Icons.public_rounded,
      label: lockedToSite
          ? (compact ? site.displayName : '仅看 ${site.displayName}')
          : '全部站点',
      selectedColor: accent.withValues(alpha: 0.16),
      selectedForegroundColor: accent,
      onTap: onToggle,
    );
  }
}

/// 控制器上的统一站点作用域查询扩展，避免各页面重复写过滤与回退逻辑。
extension PtiloActiveSiteControllerQueries on PtiloWorkspaceController {
  List<PtiloArtworkItem> bookmarksForSite(PtiloActiveSiteContext site) {
    if (site.isPixiv) return activeBookmarkList;
    if (site.isMultiSource) {
      final seen = <String>{};
      return [
        for (final art in [...activeBookmarkList, ...externalBookmarkItems])
          if (seen.add('${art.sourceId}:${art.id}')) art,
      ];
    }
    final seen = <String>{};
    final out = <PtiloArtworkItem>[];
    for (final art in externalBookmarkItems) {
      if (site.matchesArtwork(art) && seen.add('${art.sourceId}:${art.id}')) {
        out.add(art);
      }
    }
    for (final art in knownArtworksPool) {
      if (bookmarkedIds.contains(art.id) &&
          site.matchesArtwork(art) &&
          seen.add('${art.sourceId}:${art.id}')) {
        out.add(art);
      }
    }
    return out;
  }

  List<PtiloArtworkItem> keptWorksForSite(
    PtiloActiveSiteContext site, {
    bool lockedToSite = true,
  }) {
    final allKept = knownArtworksPool
        .where((a) => isArtworkKept(a))
        .toList(growable: false);
    if (!lockedToSite || site.isMultiSource) return allKept;
    return [for (final a in allKept) if (site.matchesArtwork(a)) a];
  }

  int keptCountForSite(
    PtiloActiveSiteContext site, {
    bool lockedToSite = true,
  }) {
    if (!lockedToSite || site.isMultiSource) {
      return keptKeys.isNotEmpty ? keptKeys.length : keptIds.length;
    }
    if (site.isPixiv) {
      final byKey = keptKeys.where(site.matchesKeepKey).length;
      return byKey > 0 ? byKey : keptIds.length;
    }
    return keptKeys.where(site.matchesKeepKey).length;
  }

  List<PtiloBrowseHistoryItem> historyForSite(
    PtiloActiveSiteContext site, {
    bool lockedToSite = true,
  }) {
    if (!lockedToSite || site.isMultiSource) return browseHistory;
    return [for (final h in browseHistory) if (site.matchesHistory(h)) h];
  }

  List<PtiloDownloadTaskSummary> downloadsForSite(
    PtiloActiveSiteContext site, {
    bool lockedToSite = true,
  }) {
    if (!lockedToSite || site.isMultiSource) return downloadTasks;
    return [for (final t in downloadTasks) if (site.matchesDownload(t)) t];
  }

  Set<String> followedArtistsForSite(PtiloActiveSiteContext site) {
    if (site.isPixiv) {
      final fromFeed = <String>{
        for (final a in activeFollowingList) a.artistId,
      };
      if (fromFeed.isNotEmpty) return fromFeed;
      return {
        for (final id in followedArtistIds)
          if (site.matchesArtistId(id)) id,
      };
    }
    return {
      for (final id in followedArtistIds)
        if (site.matchesArtistId(id)) id,
    };
  }

  List<PtiloArtworkItem> quickReviewPoolForSite(PtiloActiveSiteContext site) {
    if (site.isPixiv) {
      if (client.isLiveKotlinDaemon) return quickReviewWorks;
      return knownArtworksPool.isNotEmpty
          ? knownArtworksPool
          : PtiloWorkspaceController.catalog;
    }
    final seen = <String>{};
    final out = <PtiloArtworkItem>[];
    for (final art in [
      ...remoteSearchItems,
      ...bookmarksForSite(site),
      ...knownArtworksPool,
    ]) {
      if (site.matchesArtwork(art) && seen.add('${art.sourceId}:${art.id}')) {
        out.add(art);
      }
    }
    return out;
  }
}
