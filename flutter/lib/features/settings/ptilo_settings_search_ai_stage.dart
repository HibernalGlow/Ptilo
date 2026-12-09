import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// Search V3 默认筛选与持久化策略引擎（供预览与真实搜索面板共享）。
class PtiloSearchPreviewItem {
  const PtiloSearchPreviewItem({
    required this.title,
    required this.bookmarks,
    required this.isAi,
    required this.isR18,
    required this.isLarge,
    required this.daysAgo,
  });

  final String title;
  final int bookmarks;
  final bool isAi;
  final bool isR18;
  final bool isLarge;
  final int daysAgo;
}

List<PtiloSearchPreviewItem> evaluatePtiloSearchPreviewFilter(
  List<PtiloSearchPreviewItem> items, {
  required String sortType,
  required String aiFilter,
  required String r18Filter,
  required String sizeFilter,
  required int minStars,
}) {
  final filtered = items.where((item) {
    if (item.bookmarks < minStars) return false;
    if (aiFilter == 'HIDE_AI' && item.isAi) return false;
    if (aiFilter == 'ONLY_AI' && !item.isAi) return false;
    if (r18Filter == 'ALL_AGES' && item.isR18) return false;
    if (r18Filter == 'R18_ONLY' && !item.isR18) return false;
    if (sizeFilter == 'LARGE' && !item.isLarge) return false;
    return true;
  }).toList();
  if (sortType == 'POPULAR_DESC') {
    filtered.sort((a, b) => b.bookmarks.compareTo(a.bookmarks));
  } else if (sortType == 'DATE_ASC') {
    filtered.sort((a, b) => b.daysAgo.compareTo(a.daysAgo));
  } else {
    filtered.sort((a, b) => a.daysAgo.compareTo(b.daysAgo));
  }
  return filtered;
}

/// Search V3 默认筛选与持久策略舞台（替代原 `search.*` 32 个残留 Kotlin 原始字段）。
class PtiloSearchV3DefaultsStage extends StatefulWidget {
  const PtiloSearchV3DefaultsStage({super.key, required this.settingsStore});

  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloSearchV3DefaultsStage> createState() =>
      _PtiloSearchV3DefaultsStageState();
}

class _PtiloSearchV3DefaultsStageState
    extends State<PtiloSearchV3DefaultsStage> {
  static const _samples = <PtiloSearchPreviewItem>[
    PtiloSearchPreviewItem(
      title: '白面鸮 · 晨雾',
      bookmarks: 4820,
      isAi: false,
      isR18: false,
      isLarge: true,
      daysAgo: 1,
    ),
    PtiloSearchPreviewItem(
      title: '赛博霓虹 (AI)',
      bookmarks: 1290,
      isAi: true,
      isR18: false,
      isLarge: true,
      daysAgo: 2,
    ),
    PtiloSearchPreviewItem(
      title: '午夜庭院 (R-18)',
      bookmarks: 6400,
      isAi: false,
      isR18: true,
      isLarge: false,
      daysAgo: 5,
    ),
    PtiloSearchPreviewItem(
      title: '海风草图',
      bookmarks: 320,
      isAi: false,
      isR18: false,
      isLarge: false,
      daysAgo: 0,
    ),
  ];

  String? _reopenSimulation;

  PtiloSettingsStore get _store => widget.settingsStore;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final sortType = _store.stringValue('search.searchSortType', 'DATE_DESC');
    final aiFilter = _store.stringValue('search.aiFilter', 'DO_NOT_FILTER');
    final r18Filter = _store.stringValue('search.r18Filter', 'ALL');
    final sizeFilter = _store.stringValue('search.searchSizeFilter', 'ALL');
    final minStars = _store.intValue('search.starIllustMinimum', 0);
    final aiPersist = _store.stringValue('search.aiModePersist', 'Global');
    final r18Persist = _store.stringValue('search.r18ModePersist', 'Global');
    final sortPersist = _store.stringValue('search.sortPersist', 'Global');
    final exitConfirm = _store.boolValue('search.searchExitConfirm', false);
    final hideObstruction = _store.boolValue(
      'search.hideSearchObstruction',
      false,
    );

    final matched = evaluatePtiloSearchPreviewFilter(
      _samples,
      sortType: sortType,
      aiFilter: aiFilter,
      r18Filter: r18Filter,
      sizeFilter: sizeFilter,
      minStars: minStars,
    );

    final stage = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            VenireStageStatusChip(
              label: ptiloL10n(
                context,
                '命中 ${matched.length}/${_samples.length}',
                'Matched ${matched.length}/${_samples.length}',
              ),
              icon: Icons.search_rounded,
              emphasized: true,
            ),
            VenireStageStatusChip(label: sortType, icon: Icons.sort_rounded),
            if (minStars > 0)
              VenireStageStatusChip(
                label: '★≥$minStars',
                icon: Icons.star_rounded,
              ),
          ],
        ),
        const SizedBox(height: 10),
        if (matched.isEmpty)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 16),
            child: Center(
              child: Text(
                ptiloL10n(context, '当前默认条件过滤了全部样例作品', 'All sample items filtered out'),
                style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
            ),
          )
        else
          Column(
            children: [
              for (final item in matched)
                Padding(
                  padding: const EdgeInsets.only(bottom: 6),
                  child: Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 7,
                    ),
                    decoration: BoxDecoration(
                      color: scheme.surfaceBright,
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: Row(
                      children: [
                        Expanded(
                          child: Text(
                            item.title,
                            style: tt.labelMedium?.copyWith(
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        ),
                        Text(
                          '★ ${item.bookmarks}',
                          style: tt.labelSmall?.copyWith(
                            color: scheme.primary,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
            ],
          ),
        if (_reopenSimulation != null) ...[
          const SizedBox(height: 6),
          Text(
            _reopenSimulation!,
            key: const ValueKey('search_stage_reopen_result'),
            style: tt.labelSmall?.copyWith(
              color: scheme.primary,
              fontWeight: FontWeight.w700,
            ),
          ),
        ],
      ],
    );

    final controls = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          ptiloL10n(context, '默认排序与 AI / R-18 过滤', 'Default Sort, AI & R-18 Filter'),
          style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 6),
        PtiloConnectedPillGroup<String>(
          keyPrefix: 'search_sort',
          selectedValue: sortType,
          onSelected: (v) => _store.setValue('search.searchSortType', v),
          options: [
            (
              value: 'DATE_DESC',
              label: ptiloL10n(context, '最新优先', 'Newest'),
              icon: null,
            ),
            (
              value: 'POPULAR_DESC',
              label: ptiloL10n(context, '热度优先', 'Popular'),
              icon: null,
            ),
            (
              value: 'DATE_ASC',
              label: ptiloL10n(context, '最早优先', 'Oldest'),
              icon: null,
            ),
          ],
        ),
        const SizedBox(height: 8),
        PtiloConnectedPillGroup<String>(
          keyPrefix: 'search_ai_filter',
          selectedValue: aiFilter,
          onSelected: (v) => _store.setValue('search.aiFilter', v),
          options: [
            (
              value: 'DO_NOT_FILTER',
              label: ptiloL10n(context, '不过滤 AI', 'All AI'),
              icon: null,
            ),
            (
              value: 'HIDE_AI',
              label: ptiloL10n(context, '隐藏 AI', 'Hide AI'),
              icon: null,
            ),
            (
              value: 'ONLY_AI',
              label: ptiloL10n(context, '仅看 AI', 'Only AI'),
              icon: null,
            ),
          ],
        ),
        const SizedBox(height: 8),
        PtiloConnectedPillGroup<String>(
          keyPrefix: 'search_r18_filter',
          selectedValue: r18Filter,
          onSelected: (v) => _store.setValue('search.r18Filter', v),
          options: [
            (
              value: 'ALL',
              label: ptiloL10n(context, '全部年龄', 'All'),
              icon: null,
            ),
            (
              value: 'ALL_AGES',
              label: ptiloL10n(context, '仅全年龄', 'Safe'),
              icon: null,
            ),
            (
              value: 'R18_ONLY',
              label: ptiloL10n(context, '仅 R-18', 'R-18 Only'),
              icon: null,
            ),
          ],
        ),
        const SizedBox(height: 8),
        PtiloLabeledSliderRow(
          sliderKey: const ValueKey('search_min_stars_slider'),
          label: ptiloL10n(context, '默认最低收藏阈值', 'Default Minimum Bookmarks'),
          valueText: minStars == 0 ? ptiloL10n(context, '不限', 'Any') : '$minStars+',
          value: minStars.toDouble(),
          min: 0,
          max: 5000,
          divisions: 10,
          onChanged: (v) =>
              _store.setValue('search.starIllustMinimum', v.round()),
        ),
        const SizedBox(height: 8),
        Text(
          ptiloL10n(context, '筛选记忆策略（Global / Session）', 'Filter Persistence Policy'),
          style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 6),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            VenireAnimatedPill(
              label:
                  '${ptiloL10n(context, 'AI 记忆', 'AI Persist')}: $aiPersist',
              selected: aiPersist == 'Global',
              onTap: () => _store.setValue(
                'search.aiModePersist',
                aiPersist == 'Global' ? 'Session' : 'Global',
              ),
            ),
            VenireAnimatedPill(
              label:
                  '${ptiloL10n(context, 'R18 记忆', 'R18 Persist')}: $r18Persist',
              selected: r18Persist == 'Global',
              onTap: () => _store.setValue(
                'search.r18ModePersist',
                r18Persist == 'Global' ? 'Session' : 'Global',
              ),
            ),
            VenireAnimatedPill(
              label:
                  '${ptiloL10n(context, '排序记忆', 'Sort Persist')}: $sortPersist',
              selected: sortPersist == 'Global',
              onTap: () => _store.setValue(
                'search.sortPersist',
                sortPersist == 'Global' ? 'Session' : 'Global',
              ),
            ),
            VenireAnimatedPill(
              label: ptiloL10n(context, '仅高清大图', 'Large Only'),
              selected: sizeFilter == 'LARGE',
              onTap: () => _store.setValue(
                'search.searchSizeFilter',
                sizeFilter == 'LARGE' ? 'ALL' : 'LARGE',
              ),
            ),
          ],
        ),
        const SizedBox(height: 8),
        PtiloSegmentedSwitchTile(
          index: 0,
          count: 2,
          icon: Icons.exit_to_app_rounded,
          title: ptiloL10n(context, '退出搜索页二次确认', 'Confirm Before Leaving Search'),
          value: exitConfirm,
          onChanged: (v) => _store.setValue('search.searchExitConfirm', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 1,
          count: 2,
          icon: Icons.visibility_off_outlined,
          title: ptiloL10n(context, '隐藏搜索栏遮挡提示', 'Hide Search Obstruction'),
          value: hideObstruction,
          onChanged: (v) =>
              _store.setValue('search.hideSearchObstruction', v),
        ),
      ],
    );

    return VenirePreviewStage(
      key: const ValueKey('search_v3_defaults_stage'),
      title: ptiloL10n(
        context,
        '搜索 V3 默认筛选与记忆策略沙盒',
        'Search V3 Default Filters & Persistence Sandbox',
      ),
      subtitle: ptiloL10n(
        context,
        '完整接管 SearchSettings · 实时验证排序、过滤与重开会话恢复',
        'Full SearchSettings UI · test sort, filter thresholds & session persistence live',
      ),
      icon: Icons.manage_search_rounded,
      stage: stage,
      controls: controls,
      actions: [
        FilledButton.tonalIcon(
          key: const ValueKey('search_stage_reopen_btn'),
          onPressed: () => setState(() {
            _reopenSimulation = ptiloL10n(
              context,
              '模拟重开搜索：保留 ${[if (aiPersist == 'Global') 'AI', if (r18Persist == 'Global') 'R18', if (sortPersist == 'Global') '排序'].join(' / ')}',
              'Simulated reopen: restored ${[if (aiPersist == 'Global') 'AI', if (r18Persist == 'Global') 'R18', if (sortPersist == 'Global') 'Sort'].join(' / ')}',
            );
          }),
          icon: const Icon(Icons.replay_rounded, size: 15),
          label: Text(ptiloL10n(context, '模拟重开搜索页', 'Simulate Re-open')),
        ),
      ],
    );
  }
}

/// AI 盾牌强度判定逻辑（与 `BrowsingSettings.kt` 对齐，供预览与信息流复用）。
bool shouldBlockPtiloAiSample({
  required bool deleteAiIllust,
  required int strength,
  required bool exemptFollowed,
  required bool aiTagAssist,
  required bool isOfficialAi,
  required bool hasAiTag,
  required bool isSuspectedAi,
  required bool isFollowedAuthor,
}) {
  if (exemptFollowed && isFollowedAuthor) return false;
  if (!deleteAiIllust && strength <= 0) return false;
  if (isOfficialAi) return true;
  if (strength >= 1 && aiTagAssist && hasAiTag) return true;
  if (strength >= 2 && isSuspectedAi) return true;
  return false;
}

/// AI 盾牌、预览画质与断点恢复策略舞台（替代原 `browsing.*` 30 个残留 Kotlin 原始字段）。
class PtiloAiShieldAndMediaStage extends StatelessWidget {
  const PtiloAiShieldAndMediaStage({super.key, required this.settingsStore});

  final PtiloSettingsStore settingsStore;

  static const _cases = <({
    String title,
    bool officialAi,
    bool aiTag,
    bool suspected,
    bool followed,
  })>[
    (title: '手绘原创', officialAi: false, aiTag: false, suspected: false, followed: false),
    (title: '官方 AI 标记', officialAi: true, aiTag: true, suspected: false, followed: false),
    (title: '已关注 AI 画师', officialAi: true, aiTag: true, suspected: false, followed: true),
    (title: '仅含 #NovelAI 标签', officialAi: false, aiTag: true, suspected: false, followed: false),
    (title: '疑似 AI 高频特征', officialAi: false, aiTag: false, suspected: true, followed: false),
  ];

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final deleteAi = settingsStore.boolValue('browsing.deleteAIIllust', false);
    final strength = settingsStore.intValue('browsing.aiBlockStrength', 0);
    final exemptFollowed = settingsStore.boolValue(
      'browsing.aiBlockExemptFollowedAuthors',
      true,
    );
    final aiTagAssist = settingsStore.boolValue(
      'browsing.aiTagAssistEnabled',
      true,
    );
    final largeThumb = settingsStore.boolValue(
      'browsing.showLargeThumbnailImage',
      false,
    );
    final origPreview = settingsStore.boolValue(
      'browsing.showOriginalPreviewImage',
      false,
    );
    final edgeHaptic = settingsStore.boolValue(
      'browsing.scrollEdgeHapticEnable',
      true,
    );
    final mainR18 = settingsStore.boolValue('browsing.mainViewR18', false);
    final resumeMode = settingsStore.stringValue(
      'browsing.feedProgressResumeMode',
      'AUTO',
    );

    var blockedCount = 0;
    final rows = <Widget>[];
    for (final c in _cases) {
      final blocked = shouldBlockPtiloAiSample(
        deleteAiIllust: deleteAi,
        strength: strength,
        exemptFollowed: exemptFollowed,
        aiTagAssist: aiTagAssist,
        isOfficialAi: c.officialAi,
        hasAiTag: c.aiTag,
        isSuspectedAi: c.suspected,
        isFollowedAuthor: c.followed,
      );
      if (blocked) blockedCount++;
      rows.add(
        Container(
          margin: const EdgeInsets.only(bottom: 5),
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
          decoration: BoxDecoration(
            color: blocked
                ? scheme.errorContainer.withValues(alpha: 0.45)
                : scheme.surfaceBright,
            borderRadius: BorderRadius.circular(10),
          ),
          child: Row(
            children: [
              Icon(
                blocked ? Icons.block_rounded : Icons.check_circle_outline_rounded,
                size: 14,
                color: blocked ? scheme.error : scheme.primary,
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  c.title,
                  style: tt.labelMedium?.copyWith(
                    decoration: blocked ? TextDecoration.lineThrough : null,
                  ),
                ),
              ),
              Text(
                blocked
                    ? ptiloL10n(context, '已拦截', 'Blocked')
                    : ptiloL10n(context, '放行', 'Pass'),
                style: tt.labelSmall?.copyWith(
                  color: blocked ? scheme.error : scheme.primary,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ],
          ),
        ),
      );
    }

    final stage = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            VenireStageStatusChip(
              label: ptiloL10n(
                context,
                '拦截 $blockedCount/${_cases.length}',
                'Blocked $blockedCount/${_cases.length}',
              ),
              icon: Icons.shield_rounded,
              emphasized: blockedCount > 0,
            ),
            VenireStageStatusChip(
              label: origPreview
                  ? ptiloL10n(context, '原图预览', 'Original Preview')
                  : (largeThumb
                        ? ptiloL10n(context, '高清缩略图', 'Large Thumb')
                        : ptiloL10n(context, '标准缩略图', 'Standard Thumb')),
              icon: Icons.hd_rounded,
            ),
            VenireStageStatusChip(
              label: 'Resume: $resumeMode',
              icon: Icons.bookmark_added_rounded,
            ),
          ],
        ),
        const SizedBox(height: 10),
        ...rows,
      ],
    );

    final controls = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        PtiloLabeledSliderRow(
          sliderKey: const ValueKey('ai_shield_strength_slider'),
          label: ptiloL10n(context, 'AI 屏蔽强度（0 关 · 1 标签辅助 · 2 严格）', 'AI Shield Strength'),
          valueText: 'Lv.$strength',
          value: strength.toDouble(),
          min: 0,
          max: 2,
          divisions: 2,
          onChanged: (v) {
            final next = v.round();
            settingsStore.setValues({
              'browsing.aiBlockStrength': next,
              'browsing.deleteAIIllust': next > 0,
            });
          },
        ),
        const SizedBox(height: 8),
        PtiloSegmentedSwitchTile(
          tileKey: const ValueKey('ai_shield_exempt_followed'),
          index: 0,
          count: 5,
          icon: Icons.verified_user_outlined,
          title: ptiloL10n(context, '豁免已关注画师的 AI 作品', 'Exempt Followed AI Artists'),
          value: exemptFollowed,
          onChanged: (v) =>
              settingsStore.setValue('browsing.aiBlockExemptFollowedAuthors', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 1,
          count: 5,
          icon: Icons.sell_outlined,
          title: ptiloL10n(context, '启用 AI 标签辅助识别', 'AI Tag Assist Recognition'),
          value: aiTagAssist,
          onChanged: (v) =>
              settingsStore.setValue('browsing.aiTagAssistEnabled', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 2,
          count: 5,
          icon: Icons.hd_outlined,
          title: ptiloL10n(context, '瀑布流加载高清大图缩略图', 'Large Thumbnail in Feeds'),
          value: largeThumb,
          onChanged: (v) =>
              settingsStore.setValue('browsing.showLargeThumbnailImage', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 3,
          count: 5,
          icon: Icons.high_quality_rounded,
          title: ptiloL10n(context, '详情页优先加载原图预览', 'Original Preview in Detail'),
          value: origPreview,
          onChanged: (v) =>
              settingsStore.setValue('browsing.showOriginalPreviewImage', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 4,
          count: 5,
          icon: Icons.vibration_rounded,
          title: ptiloL10n(context, '滚动边缘触觉反馈 · 主流展示 R-18', 'Edge Haptic & Main R-18'),
          value: edgeHaptic && mainR18,
          onChanged: (v) => settingsStore.setValues({
            'browsing.scrollEdgeHapticEnable': v,
            'browsing.mainViewR18': v,
          }),
        ),
        const SizedBox(height: 8),
        PtiloConnectedPillGroup<String>(
          keyPrefix: 'browse_resume_mode',
          selectedValue: resumeMode,
          onSelected: (v) =>
              settingsStore.setValue('browsing.feedProgressResumeMode', v),
          options: [
            (
              value: 'AUTO',
              label: ptiloL10n(context, '自动续读', 'Auto'),
              icon: null,
            ),
            (
              value: 'BANNER',
              label: ptiloL10n(context, '横幅提示', 'Banner'),
              icon: null,
            ),
            (
              value: 'MANUAL',
              label: ptiloL10n(context, '手动恢复', 'Manual'),
              icon: null,
            ),
          ],
        ),
      ],
    );

    return VenirePreviewStage(
      key: const ValueKey('ai_shield_media_stage'),
      title: ptiloL10n(
        context,
        'AI 过滤盾牌与画质 / 续读实验台',
        'AI Shield, Media Quality & Resume Testbench',
      ),
      subtitle: ptiloL10n(
        context,
        '滑动强度即可实时检验 5 种典型样本的拦截与豁免结果',
        'Adjust shield strength to inspect pass/block decisions across 5 test cases',
      ),
      icon: Icons.security_rounded,
      stage: stage,
      controls: controls,
      showTestHint: false,
    );
  }
}
