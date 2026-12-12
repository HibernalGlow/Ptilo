import 'dart:async';

import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 浏览行为沙盒：
/// 把「足迹 / 私密收藏 / 取消收藏 / 关注画师 / 插入相关推荐 / 已收藏过滤」等
/// 一长串堆叠开关改成一块可真实点击的迷你信息流：
/// - 点卡片 = 浏览作品，观察是否记录足迹；
/// - 点爱心 = 收藏/取消收藏，观察私密标记、画师关注与相关推荐插入；
/// - 切换场景（榜单/推荐流/搜索）= 观察「隐藏已收藏」是否生效。
class PtiloBrowseSandboxStage extends StatefulWidget {
  const PtiloBrowseSandboxStage({super.key, required this.settingsStore});

  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloBrowseSandboxStage> createState() =>
      _PtiloBrowseSandboxStageState();
}

class _PtiloBrowseSandboxStageState extends State<PtiloBrowseSandboxStage> {
  static const _cards = <({int seed, bool bookmarked})>[
    (seed: 0, bookmarked: false),
    (seed: 1, bookmarked: true),
    (seed: 2, bookmarked: false),
    (seed: 3, bookmarked: true),
  ];

  String _scene = 'recommend';
  final Set<int> _viewed = <int>{};
  final Set<int> _bookmarked = <int>{1, 3};
  final Set<int> _private = <int>{};
  final Set<int> _followed = <int>{};
  final Set<int> _related = <int>{};
  bool _blockedNotice = false;

  PtiloSettingsStore get _store => widget.settingsStore;

  void _onStoreChanged() {
    if (mounted) setState(() {});
  }

  @override
  void initState() {
    super.initState();
    _store.addListener(_onStoreChanged);
  }

  @override
  void didUpdateWidget(PtiloBrowseSandboxStage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!identical(oldWidget.settingsStore, widget.settingsStore)) {
      oldWidget.settingsStore.removeListener(_onStoreChanged);
      widget.settingsStore.addListener(_onStoreChanged);
    }
  }

  @override
  void dispose() {
    _store.removeListener(_onStoreChanged);
    super.dispose();
  }

  bool get _recordHistory => _store.boolValue('browsing.recordHistory', true);
  bool get _insertRelated =>
      _store.boolValue('browsing.insertRelatedOnBookmark', true);
  bool get _privateByDefault =>
      _store.boolValue('bookmark.privateByDefault', false);
  bool get _allowUnbookmark =>
      _store.boolValue('bookmark.allowUnbookmark', true);
  bool get _followOnBookmark =>
      _store.boolValue('bookmark.followArtistOnBookmark', false);
  bool get _privateFollow =>
      _store.boolValue('bookmark.privateFollowByDefault', false);

  bool get _filterForScene => switch (_scene) {
    'rank' => _store.boolValue('browsing.filterRankBookmarked', false),
    'search' => _store.boolValue('browsing.searchFilterBookmarked', false),
    _ => _store.boolValue('browsing.filterRecmdBookmarked', false),
  };

  void _toggleBookmark(int seed) {
    setState(() {
      _blockedNotice = false;
      if (_bookmarked.contains(seed)) {
        if (!_allowUnbookmark) {
          _blockedNotice = true;
          return;
        }
        _bookmarked.remove(seed);
        _private.remove(seed);
        _followed.remove(seed);
        _related.remove(seed);
        return;
      }
      _bookmarked.add(seed);
      if (_privateByDefault) _private.add(seed);
      if (_followOnBookmark) {
        _followed.add(seed);
        if (_privateFollow) _private.add(seed);
      }
      if (_insertRelated) _related.add(seed);
    });
  }

  void _view(int seed) {
    if (!_recordHistory) return;
    setState(() => _viewed.add(seed));
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    final hidden = _filterForScene
        ? _cards.where((c) => _bookmarked.contains(c.seed)).length
        : 0;
    final visible = _cards
        .where((c) => !(_filterForScene && _bookmarked.contains(c.seed)))
        .toList(growable: false);

    final stage = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            VenirePreviewTarget(
              id: 'footprint',
              child: VenireStageStatusChip(
                label: _recordHistory
                    ? t.ptilo.browse_stage_footprint
                    : t.ptilo.browse_stage_footprint_off,
                icon: Icons.history_rounded,
                emphasized: _recordHistory,
              ),
            ),
            VenirePreviewTarget(
              id: 'private',
              child: VenireStageStatusChip(
                label: _privateByDefault
                    ? t.ptilo.browse_stage_private
                    : t.ptilo.browse_stage_public,
                icon: _privateByDefault
                    ? Icons.lock_rounded
                    : Icons.public_rounded,
              ),
            ),
            VenirePreviewTarget(
              id: 'follow',
              child: VenireStageStatusChip(
                label: t.ptilo.browse_stage_followed,
                icon: Icons.person_add_alt_1_rounded,
              ),
            ),
            VenirePreviewTarget(
              id: 'related',
              child: VenireStageStatusChip(
                label: t.ptilo.browse_stage_related_inserted,
                icon: Icons.auto_awesome_rounded,
              ),
            ),
            VenirePreviewTarget(
              id: 'filter',
              child: VenireStageStatusChip(
                label: ptiloL10n(context, '隐藏已收藏', 'Hide bookmarked'),
                icon: Icons.filter_alt_rounded,
              ),
            ),
          ],
        ),
        const SizedBox(height: 6),
        if (visible.isEmpty)
          SizedBox(
            height: 80,
            child: Center(
              child: Text(
                t.ptilo.browse_stage_empty,
                style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
            ),
          )
        else
          VenirePreviewTarget(
            id: 'unbookmark',
            child: SizedBox(
            height: 92,
            child: ListView.separated(
              key: const ValueKey('browse_stage_list'),
              scrollDirection: Axis.horizontal,
              itemCount: visible.length,
              separatorBuilder: (_, _) => const SizedBox(width: 8),
              itemBuilder: (context, index) {
                final card = visible[index];
                return _SandboxCard(
                  key: ValueKey('browse_stage_card_${card.seed}'),
                  seed: card.seed,
                  bookmarked: _bookmarked.contains(card.seed),
                  private: _private.contains(card.seed),
                  followed: _followed.contains(card.seed),
                  viewed: _viewed.contains(card.seed),
                  relatedInserted: _related.contains(card.seed),
                  onView: () => _view(card.seed),
                  onToggleBookmark: () => _toggleBookmark(card.seed),
                );
              },
            ),
          ),
          ),
        if (_blockedNotice) ...[
          const SizedBox(height: 8),
          Row(
            children: [
              GlyphIcon(AppGlyphs.block, size: 14, color: scheme.error),
              const SizedBox(width: 6),
              Expanded(
                child: Text(
                  t.ptilo.browse_stage_unbookmark_blocked,
                  style: tt.labelSmall?.copyWith(color: scheme.error),
                ),
              ),
            ],
          ),
        ],
        if (hidden > 0) ...[
          const SizedBox(height: 8),
          Row(
            children: [
              GlyphIcon(AppGlyphs.sliders, fill: 1.0, size: 14, color: scheme.onSurfaceVariant),
              const SizedBox(width: 6),
              Expanded(
                child: Text(
                  t.ptilo.browse_stage_filtered_out(ph1: hidden),
                  style: tt.labelSmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              ),
            ],
          ),
        ],
      ],
    );

    final controls = Row(
      children: [
        Text(
          t.ptilo.browse_stage_context,
          style: tt.labelMedium?.copyWith(fontWeight: FontWeight.w800),
        ),
        const SizedBox(width: 8),
        Expanded(
          child: SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: PtiloConnectedPillGroup<String>(
              expand: false,
              selectedValue: _scene,
              onSelected: (v) => setState(() => _scene = v),
              options: [
                (
                  value: 'rank',
                  label: t.ptilo.browse_stage_ctx_rank,
                  icon: Icons.leaderboard_rounded,
                ),
                (
                  value: 'recommend',
                  label: t.ptilo.browse_stage_ctx_recommend,
                  icon: Icons.auto_awesome_rounded,
                ),
                (
                  value: 'search',
                  label: t.ptilo.browse_stage_ctx_search,
                  icon: Icons.search_rounded,
                ),
              ],
            ),
          ),
        ),
      ],
    );

    void set(String key, bool v) => unawaited(_store.setValue(key, v));
    final resumeFeed = _store.boolValue('browsing.rememberFeedProgress', true);
    final filterComment = _store.boolValue(
      'bookmark.filterComment',
      _store.boolValue('browsing.filterComment', false),
    );
    final noRefreshArtists = !_store.boolValue(
      'browsing.recommendedArtistsRefreshOnEnter',
      false,
    );
    final autoLoadMore = _store.boolValue(
      'browsing.autoLoadMoreRecommendations',
      false,
    );
    final filterRank = _store.boolValue('browsing.filterRankBookmarked', false);
    final filterRecmd = _store.boolValue('browsing.filterRecmdBookmarked', false);
    final filterSearch = _store.boolValue(
      'browsing.searchFilterBookmarked',
      false,
    );

    return VenireSettingsLivePreview(
      key: const ValueKey('browse_live_preview'),
      overflow: VenireLivePreviewOverflow.callout,
      strings: VenireLivePreviewStrings(
        show: ptiloL10n(context, '启用', 'Enable'),
        hidden: ptiloL10n(context, '已关闭', 'Off'),
        close: ptiloL10n(context, '关闭', 'Close'),
        tapToToggle: ptiloL10n(context, '点击开关', 'Tap to toggle'),
      ),
      items: [
        VenireLivePreviewItem(
          id: 'footprint',
          label: ptiloL10n(context, '足迹与收藏行为', 'History & Bookmarks'),
          importance: 3,
          bentoWeight: 2.15,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                PtiloExpressiveToggleChip(
                  label: t.ptilo.record_browse_footprint_history,
                  icon: Icons.history_rounded,
                  selected: _recordHistory,
                  accentColor: scheme.primary,
                  onTap: () => set('browsing.recordHistory', !_recordHistory),
                ),
                PtiloExpressiveToggleChip(
                  label: t.ptilo.bookmark_artworks_privately_by_default,
                  icon: Icons.lock_rounded,
                  selected: _privateByDefault,
                  accentColor: scheme.secondary,
                  onTap: () =>
                      set('bookmark.privateByDefault', !_privateByDefault),
                ),
                PtiloExpressiveToggleChip(
                  label: ptiloL10n(context, '允许取消收藏', 'Allow Unbookmark'),
                  icon: Icons.favorite_border_rounded,
                  selected: _allowUnbookmark,
                  accentColor: scheme.tertiary,
                  onTap: () =>
                      set('bookmark.allowUnbookmark', !_allowUnbookmark),
                ),
                PtiloExpressiveToggleChip(
                  label: ptiloL10n(context, '收藏插入相关推荐', 'Insert Related'),
                  icon: Icons.auto_awesome_rounded,
                  selected: _insertRelated,
                  accentColor: scheme.primary,
                  onTap: () => set(
                    'browsing.insertRelatedOnBookmark',
                    !_insertRelated,
                  ),
                ),
                PtiloExpressiveToggleChip(
                  label: ptiloL10n(context, '记住瀑布流进度', 'Remember Feed Progress'),
                  icon: Icons.bookmark_added_rounded,
                  selected: resumeFeed,
                  accentColor: scheme.secondary,
                  onTap: () => set('browsing.rememberFeedProgress', !resumeFeed),
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'follow',
          label: ptiloL10n(context, '画师关注与推荐流', 'Artist Follow & Feeds'),
          importance: 3,
          bentoWeight: 2.15,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                PtiloExpressiveToggleChip(
                  label: ptiloL10n(context, '自动关注画师', 'Auto Follow'),
                  icon: Icons.person_add_alt_1_rounded,
                  selected: _followOnBookmark,
                  accentColor: scheme.primary,
                  onTap: () => set(
                    'bookmark.followArtistOnBookmark',
                    !_followOnBookmark,
                  ),
                ),
                PtiloExpressiveToggleChip(
                  label: ptiloL10n(context, '默认私密关注', 'Private Follow'),
                  icon: Icons.lock_outline_rounded,
                  selected: _privateFollow,
                  accentColor: scheme.secondary,
                  onTap: () =>
                      set('bookmark.privateFollowByDefault', !_privateFollow),
                ),
                PtiloExpressiveToggleChip(
                  label: t.ptilo.recommend_artists_no_refresh,
                  icon: Icons.refresh_rounded,
                  selected: noRefreshArtists,
                  accentColor: scheme.tertiary,
                  onTap: () => set(
                    'browsing.recommendedArtistsRefreshOnEnter',
                    noRefreshArtists,
                  ),
                ),
                PtiloExpressiveToggleChip(
                  label: t.ptilo.recommend_auto_more,
                  icon: Icons.expand_more_rounded,
                  selected: autoLoadMore,
                  accentColor: scheme.primary,
                  onTap: () => set(
                    'browsing.autoLoadMoreRecommendations',
                    !autoLoadMore,
                  ),
                ),
              ],
            ),
          ),
        ),
        VenireLivePreviewItem(
          id: 'filter',
          label: ptiloL10n(context, '已收藏过滤与评论净化', 'Bookmarked & Comment Filter'),
          importance: 3,
          bentoWeight: 2.15,
          visible: true,
          editorBuilder: (_) => Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                PtiloExpressiveToggleChip(
                  label: ptiloL10n(context, '榜单隐藏已收藏', 'Hide in Rankings'),
                  icon: Icons.filter_alt_rounded,
                  selected: filterRank,
                  accentColor: scheme.primary,
                  onTap: () =>
                      set('browsing.filterRankBookmarked', !filterRank),
                ),
                PtiloExpressiveToggleChip(
                  label: ptiloL10n(context, '推荐隐藏已收藏', 'Hide in Recmd'),
                  icon: Icons.filter_alt_rounded,
                  selected: filterRecmd,
                  accentColor: scheme.secondary,
                  onTap: () =>
                      set('browsing.filterRecmdBookmarked', !filterRecmd),
                ),
                PtiloExpressiveToggleChip(
                  label: ptiloL10n(context, '搜索隐藏已收藏', 'Hide in Search'),
                  icon: Icons.search_off_rounded,
                  selected: filterSearch,
                  accentColor: scheme.tertiary,
                  onTap: () =>
                      set('browsing.searchFilterBookmarked', !filterSearch),
                ),
                PtiloExpressiveToggleChip(
                  label: ptiloL10n(context, '过滤垃圾评论', 'Filter Spam Comments'),
                  icon: Icons.forum_rounded,
                  selected: filterComment,
                  accentColor: scheme.primary,
                  onTap: () => set('bookmark.filterComment', !filterComment),
                ),
              ],
            ),
          ),
        ),
      ],
      stageBuilder: (_) => _buildStageCard(stage, controls),
    );
  }

  Widget _buildStageCard(Widget stage, Widget controls) {
    return VenirePreviewStage(
      key: const ValueKey('browse_sandbox_stage'),
      title: t.ptilo.browse_stage_title,
      subtitle: t.ptilo.browse_stage_subtitle,
      icon: Icons.travel_explore_rounded,
      stage: stage,
      controls: controls,
      actions: [
        TextButton.icon(
          key: const ValueKey('browse_stage_reset'),
          onPressed: () => setState(() {
            _viewed.clear();
            _bookmarked
              ..clear()
              ..addAll(const [1, 3]);
            _private.clear();
            _followed.clear();
            _related.clear();
            _blockedNotice = false;
          }),
          icon: const GlyphIcon(AppGlyphs.reset, size: 16),
          label: Text(t.ptilo.stage_reset),
        ),
      ],
    );
  }
}

class _SandboxCard extends StatelessWidget {
  const _SandboxCard({
    super.key,
    required this.seed,
    required this.bookmarked,
    required this.private,
    required this.followed,
    required this.viewed,
    required this.relatedInserted,
    required this.onView,
    required this.onToggleBookmark,
  });

  final int seed;
  final bool bookmarked;
  final bool private;
  final bool followed;
  final bool viewed;
  final bool relatedInserted;
  final VoidCallback onView;
  final VoidCallback onToggleBookmark;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    return SizedBox(
      width: 104,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Expanded(
            child: M3ECard(
              variant: M3ECardVariant.filled,
              color: scheme.surfaceContainerHigh,
              borderRadius: BorderRadius.circular(16),
              elevation: 0,
              padding: EdgeInsets.zero,
              onPressed: onView,
              semanticLabel: t.ptilo.stage_sample_artwork,
              child: VenireStageArtworkTile(
                seed: seed,
                radius: 16,
                overlay: Stack(
                  children: [
                    if (viewed)
                      Positioned(
                        top: 6,
                        left: 6,
                        child: VenireStageStatusChip(
                          label: t.ptilo.browse_stage_footprint,
                          icon: Icons.history_rounded,
                        ),
                      ),
                    if (private)
                      Positioned(
                        top: 6,
                        right: 6,
                        child: VenireStageStatusChip(
                          label: t.ptilo.browse_stage_private,
                          icon: Icons.lock_rounded,
                        ),
                      ),
                    if (followed)
                      Positioned(
                        bottom: 6,
                        left: 6,
                        child: VenireStageStatusChip(
                          label: t.ptilo.browse_stage_followed,
                          icon: Icons.person_add_alt_1_rounded,
                        ),
                      ),
                  ],
                ),
              ),
            ),
          ),
          const SizedBox(height: 6),
          Row(
            children: [
              Expanded(
                child: Text(
                  relatedInserted
                      ? t.ptilo.browse_stage_related_inserted
                      : t.ptilo.stage_sample_artwork,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: tt.labelSmall?.copyWith(
                    fontSize: 10,
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              ),
              IconButton(
                key: ValueKey('browse_stage_heart_$seed'),
                visualDensity: VisualDensity.compact,
                padding: EdgeInsets.zero,
                constraints: const BoxConstraints(minWidth: 28, minHeight: 28),
                tooltip: bookmarked
                    ? t.ptilo.browse_stage_unbookmark_action
                    : t.ptilo.browse_stage_bookmark_action,
                onPressed: onToggleBookmark,
                icon: VenireAutoGlyphIcon.fromIconData(bookmarked
                      ? Icons.favorite_rounded
                      : Icons.favorite_border_rounded, size: 17, color: bookmarked ? scheme.primary : scheme.onSurfaceVariant),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

