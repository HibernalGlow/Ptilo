import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/telegram/telegram_strings.dart';
import 'package:ptilo_flutter/features/x/x_strings.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';

/// 按站点/工作空间独立保存的侧栏与 Dock 定制映射键（非默认 Pixiv 空间使用）。
const String kPtiloSiteDockLayoutsKey = 'navigation.siteDockLayouts';

/// Ptilo 侧栏快捷动作条目 ID（可在「自定义导航」中放入主区或底部快捷区，也可隐藏）。
abstract final class PtiloSidebarActionIds {
  static const String toggleUiMode = 'action_toggle_ui_mode';
  static const String quickHub = 'action_quick_hub';
  static const String customizeNavigation = 'action_customize_navigation';

  static const List<String> all = [toggleUiMode, quickHub, customizeNavigation];
}

/// 桌面侧栏底部快捷区的出厂默认动作列表。
const List<String> kDefaultPtiloDesktopActionIds = [
  PtiloSidebarActionIds.toggleUiMode,
  PtiloSidebarActionIds.quickHub,
  PtiloSidebarActionIds.customizeNavigation,
];

const List<String> _kDefaultMobileTabIds = [
  'recommend',
  'discover',
  'following',
  'me',
];

bool _usesSiteScopedDockLayout(PtiloWorkspaceDef? workspace) =>
    workspace != null &&
    workspace.id.trim().isNotEmpty &&
    workspace.id.trim().toLowerCase() != 'ptilo';

/// 返回当前工作空间允许展示的全部导航 Tab（默认 Pixiv 为全量 [PtiloTab.values]）。
List<PtiloTab> allowedPtiloTabsForWorkspace(PtiloWorkspaceDef? workspace) =>
    workspace == null
    ? PtiloTab.values
    : [
        for (final tab in PtiloTab.values)
          if (workspace.allowsTabName(tab.name)) tab,
      ];

/// 返回 Tab 在当前工作空间/站点原型下的显示名称。
String ptiloTabDisplayLabel(
  PtiloTab tab, {
  PtiloWorkspaceDef? workspace,
  BuildContext? context,
}) {
  final archetype = workspace?.archetype ?? PtiloSiteArchetype.pixiv;
  if (tab == PtiloTab.recommend && archetype != PtiloSiteArchetype.pixiv) {
    return context != null
        ? siteStrings(context).home
        : siteStringsForLanguage(LocaleSettings.currentLocale.languageCode)
              .home;
  }
  return archetype.tabLabel(tab);
}

const List<String> kDefaultXPageIds = [
  'home',
  'following',
  'search',
  'notifications',
  'lists',
  'dm',
  'overview',
  'settings',
];

const List<String> kDefaultTelegramPageIds = [
  'chats',
  'messages',
  'account',
  'settings',
];

/// 出厂默认隐藏（位于定制弹窗「待添加」区）的可选导航 Tab。
const Set<String> kDefaultHiddenPtiloTabIds = {'browser'};

/// 返回当前工作空间全部默认页面入口 ID（支持图库站点与 X / Telegram 独立站点）。
List<String> defaultPtiloPageIdsForWorkspace(PtiloWorkspaceDef? workspace) {
  if (workspace != null && workspace.isX) return kDefaultXPageIds;
  if (workspace != null && workspace.isTelegram) return kDefaultTelegramPageIds;
  return [
    for (final tab in allowedPtiloTabsForWorkspace(workspace))
      if (!kDefaultHiddenPtiloTabIds.contains(tab.name)) tab.name,
  ];
}

List<String> _defaultMobileTabIdsForWorkspace(PtiloWorkspaceDef? workspace) {
  final archetype = workspace?.archetype ?? PtiloSiteArchetype.pixiv;
  final hasPluginHome = workspace?.hasPluginHome ?? false;
  final preferred = switch (archetype) {
    PtiloSiteArchetype.messaging => kDefaultTelegramPageIds,
    PtiloSiteArchetype.social => const [
      'home',
      'following',
      'search',
      'notifications',
      'overview',
    ],
    PtiloSiteArchetype.pixiv => _kDefaultMobileTabIds,
    PtiloSiteArchetype.creatorArchive =>
      hasPluginHome
          ? const ['recommend', 'following', 'search', 'library', 'me']
          : const ['following', 'search', 'library', 'downloads', 'me'],
    PtiloSiteArchetype.booru || PtiloSiteArchetype.comic =>
      hasPluginHome
          ? const ['recommend', 'search', 'library', 'downloads', 'me']
          : (workspace?.allowsTabName('DISCOVER') ?? false)
          ? const ['discover', 'search', 'library', 'downloads', 'me']
          : const ['search', 'library', 'downloads', 'me'],
  };
  if (workspace == null || workspace.isStandaloneSite) {
    return preferred.take(5).toList(growable: false);
  }
  final filtered = [
    for (final id in preferred)
      if (workspace.allowsTabName(id)) id,
  ];
  if (filtered.isNotEmpty) {
    if (archetype != PtiloSiteArchetype.pixiv &&
        workspace.allowsTabName('SEARCH') &&
        !filtered.contains('search') &&
        filtered.length < 5) {
      filtered.insert(filtered.length > 1 ? 1 : 0, 'search');
    }
    return filtered.take(5).toList(growable: false);
  }
  return allowedPtiloTabsForWorkspace(workspace)
      .where((tab) => !kDefaultHiddenPtiloTabIds.contains(tab.name))
      .take(5)
      .map((tab) => tab.name)
      .toList(growable: false);
}

String _groupLabelForTab(PtiloTab tab) {
  if (tab.isBrowseGroup) return t.ptilo.explore;
  if (tab.isLibraryGroup) return t.ptilo.personal_assets;
  return t.ptilo.tools;
}

List<VenireNavigationEntrySpec> _buildStandaloneSiteEntrySpecs(
  PtiloWorkspaceDef workspace, {
  BuildContext? context,
}) {
  final lang = context != null
      ? Localizations.localeOf(context).languageCode
      : LocaleSettings.currentLocale.languageCode;
  if (workspace.isX) {
    final labels = context != null
        ? xStrings(context)
        : xStringsForLanguage(lang);
    return [
      VenireNavigationEntrySpec(
        id: 'home',
        label: labels.homeTab,
        glyph: AppGlyphs.home,
        defaultLayers: const VenireNavigationLayers(
          M3EShapeKind.square,
          M3EShapeKind.circle,
        ),
        energyFamily: VenireEnergyAccentFamily.blue,
        icon: const GlyphIcon(AppGlyphs.home, fill: 0, size: 22),
        selectedIcon: const GlyphIcon(AppGlyphs.home, fill: 1, size: 22),
        kind: VenireNavigationEntryKind.page,
      ),
      VenireNavigationEntrySpec(
        id: 'following',
        label: labels.followingTab,
        glyph: AppGlyphs.people,
        defaultLayers: const VenireNavigationLayers(
          M3EShapeKind.arch,
          M3EShapeKind.flower,
        ),
        energyFamily: VenireEnergyAccentFamily.cyan,
        icon: const GlyphIcon(AppGlyphs.people, fill: 0, size: 22),
        selectedIcon: const GlyphIcon(AppGlyphs.people, fill: 1, size: 22),
        kind: VenireNavigationEntryKind.page,
      ),
      VenireNavigationEntrySpec(
        id: 'search',
        label: labels.searchTab,
        glyph: AppGlyphs.search,
        defaultLayers: const VenireNavigationLayers(
          M3EShapeKind.diamond,
          M3EShapeKind.circle,
        ),
        energyFamily: VenireEnergyAccentFamily.yellow,
        icon: const GlyphIcon(AppGlyphs.search, fill: 0, size: 22),
        selectedIcon: const GlyphIcon(AppGlyphs.search, fill: 1, size: 22),
        kind: VenireNavigationEntryKind.page,
      ),
      VenireNavigationEntrySpec(
        id: 'notifications',
        label: '通知',
        glyph: AppGlyphs.bell,
        defaultLayers: VenireNavigationLayers.forId('notifications'),
        energyFamily: VenireEnergyAccentFamily.red,
        icon: const GlyphIcon(AppGlyphs.bell, fill: 0, size: 22),
        selectedIcon: const GlyphIcon(AppGlyphs.bell, fill: 1, size: 22),
        kind: VenireNavigationEntryKind.page,
      ),
      VenireNavigationEntrySpec(
        id: 'lists',
        label: '列表',
        glyph: AppGlyphs.layoutList,
        defaultLayers: VenireNavigationLayers.forId('lists'),
        energyFamily: VenireEnergyAccentFamily.violet,
        icon: const GlyphIcon(AppGlyphs.layoutList, fill: 0, size: 22),
        selectedIcon: const GlyphIcon(AppGlyphs.layoutList, fill: 1, size: 22),
        kind: VenireNavigationEntryKind.page,
      ),
      VenireNavigationEntrySpec(
        id: 'dm',
        label: '私信',
        glyph: AppGlyphs.comment,
        defaultLayers: VenireNavigationLayers.forId('dm'),
        energyFamily: VenireEnergyAccentFamily.green,
        icon: const GlyphIcon(AppGlyphs.comment, fill: 0, size: 22),
        selectedIcon: const GlyphIcon(AppGlyphs.comment, fill: 1, size: 22),
        kind: VenireNavigationEntryKind.page,
      ),
      VenireNavigationEntrySpec(
        id: 'overview',
        label: labels.overviewTab,
        glyph: AppGlyphs.account,
        defaultLayers: const VenireNavigationLayers(
          M3EShapeKind.softBurst,
          M3EShapeKind.circle,
        ),
        energyFamily: VenireEnergyAccentFamily.violet,
        icon: const GlyphIcon(AppGlyphs.account, fill: 0, size: 22),
        selectedIcon: const GlyphIcon(AppGlyphs.account, fill: 1, size: 22),
        kind: VenireNavigationEntryKind.page,
      ),
      VenireNavigationEntrySpec(
        id: 'settings',
        label: t.ptilo.tab_settings,
        glyph: PtiloTab.settings.glyph,
        defaultLayers: PtiloTab.settings.defaultLayers,
        energyFamily: PtiloTab.settings.energyFamily,
        icon: PtiloVectorIcon(PtiloTab.settings.icon, size: 22, filled: false),
        selectedIcon: PtiloVectorIcon(
          PtiloTab.settings.selectedIcon,
          size: 22,
          filled: true,
        ),
        kind: VenireNavigationEntryKind.page,
      ),
      VenireNavigationEntrySpec(
        id: PtiloTab.browser.name,
        label: PtiloTab.browser.labelT,
        glyph: PtiloTab.browser.glyph,
        defaultLayers: PtiloTab.browser.defaultLayers,
        energyFamily: PtiloTab.browser.energyFamily,
        icon: PtiloVectorIcon(PtiloTab.browser.icon, size: 22, filled: false),
        selectedIcon: PtiloVectorIcon(
          PtiloTab.browser.selectedIcon,
          size: 22,
          filled: true,
        ),
        kind: VenireNavigationEntryKind.page,
      ),
    ];
  }
  final labels = context != null
      ? telegramStrings(context)
      : telegramStringsForLanguage(lang);
  return [
    VenireNavigationEntrySpec(
      id: 'chats',
      label: labels.chats,
      glyph: AppGlyphs.comment,
      defaultLayers: const VenireNavigationLayers(
        M3EShapeKind.square,
        M3EShapeKind.circle,
      ),
      energyFamily: VenireEnergyAccentFamily.blue,
      icon: const GlyphIcon(AppGlyphs.comment, fill: 0, size: 22),
      selectedIcon: const GlyphIcon(AppGlyphs.comment, fill: 1, size: 22),
      kind: VenireNavigationEntryKind.page,
    ),
    VenireNavigationEntrySpec(
      id: 'messages',
      label: labels.messages,
      glyph: AppGlyphs.search,
      defaultLayers: const VenireNavigationLayers(
        M3EShapeKind.diamond,
        M3EShapeKind.circle,
      ),
      energyFamily: VenireEnergyAccentFamily.yellow,
      icon: const GlyphIcon(AppGlyphs.search, fill: 0, size: 22),
      selectedIcon: const GlyphIcon(AppGlyphs.search, fill: 1, size: 22),
      kind: VenireNavigationEntryKind.page,
    ),
    VenireNavigationEntrySpec(
      id: 'account',
      label: t.ptilo.tab_me,
      glyph: PtiloTab.me.glyph,
      defaultLayers: PtiloTab.me.defaultLayers,
      energyFamily: PtiloTab.me.energyFamily,
      icon: PtiloVectorIcon(PtiloTab.me.icon, size: 22, filled: false),
      selectedIcon: PtiloVectorIcon(
        PtiloTab.me.selectedIcon,
        size: 22,
        filled: true,
      ),
      kind: VenireNavigationEntryKind.page,
    ),
    VenireNavigationEntrySpec(
      id: 'settings',
      label: t.ptilo.tab_settings,
      glyph: PtiloTab.settings.glyph,
      defaultLayers: PtiloTab.settings.defaultLayers,
      energyFamily: PtiloTab.settings.energyFamily,
      icon: PtiloVectorIcon(PtiloTab.settings.icon, size: 22, filled: false),
      selectedIcon: PtiloVectorIcon(
        PtiloTab.settings.selectedIcon,
        size: 22,
        filled: true,
      ),
      kind: VenireNavigationEntryKind.page,
    ),
    VenireNavigationEntrySpec(
      id: PtiloTab.browser.name,
      label: PtiloTab.browser.labelT,
      glyph: PtiloTab.browser.glyph,
      defaultLayers: PtiloTab.browser.defaultLayers,
      energyFamily: PtiloTab.browser.energyFamily,
      icon: PtiloVectorIcon(PtiloTab.browser.icon, size: 22, filled: false),
      selectedIcon: PtiloVectorIcon(
        PtiloTab.browser.selectedIcon,
        size: 22,
        filled: true,
      ),
      kind: VenireNavigationEntryKind.page,
    ),
  ];
}

/// 构造 Ptilo 全部可配置导航条目规格（按当前站点/工作空间过滤并适配语义标签），
/// 全量接入共享 FlClash Glyph 双态图标（未选中描边 / 选中填充）。
List<VenireNavigationEntrySpec> buildPtiloNavigationEntrySpecs({
  PtiloWorkspaceDef? workspace,
  BuildContext? context,
}) => [
  if (workspace != null && workspace.isStandaloneSite)
    ..._buildStandaloneSiteEntrySpecs(workspace, context: context)
  else
    for (final tab in allowedPtiloTabsForWorkspace(workspace))
      VenireNavigationEntrySpec(
        id: tab.name,
        label: ptiloTabDisplayLabel(tab, workspace: workspace, context: context),
        glyph: tab.glyph,
        defaultLayers: tab.defaultLayers,
        energyFamily: tab.energyFamily,
        icon: PtiloVectorIcon(tab.icon, size: 22, filled: false),
        selectedIcon: PtiloVectorIcon(tab.selectedIcon, size: 22, filled: true),
        group: _groupLabelForTab(tab),
        kind: VenireNavigationEntryKind.page,
      ),
  const VenireNavigationEntrySpec(
    id: PtiloSidebarActionIds.toggleUiMode,
    label: '切换移动端 UI',
    tooltip: '切换移动端 / 桌面端 UI',
    glyph: AppGlyphs.devices,
    icon: GlyphIcon(AppGlyphs.devices, fill: 0, size: 20),
    selectedIcon: GlyphIcon(AppGlyphs.devices, fill: 1, size: 20),
    kind: VenireNavigationEntryKind.action,
  ),
  VenireNavigationEntrySpec(
    id: PtiloSidebarActionIds.quickHub,
    label: t.ptilo.nav_action_quick_hub,
    glyph: AppGlyphs.connections,
    icon: const GlyphIcon(AppGlyphs.connections, fill: 0, size: 20),
    selectedIcon: const GlyphIcon(AppGlyphs.connections, fill: 1, size: 20),
    kind: VenireNavigationEntryKind.action,
  ),
  VenireNavigationEntrySpec(
    id: PtiloSidebarActionIds.customizeNavigation,
    label: t.ptilo.nav_action_customize,
    glyph: AppGlyphs.sliders,
    icon: const GlyphIcon(AppGlyphs.sliders, fill: 0, size: 20),
    selectedIcon: const GlyphIcon(AppGlyphs.sliders, fill: 1, size: 20),
    kind: VenireNavigationEntryKind.action,
  ),
];

List<String> _decodeStringList(String raw) {
  if (raw.trim().isEmpty) return const [];
  try {
    final decoded = jsonDecode(raw);
    if (decoded is List) {
      return [
        for (final entry in decoded)
          if (entry != null) entry.toString(),
      ];
    }
  } catch (_) {}
  return const [];
}

List<String> _decodeDynamicStringList(Object? raw) {
  if (raw is List) {
    return [
      for (final entry in raw)
        if (entry != null) entry.toString(),
    ];
  }
  if (raw is String) return _decodeStringList(raw);
  return const [];
}

Map<String, Map<String, Object?>> _readSiteDockLayouts(
  PtiloSettingsStore? settingsStore,
) {
  if (settingsStore == null) return const {};
  final raw = settingsStore.stringValue(kPtiloSiteDockLayoutsKey, '').trim();
  if (raw.isEmpty) return const {};
  try {
    final decoded = jsonDecode(raw);
    if (decoded is Map) {
      return {
        for (final entry in decoded.entries)
          if (entry.key != null && entry.value is Map)
            entry.key.toString(): (entry.value as Map).cast<String, Object?>(),
      };
    }
  } catch (_) {}
  return const {};
}

Map<String, VenireNavigationLayers> resolvePtiloNavigationLayers(
  PtiloSettingsStore settingsStore, {
  PtiloWorkspaceDef? workspace,
}) {
  if (_usesSiteScopedDockLayout(workspace)) {
    return VenireNavigationLayers.decode(
      _siteDockLayoutFor(settingsStore, workspace)?['tabLayers'],
    );
  }
  final raw = settingsStore.stringValue('navigation.tabLayers', '');
  if (raw.isEmpty) return const {};
  try {
    return VenireNavigationLayers.decode(jsonDecode(raw));
  } on FormatException {
    return const {};
  }
}

Map<String, Object?>? _siteDockLayoutFor(
  PtiloSettingsStore? settingsStore,
  PtiloWorkspaceDef? workspace,
) {
  if (!_usesSiteScopedDockLayout(workspace)) return null;
  return _readSiteDockLayouts(settingsStore)[workspace!.id];
}

List<String> _resolveScopedDockStringList(
  PtiloSettingsStore? settingsStore,
  PtiloWorkspaceDef? workspace, {
  required String siteKey,
  required String globalKey,
}) {
  if (_usesSiteScopedDockLayout(workspace)) {
    final siteLayout = _siteDockLayoutFor(settingsStore, workspace);
    return siteLayout != null && siteLayout.containsKey(siteKey)
        ? _decodeDynamicStringList(siteLayout[siteKey])
        : const <String>[];
  }
  return _decodeStringList(settingsStore?.stringValue(globalKey, '') ?? '');
}

/// 解析 `navigation.dockTabOrder`（去重、补齐缺项、按当前工作空间过滤，失败回退可用默认列表）。
/// 非默认 Pixiv 站点只读取其按站点独立保存的布局，避免 Pixiv 定制反向污染其他站点。
List<PtiloTab> resolvePtiloDockTabOrder(
  PtiloSettingsStore? settingsStore, {
  PtiloWorkspaceDef? workspace,
}) {
  final allowedTabs = allowedPtiloTabsForWorkspace(workspace);
  final byName = {for (final tab in allowedTabs) tab.name: tab};
  final rawList = _resolveScopedDockStringList(
    settingsStore,
    workspace,
    siteKey: 'dockTabOrder',
    globalKey: 'navigation.dockTabOrder',
  );
  final parsed = <PtiloTab>[];
  for (final entry in rawList) {
    final tab = byName[entry];
    if (tab != null && !parsed.contains(tab)) parsed.add(tab);
  }
  for (final tab in allowedTabs) {
    if (!parsed.contains(tab)) parsed.add(tab);
  }
  return parsed;
}

/// 解析 `navigation.dockHiddenTabs`（空值或解析失败均按默认隐藏集合处理，按当前工作空间过滤）。
Set<PtiloTab> resolvePtiloDockHiddenTabs(
  PtiloSettingsStore? settingsStore, {
  PtiloWorkspaceDef? workspace,
}) {
  final allowedTabs = allowedPtiloTabsForWorkspace(workspace);
  final byName = {for (final tab in allowedTabs) tab.name: tab};
  final rawHidden = _resolveScopedDockStringList(
    settingsStore,
    workspace,
    siteKey: 'dockHiddenTabs',
    globalKey: 'navigation.dockHiddenTabs',
  );
  final rawOrder = _resolveScopedDockStringList(
    settingsStore,
    workspace,
    siteKey: 'dockTabOrder',
    globalKey: 'navigation.dockTabOrder',
  );
  final hidden = {
    for (final entry in rawHidden)
      if (byName[entry] != null) byName[entry]!,
  };
  for (final tab in allowedTabs) {
    if (kDefaultHiddenPtiloTabIds.contains(tab.name) &&
        !rawOrder.contains(tab.name)) {
      hidden.add(tab);
    }
  }
  return hidden;
}

/// 返回最终应在桌面导航栏显示的有序页面标签（至少保留 1 项）。
List<PtiloTab> resolvePtiloDockVisibleTabs(
  PtiloSettingsStore? settingsStore, {
  PtiloWorkspaceDef? workspace,
}) {
  final order = resolvePtiloDockTabOrder(settingsStore, workspace: workspace);
  final hidden = resolvePtiloDockHiddenTabs(
    settingsStore,
    workspace: workspace,
  );
  final visible = [
    for (final tab in order)
      if (!hidden.contains(tab)) tab,
  ];
  if (visible.isNotEmpty) return visible;
  final allowed = allowedPtiloTabsForWorkspace(workspace);
  if (allowed.contains(PtiloTab.settings)) return <PtiloTab>[PtiloTab.settings];
  return allowed.isNotEmpty
      ? <PtiloTab>[allowed.first]
      : <PtiloTab>[PtiloTab.settings];
}

/// 解析桌面端**主导航区**完整条目列表（含用户拖入主区的快捷动作，按当前工作空间过滤）。
List<String> resolvePtiloDesktopMainEntryIds(
  PtiloSettingsStore? settingsStore, {
  PtiloWorkspaceDef? workspace,
}) {
  final allowed = buildPtiloNavigationEntrySpecs(workspace: workspace);
  final defaultPageIds = defaultPtiloPageIdsForWorkspace(workspace);
  if (settingsStore == null) return defaultPageIds;

  final siteScoped = _usesSiteScopedDockLayout(workspace);
  final siteLayout = _siteDockLayoutFor(settingsStore, workspace);
  final isStandalone = workspace?.isStandaloneSite ?? false;
  final rawOrder = siteScoped
      ? (siteLayout != null && siteLayout.containsKey('dockTabOrder')
            ? _decodeDynamicStringList(siteLayout['dockTabOrder'])
            : const <String>[])
      : _decodeStringList(
          settingsStore.stringValue('navigation.dockTabOrder', ''),
        );
  final hiddenNames = isStandalone
      ? (siteLayout != null && siteLayout.containsKey('dockHiddenTabs')
            ? _decodeDynamicStringList(siteLayout['dockHiddenTabs']).toSet()
            : const <String>{})
      : {
          for (final tab in resolvePtiloDockHiddenTabs(
            settingsStore,
            workspace: workspace,
          ))
            tab.name,
        };
  final candidate = <String>[
    for (final id in rawOrder)
      if (!hiddenNames.contains(id)) id,
    for (final id in defaultPageIds)
      if (!hiddenNames.contains(id) && !rawOrder.contains(id)) id,
  ];
  return resolveVenireMainEntryIds(
    stored: candidate,
    allowed: allowed,
    fallback: defaultPageIds,
  );
}

/// 解析桌面端**底部快捷区**条目列表（未设置过返回出厂默认值，`'[]'` 表示用户全隐藏）。
List<String> resolvePtiloDesktopActionIds(
  PtiloSettingsStore? settingsStore, {
  PtiloWorkspaceDef? workspace,
}) {
  final allowed = buildPtiloNavigationEntrySpecs(workspace: workspace);
  final siteLayout = _siteDockLayoutFor(settingsStore, workspace);
  if (siteLayout != null && siteLayout.containsKey('desktopActionIds')) {
    return resolveVenireActionEntryIds(
      stored: _decodeDynamicStringList(siteLayout['desktopActionIds']),
      allowed: allowed,
      fallback: kDefaultPtiloDesktopActionIds,
    );
  }
  final hasStored =
      settingsStore?.hasKey('navigation.desktopActionIds') ?? false;
  final stored = hasStored
      ? _decodeStringList(
          settingsStore!.stringValue('navigation.desktopActionIds', '[]'),
        )
      : null;
  return resolveVenireActionEntryIds(
    stored: stored,
    allowed: allowed,
    fallback: kDefaultPtiloDesktopActionIds,
  );
}

/// Full editable mobile layout, including shortcuts placed in the main section.
List<String> resolvePtiloMobileMainEntryIds(
  PtiloSettingsStore? settingsStore, {
  PtiloWorkspaceDef? workspace,
}) {
  final allowed = buildPtiloNavigationEntrySpecs(workspace: workspace);
  final defaultMobileIds = _defaultMobileTabIdsForWorkspace(workspace);
  final siteScoped = _usesSiteScopedDockLayout(workspace);
  final siteLayout = _siteDockLayoutFor(settingsStore, workspace);
  final isStandalone = workspace?.isStandaloneSite ?? false;
  if (siteLayout != null &&
      (siteLayout.containsKey('mobileDockTabOrder') ||
          siteLayout.containsKey('mobileDockHiddenTabs'))) {
    final order = _decodeDynamicStringList(siteLayout['mobileDockTabOrder']);
    final hidden = _decodeDynamicStringList(siteLayout['mobileDockHiddenTabs'])
        .toSet();
    return resolveVenireMainEntryIds(
      stored: [
        for (final id in order)
          if (!hidden.contains(id)) id,
      ],
      allowed: allowed,
      fallback: defaultMobileIds,
    ).take(5).toList(growable: false);
  }
  if (!siteScoped &&
      settingsStore != null &&
      (settingsStore.hasKey('navigation.mobileDockTabOrder') ||
          settingsStore.hasKey('navigation.mobileDockHiddenTabs'))) {
    final order = _decodeStringList(
      settingsStore.stringValue('navigation.mobileDockTabOrder', ''),
    );
    final hidden = _decodeStringList(
      settingsStore.stringValue('navigation.mobileDockHiddenTabs', ''),
    ).toSet();
    return resolveVenireMainEntryIds(
      stored: [
        for (final id in order)
          if (!hidden.contains(id)) id,
      ],
      allowed: allowed,
      fallback: defaultMobileIds,
    ).take(5).toList(growable: false);
  }
  if (isStandalone) {
    final desktopVisible = resolvePtiloDesktopMainEntryIds(
      settingsStore,
      workspace: workspace,
    );
    final mobile = desktopVisible
        .where((id) => defaultMobileIds.contains(id))
        .toList(growable: false);
    if (mobile.isNotEmpty) return mobile.take(5).toList(growable: false);
    return desktopVisible.take(5).toList(growable: false);
  }
  final desktopVisible = resolvePtiloDockVisibleTabs(
    settingsStore,
    workspace: workspace,
  );
  final hasCustomDesktopOrder = siteScoped
      ? (siteLayout != null && siteLayout.containsKey('dockTabOrder'))
      : (settingsStore?.hasKey('navigation.dockTabOrder') ?? false);
  final mobile = hasCustomDesktopOrder
      ? desktopVisible
            .where((tab) => defaultMobileIds.contains(tab.name))
            .map((tab) => tab.name)
            .toList(growable: false)
      : [
          for (final id in defaultMobileIds)
            if (desktopVisible.any((tab) => tab.name == id)) id,
        ];
  if (mobile.isNotEmpty) return mobile.take(5).toList(growable: false);
  return desktopVisible.take(5).map((tab) => tab.name).toList(growable: false);
}

/// 解析移动端 Dock 可见标签列表（若未单独配置移动端，则跟随桌面顺序筛选核心移动入口）。
List<PtiloTab> resolvePtiloMobileVisibleTabs(
  PtiloSettingsStore? settingsStore, {
  PtiloWorkspaceDef? workspace,
}) {
  final ids = resolvePtiloMobileMainEntryIds(
    settingsStore,
    workspace: workspace,
  );
  final allowedTabs = allowedPtiloTabsForWorkspace(workspace);
  final byName = {for (final tab in allowedTabs) tab.name: tab};
  final tabs = [for (final id in ids) ?byName[id]];
  if (tabs.isNotEmpty) return tabs.take(5).toList(growable: false);
  final defaultIds = _defaultMobileTabIdsForWorkspace(workspace);
  final fallback = [for (final id in defaultIds) ?byName[id]];
  return fallback.isNotEmpty ? fallback : allowedTabs.take(4).toList();
}

/// 解析移动端 Dock 快捷动作列表（未配置时为空）。
List<String> resolvePtiloMobileActionIds(
  PtiloSettingsStore? settingsStore, {
  PtiloWorkspaceDef? workspace,
}) {
  final allowed = buildPtiloNavigationEntrySpecs(workspace: workspace);
  final siteLayout = _siteDockLayoutFor(settingsStore, workspace);
  if (siteLayout != null && siteLayout.containsKey('mobileActionIds')) {
    return resolveVenireActionEntryIds(
      stored: _decodeDynamicStringList(siteLayout['mobileActionIds']),
      allowed: allowed,
      fallback: const [],
    );
  }
  final hasStored =
      settingsStore?.hasKey('navigation.mobileActionIds') ?? false;
  final stored = hasStored
      ? _decodeStringList(
          settingsStore!.stringValue('navigation.mobileActionIds', '[]'),
        )
      : null;
  return resolveVenireActionEntryIds(
    stored: stored,
    allowed: allowed,
    fallback: const [],
  );
}

/// 1:1 复刻并基于共享 [VenireNavigationCustomizationDialog] 渲染 Dock 与侧栏定制弹窗：
/// 支持「桌面侧栏 / 移动端 Dock」双页签与「主导航区 / 底部快捷区」双分段，
/// 并自动跟随当前激活站点/工作空间筛选可用导航项与独立持久化。
Future<void> showPtiloDockCustomizationDialog(
  BuildContext context, {
  required PtiloSettingsStore settingsStore,
  PtiloWorkspaceDef? workspace,
}) {
  final effectiveWorkspace =
      workspace ??
      PtiloWorkspaceSwitcherScope.maybeOf(context)?.registry.activeWorkspace;
  final allowed = buildPtiloNavigationEntrySpecs(
    workspace: effectiveWorkspace,
    context: context,
  );
  final defaultPageIds = defaultPtiloPageIdsForWorkspace(effectiveWorkspace);
  final layers = resolvePtiloNavigationLayers(
    settingsStore,
    workspace: effectiveWorkspace,
  );
  final layeredIcons = settingsStore.boolValue(
    'navigation.layeredIcons',
    false,
  );
  final desktopDraft = dedupeVenireNavigationDraft(
    main: resolvePtiloDesktopMainEntryIds(
      settingsStore,
      workspace: effectiveWorkspace,
    ),
    actions: resolvePtiloDesktopActionIds(
      settingsStore,
      workspace: effectiveWorkspace,
    ),
  );
  final mobileDraft = dedupeVenireNavigationDraft(
    main: resolvePtiloMobileMainEntryIds(
      settingsStore,
      workspace: effectiveWorkspace,
    ),
    actions: resolvePtiloMobileActionIds(
      settingsStore,
      workspace: effectiveWorkspace,
    ),
  );
  final defaultDesktop = VenireNavigationLayoutDraft(
    main: defaultPageIds,
    actions: kDefaultPtiloDesktopActionIds,
  );
  final defaultMobile = VenireNavigationLayoutDraft(
    main: _defaultMobileTabIdsForWorkspace(effectiveWorkspace),
    actions: const [],
  );

  final siteScoped = _usesSiteScopedDockLayout(effectiveWorkspace);
  final dialogTitle = siteScoped
      ? '${effectiveWorkspace!.name} · ${t.ptilo.nav_customize_title}'
      : t.ptilo.nav_customize_title;

  final strings = siteStringsForLanguage(
    LocaleSettings.currentLocale.languageCode,
  );
  final labels = VenireNavigationCustomizationLabels(
    title: dialogTitle,
    hint: t.ptilo.nav_customize_hint,
    single: strings.navSingleShape,
    doubleShape: strings.navDoubleShape,
    desktopTab: t.ptilo.nav_customize_desktop_tab,
    mobileTab: t.ptilo.nav_customize_mobile_tab,
    mainSection: t.ptilo.nav_customize_main_section,
    actionsSection: t.ptilo.nav_customize_actions_section,
    actionsHint: t.ptilo.nav_customize_actions_hint,
    available: t.ptilo.nav_customize_available,
    actionTag: t.ptilo.nav_customize_action_tag,
    moveToActions: t.ptilo.nav_customize_move_to_actions,
    moveToMain: t.ptilo.nav_customize_move_to_main,
    hide: t.ptilo.nav_customize_hide,
    reset: t.ptilo.nav_customize_reset,
    cancel: t.ptilo.cancel,
    save: t.ptilo.nav_customize_save,
    saveFailed: t.ptilo.nav_customize_save_failed,
    done: t.ptilo.done,
    shuffle: strings.navLayerShuffle,
    randomOnSelect: strings.navRandomOnSelect,
    layeredIcons: strings.navLayeredIcons,
    editLayers: strings.navLayerEdit,
    back: strings.navLayerBack,
    front: strings.navLayerFront,
  );

  var sidebarMaterialEnabled = settingsStore.boolValue(
    'appearance.sidebarMaterial',
    false,
  );
  var sidebarMaterialOpacityPercent = settingsStore
      .intValue('appearance.sidebarMaterialOpacity', 50)
      .clamp(0, 100);

  return showVenireNavigationCustomizationDialog(
    context,
    dialogKey: const ValueKey('ptilo_dock_customization_dialog'),
    availableEntries: allowed,
    desktop: desktopDraft.copyWith(layers: layers, layeredIcons: layeredIcons),
    mobile: mobileDraft.copyWith(layers: layers, layeredIcons: layeredIcons),
    defaultDesktop: defaultDesktop,
    defaultMobile: defaultMobile,
    minMainPages: 1,
    labels: labels,
    footer:
        defaultTargetPlatform == TargetPlatform.macOS ||
            defaultTargetPlatform == TargetPlatform.windows
        ? StatefulBuilder(
            builder: (context, setState) => Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                VenireSwitchListTile(
                  key: const ValueKey('appearance/sidebarMaterial'),
                  title: Text(t.ptilo.sidebar_material),
                  value: sidebarMaterialEnabled,
                  onChanged: (enabled) {
                    setState(() => sidebarMaterialEnabled = enabled);
                    settingsStore.setValue(
                      'appearance.sidebarMaterial',
                      enabled,
                    );
                  },
                ),
                if (sidebarMaterialEnabled)
                  Padding(
                    padding: const EdgeInsetsDirectional.only(
                      start: 16,
                      end: 16,
                      bottom: 8,
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        Row(
                          children: [
                            Expanded(
                              child: Text(t.ptilo.sidebar_material_opacity),
                            ),
                            Text(
                              t.ptilo.sidebar_material_percent(
                                ph1: sidebarMaterialOpacityPercent,
                              ),
                            ),
                          ],
                        ),
                        VenireSlider(
                          key: const ValueKey(
                            'appearance/sidebarMaterialOpacity',
                          ),
                          value: sidebarMaterialOpacityPercent.toDouble(),
                          min: 0,
                          max: 100,
                          divisions: 20,
                          label: t.ptilo.sidebar_material_percent(
                            ph1: sidebarMaterialOpacityPercent,
                          ),
                          onChanged: (value) {
                            final next = value.round().clamp(0, 100);
                            setState(
                              () => sidebarMaterialOpacityPercent = next,
                            );
                            settingsStore.setValue(
                              'appearance.sidebarMaterialOpacity',
                              next,
                            );
                          },
                        ),
                      ],
                    ),
                  ),
              ],
            ),
          )
        : null,
    onSave: (nextDesktop, nextMobile) {
      final patch = <String, Object>{
        if (nextDesktop.layeredIcons != layeredIcons)
          'navigation.layeredIcons': nextDesktop.layeredIcons,
      };
      final encodedLayers = {
        for (final entry in nextDesktop.layers.entries)
          entry.key: entry.value.toJson(),
      };
      if (siteScoped) {
        final allLayouts = Map<String, Map<String, Object?>>.of(
          _readSiteDockLayouts(settingsStore),
        );
        final sitePatch = <String, Object?>{
          ...?allLayouts[effectiveWorkspace!.id],
          'tabLayers': encodedLayers,
        };
        void addSiteLayout(
          VenireNavigationLayoutDraft draft, {
          required bool mobile,
        }) {
          final clean = dedupeVenireNavigationDraft(
            main: draft.main,
            actions: draft.actions,
          );
          final orderKey = mobile ? 'mobileDockTabOrder' : 'dockTabOrder';
          final hiddenKey = mobile ? 'mobileDockHiddenTabs' : 'dockHiddenTabs';
          final actionsKey = mobile ? 'mobileActionIds' : 'desktopActionIds';
          final allPageIds = [
            for (final spec in allowed)
              if (!spec.isAction) spec.id,
          ];
          sitePatch[orderKey] = clean.main;
          sitePatch[hiddenKey] = [
            for (final id in allPageIds)
              if (!clean.main.contains(id)) id,
          ];
          sitePatch[actionsKey] = clean.actions;
        }

        addSiteLayout(nextDesktop, mobile: false);
        if (nextMobile != null) addSiteLayout(nextMobile, mobile: true);
        allLayouts[effectiveWorkspace.id] = sitePatch;
        return settingsStore.setValues({
          ...patch,
          kPtiloSiteDockLayoutsKey: jsonEncode(allLayouts),
        }, optimistic: false);
      }

      if (nextDesktop.layers.isNotEmpty || layers.isNotEmpty) {
        patch['navigation.tabLayers'] = jsonEncode(encodedLayers);
      }
      void addLayout(
        VenireNavigationLayoutDraft draft, {
        required bool mobile,
      }) {
        final clean = dedupeVenireNavigationDraft(
          main: draft.main,
          actions: draft.actions,
        );
        final orderKey = mobile ? 'mobileDockTabOrder' : 'dockTabOrder';
        final hiddenKey = mobile ? 'mobileDockHiddenTabs' : 'dockHiddenTabs';
        final actionsKey = mobile ? 'mobileActionIds' : 'desktopActionIds';
        patch['navigation.$orderKey'] = clean.main;
        patch['navigation.$hiddenKey'] = [
          for (final tab in PtiloTab.values)
            if (!clean.main.contains(tab.name)) tab.name,
        ];
        patch['navigation.$actionsKey'] = clean.actions;
      }

      addLayout(nextDesktop, mobile: false);
      if (nextMobile != null) addLayout(nextMobile, mobile: true);
      return settingsStore.setValues(patch, optimistic: false);
    },
  );
}
