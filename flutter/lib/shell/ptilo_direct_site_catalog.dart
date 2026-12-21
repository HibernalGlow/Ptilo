import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/telegram/telegram_strings.dart'
    show telegramStrings;
import 'package:ptilo_flutter/features/x/x_strings.dart' show xStrings;
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart' show VenireWindowTarget;

import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:ptilo_flutter/shell/ptilo_site_logo.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_engine_resolver.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/workspace/ptilo_external_engine_resolver.dart'
    show ptiloCanonicalSiteKey;

/// 虚拟「直达站点」切换目标前缀：用户点击任意尚未建立工作空间的站点时，
/// 由切换器在后台自动物化为单站空间并立即切换，无需手工新建工作空间。
const String kPtiloDirectSitePrefix = 'site:';

/// 统一站点切换条目（兼容已存在单站空间、未建空间的直达站点、以及用户自定义多源空间）。
@immutable
final class PtiloDirectSiteEntry {
  const PtiloDirectSiteEntry({
    required this.targetId,
    required this.canonicalKey,
    required this.instanceId,
    required this.providerId,
    required this.name,
    required this.iconText,
    required this.subtitle,
    required this.badgeText,
    required this.archetype,
    this.accentColorArgb = 0,
    this.pinned = false,
    this.isPixiv = false,
    this.isCustomMultiSource = false,
    this.existingWorkspace,
  });

  final String targetId;
  final String canonicalKey;
  final String instanceId;
  final String providerId;
  final String name;
  final String iconText;
  final String subtitle;
  final String badgeText;
  final PtiloSiteArchetype archetype;
  final int accentColorArgb;
  final bool pinned;
  final bool isPixiv;
  final bool isCustomMultiSource;
  final PtiloWorkspaceDef? existingWorkspace;

  String get categoryId =>
      isCustomMultiSource ? 'custom_multi' : archetype.categoryId;

  String? get siteNetworkSourceId =>
      !isPixiv &&
          !isCustomMultiSource &&
          ptiloResolveRustEngineForSource(instanceId) != null
      ? instanceId
      : null;

  Color? get accentColor =>
      accentColorArgb != 0 ? Color(accentColorArgb) : null;

  VenireSidebarWorkspaceItem toSidebarItem({
    BuildContext? context,
    double logoSize = 24,
    VoidCallback? onEditNetwork,
    String? editNetworkTooltip,
    VoidCallback? onOpenInNewWindow,
    String? openInNewWindowTooltip,
    VoidCallback? onToggle,
    bool toggleActive = false,
    String? toggleTooltip,
  }) => VenireSidebarWorkspaceItem(
    id: targetId,
    name: name,
    iconText: iconText,
    subtitle: archetype == PtiloSiteArchetype.messaging && context != null
        ? telegramStrings(context).subtitle
        : archetype == PtiloSiteArchetype.social && context != null
        ? xStrings(context).subtitle
        : subtitle,
    badgeText: badgeText,
    accentColor: accentColor,
    pinned: pinned,
    leading: ptiloSiteLogo(canonicalKey, size: logoSize),
    onEdit: siteNetworkSourceId == null ? null : onEditNetwork,
    editTooltip: siteNetworkSourceId == null ? null : editNetworkTooltip,
    onOpenInNewWindow: isCustomMultiSource ? null : onOpenInNewWindow,
    openInNewWindowTooltip: isCustomMultiSource ? null : openInNewWindowTooltip,
    onToggle: isCustomMultiSource ? null : onToggle,
    toggleActive: toggleActive,
    toggleTooltip: toggleTooltip,
  );

  /// 将虚拟直达站点物化为单站 [PtiloWorkspaceDef]。
  PtiloWorkspaceDef toWorkspaceDef() {
    if (existingWorkspace != null) return existingWorkspace!;
    return PtiloWorkspaceDef.fromSiteTemplate(
      PtiloSitePresetTemplate(
        id: canonicalKey == 'pixiv' ? 'ptilo' : canonicalKey,
        name: name,
        icon: iconText,
        subtitle: subtitle,
        providerId: providerId,
        instanceId: instanceId,
        accentColorArgb: accentColorArgb,
        archetype: archetype,
      ),
    );
  }
}

/// Canonical host identity for one Ptilo site window.
VenireWindowTarget ptiloSiteWindowTarget(String siteKey) => VenireWindowTarget(
  moduleId: 'ptilo',
  instanceId: ptiloCanonicalSiteKey(siteKey),
);

String _initialsForSite(String name, String fallbackKey) {
  final cleaned = name.replaceAll(RegExp(r'[^A-Za-z0-9\u4e00-\u9fa5]'), '');
  if (cleaned.length >= 2) {
    return cleaned.substring(0, 2).toUpperCase();
  }
  final keyClean = fallbackKey.replaceAll(RegExp(r'[^A-Za-z0-9]'), '');
  if (keyClean.length >= 2) {
    return keyClean.substring(0, 2).toUpperCase();
  }
  return 'ST';
}

PtiloWorkspaceDef? _pickBestSingleSiteWorkspace(
  List<PtiloWorkspaceDef> candidates,
  String activeWorkspaceId,
  String canonicalKey,
) {
  if (candidates.isEmpty) return null;
  if (candidates.length == 1) return candidates.first;
  final sorted = List<PtiloWorkspaceDef>.from(candidates)
    ..sort((a, b) {
      final activeCmp = (b.id == activeWorkspaceId ? 1 : 0).compareTo(
        a.id == activeWorkspaceId ? 1 : 0,
      );
      if (activeCmp != 0) return activeCmp;
      final pinCmp = (b.pinned ? 1 : 0).compareTo(a.pinned ? 1 : 0);
      if (pinCmp != 0) return pinCmp;
      final exactIdCmp =
          (b.id == canonicalKey || (canonicalKey == 'pixiv' && b.id == 'ptilo')
                  ? 1
                  : 0)
              .compareTo(
                a.id == canonicalKey ||
                        (canonicalKey == 'pixiv' && a.id == 'ptilo')
                    ? 1
                    : 0,
              );
      if (exactIdCmp != 0) return exactIdCmp;
      return b.lastUsedAt.compareTo(a.lastUsedAt);
    });
  return sorted.first;
}

/// 构建「直达站点列表」：
/// 1. Pixiv 置顶；
/// 2. 所有核心内置站点模板 + 已启用的外部图源，按规范站点键自动去重；
///    - 已有对应单站空间时直接复用其 ID（保留会话与设置，且合并重复空间）；
///    - 尚未建立空间时生成 `site:<key>` 直达条目，点击即可自动物化并切换；
/// 3. 末尾保留用户自定义多源空间（如 BooruFlow / Unified），不丢旧配置。
List<PtiloDirectSiteEntry> buildPtiloDirectSiteCatalog({
  required PtiloWorkspaceRegistryController registry,
  required PtiloWorkspaceController workspaceController,
  bool includeHidden = false,
}) {
  final allWorkspaces = registry.orderedWorkspaces.isNotEmpty
      ? registry.orderedWorkspaces
      : registry.workspaces;
  final activeId = registry.activeWorkspaceId;

  // 1. 按规范站点键归类已有单站空间，单独保留多源空间。
  final singleByKey = <String, List<PtiloWorkspaceDef>>{};
  final customMultiWorkspaces = <PtiloWorkspaceDef>[];
  for (final ws in allWorkspaces) {
    final enabled = ws.enabledInstanceIds;
    if (enabled.length > 1) {
      customMultiWorkspaces.add(ws);
      continue;
    }
    final key = ptiloCanonicalSiteKey(
      ws.resolveDefaultSearchInstanceId() ??
          (enabled.isNotEmpty ? enabled.first : ws.id),
    );
    singleByKey.putIfAbsent(key, () => []).add(ws);
  }

  final entries = <PtiloDirectSiteEntry>[];
  final addedKeys = <String>{};
  final sourceRegistry = workspaceController.sourceRegistry;

  String resolveBestInstanceId(String canonicalKey, String fallbackInstanceId) {
    if (sourceRegistry.byId(canonicalKey) != null) return canonicalKey;
    if (sourceRegistry.byId(fallbackInstanceId) != null) {
      return fallbackInstanceId;
    }
    return fallbackInstanceId;
  }

  void addTemplateSite(PtiloSitePresetTemplate tpl) {
    final key = ptiloCanonicalSiteKey(tpl.instanceId);
    if (!addedKeys.add(key)) return;
    final existing = _pickBestSingleSiteWorkspace(
      singleByKey[key] ?? const [],
      activeId,
      key,
    );
    final resolvedInstance = resolveBestInstanceId(key, tpl.instanceId);
    final isPixiv = key == 'pixiv';
    final existingName = existing?.name.trim() ?? '';
    final normalizedExistingName =
        isPixiv && existingName.toLowerCase() == 'ptilo'
        ? 'Pixiv'
        : existingName;
    final displayName = normalizedExistingName.isNotEmpty
        ? (isPixiv ? normalizedExistingName : tpl.name)
        : tpl.name;
    final existingIcon = existing?.icon.trim() ?? '';
    final resolvedIcon =
        existingIcon.isNotEmpty &&
            !(isPixiv && existingIcon.toUpperCase() == 'PT')
        ? existingIcon
        : tpl.icon;
    final subtitle = existing != null && existing.subtitle.trim().isNotEmpty
        ? existing.subtitle
        : tpl.subtitle;
    entries.add(
      PtiloDirectSiteEntry(
        targetId: existing?.id ?? '$kPtiloDirectSitePrefix$key',
        canonicalKey: key,
        instanceId:
            existing?.resolveDefaultSearchInstanceId() ?? resolvedInstance,
        providerId: tpl.providerId,
        name: displayName,
        iconText: resolvedIcon,
        subtitle: subtitle,
        badgeText: tpl.archetype.shortBadge,
        archetype: tpl.archetype,
        accentColorArgb: existing != null && existing.accentColorArgb != 0
            ? existing.accentColorArgb
            : tpl.accentColorArgb,
        pinned: existing?.pinned ?? isPixiv,
        isPixiv: isPixiv,
        existingWorkspace: existing,
      ),
    );
  }

  // 2. 按模板顺序保留已有快捷位，消息站点与其他直达站点共用注册和切换流程。
  for (final tpl in kPtiloQuickSiteTemplates) {
    addTemplateSite(tpl);
  }

  // 3. 自动补全注册表中已启用的其它外部站点（Coomer / Safebooru / e621 / Zerochan / Sankaku / Derpibooru / Rossi Breeze 插件等）。
  for (final ContentSource src in sourceRegistry.enabledSources) {
    final desc = src.descriptor;
    final key = ptiloCanonicalSiteKey(desc.id);
    if (key == 'pixiv' || addedKeys.contains(key)) continue;
    final isBreeze = isVenireBreezeSourceId(desc.id);
    final engine = ptiloResolveRustEngineForSource(desc.id);
    if (engine == null && !isBreeze) continue;

    addedKeys.add(key);
    final existing = _pickBestSingleSiteWorkspace(
      singleByKey[key] ?? const [],
      activeId,
      key,
    );
    final arch = resolvePtiloSiteArchetypeForInstance(desc.id);
    entries.add(
      PtiloDirectSiteEntry(
        targetId: existing?.id ?? '$kPtiloDirectSitePrefix$key',
        canonicalKey: key,
        instanceId: existing?.resolveDefaultSearchInstanceId() ?? desc.id,
        providerId: engine ?? 'breeze',
        name: desc.displayName.isNotEmpty ? desc.displayName : key,
        iconText: existing?.icon.isNotEmpty == true
            ? existing!.icon
            : _initialsForSite(desc.displayName, key),
        subtitle: desc.description.isNotEmpty
            ? desc.description
            : arch.subtitle,
        badgeText: arch.shortBadge,
        archetype: arch,
        accentColorArgb: existing != null && existing.accentColorArgb != 0
            ? existing.accentColorArgb
            : desc.accentColorHex,
        pinned: existing?.pinned ?? false,
        existingWorkspace: existing,
      ),
    );
  }

  // 4. 补入用户自行创建但不在上述清单中的单站空间，避免任何自定义空间消失。
  for (final entry in singleByKey.entries) {
    if (!addedKeys.add(entry.key)) continue;
    final ws = _pickBestSingleSiteWorkspace(entry.value, activeId, entry.key);
    if (ws == null) continue;
    final arch = ws.archetype;
    entries.add(
      PtiloDirectSiteEntry(
        targetId: ws.id,
        canonicalKey: entry.key,
        instanceId: ws.resolveDefaultSearchInstanceId() ?? entry.key,
        providerId:
            ptiloResolveRustEngineForSource(
              ws.resolveDefaultSearchInstanceId() ?? entry.key,
            ) ??
            entry.key,
        name: ws.name,
        iconText: ws.icon,
        subtitle: ws.subtitle.isNotEmpty ? ws.subtitle : arch.subtitle,
        badgeText: ws.switcherBadgeText,
        archetype: arch,
        accentColorArgb: ws.accentColorArgb,
        pinned: ws.pinned,
        isPixiv: entry.key == 'pixiv',
        existingWorkspace: ws,
      ),
    );
  }

  // 5. 末尾保留旧版/自定义多源空间（如 BooruFlow / Unified），兼容既有配置。
  for (final ws in customMultiWorkspaces) {
    entries.add(
      PtiloDirectSiteEntry(
        targetId: ws.id,
        canonicalKey: 'multi:${ws.id}',
        instanceId: ws.resolveDefaultSearchInstanceId() ?? 'all_prisma',
        providerId: 'multi',
        name: ws.name,
        iconText: ws.icon,
        subtitle: ws.subtitle.isNotEmpty ? ws.subtitle : ws.archetype.subtitle,
        badgeText: '多源',
        archetype: ws.archetype,
        accentColorArgb: ws.accentColorArgb,
        pinned: ws.pinned,
        isCustomMultiSource: true,
        existingWorkspace: ws,
      ),
    );
  }

  final activeWs = registry.activeWorkspace;
  final activeCanonicalKey = activeWs != null && activeWs.isSingleSite
      ? ptiloCanonicalSiteKey(
          activeWs.resolveDefaultSearchInstanceId() ?? activeWs.id,
        )
      : (activeWs != null ? 'multi:${activeWs.id}' : '');
  final filtered = includeHidden
      ? entries
      : [
          for (final entry in entries)
            if (!registry.isSiteHidden(entry.canonicalKey) ||
                entry.targetId == activeId ||
                entry.canonicalKey == activeCanonicalKey)
              entry,
        ];

  final order = registry.effectiveCategoryOrder;
  int categoryRank(PtiloDirectSiteEntry entry) {
    final idx = order.indexOf(entry.categoryId);
    return idx >= 0 ? idx : order.length;
  }

  final indexed = <(int, PtiloDirectSiteEntry)>[
    for (var i = 0; i < filtered.length; i++) (i, filtered[i]),
  ];
  indexed.sort((a, b) {
    final rankCmp = categoryRank(a.$2).compareTo(categoryRank(b.$2));
    if (rankCmp != 0) return rankCmp;
    return a.$1.compareTo(b.$1);
  });

  return List.unmodifiable([for (final pair in indexed) pair.$2]);
}

/// 将目标 ID（真实工作空间 ID 或 `site:<key>` 虚拟直达 ID）解析为可切换的真实工作空间 ID；
/// 若目标站点尚未建工作空间，则自动创建并持久化一个干净的单站空间，做到点击即切、零配置。
Future<String?> ensurePtiloWorkspaceForTarget(
  String targetId, {
  required PtiloWorkspaceRegistryController registry,
  required PtiloWorkspaceController workspaceController,
  bool preserveActiveWorkspace = false,
}) async {
  if (registry.workspaces.any((w) => w.id == targetId)) {
    return targetId;
  }
  final catalog = buildPtiloDirectSiteCatalog(
    registry: registry,
    workspaceController: workspaceController,
  );
  PtiloDirectSiteEntry? matched;
  for (final item in catalog) {
    if (item.targetId == targetId) {
      matched = item;
      break;
    }
  }
  if (matched == null && targetId.startsWith(kPtiloDirectSitePrefix)) {
    final key = ptiloCanonicalSiteKey(
      targetId.substring(kPtiloDirectSitePrefix.length),
    );
    for (final item in catalog) {
      if (item.canonicalKey == key) {
        matched = item;
        break;
      }
    }
  }
  if (matched == null) return null;
  if (matched.existingWorkspace != null) {
    return matched.existingWorkspace!.id;
  }
  final materialized = matched.toWorkspaceDef();
  await registry.upsert(
    materialized,
    preserveActiveWorkspace: preserveActiveWorkspace,
  );
  return materialized.id;
}

/// Resolves and materializes a canonical single-site workspace for a window.
Future<String?> ensurePtiloWorkspaceForSiteKey(
  String siteKey, {
  required PtiloWorkspaceRegistryController registry,
  required PtiloWorkspaceController workspaceController,
}) async {
  final canonicalKey = ptiloCanonicalSiteKey(siteKey);
  final catalog = buildPtiloDirectSiteCatalog(
    registry: registry,
    workspaceController: workspaceController,
    includeHidden: true,
  );
  PtiloDirectSiteEntry? target;
  for (final entry in catalog) {
    if (!entry.isCustomMultiSource && entry.canonicalKey == canonicalKey) {
      target = entry;
      break;
    }
  }
  if (target == null) return null;
  return ensurePtiloWorkspaceForTarget(
    target.targetId,
    registry: registry,
    workspaceController: workspaceController,
    preserveActiveWorkspace: true,
  );
}

/// 解析当前激活站点在直达列表中的选中 ID，确保 `当前` 高亮始终准确命中。
String resolveActiveDirectSiteId(
  List<PtiloDirectSiteEntry> entries,
  PtiloWorkspaceRegistryController registry,
) {
  final activeId = registry.activeWorkspaceId;
  for (final item in entries) {
    if (item.targetId == activeId) return item.targetId;
  }
  final active = registry.activeWorkspace;
  if (active != null && active.isSingleSite) {
    final activeKey = ptiloCanonicalSiteKey(
      active.resolveDefaultSearchInstanceId() ?? active.id,
    );
    for (final item in entries) {
      if (item.canonicalKey == activeKey) return item.targetId;
    }
  }
  return entries.isNotEmpty ? entries.first.targetId : activeId;
}

/// 查找重复的同站点单站工作空间（例如手工建了多个 Pawchive 空间），供一键清理使用。
List<String> findDuplicateSingleSiteWorkspaceIds(
  PtiloWorkspaceRegistryController registry,
) {
  final grouped = <String, List<PtiloWorkspaceDef>>{};
  for (final ws in registry.workspaces) {
    if (!ws.isSingleSite) continue;
    final key = ptiloCanonicalSiteKey(
      ws.resolveDefaultSearchInstanceId() ?? ws.id,
    );
    grouped.putIfAbsent(key, () => []).add(ws);
  }
  final duplicates = <String>[];
  for (final entry in grouped.entries) {
    if (entry.value.length <= 1) continue;
    final keep = _pickBestSingleSiteWorkspace(
      entry.value,
      registry.activeWorkspaceId,
      entry.key,
    );
    for (final ws in entry.value) {
      if (ws.id != keep?.id) {
        duplicates.add(ws.id);
      }
    }
  }
  return duplicates;
}

/// 确保 `PtiloActiveSiteContext` 归一化与直达站点目录一致（保留外部导出供复用）。
String normalizePtiloSiteKey(String? raw) =>
    PtiloActiveSiteContext.normalizeSourceKey(raw);
