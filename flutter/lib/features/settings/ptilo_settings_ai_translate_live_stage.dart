import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/detail/translation/ptilo_detail_translation_scope.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_ai_compare_viewer.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_tag_dictionary_preset_card.dart';
import 'package:ptilo_flutter/features/settings/ptilo_tag_dictionary_settings_section.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

const _kOfflineModels = [
  ('Real-ESRGAN', '4MB', '通用动漫超分，速度快'),
  ('Real-CUGAN', '4MB', '动漫专用，线条更锐利'),
  ('U2Net-P', '4MB', '通用快速抠图，体积小'),
  ('ISNet-Anime', '84MB', '动漫角色专用，发丝精细'),
];

/// 翻译与 AI 实时预览舞台：
/// 直接复用真实信息流作品卡 [PtiloRealArtworkPreviewCard] 呈现端侧双语译文效果；
/// 将云端引擎、双语译文、加速线路、MediaAI 端侧离线模型与多站点标签词典统一接入连线舞台。
class PtiloAiTranslateLiveStage extends StatefulWidget {
  const PtiloAiTranslateLiveStage({
    super.key,
    required this.controller,
    required this.settingsStore,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloAiTranslateLiveStage> createState() =>
      _PtiloAiTranslateLiveStageState();
}

class _PtiloAiTranslateLiveStageState extends State<PtiloAiTranslateLiveStage> {
  PtiloSettingsStore get _store => widget.settingsStore;

  PtiloDictionaryStatus? _dictStatus;
  List<PtiloDictionaryPreset> _dictPresets = const [];
  Map<String, PtiloDictionaryUpstreamCheckItem> _upstreamByPreset = const {};
  bool _checkingUpdates = false;
  String? _syncingPresetId;
  PtiloDictionarySyncProgress? _activeSyncProgress;
  Timer? _progressTimer;

  void _onChanged() {
    if (mounted) setState(() {});
  }

  @override
  void initState() {
    super.initState();
    _store.addListener(_onChanged);
    widget.controller.addListener(_onChanged);
    unawaited(_loadDictionarySummary());
  }

  @override
  void didUpdateWidget(PtiloAiTranslateLiveStage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!identical(oldWidget.settingsStore, widget.settingsStore)) {
      oldWidget.settingsStore.removeListener(_onChanged);
      widget.settingsStore.addListener(_onChanged);
    }
    if (!identical(oldWidget.controller, widget.controller)) {
      oldWidget.controller.removeListener(_onChanged);
      widget.controller.addListener(_onChanged);
      unawaited(_loadDictionarySummary());
    }
  }

  @override
  void dispose() {
    _progressTimer?.cancel();
    _store.removeListener(_onChanged);
    widget.controller.removeListener(_onChanged);
    super.dispose();
  }

  Future<void> _loadDictionarySummary() async {
    try {
      final results = await Future.wait<Object?>([
        widget.controller.client.dictionaryStatus(),
        widget.controller.client.dictionaryPresets(),
      ]);
      if (!mounted) return;
      setState(() {
        _dictStatus = results[0]! as PtiloDictionaryStatus;
        _dictPresets = results[1]! as List<PtiloDictionaryPreset>;
      });
    } catch (_) {
      // Keep stage resilient when bridge is unavailable.
    }
  }

  Future<void> _checkUpstreamUpdates() async {
    if (_checkingUpdates || _syncingPresetId != null) return;
    setState(() => _checkingUpdates = true);
    final mirror = _store.stringValue('aiTranslate.modelMirror', 'DIRECT');
    try {
      final res = await widget.controller.client.dictionaryCheckUpdates(
        mirror: mirror,
      );
      if (!mounted) return;
      setState(() {
        _checkingUpdates = false;
        _upstreamByPreset = {
          for (final item in res.items) item.presetId: item,
        };
      });
      final msg = res.updatesAvailable > 0
          ? ptiloL10n(
              context,
              '发现 ${res.updatesAvailable} 项上游词典更新',
              '${res.updatesAvailable} upstream dictionary update(s) available',
            )
          : ptiloL10n(
              context,
              '已下载词典均为上游最新',
              'All downloaded dictionaries are up to date',
            );
      VenireToast.show(
        context,
        msg,
        tone: res.updatesAvailable > 0 ? VenireTone.info : VenireTone.success,
      );
    } catch (e) {
      if (!mounted) return;
      setState(() => _checkingUpdates = false);
      VenireToast.show(
        context,
        ptiloL10n(context, '上游检查失败：$e', 'Upstream check failed: $e'),
        tone: VenireTone.error,
      );
    }
  }

  Future<void> _syncPresetFromStage(PtiloDictionaryPreset preset) async {
    if (_syncingPresetId != null) return;
    final mirror = _store.stringValue('aiTranslate.modelMirror', 'DIRECT');
    setState(() {
      _syncingPresetId = preset.id;
      _activeSyncProgress = PtiloDictionarySyncProgress(
        presetId: preset.id,
        site: ptiloPresetNamespace(preset),
        phase: 'connecting',
        downloadedBytes: 0,
        progress: 0.04,
        updatedAtMs: DateTime.now().millisecondsSinceEpoch,
      );
    });
    _progressTimer?.cancel();
    _progressTimer = Timer.periodic(
      const Duration(milliseconds: 350),
      (_) => unawaited(_pollStageProgress(preset.id)),
    );
    try {
      final rep = await widget.controller.client.dictionarySync(
        preset: preset.id,
        mirror: mirror,
      );
      _progressTimer?.cancel();
      if (!mounted) return;
      final nextUp = Map<String, PtiloDictionaryUpstreamCheckItem>.from(
        _upstreamByPreset,
      );
      final prev = nextUp[preset.id];
      if (prev != null) {
        nextUp[preset.id] = PtiloDictionaryUpstreamCheckItem(
          presetId: prev.presetId,
          site: prev.site,
          installed: true,
          localRevision: rep.revision,
          localRowCount: rep.rowCount,
          localUpdatedAtMs: DateTime.now().millisecondsSinceEpoch,
          remoteEtag: prev.remoteEtag,
          remoteLastModified: prev.remoteLastModified,
          remoteLastModifiedMs: prev.remoteLastModifiedMs,
          remoteSizeBytes: prev.remoteSizeBytes,
          checkedUrl: prev.checkedUrl,
          status: 'up_to_date',
          message: ptiloL10n(context, '已是最新', 'Up to date'),
        );
      }
      setState(() {
        _syncingPresetId = null;
        _activeSyncProgress = null;
        _upstreamByPreset = nextUp;
      });
      await _loadDictionarySummary();
      if (!mounted) return;
      VenireToast.show(
        context,
        ptiloL10n(
          context,
          '${preset.site} 词典已同步 (${rep.rowCount} 条)',
          '${preset.site} dictionary synced (${rep.rowCount} rows)',
        ),
        tone: VenireTone.success,
      );
    } catch (e) {
      _progressTimer?.cancel();
      if (!mounted) return;
      setState(() {
        _syncingPresetId = null;
        _activeSyncProgress = null;
      });
      VenireToast.show(
        context,
        ptiloL10n(context, '词典同步失败：$e', 'Dictionary sync failed: $e'),
        tone: VenireTone.error,
      );
    }
  }

  Future<void> _pollStageProgress(String presetId) async {
    try {
      final items = await widget.controller.client.dictionarySyncProgress(
        preset: presetId,
      );
      if (!mounted || items.isEmpty) return;
      setState(() {
        _activeSyncProgress = items.first;
      });
    } catch (_) {
      // Ignore transient poll errors.
    }
  }

  Future<void> _openDictionaryWorkbench(BuildContext context) async {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      showDragHandle: true,
      backgroundColor: scheme.surface,
      builder: (sheetCtx) => DraggableScrollableSheet(
        expand: false,
        initialChildSize: 0.88,
        minChildSize: 0.55,
        maxChildSize: 0.96,
        builder: (ctx, scrollCtrl) => Column(
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(18, 0, 10, 8),
              child: Row(
                children: [
                  Expanded(
                    child: Text(
                      ptiloL10n(ctx, '多站点标签词典工作台', 'Tag Dictionary Workbench'),
                      style: tt.titleMedium?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                  IconButton(
                    tooltip: ptiloL10n(ctx, '关闭', 'Close'),
                    onPressed: () => Navigator.of(sheetCtx).pop(),
                    icon: const Icon(Icons.close_rounded),
                  ),
                ],
              ),
            ),
            Expanded(
              child: ListView(
                controller: scrollCtrl,
                padding: const EdgeInsets.fromLTRB(14, 0, 14, 24),
                children: [
                  PtiloTagDictionarySettingsSection(
                    client: widget.controller.client,
                    settingsStore: _store,
                    onDataChanged: () => unawaited(_loadDictionarySummary()),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
    await _loadDictionarySummary();
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final translation = PtiloContentTranslationSettings(_store);
    final strings = ptiloContentStrings(context);
    final cloudEngine = translation.engineLabel(context);
    final modelMirror = _store.stringValue('aiTranslate.modelMirror', 'DIRECT');
    final excludeAi = _store.boolValue('aiTranslate.hideAiWorks', false);
    final transEnabled = translation.automatic;

    final installedCount = ptiloCountInstalledPresets(
      _dictStatus,
      _dictPresets,
    );
    final totalPresets = _dictPresets.length;
    final updatesAvailable = _upstreamByPreset.values
        .where((i) => i.hasUpdate)
        .length;
    PtiloDictionarySiteEntry? crossLinks;
    for (final site
        in _dictStatus?.sites ?? const <PtiloDictionarySiteEntry>[]) {
      if (site.siteNamespace == 'cross_links') {
        crossLinks = site;
        break;
      }
    }

    final dictChipLabel = _activeSyncProgress != null
        ? ptiloL10n(
            context,
            '词典 ${(_activeSyncProgress!.progress * 100).round()}%',
            'Dict ${(_activeSyncProgress!.progress * 100).round()}%',
          )
        : updatesAvailable > 0
        ? ptiloL10n(
            context,
            '词典 $installedCount/$totalPresets · $updatesAvailable 更新',
            'Dict $installedCount/$totalPresets · $updatesAvailable upd',
          )
        : totalPresets > 0
        ? ptiloL10n(
            context,
            '词典 $installedCount/$totalPresets',
            'Dict $installedCount/$totalPresets',
          )
        : ptiloL10n(context, '标签词典', 'Tag Dict');

    final sampleText = translation.preview(
      PtiloTranslationContext.title, '星降る夜の美術館',
      engine: strings.sampleTitle, official: strings.sampleTitle,
    );

    final translatedPreviewArtwork = PtiloArtworkItem(
      id: 'preview_ai_translate',
      title: sampleText,
      translatedTitle: strings.sampleTitle,
      artistId: ptiloSamplePreviewArtwork.artistId,
      artistName: ptiloSamplePreviewArtwork.artistName,
      translatedArtistName: ptiloSamplePreviewArtwork.translatedArtistName,
      width: ptiloSamplePreviewArtwork.width,
      height: ptiloSamplePreviewArtwork.height,
      pageCount: 2,
      bookmarkCount: 4820,
      tags: transEnabled ? const ['星空', '美术馆', '译文'] : const ['星空', '美術館', 'オリジナル'],
      topColor: const Color(0xFF334C66),
      bottomColor: const Color(0xFF1A2433),
      artistStatus: const ArtistStatusSnapshot(
        state: ArtistRelationshipState.followed,
        isFollowed: true,
      ),
      mediaType: PtiloMediaLens.illust,
      isAi: !excludeAi,
      initialBookmarked: true,
    );

    final stageCanvas = Column(
      crossAxisAlignment: CrossAxisAlignment.center,
      children: [
        Wrap(
          spacing: 8,
          runSpacing: 8,
          alignment: WrapAlignment.center,
          children: [
            VenirePreviewTarget(
              id: 'cloud_engine',
              child: VenireStageStatusChip(
                label: cloudEngine,
                icon: Icons.translate_rounded,
                emphasized: true,
              ),
            ),
            VenirePreviewTarget(
              id: 'translation_routes',
              child: VenireStageStatusChip(
                label: strings.routeOrder,
                icon: Icons.format_list_numbered_rounded,
              ),
            ),
            VenirePreviewTarget(
              id: 'model_mirror',
              child: VenireStageStatusChip(
                label: switch (modelMirror) {
                  'GH_PROXY' => 'gh-proxy',
                  'GHFAST' => 'ghfast',
                  _ => ptiloL10n(context, '直连 GitHub', 'Direct GitHub'),
                },
                icon: Icons.hub_outlined,
              ),
            ),
            VenirePreviewTarget(
              id: 'hide_ai',
              child: VenireStageStatusChip(
                label: excludeAi
                    ? ptiloL10n(context, '已过滤 AI', 'AI Hidden')
                    : ptiloL10n(context, '显示 AI', 'Show AI'),
                icon: Icons.auto_awesome_outlined,
                emphasized: excludeAi,
              ),
            ),
            VenirePreviewTarget(
              id: 'offline_models',
              child: VenireStageStatusChip(
                label: ptiloL10n(context, '离线模型 6/8', 'Models 6/8'),
                icon: Icons.memory_rounded,
                emphasized: true,
              ),
            ),
            VenirePreviewTarget(
              id: 'tag_dictionary',
              child: VenireStageStatusChip(
                label: dictChipLabel,
                icon: Icons.menu_book_rounded,
                emphasized: updatesAvailable > 0 || installedCount > 0,
              ),
            ),
          ],
        ),
        const SizedBox(height: 8),
        VenirePreviewTarget(
          id: 'bilingual_style',
          child: PtiloRealArtworkPreviewCard(
            store: _store,
            infoStyle: PtiloCardInfoStyle.below,
            aspectMode: PtiloCardAspectMode.landscape,
            artwork: translatedPreviewArtwork,
            metaBadge: translation.label(context),
            maxWidth: 276,
            height: 146,
          ),
        ),
      ],
    );

    final recommendedPresets = _dictPresets
        .where((p) => p.recommended)
        .toList(growable: false);

    return VenireSettingsLivePreview(
      overflow: VenireLivePreviewOverflow.callout,
      key: const ValueKey('ai_translate_live_preview'),
      strings: VenireLivePreviewStrings(
        show: ptiloL10n(context, '启用', 'Enable'),
        hidden: ptiloL10n(context, '关闭', 'Off'),
        close: ptiloL10n(context, '关闭', 'Close'),
        tapToToggle: ptiloL10n(context, '点击开关', 'Tap to toggle'),
        tapToCycleHoldDetails: ptiloL10n(
          context,
          '点击切换 · 长按查看说明',
          'Tap to cycle · Hold for details',
        ),
      ),
      items: [
        VenireLivePreviewItem(
          id: 'cloud_engine',
          label: translation.title(context),
          importance: 3,
          bentoWeight: 1.65,
          visible: true,
          editorBuilder: (editorCtx) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: M3EButton.filled(
              key: const ValueKey('ptilo_global_translation_settings'),
              size: M3EButtonSize.sm,
              onPressed: () => unawaited(translation.open(editorCtx)),
              child: Text(translation.title(context)),
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'translation_routes',
          label: strings.routeOrder,
          icon: Icons.format_list_numbered_rounded,
          importance: 3,
          bentoWeight: 2.4,
          visible: true,
          editorBuilder: (_) => PtiloTranslationPriorityList(settings: translation),
        ),
        VenireLivePreviewItem(
          id: 'bilingual_style',
          label: translation.displayTitle(context),
          description: strings.automaticHint,
          importance: 3,
          bentoWeight: 2.45,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                for (final mode in PtiloTranslationDisplay.values)
                  FittedBox(
                    fit: BoxFit.scaleDown,
                    child: PtiloExpressiveToggleChip(
                      key: ValueKey('ptilo_display_${mode.name}'),
                      label: mode.label(strings),
                      selected: translation.effectiveDisplay == mode,
                      onTap: () => unawaited(translation.select(context, mode)),
                    ),
                  ),
                Text(strings.networkHint, style: tt.bodySmall),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'hide_ai',
          label: t.ptilo.filter_ai_generated_artworks_in_place,
          icon: Icons.auto_awesome_outlined,
          importance: 2,
          visible: excludeAi,
          interaction: VenireLivePreviewInteraction.toggle,
          onVisibleChanged: (value) => unawaited(
            _store.setValue('aiTranslate.hideAiWorks', value),
          ),
        ),
        VenireLivePreviewItem(
          id: 'model_mirror',
          label: ptiloL10n(context, '模型下载加速线路', 'Model Download Mirror'),
          importance: 2,
          bentoWeight: 1.55,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: PtiloConnectedPillGroup<String>(
              expand: false,
              selectedValue: modelMirror,
              onSelected: (v) =>
                  unawaited(_store.setValue('aiTranslate.modelMirror', v)),
              options: [
                (
                  value: 'DIRECT',
                  label: ptiloL10n(context, '直连', 'Direct'),
                  icon: null,
                ),
                (value: 'GH_PROXY', label: 'gh-proxy', icon: null),
                (value: 'GHFAST', label: 'ghfast', icon: null),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'offline_models',
          label: ptiloL10n(
            context,
            'MediaAI 端侧离线模型 (6/8)',
            'MediaAI Offline Models (6/8)',
          ),
          importance: 2,
          bentoWeight: 2.2,
          visible: true,
          editorBuilder: (editorCtx) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(
                  ptiloL10n(
                    editorCtx,
                    '已占用本地空间 293.1 MB · 缺失时在 AI 工坊自动引导下载',
                    '293.1 MB local storage · auto-guided download in AI Studio',
                  ),
                  style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
                ),
                const SizedBox(height: 8),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    for (final model in _kOfflineModels)
                      Tooltip(
                        message: model.$3,
                        child: Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 10,
                            vertical: 6,
                          ),
                          decoration: BoxDecoration(
                            color: scheme.surfaceContainerHigh,
                            borderRadius: BorderRadius.circular(12),
                            border: Border.all(
                              color: scheme.outlineVariant.withValues(
                                alpha: 0.45,
                              ),
                            ),
                          ),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Icon(
                                Icons.check_circle_rounded,
                                size: 14,
                                color: scheme.primary,
                              ),
                              const SizedBox(width: 6),
                              Text(
                                model.$1,
                                style: tt.labelMedium?.copyWith(
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                              const SizedBox(width: 5),
                              Text(
                                model.$2,
                                style: tt.labelSmall?.copyWith(
                                  color: scheme.onSurfaceVariant,
                                  fontSize: 10.5,
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                  ],
                ),
                const SizedBox(height: 8),
                FilledButton.tonalIcon(
                  key: const ValueKey('settings_open_ai_compare_preview'),
                  style: FilledButton.styleFrom(
                    visualDensity: VisualDensity.compact,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 8,
                    ),
                  ),
                  onPressed: () {
                    final pool = widget.controller.knownArtworksPool;
                    final sample = pool.isNotEmpty
                        ? pool.first
                        : PtiloWorkspaceController.catalog.first;
                    showPtiloAiCompareDialog(
                      editorCtx,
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
                  icon: const GlyphIcon(AppGlyphs.flip, size: 15),
                  label: Text(
                    ptiloL10n(editorCtx, 'AI 分屏对比预览', 'AI Split Compare'),
                  ),
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'tag_dictionary',
          label: ptiloL10n(context, '多站点标签词典', 'Multi-Site Tag Dictionary'),
          importance: 3,
          bentoWeight: 2.35,
          visible: true,
          editorBuilder: (editorCtx) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              children: [
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    PtiloDictStatusPill(
                      label: ptiloL10n(
                        editorCtx,
                        '已下载 $installedCount/$totalPresets',
                        'Downloaded $installedCount/$totalPresets',
                      ),
                      backgroundColor: installedCount > 0
                          ? scheme.primaryContainer
                          : scheme.surfaceContainerHighest,
                      foregroundColor: installedCount > 0
                          ? scheme.onPrimaryContainer
                          : scheme.onSurfaceVariant,
                      icon: Icons.download_done_rounded,
                    ),
                    if (crossLinks != null)
                      PtiloDictStatusPill(
                        label: ptiloL10n(
                          editorCtx,
                          '跨站 ${ptiloFormatCompactTagCount(editorCtx, crossLinks.rowCount)}',
                          'Links ${ptiloFormatCompactTagCount(editorCtx, crossLinks.rowCount)}',
                        ),
                        backgroundColor: scheme.secondaryContainer,
                        foregroundColor: scheme.onSecondaryContainer,
                        icon: Icons.link_rounded,
                      ),
                    if (updatesAvailable > 0)
                      PtiloDictStatusPill(
                        label: ptiloL10n(
                          editorCtx,
                          '有 $updatesAvailable 项更新',
                          '$updatesAvailable update(s)',
                        ),
                        backgroundColor: scheme.tertiaryContainer,
                        foregroundColor: scheme.onTertiaryContainer,
                        icon: Icons.system_update_alt_rounded,
                      )
                    else if (_upstreamByPreset.isNotEmpty)
                      PtiloDictStatusPill(
                        label: ptiloL10n(editorCtx, '上游最新', 'Up to date'),
                        backgroundColor: scheme.primaryContainer.withValues(
                          alpha: 0.72,
                        ),
                        foregroundColor: scheme.onPrimaryContainer,
                        icon: Icons.verified_rounded,
                      ),
                  ],
                ),
                if (_activeSyncProgress != null) ...[
                  const SizedBox(height: 8),
                  ClipRRect(
                    borderRadius: BorderRadius.circular(999),
                    child: LinearProgressIndicator(
                      value: _activeSyncProgress!.progress > 0
                          ? _activeSyncProgress!.progress
                          : null,
                      minHeight: 5,
                    ),
                  ),
                  const SizedBox(height: 3),
                  Text(
                    ptiloL10n(
                      editorCtx,
                      '正在同步 ${_activeSyncProgress!.presetId} · ${(_activeSyncProgress!.progress * 100).round()}%',
                      'Syncing ${_activeSyncProgress!.presetId} · ${(_activeSyncProgress!.progress * 100).round()}%',
                    ),
                    style: tt.labelSmall?.copyWith(color: scheme.primary),
                  ),
                ],
                if (recommendedPresets.isNotEmpty) ...[
                  const SizedBox(height: 8),
                  Wrap(
                    spacing: 6,
                    runSpacing: 6,
                    children: [
                      for (final preset in recommendedPresets)
                        _StagePresetQuickChip(
                          preset: preset,
                          installed:
                              ptiloFindInstalledPresetVersion(
                                _dictStatus,
                                preset,
                              ) !=
                              null,
                          hasUpdate:
                              _upstreamByPreset[preset.id]?.hasUpdate == true,
                          syncing: _syncingPresetId == preset.id,
                          disabled: _syncingPresetId != null,
                          onTap: () => _syncPresetFromStage(preset),
                        ),
                    ],
                  ),
                ],
                const SizedBox(height: 8),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    FilledButton.tonalIcon(
                      key: const ValueKey('ptilo_dict_stage_check_updates_btn'),
                      style: FilledButton.styleFrom(
                        visualDensity: VisualDensity.compact,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 7,
                        ),
                      ),
                      onPressed: _checkingUpdates || _syncingPresetId != null
                          ? null
                          : _checkUpstreamUpdates,
                      icon: const Icon(Icons.update_rounded, size: 15),
                      label: Text(
                        _checkingUpdates
                            ? ptiloL10n(editorCtx, '检查中…', 'Checking…')
                            : ptiloL10n(editorCtx, '检查上游更新', 'Check Upstream'),
                      ),
                    ),
                    FilledButton.icon(
                      key: const ValueKey(
                        'ptilo_dict_stage_open_workbench_btn',
                      ),
                      style: FilledButton.styleFrom(
                        visualDensity: VisualDensity.compact,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 7,
                        ),
                      ),
                      onPressed: () => _openDictionaryWorkbench(editorCtx),
                      icon: const Icon(Icons.tune_rounded, size: 15),
                      label: Text(
                        ptiloL10n(editorCtx, '词典工作台', 'Workbench'),
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
      ],
      stageBuilder: (_) => VenirePreviewStage(
        key: const ValueKey('ai_translate_live_stage'),
        title: ptiloL10n(context, '翻译与 AI 实时舞台', 'Translation & AI Live Stage'),
        subtitle: ptiloL10n(
          context,
          '云端引擎、双语译文、离线模型与多站点标签词典已统一接入连线舞台',
          'Cloud engine, bilingual preview, offline models and tag dictionary connected',
        ),
        icon: Icons.auto_awesome_outlined,
        stage: stageCanvas,
      ),
    );
  }
}

class _StagePresetQuickChip extends StatelessWidget {
  const _StagePresetQuickChip({
    required this.preset,
    required this.installed,
    required this.hasUpdate,
    required this.syncing,
    required this.disabled,
    required this.onTap,
  });

  final PtiloDictionaryPreset preset;
  final bool installed;
  final bool hasUpdate;
  final bool syncing;
  final bool disabled;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final shortName = switch (preset.id) {
      'ffdkj_pixiv' => 'Pixiv 中文',
      'ffdkj_danbooru' => 'Danbooru 中文',
      'deepghs_danbooru_wiki' => 'Wiki 跨站',
      'deepghs_danbooru_alias' => 'Alias 别名',
      _ => preset.site,
    };
    final bg = hasUpdate
        ? scheme.tertiaryContainer
        : installed
        ? scheme.primaryContainer.withValues(alpha: 0.72)
        : scheme.surfaceContainerHigh;
    final fg = hasUpdate
        ? scheme.onTertiaryContainer
        : installed
        ? scheme.onPrimaryContainer
        : scheme.onSurfaceVariant;
    final icon = syncing
        ? Icons.downloading_rounded
        : hasUpdate
        ? Icons.upgrade_rounded
        : installed
        ? Icons.check_circle_rounded
        : Icons.cloud_download_outlined;

    return Tooltip(
      message: hasUpdate
          ? ptiloL10n(context, '点击更新 ${preset.title}', 'Tap to update')
          : installed
          ? ptiloL10n(context, '已下载 · 点击重新同步', 'Downloaded · tap to re-sync')
          : ptiloL10n(
              context,
              '未下载 (~${preset.approxSizeMb} MB) · 点击下载',
              'Not downloaded (~${preset.approxSizeMb} MB)',
            ),
      child: Material(
        color: bg,
        borderRadius: BorderRadius.circular(999),
        child: InkWell(
          key: ValueKey('ptilo_dict_stage_preset_${preset.id}'),
          borderRadius: BorderRadius.circular(999),
          onTap: disabled ? null : onTap,
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 5),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(icon, size: 13, color: fg),
                const SizedBox(width: 4),
                Text(
                  shortName,
                  style: tt.labelSmall?.copyWith(
                    color: fg,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
