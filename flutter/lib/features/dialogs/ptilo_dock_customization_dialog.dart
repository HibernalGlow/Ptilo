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

List<String> _defaultMobileTabIdsForWorkspace(PtiloWorkspaceDef? workspace) {
  final archetype = workspace?.archetype ?? PtiloSiteArchetype.pixiv;
  final preferred = switch (archetype) {
    PtiloSiteArchetype.messaging ||
    PtiloSiteArchetype.social => const <String>[],
    PtiloSiteArchetype.pixiv => _kDefaultMobileTabIds,
    PtiloSiteArchetype.creatorArchive => const [
      'recommend',
      'search',
      'following',
      'library',
      'me',
    ],
    PtiloSiteArchetype.booru => const [
      'recommend',
      'search',
      'library',
      'downloads',
      'me',
    ],
  };
  if (workspace == null) return preferred;
  final filtered = [
    for (final id in preferred)
      if (workspace.allowsTabName(id)) id,
  ];
  if (filtered.isNotEmpty) return filtered;
  return allowedPtiloTabsForWorkspace(workspace)
      .take(4)
      .map((tab) => tab.name)
      .toList(growable: false);
}

String _groupLabelForTab(PtiloTab tab) {
  if (tab.isBrowseGroup) return t.ptilo.explore;
  if (tab.isLibraryGroup) return t.ptilo.personal_assets;
  return t.ptilo.tools;
}

/// 构造 Ptilo 全部可配置导航条目规格（按当前站点/工作空间过滤并适配语义标签），
/// 全量接入共享 FlClash Glyph 双态图标（未选中描边 / 选中填充）。
List<VenireNavigationEntrySpec> buildPtiloNavigationEntrySpecs({
  PtiloWorkspaceDef? workspace,
  BuildContext? context,
}) => [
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

/// 解析 `navigation.dockTabOrder`（去重、补齐缺项、按当前工作空间过滤，失败回退可用默认列表）。
List<PtiloTab> resolvePtiloDockTabOrder(
  PtiloSettingsStore? settingsStore, {
  PtiloWorkspaceDef? workspace,
}) {
  final allowedTabs = allowedPtiloTabsForWorkspace(workspace);
  final byName = {for (final tab in allowedTabs) tab.name: tab};
  final siteLayout = _siteDockLayoutFor(settingsStore, workspace);
  final rawList = siteLayout != null && siteLayout.containsKey('dockTabOrder')
      ? _decodeDynamicStringList(siteLayout['dockTabOrder'])
      : _decodeStringList(
          settingsStore?.stringValue('navigation.dockTabOrder', '') ?? '',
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

/// 解析 `navigation.dockHiddenTabs`（空值或解析失败均视为空集合，按当前工作空间过滤）。
Set<PtiloTab> resolvePtiloDockHiddenTabs(
  PtiloSettingsStore? settingsStore, {
  PtiloWorkspaceDef? workspace,
}) {
  final allowedTabs = allowedPtiloTabsForWorkspace(workspace);
  final byName = {for (final tab in allowedTabs) tab.name: tab};
  final siteLayout = _siteDockLayoutFor(settingsStore, workspace);
  final rawList = siteLayout != null && siteLayout.containsKey('dockHiddenTabs')
      ? _decodeDynamicStringList(siteLayout['dockHiddenTabs'])
      : _decodeStringList(
          settingsStore?.stringValue('navigation.dockHiddenTabs', '') ?? '',
        );
  return {
    for (final entry in rawList)
      if (byName[entry] != null) byName[entry]!,
  };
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
  final allowedTabs = allowedPtiloTabsForWorkspace(workspace);
  final defaultTabIds = [for (final tab in allowedTabs) tab.name];
  if (settingsStore == null) return defaultTabIds;

  final siteLayout = _siteDockLayoutFor(settingsStore, workspace);
  final rawOrder = siteLayout != null && siteLayout.containsKey('dockTabOrder')
      ? _decodeDynamicStringList(siteLayout['dockTabOrder'])
      : _decodeStringList(
          settingsStore.stringValue('navigation.dockTabOrder', ''),
        );
  final hiddenNames = {
    for (final tab in resolvePtiloDockHiddenTabs(
      settingsStore,
      workspace: workspace,
    ))
      tab.name,
  };
  final candidate = <String>[
    for (final id in rawOrder)
      if (!hiddenNames.contains(id)) id,
    for (final tab in allowedTabs)
      if (!hiddenNames.contains(tab.name) && !rawOrder.contains(tab.name))
        tab.name,
  ];
  return resolveVenireMainEntryIds(
    stored: candidate,
    allowed: allowed,
    fallback: defaultTabIds,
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
List<String> _resolvePtiloMobileMainEntryIds(
  PtiloSettingsStore? settingsStore, {
  PtiloWorkspaceDef? workspace,
}) {
  final allowed = buildPtiloNavigationEntrySpecs(workspace: workspace);
  final defaultMobileIds = _defaultMobileTabIdsForWorkspace(workspace);
  final siteLayout = _siteDockLayoutFor(settingsStore, workspace);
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
    );
  }
  if (settingsStore != null &&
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
    );
  }
  final desktopVisible = resolvePtiloDockVisibleTabs(
    settingsStore,
    workspace: workspace,
  );
  final mobile = desktopVisible
      .where((tab) => defaultMobileIds.contains(tab.name))
      .map((tab) => tab.name)
      .toList();
  if (mobile.isNotEmpty) return mobile;
  return desktopVisible.take(4).map((tab) => tab.name).toList(growable: false);
}

/// 解析移动端 Dock 可见标签列表（若未单独配置移动端，则跟随桌面顺序筛选核心移动入口）。
List<PtiloTab> resolvePtiloMobileVisibleTabs(
  PtiloSettingsStore? settingsStore, {
  PtiloWorkspaceDef? workspace,
}) {
  final ids = _resolvePtiloMobileMainEntryIds(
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
  final allowedTabs = allowedPtiloTabsForWorkspace(effectiveWorkspace);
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
    main: _resolvePtiloMobileMainEntryIds(
      settingsStore,
      workspace: effectiveWorkspace,
    ),
    actions: resolvePtiloMobileActionIds(
      settingsStore,
      workspace: effectiveWorkspace,
    ),
  );
  final defaultDesktop = VenireNavigationLayoutDraft(
    main: [for (final tab in allowedTabs) tab.name],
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
          sitePatch[orderKey] = clean.main;
          sitePatch[hiddenKey] = [
            for (final tab in allowedTabs)
              if (!clean.main.contains(tab.name)) tab.name,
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
