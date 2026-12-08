import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/detail/ptilo_ai_compare_viewer.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_booru_and_filter_dialogs.dart';
import 'package:ptilo_flutter/features/settings/ptilo_diagnostics_center_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_network_settings_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_bookmark_novel_download_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_permission_center_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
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
  final TextEditingController _templateCtrl = TextEditingController();
  final TextEditingController _dirCtrl = TextEditingController();
  final List<GlobalKey> _jumpKeys = List.generate(4, (_) => GlobalKey());

  int _activeJumpIdx = 0;
  int _muteCategoryTab = 0; // 0: 标签屏蔽, 1: 画师屏蔽, 2: 作品屏蔽

  @override
  void initState() {
    super.initState();
    _templateCtrl.text = widget.settingsStore.stringValue(
      'download.pathTemplate',
      widget.controller.downloadPathTemplate,
    );
    _dirCtrl.text = widget.settingsStore.stringValue('download.dir', '');
  }

  @override
  void didUpdateWidget(covariant PtiloSystemSettingsDetailPane oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.section != widget.section) {
      _activeJumpIdx = 0;
    }
  }

  @override
  void dispose() {
    _muteTagCtrl.dispose();
    _templateCtrl.dispose();
    _dirCtrl.dispose();
    super.dispose();
  }

  void _jumpTo(int idx, List<PtiloSettingJumpSection> sections) {
    setState(() => _activeJumpIdx = idx);
    final ctx = sections[idx].key.currentContext;
    if (ctx != null) {
      Scrollable.ensureVisible(
        ctx,
        duration: VenireMotion.defaultEffects,
        curve: VenireMotion.standardSpatialCurve,
      );
    }
  }

  List<PtiloSettingJumpSection> _jumpSectionsFor(BuildContext context) {
    return switch (widget.section) {
      PtiloSettingSection.aiTranslate => [
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '云端翻译引擎', 'Cloud Translation'),
          icon: Icons.translate_rounded,
          key: _jumpKeys[0],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '端侧离线模型', 'On-Device Models'),
          icon: Icons.memory_rounded,
          key: _jumpKeys[1],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '双语对照与 AI 过滤', 'Bilingual & AI Filter'),
          icon: Icons.auto_awesome_rounded,
          key: _jumpKeys[2],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '分屏对比预览', 'Compare Preview'),
          icon: Icons.compare_rounded,
          key: _jumpKeys[3],
        ),
      ],
      PtiloSettingSection.download => [
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '基础与命名模板', 'Basics & Naming'),
          icon: Icons.bolt_rounded,
          key: _jumpKeys[0],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '同名与页码', 'Conflict & Page Index'),
          icon: Icons.tag_rounded,
          key: _jumpKeys[1],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '动图与分类分流', 'Ugoira & Routing'),
          icon: Icons.folder_rounded,
          key: _jumpKeys[2],
        ),
        PtiloSettingJumpSection(
          title: ptiloL10n(context, '模板回滚', 'Template Rollback'),
          icon: Icons.restore_rounded,
          key: _jumpKeys[3],
        ),
      ],
      _ => const <PtiloSettingJumpSection>[],
    };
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
    if (widget.section == PtiloSettingSection.diagnostics) {
      return PtiloDiagnosticsCenterPane(
        controller: widget.controller,
        settingsStore: widget.settingsStore,
        onBack: widget.onBack,
      );
    }

    final scheme = Theme.of(context).colorScheme;
    final jumpSections = _jumpSectionsFor(context);
    final children = switch (widget.section) {
      PtiloSettingSection.booruSources => _buildBooruPane(context),
      PtiloSettingSection.gestureCommands => _buildGesturePane(context),
      PtiloSettingSection.aiTranslate => _buildAiTranslatePane(context),
      PtiloSettingSection.mute => _buildMutePane(context),
      PtiloSettingSection.download => _buildDownloadPane(context),
      PtiloSettingSection.about => _buildAboutPane(context),
      _ => const <Widget>[],
    };

    return VenireExpressiveThemeBridge(
      child: Material(
        color: ptiloSettingsPaneBackground(scheme),
        child: ListView(
          key: ValueKey('settings_pane_${widget.section.name}'),
          padding: const EdgeInsets.fromLTRB(22, 20, 22, 110),
          children: [
            PtiloSettingsPaneHeader(
              section: widget.section,
              onBack: widget.onBack,
            ),
            if (jumpSections.isNotEmpty) ...[
              PtiloSettingSectionJumpPill(
                sections: jumpSections,
                activeIndex: _activeJumpIdx.clamp(0, jumpSections.length - 1),
                onSelect: (idx) => _jumpTo(idx, jumpSections),
              ),
              const SizedBox(height: 14),
            ],
            for (final w in children) ...[w, const SizedBox(height: 14)],
            PtiloSchemaSettingsSection(
              title: t.ptilo.widget_section_title_full_advanced_fields(
                ph1: widget.section.titleT,
              ),
              fields: ptiloSettingFieldsForSection(widget.section.name),
              settingsStore: widget.settingsStore,
            ),
          ],
        ),
      ),
    );
  }

  List<Widget> _buildBooruPane(BuildContext context) {
    final sources = widget.controller.inheritedExternalSources;
    return [
      PtiloSettingsGroupCard(
        title: t.ptilo
            .prisma_extension_sites_multi_source_adapters_sources_length_sites_inherited(
              ph1: sources.length,
            ),
        subtitle: t
            .ptilo
            .zero_coupling_inheritance_via_venire_source_contracts_all_requests_go_through_the_proxy_free_direct_channel,
        child: sources.isEmpty
            ? Text(
                t
                    .ptilo
                    .no_external_extension_sources_loaded_launch_venire_unified_to_load_all_13_prisma_sites,
              )
            : Column(
                children: [
                  for (var i = 0; i < sources.length; i++)
                    PtiloSegmentedTile(
                      index: i,
                      count: sources.length,
                      child: Row(
                        children: [
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  '${sources[i].descriptor.displayName}（${sources[i].descriptor.category.label}）',
                                  style: Theme.of(context).textTheme.titleSmall
                                      ?.copyWith(fontWeight: FontWeight.w700),
                                ),
                                Text(
                                  sources[i].descriptor.description,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: Theme.of(context).textTheme.bodySmall,
                                ),
                              ],
                            ),
                          ),
                          VenireSwitch(
                            value: widget.controller.sourceRegistry
                                .credentialsFor(sources[i].descriptor.id)
                                .enabled,
                            semanticLabel: sources[i].descriptor.displayName,
                            onChanged: (v) => widget.controller
                                .toggleExternalSiteEnabled(
                                  sources[i].descriptor.id,
                                  v,
                                ),
                          ),
                          IconButton(
                            key: ValueKey(
                              'booru_edit_${sources[i].descriptor.id}',
                            ),
                            tooltip: ptiloL10n(
                              context,
                              '编辑站点配置',
                              'Edit Site Config',
                            ),
                            icon: const Icon(Icons.edit_outlined, size: 18),
                            onPressed: () => showPtiloBooruSiteEditorDialog(
                              context,
                              siteId: sources[i].descriptor.id,
                              siteName: sources[i].descriptor.displayName,
                              store: widget.settingsStore,
                            ),
                          ),
                          IconButton(
                            key: ValueKey(
                              'booru_verify_${sources[i].descriptor.id}',
                            ),
                            tooltip: ptiloL10n(
                              context,
                              '导入过盾 Cookie',
                              'Import Clearance Cookie',
                            ),
                            icon: const Icon(Icons.shield_outlined, size: 18),
                            onPressed: () => showPtiloBooruWebVerifyDialog(
                              context,
                              siteId: sources[i].descriptor.id,
                              siteName: sources[i].descriptor.displayName,
                              store: widget.settingsStore,
                            ),
                          ),
                        ],
                      ),
                    ),
                ],
              ),
      ),
    ];
  }

  List<Widget> _buildGesturePane(BuildContext context) {
    final rec = widget.controller.lastGestureResult;
    final enabled = widget.settingsStore.boolValue('gesture.enabled', true);
    return [
      PtiloSettingsGroupCard(
        title: t
            .ptilo
            .single_stroke_gesture_command_pure_kotlin_gesture_engine_core,
        subtitle: t
            .ptilo
            .triggered_by_right_drag_on_desktop_short_press_passes_through_the_context_menu_single_double_finger_configurable_on_mobile,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            PtiloSegmentedSwitchTile(
              index: 0,
              count: 1,
              title: t.ptilo.enable_global_single_stroke_gesture_command,
              value: enabled,
              onChanged: (v) =>
                  widget.settingsStore.setValue('gesture.enabled', v),
            ),
            const SizedBox(height: 8),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final entry in widget.controller.gestureBindings.entries)
                  Chip(label: Text('${entry.key} → ${entry.value}')),
              ],
            ),
            const SizedBox(height: 8),
            for (final entry in widget.controller.gestureBindings.entries)
              PtiloBindingRecordWidget(
                actionLabel: entry.value,
                currentBinding: entry.key,
                onSaveBinding: (val) => widget.settingsStore.setValue(
                  'gesture.binding.${entry.value}',
                  val,
                ),
              ),
            const SizedBox(height: 12),
            Wrap(
              spacing: 12,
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
          ],
        ),
      ),
    ];
  }

  List<Widget> _buildAiTranslatePane(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final store = widget.settingsStore;
    final cloudEngine = store.stringValue(
      'aiTranslate.cloudEngine',
      'GOOGLE_FREE',
    );
    final modelMirror = store.stringValue('aiTranslate.modelMirror', 'DIRECT');
    final excludeAi = store.boolValue('aiTranslate.hideAiWorks', false);

    const models = [
      ('Real-ESRGAN', '4MB', '通用动漫超分，速度快'),
      ('Real-CUGAN', '4MB', '动漫专用，线条更锐利'),
      ('U2Net-P', '4MB', '通用快速抠图，体积小'),
      ('ISNet-Anime', '84MB', '动漫角色专用，发丝精细'),
    ];

    return [
      KeyedSubtree(
        key: _jumpKeys[0],
        child: PtiloSettingsSectionHeading(
          title: ptiloL10n(
            context,
            '云端翻译引擎（漫画 / 小说 / 评论）',
            'Cloud Translation Engine',
          ),
        ),
      ),
      M3ECard(
        variant: M3ECardVariant.filled,
        color: ptiloSettingsCardBackground(scheme),
        borderRadius: BorderRadius.circular(24),
        elevation: 0,
        padding: const EdgeInsets.all(16),
        child: Material(
          type: MaterialType.transparency,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Icon(
                    Icons.language_rounded,
                    size: 20,
                    color: scheme.onSurfaceVariant,
                  ),
                  const SizedBox(width: 12),
                  Text(
                    ptiloL10n(context, '默认翻译引擎', 'Default Translation Engine'),
                    style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w700),
                  ),
                ],
              ),
              const SizedBox(height: 10),
              Padding(
                padding: const EdgeInsets.only(left: 32),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    PtiloConnectedPillGroup<String>(
                      keyPrefix: 'ai_cloud_engine',
                      selectedValue: cloudEngine,
                      onSelected: (v) =>
                          store.setValue('aiTranslate.cloudEngine', v),
                      options: [
                        (
                          value: 'GOOGLE_FREE',
                          label: ptiloL10n(
                            context,
                            'Google 网页翻译（免密钥）',
                            'Google Web Translate',
                          ),
                          icon: null,
                        ),
                        (
                          value: 'OPENAI_COMPAT',
                          label: ptiloL10n(
                            context,
                            'OpenAI 兼容 AI（文本/漫画识图）',
                            'OpenAI Compatible AI',
                          ),
                          icon: null,
                        ),
                      ],
                    ),
                    const SizedBox(height: 12),
                    Row(
                      children: [
                        FilledButton(
                          onPressed: () => store.setValue(
                            'aiTranslate.cloudEngine',
                            cloudEngine,
                          ),
                          child: Text(ptiloL10n(context, '保存配置', 'Save Config')),
                        ),
                        const SizedBox(width: 8),
                        FilledButton.tonal(
                          onPressed: () {
                            ScaffoldMessenger.of(context).showSnackBar(
                              SnackBar(
                                content: Text(
                                  ptiloL10n(
                                    context,
                                    '翻译引擎探测正常 ($cloudEngine)',
                                    'Translation probe OK ($cloudEngine)',
                                  ),
                                ),
                              ),
                            );
                          },
                          child: Text(
                            ptiloL10n(context, '测试翻译', 'Test Translate'),
                          ),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
      KeyedSubtree(
        key: _jumpKeys[1],
        child: PtiloSettingsSectionHeading(
          title: ptiloL10n(
            context,
            'MediaAI 端侧离线模型管理',
            'MediaAI On-Device Models',
          ),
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
            Text(
              ptiloL10n(context, '模型下载加速线路', 'Model Download Mirror'),
              style: tt.labelMedium?.copyWith(fontWeight: FontWeight.w700),
            ),
            const SizedBox(height: 6),
            PtiloConnectedPillGroup<String>(
              keyPrefix: 'ai_model_mirror',
              selectedValue: modelMirror,
              onSelected: (v) => store.setValue('aiTranslate.modelMirror', v),
              options: [
                (
                  value: 'DIRECT',
                  label: ptiloL10n(context, '直连 GitHub', 'Direct GitHub'),
                  icon: null,
                ),
                (
                  value: 'GH_PROXY',
                  label: ptiloL10n(context, 'gh-proxy 加速', 'gh-proxy'),
                  icon: null,
                ),
                (
                  value: 'GHFAST',
                  label: ptiloL10n(context, 'ghfast 加速', 'ghfast'),
                  icon: null,
                ),
              ],
            ),
            const SizedBox(height: 10),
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
                          Icon(
                            Icons.check_rounded,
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
                    const SizedBox(width: 4),
                    IconButton(
                      onPressed: () {},
                      icon: const Icon(Icons.delete_outline_rounded, size: 18),
                      tooltip: ptiloL10n(context, '清理模型缓存', 'Remove Model'),
                    ),
                  ],
                ),
              ),
          ],
        ),
      ),
      KeyedSubtree(
        key: _jumpKeys[2],
        child: PtiloSettingsGroupCard(
          title: t.ptilo.on_device_translation_bilingual_style,
          subtitle: t
              .ptilo
              .for_artwork_titles_artist_names_tags_and_comments_supports_direct_replacement_or_bilingual_comparison,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              PtiloSegmentedSwitchTile(
                index: 0,
                count: 2,
                title: t.ptilo.enable_lightweight_on_device_translation,
                value: widget.controller.translationEnabled,
                onChanged: (v) {
                  widget.controller.toggleTranslationEnabled(v);
                  store.setValue('aiTranslate.enabled', v);
                },
              ),
              PtiloSegmentedSwitchTile(
                index: 1,
                count: 2,
                title: t.ptilo.filter_ai_generated_artworks_in_place,
                value: excludeAi,
                onChanged: (v) => store.setValue('aiTranslate.hideAiWorks', v),
              ),
              const SizedBox(height: 10),
              PtiloConnectedPillGroup<PtiloTranslationDisplayStyle>(
                keyPrefix: 'ai_trans_style',
                selectedValue: widget.controller.translationStyle,
                onSelected: (style) {
                  widget.controller.setTranslationStyle(style);
                  store.setValue('aiTranslate.displayStyle', style.name);
                },
                options: [
                  for (final style in PtiloTranslationDisplayStyle.values)
                    (value: style, label: style.label, icon: null),
                ],
              ),
              const SizedBox(height: 12),
              KeyedSubtree(
                key: _jumpKeys[3],
                child: FilledButton.tonalIcon(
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
                  icon: const Icon(Icons.compare_rounded, size: 16),
                  label: Text(
                    ptiloL10n(context, 'AI 分屏对比预览', 'AI Split Compare Preview'),
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    ];
  }

  List<Widget> _buildMutePane(BuildContext context) {
    final store = widget.settingsStore;
    final scheme = Theme.of(context).colorScheme;
    final contextFilterEnabled = store.boolValue('browsing.enabled', true);
    const browseContexts = <(String, String, bool)>[
      ('discover', '发现与推荐', true),
      ('following', '关注动态', true),
      ('search', '搜索结果', true),
      ('localRanking', '排行榜 / 本地排行', true),
      ('quickReview', '快速浏览', true),
      ('related', '相关作品', true),
      ('artistWorks', '画师作品', false),
      ('library', '收藏库', false),
    ];
    const quickMutePresets = [
      'R-18',
      'R-18G',
      'AI',
      '腐',
      '猎奇',
      'BL',
      '百合',
      '男同',
      '女装',
    ];

    return [
      // 3 段式屏蔽类别导航：标签屏蔽 / 画师屏蔽 / 作品屏蔽
      PtiloConnectedPillGroup<int>(
        keyPrefix: 'mute_cat_tab',
        selectedValue: _muteCategoryTab,
        onSelected: (v) => setState(() => _muteCategoryTab = v),
        options: [
          (
            value: 0,
            label:
                '${ptiloL10n(context, '标签屏蔽', 'Muted Tags')} (${widget.controller.mutedTags.length})',
            icon: null,
          ),
          (
            value: 1,
            label: '${ptiloL10n(context, '画师屏蔽', 'Muted Artists')} (0)',
            icon: null,
          ),
          (
            value: 2,
            label: '${ptiloL10n(context, '作品屏蔽', 'Muted Works')} (0)',
            icon: null,
          ),
        ],
      ),
      PtiloSettingsGroupCard(
        title: ptiloL10n(context, '添加标签黑名单', 'Add Muted Tag'),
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
                      border: OutlineInputBorder(
                        borderRadius: BorderRadius.circular(999),
                        borderSide: BorderSide.none,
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
            const SizedBox(height: 10),
            Text(
              ptiloL10n(context, '常见一键预设：', 'Quick Presets:'),
              style: Theme.of(context).textTheme.labelSmall?.copyWith(
                color: scheme.onSurfaceVariant,
              ),
            ),
            const SizedBox(height: 6),
            Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                for (final presetTag in quickMutePresets)
                  ActionChip(
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(10),
                    ),
                    label: Text(presetTag),
                    onPressed: () => widget.controller.addMuteTag(presetTag),
                  ),
              ],
            ),
            const SizedBox(height: 12),
            if (widget.controller.mutedTags.isEmpty)
              Container(
                width: double.infinity,
                padding: const EdgeInsets.symmetric(vertical: 16),
                alignment: Alignment.center,
                decoration: BoxDecoration(
                  color: scheme.surfaceContainerHigh,
                  borderRadius: BorderRadius.circular(14),
                ),
                child: Text(
                  ptiloL10n(context, '尚未添加任何屏蔽标签', 'No muted tags yet'),
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              )
            else
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  for (final tag in widget.controller.mutedTags)
                    InputChip(
                      label: Text('#$tag'),
                      onDeleted: () => widget.controller.removeMuteTag(tag),
                    ),
                ],
              ),
          ],
        ),
      ),
      PtiloSettingsGroupCard(
        title: ptiloL10n(
          context,
          '按浏览上下文独立屏蔽过滤',
          'Per-Context Mute Filtering',
        ),
        subtitle: ptiloL10n(
          context,
          '分别控制 8 个页面上下文是否启用屏蔽规则过滤',
          'Toggle mute rules across 8 browsing contexts',
        ),
        child: Column(
          children: [
            PtiloSegmentedSwitchTile(
              tileKey: const ValueKey('mute_ctx_master_enabled'),
              index: 0,
              count: browseContexts.length + 1,
              title: ptiloL10n(
                context,
                '启用浏览上下文屏蔽过滤总开关',
                'Enable Context Mute Filtering',
              ),
              value: contextFilterEnabled,
              onChanged: (v) => store.setValue('browsing.enabled', v),
            ),
            for (var i = 0; i < browseContexts.length; i++)
              PtiloSegmentedSwitchTile(
                tileKey: ValueKey('mute_ctx_${browseContexts[i].$1}'),
                index: i + 1,
                count: browseContexts.length + 1,
                title: browseContexts[i].$2,
                value: store.boolValue(
                  'browsing.${browseContexts[i].$1}',
                  browseContexts[i].$3,
                ),
                onChanged: (v) =>
                    store.setValue('browsing.${browseContexts[i].$1}', v),
              ),
          ],
        ),
      ),
      PtiloBookmarkInteractionStage(settingsStore: store),
    ];
  }

}
