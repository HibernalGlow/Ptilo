import 'dart:convert';

import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_board/venire_widget_board.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 动态页「推荐画师」空间小组件（支持 ADR-0027 无边框 / 透明 / 色调 / 异形容器与 Layer 3 外观自定义）。
///
/// - 接入 `VenireWidgetBoard` 后与发现页一致，支持完整编辑态（拖拽排序、右下角缩放、跨度轮换、
///   随机换形、隐藏与恢复、Layer 3 外观检查器与 `widgetBoards.following` 持久化）；
/// - 首次进入自动拉取推荐画师列表，横向展示画师头像、昵称与代表作缩略图，2 行跨度自动切换双行横向网格。
class PtiloRecommendedArtistsWidget extends StatefulWidget {
  const PtiloRecommendedArtistsWidget({
    super.key,
    required this.controller,
    required this.onOpenDetail,
    required this.onOpenArtist,
    this.settingsStore,
    this.onOpenFullView,
    this.scope,
    this.editControls,
  });

  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final void Function(String artistId, String artistName) onOpenArtist;
  final PtiloSettingsStore? settingsStore;
  final VoidCallback? onOpenFullView;
  final VenireWidgetScope? scope;
  final Widget? editControls;

  @override
  State<PtiloRecommendedArtistsWidget> createState() =>
      _PtiloRecommendedArtistsWidgetState();
}

class _PtiloRecommendedArtistsWidgetState
    extends State<PtiloRecommendedArtistsWidget> {
  static const String _styleSettingKey =
      'following.recommendedArtistsWidgetStyle';
  static const String _collapseFollowedSettingKey =
      'following.recommendedArtistsCollapseFollowed';
  static const VenireWidgetPlacement _defaultPlacement = VenireWidgetPlacement(
    id: PtiloFollowingWidgetIds.recommendedArtists,
    span: WidgetSpan.full4x1,
    surfaceStyle: WidgetSurfaceStyle.borderless,
    chromeMode: WidgetChromeMode.minimal,
    shapeToken: 'clover4Leaf',
  );

  bool _autoLoaded = false;
  bool _collapseFollowed = true;
  VenireWidgetPlacement _placement = _defaultPlacement;

  @override
  void initState() {
    super.initState();
    _collapseFollowed =
        widget.settingsStore?.boolValue(_collapseFollowedSettingKey, true) ??
        true;
    widget.settingsStore?.addListener(_syncCollapseFollowed);
    if (widget.scope == null) {
      _loadSavedStyle();
    }
    WidgetsBinding.instance.addPostFrameCallback((_) => _maybeAutoLoad());
  }

  @override
  void dispose() {
    widget.settingsStore?.removeListener(_syncCollapseFollowed);
    super.dispose();
  }

  void _syncCollapseFollowed() {
    final next =
        widget.settingsStore?.boolValue(_collapseFollowedSettingKey, true) ??
        true;
    if (!mounted || next == _collapseFollowed) return;
    setState(() => _collapseFollowed = next);
  }

  void _toggleCollapseFollowed() {
    final next = !_collapseFollowed;
    setState(() => _collapseFollowed = next);
    widget.settingsStore?.setValue(_collapseFollowedSettingKey, next);
  }

  String _artistIdOf(PtiloRecommendationSnapshot artist) {
    final rawId = '${artist['id'] ?? ''}';
    return rawId.startsWith('artist:') ? rawId : 'artist:$rawId';
  }

  String _artistNameOf(PtiloRecommendationSnapshot artist) {
    final rawTitle = (artist['title'] as String?)?.trim() ?? '';
    return rawTitle.isNotEmpty ? rawTitle : '#${artist['id'] ?? ''}';
  }

  String _artistAvatarOf(PtiloRecommendationSnapshot artist) =>
      artist['previewUrl'] as String? ?? '';

  void _loadSavedStyle() {
    final raw = widget.settingsStore?.stringValue(_styleSettingKey, '') ?? '';
    if (raw.trim().isEmpty) return;
    try {
      final decoded = jsonDecode(raw);
      if (decoded is Map) {
        _placement = VenireWidgetPlacement.fromJson(
          decoded.cast<String, Object?>(),
        );
      }
    } catch (_) {}
  }

  void _saveStyle(VenireWidgetPlacement next) {
    setState(() => _placement = next);
    widget.settingsStore?.setValue(_styleSettingKey, jsonEncode(next.toJson()));
  }

  void _openStandaloneInspector() {
    showVenireWidgetInspector(
      context,
      title: context.t.ptilo.recommend_artists,
      placement: _placement,
      availableSpans: const <WidgetSpan>[
        WidgetSpan.wide2x1,
        WidgetSpan.medium2x2,
        WidgetSpan.full4x1,
        WidgetSpan.expanded4x2,
      ],
      onChanged: _saveStyle,
    );
  }

  void _maybeAutoLoad() {
    if (!mounted || _autoLoaded) return;
    final c = widget.controller;
    if (!c.isLiveBackend) return;
    final feed = c.recommendHistory.feed(PtiloRecommendationType.artist);
    if (feed.items.isEmpty && !feed.loading) {
      _autoLoaded = true;
      c.loadAuxiliaryRecommendations(PtiloRecommendationType.artist);
    }
  }

  @override
  Widget build(BuildContext context) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final texts = context.t.ptilo;
    final scope = widget.scope;
    final inBoard = scope != null;
    final surfaceStyle = scope?.surfaceStyle ?? _placement.surfaceStyle;
    final chromeMode = scope?.chromeMode ?? _placement.chromeMode;
    final shapeToken = scope?.shapeToken ?? _placement.shapeToken;
    final seedKey = scope?.id ?? _placement.id;
    final shuffleSeed = VenireWidgetShapeSeedScope.of(context);
    final resolvedShape = VenireExpressiveShapes.resolve(
      shapeToken,
      seedKey: seedKey,
      shuffleSeed: shuffleSeed,
    );
    final inspectCallback = inBoard
        ? VenireWidgetInspectScope.maybeOf(context)
        : _openStandaloneInspector;

    return ListenableBuilder(
      listenable: c,
      builder: (context, _) {
        final feed = c.recommendHistory.feed(PtiloRecommendationType.artist);
        final artists = feed.items;
        final followedCount = artists
            .where(
              (artist) => c.followedArtistIds.contains(_artistIdOf(artist)),
            )
            .length;
        return VenireWidgetCardShell(
          cardKey: const ValueKey('following_widget_recommended_artists'),
          icon: Icons.people_outline_rounded,
          iconShape: M3EShapeKind.clover4Leaf,
          title: texts.recommend_artists,
          subtitle: artists.isNotEmpty
              ? '${artists.length} 位推荐创作者 · 点击头像或代表作直达'
              : '为你发现风格相近的新画师',
          badgeText: artists.isNotEmpty ? '${artists.length}' : null,
          accentRole: WidgetAccentRole.secondary,
          isEditing: scope?.isEditing ?? false,
          surfaceStyle: surfaceStyle,
          chromeMode: chromeMode,
          shapeToken: shapeToken,
          seedKey: seedKey,
          onInspect: inBoard ? null : _openStandaloneInspector,
          expandBody: inBoard,
          useCardLayoutScope: inBoard,
          editControls: widget.editControls,
          onOpenFullView: widget.onOpenFullView,
          openFullViewTooltip: texts.expand_full_page,
          extraTrailing: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (followedCount > 0) ...[
                _buildCollapseButton(context),
                const SizedBox(width: 4),
              ],
              IconButton.filledTonal(
                key: const ValueKey('following_recommended_artists_customize'),
                visualDensity: VisualDensity.compact,
                padding: EdgeInsets.zero,
                constraints: const BoxConstraints.tightFor(
                  width: 28,
                  height: 28,
                ),
                style: IconButton.styleFrom(
                  backgroundColor: scheme.surfaceContainerHigh,
                  foregroundColor: scheme.onSurfaceVariant,
                ),
                tooltip: '自定义外观',
                onPressed: inspectCallback,
                icon: const GlyphIcon(AppGlyphs.palette, size: 15),
              ),
              const SizedBox(width: 4),
              IconButton.filledTonal(
                key: const ValueKey('following_recommended_artists_refresh'),
                visualDensity: VisualDensity.compact,
                padding: EdgeInsets.zero,
                constraints: const BoxConstraints.tightFor(
                  width: 28,
                  height: 28,
                ),
                style: IconButton.styleFrom(
                  backgroundColor: scheme.surfaceContainerHigh,
                  foregroundColor: scheme.onSurfaceVariant,
                ),
                tooltip: texts.refresh,
                onPressed: feed.loading
                    ? null
                    : () => c.loadAuxiliaryRecommendations(
                        PtiloRecommendationType.artist,
                        refresh: true,
                      ),
                icon: feed.loading
                    ? const SizedBox(
                        width: 16,
                        height: 16,
                        child: LoadingIndicatorM3E(),
                      )
                    : const GlyphIcon(AppGlyphs.refresh, size: 16),
              ),
            ],
          ),
          child: _buildBody(
            context,
            loading: feed.loading,
            artists: artists,
            followedCount: followedCount,
            inBoard: inBoard,
            isAmbient: chromeMode == WidgetChromeMode.ambient,
            rows: scope?.effectiveSpan.rows ?? 1,
            resolvedShape: resolvedShape ?? M3EShapeKind.clover4Leaf,
          ),
        );
      },
    );
  }

  Widget _buildCollapseButton(BuildContext context, {double size = 28}) {
    final texts = context.t.ptilo;
    final scheme = Theme.of(context).colorScheme;
    return IconButton.filledTonal(
      key: const ValueKey('following_recommended_artists_collapse_toggle'),
      visualDensity: VisualDensity.compact,
      padding: EdgeInsets.zero,
      constraints: BoxConstraints.tightFor(width: size, height: size),
      style: IconButton.styleFrom(
        backgroundColor: _collapseFollowed
            ? scheme.secondaryContainer
            : scheme.surfaceContainerHigh,
        foregroundColor: _collapseFollowed
            ? scheme.onSecondaryContainer
            : scheme.onSurfaceVariant,
      ),
      tooltip: _collapseFollowed
          ? texts.recommend_artists_expand_followed
          : texts.recommend_artists_collapse_followed,
      onPressed: _toggleCollapseFollowed,
      icon: GlyphIcon(
        _collapseFollowed ? AppGlyphs.unfold : AppGlyphs.fold,
        size: size >= 28 ? 15 : 14,
      ),
    );
  }

  Widget _buildAmbientHeader(
    BuildContext context, {
    required bool loading,
    required int count,
    required int followedCount,
    required M3EShapeKind resolvedShape,
  }) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final texts = context.t.ptilo;
    return Row(
      children: [
        M3EShapeContainer(
          kind: resolvedShape,
          width: 24,
          height: 24,
          color: scheme.secondary,
          child: Center(
            child: GlyphIcon(AppGlyphs.account, size: 13, color: scheme.onSecondary),
          ),
        ),
        const SizedBox(width: 7),
        Expanded(
          child: Text(
            texts.recommend_artists,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: Theme.of(context).textTheme.labelLarge?.copyWith(
              fontWeight: FontWeight.w900,
              color: scheme.onSurface,
            ),
          ),
        ),
        if (followedCount > 0) ...[
          _buildCollapseButton(context, size: 26),
          const SizedBox(width: 4),
        ],
        IconButton(
          visualDensity: VisualDensity.compact,
          padding: EdgeInsets.zero,
          constraints: const BoxConstraints.tightFor(width: 26, height: 26),
          tooltip: texts.refresh,
          onPressed: loading
              ? null
              : () => c.loadAuxiliaryRecommendations(
                  PtiloRecommendationType.artist,
                  refresh: true,
                ),
          icon: loading
              ? const SizedBox(
                  width: 14,
                  height: 14,
                  child: LoadingIndicatorM3E(),
                )
              : GlyphIcon(AppGlyphs.refresh, size: 15, color: scheme.onSurfaceVariant),
        ),
        if (widget.onOpenFullView != null) ...[
          const SizedBox(width: 4),
          InkWell(
            borderRadius: BorderRadius.circular(999),
            onTap: widget.onOpenFullView,
            child: Container(
              padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
              decoration: ShapeDecoration(
                color: scheme.surfaceContainerHigh.withValues(alpha: 0.85),
                shape: VenireShapes.pillShape,
              ),
              child: Text(
                count > 0 ? '$count 位 →' : '全部 →',
                style: Theme.of(context).textTheme.labelSmall?.copyWith(
                  fontWeight: FontWeight.w800,
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ),
          ),
        ],
      ],
    );
  }

  Widget _buildBody(
    BuildContext context, {
    required bool loading,
    required List<PtiloRecommendationSnapshot> artists,
    required int followedCount,
    required bool inBoard,
    required bool isAmbient,
    required int rows,
    required M3EShapeKind resolvedShape,
  }) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final texts = context.t.ptilo;
    final followedArtists = <PtiloRecommendationSnapshot>[];
    final otherArtists = <PtiloRecommendationSnapshot>[];
    for (final artist in artists) {
      if (c.followedArtistIds.contains(_artistIdOf(artist))) {
        followedArtists.add(artist);
      } else {
        otherArtists.add(artist);
      }
    }
    final collapseFollowed =
        inBoard && _collapseFollowed && followedArtists.isNotEmpty;

    Widget content;
    if (loading && artists.isEmpty) {
      content = const Center(
        child: Padding(
          padding: EdgeInsets.symmetric(vertical: 16),
          child: M3EProgressIndicator.linear(),
        ),
      );
    } else if (artists.isEmpty) {
      content = Center(
        child: Row(
          children: [
            Expanded(
              child: Text(
                c.authStatus?.authenticated == false
                    ? texts.recommend_history_sign_in
                    : texts.recommend_history_empty,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: Theme.of(context).textTheme.bodySmall
                    ?.copyWith(color: scheme.onSurfaceVariant),
              ),
            ),
            if (widget.onOpenFullView != null) ...[
              const SizedBox(width: 8),
              FilledButton.tonal(
                onPressed: widget.onOpenFullView,
                style: FilledButton.styleFrom(
                  visualDensity: VisualDensity.compact,
                  shape: const StadiumBorder(),
                ),
                child: Text(texts.recommend_artists),
              ),
            ],
          ],
        ),
      );
    } else if (collapseFollowed && otherArtists.isEmpty) {
      content = Center(
        child: Text(
          texts.recommend_artists_all_followed,
          maxLines: 2,
          textAlign: TextAlign.center,
          overflow: TextOverflow.ellipsis,
          style: Theme.of(context).textTheme.bodySmall
              ?.copyWith(color: scheme.onSurfaceVariant),
        ),
      );
    } else {
      final visibleArtists = (collapseFollowed ? otherArtists : artists)
          .take(12)
          .toList(growable: false);
      if (inBoard && rows >= 2) {
        content = GridView.builder(
          scrollDirection: Axis.horizontal,
          gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
            crossAxisCount: rows.clamp(2, 3),
            mainAxisSpacing: 10,
            crossAxisSpacing: 10,
            mainAxisExtent: 236,
          ),
          itemCount: visibleArtists.length,
          itemBuilder: (context, index) =>
              _buildArtistCard(context, visibleArtists[index]),
        );
      } else {
        final list = ListView.separated(
          scrollDirection: Axis.horizontal,
          itemCount: visibleArtists.length,
          separatorBuilder: (_, _) => const SizedBox(width: 10),
          itemBuilder: (context, index) => SizedBox(
            width: 236,
            child: _buildArtistCard(context, visibleArtists[index]),
          ),
        );
        content = inBoard ? list : SizedBox(height: 176, child: list);
      }
    }

    if (collapseFollowed) {
      content = Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Expanded(child: content),
          const SizedBox(height: 6),
          SizedBox(
            height: 32,
            child: _buildFollowedRail(context, followedArtists),
          ),
        ],
      );
    }

    if (!isAmbient) return content;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        _buildAmbientHeader(
          context,
          loading: loading,
          count: artists.length,
          followedCount: followedCount,
          resolvedShape: resolvedShape,
        ),
        const SizedBox(height: 8),
        if (inBoard) Expanded(child: content) else content,
      ],
    );
  }

  Widget _buildFollowedRail(
    BuildContext context,
    List<PtiloRecommendationSnapshot> artists,
  ) {
    final c = widget.controller;
    return ListView.separated(
      key: const ValueKey('following_recommended_artists_followed_rail'),
      scrollDirection: Axis.horizontal,
      itemCount: artists.length,
      separatorBuilder: (_, _) => const SizedBox(width: 6),
      itemBuilder: (context, index) {
        final artist = artists[index];
        final artistId = _artistIdOf(artist);
        final artistName = _artistNameOf(artist);
        final avatarUrl = _artistAvatarOf(artist);
        return ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 156),
          child: VenireAnimatedPill(
            label: artistName,
            selected: true,
            minHeight: 28,
            padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2),
            leading: ClipOval(
              child: PtiloAvatarImage(
                url: avatarUrl,
                name: artistName,
                client: c.client,
                size: 20,
              ),
            ),
            icon: Icons.check_rounded,
            onTap: () => widget.onOpenArtist(artistId, artistName),
          ),
        );
      },
    );
  }

  Widget _buildFollowButton(
    BuildContext context, {
    required String artistId,
    required String artistName,
    required String avatarUrl,
    required bool isFollowed,
  }) {
    final c = widget.controller;
    final texts = context.t.ptilo;
    final scheme = Theme.of(context).colorScheme;
    return Tooltip(
      message: isFollowed
          ? texts.artist_workspace_unfollow
          : texts.artist_workspace_follow,
      child: FilledButton.tonalIcon(
        key: ValueKey('recommended_artist_follow_$artistId'),
        style: FilledButton.styleFrom(
          visualDensity: VisualDensity.compact,
          minimumSize: const Size(0, 28),
          padding: const EdgeInsets.symmetric(horizontal: 8),
          tapTargetSize: MaterialTapTargetSize.shrinkWrap,
          shape: const StadiumBorder(),
          backgroundColor: isFollowed ? scheme.primaryContainer : null,
          foregroundColor: isFollowed ? scheme.onPrimaryContainer : null,
          textStyle: Theme.of(context).textTheme.labelSmall
              ?.copyWith(fontWeight: FontWeight.w700),
        ),
        onPressed: () => c.toggleFollowArtist(
          artistId,
          artistName: artistName,
          avatarUrl: avatarUrl,
        ),
        icon: GlyphIcon(
          isFollowed ? AppGlyphs.check : AppGlyphs.personAdd,
          size: 13,
        ),
        label: Text(
          isFollowed ? texts.following : texts.recommend_artists_follow,
        ),
      ),
    );
  }

  Widget _buildArtistCard(
    BuildContext context,
    PtiloRecommendationSnapshot artist,
  ) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final artistId = _artistIdOf(artist);
    final artistName = _artistNameOf(artist);
    final avatarUrl = _artistAvatarOf(artist);
    final isFollowed = c.followedArtistIds.contains(artistId);
    final works = (artist['works'] as List<Object?>? ?? const [])
        .whereType<PtiloRecommendationSnapshot>()
        .toList(growable: false);

    return VenireRecommendedCreatorCard(
      name: artistName,
      width: double.infinity,
      avatar: ClipOval(
        child: PtiloAvatarImage(
          url: avatarUrl,
          name: artistName,
          client: c.client,
          size: 28,
        ),
      ),
      trailing: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          _buildFollowButton(
            context,
            artistId: artistId,
            artistName: artistName,
            avatarUrl: avatarUrl,
            isFollowed: isFollowed,
          ),
          const SizedBox(width: 2),
          GlyphIcon(
            AppGlyphs.chevronForward,
            size: 14,
            color: scheme.onSurfaceVariant,
          ),
        ],
      ),
      onTapArtist: () => widget.onOpenArtist(artistId, artistName),
      onTapPreview: (workIdx) => widget.onOpenDetail(
        c.recommendationSnapshotArtwork(
          works[workIdx],
          PtiloRecommendationType.illust,
        ),
      ),
      previewChildren: [
        for (final work in works)
          PtiloAsyncImage(
            isThumbnail: true,
            decodeLogicalWidth: 168,
            url: work['previewUrl'] as String? ?? '',
            client: c.client,
            fit: BoxFit.cover,
            fallbackTopColor: scheme.surfaceContainerHighest,
            fallbackBottomColor: scheme.surfaceContainer,
          ),
      ],
    );
  }
}
