import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_automation_section.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_path_planner_card.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_save_while_reading.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_download_workbenches.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

/// 下载配置实时预览舞台（与 AI 翻译 / 卡片 / 屏蔽舞台统一架构）：
/// - 所有核心配置全部收敛在 Expressive Bento 实时舞台内，零传统 Switch 瀑布流、零舞台下方冗余堆叠；
/// - 可见存储域、路径规划器与全站点「边看边存」通过底抽工作台按需展开，窄屏下保持完整说明与可读性。
class PtiloDownloadLiveStage extends StatefulWidget {
  const PtiloDownloadLiveStage({
    super.key,
    required this.controller,
    required this.settingsStore,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloDownloadLiveStage> createState() => _PtiloDownloadLiveStageState();
}

class _PtiloDownloadLiveStageState extends State<PtiloDownloadLiveStage> {
  PtiloSettingsStore get _store => widget.settingsStore;

  void _onChanged() {
    if (mounted) setState(() {});
  }

  @override
  void initState() {
    super.initState();
    _store.addListener(_onChanged);
    widget.controller.addListener(_onChanged);
  }

  @override
  void didUpdateWidget(covariant PtiloDownloadLiveStage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!identical(oldWidget.settingsStore, widget.settingsStore)) {
      oldWidget.settingsStore.removeListener(_onChanged);
      widget.settingsStore.addListener(_onChanged);
    }
    if (!identical(oldWidget.controller, widget.controller)) {
      oldWidget.controller.removeListener(_onChanged);
      widget.controller.addListener(_onChanged);
    }
  }

  @override
  void dispose() {
    _store.removeListener(_onChanged);
    widget.controller.removeListener(_onChanged);
    super.dispose();
  }

  List<PtiloSaveWhileReadingSiteDef> _allSaveWhileReadingSites() {
    return ptiloSaveWhileReadingSitesFor([
      ...kPtiloSaveWhileReadingSites.map((s) => s.id),
      ...widget.controller.inheritedExternalSources.map(
        (source) => source.descriptor.id,
      ),
    ]);
  }

  Future<void> _toggleSaveWhileReading(String sourceId, bool enabled) {
    return widget.controller.setSaveWhileReadingEnabled(
      sourceId,
      enabled,
      settingsStore: _store,
    );
  }

  Future<void> _openStorageWorkbench(BuildContext context) =>
      showPtiloDownloadStorageWorkbench(
        context,
        controller: widget.controller,
        settingsStore: _store,
      );

  Future<void> _openPathPlannerWorkbench(BuildContext context) =>
      showPtiloDownloadPathPlannerWorkbench(
        context,
        controller: widget.controller,
        settingsStore: _store,
      );

  Future<void> _openSaveWhileReadingSheet(BuildContext context) =>
      showPtiloSaveWhileReadingSitesSheet(
        context,
        allSites: _allSaveWhileReadingSites(),
        settingsStore: _store,
        onToggle: _toggleSaveWhileReading,
      );

  @override
  Widget build(BuildContext context) {
    final s = ptiloSettingTranslations(context).ptilo;
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    final concurrent = _store.intValue('download.concurrent', 3);
    final format = _store.stringValue('download.ugoiraSaveFormat', 'GIF');
    final conflict = _store.stringValue('download.conflictStrategy', 'OVERWRITE');
    final pageFrom1 = _store.boolValue('download.pageIndexFrom1', true);
    final padZero = _store.boolValue('download.padPageNumber', false);
    final r18Split = _store.boolValue('download.r18DivideSave', false);
    final aiSplit = _store.boolValue(
      'download.AIDivideSave',
      _store.boolValue('download.aiDivideSave', false),
    );
    final dateMode = _store.stringValue('download.dateGroupingMode', 'NONE');
    final dateSource = _store.stringValue(
      'download.dateGroupingSource',
      'DOWNLOADED',
    );
    final subfolder = _store.boolValue('download.createIllustSubfolder', false);
    final directAll = _store.boolValue('download.directDownloadAllImage', true);
    final writeExif = _store.boolValue('download.writeTagsToImageExif', true);
    final exportCaption = _store.boolValue(
      'download.autoExportIllustCaption',
      true,
    );
    final silentDl = _store.boolValue('download.silentDownload', false);
    final longPressDl = _store.boolValue(
      'download.illustLongPressDownload',
      false,
    );
    final autoLike = _store.boolValue('download.autoPostLikeWhenDownload', false);
    final snapshotBookmark = _store.boolValue(
      'download.autoSnapshotOnBookmark',
      false,
    );
    final snapshotMaxMb = _store.intValue('download.autoSnapshotMaxMb', 200);
    final origCacheMb = _store.intValue(
      'download.originalImageCacheMaxMb',
      1024,
    );
    final deliveryMode = _store.stringValue(
      'download.deliveryMode',
      'DIRECT_VISIBLE',
    );
    final androidLayout = _store.stringValue(
      'download.androidMediaStoreLayout',
      'UNIFIED_DOWNLOAD_DIR',
    );

    final template = _store.stringValue(
      'download.pathTemplate',
      widget.controller.downloadPathTemplate,
    );
    final sample = buildPtiloPathPreview(template, settingsStore: _store);
    final root = _store.stringValue('download.dir', '');
    final folder = [
      root.isEmpty ? s.stage_folder : root,
      ...sample.autoPrefixFolders,
      ...sample.templateFolders,
    ].join(' / ');
    final page = pageFrom1 ? '1' : '0';
    final digits = padZero ? 2 : 1;

    final allSites = _allSaveWhileReadingSites();
    final enabledSites = allSites
        .where((site) => isPtiloSaveWhileReadingEnabled(_store, site.id))
        .toList(growable: false);
    final quickSites = allSites.take(5).toList(growable: false);
    final autoSteps = describePtiloDownloadAutomationSteps(
      context,
      _store,
      catalog: PtiloReactionScope.maybeOf(context)?.catalog,
    );

    final conflictNames = {
      'SKIP': s.stage_skip,
      'OVERWRITE': s.stage_overwrite,
      'RENAME': s.stage_rename,
    };

    return VenireSettingsLivePreview(
      key: const ValueKey('download_live_preview'),
      overflow: VenireLivePreviewOverflow.callout,
      calloutCardWidth: 288,
      minStageWidth: 320,
      strings: VenireLivePreviewStrings(
        show: s.enabled,
        hidden: s.not_enabled,
        close: s.close,
        modeCallout: s.settings_callout,
        modeCanvas: s.settings_canvas,
        modeList: s.settings_list,
        layerBreakdown: s.settings_layers,
        resetView: s.stage_reset,
        shuffleShapes: s.settings_shuffle,
        editLayout: s.settings_edit_layout,
        doneLayout: s.finish_layout,
        resetLayout: s.restore_defaults,
        stageWidgetTitle: s.settings_preview,
      ),
      stageBuilder: (context) => VenirePreviewStage(
        key: const ValueKey('download_live_stage'),
        title: s.stage_output,
        subtitle: ptiloL10n(
          context,
          '目录交付、路径模板、并发管线、自动联动与边看边存已接入实时舞台',
          'Storage delivery, path template, queue pipeline, automation and save-while-reading',
        ),
        icon: Icons.drive_folder_upload_rounded,
        stage: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          spacing: 6,
          children: [
            VenirePreviewTarget(
              id: 'download.storage_roots',
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
                child: Row(
                  children: [
                    Icon(
                      Icons.folder_open_rounded,
                      size: 18,
                      color: scheme.primary,
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            folder,
                            maxLines: 2,
                            overflow: TextOverflow.ellipsis,
                            style: tt.labelMedium?.copyWith(
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            deliveryMode == 'PRIVATE_PLUS_PUBLISH'
                                ? ptiloL10n(
                                    context,
                                    '私有保存 + 单向发布',
                                    'Private + One-Way Publish',
                                  )
                                : ptiloL10n(
                                    context,
                                    '直落可见目录 · 历史多目录可读',
                                    'Direct Visible · Multi-Root History',
                                  ),
                            style: tt.labelSmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
            ),
            VenirePreviewTarget(
              id: 'download.basics',
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  spacing: 6,
                  children: [
                    Wrap(
                      spacing: 4,
                      runSpacing: 4,
                      children: [
                        for (var i = 0; i < concurrent.clamp(1, 8); i++)
                          VenireStageArtworkTile(seed: i, width: 28, height: 36),
                      ],
                    ),
                    Wrap(
                      spacing: 5,
                      runSpacing: 4,
                      children: [
                        PtiloMiniBadgePill(
                          text: '×$concurrent',
                          bg: scheme.primaryContainer,
                          fg: scheme.onPrimaryContainer,
                        ),
                        if (writeExif)
                          PtiloMiniBadgePill(
                            text: 'EXIF',
                            bg: scheme.secondaryContainer,
                            fg: scheme.onSecondaryContainer,
                          ),
                        if (exportCaption)
                          PtiloMiniBadgePill(
                            text: ptiloL10n(context, '简介 .txt', 'Caption'),
                            bg: scheme.secondaryContainer,
                            fg: scheme.onSecondaryContainer,
                          ),
                        if (snapshotBookmark)
                          PtiloMiniBadgePill(
                            text: ptiloL10n(context, '收藏快照', 'Snapshot'),
                            bg: scheme.tertiaryContainer,
                            fg: scheme.onTertiaryContainer,
                          ),
                      ],
                    ),
                  ],
                ),
              ),
            ),
            VenirePreviewTarget(
              id: 'download.conflict',
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 7),
                child: Row(
                  children: [
                    Icon(
                      Icons.photo_library_rounded,
                      size: 18,
                      color: scheme.secondary,
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            sample.fileName,
                            maxLines: 2,
                            overflow: TextOverflow.ellipsis,
                            style: tt.labelMedium?.copyWith(
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          Text(
                            '${conflictNames[conflict] ?? conflict} · ${s.stage_pages} p${page.padLeft(digits, '0')}',
                            style: tt.labelSmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
            ),
            VenirePreviewTarget(
              id: 'download.ugoira',
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 7),
                child: Wrap(
                  spacing: 6,
                  runSpacing: 4,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    Icon(
                      Icons.movie_filter_rounded,
                      size: 16,
                      color: scheme.tertiary,
                    ),
                    Text(
                      format,
                      style: tt.labelMedium?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    if (r18Split)
                      PtiloMiniBadgePill(
                        text: 'R-18 分流',
                        bg: scheme.errorContainer,
                        fg: scheme.onErrorContainer,
                      ),
                    if (aiSplit)
                      PtiloMiniBadgePill(
                        text: 'AI 分流',
                        bg: scheme.tertiaryContainer,
                        fg: scheme.onTertiaryContainer,
                      ),
                  ],
                ),
              ),
            ),
            VenirePreviewTarget(
              id: 'download.save_while_reading',
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 7),
                child: Wrap(
                  spacing: 6,
                  runSpacing: 4,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    Icon(
                      Icons.auto_awesome_rounded,
                      size: 15,
                      color: scheme.primary,
                    ),
                    Text(
                      enabledSites.isEmpty
                          ? ptiloL10n(context, '边看边存：未启用', 'Save on Read: Off')
                          : ptiloL10n(
                              context,
                              '边看边存：${enabledSites.length}/${allSites.length} 站点',
                              'Save on Read: ${enabledSites.length}/${allSites.length}',
                            ),
                      style: tt.labelSmall?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    if (autoSteps.isNotEmpty)
                      PtiloMiniBadgePill(
                        text: autoSteps.first,
                        bg: scheme.secondaryContainer,
                        fg: scheme.onSecondaryContainer,
                      ),
                    PtiloMiniBadgePill(
                      text: '${snapshotMaxMb + origCacheMb}MB',
                      bg: scheme.surfaceContainerHighest,
                      fg: scheme.onSurfaceVariant,
                    ),
                  ],
                ),
              ),
            ),
          ],
        ),
      ),
      items: [
        VenireLivePreviewItem(
          id: 'download.basics',
          icon: Icons.download_rounded,
          label: ptiloL10n(context, '并发与下载行为', 'Queue & Download Behavior'),
          importance: 3,
          bentoWeight: 2.4,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              mainAxisSize: MainAxisSize.min,
              spacing: 8,
              children: [
                VenireSettingsStepControl(
                  key: const ValueKey('download_stage_concurrent'),
                  value: concurrent,
                  min: 1,
                  max: 8,
                  label: '×$concurrent',
                  onChanged: (v) =>
                      unawaited(_store.setValue('download.concurrent', v)),
                ),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    PtiloExpressiveToggleChip(
                      key: const ValueKey('dl_create_subfolder'),
                      icon: Icons.create_new_folder_outlined,
                      label: ptiloL10n(context, '多图建子目录', 'Per-Work Folder'),
                      selected: subfolder,
                      onTap: () => unawaited(
                        _store.setValue(
                          'download.createIllustSubfolder',
                          !subfolder,
                        ),
                      ),
                    ),
                    PtiloExpressiveToggleChip(
                      icon: Icons.collections_outlined,
                      label: ptiloL10n(context, '直下全部多图', 'All Pages'),
                      selected: directAll,
                      onTap: () => unawaited(
                        _store.setValue(
                          'download.directDownloadAllImage',
                          !directAll,
                        ),
                      ),
                    ),
                    PtiloExpressiveToggleChip(
                      icon: Icons.sell_outlined,
                      label: ptiloL10n(context, '写入 EXIF', 'Write EXIF'),
                      selected: writeExif,
                      onTap: () => unawaited(
                        _store.setValue(
                          'download.writeTagsToImageExif',
                          !writeExif,
                        ),
                      ),
                    ),
                    PtiloExpressiveToggleChip(
                      icon: Icons.description_outlined,
                      label: ptiloL10n(context, '导出简介', 'Export Caption'),
                      selected: exportCaption,
                      onTap: () => unawaited(
                        _store.setValue(
                          'download.autoExportIllustCaption',
                          !exportCaption,
                        ),
                      ),
                    ),
                    PtiloExpressiveToggleChip(
                      icon: Icons.notifications_off_outlined,
                      label: ptiloL10n(context, '静默与长按直下', 'Silent / Long-Press'),
                      selected: silentDl || longPressDl,
                      onTap: () {
                        final next = !(silentDl || longPressDl);
                        unawaited(
                          _store.setValues({
                            'download.silentDownload': next,
                            'download.illustLongPressDownload': next,
                          }),
                        );
                      },
                    ),
                    PtiloExpressiveToggleChip(
                      icon: Icons.thumb_up_alt_outlined,
                      label: ptiloL10n(context, '下载自动点赞', 'Auto-Like'),
                      selected: autoLike,
                      onTap: () => unawaited(
                        _store.setValue(
                          'download.autoPostLikeWhenDownload',
                          !autoLike,
                        ),
                      ),
                    ),
                    PtiloExpressiveToggleChip(
                      icon: Icons.photo_camera_back_outlined,
                      label: ptiloL10n(context, '收藏自动快照', 'Auto Snapshot'),
                      selected: snapshotBookmark,
                      onTap: () => unawaited(
                        _store.setValue(
                          'download.autoSnapshotOnBookmark',
                          !snapshotBookmark,
                        ),
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'download.storage_roots',
          icon: Icons.folder_special_rounded,
          label: ptiloL10n(context, '可见目录、交付与相册', 'Visible Storage & Gallery'),
          importance: 3,
          bentoWeight: 2.25,
          visible: true,
          editorBuilder: (editorCtx) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              spacing: 8,
              children: [
                Text(
                  ptiloL10n(
                    editorCtx,
                    '内部数据 (.freya/) 自动隐藏；支持多目录历史回溯、SAF 授权与相册可见性巡检。',
                    'Internal data (.freya/) stays hidden; supports multi-root history, SAF grants and gallery visibility.',
                  ),
                  style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
                ),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    PtiloExpressiveToggleChip(
                      icon: Icons.photo_library_outlined,
                      label: ptiloL10n(editorCtx, '直落可见目录', 'Direct Visible'),
                      selected: deliveryMode == 'DIRECT_VISIBLE',
                      onTap: () => unawaited(
                        _store.setValue(
                          'download.deliveryMode',
                          'DIRECT_VISIBLE',
                        ),
                      ),
                    ),
                    PtiloExpressiveToggleChip(
                      icon: Icons.publish_rounded,
                      label: ptiloL10n(
                        editorCtx,
                        '私有保存 + 单向发布',
                        'Private + Publish',
                      ),
                      selected: deliveryMode == 'PRIVATE_PLUS_PUBLISH',
                      onTap: () => unawaited(
                        _store.setValue(
                          'download.deliveryMode',
                          'PRIVATE_PLUS_PUBLISH',
                        ),
                      ),
                    ),
                    if (defaultTargetPlatform == TargetPlatform.android)
                      PtiloMiniBadgePill(
                        text: androidLayout == 'UNIFIED_DOWNLOAD_DIR'
                            ? ptiloL10n(
                                editorCtx,
                                'MediaStore: 统一落盘',
                                'MediaStore: Unified',
                              )
                            : ptiloL10n(
                                editorCtx,
                                'MediaStore: 按类型分桶',
                                'MediaStore: By Type',
                              ),
                        bg: scheme.secondaryContainer,
                        fg: scheme.onSecondaryContainer,
                      ),
                  ],
                ),
                FilledButton.tonalIcon(
                  key: const ValueKey('download_stage_open_storage_sheet'),
                  style: FilledButton.styleFrom(
                    visualDensity: VisualDensity.compact,
                    tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                  ),
                  onPressed: () => _openStorageWorkbench(editorCtx),
                  icon: const Icon(Icons.tune_rounded, size: 16),
                  label: Text(
                    ptiloL10n(
                      editorCtx,
                      '管理多目录、SAF 与 .nomedia',
                      'Manage Roots, SAF & .nomedia',
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'download.rollback',
          icon: Icons.route_rounded,
          label: ptiloL10n(context, '路径模板与日期分组', 'Path Template & Date Grouping'),
          importance: 3,
          bentoWeight: 2.3,
          visible: true,
          editorBuilder: (editorCtx) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              spacing: 8,
              children: [
                Container(
                  width: double.infinity,
                  padding: const EdgeInsets.symmetric(
                    horizontal: 10,
                    vertical: 7,
                  ),
                  decoration: BoxDecoration(
                    color: scheme.surfaceContainerHigh,
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: Text(
                    sample.fullPath,
                    style: tt.labelSmall?.copyWith(
                      color: scheme.primary,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
                PtiloConnectedPillGroup<String>(
                  keyPrefix: 'dl_date_group',
                  expand: false,
                  selectedValue: dateMode,
                  onSelected: (v) =>
                      unawaited(_store.setValue('download.dateGroupingMode', v)),
                  options: [
                    (
                      value: 'NONE',
                      label: ptiloL10n(editorCtx, '不分组', 'None'),
                      icon: null,
                    ),
                    (
                      value: 'YEAR',
                      label: ptiloL10n(editorCtx, '按年', 'Year'),
                      icon: null,
                    ),
                    (
                      value: 'YEAR_MONTH',
                      label: ptiloL10n(editorCtx, '按年月', 'Year/Mo'),
                      icon: null,
                    ),
                    (
                      value: 'YEAR_MONTH_DAY',
                      label: ptiloL10n(editorCtx, '按年月日', 'Y/M/D'),
                      icon: null,
                    ),
                  ],
                ),
                if (dateMode != 'NONE')
                  PtiloConnectedPillGroup<String>(
                    keyPrefix: 'dl_date_source',
                    expand: false,
                    selectedValue: dateSource,
                    onSelected: (v) => unawaited(
                      _store.setValue('download.dateGroupingSource', v),
                    ),
                    options: [
                      (
                        value: 'DOWNLOADED',
                        label: ptiloL10n(editorCtx, '按下载日期', 'Download Date'),
                        icon: null,
                      ),
                      (
                        value: 'CREATED',
                        label: ptiloL10n(editorCtx, '按投稿日期', 'Created Date'),
                        icon: null,
                      ),
                    ],
                  ),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    FilledButton.tonalIcon(
                      key: const ValueKey('download_stage_open_planner_sheet'),
                      style: FilledButton.styleFrom(
                        visualDensity: VisualDensity.compact,
                        tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                      ),
                      onPressed: () => _openPathPlannerWorkbench(editorCtx),
                      icon: const Icon(Icons.route_rounded, size: 16),
                      label: Text(
                        ptiloL10n(editorCtx, '打开路径规划器', 'Open Path Planner'),
                      ),
                    ),
                    if (widget.controller.previousPathTemplate != null)
                      OutlinedButton.icon(
                        style: OutlinedButton.styleFrom(
                          visualDensity: VisualDensity.compact,
                          tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                        ),
                        onPressed: () {
                          widget.controller.rollbackDownloadPathTemplate();
                          unawaited(
                            _store.setValue(
                              'download.pathTemplate',
                              widget.controller.downloadPathTemplate,
                            ),
                          );
                        },
                        icon: const GlyphIcon(AppGlyphs.reset, size: 14),
                        label: Text(
                          ptiloL10n(editorCtx, '撤回上一版', 'Rollback'),
                        ),
                      ),
                  ],
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'download.conflict',
          icon: Icons.rule_rounded,
          label: ptiloL10n(context, '同名策略与页码', 'Conflict & Page Index'),
          importance: 2,
          bentoWeight: 2.05,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              spacing: 8,
              children: [
                PtiloConnectedPillGroup<String>(
                  keyPrefix: 'dl_conflict',
                  expand: false,
                  selectedValue: conflict,
                  onSelected: (v) =>
                      unawaited(_store.setValue('download.conflictStrategy', v)),
                  options: [
                    (value: 'SKIP', label: s.stage_skip, icon: null),
                    (value: 'OVERWRITE', label: s.stage_overwrite, icon: null),
                    (value: 'RENAME', label: s.stage_rename, icon: null),
                  ],
                ),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    PtiloExpressiveToggleChip(
                      icon: Icons.format_list_numbered_rounded,
                      label: ptiloL10n(context, '页码从 1 开始 (p1)', 'Index From 1'),
                      selected: pageFrom1,
                      onTap: () => unawaited(
                        _store.setValue('download.pageIndexFrom1', !pageFrom1),
                      ),
                    ),
                    PtiloExpressiveToggleChip(
                      icon: Icons.pin_outlined,
                      label: ptiloL10n(context, '页码补零 (p01)', 'Zero-Pad'),
                      selected: padZero,
                      onTap: () => unawaited(
                        _store.setValue('download.padPageNumber', !padZero),
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'download.ugoira',
          icon: Icons.movie_filter_rounded,
          label: ptiloL10n(context, '动图格式与分类分流', 'Ugoira & Category Routing'),
          importance: 2,
          bentoWeight: 2.05,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              spacing: 8,
              children: [
                PtiloConnectedPillGroup<String>(
                  keyPrefix: 'dl_ugoira_fmt',
                  expand: false,
                  selectedValue: format,
                  onSelected: (v) =>
                      unawaited(_store.setValue('download.ugoiraSaveFormat', v)),
                  options: const [
                    (value: 'GIF', label: 'GIF', icon: null),
                    (value: 'WebP', label: 'WebP', icon: null),
                    (value: 'ZIP', label: 'ZIP', icon: null),
                  ],
                ),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    PtiloExpressiveToggleChip(
                      icon: Icons.shield_outlined,
                      label: ptiloL10n(context, 'R-18 独立目录', 'Separate R-18'),
                      selected: r18Split,
                      onTap: () => unawaited(
                        _store.setValue('download.r18DivideSave', !r18Split),
                      ),
                    ),
                    PtiloExpressiveToggleChip(
                      icon: Icons.auto_awesome_outlined,
                      label: ptiloL10n(context, 'AI 作品独立目录', 'Separate AI'),
                      selected: aiSplit,
                      onTap: () => unawaited(
                        _store.setValue('download.AIDivideSave', !aiSplit),
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'download.automation',
          icon: Icons.bolt_rounded,
          label: ptiloL10n(context, '后台调度与自动联动', 'Background & Automation'),
          importance: 2,
          bentoWeight: 2.4,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: PtiloDownloadAutomationSettingsSection(
              settingsStore: _store,
              showHeader: false,
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'download.save_while_reading',
          icon: Icons.auto_stories_rounded,
          label: ptiloL10n(context, '边看边存（按站点）', 'Save While Reading'),
          importance: 2,
          bentoWeight: 2.25,
          visible: true,
          editorBuilder: (editorCtx) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              spacing: 8,
              children: [
                Text(
                  ptiloL10n(
                    editorCtx,
                    '发送到阅读器时优先直读本地；未下载作品自动加入后台下载队列并支持续传。',
                    'Reads local copies first; uncached items open immediately and enqueue to background download.',
                  ),
                  style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
                ),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    for (final site in quickSites)
                      PtiloExpressiveToggleChip(
                        key: ValueKey('dl_swr_quick_${site.id}'),
                        label: ptiloL10n(editorCtx, site.labelZh, site.labelEn),
                        selected: isPtiloSaveWhileReadingEnabled(
                          _store,
                          site.id,
                        ),
                        onTap: () => unawaited(
                          _toggleSaveWhileReading(
                            site.id,
                            !isPtiloSaveWhileReadingEnabled(_store, site.id),
                          ),
                        ),
                      ),
                  ],
                ),
                FilledButton.tonalIcon(
                  key: const ValueKey('download_stage_open_sites_sheet'),
                  style: FilledButton.styleFrom(
                    visualDensity: VisualDensity.compact,
                    tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                  ),
                  onPressed: () => _openSaveWhileReadingSheet(editorCtx),
                  icon: const Icon(Icons.hub_rounded, size: 16),
                  label: Text(
                    ptiloL10n(
                      editorCtx,
                      '选择全部站点 (${enabledSites.length}/${allSites.length})',
                      'All Sites (${enabledSites.length}/${allSites.length})',
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'download.cache',
          icon: Icons.storage_rounded,
          label: ptiloL10n(context, '缓存配额预算', 'Cache Quota Budget'),
          importance: 1,
          bentoWeight: 2.05,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              spacing: 8,
              children: [
                PtiloExpressiveScrubPill(
                  label: ptiloL10n(context, '快照缓存上限', 'Snapshot Cap'),
                  valueText: '${snapshotMaxMb}MB',
                  value: snapshotMaxMb.toDouble(),
                  min: 50,
                  max: 1000,
                  divisions: 19,
                  onChanged: (v) => unawaited(
                    _store.setValue('download.autoSnapshotMaxMb', v.round()),
                  ),
                ),
                PtiloExpressiveScrubPill(
                  label: ptiloL10n(context, '原图缓存上限', 'Original Cap'),
                  valueText: '${origCacheMb}MB',
                  value: origCacheMb.toDouble(),
                  min: 256,
                  max: 4096,
                  divisions: 15,
                  accentColor: scheme.secondary,
                  onChanged: (v) => unawaited(
                    _store.setValue(
                      'download.originalImageCacheMaxMb',
                      v.round(),
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
      ],
    );
  }
}
