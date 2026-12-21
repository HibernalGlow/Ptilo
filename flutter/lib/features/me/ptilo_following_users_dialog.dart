import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_creator_index.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 我的关注 / 关注的创作者弹窗（全面接入 VenireDesignSystem，使用推荐创作者卡片展示代表作预览图）。
Future<void> showPtiloFollowingUsersDialog(
  BuildContext context,
  PtiloWorkspaceController controller,
) {
  return showVenireOverlay<void>(
    context: context,
    energyFamily: VenireEnergyAccentFamily.cyan,
    builder: (_) => _PtiloFollowingUsersDialog(controller: controller),
  );
}

typedef _FollowingArtistEntry = ({
  String id,
  String name,
  int worksCount,
  String avatarUrl,
  List<PtiloArtworkItem> works,
});

class _PtiloFollowingUsersDialog extends StatefulWidget {
  const _PtiloFollowingUsersDialog({required this.controller});

  final PtiloWorkspaceController controller;

  @override
  State<_PtiloFollowingUsersDialog> createState() =>
      _PtiloFollowingUsersDialogState();
}

class _PtiloFollowingUsersDialogState
    extends State<_PtiloFollowingUsersDialog> {
  final TextEditingController _searchController = TextEditingController();
  String _query = '';
  int _restrictIdx = 0;
  bool _mirrorMode = true;
  bool _oldestFirst = false;
  List<({String id, String name, int worksCount})>? _rustArtists;
  int _lastQuerySig = -1;

  @override
  void initState() {
    super.initState();
    _searchController.addListener(_onSearchChanged);
  }

  @override
  void dispose() {
    _searchController.removeListener(_onSearchChanged);
    _searchController.dispose();
    super.dispose();
  }

  void _onSearchChanged() {
    final next = _searchController.text;
    if (next == _query) return;
    setState(() => _query = next);
  }

  Future<void> _syncArtistsFromRust(List<PtiloArtworkItem> pool) async {
    final sig = Object.hash(_query, _restrictIdx, pool.length);
    if (sig == _lastQuerySig) return;
    _lastQuerySig = sig;
    if (pool.isEmpty) {
      if (_rustArtists != null && _rustArtists!.isNotEmpty) {
        setState(() => _rustArtists = const []);
      }
      return;
    }
    try {
      final res = await widget.controller.client.filterLibraryItemsRust(
        section: 'following',
        query: _query,
        items: [
          for (final a in pool)
            {
              'id': a.id,
              'numericId': a.numericId,
              'title': a.title,
              'authorId': a.artistId,
              'authorName': a.artistName,
              'workType': a.mediaType.apiValue,
              'tags': a.tags,
              'bookmarks': a.bookmarkCount,
            },
        ],
      );
      final rawArtists = res['artists'] as List<Object?>? ?? const [];
      if (!mounted) return;
      setState(() {
        _rustArtists = [
          for (final entry in rawArtists.whereType<Map<String, Object?>>())
            (
              id: (entry['artistId'] as String?) ?? '',
              name: (entry['artistName'] as String?) ?? '',
              worksCount: (entry['worksCount'] as num?)?.toInt() ?? 1,
            ),
        ];
      });
    } catch (_) {
      // Loopback fallback handled synchronously in build().
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final energy = Theme.of(context).extension<VenireEnergyTheme>();
    final isEnergy = energy != null;
    final isDark = scheme.brightness == Brightness.dark;
    final c = widget.controller;
    final width = VenireViewportScope.widthOf(context);
    final isPhone = width < 600;
    final dlgWidth = isPhone ? width * 0.96 : math.min(width * 0.86, 1100.0);
    final dlgHeight = MediaQuery.sizeOf(context).height * 0.88;

    return ListenableBuilder(
      listenable: c,
      builder: (context, _) {
        final followedSet = c.followedArtistIds;
        final pool = followedSet.isEmpty
            ? const <PtiloArtworkItem>[]
            : [
                ...c.activeFollowingList,
                for (final a in c.knownArtworksPool)
                  if (followedSet.contains(a.artistId)) a,
              ];
        _syncArtistsFromRust(pool);

        // 按画师聚合头像与去重后的代表作列表
        final worksByArtist = <String, List<PtiloArtworkItem>>{};
        final seenWorkByArtist = <String, Set<String>>{};
        final nameByArtist = <String, String>{};
        final avatarByArtist = <String, String>{};
        for (final art in pool) {
          nameByArtist.putIfAbsent(art.artistId, () => art.artistName);
          if (art.authorAvatarUrl.isNotEmpty) {
            avatarByArtist.putIfAbsent(art.artistId, () => art.authorAvatarUrl);
          }
          final seen = seenWorkByArtist.putIfAbsent(art.artistId, () => {});
          if (seen.add(art.id)) {
            worksByArtist.putIfAbsent(art.artistId, () => []).add(art);
          }
        }

        List<_FollowingArtistEntry> filtered;
        if (pool.isEmpty) {
          filtered = const [];
        } else if (_rustArtists != null) {
          filtered = [
            for (final r in _rustArtists!)
              (
                id: r.id,
                name: r.name.isNotEmpty ? r.name : (nameByArtist[r.id] ?? r.id),
                worksCount: worksByArtist[r.id]?.length ?? r.worksCount,
                avatarUrl: avatarByArtist[r.id] ?? '',
                works: worksByArtist[r.id] ?? const <PtiloArtworkItem>[],
              ),
          ];
        } else {
          final q = _query.trim().toLowerCase();
          filtered = [
            for (final entry in worksByArtist.entries)
              if (q.isEmpty ||
                  (nameByArtist[entry.key] ?? '')
                      .toLowerCase()
                      .contains(q) ||
                  entry.key.toLowerCase().contains(q))
                (
                  id: entry.key,
                  name: nameByArtist[entry.key] ?? entry.key,
                  worksCount: entry.value.length,
                  avatarUrl: avatarByArtist[entry.key] ?? '',
                  works: entry.value,
                ),
          ];
        }

        if (_oldestFirst && filtered.length > 1) {
          filtered = filtered.reversed.toList(growable: false);
        }

        // Imported Pawchive creators (`booru:pawchive:<service>:<id>`) and newly
        // followed Pixiv artists (`artist:<uid>`) may have no loaded works in
        // knownArtworksPool yet; include them from Pawchive index / profile cache.
        final listed = {for (final e in filtered) e.id};
        final q = _query.trim().toLowerCase();
        final imported = <_FollowingArtistEntry>[];
        for (final h in followedSet) {
          if (listed.contains(h)) continue;
          if (h.startsWith('booru:pawchive:')) {
            if (q.isNotEmpty &&
                !h.toLowerCase().contains(q) &&
                !(ptiloPawchiveCreatorNames[h] ?? '')
                    .toLowerCase()
                    .contains(q)) {
              continue;
            }
            final p = ptiloPawchiveFollowEntry(h);
            if (p == null) continue;
            final works = worksByArtist[h] ?? const <PtiloArtworkItem>[];
            imported.add((
              id: p.id,
              name: p.name,
              worksCount: works.length,
              avatarUrl: p.cover,
              works: works,
            ));
            continue;
          }
          final cachedProfile = c.artistProfileCache[h];
          if (cachedProfile != null) {
            final displayName = cachedProfile.name.isNotEmpty
                ? cachedProfile.name
                : h;
            if (q.isNotEmpty &&
                !displayName.toLowerCase().contains(q) &&
                !cachedProfile.account.toLowerCase().contains(q) &&
                !h.toLowerCase().contains(q)) {
              continue;
            }
            final works =
                c.artistIllustsCache[h] ??
                worksByArtist[h] ??
                const <PtiloArtworkItem>[];
            imported.add((
              id: h,
              name: displayName,
              worksCount: works.isNotEmpty
                  ? works.length
                  : cachedProfile.totalIllusts,
              avatarUrl: cachedProfile.avatarUrl,
              works: works,
            ));
          }
        }
        if (imported.isNotEmpty) filtered = [...filtered, ...imported];

        final columns = dlgWidth >= 900 ? 3 : (dlgWidth >= 580 ? 2 : 1);

        return VenirePrismThemeBridge(
          child: Dialog(
            key: const ValueKey('ptilo_following_users_dialog'),
            insetPadding: EdgeInsets.symmetric(
              horizontal: isPhone ? 8 : 24,
              vertical: isPhone ? 16 : 24,
            ),
            elevation: isEnergy ? 0 : 6,
            surfaceTintColor: Colors.transparent,
            clipBehavior: Clip.antiAlias,
            shape: isEnergy
                ? RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(
                      VenireShapes.extraLargeIncreased,
                    ),
                    side: BorderSide(color: scheme.outlineVariant),
                  )
                : VenireShapes.allShape(VenireShapes.extraLargeIncreased),
            backgroundColor: isEnergy
                ? (isDark ? const Color(0xFF101216) : Colors.white)
                : scheme.surfaceContainerHigh,
            child: SizedBox(
              width: dlgWidth,
              height: dlgHeight,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  if (isEnergy) const VenireEnergyHeaderHorizon(height: 2.2),
                  Expanded(
                    child: Padding(
                      padding: EdgeInsets.all(isPhone ? 14 : 22),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          _buildHeader(
                            context,
                            c: c,
                            isEnergy: isEnergy,
                            count: filtered.length,
                          ),
                          const SizedBox(height: 14),
                          _buildFilterBar(
                            context,
                            c: c,
                            isPhone: isPhone,
                            count: filtered.length,
                            textTheme: textTheme,
                            scheme: scheme,
                          ),
                          const SizedBox(height: 12),
                          Expanded(
                            child: filtered.isEmpty
                                ? Center(
                                    child: SingleChildScrollView(
                                      child: VenireEmptyState(
                                        icon: Icons.people_outline_rounded,
                                        energyFamily:
                                            VenireEnergyAccentFamily.cyan,
                                        compact: isPhone,
                                        title: _mirrorMode
                                            ? '本地镜像尚无关注画师'
                                            : t.ptilo.no_followed_artists_yet,
                                        subtitle:
                                            '正在后台静默同步你的关注列表，稍候自动显示。',
                                        action: FilledButton.icon(
                                          style: FilledButton.styleFrom(
                                            shape: const StadiumBorder(),
                                            padding: const EdgeInsets.symmetric(
                                              horizontal: 20,
                                              vertical: 10,
                                            ),
                                          ),
                                          onPressed: () =>
                                              c.loadFollowingFeed(refresh: true),
                                          icon: const GlyphIcon(
                                            AppGlyphs.refresh,
                                            size: 16,
                                          ),
                                          label: Text(t.ptilo.sync_now),
                                        ),
                                      ),
                                    ),
                                  )
                                : columns > 1
                                ? GridView.builder(
                                    gridDelegate:
                                        SliverGridDelegateWithFixedCrossAxisCount(
                                          crossAxisCount: columns,
                                          mainAxisSpacing: 12,
                                          crossAxisSpacing: 12,
                                          mainAxisExtent: 214,
                                        ),
                                    itemCount: filtered.length,
                                    itemBuilder: (context, idx) =>
                                        _buildArtistCard(
                                          context,
                                          c,
                                          filtered[idx],
                                        ),
                                  )
                                : ListView.separated(
                                    itemCount: filtered.length,
                                    separatorBuilder: (_, _) =>
                                        const SizedBox(height: 10),
                                    itemBuilder: (context, idx) => SizedBox(
                                      height: 210,
                                      child: _buildArtistCard(
                                        context,
                                        c,
                                        filtered[idx],
                                      ),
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
        );
      },
    );
  }

  Widget _buildHeader(
    BuildContext context, {
    required PtiloWorkspaceController c,
    required bool isEnergy,
    required int count,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return Row(
      children: [
        if (isEnergy)
          const VenireEnergyOverlapBadge(
            icon: Icons.people_outline_rounded,
            family: VenireEnergyAccentFamily.cyan,
            size: 38,
          )
        else
          M3EShapeContainer(
            kind: M3EShapeKind.cookie9Sided,
            width: 38,
            height: 38,
            color: scheme.secondaryContainer,
            child: Center(
              child: GlyphIcon(
                AppGlyphs.account,
                size: 19,
                color: scheme.onSecondaryContainer,
              ),
            ),
          ),
        const SizedBox(width: 12),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Flexible(
                    child: Text(
                      '关注的创作者',
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: textTheme.headlineSmall?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  VenireBadge(
                    label: '$count',
                    tone: VenireTone.secondary,
                    compact: true,
                  ),
                ],
              ),
              const SizedBox(height: 2),
              Text(
                _mirrorMode
                    ? '本地镜像 · 支持按昵称、账号和作品标签全量筛选'
                    : t.ptilo.public_private_followed_artist_management,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: textTheme.bodySmall?.copyWith(
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ],
          ),
        ),
        const SizedBox(width: 8),
        IconButton.filledTonal(
          tooltip: t.ptilo.refresh,
          constraints: const BoxConstraints.tightFor(width: 36, height: 36),
          padding: EdgeInsets.zero,
          onPressed: () => c.loadFollowingFeed(refresh: true),
          icon: const GlyphIcon(AppGlyphs.refresh, size: 18),
        ),
        const SizedBox(width: 6),
        IconButton.filledTonal(
          onPressed: () => Navigator.of(context).pop(),
          constraints: const BoxConstraints.tightFor(width: 36, height: 36),
          padding: EdgeInsets.zero,
          icon: const GlyphIcon(AppGlyphs.close, size: 18),
          tooltip: t.ptilo.close,
        ),
      ],
    );
  }

  Widget _buildFilterBar(
    BuildContext context, {
    required PtiloWorkspaceController c,
    required bool isPhone,
    required int count,
    required TextTheme textTheme,
    required ColorScheme scheme,
  }) {
    return VenireSurfaceCard(
      variant: VenireSurfaceVariant.tonal,
      padding: const EdgeInsets.all(12),
      pressFeedback: false,
      child: Column(
        children: [
          Row(
            children: [
              ConnectedButtonGroup.singleSelect<int>(
                size: isPhone
                    ? ConnectedButtonSize.xs
                    : ConnectedButtonSize.s,
                selected: _restrictIdx,
                onChanged: (idx) => setState(() => _restrictIdx = idx),
                options: [
                  ConnectedButtonOption<int>(
                    value: 0,
                    icon: const GlyphIcon(AppGlyphs.eye, size: 15),
                    label: Text(t.ptilo.public_follow),
                  ),
                  ConnectedButtonOption<int>(
                    value: 1,
                    icon: const GlyphIcon(AppGlyphs.lock, size: 15),
                    label: Text(t.ptilo.private_follow),
                  ),
                ],
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  _mirrorMode
                      ? '正在后台补齐 · 已同步 $count 位'
                      : t.ptilo
                            .following_feed_loaded_controller_activefollowinglist_length(
                              ph1: count,
                            ),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: textTheme.labelMedium?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              ),
              if (!isPhone)
                VenireAnimatedPill(
                  selected: _mirrorMode,
                  minHeight: 32,
                  icon: Icons.cloud_done_outlined,
                  label: _mirrorMode ? '本地镜像' : '在线列表',
                  onTap: () => setState(() => _mirrorMode = !_mirrorMode),
                ),
            ],
          ),
          const SizedBox(height: 10),
          ClipRRect(
            borderRadius: BorderRadius.circular(999),
            child: SizedBox(
              height: 3,
              child: M3EProgressIndicator.linear(
                value: count == 0 ? 0.42 : 1.0,
                trackColor: scheme.surfaceContainerHighest,
              ),
            ),
          ),
          const SizedBox(height: 10),
          Row(
            children: [
              Expanded(
                child: VenireSearchField(
                  controller: _searchController,
                  compact: true,
                  showSubmitButton: false,
                  onSubmit: () {},
                  onClear: () => setState(() => _query = ''),
                  hintText: isPhone
                      ? '搜索画师昵称、UID 或标签...'
                      : '搜索画师昵称、@账号、UID 或近期作品标签...',
                ),
              ),
              if (!isPhone) ...[
                const SizedBox(width: 8),
                VenireAnimatedPill(
                  selected: _oldestFirst,
                  minHeight: 36,
                  icon: Icons.swap_vert_rounded,
                  label: _oldestFirst ? '最早关注' : '最近关注',
                  onTap: () => setState(() => _oldestFirst = !_oldestFirst),
                ),
                const SizedBox(width: 6),
                FilledButton.tonalIcon(
                  onPressed: () => c.loadFollowingFeed(refresh: true),
                  style: FilledButton.styleFrom(
                    visualDensity: VisualDensity.compact,
                    shape: const StadiumBorder(),
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 8,
                    ),
                  ),
                  icon: const GlyphIcon(AppGlyphs.sliders, size: 15),
                  label: const Text('筛选'),
                ),
              ],
            ],
          ),
        ],
      ),
    );
  }

  Widget _buildArtistCard(
    BuildContext context,
    PtiloWorkspaceController c,
    _FollowingArtistEntry entry,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final isPawchive = entry.id.startsWith('booru:pawchive:');
    final previewWorks = entry.works.take(6).toList(growable: false);

    void openArtist() {
      Navigator.of(context).pop();
      c.openArtistBubble(entry.id, entry.name);
    }

    return VenireRecommendedCreatorCard(
      name: entry.name,
      width: double.infinity,
      serviceLabel: t.ptilo.uid_entry_key_loaded_entry_value_2_artworks(
        ph1: entry.id,
        ph2: entry.worksCount,
      ),
      avatar: PtiloAvatarImage(
        url: entry.avatarUrl,
        name: entry.name,
        client: c.client,
        size: 34,
      ),
      trailing: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (isPawchive) ...[
            const VenireBadge(
              label: 'Pawchive',
              tone: VenireTone.tertiary,
              compact: true,
            ),
            const SizedBox(width: 4),
          ],
          GlyphIcon(
            AppGlyphs.chevronForward,
            size: 16,
            color: scheme.onSurfaceVariant,
          ),
        ],
      ),
      onTapArtist: openArtist,
      onTapPreview: (_) => openArtist(),
      emptyPreviewLabel: '点击进入画师主页浏览作品',
      previewChildren: [
        for (final work in previewWorks)
          PtiloAsyncImage(
            url: work.previewUrl,
            client: c.client,
            fit: BoxFit.cover,
            isThumbnail: true,
            decodeLogicalWidth: 220,
            fallbackTopColor: work.topColor,
            fallbackBottomColor: work.bottomColor,
          ),
      ],
    );
  }
}

/// Dialog row for an imported Pawchive creator handle, or null if malformed.
({String id, String name, int worksCount, String cover})?
ptiloPawchiveFollowEntry(String handle) {
  final p = handle.split(':');
  if (p.length < 4 || p[2].isEmpty) return null;
  final id = p.sublist(3).join(':');
  if (id.isEmpty) return null;
  return (
    id: handle,
    name: ptiloPawchiveCreatorNames[handle] ?? id,
    worksCount: 0,
    cover: 'https://pawchive.pw/icons/${p[2]}/$id',
  );
}
