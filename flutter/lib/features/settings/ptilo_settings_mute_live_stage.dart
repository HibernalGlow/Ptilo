import 'dart:async';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_entries.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

/// 收藏与屏蔽实时预览舞台：
/// 直接复用两张真实信息流卡片 [PtiloRealArtworkPreviewCard] 对比呈现正常作品与命中屏蔽标签的作品拦截效果。
class PtiloMuteLiveStage extends StatefulWidget {
  const PtiloMuteLiveStage({
    super.key,
    required this.controller,
    required this.settingsStore,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloMuteLiveStage> createState() => _PtiloMuteLiveStageState();
}

class _PtiloMuteLiveStageState extends State<PtiloMuteLiveStage> {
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
  void didUpdateWidget(PtiloMuteLiveStage oldWidget) {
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
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    final masterEnabled = _store.boolValue('browsing.enabled', true);
    final discoverCtx = _store.boolValue('browsing.discover', true);
    final mutedCount = widget.controller.mutedTags.length;
    final blockedPreviewTags = widget.controller.mutedTags.isNotEmpty
        ? widget.controller.mutedTags.toSet()
        : const {'R-18', 'AI'};
    final intercepted = masterEnabled && discoverCtx;

    void setBool(String key, bool v) => unawaited(_store.setValue(key, v));

    final stageCanvas = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Expanded(
              child: Center(
                child: SizedBox(
                  width: 146,
                  child: PtiloRealArtworkPreviewCard(
                    store: _store,
                    infoStyle: PtiloCardInfoStyle.overlay,
                    aspectMode: PtiloCardAspectMode.landscape,
                    artwork: ptiloSamplePreviewArtwork,
                    maxWidth: 146,
                    minWidth: 116,
                    height: 120,
                    centered: false,
                  ),
                ),
              ),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: Center(
                child: VenirePreviewTarget(
                  id: 'mute_master',
                  child: SizedBox(
                    width: 146,
                    child: Stack(
                      alignment: Alignment.center,
                      children: [
                        AnimatedOpacity(
                          opacity: intercepted ? 0.34 : 1.0,
                          duration: context
                              .venireMotionRole(VenireMotionRole.surfaceBento)
                              .duration,
                          child: PtiloRealArtworkPreviewCard(
                            store: _store,
                            infoStyle: PtiloCardInfoStyle.overlay,
                            aspectMode: PtiloCardAspectMode.landscape,
                            artwork: ptiloSamplePreviewArtworkAlt,
                            blockedTags: blockedPreviewTags,
                            bookmarked: false,
                            maxWidth: 146,
                            minWidth: 116,
                            height: 120,
                            centered: false,
                          ),
                        ),
                        if (intercepted)
                          Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 10,
                              vertical: 5,
                            ),
                            decoration: BoxDecoration(
                              color: scheme.errorContainer,
                              borderRadius: BorderRadius.circular(999),
                            ),
                            child: Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                Icon(
                                  Icons.visibility_off_rounded,
                                  size: 13,
                                  color: scheme.onErrorContainer,
                                ),
                                const SizedBox(width: 4),
                                Text(
                                  ptiloL10n(context, '已拦截', 'Muted'),
                                  style: tt.labelSmall?.copyWith(
                                    color: scheme.onErrorContainer,
                                    fontWeight: FontWeight.w800,
                                  ),
                                ),
                              ],
                            ),
                          ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ],
        ),
        const SizedBox(height: 8),
        VenirePreviewTarget(
          id: 'mute_contexts',
          child: Container(
            padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
            decoration: ShapeDecoration(
              color: scheme.surfaceContainerLow,
              shape: RoundedSuperellipseBorder(
                borderRadius: BorderRadius.circular(14),
                side: BorderSide(
                  color: scheme.outlineVariant.withValues(alpha: 0.4),
                ),
              ),
            ),
            child: Row(
              children: [
                Icon(
                  Icons.label_off_outlined,
                  size: 13,
                  color: scheme.error,
                ),
                const SizedBox(width: 6),
                Expanded(
                  child: Text(
                    blockedPreviewTags.take(3).map((t) => '#$t').join(' '),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: tt.labelSmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
                PtiloMiniBadgePill(
                  text: ptiloL10n(
                    context,
                    '$mutedCount 条屏蔽',
                    '$mutedCount muted',
                  ),
                  bg: scheme.errorContainer,
                  fg: scheme.onErrorContainer,
                ),
              ],
            ),
          ),
        ),
      ],
    );

    return VenireSettingsLivePreview(
      // 宽屏用引线完整标注，窄屏自动切换为编号列表。
      overflow: VenireLivePreviewOverflow.callout,
      key: const ValueKey('mute_live_preview'),
      strings: VenireLivePreviewStrings(
        show: ptiloL10n(context, '启用', 'Enable'),
        hidden: ptiloL10n(context, '关闭', 'Off'),
        close: ptiloL10n(context, '关闭', 'Close'),
      ),
      items: [
        VenireLivePreviewItem(
          id: 'mute_master',
          label: ptiloL10n(context, '浏览上下文屏蔽规则', 'Context Mute Rules'),
          importance: 3,
          bentoWeight: 2.1,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                PtiloExpressiveToggleChip(
                  key: const ValueKey('mute_ctx_master_enabled'),
                  label: ptiloL10n(context, '总开关', 'Master'),
                  selected: masterEnabled,
                  leading: VenireAutoGlyphIcon.fromIconData(
                    Icons.block_rounded,
                    size: 12,
                    color: masterEnabled
                        ? scheme.primary
                        : scheme.onSurfaceVariant,
                  ),
                  onTap: () => setBool('browsing.enabled', !masterEnabled),
                ),
                for (final (ctxKey, ctxLabel, ctxDefault) in const [
                  ('discover', '发现与推荐', true),
                  ('following', '关注动态', true),
                  ('search', '搜索结果', true),
                  ('localRanking', '排行榜', true),
                  ('quickReview', '快速回顾', true),
                  ('related', '相关作品', true),
                  ('artistWorks', '画师作品', false),
                  ('library', '收藏库', false),
                ])
                  PtiloExpressiveToggleChip(
                    key: ValueKey('mute_ctx_$ctxKey'),
                    label: ctxLabel,
                    selected: _store.boolValue('browsing.$ctxKey', ctxDefault),
                    onTap: () => setBool(
                      'browsing.$ctxKey',
                      !_store.boolValue('browsing.$ctxKey', ctxDefault),
                    ),
                  ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'mute_contexts',
          label: ptiloL10n(context, '快速预设标签', 'Quick Mute Presets'),
          importance: 3,
          bentoWeight: 2.15,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                for (final tag in const [
                  'R-18',
                  'R-18G',
                  'AI',
                  '腐',
                  '猎奇',
                  'BL',
                  '百合',
                ])
                  PtiloExpressiveToggleChip(
                    selected: widget.controller.mutedTags.contains(tag),
                    activeColor: tag == 'AI' ? scheme.tertiary : scheme.error,
                    leading: PtiloMiniBadgePill(
                      text: tag,
                      bg: tag == 'AI'
                          ? scheme.tertiaryContainer
                          : scheme.errorContainer,
                      fg: tag == 'AI'
                          ? scheme.onTertiaryContainer
                          : scheme.onErrorContainer,
                    ),
                    onTap: () {
                      final sel = !widget.controller.mutedTags.contains(tag);
                      if (sel) {
                        unawaited(widget.controller.addMuteTag(tag));
                      } else {
                        unawaited(widget.controller.removeMuteTag(tag));
                      }
                    },
                  ),
              ],
            ),
          ),
        ),
      ],
      stageBuilder: (_) => VenirePreviewStage(
        key: const ValueKey('mute_live_stage'),
        title: ptiloL10n(context, '屏蔽与过滤实时舞台', 'Mute & Filter Live Stage'),
        subtitle: ptiloL10n(
          context,
          '点击过滤开关或预设标签胶囊即时预览拦截效果；其余场景在侧边引线中',
          'Tap filter status or tag presets to preview muting; extra contexts sit in callouts',
        ),
        icon: Icons.block_rounded,
        stage: stageCanvas,
      ),
    );
  }
}
