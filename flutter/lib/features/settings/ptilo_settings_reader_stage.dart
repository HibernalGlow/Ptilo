import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/reader/ptilo_manga_reader_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 多图阅读试读台：
/// 把「默认查看器 / 阅读模式 / 翻页方向」三组设置放到一块可真实翻页的迷你阅读器里，
/// 点按左右半区即可按当前方向翻页，长条模式则改为纵向连读。
class PtiloReaderTestStage extends StatefulWidget {
  const PtiloReaderTestStage({super.key, required this.settingsStore});

  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloReaderTestStage> createState() => _PtiloReaderTestStageState();
}

class _PtiloReaderTestStageState extends State<PtiloReaderTestStage> {
  static const _pageCount = 4;
  int _page = 0;

  PtiloSettingsStore get _store => widget.settingsStore;

  void _flip(int delta) {
    setState(() => _page = (_page + delta).clamp(0, _pageCount - 1));
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final mode = resolvePtiloDefaultReaderMode(_store);
    final rtl = _store.boolValue('reader.rightToLeft', false);
    final viewer = _store.stringValue(
      'ptiloExtensions.defaultImageViewerMode',
      'COMIC_V3',
    );
    final isPaged = mode == 'paged';

    final viewerLabel = switch (viewer) {
      'NATIVE' => t.ptilo.stage_viewer_native,
      'AUTO_COMIC_FOR_MULTI_PAGE' => t.ptilo.stage_viewer_auto_v3,
      _ => t.ptilo.stage_viewer_comic_v3,
    };

    final stage = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 6,
          runSpacing: 6,
          crossAxisAlignment: WrapCrossAlignment.center,
          children: [
            VenireStageStatusChip(
              label: viewerLabel,
              icon: Icons.visibility_rounded,
              emphasized: true,
            ),
            VenireStageStatusChip(
              label: isPaged
                  ? t.ptilo.reader_stage_paged
                  : t.ptilo.reader_stage_adaptive,
              icon: isPaged
                  ? Icons.view_carousel_rounded
                  : Icons.view_agenda_rounded,
            ),
            VenireStageStatusChip(
              label: rtl ? t.ptilo.right_open_rtl : t.ptilo.left_open_ltr,
              icon: rtl
                  ? Icons.keyboard_double_arrow_left_rounded
                  : Icons.keyboard_double_arrow_right_rounded,
            ),
            Text(
              t.ptilo.reader_stage_page_of(ph1: _page + 1, ph2: _pageCount),
              style: tt.labelSmall?.copyWith(
                color: scheme.onSurfaceVariant,
                fontWeight: FontWeight.w700,
              ),
            ),
          ],
        ),
        const SizedBox(height: 10),
        SizedBox(
          height: 132,
          child: isPaged ? _buildPaged(context, rtl: rtl) : _buildStrip(),
        ),
      ],
    );

    final controls = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          t.ptilo.stage_multi_image_mode,
          style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 6),
        Row(
          children: [
            VenireVisualOptionCard<String>(
              key: const ValueKey('reader_stage_mode_paged'),
              value: 'paged',
              selectedValue: mode,
              label: t.ptilo.paged_browsing,
              onSelected: (v) => _store.setValue('reader.mode', v),
              preview: (ctx) => const _PagedModePreview(),
            ),
            const SizedBox(width: 8),
            VenireVisualOptionCard<String>(
              key: const ValueKey('reader_stage_mode_adaptive'),
              value: 'adaptive',
              selectedValue: mode,
              label: t.ptilo.adaptive_long_strip,
              onSelected: (v) => _store.setValue('reader.mode', v),
              preview: (ctx) => const _StripModePreview(),
            ),
          ],
        ),
        const SizedBox(height: 12),
        Text(
          t.ptilo.stage_reading_direction,
          style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 6),
        Row(
          children: [
            VenireVisualOptionCard<bool>(
              key: const ValueKey('reader_stage_dir_ltr'),
              value: false,
              selectedValue: rtl,
              label: t.ptilo.left_open_ltr,
              onSelected: (v) => _store.setValue('reader.rightToLeft', v),
              preview: (ctx) => const _DirectionPreview(rtl: false),
            ),
            const SizedBox(width: 8),
            VenireVisualOptionCard<bool>(
              key: const ValueKey('reader_stage_dir_rtl'),
              value: true,
              selectedValue: rtl,
              label: t.ptilo.right_open_rtl,
              onSelected: (v) => _store.setValue('reader.rightToLeft', v),
              preview: (ctx) => const _DirectionPreview(rtl: true),
            ),
          ],
        ),
      ],
    );

    return VenirePreviewStage(
      key: const ValueKey('reader_test_stage'),
      title: t.ptilo.reader_stage_title,
      subtitle: t.ptilo.reader_stage_subtitle,
      icon: Icons.menu_book_rounded,
      stage: stage,
      controls: controls,
      actions: [
        TextButton.icon(
          key: const ValueKey('reader_stage_reset'),
          onPressed: () => setState(() => _page = 0),
          icon: const GlyphIcon(AppGlyphs.reset, size: 16),
          label: Text(t.ptilo.stage_reset),
        ),
      ],
    );
  }

  Widget _buildPaged(BuildContext context, {required bool rtl}) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    // RTL：点左侧 = 下一页；LTR：点右侧 = 下一页。
    final leftDelta = rtl ? 1 : -1;
    final rightDelta = rtl ? -1 : 1;

    Widget half({
      required int delta,
      required Alignment alignment,
      required String hint,
      required IconData icon,
      required Key tapKey,
    }) {
      return Expanded(
        child: Semantics(
          button: true,
          label: hint,
          child: InkWell(
            key: tapKey,
            borderRadius: BorderRadius.circular(14),
            onTap: () => _flip(delta),
            child: Align(
              alignment: alignment,
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 8),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    VenireAutoGlyphIcon.fromIconData(icon, size: 18, color: scheme.onSurfaceVariant),
                    const SizedBox(height: 2),
                    Text(
                      hint,
                      style: tt.labelSmall?.copyWith(
                        fontSize: 10,
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
      );
    }

    return Row(
      children: [
        half(
          delta: leftDelta,
          alignment: Alignment.centerLeft,
          hint: t.ptilo.reader_stage_tap_left,
          icon: Icons.chevron_left_rounded,
          tapKey: const ValueKey('reader_stage_tap_left'),
        ),
        AnimatedSwitcher(
          duration: VenireMotion.defaultEffects,
          child: VenireStageArtworkTile(
            key: ValueKey('reader_stage_page_$_page'),
            seed: _page,
            width: 96,
            height: 132,
            radius: 16,
            overlay: Align(
              alignment: Alignment.bottomCenter,
              child: Padding(
                padding: const EdgeInsets.only(bottom: 8),
                child: Text(
                  '${_page + 1}',
                  style: tt.titleMedium?.copyWith(
                    color: Colors.white,
                    fontWeight: FontWeight.w900,
                  ),
                ),
              ),
            ),
          ),
        ),
        half(
          delta: rightDelta,
          alignment: Alignment.centerRight,
          hint: t.ptilo.reader_stage_tap_right,
          icon: Icons.chevron_right_rounded,
          tapKey: const ValueKey('reader_stage_tap_right'),
        ),
      ],
    );
  }

  Widget _buildStrip() {
    return ListView.separated(
      key: const ValueKey('reader_stage_strip'),
      itemCount: _pageCount,
      separatorBuilder: (_, _) => const SizedBox(height: 6),
      itemBuilder: (context, index) => VenireStageArtworkTile(
        seed: index,
        height: 54,
        radius: 12,
        overlay: Align(
          alignment: Alignment.center,
          child: Text(
            '${index + 1}',
            style: Theme.of(context).textTheme.labelLarge?.copyWith(
              color: Colors.white,
              fontWeight: FontWeight.w900,
            ),
          ),
        ),
      ),
    );
  }
}

class _PagedModePreview extends StatelessWidget {
  const _PagedModePreview();

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Row(
      children: [
        Expanded(
          child: Container(
            decoration: BoxDecoration(
              color: scheme.surfaceContainerHighest,
              borderRadius: BorderRadius.circular(5),
            ),
          ),
        ),
        const SizedBox(width: 4),
        Container(
          width: 20,
          decoration: BoxDecoration(
            color: scheme.primary,
            borderRadius: BorderRadius.circular(5),
          ),
        ),
        const SizedBox(width: 4),
        Expanded(
          child: Container(
            decoration: BoxDecoration(
              color: scheme.surfaceContainerHighest,
              borderRadius: BorderRadius.circular(5),
            ),
          ),
        ),
      ],
    );
  }
}

class _StripModePreview extends StatelessWidget {
  const _StripModePreview();

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Column(
      children: [
        for (var i = 0; i < 3; i++) ...[
          if (i > 0) const SizedBox(height: 3),
          Expanded(
            child: Container(
              width: double.infinity,
              decoration: BoxDecoration(
                color: i == 0
                    ? scheme.primary
                    : scheme.surfaceContainerHighest,
                borderRadius: BorderRadius.circular(4),
              ),
            ),
          ),
        ],
      ],
    );
  }
}

class _DirectionPreview extends StatelessWidget {
  const _DirectionPreview({required this.rtl});

  final bool rtl;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final arrow = rtl
        ? Icons.keyboard_double_arrow_left_rounded
        : Icons.keyboard_double_arrow_right_rounded;
    return Row(
      mainAxisAlignment: MainAxisAlignment.center,
      children: [
        Container(
          width: 16,
          decoration: BoxDecoration(
            color: scheme.primary,
            borderRadius: BorderRadius.circular(4),
          ),
        ),
        const SizedBox(width: 6),
        VenireAutoGlyphIcon.fromIconData(arrow, size: 18, color: scheme.onSurfaceVariant),
        const SizedBox(width: 6),
        Container(
          width: 16,
          decoration: BoxDecoration(
            color: scheme.surfaceContainerHighest,
            borderRadius: BorderRadius.circular(4),
          ),
        ),
      ],
    );
  }
}

/// 小说排版实时预览：
/// 字号、行距滑块与正文预览同处一张卡内，改动直接作用于下方真实文本。
class PtiloNovelTypographyStage extends StatelessWidget {
  const PtiloNovelTypographyStage({super.key, required this.settingsStore});

  final PtiloSettingsStore settingsStore;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final fontSize = settingsStore.intValue('novelReader.fontSizeSp', 18);
    final lineHeight = settingsStore.doubleValue(
      'novelReader.lineHeightMultiplier',
      1.6,
    );
    final autoRestore = settingsStore.boolValue(
      'novelReader.autoRestoreProgress',
      true,
    );

    final stage = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            VenireStageStatusChip(
              label: '$fontSize sp',
              icon: Icons.format_size_rounded,
              emphasized: true,
            ),
            VenireStageStatusChip(
              label: '${lineHeight.toStringAsFixed(1)}×',
              icon: Icons.format_line_spacing_rounded,
            ),
            VenireStageStatusChip(
              label: autoRestore
                  ? t.ptilo.stage_auto_restore
                  : t.ptilo.stage_manual_restore,
              icon: Icons.bookmark_added_rounded,
            ),
          ],
        ),
        const SizedBox(height: 10),
        Text(
          t.ptilo.novel_stage_sample,
          style: TextStyle(
            fontSize: fontSize.toDouble(),
            height: lineHeight,
            color: scheme.onSurface,
          ),
        ),
      ],
    );

    final controls = Column(
      children: [
        PtiloLabeledSliderRow(
          sliderKey: const ValueKey('novel_stage_font_slider'),
          label: t.ptilo.stage_novel_font_size,
          valueText: '$fontSize sp',
          value: fontSize.toDouble(),
          min: 13,
          max: 28,
          divisions: 15,
          onChanged: (v) =>
              settingsStore.setValue('novelReader.fontSizeSp', v.round()),
        ),
        const SizedBox(height: 8),
        PtiloLabeledSliderRow(
          sliderKey: const ValueKey('novel_stage_line_height_slider'),
          label: t.ptilo.stage_novel_line_height,
          valueText: '${lineHeight.toStringAsFixed(1)}×',
          value: lineHeight,
          min: 1.2,
          max: 2.4,
          divisions: 12,
          onChanged: (v) => settingsStore.setValue(
            'novelReader.lineHeightMultiplier',
            double.parse(v.toStringAsFixed(1)),
          ),
        ),
      ],
    );

    return VenirePreviewStage(
      key: const ValueKey('novel_typography_stage'),
      title: t.ptilo.novel_stage_title,
      subtitle: t.ptilo.novel_stage_subtitle,
      icon: Icons.article_rounded,
      stage: stage,
      controls: controls,
      showTestHint: false,
    );
  }
}
