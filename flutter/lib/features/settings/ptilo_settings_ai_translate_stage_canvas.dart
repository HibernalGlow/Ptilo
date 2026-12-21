import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/detail/translation/ptilo_detail_translation_scope.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

/// 翻译与 AI 实时舞台画布（真实组件直连锚点）。
///
/// 每个 [VenirePreviewTarget] 直接挂载在作品卡/引擎条/模型清单对应的真实区域上，
/// 不再使用顶部状态胶囊行替代连线锚点。
class PtiloAiTranslateStageCanvas extends StatelessWidget {
  const PtiloAiTranslateStageCanvas({
    super.key,
    required this.translation,
    required this.cloudEngine,
    required this.modelMirror,
    required this.excludeAi,
    required this.transEnabled,
    required this.dictChipLabel,
    required this.totalPresets,
    required this.updatesAvailable,
    required this.topColor,
    required this.bottomColor,
    required this.offlineModels,
  });

  final PtiloContentTranslationSettings translation;
  final String cloudEngine;
  final String modelMirror;
  final bool excludeAi;
  final bool transEnabled;
  final String dictChipLabel;
  final int totalPresets;
  final int updatesAvailable;
  final Color topColor;
  final Color bottomColor;
  final List<(String, String, String)> offlineModels;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final strings = ptiloContentStrings(context);

    final mirrorLabel = switch (modelMirror) {
      'GH_PROXY' => 'gh-proxy',
      'GHFAST' => 'ghfast',
      _ => ptiloL10n(context, '直连 GitHub', 'Direct GitHub'),
    };
    final routeSummary = switch (translation.effectiveDisplay) {
      PtiloTranslationDisplay.translatedOnly => strings.sampleTitle,
      PtiloTranslationDisplay.originalOnly => '星降る夜の美術館',
      _ => strings.sampleTitle,
    };
    final originalSub = switch (translation.effectiveDisplay) {
      PtiloTranslationDisplay.translatedAbove ||
      PtiloTranslationDisplay.translatedBelow => '星降る夜の美術館',
      _ => null,
    };
    final bilingualTop =
        translation.effectiveDisplay == PtiloTranslationDisplay.translatedAbove;
    final tags = transEnabled
        ? const ['星空', '美术馆', '译文']
        : const ['星空', '美術館', 'オリジナル'];

    return ConstrainedBox(
      constraints: const BoxConstraints(maxWidth: 320),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 8,
        children: [
          // 1) 真实引擎状态条（连接 cloud_engine）
          VenirePreviewTarget(
            id: 'cloud_engine',
            child: Container(
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
              decoration: BoxDecoration(
                color: scheme.surfaceContainerHigh,
                borderRadius: BorderRadius.circular(14),
                border: Border.all(
                  color: scheme.outlineVariant.withValues(alpha: 0.45),
                ),
              ),
              child: Row(
                children: [
                  Container(
                    width: 8,
                    height: 8,
                    decoration: BoxDecoration(
                      color: transEnabled
                          ? scheme.primary
                          : scheme.outlineVariant,
                      shape: BoxShape.circle,
                    ),
                  ),
                  const SizedBox(width: 7),
                  Icon(
                    Icons.translate_rounded,
                    size: 14,
                    color: scheme.primary,
                  ),
                  const SizedBox(width: 5),
                  Expanded(
                    child: Text(
                      cloudEngine,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: tt.labelSmall?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                  const SizedBox(width: 6),
                  Text(
                    translation.label(context),
                    style: tt.labelSmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                      fontSize: 10.5,
                    ),
                  ),
                ],
              ),
            ),
          ),

          // 2) 真实作品预览卡（内部按真实 UI 区域分别挂载 hide_ai / bilingual_style / tag_dictionary / translation_routes）
          Container(
            decoration: BoxDecoration(
              color: scheme.surfaceContainerLow,
              borderRadius: BorderRadius.circular(18),
              border: Border.all(
                color: scheme.outlineVariant.withValues(alpha: 0.45),
              ),
            ),
            clipBehavior: Clip.antiAlias,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                SizedBox(
                  height: 124,
                  child: Stack(
                    fit: StackFit.expand,
                    children: [
                      DecoratedBox(
                        decoration: BoxDecoration(
                          gradient: LinearGradient(
                            begin: Alignment.topLeft,
                            end: Alignment.bottomRight,
                            colors: [topColor, bottomColor],
                          ),
                        ),
                      ),
                      Positioned(
                        top: 8,
                        left: 8,
                        child: Wrap(
                          spacing: 5,
                          crossAxisAlignment: WrapCrossAlignment.center,
                          children: [
                            Container(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 7,
                                vertical: 3,
                              ),
                              decoration: BoxDecoration(
                                color: Colors.black.withValues(alpha: 0.56),
                                borderRadius: BorderRadius.circular(999),
                              ),
                              child: Text(
                                '2P',
                                style: tt.labelSmall?.copyWith(
                                  color: Colors.white,
                                  fontWeight: FontWeight.w800,
                                  fontSize: 10,
                                ),
                              ),
                            ),
                            VenirePreviewTarget(
                              id: 'hide_ai',
                              child: Container(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 7,
                                  vertical: 3,
                                ),
                                decoration: BoxDecoration(
                                  color: excludeAi
                                      ? scheme.errorContainer.withValues(
                                          alpha: 0.92,
                                        )
                                      : Colors.black.withValues(alpha: 0.56),
                                  borderRadius: BorderRadius.circular(999),
                                ),
                                child: Row(
                                  mainAxisSize: MainAxisSize.min,
                                  children: [
                                    Icon(
                                      excludeAi
                                          ? Icons.visibility_off_rounded
                                          : Icons.auto_awesome_rounded,
                                      size: 11,
                                      color: excludeAi
                                          ? scheme.onErrorContainer
                                          : Colors.white,
                                    ),
                                    const SizedBox(width: 3),
                                    Text(
                                      excludeAi
                                          ? ptiloL10n(context, 'AI 已过滤', 'No AI')
                                          : 'AI',
                                      style: tt.labelSmall?.copyWith(
                                        color: excludeAi
                                            ? scheme.onErrorContainer
                                            : Colors.white,
                                        fontWeight: FontWeight.w800,
                                        fontSize: 10,
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),

                Padding(
                  padding: const EdgeInsets.fromLTRB(10, 8, 10, 9),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    spacing: 6,
                    children: [
                      VenirePreviewTarget(
                        id: 'bilingual_style',
                        child: Padding(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 2,
                            vertical: 1,
                          ),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            spacing: 2,
                            children: [
                              if (originalSub != null && !bilingualTop)
                                Text(
                                  originalSub,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: tt.labelSmall?.copyWith(
                                    color: scheme.onSurfaceVariant,
                                    fontSize: 10.5,
                                  ),
                                ),
                              Text(
                                routeSummary,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: tt.titleSmall?.copyWith(
                                  fontWeight: FontWeight.w800,
                                  height: 1.2,
                                ),
                              ),
                              if (originalSub != null && bilingualTop)
                                Text(
                                  originalSub,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: tt.labelSmall?.copyWith(
                                    color: scheme.onSurfaceVariant,
                                    fontSize: 10.5,
                                  ),
                                ),
                            ],
                          ),
                        ),
                      ),

                      VenirePreviewTarget(
                        id: 'tag_dictionary',
                        child: Wrap(
                          spacing: 4,
                          runSpacing: 4,
                          crossAxisAlignment: WrapCrossAlignment.center,
                          children: [
                            for (final tag in tags)
                              Container(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 7,
                                  vertical: 2,
                                ),
                                decoration: BoxDecoration(
                                  color: scheme.secondaryContainer.withValues(
                                    alpha: 0.72,
                                  ),
                                  borderRadius: BorderRadius.circular(999),
                                ),
                                child: Text(
                                  '#$tag',
                                  style: tt.labelSmall?.copyWith(
                                    color: scheme.onSecondaryContainer,
                                    fontWeight: FontWeight.w600,
                                    fontSize: 10.5,
                                  ),
                                ),
                              ),
                            if (totalPresets > 0)
                              Text(
                                dictChipLabel,
                                style: tt.labelSmall?.copyWith(
                                  color: updatesAvailable > 0
                                      ? scheme.tertiary
                                      : scheme.onSurfaceVariant,
                                  fontWeight: FontWeight.w600,
                                  fontSize: 10,
                                ),
                              ),
                          ],
                        ),
                      ),

                      VenirePreviewTarget(
                        id: 'translation_routes',
                        child: Row(
                          children: [
                            VenireCreatorAvatar(
                              name: ptiloSamplePreviewArtwork.artistName,
                              size: 18,
                            ),
                            const SizedBox(width: 6),
                            Expanded(
                              child: Text(
                                '${ptiloSamplePreviewArtwork.artistName} · ${strings.routeOrder}',
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: tt.labelSmall?.copyWith(
                                  color: scheme.onSurfaceVariant,
                                  fontSize: 10.5,
                                ),
                              ),
                            ),
                            Icon(
                              Icons.favorite_rounded,
                              size: 12,
                              color: scheme.error,
                            ),
                            const SizedBox(width: 2),
                            Text(
                              '4.8K',
                              style: tt.labelSmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                                fontSize: 10,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),

          // 3) 真实 MediaAI 端侧模型与加速线路条
          Container(
            padding: const EdgeInsets.all(8),
            decoration: BoxDecoration(
              color: scheme.surfaceContainerLow,
              borderRadius: BorderRadius.circular(14),
              border: Border.all(
                color: scheme.outlineVariant.withValues(alpha: 0.45),
              ),
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              spacing: 6,
              children: [
                VenirePreviewTarget(
                  id: 'offline_models',
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    spacing: 4,
                    children: [
                      Row(
                        children: [
                          Icon(
                            Icons.memory_rounded,
                            size: 13,
                            color: scheme.primary,
                          ),
                          const SizedBox(width: 5),
                          Text(
                            ptiloL10n(
                              context,
                              'MediaAI 离线模型 6/8',
                              'MediaAI Models 6/8',
                            ),
                            style: tt.labelSmall?.copyWith(
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          const Spacer(),
                          Text(
                            '293.1 MB',
                            style: tt.labelSmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                              fontSize: 10,
                            ),
                          ),
                        ],
                      ),
                      Wrap(
                        spacing: 4,
                        runSpacing: 4,
                        children: [
                          for (final model in offlineModels)
                            Container(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 6,
                                vertical: 2,
                              ),
                              decoration: BoxDecoration(
                                color: scheme.surfaceContainerHigh,
                                borderRadius: BorderRadius.circular(8),
                              ),
                              child: Text(
                                model.$1,
                                style: tt.labelSmall?.copyWith(
                                  fontSize: 9.5,
                                  fontWeight: FontWeight.w600,
                                ),
                              ),
                            ),
                        ],
                      ),
                    ],
                  ),
                ),
                VenirePreviewTarget(
                  id: 'model_mirror',
                  child: Row(
                    children: [
                      Icon(
                        Icons.hub_outlined,
                        size: 13,
                        color: scheme.secondary,
                      ),
                      const SizedBox(width: 5),
                      Text(
                        ptiloL10n(context, '下载线路', 'Mirror'),
                        style: tt.labelSmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                          fontSize: 10.5,
                        ),
                      ),
                      const SizedBox(width: 6),
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 7,
                          vertical: 2,
                        ),
                        decoration: BoxDecoration(
                          color: scheme.secondaryContainer.withValues(
                            alpha: 0.72,
                          ),
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Text(
                          mirrorLabel,
                          style: tt.labelSmall?.copyWith(
                            color: scheme.onSecondaryContainer,
                            fontWeight: FontWeight.w700,
                            fontSize: 10,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
