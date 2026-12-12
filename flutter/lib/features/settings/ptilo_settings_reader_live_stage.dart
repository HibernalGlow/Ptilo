import 'dart:async';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

/// 阅读器实时预览舞台：
/// 直接复用真实作品卡片 [PtiloRealArtworkPreviewCard] 展示多图阅读方向，并列呈现真实小说排版样张。
class PtiloReaderLiveStage extends StatefulWidget {
  const PtiloReaderLiveStage({
    super.key,
    required this.settingsStore,
  });

  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloReaderLiveStage> createState() => _PtiloReaderLiveStageState();
}

class _PtiloReaderLiveStageState extends State<PtiloReaderLiveStage> {
  PtiloSettingsStore get _store => widget.settingsStore;

  void _onChanged() {
    if (mounted) setState(() {});
  }

  @override
  void initState() {
    super.initState();
    _store.addListener(_onChanged);
  }

  @override
  void didUpdateWidget(PtiloReaderLiveStage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!identical(oldWidget.settingsStore, widget.settingsStore)) {
      oldWidget.settingsStore.removeListener(_onChanged);
      widget.settingsStore.addListener(_onChanged);
    }
  }

  @override
  void dispose() {
    _store.removeListener(_onChanged);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    final defaultViewer = _store.stringValue(
      'ptiloExtensions.defaultImageViewerMode',
      'COMIC_V3',
    );
    final viewerMode = _store.stringValue('reader.mode', 'ADAPTIVE');
    final direction = _store.stringValue('reader.direction', 'LTR');
    final novelFont = _store.intValue('novelReader.fontSizeSp', 18);
    final novelLine = _store.doubleValue(
      'novelReader.lineHeightMultiplier',
      1.6,
    );
    final autoRestore = _store.boolValue(
      'novelReader.autoRestoreProgress',
      true,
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
              id: 'default_viewer',
              child: VenireStageStatusChip(
                label: switch (defaultViewer) {
                  'NATIVE' => t.ptilo.stage_viewer_native,
                  'AUTO_COMIC_FOR_MULTI_PAGE' => t.ptilo.stage_viewer_auto_v3,
                  _ => t.ptilo.stage_viewer_comic_v3,
                },
                icon: Icons.auto_stories_rounded,
                emphasized: true,
              ),
            ),
            VenirePreviewTarget(
              id: 'auto_restore',
              child: VenireStageStatusChip(
                label: autoRestore
                    ? ptiloL10n(context, '静默恢复进度', 'Auto-restore On')
                    : ptiloL10n(context, '不恢复进度', 'Auto-restore Off'),
                icon: Icons.history_rounded,
                emphasized: autoRestore,
              ),
            ),
          ],
        ),
        const SizedBox(height: 12),
        Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Expanded(
              child: VenirePreviewTarget(
                id: 'comic_flow',
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Row(
                      textDirection: direction == 'RTL'
                          ? TextDirection.rtl
                          : TextDirection.ltr,
                      children: [
                        Expanded(
                          child: PtiloRealArtworkPreviewCard(
                            store: _store,
                            infoStyle: PtiloCardInfoStyle.minimal,
                            aspectMode: PtiloCardAspectMode.portrait,
                            artwork: ptiloSamplePreviewArtwork,
                            metaBadge: '1P',
                            maxWidth: 128,
                            minWidth: 74,
                            height: 146,
                            centered: false,
                          ),
                        ),
                        const SizedBox(width: 6),
                        Expanded(
                          child: PtiloRealArtworkPreviewCard(
                            store: _store,
                            infoStyle: PtiloCardInfoStyle.minimal,
                            aspectMode: PtiloCardAspectMode.portrait,
                            artwork: ptiloSamplePreviewArtworkClean,
                            bookmarked: false,
                            metaBadge: '2P',
                            maxWidth: 128,
                            minWidth: 74,
                            height: 146,
                            centered: false,
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 6),
                    Text(
                      '${viewerMode == 'PAGED' ? ptiloL10n(context, '分页', 'Paged') : ptiloL10n(context, '自适应', 'Adaptive')} · $direction',
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: tt.labelSmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: VenirePreviewTarget(
                id: 'novel_typo',
                child: Container(
                  height: 168,
                  padding: const EdgeInsets.all(12),
                  decoration: ShapeDecoration(
                    color: scheme.surfaceContainerLowest,
                    shape: RoundedSuperellipseBorder(
                      borderRadius: BorderRadius.circular(18),
                      side: BorderSide(
                        color: scheme.outlineVariant.withValues(alpha: 0.45),
                      ),
                    ),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        '${novelFont}sp · ${novelLine.toStringAsFixed(1)}x',
                        style: tt.labelSmall?.copyWith(
                          color: scheme.primary,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                      const SizedBox(height: 6),
                      Expanded(
                        child: Text(
                          ptiloL10n(
                            context,
                            '夜风拂过画廊长廊，光影在纸页间缓缓流动。',
                            'Night breeze through the gallery, soft light drifting across the page.',
                          ),
                          maxLines: 5,
                          overflow: TextOverflow.ellipsis,
                          style: tt.bodySmall?.copyWith(
                            fontSize: (novelFont * 0.72).clamp(10, 18),
                            height: novelLine.clamp(1.2, 2.2),
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ],
        ),
      ],
    );

    return VenireSettingsLivePreview(
      // 宽屏用彩色引线完整标注，窄屏自动切换为同色编号；真开关与切换项原位直操。
      overflow: VenireLivePreviewOverflow.callout,
      key: const ValueKey('reader_live_preview'),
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
          id: 'default_viewer',
          label: ptiloL10n(context, '默认图片阅读器', 'Default Image Reader'),
          description: ptiloL10n(
            context,
            '单击在「原生查看器 → Comic V3 → 多图自动 V3」间顺次切换，决定打开作品时的默认引擎。',
            'Tap to cycle Native Viewer → Comic V3 → Auto V3 for multi-page artworks.',
          ),
          visible: true,
          interaction: VenireLivePreviewInteraction.cycle,
          onCycle: () {
            final next = switch (defaultViewer) {
              'NATIVE' => 'COMIC_V3',
              'COMIC_V3' => 'AUTO_COMIC_FOR_MULTI_PAGE',
              _ => 'NATIVE',
            };
            unawaited(
              _store.setValue('ptiloExtensions.defaultImageViewerMode', next),
            );
          },
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: PtiloConnectedPillGroup<String>(
              expand: false,
              selectedValue: defaultViewer,
              onSelected: (v) => unawaited(
                _store.setValue('ptiloExtensions.defaultImageViewerMode', v),
              ),
              options: [
                (
                  value: 'NATIVE',
                  label: t.ptilo.stage_viewer_native,
                  icon: null,
                ),
                (
                  value: 'COMIC_V3',
                  label: t.ptilo.stage_viewer_comic_v3,
                  icon: null,
                ),
                (
                  value: 'AUTO_COMIC_FOR_MULTI_PAGE',
                  label: t.ptilo.stage_viewer_auto_v3,
                  icon: null,
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'comic_flow',
          label: ptiloL10n(context, '多图排版与翻页方向', 'Layout & Direction'),
          visible: true,
          editorBuilder: (_) => Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const SizedBox(height: 6),
              PtiloConnectedPillGroup<String>(
                expand: false,
                selectedValue: viewerMode,
                onSelected: (v) => unawaited(_store.setValue('reader.mode', v)),
                options: [
                  (
                    value: 'PAGED',
                    label: ptiloL10n(context, '分页', 'Paged'),
                    icon: null,
                  ),
                  (
                    value: 'ADAPTIVE',
                    label: ptiloL10n(context, '自适应', 'Adaptive'),
                    icon: null,
                  ),
                ],
              ),
              const SizedBox(height: 6),
              PtiloConnectedPillGroup<String>(
                expand: false,
                selectedValue: direction,
                onSelected: (v) =>
                    unawaited(_store.setValue('reader.direction', v)),
                options: [
                  (
                    value: 'LTR',
                    label: ptiloL10n(context, '左开 LTR', 'LTR'),
                    icon: null,
                  ),
                  (
                    value: 'RTL',
                    label: ptiloL10n(context, '右开 RTL', 'RTL'),
                    icon: null,
                  ),
                ],
              ),
            ],
          ),
        ),
        VenireLivePreviewItem(
          id: 'novel_typo',
          label: ptiloL10n(context, '小说字号与行距', 'Novel Typography'),
          visible: true,
          editorBuilder: (_) => Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                '${ptiloL10n(context, '字号', 'Font Size')}: ${novelFont}sp',
                style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
              VenireSlider(
                value: novelFont.clamp(12, 28).toDouble(),
                min: 12,
                max: 28,
                divisions: 16,
                onChanged: (v) => unawaited(
                  _store.setValue('novelReader.fontSizeSp', v.round()),
                ),
              ),
              Text(
                '${ptiloL10n(context, '行距', 'Line Height')}: ${novelLine.toStringAsFixed(1)}x',
                style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
              VenireSlider(
                value: novelLine.clamp(1.2, 2.4),
                min: 1.2,
                max: 2.4,
                divisions: 12,
                onChanged: (v) => unawaited(
                  _store.setValue('novelReader.lineHeightMultiplier', v),
                ),
              ),
            ],
          ),
        ),
        VenireLivePreviewItem(
          id: 'auto_restore',
          label: t.ptilo.silently_restore_the_last_reading_progress_each_time,
          visible: autoRestore,
          interaction: VenireLivePreviewInteraction.toggle,
          onVisibleChanged: (v) =>
              unawaited(_store.setValue('novelReader.autoRestoreProgress', v)),
        ),
      ],
      stageBuilder: (_) => VenirePreviewStage(
        key: const ValueKey('reader_live_stage'),
        title: ptiloL10n(context, '多图与小说阅读舞台', 'Image & Novel Reader Stage'),
        subtitle: ptiloL10n(
          context,
          '点击阅读器引擎、翻页方向或右侧小说样张即可原地调节',
          'Tap reader engine, paging direction or the novel sample to adjust in place',
        ),
        icon: Icons.menu_book_rounded,
        stage: stageCanvas,
      ),
    );
  }
}
