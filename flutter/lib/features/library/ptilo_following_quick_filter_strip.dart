import 'dart:async';

import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/library/ptilo_following_filter_sheet.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 关注动态筛选栏中段快捷条：
/// 支持按 [mode] 切换展示内容（分组+画师头像 / 仅画师头像 / 关注范围 / 快捷开关 / 留空），
/// 并自动为缺失头像的活跃画师后台补拉 Pixiv 资料头像。
class PtiloFollowingQuickFilterStrip extends StatefulWidget {
  const PtiloFollowingQuickFilterStrip({
    super.key,
    required this.controller,
    required this.items,
    required this.mode,
    required this.restrict,
    required this.selectedArtistId,
    required this.groupByArtist,
    required this.hideBookmarked,
    required this.hideAi,
    required this.onSelectRestrict,
    required this.onSelectArtistFilter,
    required this.onToggleGroupByArtist,
    required this.onToggleHideBookmarked,
    required this.onToggleHideAi,
    required this.onOpenArtistBubble,
    required this.onSelectMode,
  });

  final PtiloWorkspaceController controller;
  final List<PtiloArtworkItem> items;
  final PtiloFollowingQuickBarMode mode;
  final String restrict;
  final String? selectedArtistId;
  final bool groupByArtist;
  final bool hideBookmarked;
  final bool hideAi;
  final ValueChanged<String> onSelectRestrict;
  final ValueChanged<String?> onSelectArtistFilter;
  final VoidCallback onToggleGroupByArtist;
  final VoidCallback onToggleHideBookmarked;
  final VoidCallback onToggleHideAi;
  final void Function(String artistId, String artistName) onOpenArtistBubble;
  final ValueChanged<PtiloFollowingQuickBarMode> onSelectMode;

  @override
  State<PtiloFollowingQuickFilterStrip> createState() =>
      _PtiloFollowingQuickFilterStripState();
}

class _PtiloFollowingQuickFilterStripState
    extends State<PtiloFollowingQuickFilterStrip> {
  final Set<String> _requestedArtistIds = <String>{};

  @override
  void initState() {
    super.initState();
    _prefetchMissingAvatars();
  }

  @override
  void didUpdateWidget(covariant PtiloFollowingQuickFilterStrip oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.items != widget.items || oldWidget.mode != widget.mode) {
      _prefetchMissingAvatars();
    }
  }

  bool get _showsArtists =>
      widget.mode == PtiloFollowingQuickBarMode.groupAndArtists ||
      widget.mode == PtiloFollowingQuickBarMode.artistsOnly;

  void _prefetchMissingAvatars() {
    if (!_showsArtists || !widget.controller.isLiveBackend) return;
    final artists = extractFollowingActiveArtists(
      widget.controller,
      widget.items,
    );
    final pending = <({String id, int uid})>[];
    for (final artist in artists.take(16)) {
      if (artist.avatarUrl.isNotEmpty) continue;
      if (_requestedArtistIds.contains(artist.id)) continue;
      final raw = artist.id.startsWith('artist:')
          ? artist.id.substring('artist:'.length)
          : artist.id;
      final uid = int.tryParse(raw);
      if (uid == null || uid <= 0) continue;
      _requestedArtistIds.add(artist.id);
      pending.add((id: artist.id, uid: uid));
    }
    if (pending.isEmpty) return;
    unawaited(_loadProfilesInBatches(pending));
  }

  Future<void> _loadProfilesInBatches(
    List<({String id, int uid})> pending,
  ) async {
    const batchSize = 4;
    for (var i = 0; i < pending.length; i += batchSize) {
      if (!mounted) return;
      final slice = pending.skip(i).take(batchSize).toList(growable: false);
      var updated = false;
      await Future.wait([
        for (final entry in slice)
          () async {
            try {
              final profile = await widget.controller.client.getUserProfile(
                entry.uid,
              );
              if (profile.avatarUrl.trim().isNotEmpty) {
                widget.controller.artistProfileCache[entry.id] = profile;
                updated = true;
              }
            } catch (_) {
              // 单个画师资料拉取失败时静默回退首字头像。
            }
          }(),
      ]);
      if (mounted && updated) {
        setState(() {});
      }
    }
  }

  Widget _buildToggleChip({
    required Key key,
    required bool selected,
    required IconData icon,
    required String label,
    required VoidCallback onPressed,
  }) => Center(
    child: VenireAnimatedPill(
      key: key,
      icon: icon,
      label: label,
      selected: selected,
      minHeight: 38,
      onTap: onPressed,
    ),
  );

  Widget _buildCustomizeButton(BuildContext context) {
    return Center(
      child: M3EIconButton(
        key: const ValueKey('following_quick_bar_customize_btn'),
        variant: M3EIconButtonVariant.tonal,
        size: M3EIconButtonSize.xs,
        shape: M3EIconButtonShapeVariant.round,
        tooltip: '自定义快捷栏',
        icon: const GlyphIcon(AppGlyphs.sliders, size: 16),
        onPressed: () => showFollowingQuickBarCustomizer(
          context,
          current: widget.mode,
          onSelect: widget.onSelectMode,
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    if (widget.mode == PtiloFollowingQuickBarMode.none) {
      return const SizedBox.shrink();
    }

    final children = <Widget>[];
    switch (widget.mode) {
      case PtiloFollowingQuickBarMode.groupAndArtists:
        children.add(
          _buildToggleChip(
            key: const ValueKey('following_quick_group_by_artist_chip'),
            selected: widget.groupByArtist,
            icon: widget.groupByArtist
                ? Icons.workspaces_rounded
                : Icons.view_stream_outlined,
            label: '按画师分组',
            onPressed: widget.onToggleGroupByArtist,
          ),
        );
        final artists = extractFollowingActiveArtists(
          widget.controller,
          widget.items,
        );
        for (final artist in artists) {
          final selected = widget.selectedArtistId == artist.id;
          children.add(
            Center(
              child: _FollowingQuickArtistAvatar(
                key: ValueKey('following_quick_artist_${artist.id}'),
                controller: widget.controller,
                artist: artist,
                selected: selected,
                onTap: () =>
                    widget.onSelectArtistFilter(selected ? null : artist.id),
                onLongPress: () =>
                    widget.onOpenArtistBubble(artist.id, artist.name),
              ),
            ),
          );
        }
      case PtiloFollowingQuickBarMode.artistsOnly:
        final artists = extractFollowingActiveArtists(
          widget.controller,
          widget.items,
        );
        for (final artist in artists) {
          final selected = widget.selectedArtistId == artist.id;
          children.add(
            Center(
              child: _FollowingQuickArtistAvatar(
                key: ValueKey('following_quick_artist_${artist.id}'),
                controller: widget.controller,
                artist: artist,
                selected: selected,
                onTap: () =>
                    widget.onSelectArtistFilter(selected ? null : artist.id),
                onLongPress: () =>
                    widget.onOpenArtistBubble(artist.id, artist.name),
              ),
            ),
          );
        }
      case PtiloFollowingQuickBarMode.restrictTabs:
        for (final v in const ['all', 'public', 'private']) {
          children.add(
            _buildToggleChip(
              key: ValueKey('following_quick_restrict_$v'),
              selected: widget.restrict == v,
              icon: PtiloFollowingFilterButton.restrictIcon(v),
              label: PtiloFollowingFilterButton.restrictLabel(v),
              onPressed: () => widget.onSelectRestrict(v),
            ),
          );
        }
      case PtiloFollowingQuickBarMode.quickToggles:
        children.addAll([
          _buildToggleChip(
            key: const ValueKey('following_quick_group_by_artist_chip'),
            selected: widget.groupByArtist,
            icon: widget.groupByArtist
                ? Icons.workspaces_rounded
                : Icons.view_stream_outlined,
            label: '按画师分组',
            onPressed: widget.onToggleGroupByArtist,
          ),
          _buildToggleChip(
            key: const ValueKey('following_quick_hide_bookmarked_chip'),
            selected: widget.hideBookmarked,
            icon: widget.hideBookmarked
                ? Icons.bookmark_remove_rounded
                : Icons.bookmark_remove_outlined,
            label: '仅看未收藏',
            onPressed: widget.onToggleHideBookmarked,
          ),
          _buildToggleChip(
            key: const ValueKey('following_quick_hide_ai_chip'),
            selected: widget.hideAi,
            icon: widget.hideAi
                ? Icons.auto_awesome_rounded
                : Icons.auto_awesome_outlined,
            label: '隐藏 AI',
            onPressed: widget.onToggleHideAi,
          ),
        ]);
      case PtiloFollowingQuickBarMode.none:
        break;
    }

    children.add(_buildCustomizeButton(context));

    return SizedBox(
      height: 44,
      child: ListView.separated(
        key: const ValueKey('following_quick_filter_strip'),
        scrollDirection: Axis.horizontal,
        padding: const EdgeInsets.symmetric(horizontal: 2),
        itemCount: children.length,
        separatorBuilder: (_, _) => const SizedBox(width: 6),
        itemBuilder: (_, index) => children[index],
      ),
    );
  }
}

class _FollowingQuickArtistAvatar extends StatelessWidget {
  const _FollowingQuickArtistAvatar({
    super.key,
    required this.controller,
    required this.artist,
    required this.selected,
    required this.onTap,
    required this.onLongPress,
  });

  final PtiloWorkspaceController controller;
  final PtiloFollowingActiveArtist artist;
  final bool selected;
  final VoidCallback onTap;
  final VoidCallback onLongPress;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final label = '${artist.name} (${artist.count})';
    return Tooltip(
      message: label,
      child: Semantics(
        button: true,
        selected: selected,
        label: label,
        child: Material(
          type: MaterialType.transparency,
          child: InkWell(
            customBorder: const CircleBorder(),
            onTap: onTap,
            onLongPress: onLongPress,
            child: SizedBox.square(
              dimension: 40,
              child: Center(
                child: Stack(
                  clipBehavior: Clip.none,
                  children: [
                    AnimatedContainer(
                      duration: context
                          .venireMotionRole(VenireMotionRole.microEffect)
                          .duration,
                      curve: context
                          .venireMotionRole(VenireMotionRole.microEffect)
                          .curve,
                      padding: const EdgeInsets.all(2),
                      decoration: BoxDecoration(
                        shape: BoxShape.circle,
                        color: selected
                            ? scheme.primaryContainer.withValues(alpha: 0.45)
                            : Colors.transparent,
                        border: Border.all(
                          color: selected
                              ? scheme.primary
                              : scheme.outlineVariant.withValues(alpha: 0.7),
                          width: selected ? 2.0 : 1.0,
                        ),
                      ),
                      child: PtiloAvatarImage(
                        url: artist.avatarUrl,
                        name: artist.name,
                        client: controller.client,
                        size: 32,
                      ),
                    ),
                    if (artist.count > 1)
                      Positioned(
                        right: -2,
                        bottom: -2,
                        child: Container(
                          constraints: const BoxConstraints(minWidth: 16),
                          height: 15,
                          padding: const EdgeInsets.symmetric(horizontal: 4),
                          alignment: Alignment.center,
                          decoration: BoxDecoration(
                            color: selected
                                ? scheme.primary
                                : scheme.surfaceContainerHighest,
                            borderRadius: BorderRadius.circular(999),
                            border: Border.all(
                              color: scheme.surface,
                              width: 1.5,
                            ),
                          ),
                          child: Text(
                            '${artist.count}',
                            style: TextStyle(
                              fontSize: 9.5,
                              height: 1.0,
                              fontWeight: FontWeight.w800,
                              color: selected
                                  ? scheme.onPrimary
                                  : scheme.onSurface,
                            ),
                          ),
                        ),
                      ),
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
