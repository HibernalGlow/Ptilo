import 'dart:async';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

/// 翻译与 AI 实时预览舞台：
/// 直接复用真实信息流作品卡 [PtiloRealArtworkPreviewCard] 呈现端侧双语译文效果；
/// 点击云端引擎、双语译文作品卡或端侧模型镜像胶囊即可原地切换，长按展开详细说明。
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
  void didUpdateWidget(PtiloAiTranslateLiveStage oldWidget) {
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

  @override
  Widget build(BuildContext context) {
    final cloudEngine = _store.stringValue(
      'aiTranslate.cloudEngine',
      'GOOGLE_FREE',
    );
    final modelMirror = _store.stringValue('aiTranslate.modelMirror', 'DIRECT');
    final excludeAi = _store.boolValue('aiTranslate.hideAiWorks', false);
    final transEnabled = widget.controller.translationEnabled;
    final transStyle = widget.controller.translationStyle;

    final sampleText = !transEnabled
        ? '星降る夜の美術館'
        : switch (transStyle) {
            PtiloTranslationDisplayStyle.directReplace => '星辰坠落之夜的美术馆',
            _ => '星降る夜の美術館 · 星辰坠落之夜的美术馆',
          };

    final translatedPreviewArtwork = PtiloArtworkItem(
      id: 'preview_ai_translate',
      title: sampleText,
      translatedTitle: '星辰坠落之夜的美术馆',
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
                label: cloudEngine == 'OPENAI_COMPAT'
                    ? 'OpenAI Compat'
                    : 'Google Web',
                icon: Icons.translate_rounded,
                emphasized: true,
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
            metaBadge: transEnabled
                ? transStyle.label
                : ptiloL10n(context, '原文', 'Original'),
            maxWidth: 276,
            height: 146,
          ),
        ),
      ],
    );

    return VenireSettingsLivePreview(
      // 宽屏用彩色引线完整标注，窄屏自动切换为同色编号；真开关与切换项原位直操。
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
          label: ptiloL10n(context, '云端翻译引擎', 'Cloud Translation Engine'),
          importance: 3,
          bentoWeight: 1.65,
          visible: true,
          editorBuilder: (editorCtx) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                PtiloConnectedPillGroup<String>(
                  expand: false,
                  selectedValue: cloudEngine,
                  onSelected: (v) =>
                      unawaited(_store.setValue('aiTranslate.cloudEngine', v)),
                  options: [
                    (
                      value: 'GOOGLE_FREE',
                      label: ptiloL10n(context, 'Google 免密钥', 'Google Web'),
                      icon: null,
                    ),
                    (
                      value: 'OPENAI_COMPAT',
                      label: ptiloL10n(context, 'OpenAI 兼容', 'OpenAI Compat'),
                      icon: null,
                    ),
                  ],
                ),
                FilledButton.tonal(
                  style: FilledButton.styleFrom(
                    visualDensity: VisualDensity.compact,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 6,
                    ),
                  ),
                  onPressed: () {
                    VenireToast.show(
                      editorCtx,
                      ptiloL10n(
                        editorCtx,
                        '翻译引擎探测正常 ($cloudEngine)',
                        'Translation probe OK ($cloudEngine)',
                      ),
                      tone: VenireTone.success,
                    );
                  },
                  child: Text(ptiloL10n(context, '测试', 'Test')),
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'bilingual_style',
          label: t.ptilo.enable_lightweight_on_device_translation,
          importance: 3,
          bentoWeight: 2.15,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                PtiloExpressiveToggleChip(
                  label: ptiloL10n(context, '端侧翻译', 'On-Device'),
                  icon: Icons.translate_rounded,
                  selected: transEnabled,
                  onTap: () {
                    final next = !transEnabled;
                    widget.controller.toggleTranslationEnabled(next);
                    unawaited(_store.setValue('aiTranslate.enabled', next));
                  },
                ),
                PtiloExpressiveToggleChip(
                  label: t.ptilo.filter_ai_generated_artworks_in_place,
                  icon: Icons.auto_awesome_outlined,
                  selected: excludeAi,
                  onTap: () => unawaited(
                    _store.setValue('aiTranslate.hideAiWorks', !excludeAi),
                  ),
                ),
                PtiloConnectedPillGroup<PtiloTranslationDisplayStyle>(
                  expand: false,
                  selectedValue: transStyle,
                  onSelected: (style) {
                    widget.controller.setTranslationStyle(style);
                    unawaited(
                      _store.setValue('aiTranslate.displayStyle', style.name),
                    );
                  },
                  options: [
                    for (final style in PtiloTranslationDisplayStyle.values)
                      (value: style, label: style.label, icon: null),
                  ],
                ),
              ],
            ),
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
      ],
      stageBuilder: (_) => VenirePreviewStage(
        key: const ValueKey('ai_translate_live_stage'),
        title: ptiloL10n(context, '翻译与 AI 实时舞台', 'Translation & AI Live Stage'),
        subtitle: ptiloL10n(
          context,
          '点击云端引擎、双语译文卡片或镜像线路即可原地切换',
          'Tap cloud engine, bilingual preview card or mirror chip to adjust in place',
        ),
        icon: Icons.auto_awesome_outlined,
        stage: stageCanvas,
      ),
    );
  }
}
