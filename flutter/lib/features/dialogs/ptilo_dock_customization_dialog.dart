import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';

/// Ptilo 侧栏快捷动作条目 ID（可在「自定义导航」中放入主区或底部快捷区，也可隐藏）。
abstract final class PtiloSidebarActionIds {
  static const String toggleUiMode = 'action_toggle_ui_mode';
  static const String quickHub = 'action_quick_hub';
  static const String customizeNavigation = 'action_customize_navigation';

  static const List<String> all = [
    toggleUiMode,
    quickHub,
    customizeNavigation,
  ];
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

String _groupLabelForTab(PtiloTab tab) {
  if (tab.isBrowseGroup) return t.ptilo.explore;
  if (tab.isLibraryGroup) return t.ptilo.personal_assets;
  return t.ptilo.tools;
}

/// 构造 Ptilo 全部可配置导航条目规格（11 个页面 + 2 个侧栏动作），
/// 全量接入共享 FlClash Glyph 双态图标（未选中描边 / 选中填充）。
List<VenireNavigationEntrySpec> buildPtiloNavigationEntrySpecs() => [
  for (final tab in PtiloTab.values)
    VenireNavigationEntrySpec(
      id: tab.name,
      label: tab.labelT,
      glyph: tab.glyph,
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

/// 解析 `navigation.dockTabOrder`（去重、补齐缺项、失败回退 `PtiloTab.values`）。
List<PtiloTab> resolvePtiloDockTabOrder(PtiloSettingsStore? settingsStore) {
  final raw = settingsStore?.stringValue('navigation.dockTabOrder', '') ?? '';
  final byName = {for (final tab in PtiloTab.values) tab.name: tab};
  final parsed = <PtiloTab>[];
  for (final entry in _decodeStringList(raw)) {
    final tab = byName[entry];
    if (tab != null && !parsed.contains(tab)) parsed.add(tab);
  }
  for (final tab in PtiloTab.values) {
    if (!parsed.contains(tab)) parsed.add(tab);
  }
  return parsed;
}

/// 解析 `navigation.dockHiddenTabs`（空值或解析失败均视为空集合）。
Set<PtiloTab> resolvePtiloDockHiddenTabs(PtiloSettingsStore? settingsStore) {
  final raw = settingsStore?.stringValue('navigation.dockHiddenTabs', '') ?? '';
  final byName = {for (final tab in PtiloTab.values) tab.name: tab};
  return {
    for (final entry in _decodeStringList(raw))
      if (byName[entry] != null) byName[entry]!,
  };
}

/// 返回最终应在桌面导航栏显示的有序页面标签（至少保留 1 项）。
List<PtiloTab> resolvePtiloDockVisibleTabs(PtiloSettingsStore? settingsStore) {
  final order = resolvePtiloDockTabOrder(settingsStore);
  final hidden = resolvePtiloDockHiddenTabs(settingsStore);
  final visible = [
    for (final tab in order)
      if (!hidden.contains(tab)) tab,
  ];
  return visible.isNotEmpty ? visible : <PtiloTab>[PtiloTab.settings];
}

/// 解析桌面端**主导航区**完整条目列表（含用户拖入主区的快捷动作）。
List<String> resolvePtiloDesktopMainEntryIds(
  PtiloSettingsStore? settingsStore,
) {
  final allowed = buildPtiloNavigationEntrySpecs();
  final defaultTabIds = [for (final tab in PtiloTab.values) tab.name];
  if (settingsStore == null) return defaultTabIds;

  final rawOrder = _decodeStringList(
    settingsStore.stringValue('navigation.dockTabOrder', ''),
  );
  final hiddenNames = {
    for (final tab in resolvePtiloDockHiddenTabs(settingsStore)) tab.name,
  };
  final candidate = <String>[
    for (final id in rawOrder)
      if (!hiddenNames.contains(id)) id,
    for (final tab in PtiloTab.values)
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
List<String> resolvePtiloDesktopActionIds(PtiloSettingsStore? settingsStore) {
  final allowed = buildPtiloNavigationEntrySpecs();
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
  PtiloSettingsStore? settingsStore,
) {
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
      allowed: buildPtiloNavigationEntrySpecs(),
      fallback: _kDefaultMobileTabIds,
    );
  }
  final desktopVisible = resolvePtiloDockVisibleTabs(settingsStore);
  final mobile = desktopVisible
      .where((tab) => _kDefaultMobileTabIds.contains(tab.name))
      .map((tab) => tab.name)
      .toList();
  if (mobile.isNotEmpty) return mobile;
  return desktopVisible.take(4).map((tab) => tab.name).toList(growable: false);
}

/// 解析移动端 Dock 可见标签列表（若未单独配置移动端，则跟随桌面顺序筛选核心移动入口）。
List<PtiloTab> resolvePtiloMobileVisibleTabs(
  PtiloSettingsStore? settingsStore,
) {
  final ids = _resolvePtiloMobileMainEntryIds(settingsStore);
  final byName = {for (final tab in PtiloTab.values) tab.name: tab};
  final tabs = [
    for (final id in ids)
      if (byName[id] case final tab?) tab,
  ];
  return tabs.isEmpty
      ? [for (final id in _kDefaultMobileTabIds) byName[id]!]
      : tabs.take(5).toList(growable: false);
}

/// 解析移动端 Dock 快捷动作列表（未配置时为空）。
List<String> resolvePtiloMobileActionIds(PtiloSettingsStore? settingsStore) {
  final allowed = buildPtiloNavigationEntrySpecs();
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
/// 支持「桌面侧栏 / 移动端 Dock」双页签与「主导航区 / 底部快捷区」双分段。
Future<void> showPtiloDockCustomizationDialog(
  BuildContext context, {
  required PtiloSettingsStore settingsStore,
}) {
  final allowed = buildPtiloNavigationEntrySpecs();
  final desktopDraft = dedupeVenireNavigationDraft(
    main: resolvePtiloDesktopMainEntryIds(settingsStore),
    actions: resolvePtiloDesktopActionIds(settingsStore),
  );
  final mobileDraft = dedupeVenireNavigationDraft(
    main: _resolvePtiloMobileMainEntryIds(settingsStore),
    actions: resolvePtiloMobileActionIds(settingsStore),
  );
  final defaultDesktop = VenireNavigationLayoutDraft(
    main: [for (final tab in PtiloTab.values) tab.name],
    actions: kDefaultPtiloDesktopActionIds,
  );
  const defaultMobile = VenireNavigationLayoutDraft(
    main: _kDefaultMobileTabIds,
    actions: [],
  );

  final labels = VenireNavigationCustomizationLabels(
    title: t.ptilo.nav_customize_title,
    hint: t.ptilo.nav_customize_hint,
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
  );

  return showVenireNavigationCustomizationDialog(
    context,
    dialogKey: const ValueKey('ptilo_dock_customization_dialog'),
    availableEntries: allowed,
    desktop: desktopDraft,
    mobile: mobileDraft,
    defaultDesktop: defaultDesktop,
    defaultMobile: defaultMobile,
    minMainPages: 1,
    labels: labels,
    onSave: (nextDesktop, nextMobile) {
      final patch = <String, Object>{};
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
