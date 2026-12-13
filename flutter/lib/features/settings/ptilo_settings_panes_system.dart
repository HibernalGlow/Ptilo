import 'package:flutter/material.dart';
import 'package:package_info_plus/package_info_plus.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

import 'ptilo_settings_control_stage.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_gesture_commands/venire_gesture_commands.dart';

import 'package:ptilo_flutter/features/detail/ptilo_ai_compare_viewer.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_booru_and_filter_dialogs.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_path_planner_card.dart';
import 'package:ptilo_flutter/features/settings/ptilo_diagnostics_center_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_fushi_media_player_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_network_settings_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_card.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_ai_translate_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_bookmark_novel_download_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_mute_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_permission_center_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_site_login_dialog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_outline_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_schema_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_schema_model.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_topic_dialogs.dart';
import 'package:ptilo_flutter/features/settings/ptilo_sync_settings_pane.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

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
  final TextEditingController _muteTagCtrl = TextEditingController();
  final TextEditingController _dirCtrl = TextEditingController();
  final List<GlobalKey> _jumpKeys = List.generate(4, (_) => GlobalKey());

  @override
  void initState() {
    super.initState();
    _dirCtrl.text = widget.settingsStore.stringValue('download.dir', '');
  }

  @override
  void dispose() {
    _muteTagCtrl.dispose();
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
    bool enabled(int i) => widget.controller.sourceRegistry
        .credentialsFor(sources[i].descriptor.id)
        .enabled;
    final groups = <String, List<int>>{};
    for (var i = 0; i < sources.length; i++) {
      (groups[sources[i].descriptor.category.label] ??= []).add(i);
    }
    String id(String name) => 'booruSources.$name';
    final count = sources.asMap().keys.where(enabled).length;
    Widget site(int i) {
      final d = sources[i].descriptor;
      final credentials = widget.controller.sourceRegistry.credentialsFor(d.id);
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
                  onSelected: (v) =>
                      widget.controller.toggleExternalSiteEnabled(d.id, v),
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
              ],
            ),
            Text(d.description, style: Theme.of(context).textTheme.bodySmall),
          ],
        ),
      );
    }

    return [
      VenireSettingsWideSlot(
        child: PtiloSettingsControlStage(
          name: 'booruSources',
          preview: sources.isEmpty
              ? Text(
                  s.no_external_extension_sources_loaded_launch_venire_unified_to_load_all_13_prisma_sites,
                )
              : VenirePreviewStage(
                  title: s.settings_sites,
                  icon: Icons.hub_rounded,
                  badgeText: '$count/${sources.length}',
                  stage: Column(
                    spacing: 6,
                    children: [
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
        ),
      ),
    ];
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
              return PtiloSettingsControlStage(
                name: 'gestureCommands',
                preview: VenirePreviewTarget(
                  id: 'gestureCommands.bindings',
                  child: recorder,
                ),
                actions: {
                  'gestureCommands.general': FilterChip(
                    label: Text(strings.enableGlobalTitle),
                    selected: store.preferences.enabled,
                    onSelected: store.setEnabled,
                    avatar: const Icon(Icons.gesture_rounded),
                  ),
                  'gestureCommands.activation':
                      DropdownButton<VenireGestureActivationPreset>(
                        isExpanded: true,
                        value: store.preferences.activationPreset,
                        items: [
                          for (final preset
                              in VenireGestureActivationPreset.values)
                            DropdownMenuItem(
                              value: preset,
                              child: Text(
                                strings.presetTitle(preset),
                                overflow: TextOverflow.ellipsis,
                              ),
                            ),
                        ],
                        onChanged: (v) {
                          if (v != null) store.setActivationPreset(v);
                        },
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
                    value: store.allTemplates.length.toString(),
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

  List<Widget> _buildAiTranslatePane(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    const models = [
      ('Real-ESRGAN', '4MB', '通用动漫超分，速度快'),
      ('Real-CUGAN', '4MB', '动漫专用，线条更锐利'),
      ('U2Net-P', '4MB', '通用快速抠图，体积小'),
      ('ISNet-Anime', '84MB', '动漫角色专用，发丝精细'),
    ];

    return [
      VenireSettingsWideSlot(
        child: PtiloAiTranslateLiveStage(
          controller: widget.controller,
          settingsStore: widget.settingsStore,
        ),
      ),
      PtiloSettingsGroupCard(
        title: ptiloL10n(
          context,
          'MediaAI 端侧离线模型 (6/8)',
          'MediaAI Offline Models (6/8)',
        ),
        subtitle: ptiloL10n(
          context,
          '已占用本地空间 293.1 MB · 缺失时在 AI 工坊自动引导下载',
          '293.1 MB local storage · auto-guided download when missing',
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            for (var i = 0; i < models.length; i++)
              PtiloSegmentedTile(
                index: i,
                count: models.length,
                child: Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            children: [
                              Text(
                                models[i].$1,
                                style: tt.titleSmall?.copyWith(
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                              const SizedBox(width: 6),
                              Container(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 6,
                                  vertical: 1.5,
                                ),
                                decoration: BoxDecoration(
                                  color: scheme.surfaceContainerHighest,
                                  borderRadius: BorderRadius.circular(6),
                                ),
                                child: Text(
                                  models[i].$2,
                                  style: tt.labelSmall?.copyWith(
                                    fontSize: 10,
                                    color: scheme.onSurfaceVariant,
                                    fontWeight: FontWeight.w700,
                                  ),
                                ),
                              ),
                            ],
                          ),
                          Text(
                            models[i].$3,
                            style: tt.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                    Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 10,
                        vertical: 4,
                      ),
                      decoration: BoxDecoration(
                        color: scheme.primaryContainer,
                        borderRadius: BorderRadius.circular(999),
                      ),
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          GlyphIcon(
                            AppGlyphs.check,
                            size: 13,
                            color: scheme.onPrimaryContainer,
                          ),
                          const SizedBox(width: 4),
                          Text(
                            ptiloL10n(context, '已就绪', 'Ready'),
                            style: tt.labelSmall?.copyWith(
                              color: scheme.onPrimaryContainer,
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
            const SizedBox(height: 10),
            FilledButton.tonalIcon(
              key: const ValueKey('settings_open_ai_compare_preview'),
              onPressed: () {
                final pool = widget.controller.knownArtworksPool;
                final sample = pool.isNotEmpty
                    ? pool.first
                    : PtiloWorkspaceController.catalog.first;
                showPtiloAiCompareDialog(
                  context,
                  title: sample.displayTitle(
                    widget.controller.translationStyle,
                    widget.controller.translationEnabled,
                  ),
                  originalUrl: sample.previewUrl,
                  enhancedUrl: sample.previewUrl,
                  client: widget.controller.client,
                  fallbackTopColor: sample.topColor,
                  fallbackBottomColor: sample.bottomColor,
                );
              },
              icon: const GlyphIcon(AppGlyphs.flip, size: 16),
              label: Text(
                ptiloL10n(context, 'AI 分屏对比预览', 'AI Split Compare Preview'),
              ),
            ),
          ],
        ),
      ),
    ];
  }

  List<Widget> _buildMutePane(BuildContext context) {
    final store = widget.settingsStore;
    final scheme = Theme.of(context).colorScheme;

    return [
      VenireSettingsWideSlot(
        child: PtiloMuteLiveStage(
          controller: widget.controller,
          settingsStore: store,
        ),
      ),
      PtiloSettingsGroupCard(
        title: ptiloL10n(context, '自定义屏蔽标签', 'Custom Muted Tags'),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Expanded(
                  child: TextField(
                    key: const ValueKey('ptilo_settings_mute_input'),
                    controller: _muteTagCtrl,
                    decoration: InputDecoration(
                      isDense: true,
                      filled: true,
                      fillColor: scheme.surfaceContainerHigh,
                      contentPadding: const EdgeInsets.symmetric(
                        horizontal: 16,
                        vertical: 12,
                      ),
                      hintText: ptiloL10n(
                        context,
                        '输入要屏蔽的标签...',
                        'Enter tag to mute...',
                      ),
                    ),
                  ),
                ),
                const SizedBox(width: 8),
                FilledButton.tonal(
                  onPressed: () async {
                    final tag = _muteTagCtrl.text.trim();
                    if (tag.isEmpty) return;
                    await widget.controller.addMuteTag(tag);
                    _muteTagCtrl.clear();
                  },
                  child: Text('+ ${t.ptilo.add}'),
                ),
              ],
            ),
            if (widget.controller.mutedTags.isNotEmpty) ...[
              const SizedBox(height: 10),
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  for (final tag in widget.controller.mutedTags)
                    InputChip(
                      side: BorderSide.none,
                      backgroundColor: scheme.secondaryContainer,
                      shape: const StadiumBorder(),
                      label: Text('#$tag'),
                      onDeleted: () => widget.controller.removeMuteTag(tag),
                    ),
                ],
              ),
            ],
          ],
        ),
      ),
      PtiloPawchiveAccountCard(settingsStore: store),
    ];
  }
}
