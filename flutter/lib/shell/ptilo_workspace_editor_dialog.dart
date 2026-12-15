import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 站点即空间编辑器：
/// - 默认呈「极简单站模式」（选站点 → 自动套用对应原型与默认首页，改名称/图标/强调色即可）；
/// - 保留「高级：多源与模块定制」折叠区以兼容旧版多图源混流空间，零日常心智开销。
Future<void> showPtiloWorkspaceEditorDialog(
  BuildContext context, {
  required PtiloWorkspaceRegistryController registry,
  required PtiloWorkspaceController workspaceController,
  required PtiloWorkspaceDef initial,
  required bool isNew,
}) async {
  final nameCtrl = TextEditingController(text: initial.name);
  final iconCtrl = TextEditingController(text: initial.icon);
  final subtitleCtrl = TextEditingController(text: initial.subtitle);
  final selectedIds = initial.enabledInstanceIds.toSet();
  final selectedFeatures =
      (initial.features.isNotEmpty
              ? initial.features
              : PtiloWorkspaceFeatureIds.defaultCustom)
          .toSet();
  final selectedVisibleTabs = initial.visibleTabNames
      .map((e) => e.toUpperCase())
      .toSet();
  var selectedAccentArgb = initial.accentColorArgb;
  var selectedScope = initial.defaultGalleryScope;
  var selectedHomeTab = initial.homeTabName.toUpperCase();
  var selectedSearchSource = initial.resolveDefaultSearchInstanceId();
  var showAdvanced =
      !initial.isSingleSite ||
      initial.visibleTabNames.isNotEmpty ||
      initial.defaultGalleryScope.toUpperCase() !=
          PtiloWorkspaceGalleryScopes.single;

  final available = <({String providerId, String instanceId, String label})>[
    (providerId: 'pixiv', instanceId: 'pixiv', label: 'Pixiv'),
    for (final src in workspaceController.inheritedExternalSources)
      (
        providerId: src.descriptor.id,
        instanceId: src.descriptor.id,
        label: src.descriptor.displayName,
      ),
  ];
  final knownIds = {for (final p in available) p.instanceId};
  for (final tpl in kPtiloQuickSiteTemplates) {
    if (tpl.archetype.isStandaloneSite) continue;
    if (knownIds.add(tpl.instanceId)) {
      available.add((
        providerId: tpl.providerId,
        instanceId: tpl.instanceId,
        label: tpl.name,
      ));
    }
  }
  for (final existingId in initial.enabledInstanceIds) {
    if (knownIds.add(existingId)) {
      available.add((
        providerId: existingId,
        instanceId: existingId,
        label: existingId,
      ));
    }
  }

  await showVenireOverlay<void>(
    context: context,
    builder: (dialogCtx) {
      return StatefulBuilder(
        builder: (context, setState) {
          final scheme = Theme.of(context).colorScheme;
          final enabledChoices = [
            for (final p in available)
              if (selectedIds.contains(p.instanceId)) p,
          ];
          if (selectedSearchSource == null ||
              !selectedIds.contains(selectedSearchSource)) {
            selectedSearchSource = enabledChoices.firstOrNull?.instanceId;
          }
          final resolvedArchetype = resolvePtiloSiteArchetypeFromInstances(
            selectedIds,
          );
          final canSave =
              nameCtrl.text.trim().isNotEmpty && selectedIds.isNotEmpty;

          void pickSingleSite(
            ({String providerId, String instanceId, String label}) target,
          ) {
            final tpl = kPtiloQuickSiteTemplates
                .where((e) => e.instanceId == target.instanceId)
                .firstOrNull;
            final arch = resolvePtiloSiteArchetypeForInstance(
              target.instanceId,
            );
            setState(() {
              selectedIds
                ..clear()
                ..add(target.instanceId);
              selectedSearchSource = target.instanceId;
              selectedScope = PtiloWorkspaceGalleryScopes.single;
              selectedHomeTab = arch.defaultHomeTabName;
              if (isNew || nameCtrl.text.trim().isEmpty) {
                nameCtrl.text = tpl?.name ?? target.label;
                iconCtrl.text =
                    tpl?.icon ??
                    target.label
                        .substring(0, target.label.length.clamp(0, 2))
                        .toUpperCase();
                subtitleCtrl.text = tpl?.subtitle ?? arch.subtitle;
                if (tpl != null) selectedAccentArgb = tpl.accentColorArgb;
              }
            });
          }

          return VenireDialogShell(
            key: const ValueKey('ptilo_workspace_editor_dialog'),
            icon: isNew ? Icons.add_box_outlined : Icons.tune_rounded,
            title: isNew
                ? t.ptilo.ws_create_new
                : '${t.ptilo.ws_edit_title}: ${initial.name}',
            subtitle: '当前原型：${resolvedArchetype.label} · ${resolvedArchetype.subtitle}',
            maxWidth: 520,
            actions: [
              if (!isNew &&
                  initial.id != 'ptilo' &&
                  registry.workspaces.length > 1)
                TextButton(
                  key: const ValueKey('ptilo_ws_editor_delete_btn'),
                  onPressed: () async {
                    await registry.delete(initial.id);
                    if (dialogCtx.mounted) Navigator.of(dialogCtx).pop();
                  },
                  child: Text(
                    t.ptilo.ws_delete,
                    style: TextStyle(color: scheme.error),
                  ),
                ),
              TextButton(
                onPressed: () => Navigator.of(dialogCtx).pop(),
                child: Text(t.ptilo.cancel),
              ),
              FilledButton(
                key: const ValueKey('ptilo_ws_editor_save_btn'),
                onPressed: !canSave
                    ? null
                    : () async {
                        final bindings = [
                          for (final p in available)
                            if (selectedIds.contains(p.instanceId))
                              {
                                'providerId': p.providerId,
                                'instanceId': p.instanceId,
                                'enabled': true,
                              },
                        ];
                        final trimmedName = nameCtrl.text.trim();
                        final saved = PtiloWorkspaceDef(
                          id: initial.id,
                          name: trimmedName,
                          icon: iconCtrl.text.trim().isEmpty
                              ? trimmedName.substring(
                                  0,
                                  trimmedName.length.clamp(0, 2),
                                )
                              : iconCtrl.text.trim(),
                          subtitle: subtitleCtrl.text.trim(),
                          providers: bindings,
                          features: selectedFeatures.isNotEmpty
                              ? selectedFeatures.toList(growable: false)
                              : PtiloWorkspaceFeatureIds.defaultCustom,
                          visibleTabNames: selectedVisibleTabs.toList(
                            growable: false,
                          ),
                          homeTabName: selectedHomeTab,
                          defaultGalleryScope: selectedScope,
                          defaultSearchInstanceId:
                              selectedSearchSource ??
                              (bindings.isNotEmpty
                                  ? bindings.first['instanceId']?.toString()
                                  : null),
                          accentColorArgb: selectedAccentArgb,
                          builtIn: initial.builtIn,
                          pinned: initial.pinned,
                          lastUsedAt: initial.lastUsedAt,
                        );
                        await registry.upsert(saved);
                        if (dialogCtx.mounted) Navigator.of(dialogCtx).pop();
                      },
                child: Text(t.ptilo.ws_save),
              ),
            ],
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                _wsSection(
                  title: '选择站点（1 站点 = 1 空间）',
                  icon: Icons.public_rounded,
                  subtitle: '选中后自动套用对应原型，无需手动配混流规则',
                  child: Wrap(
                    spacing: 6,
                    runSpacing: 6,
                    children: [
                      for (final p in available)
                        VenireSelectablePill(
                          selected:
                              selectedIds.length == 1 &&
                              selectedIds.contains(p.instanceId),
                          label: p.label,
                          icon:
                              selectedIds.length == 1 &&
                                  selectedIds.contains(p.instanceId)
                              ? Icons.check_rounded
                              : null,
                          onTap: () => pickSingleSite(p),
                        ),
                    ],
                  ),
                ),
                const SizedBox(height: 12),
                TextField(
                  key: const ValueKey('ptilo_ws_editor_name'),
                  controller: nameCtrl,
                  onChanged: (_) => setState(() {}),
                  decoration: InputDecoration(
                    labelText: t.ptilo.ws_name_label,
                  ),
                ),
                const SizedBox(height: 10),
                Row(
                  children: [
                    Expanded(
                      flex: 2,
                      child: TextField(
                        controller: iconCtrl,
                        maxLength: 2,
                        decoration: InputDecoration(
                          labelText: t.ptilo.ws_icon_label,
                          counterText: '',
                        ),
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      flex: 5,
                      child: TextField(
                        controller: subtitleCtrl,
                        decoration: InputDecoration(
                          labelText: t.ptilo.ws_subtitle_label,
                        ),
                      ),
                    ),
                  ],
                ),
                _wsSection(
                  title: '空间强调色',
                  icon: Icons.palette_outlined,
                  child: Wrap(
                    spacing: 6,
                    runSpacing: 6,
                    children: [
                      for (final sw in kPtiloWorkspaceAccentSwatches)
                        VenireSelectablePill(
                          key: ValueKey('ptilo_ws_accent_${sw.argb}'),
                          selected: selectedAccentArgb == sw.argb,
                          label: sw.label,
                          icon: selectedAccentArgb == sw.argb
                              ? Icons.check_rounded
                              : null,
                          trailing: CircleAvatar(
                            radius: 7,
                            backgroundColor: sw.argb == 0
                                ? scheme.primary
                                : Color(sw.argb),
                          ),
                          onTap: () =>
                              setState(() => selectedAccentArgb = sw.argb),
                        ),
                    ],
                  ),
                ),
                const SizedBox(height: 10),
                VenireSurfaceCard(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 12,
                    vertical: 6,
                  ),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      InkWell(
                        borderRadius: BorderRadius.circular(12),
                        onTap: () =>
                            setState(() => showAdvanced = !showAdvanced),
                        child: Padding(
                          padding: const EdgeInsets.symmetric(vertical: 6),
                          child: Row(
                            children: [
                              Icon(
                                Icons.tune_rounded,
                                size: 17,
                                color: scheme.onSurfaceVariant,
                              ),
                              const SizedBox(width: 8),
                              Expanded(
                                child: Text(
                                  '高级：多图源绑定与模块微调（可选）',
                                  style: Theme.of(context).textTheme.labelLarge
                                      ?.copyWith(fontWeight: FontWeight.w700),
                                ),
                              ),
                              GlyphIcon(
                                showAdvanced
                                    ? AppGlyphs.arrowUp
                                    : AppGlyphs.chevronDown,
                                size: 16,
                                color: scheme.onSurfaceVariant,
                              ),
                            ],
                          ),
                        ),
                      ),
                      if (showAdvanced) ...[
                        const SizedBox(height: 6),
                        Text(
                          '${t.ptilo.ws_bind_providers}（已选 ${selectedIds.length} 个）',
                          style: Theme.of(context).textTheme.labelSmall
                              ?.copyWith(color: scheme.onSurfaceVariant),
                        ),
                        const SizedBox(height: 6),
                        Wrap(
                          spacing: 6,
                          runSpacing: 6,
                          children: [
                            for (final p in available)
                              VenireSelectablePill(
                                selected: selectedIds.contains(p.instanceId),
                                label: p.label,
                                icon: selectedIds.contains(p.instanceId)
                                    ? Icons.check_rounded
                                    : null,
                                onTap: () => setState(() {
                                  if (!selectedIds.remove(p.instanceId)) {
                                    selectedIds.add(p.instanceId);
                                  }
                                }),
                              ),
                          ],
                        ),
                        const SizedBox(height: 12),
                        VenireSegmentedTabs<String>(
                          expand: true,
                          compact: true,
                          selected: selectedScope,
                          items: [
                            for (final scope in PtiloWorkspaceGalleryScopes.all)
                              VenireSegmentItem(
                                value: scope,
                                label: PtiloWorkspaceGalleryScopes.labelOf(
                                  scope,
                                ).split('（').first,
                              ),
                          ],
                          onSelected: (scope) =>
                              setState(() => selectedScope = scope),
                        ),
                        if (enabledChoices.isNotEmpty) ...[
                          const SizedBox(height: 12),
                          Row(
                            children: [
                              Expanded(
                                child: _WsSelectField(
                                  label: '默认搜索图源',
                                  valueLabel:
                                      enabledChoices
                                          .where(
                                            (p) =>
                                                p.instanceId ==
                                                selectedSearchSource,
                                          )
                                          .firstOrNull
                                          ?.label ??
                                      (selectedSearchSource ?? ''),
                                  itemsBuilder: (_) => [
                                    for (final p in enabledChoices)
                                      VenireMoreMenuItem(
                                        label: p.label,
                                        checked:
                                            p.instanceId ==
                                            selectedSearchSource,
                                        onPressed: () => setState(
                                          () => selectedSearchSource =
                                              p.instanceId,
                                        ),
                                      ),
                                  ],
                                ),
                              ),
                              const SizedBox(width: 8),
                              Expanded(
                                child: _WsSelectField(
                                  label: '默认首页 Tab',
                                  valueLabel:
                                      const [
                                            PtiloTab.recommend,
                                            PtiloTab.discover,
                                            PtiloTab.search,
                                            PtiloTab.ranking,
                                            PtiloTab.following,
                                            PtiloTab.library,
                                          ]
                                          .where(
                                            (t) =>
                                                t.name.toUpperCase() ==
                                                selectedHomeTab,
                                          )
                                          .firstOrNull
                                          ?.labelT ??
                                      PtiloTab.search.labelT,
                                  itemsBuilder: (_) => [
                                    for (final tab in const [
                                      PtiloTab.recommend,
                                      PtiloTab.discover,
                                      PtiloTab.search,
                                      PtiloTab.ranking,
                                      PtiloTab.following,
                                      PtiloTab.library,
                                    ])
                                      VenireMoreMenuItem(
                                        label: tab.labelT,
                                        checked:
                                            tab.name.toUpperCase() ==
                                            selectedHomeTab,
                                        onPressed: () => setState(
                                          () => selectedHomeTab =
                                              tab.name.toUpperCase(),
                                        ),
                                      ),
                                  ],
                                ),
                              ),
                            ],
                          ),
                        ],
                        const SizedBox(height: 12),
                        Text(
                          '专属导航 Tab（留空则按站点原型自动决定）',
                          style: Theme.of(context).textTheme.labelSmall
                              ?.copyWith(color: scheme.onSurfaceVariant),
                        ),
                        const SizedBox(height: 6),
                        Wrap(
                          spacing: 6,
                          runSpacing: 6,
                          children: [
                            for (final tab in PtiloTab.values)
                              VenireSelectablePill(
                                selected: selectedVisibleTabs.contains(
                                  tab.name.toUpperCase(),
                                ),
                                label: tab.labelT,
                                icon:
                                    selectedVisibleTabs.contains(
                                      tab.name.toUpperCase(),
                                    )
                                    ? Icons.check_rounded
                                    : null,
                                onTap: () => setState(() {
                                  final key = tab.name.toUpperCase();
                                  if (!selectedVisibleTabs.remove(key)) {
                                    selectedVisibleTabs.add(key);
                                  }
                                }),
                              ),
                          ],
                        ),
                        const SizedBox(height: 6),
                      ],
                    ],
                  ),
                ),
              ],
            ),
          );
        },
      );
    },
  );
  nameCtrl.dispose();
  iconCtrl.dispose();
  subtitleCtrl.dispose();
}

Widget _wsSection({
  required String title,
  required IconData icon,
  String? subtitle,
  required Widget child,
}) {
  return Padding(
    padding: const EdgeInsets.only(top: 10),
    child: VenireSurfaceCard(
      padding: const EdgeInsets.fromLTRB(12, 6, 12, 12),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          VenireSectionHeader(
            title: title,
            subtitle: subtitle,
            icon: icon,
            padding: const EdgeInsets.only(bottom: 8, top: 4),
          ),
          child,
        ],
      ),
    ),
  );
}

class _WsSelectField extends StatelessWidget {
  const _WsSelectField({
    required this.label,
    required this.valueLabel,
    required this.itemsBuilder,
  });

  final String label;
  final String valueLabel;
  final List<VenireMoreMenuItem> Function(BuildContext context) itemsBuilder;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return VenireMoreMenuButton(
      itemsBuilder: itemsBuilder,
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
        decoration: BoxDecoration(
          color: scheme.surfaceContainerHigh,
          borderRadius: BorderRadius.circular(14),
          border: Border.all(
            color: scheme.outlineVariant.withValues(alpha: 0.55),
          ),
        ),
        child: Row(
          children: [
            Expanded(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    label,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: textTheme.labelSmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    valueLabel,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: textTheme.bodyMedium?.copyWith(
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(width: 6),
            GlyphIcon(
              AppGlyphs.chevronDown,
              size: 16,
              color: scheme.onSurfaceVariant,
            ),
          ],
        ),
      ),
    );
  }
}
