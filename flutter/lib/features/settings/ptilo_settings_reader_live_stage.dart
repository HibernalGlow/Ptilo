import 'dart:async';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

/// 阅读器实时预览舞台：
/// 直接复用真实作品卡片 [PtiloRealArtworkPreviewCard] 展示多图阅读方向，并列呈现真实小说排版样张。
class PtiloReaderLiveStage extends StatefulWidget {
  const PtiloReaderLiveStage({
    super.key,
    required this.settingsStore,
    this.panels = const [],
  });

  final PtiloSettingsStore settingsStore;
  final List<VenireLivePreviewItem> panels;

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

    final viewerLabel = switch (defaultViewer) {
      'NATIVE' => t.ptilo.stage_viewer_native,
      'AUTO_COMIC_FOR_MULTI_PAGE' => t.ptilo.stage_viewer_auto_v3,
      _ => t.ptilo.stage_viewer_comic_v3,
    };

    final stageCanvas = Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Expanded(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              VenirePreviewTarget(
                id: 'default_viewer',
                child: Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 8,
                    vertical: 4,
                  ),
                  margin: const EdgeInsets.only(bottom: 6),
                  decoration: BoxDecoration(
                    color: scheme.primaryContainer.withValues(alpha: 0.72),
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Icon(
                        Icons.auto_stories_rounded,
                        size: 12,
                        color: scheme.onPrimaryContainer,
                      ),
                      const SizedBox(width: 4),
                      Expanded(
                        child: Text(
                          viewerLabel,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: tt.labelSmall?.copyWith(
                            fontSize: 10,
                            fontWeight: FontWeight.w800,
                            color: scheme.onPrimaryContainer,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
              VenirePreviewTarget(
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
                            height: 132,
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
                            height: 132,
                            centered: false,
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 5),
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
            ],
          ),
        ),
        const SizedBox(width: 10),
        Expanded(
          child: Container(
            height: 184,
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
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Expanded(
                  child: VenirePreviewTarget(
                    id: 'novel_typo',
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
                const SizedBox(height: 6),
                VenirePreviewTarget(
                  id: 'auto_restore',
                  child: Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 8,
                      vertical: 4,
                    ),
                    decoration: BoxDecoration(
                      color: autoRestore
                          ? scheme.tertiaryContainer.withValues(alpha: 0.65)
                          : scheme.surfaceContainerHighest,
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Row(
                      children: [
                        Icon(
                          Icons.history_rounded,
                          size: 11,
                          color: autoRestore
                              ? scheme.onTertiaryContainer
                              : scheme.onSurfaceVariant,
                        ),
                        const SizedBox(width: 4),
                        Expanded(
                          child: Text(
                            autoRestore
                                ? ptiloL10n(
                                    context,
                                    '续读 · 42%',
                                    'Resume · 42%',
                                  )
                                : ptiloL10n(
                                    context,
                                    '不恢复进度',
                                    'No restore',
                                  ),
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: tt.labelSmall?.copyWith(
                              fontSize: 9.5,
                              fontWeight: FontWeight.w700,
                              color: autoRestore
                                  ? scheme.onTertiaryContainer
                                  : scheme.onSurfaceVariant,
                            ),
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ],
            ),
          ),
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
          importance: 3,
          bentoWeight: 1.8,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                for (final item in [
                  ('NATIVE', t.ptilo.stage_viewer_native),
                  ('COMIC_V3', t.ptilo.stage_viewer_comic_v3),
                  ('AUTO_COMIC_FOR_MULTI_PAGE', t.ptilo.stage_viewer_auto_v3),
                ])
                  PtiloVisualOptionTile(
                    label: item.$2,
                    selected: defaultViewer == item.$1,
                    glyph: _MiniReaderEngineGlyph(
                      mode: item.$1,
                      selected: defaultViewer == item.$1,
                    ),
                    onTap: () => unawaited(
                      _store.setValue(
                        'ptiloExtensions.defaultImageViewerMode',
                        item.$1,
                      ),
                    ),
                  ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'comic_flow',
          label: ptiloL10n(context, '多图排版与翻页方向', 'Layout & Direction'),
          importance: 3,
          bentoWeight: 2.15,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                for (final m in [
                  ('PAGED', ptiloL10n(context, '分页', 'Paged')),
                  ('ADAPTIVE', ptiloL10n(context, '自适应', 'Adaptive')),
                ])
                  PtiloVisualOptionTile(
                    label: m.$2,
                    selected: viewerMode == m.$1,
                    accentColor: scheme.primary,
                    glyph: _MiniPageFlowGlyph(
                      paged: m.$1 == 'PAGED',
                      selected: viewerMode == m.$1,
                    ),
                    onTap: () => unawaited(_store.setValue('reader.mode', m.$1)),
                  ),
                for (final d in [
                  ('LTR', ptiloL10n(context, '左开 LTR', 'LTR')),
                  ('RTL', ptiloL10n(context, '右开 RTL', 'RTL')),
                ])
                  PtiloVisualOptionTile(
                    label: d.$2,
                    selected: direction == d.$1,
                    accentColor: scheme.secondary,
                    glyph: _MiniReadingDirGlyph(
                      rtl: d.$1 == 'RTL',
                      selected: direction == d.$1,
                    ),
                    onTap: () =>
                        unawaited(_store.setValue('reader.direction', d.$1)),
                  ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'novel_typo',
          label: ptiloL10n(context, '小说字号、行距与进度', 'Novel Typography & Progress'),
          importance: 3,
          bentoWeight: 2.2,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                PtiloExpressiveScrubPill(
                  label: ptiloL10n(context, '字号', 'Font Size'),
                  valueText: '${novelFont}sp',
                  value: novelFont.clamp(12, 28).toDouble(),
                  min: 12,
                  max: 28,
                  divisions: 16,
                  accentColor: scheme.primary,
                  leading: VenireAutoGlyphIcon.fromIconData(
                    Icons.format_size_rounded,
                    size: 14,
                    color: scheme.primary,
                  ),
                  onChanged: (v) => unawaited(
                    _store.setValue('novelReader.fontSizeSp', v.round()),
                  ),
                ),
                const SizedBox(height: 6),
                PtiloExpressiveScrubPill(
                  label: ptiloL10n(context, '行距', 'Line Height'),
                  valueText: '${novelLine.toStringAsFixed(1)}x',
                  value: novelLine.clamp(1.2, 2.4),
                  min: 1.2,
                  max: 2.4,
                  divisions: 12,
                  accentColor: scheme.secondary,
                  leading: VenireAutoGlyphIcon.fromIconData(
                    Icons.format_line_spacing_rounded,
                    size: 14,
                    color: scheme.secondary,
                  ),
                  onChanged: (v) => unawaited(
                    _store.setValue('novelReader.lineHeightMultiplier', v),
                  ),
                ),
                const SizedBox(height: 6),
                Align(
                  alignment: AlignmentDirectional.centerStart,
                  child: PtiloExpressiveToggleChip(
                    label: ptiloL10n(context, '静默恢复上次阅读进度', 'Auto-Restore Progress'),
                    icon: Icons.history_rounded,
                    selected: autoRestore,
                    accentColor: scheme.tertiary,
                    onTap: () => unawaited(
                      _store.setValue(
                        'novelReader.autoRestoreProgress',
                        !autoRestore,
                      ),
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
        ...widget.panels,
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

class _MiniReaderEngineGlyph extends StatelessWidget {
  const _MiniReaderEngineGlyph({required this.mode, required this.selected});

  final String mode;
  final bool selected;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final accent = selected ? scheme.primary : scheme.onSurfaceVariant;
    return Container(
      width: 22,
      height: 17,
      padding: const EdgeInsets.all(2),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerLowest,
        borderRadius: BorderRadius.circular(4),
        border: Border.all(
          color: selected ? accent : scheme.outlineVariant,
          width: selected ? 1.2 : 0.9,
        ),
      ),
      child: switch (mode) {
        'NATIVE' => Container(
            decoration: BoxDecoration(
              color: accent.withValues(alpha: selected ? 0.65 : 0.35),
              borderRadius: BorderRadius.circular(2),
            ),
          ),
        'COMIC_V3' => Row(
            children: [
              Expanded(
                child: Container(
                  decoration: BoxDecoration(
                    color: accent.withValues(alpha: selected ? 0.78 : 0.4),
                    borderRadius: BorderRadius.circular(1.5),
                  ),
                ),
              ),
              const SizedBox(width: 1.5),
              Expanded(
                child: Container(
                  decoration: BoxDecoration(
                    color: accent.withValues(alpha: selected ? 0.45 : 0.22),
                    borderRadius: BorderRadius.circular(1.5),
                  ),
                ),
              ),
            ],
          ),
        _ => Stack(
            children: [
              Positioned.fill(
                left: 3,
                top: 2,
                child: Container(
                  decoration: BoxDecoration(
                    color: accent.withValues(alpha: selected ? 0.35 : 0.18),
                    borderRadius: BorderRadius.circular(1.5),
                  ),
                ),
              ),
              Positioned.fill(
                right: 3,
                bottom: 2,
                child: Container(
                  decoration: BoxDecoration(
                    color: accent.withValues(alpha: selected ? 0.8 : 0.45),
                    borderRadius: BorderRadius.circular(1.5),
                  ),
                ),
              ),
            ],
          ),
      },
    );
  }
}

class _MiniPageFlowGlyph extends StatelessWidget {
  const _MiniPageFlowGlyph({required this.paged, required this.selected});

  final bool paged;
  final bool selected;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final accent = selected ? scheme.primary : scheme.onSurfaceVariant;
    return Container(
      width: 22,
      height: 17,
      padding: const EdgeInsets.all(2),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerLowest,
        borderRadius: BorderRadius.circular(4),
        border: Border.all(
          color: selected ? accent : scheme.outlineVariant,
          width: selected ? 1.2 : 0.9,
        ),
      ),
      child: paged
          ? Row(
              children: [
                Expanded(
                  child: Container(
                    decoration: BoxDecoration(
                      color: accent.withValues(alpha: selected ? 0.75 : 0.4),
                      borderRadius: BorderRadius.circular(1.5),
                    ),
                  ),
                ),
                const SizedBox(width: 1.5),
                Expanded(
                  child: Container(
                    decoration: BoxDecoration(
                      color: accent.withValues(alpha: selected ? 0.45 : 0.22),
                      borderRadius: BorderRadius.circular(1.5),
                    ),
                  ),
                ),
              ],
            )
          : Column(
              children: [
                Expanded(
                  child: Container(
                    decoration: BoxDecoration(
                      color: accent.withValues(alpha: selected ? 0.75 : 0.4),
                      borderRadius: BorderRadius.circular(1.5),
                    ),
                  ),
                ),
                const SizedBox(height: 1.5),
                Expanded(
                  child: Container(
                    decoration: BoxDecoration(
                      color: accent.withValues(alpha: selected ? 0.42 : 0.2),
                      borderRadius: BorderRadius.circular(1.5),
                    ),
                  ),
                ),
              ],
            ),
    );
  }
}

class _MiniReadingDirGlyph extends StatelessWidget {
  const _MiniReadingDirGlyph({required this.rtl, required this.selected});

  final bool rtl;
  final bool selected;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final accent = selected ? scheme.secondary : scheme.onSurfaceVariant;
    return Container(
      width: 20,
      height: 17,
      decoration: BoxDecoration(
        color: scheme.surfaceContainerLowest,
        borderRadius: BorderRadius.circular(4),
        border: Border.all(
          color: selected ? accent : scheme.outlineVariant,
          width: selected ? 1.2 : 0.9,
        ),
      ),
      alignment: Alignment.center,
      child: Icon(
        rtl ? Icons.west_rounded : Icons.east_rounded,
        size: 12,
        color: accent,
      ),
    );
  }
}
