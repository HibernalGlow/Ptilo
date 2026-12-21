import 'package:flutter/material.dart';
import 'package:package_info_plus/package_info_plus.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

import 'ptilo_settings_control_stage.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_gesture_commands/venire_gesture_commands.dart';

import 'package:ptilo_flutter/features/dialogs/ptilo_booru_and_filter_dialogs.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_path_planner_card.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_storage_panel.dart';
import 'package:ptilo_flutter/features/settings/ptilo_diagnostics_center_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_fushi_media_player_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_network_settings_pane.dart';
import 'package:ptilo_flutter/features/library/ptilo_site_tag_panel.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_ai_translate_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_bookmark_novel_download_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_mute_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_permission_center_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_qjs_site_override_dialog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_site_login_dialog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_site_network_editor.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_outline_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_schema_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_schema_model.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_topic_dialogs.dart';
import 'package:ptilo_flutter/features/settings/ptilo_sync_settings_pane.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/workspace/ptilo_qjs_site_override_service.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_engine_resolver.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

part 'ptilo_settings_panes_system_more.dart';
part 'ptilo_settings_panes_system_about.dart';
part 'ptilo_system_stage_actions.dart';

/// 网络、图源、手势、AI、屏蔽、同步备份、下载与关于 8 个系统级设置详情面板
/// （1:1 复刻原版 CMP 基线 + 直连 `PtiloSettingsStore` / Bridge）。
class PtiloSystemSettingsDetailPane extends StatefulWidget {
  const PtiloSystemSettingsDetailPane({
    super.key,
    required this.section,
    required this.controller,
    required this.settingsStore,
    this.onBack,
    this.onSelectSection,
  });

  final PtiloSettingSection section;
  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final VoidCallback? onBack;
  final ValueChanged<PtiloSettingSection>? onSelectSection;

  @override
  State<PtiloSystemSettingsDetailPane> createState() =>
      _PtiloSystemSettingsDetailPaneState();
}

class _PtiloSystemSettingsDetailPaneState
    extends State<PtiloSystemSettingsDetailPane> {
  final TextEditingController _dirCtrl = TextEditingController();
  final List<GlobalKey> _jumpKeys = List.generate(5, (_) => GlobalKey());

  @override
  void initState() {
    super.initState();
    _dirCtrl.text = widget.settingsStore.stringValue('download.dir', '');
  }

  @override
  void dispose() {
    _dirCtrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    if (widget.section == PtiloSettingSection.network) {
      return PtiloNetworkSettingsPane(
        controller: widget.controller,
        settingsStore: widget.settingsStore,
        onBack: widget.onBack,
        onOpenBooruSources: widget.onSelectSection == null
            ? null
            : () => widget.onSelectSection!(PtiloSettingSection.booruSources),
      );
    }
    if (widget.section == PtiloSettingSection.backup) {
      return PtiloSyncSettingsPane(
        controller: widget.controller,
        settingsStore: widget.settingsStore,
        onBack: widget.onBack,
      );
    }
    if (widget.section == PtiloSettingSection.permissions) {
      return PtiloPermissionCenterPane(onBack: widget.onBack);
    }
    if (widget.section == PtiloSettingSection.fushiMedia) {
      return PtiloFushiMediaPlayerPane(
        settingsStore: widget.settingsStore,
        onBack: widget.onBack,
      );
    }
    if (widget.section == PtiloSettingSection.diagnostics) {
      return PtiloDiagnosticsCenterPane(
        controller: widget.controller,
        settingsStore: widget.settingsStore,
        onBack: widget.onBack,
      );
    }

    final scheme = Theme.of(context).colorScheme;
    final declaredSections = ptiloSettingSubsectionsFor(
      context,
      widget.section,
    );
    final children = switch (widget.section) {
      PtiloSettingSection.booruSources => _buildBooruPane(context),
      PtiloSettingSection.gestureCommands => _buildGesturePane(context),
      PtiloSettingSection.aiTranslate => _buildAiTranslatePane(context),
      PtiloSettingSection.mute => _buildMutePane(context),
      PtiloSettingSection.download => _buildDownloadPane(context),
      PtiloSettingSection.about => _buildAboutPane(context),
      _ => const <Widget>[],
    };

    final download = widget.section == PtiloSettingSection.download
        ? _downloadStage(context)
        : null;
    return VenireExpressiveThemeBridge(
      child: PtiloSettingsDetailScrollScaffold(
        section: widget.section,
        scrollViewKey: ValueKey('settings_pane_${widget.section.name}'),
        restorationId: 'section_${widget.section.name}_scroll',
        backgroundColor: ptiloSettingsPaneBackground(scheme),
        anchorKeys: _jumpKeys,
        stageValues: download?.values,
        stagePreview: download?.preview,
        stageActions: download?.actions ?? const {},
        declaredSections: declaredSections,
        header: PtiloSettingsPaneHeader(
          section: widget.section,
          onBack: widget.onBack,
        ),
        schemaSection: PtiloSchemaSettingsSection(
          title: t.ptilo.widget_section_title_full_advanced_fields(
            ph1: widget.section.titleT,
          ),
          fields: ptiloSettingFieldsForSection(widget.section.name),
          settingsStore: widget.settingsStore,
        ),
        children: children,
      ),
    );
  }

  List<Widget> _buildBooruPane(BuildContext context) {
    final sources = widget.controller.inheritedExternalSources;
    final s = ptiloSettingTranslations(context).ptilo;
    final qjsService = PtiloQjsSiteOverrideService.instance;
    final qjsRegistry = VenireQjsSitePluginRegistry.instance;
    bool enabled(int i) => widget.controller.sourceRegistry
        .credentialsFor(sources[i].descriptor.id)
        .enabled;
    final groups = <String, List<int>>{};
    for (var i = 0; i < sources.length; i++) {
      (groups[sources[i].descriptor.category.label] ??= []).add(i);
    }
    String id(String name) => 'booruSources.$name';
    final count = sources.asMap().keys.where(enabled).length;

    Future<void> syncAllQjs() async {
      final summary = await qjsService.syncAllFromUpdateChannels();
      if (!context.mounted) return;
      final msg = summary.updated > 0
          ? '已更新 ${summary.updated} 个 QuickJS 站点脚本'
          : (summary.failed > 0
                ? '同步完成：${summary.failed} 个站点失败'
                : '已检查 ${summary.checked} 个站点，均为最新版本');
      VenireToast.show(
        context,
        msg,
        tone: summary.failed > 0 && summary.updated == 0
            ? VenireTone.warning
            : VenireTone.success,
      );
    }

    return [
      VenireSettingsWideSlot(
        child: ListenableBuilder(
          listenable: qjsService,
          builder: (context, _) {
            final scheme = Theme.of(context).colorScheme;
            final overrideCount = qjsService.overrides.length;
            Widget site(int i) {
              final d = sources[i].descriptor;
              final credentials = widget.controller.sourceRegistry
                  .credentialsFor(d.id);
              final qjsPlugin = qjsRegistry.bySourceId(d.id);
              final hasQjsOverride = qjsService.hasOverride(d.id);
              return PtiloSegmentedTile(
                index: 0,
                count: 1,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Wrap(
                      crossAxisAlignment: WrapCrossAlignment.center,
                      spacing: 6,
                      children: [
                        FilterChip(
                          key: ValueKey('booru_enable_${d.id}'),
                          label: Text(d.displayName),
                          selected: credentials.enabled,
                          onSelected: (v) => widget.controller
                              .toggleExternalSiteEnabled(d.id, v),
                        ),
                        IconButton(
                          key: ValueKey('booru_login_${d.id}'),
                          tooltip: s.stage_login,
                          icon: Icon(
                            credentials.hasCredentials
                                ? Icons.verified_user_outlined
                                : Icons.login_rounded,
                          ),
                          onPressed: () => showPtiloSiteLoginDialog(
                            context,
                            siteId: d.id,
                            siteName: d.displayName,
                            controller: widget.controller,
                            settingsStore: widget.settingsStore,
                          ),
                        ),
                        IconButton(
                          key: ValueKey('booru_edit_${d.id}'),
                          tooltip: s.stage_source_settings,
                          icon: const GlyphIcon(AppGlyphs.edit, size: 18),
                          onPressed: () => showPtiloBooruSiteEditorDialog(
                            context,
                            siteId: d.id,
                            siteName: d.displayName,
                            store: widget.settingsStore,
                          ),
                        ),
                        IconButton(
                          key: ValueKey('booru_verify_${d.id}'),
                          tooltip: s.stage_import_cookie,
                          icon: const GlyphIcon(AppGlyphs.shield, size: 18),
                          onPressed: () => showPtiloBooruWebVerifyDialog(
                            context,
                            siteId: d.id,
                            siteName: d.displayName,
                            store: widget.settingsStore,
                          ),
                        ),
                        if (ptiloResolveRustEngineForSource(d.id) != null)
                          IconButton(
                            key: ValueKey('booru_network_${d.id}'),
                            tooltip: s.site_network_title,
                            icon: const GlyphIcon(
                              AppGlyphs.networkCheck,
                              size: 18,
                            ),
                            onPressed: () =>
                                _showSiteNetworkEditor(context, siteId: d.id),
                          ),
                        if (qjsPlugin != null)
                          IconButton(
                            key: ValueKey('booru_qjs_override_${d.id}'),
                            tooltip: hasQjsOverride
                                ? 'QuickJS 外部覆盖（v${qjsPlugin.version}）'
                                : 'QuickJS 脚本外部更新与覆盖（内置 v${qjsPlugin.version}）',
                            icon: Icon(
                              hasQjsOverride
                                  ? Icons.extension_rounded
                                  : Icons.extension_outlined,
                              size: 18,
                              color: hasQjsOverride ? scheme.tertiary : null,
                            ),
                            onPressed: () => showPtiloQjsSiteOverrideDialog(
                              context,
                              siteId: d.id,
                              siteName: d.displayName,
                            ),
                          ),
                      ],
                    ),
                    Text(
                      d.description,
                      style: Theme.of(context).textTheme.bodySmall,
                    ),
                    if (qjsPlugin != null)
                      Padding(
                        padding: const EdgeInsets.only(top: 4),
                        child: Text(
                          hasQjsOverride
                              ? 'QuickJS 外部覆盖 · v${qjsPlugin.version}'
                              : 'QuickJS 内置脚本 · v${qjsPlugin.version}',
                          style: Theme.of(context).textTheme.labelSmall
                              ?.copyWith(
                                color: hasQjsOverride
                                    ? scheme.tertiary
                                    : scheme.onSurfaceVariant,
                              ),
                        ),
                      ),
                  ],
                ),
              );
            }

            return PtiloSettingsControlStage(
              name: 'booruSources',
              expandInline: true,
              preview: sources.isEmpty
                  ? Text(
                      s.no_external_extension_sources_loaded_launch_venire_unified_to_load_all_13_prisma_sites,
                    )
                  : VenirePreviewStage(
                      title: s.settings_sites,
                      icon: Icons.hub_rounded,
                      badgeText: overrideCount > 0
                          ? '$count/${sources.length} · 覆盖 $overrideCount'
                          : '$count/${sources.length}',
                      stage: Column(
                        spacing: 8,
                        children: [
                          Wrap(
                            spacing: 8,
                            runSpacing: 8,
                            children: [
                              FilledButton.tonalIcon(
                                key: const ValueKey('booru_qjs_import_btn'),
                                onPressed: () =>
                                    showPtiloQjsSiteImportDialog(context),
                                icon: const Icon(
                                  Icons.extension_rounded,
                                  size: 16,
                                ),
                                label: const Text('导入 / 覆盖 QJS 脚本'),
                              ),
                              OutlinedButton.icon(
                                key: const ValueKey('booru_qjs_sync_all_btn'),
                                onPressed: qjsService.isSyncing
                                    ? null
                                    : syncAllQjs,
                                icon: const Icon(Icons.sync_rounded, size: 16),
                                label: Text(
                                  qjsService.isSyncing
                                      ? '正在同步 QJS...'
                                      : '同步全部 QJS 更新',
                                ),
                              ),
                            ],
                          ),
                          for (final group in groups.entries)
                            VenirePreviewTarget(
                              id: id(group.key),
                              child: Padding(
                                padding: const EdgeInsets.all(8),
                                child: Column(
                                  spacing: 6,
                                  children: [
                                    Row(
                                      children: [
                                        Expanded(child: Text(group.key)),
                                        Text(
                                          '${group.value.where(enabled).length}/${group.value.length}',
                                        ),
                                      ],
                                    ),
                                    LinearProgressIndicator(
                                      value:
                                          group.value.where(enabled).length /
                                          group.value.length,
                                      minHeight: 8,
                                      borderRadius: BorderRadius.circular(4),
                                    ),
                                  ],
                                ),
                              ),
                            ),
                        ],
                      ),
                    ),
              actions: {
                for (final group in groups.entries)
                  id(group.key): Wrap(
                    spacing: 4,
                    children: [
                      for (final i in group.value.take(3))
                        FilterChip(
                          label: Text(sources[i].descriptor.displayName),
                          selected: enabled(i),
                          onSelected: (v) =>
                              widget.controller.toggleExternalSiteEnabled(
                                sources[i].descriptor.id,
                                v,
                              ),
                        ),
                      if (group.value.length > 3)
                        Text('+${group.value.length - 3}'),
                    ],
                  ),
              },
              panels: [
                for (final group in groups.entries)
                  (
                    id: id(group.key),
                    icon: Icons.collections_bookmark_rounded,
                    title: group.key,
                    value:
                        '${group.value.where(enabled).length}/${group.value.length}',
                    child: Column(
                      spacing: 6,
                      children: [for (final i in group.value) site(i)],
                    ),
                  ),
              ],
            );
          },
        ),
      ),
    ];
  }

  Future<void> _showSiteNetworkEditor(
    BuildContext context, {
    required String siteId,
  }) => showPtiloSiteNetworkEditorDialog(
    context,
    controller: widget.controller,
    settingsStore: widget.settingsStore,
    siteId: siteId,
  );

  Future<void> _showGestureRebindDialog(
    BuildContext context,
    VenireGestureCommandStore store,
    VenireGestureTemplate target,
    VenireGestureStrings strings,
  ) async {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    await showVenireFloatingDialog<void>(
      context: context,
      child: Builder(
        builder: (ctx) => VenireDialogShell(
          key: const ValueKey('venire_gesture_rebind_dialog'),
          title: strings.rebindDialogTitle(target.symbol, target.displayName),
          icon: Icons.gesture_rounded,
          maxWidth: 440,
          actions: [
            TextButton(
              onPressed: () => Navigator.of(ctx).pop(),
              child: Text(strings.cancel),
            ),
          ],
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              for (final action in store.actions)
                TextButton(
                  key: ValueKey('gesture_rebind_action_${action.actionId}'),
                  onPressed: () async {
                    await store.rebindGesture(target.id, action);
                    if (ctx.mounted) Navigator.of(ctx).pop();
                  },
                  child: Align(
                    alignment: Alignment.centerLeft,
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          action.label,
                          style: tt.labelLarge?.copyWith(
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                        if (action.description.isNotEmpty)
                          Text(
                            action.description,
                            style: tt.labelSmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                      ],
                    ),
                  ),
                ),
              const SizedBox(height: 4),
              TextButton(
                key: const ValueKey('gesture_rebind_unbind_btn'),
                onPressed: () async {
                  await store.rebindGesture(target.id, null);
                  if (ctx.mounted) Navigator.of(ctx).pop();
                },
                child: Align(
                  alignment: Alignment.centerLeft,
                  child: Text(
                    strings.unbindAction,
                    style: TextStyle(color: scheme.error),
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  List<Widget> _buildGesturePane(BuildContext context) {
    final rec = widget.controller.lastGestureResult;
    return [
      VenireGestureSettingsPane(
        store: widget.controller.gestureStore,
        layoutBuilder:
            ({
              required general,
              required activation,
              required recorder,
              required bindings,
              required strings,
            }) {
              final store = widget.controller.gestureStore;
              final scheme = Theme.of(context).colorScheme;
              final tt = Theme.of(context).textTheme;
              final templates = store.allTemplates;
              return PtiloSettingsControlStage(
                name: 'gestureCommands',
                preview: VenirePreviewTarget(
                  id: 'gestureCommands.bindings',
                  child: recorder,
                ),
                actions: {
                  'gestureCommands.general': Wrap(
                    spacing: 6,
                    runSpacing: 6,
                    children: [
                      FilterChip(
                        key: const ValueKey('venire_gesture_enabled_switch'),
                        visualDensity: VisualDensity.compact,
                        label: Text(strings.enableGlobalTitle),
                        selected: store.preferences.enabled,
                        onSelected: store.setEnabled,
                        avatar: const Icon(Icons.gesture_rounded, size: 16),
                      ),
                      FilterChip(
                        key: const ValueKey('venire_gesture_hud_switch'),
                        visualDensity: VisualDensity.compact,
                        label: Text(strings.showLiveHudTitle),
                        selected: store.preferences.showLiveHud,
                        onSelected: store.setShowLiveHud,
                        avatar: const Icon(Icons.visibility_rounded, size: 16),
                      ),
                      ActionChip(
                        key: const ValueKey('venire_gesture_reset_defaults_btn'),
                        visualDensity: VisualDensity.compact,
                        avatar: const Icon(Icons.restart_alt_rounded, size: 16),
                        label: Text(strings.resetDefaults),
                        onPressed: store.resetDefaults,
                      ),
                    ],
                  ),
                  'gestureCommands.activation': Wrap(
                    spacing: 6,
                    runSpacing: 6,
                    children: [
                      for (final preset in VenireGestureActivationPreset.values)
                        ChoiceChip(
                          key: ValueKey('venire_gesture_preset_${preset.name}'),
                          visualDensity: VisualDensity.compact,
                          selected: store.preferences.activationPreset == preset,
                          label: Text(
                            strings.presetTitle(preset),
                            overflow: TextOverflow.ellipsis,
                          ),
                          onSelected: (selected) {
                            if (selected) store.setActivationPreset(preset);
                          },
                        ),
                    ],
                  ),
                  'gestureCommands.bindings': Wrap(
                    spacing: 6,
                    runSpacing: 6,
                    children: [
                      for (final tpl in templates)
                        Builder(
                          builder: (ctx) {
                            final binding = store.bindingFor(tpl.id);
                            final actionLabel = binding == null
                                ? strings.unboundLabel
                                : (store.actionById(binding.actionId)?.label ??
                                      (binding.label.isNotEmpty
                                          ? binding.label
                                          : binding.actionId));
                            return ActionChip(
                              key: ValueKey(
                                'venire_gesture_binding_tile_${tpl.id}',
                              ),
                              visualDensity: VisualDensity.compact,
                              avatar: CircleAvatar(
                                radius: 10,
                                backgroundColor: scheme.primaryContainer,
                                child: Text(
                                  tpl.symbol.isEmpty ? '•' : tpl.symbol,
                                  style: tt.labelSmall?.copyWith(
                                    fontWeight: FontWeight.w700,
                                    color: scheme.onPrimaryContainer,
                                  ),
                                ),
                              ),
                              label: Text(
                                '${tpl.displayName} · $actionLabel',
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                              ),
                              onPressed: () =>
                                  _showGestureRebindDialog(ctx, store, tpl, strings),
                            );
                          },
                        ),
                    ],
                  ),
                },
                panels: [
                  (
                    id: 'gestureCommands.general',
                    icon: Icons.gesture_rounded,
                    title: strings.enableGlobalTitle,
                    value: store.preferences.enabled
                        ? t.ptilo.enabled
                        : t.ptilo.not_enabled,
                    child: general,
                  ),
                  (
                    id: 'gestureCommands.activation',
                    icon: Icons.touch_app_rounded,
                    title: strings.activationSectionTitle,
                    value: strings.presetTitle(
                      store.preferences.activationPreset,
                    ),
                    child: activation,
                  ),
                  (
                    id: 'gestureCommands.bindings',
                    icon: Icons.keyboard_rounded,
                    title: strings.bindingsSectionTitle,
                    value: templates.length.toString(),
                    child: bindings,
                  ),
                ],
              );
            },
        trailingTestWidget: Wrap(
          spacing: 12,
          runSpacing: 8,
          crossAxisAlignment: WrapCrossAlignment.center,
          children: [
            FilledButton.tonal(
              key: const ValueKey('ptilo_gesture_test_btn'),
              onPressed: widget.controller.testSampleCircleGesture,
              child: Text(t.ptilo.test_gesture_recognition),
            ),
            if (rec != null)
              Text(
                rec.matched
                    ? t.ptilo
                          .recognized_rec_symbol_rec_displayname_confidence_rec_score_100_tostringasfixed_0(
                            ph1: rec.symbol ?? '',
                            ph2: rec.displayName ?? '',
                            ph3: (rec.score * 100).toStringAsFixed(0),
                          )
                    : t.ptilo.not_recognized_rec_rejectionreason(
                        ph1: rec.rejectionReason ?? '',
                      ),
              ),
          ],
        ),
      ),
    ];
  }

  List<Widget> _buildAiTranslatePane(BuildContext context) => [
    VenireSettingsWideSlot(
      child: PtiloAiTranslateLiveStage(
        controller: widget.controller,
        settingsStore: widget.settingsStore,
      ),
    ),
  ];

  List<Widget> _buildMutePane(BuildContext context) => [
    VenireSettingsWideSlot(
      child: PtiloMuteLiveStage(
        controller: widget.controller,
        settingsStore: widget.settingsStore,
      ),
    ),
    VenireSettingsWideSlot(
      child: PtiloSiteTagPanel(
        controller: widget.controller,
        initialMuted: true,
        showMode: true,
      ),
    ),
  ];
}
