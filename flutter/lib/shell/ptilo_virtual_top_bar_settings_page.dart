import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

/// 导航设置子页面：专门用于配置「全局默认顶部功能区」的虚拟顶部功能区工作台。
///
/// 在此页面调整的配置将作为全站默认基线（`defaultConfig`），所有未设置独立覆盖的页面自动继承；
/// 同时可一览各页面独立覆盖状态并一键恢复跟随全局默认。
class PtiloVirtualTopBarSettingsPage extends StatefulWidget {
  const PtiloVirtualTopBarSettingsPage({
    super.key,
    required this.settingsStore,
  });

  final PtiloSettingsStore settingsStore;

  static Future<void> open(
    BuildContext context, {
    required PtiloSettingsStore settingsStore,
  }) => Navigator.of(context).push<void>(
    MaterialPageRoute<void>(
      builder: (_) =>
          PtiloVirtualTopBarSettingsPage(settingsStore: settingsStore),
    ),
  );

  @override
  State<PtiloVirtualTopBarSettingsPage> createState() =>
      _PtiloVirtualTopBarSettingsPageState();
}

class _PtiloVirtualTopBarSettingsPageState
    extends State<PtiloVirtualTopBarSettingsPage> {
  int _previewTab = 0;

  List<PtiloHeaderActionSpec> get _virtualTopBarSpecs =>
      buildPtiloDefaultTopBarSpecs(
        onSync: () {},
        onOpenSettings: () {},
        onOpenSearch: () {},
        onOpenQuickReview: () {},
        onRefresh: () {},
      );

  List<PtiloHeaderTabOption<int>> get _virtualTabs => [
    PtiloHeaderTabOption<int>(
      value: 0,
      label: t.ptilo.recommended,
      iconBuilder: (selected) => PtiloVectorIcon(
        PtiloVectorIconData.recommend,
        size: 18,
        filled: selected,
        animated: true,
      ),
    ),
    PtiloHeaderTabOption<int>(
      value: 1,
      label: t.ptilo.hot_tags,
      iconBuilder: (selected) => PtiloVectorIcon(
        PtiloVectorIconData.label,
        size: 18,
        filled: selected,
        animated: true,
      ),
    ),
    PtiloHeaderTabOption<int>(
      value: 2,
      label: t.ptilo.following_feed,
      iconBuilder: (selected) => Icon(
        selected ? Icons.view_stream_rounded : Icons.view_stream_outlined,
        size: 18,
      ),
    ),
  ];

  List<PtiloHeaderActionSpec> get _virtualPageActionSpecs => [
    PtiloHeaderActionSpec(
      id: 'layout',
      label: '切换布局',
      icon: PtiloVectorIcon(PtiloVectorIconData.listView, size: 18),
      onPressed: () {},
    ),
    PtiloHeaderActionSpec(
      id: 'quickReview',
      label: t.ptilo.quick_review,
      icon: PtiloVectorIcon(PtiloVectorIconData.play, size: 18),
      onPressed: () {},
    ),
    PtiloHeaderActionSpec(
      id: 'r18',
      label: t.ptilo.r18_channel,
      icon: PtiloVectorIcon(PtiloVectorIconData.r18Badge, size: 18),
      onPressed: () {},
    ),
    PtiloHeaderActionSpec(
      id: 'refresh',
      label: t.ptilo.refresh,
      icon: PtiloVectorIcon(PtiloVectorIconData.refresh, size: 18),
      onPressed: () {},
    ),
    PtiloHeaderActionSpec(
      id: 'density',
      label: '布局与密度',
      icon: const Icon(Icons.tune_rounded, size: 18),
      onPressed: () {},
      defaultPlacement: PtiloHeaderItemPlacement.overflow,
    ),
    PtiloHeaderActionSpec(
      id: 'history',
      label: t.ptilo.recommend_history,
      icon: const Icon(Icons.history_rounded, size: 18),
      onPressed: () {},
      defaultPlacement: PtiloHeaderItemPlacement.overflow,
    ),
  ];

  Future<void> _updateDefaultConfig(
    PtiloTopBarZoneConfig Function(PtiloTopBarZoneConfig current) transform,
  ) async {
    final current = loadPtiloTopBarCustomization(widget.settingsStore);
    final next = current.withDefault(transform(current.defaultConfig));
    await widget.settingsStore.setValue(
      kPtiloTopBarCustomizationKey,
      jsonEncode(next.toJson()),
    );
  }

  Future<void> _setBubblePlacement(MobileBubblePlacement placement) async {
    await widget.settingsStore.setValue(
      'navigation.mobileBubblePlacement',
      placement.settingValue,
    );
  }

  Future<void> _clearPageOverride(String pageId) async {
    final current = loadPtiloTopBarCustomization(widget.settingsStore);
    final next = current.clearPageOverride(pageId);
    await widget.settingsStore.setValue(
      kPtiloTopBarCustomizationKey,
      jsonEncode(next.toJson()),
    );
  }

  Future<void> _resetGlobalDefault() async {
    final current = loadPtiloTopBarCustomization(widget.settingsStore);
    final next = current.withDefault(PtiloTopBarZoneConfig.globalDefault);
    await widget.settingsStore.setValues({
      kPtiloTopBarCustomizationKey: jsonEncode(next.toJson()),
      'navigation.mobileBubblePlacement':
          MobileBubblePlacement.floatingAboveDock.settingValue,
    });
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    return ListenableBuilder(
      listenable: widget.settingsStore,
      builder: (context, _) {
        final customization = loadPtiloTopBarCustomization(
          widget.settingsStore,
        );
        final cfg = customization.defaultConfig;
        final bubblePlacement = MobileBubblePlacement.fromSetting(
          widget.settingsStore.stringValue(
            'navigation.mobileBubblePlacement',
            MobileBubblePlacement.floatingAboveDock.settingValue,
          ),
        );
        final topBarSpecs = _virtualTopBarSpecs;
        final pageSpecs = _virtualPageActionSpecs;
        final topRules = cfg.normalizedRules(
          configured: cfg.topBarActions,
          available: [
            for (final s in topBarSpecs)
              (id: s.id, defaultPlacement: s.defaultPlacement),
          ],
        );
        final pageRules = cfg.normalizedRules(
          configured: cfg.pageActions,
          available: [
            for (final s in pageSpecs)
              (id: s.id, defaultPlacement: s.defaultPlacement),
          ],
        );

        void setRulePlacement({
          required bool isTopBar,
          required String id,
          required PtiloHeaderItemPlacement placement,
        }) {
          _updateDefaultConfig((current) {
            final source = isTopBar ? topRules : pageRules;
            final updated = [
              for (final r in source)
                if (r.id == id) r.copyWith(placement: placement) else r,
            ];
            return isTopBar
                ? current.copyWith(topBarActions: updated)
                : current.copyWith(pageActions: updated);
          });
        }

        void moveRule({
          required bool isTopBar,
          required int index,
          required int delta,
        }) {
          _updateDefaultConfig((current) {
            final list = List<PtiloHeaderItemRule>.of(
              isTopBar ? topRules : pageRules,
            );
            final target = index + delta;
            if (target < 0 || target >= list.length) return current;
            final item = list.removeAt(index);
            list.insert(target, item);
            return isTopBar
                ? current.copyWith(topBarActions: list)
                : current.copyWith(pageActions: list);
          });
        }

        const managedPages = [
          PtiloTopBarPageIds.recommend,
          PtiloTopBarPageIds.discover,
          PtiloTopBarPageIds.following,
          PtiloTopBarPageIds.me,
        ];

        return Scaffold(
          backgroundColor: scheme.surfaceContainerLowest,
          appBar: AppBar(
            title: const Text('虚拟顶部功能区（全局默认）'),
            actions: [
              TextButton.icon(
                onPressed: _resetGlobalDefault,
                icon: const Icon(Icons.restart_alt_rounded, size: 18),
                label: const Text('恢复默认'),
              ),
              const SizedBox(width: 8),
            ],
          ),
          body: Align(
            alignment: Alignment.topCenter,
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 820),
              child: ListView(
                padding: const EdgeInsets.fromLTRB(16, 8, 16, 36),
                children: [
                  // 虚拟顶部功能区实时交互预览
                  _VirtualTopBarPreviewCard(
                    config: cfg,
                    bubblePlacement: bubblePlacement,
                    topBarSpecs: topBarSpecs,
                    pageActionSpecs: pageSpecs,
                    tabs: _virtualTabs,
                    selectedTab: _previewTab,
                    onSelectTab: (idx) => setState(() => _previewTab = idx),
                  ),
                  const SizedBox(height: 16),
                  _SubPageSectionHeader(
                    title: '默认布局与形态',
                    subtitle: '所有未单独覆盖的页面都会即时继承这里的设置',
                  ),
                  const SizedBox(height: 8),
                  Material(
                    color: scheme.surfaceContainer,
                    borderRadius: BorderRadius.circular(20),
                    clipBehavior: Clip.antiAlias,
                    child: Column(
                      children: [
                        SwitchListTile.adaptive(
                          title: const Text('顶栏嵌入搜索框'),
                          subtitle: const Text('在右上角功能区左侧展示 Material 3 搜索栏'),
                          value: cfg.showSearchBox,
                          onChanged: (v) => _updateDefaultConfig(
                            (c) => c.copyWith(showSearchBox: v),
                          ),
                        ),
                        Divider(
                          height: 1,
                          indent: 16,
                          endIndent: 16,
                          color: scheme.outlineVariant.withValues(alpha: 0.25),
                        ),
                        SwitchListTile.adaptive(
                          title: const Text('合并功能区为单行'),
                          subtitle: const Text('将分段 Tab 与页面连续按钮组紧凑排布在同一行'),
                          value: cfg.mergeHeaderRows,
                          onChanged: (v) => _updateDefaultConfig(
                            (c) => c.copyWith(mergeHeaderRows: v),
                          ),
                        ),
                        Divider(
                          height: 1,
                          indent: 16,
                          endIndent: 16,
                          color: scheme.outlineVariant.withValues(alpha: 0.25),
                        ),
                        Padding(
                          padding: const EdgeInsets.fromLTRB(16, 12, 16, 12),
                          child: Row(
                            children: [
                              Expanded(
                                child: Text(
                                  'Tab 展开样式',
                                  style: textTheme.bodyMedium?.copyWith(
                                    fontWeight: FontWeight.w600,
                                  ),
                                ),
                              ),
                              ConnectedButtonGroup.singleSelect<
                                PtiloTopBarTabMode
                              >(
                                size: ConnectedButtonSize.xs,
                                height: 32,
                                selected: cfg.tabDisplayMode,
                                options: [
                                  for (final m in PtiloTopBarTabMode.values)
                                    ConnectedButtonOption(
                                      value: m,
                                      label: Text(m.label),
                                    ),
                                ],
                                onChanged: (mode) => _updateDefaultConfig(
                                  (c) => c.copyWith(tabDisplayMode: mode),
                                ),
                              ),
                            ],
                          ),
                        ),
                        Divider(
                          height: 1,
                          indent: 16,
                          endIndent: 16,
                          color: scheme.outlineVariant.withValues(alpha: 0.25),
                        ),
                        Padding(
                          padding: const EdgeInsets.fromLTRB(16, 12, 16, 14),
                          child: Row(
                            children: [
                              Expanded(
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text(
                                      '工作区气泡摆位',
                                      style: textTheme.bodyMedium?.copyWith(
                                        fontWeight: FontWeight.w600,
                                      ),
                                    ),
                                    Text(
                                      '选择「嵌入顶栏」时将占用下方气泡虚位',
                                      style: textTheme.labelSmall?.copyWith(
                                        color: scheme.onSurfaceVariant,
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                              ConnectedButtonGroup.singleSelect<
                                MobileBubblePlacement
                              >(
                                size: ConnectedButtonSize.xs,
                                height: 32,
                                selected: bubblePlacement,
                                options: const [
                                  ConnectedButtonOption(
                                    value: MobileBubblePlacement.inTopBar,
                                    label: Text('嵌入顶栏'),
                                  ),
                                  ConnectedButtonOption(
                                    value: MobileBubblePlacement.inBottomDock,
                                    label: Text('嵌入底栏'),
                                  ),
                                  ConnectedButtonOption(
                                    value:
                                        MobileBubblePlacement.floatingAboveDock,
                                    label: Text('悬浮上方'),
                                  ),
                                ],
                                onChanged: _setBubblePlacement,
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 18),
                  _SubPageSectionHeader(
                    title: '默认右上角顶栏按钮组',
                    subtitle: '控制全局默认的右上角按钮顺序、气泡虚位以及「显示 / 更多 / 隐藏」',
                  ),
                  const SizedBox(height: 8),
                  _VirtualRuleListCard(
                    specs: topBarSpecs,
                    rules: topRules,
                    onChangePlacement: (id, p) => setRulePlacement(
                      isTopBar: true,
                      id: id,
                      placement: p,
                    ),
                    onMove: (idx, delta) => moveRule(
                      isTopBar: true,
                      index: idx,
                      delta: delta,
                    ),
                  ),
                  const SizedBox(height: 18),
                  _SubPageSectionHeader(
                    title: '默认页面按钮组',
                    subtitle: '控制各页面下方连续按钮组的默认排序与显隐（页面仅显示自身支持的按钮）',
                  ),
                  const SizedBox(height: 8),
                  _VirtualRuleListCard(
                    specs: pageSpecs,
                    rules: pageRules,
                    onChangePlacement: (id, p) => setRulePlacement(
                      isTopBar: false,
                      id: id,
                      placement: p,
                    ),
                    onMove: (idx, delta) => moveRule(
                      isTopBar: false,
                      index: idx,
                      delta: delta,
                    ),
                  ),
                  const SizedBox(height: 18),
                  _SubPageSectionHeader(
                    title: '各页面独立覆盖状态',
                    subtitle: '如需针对某个页面单独定制，可在该页面顶栏长按或点「··· → 自定义顶部功能区」',
                  ),
                  const SizedBox(height: 8),
                  Material(
                    color: scheme.surfaceContainer,
                    borderRadius: BorderRadius.circular(20),
                    clipBehavior: Clip.antiAlias,
                    child: Column(
                      children: [
                        for (var i = 0; i < managedPages.length; i++) ...[
                          if (i > 0)
                            Divider(
                              height: 1,
                              indent: 16,
                              endIndent: 16,
                              color: scheme.outlineVariant.withValues(
                                alpha: 0.25,
                              ),
                            ),
                          () {
                            final pageId = managedPages[i];
                            final overridden = customization.hasOverride(
                              pageId,
                            );
                            return ListTile(
                              dense: true,
                              leading: Icon(
                                overridden
                                    ? Icons.layers_rounded
                                    : Icons.link_rounded,
                                size: 18,
                                color: overridden
                                    ? scheme.primary
                                    : scheme.onSurfaceVariant,
                              ),
                              title: Text(
                                PtiloTopBarPageIds.labelOf(pageId),
                                style: textTheme.bodyMedium?.copyWith(
                                  fontWeight: FontWeight.w600,
                                ),
                              ),
                              subtitle: Text(
                                overridden ? '已启用独立覆盖' : '跟随全局默认',
                                style: textTheme.labelSmall?.copyWith(
                                  color: overridden
                                      ? scheme.primary
                                      : scheme.onSurfaceVariant,
                                ),
                              ),
                              trailing: overridden
                                  ? TextButton(
                                      onPressed: () =>
                                          _clearPageOverride(pageId),
                                      child: const Text('恢复跟随默认'),
                                    )
                                  : null,
                            );
                          }(),
                        ],
                      ],
                    ),
                  ),
                ],
              ),
            ),
          ),
        );
      },
    );
  }
}

class _VirtualTopBarPreviewCard extends StatelessWidget {
  const _VirtualTopBarPreviewCard({
    required this.config,
    required this.bubblePlacement,
    required this.topBarSpecs,
    required this.pageActionSpecs,
    required this.tabs,
    required this.selectedTab,
    required this.onSelectTab,
  });

  final PtiloTopBarZoneConfig config;
  final MobileBubblePlacement bubblePlacement;
  final List<PtiloHeaderActionSpec> topBarSpecs;
  final List<PtiloHeaderActionSpec> pageActionSpecs;
  final List<PtiloHeaderTabOption<int>> tabs;
  final int selectedTab;
  final ValueChanged<int> onSelectTab;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final activeInTopBar = bubblePlacement == MobileBubblePlacement.inTopBar;

    return Container(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 14),
      decoration: BoxDecoration(
        color: scheme.surface,
        borderRadius: BorderRadius.circular(24),
        border: Border.all(
          color: scheme.outlineVariant.withValues(alpha: 0.45),
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              Icon(Icons.visibility_outlined, size: 14, color: scheme.primary),
              const SizedBox(width: 6),
              Text(
                '虚拟顶部功能区 · 实时交互预览',
                style: Theme.of(context).textTheme.labelMedium?.copyWith(
                  color: scheme.primary,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ],
          ),
          const SizedBox(height: 12),
          PtiloMobileBrandTopBar(
            previewOnly: true,
            config: config,
            actionSpecs: topBarSpecs,
            workspaceBubble: Container(
              height: 38,
              padding: const EdgeInsets.symmetric(horizontal: 8),
              decoration: ShapeDecoration(
                color: activeInTopBar
                    ? scheme.secondaryContainer
                    : scheme.surfaceContainerHigh.withValues(alpha: 0.6),
                shape: RoundedSuperellipseBorder(
                  borderRadius: BorderRadius.circular(VenireShapes.full),
                  side: BorderSide(
                    color: activeInTopBar
                        ? scheme.primary.withValues(alpha: 0.35)
                        : scheme.outlineVariant.withValues(alpha: 0.65),
                  ),
                ),
              ),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(
                    Icons.workspaces_rounded,
                    size: 14,
                    color: activeInTopBar
                        ? scheme.onSecondaryContainer
                        : scheme.onSurfaceVariant,
                  ),
                  const SizedBox(width: 4),
                  Text(
                    activeInTopBar ? '气泡 · 2' : '气泡虚位',
                    style: Theme.of(context).textTheme.labelSmall?.copyWith(
                      fontWeight: FontWeight.w700,
                      color: activeInTopBar
                          ? scheme.onSecondaryContainer
                          : scheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ),
            ),
            leading: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                const PtiloBrandLogo(size: 28),
                const SizedBox(width: 6),
                Text(
                  'Ptilo',
                  style: Theme.of(context).textTheme.titleSmall?.copyWith(
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(height: 10),
          PtiloUnifiedControlRow<int>(
            config: config,
            actionSpecs: pageActionSpecs,
            tabs: tabs,
            selectedTab: selectedTab,
            onTabChanged: onSelectTab,
            tabHeight: 38,
            actionHeight: 38,
          ),
        ],
      ),
    );
  }
}

class _VirtualRuleListCard extends StatelessWidget {
  const _VirtualRuleListCard({
    required this.specs,
    required this.rules,
    required this.onChangePlacement,
    required this.onMove,
  });

  final List<PtiloHeaderActionSpec> specs;
  final List<PtiloHeaderItemRule> rules;
  final void Function(String id, PtiloHeaderItemPlacement placement)
  onChangePlacement;
  final void Function(int index, int delta) onMove;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final specById = {for (final s in specs) s.id: s};

    return Material(
      color: scheme.surfaceContainer,
      borderRadius: BorderRadius.circular(20),
      clipBehavior: Clip.antiAlias,
      child: Column(
        children: [
          for (var i = 0; i < rules.length; i++)
            () {
              final rule = rules[i];
              final spec = specById[rule.id];
              if (spec == null) return const SizedBox.shrink();
              return Column(
                children: [
                  if (i > 0)
                    Divider(
                      height: 1,
                      indent: 16,
                      endIndent: 16,
                      color: scheme.outlineVariant.withValues(alpha: 0.25),
                    ),
                  Padding(
                    padding: const EdgeInsets.fromLTRB(12, 8, 12, 8),
                    child: Row(
                      children: [
                        SizedBox(
                          width: 28,
                          child: Column(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              InkWell(
                                borderRadius: BorderRadius.circular(6),
                                onTap: i > 0 ? () => onMove(i, -1) : null,
                                child: Icon(
                                  Icons.keyboard_arrow_up_rounded,
                                  size: 16,
                                  color: i > 0
                                      ? scheme.onSurfaceVariant
                                      : scheme.onSurface.withValues(alpha: 0.2),
                                ),
                              ),
                              InkWell(
                                borderRadius: BorderRadius.circular(6),
                                onTap: i < rules.length - 1
                                    ? () => onMove(i, 1)
                                    : null,
                                child: Icon(
                                  Icons.keyboard_arrow_down_rounded,
                                  size: 16,
                                  color: i < rules.length - 1
                                      ? scheme.onSurfaceVariant
                                      : scheme.onSurface.withValues(alpha: 0.2),
                                ),
                              ),
                            ],
                          ),
                        ),
                        const SizedBox(width: 6),
                        IconTheme.merge(
                          data: IconThemeData(
                            size: 18,
                            color: rule.placement == PtiloHeaderItemPlacement.hidden
                                ? scheme.onSurface.withValues(alpha: 0.35)
                                : scheme.onSurfaceVariant,
                          ),
                          child: spec.icon,
                        ),
                        const SizedBox(width: 8),
                        Expanded(
                          child: Text(
                            spec.label,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: Theme.of(context).textTheme.bodyMedium
                                ?.copyWith(
                                  fontWeight: FontWeight.w600,
                                  color:
                                      rule.placement ==
                                          PtiloHeaderItemPlacement.hidden
                                      ? scheme.onSurface.withValues(alpha: 0.45)
                                      : null,
                                ),
                          ),
                        ),
                        const SizedBox(width: 8),
                        ConnectedButtonGroup.singleSelect<
                          PtiloHeaderItemPlacement
                        >(
                          size: ConnectedButtonSize.xs,
                          height: 30,
                          selected:
                              spec.isSlotPlaceholder &&
                                  rule.placement ==
                                      PtiloHeaderItemPlacement.overflow
                              ? PtiloHeaderItemPlacement.visible
                              : rule.placement,
                          options: [
                            for (final p in (
                              spec.isSlotPlaceholder
                                  ? const [
                                      PtiloHeaderItemPlacement.visible,
                                      PtiloHeaderItemPlacement.hidden,
                                    ]
                                  : PtiloHeaderItemPlacement.values
                            ))
                              ConnectedButtonOption(
                                value: p,
                                label: Text(p.label),
                              ),
                          ],
                          onChanged: (next) => onChangePlacement(rule.id, next),
                        ),
                      ],
                    ),
                  ),
                ],
              );
            }(),
        ],
      ),
    );
  }
}

class _SubPageSectionHeader extends StatelessWidget {
  const _SubPageSectionHeader({
    required this.title,
    required this.subtitle,
  });

  final String title;
  final String subtitle;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 4),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            title,
            style: textTheme.labelLarge?.copyWith(
              color: scheme.primary,
              fontWeight: FontWeight.w800,
            ),
          ),
          const SizedBox(height: 2),
          Text(
            subtitle,
            style: textTheme.labelSmall?.copyWith(
              color: scheme.onSurfaceVariant,
            ),
          ),
        ],
      ),
    );
  }
}
