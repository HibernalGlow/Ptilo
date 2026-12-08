import 'dart:async';

import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 关注动态第三行中段快捷栏的可自定义内容模式。
enum PtiloFollowingQuickBarMode {
  groupAndArtists('分组 + 画师', '按画师分组与活跃画师头像快捷条', Icons.groups_rounded),
  artistsOnly('仅画师头像', '横向展示更多活跃画师头像，单击筛选、长按进画师气泡', Icons.face_rounded),
  restrictTabs('关注范围', '全部 / 公开关注 / 悄悄关注一键切换', Icons.visibility_outlined),
  quickToggles('快捷开关', '按画师分组、仅看未收藏、隐藏 AI 一键切换', Icons.tune_rounded),
  none('留空极简', '隐藏中段快捷栏，仅保留筛选按钮与布局切换', Icons.horizontal_rule_rounded);

  const PtiloFollowingQuickBarMode(this.label, this.description, this.icon);

  final String label;
  final String description;
  final IconData icon;

  static PtiloFollowingQuickBarMode fromName(String? raw) {
    if (raw == null || raw.isEmpty) return groupAndArtists;
    for (final v in values) {
      if (v.name == raw) return v;
    }
    return groupAndArtists;
  }
}

const String _kFollowingQuickBarModePrefKey = 'ptilo.following.quick_bar_mode';

Future<PtiloFollowingQuickBarMode> loadFollowingQuickBarMode() async {
  try {
    final prefs = await SharedPreferences.getInstance();
    return PtiloFollowingQuickBarMode.fromName(
      prefs.getString(_kFollowingQuickBarModePrefKey),
    );
  } catch (_) {
    return PtiloFollowingQuickBarMode.groupAndArtists;
  }
}

Future<void> saveFollowingQuickBarMode(PtiloFollowingQuickBarMode mode) async {
  try {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_kFollowingQuickBarModePrefKey, mode.name);
  } catch (_) {
    // 离线单测或受限环境下忽略持久化失败。
  }
}

/// 关注流中的活跃画师摘要（按当前流内投稿数降序排列）。
typedef PtiloFollowingActiveArtist = ({
  String id,
  String name,
  String avatarUrl,
  int count,
});

String resolveFollowingArtistAvatarUrl(
  PtiloWorkspaceController controller,
  String artistId, {
  String fallback = '',
}) {
  final cached = controller.artistProfileCache[artistId]?.avatarUrl.trim() ?? '';
  if (cached.isNotEmpty) return cached;
  return fallback.trim();
}

/// 从当前关注动态列表中提取活跃画师列表，供筛选抽屉与快捷头像条共用。
/// 优先使用已缓存的画师资料头像，否则回退作品摘要自带的 `authorAvatarUrl`。
List<PtiloFollowingActiveArtist> extractFollowingActiveArtists(
  PtiloWorkspaceController controller,
  List<PtiloArtworkItem> items,
) {
  final counts = <String, int>{};
  final names = <String, String>{};
  final itemAvatars = <String, String>{};
  for (final a in items) {
    if (a.artistId.isEmpty) continue;
    counts[a.artistId] = (counts[a.artistId] ?? 0) + 1;
    names.putIfAbsent(a.artistId, () => a.artistName);
    final url = a.authorAvatarUrl.trim();
    if (url.isNotEmpty) {
      itemAvatars.putIfAbsent(a.artistId, () => url);
    }
  }
  return [
    for (final e in counts.entries)
      (
        id: e.key,
        name: names[e.key]!,
        avatarUrl: resolveFollowingArtistAvatarUrl(
          controller,
          e.key,
          fallback: itemAvatars[e.key] ?? '',
        ),
        count: e.value,
      ),
  ]..sort((a, b) => b.count.compareTo(a.count));
}

/// 打开「自定义快捷栏」自适应抽屉，让用户自由切换中段快捷栏内容。
void showFollowingQuickBarCustomizer(
  BuildContext context, {
  required PtiloFollowingQuickBarMode current,
  required ValueChanged<PtiloFollowingQuickBarMode> onSelect,
}) {
  VenireAdaptiveSheet.show<void>(
    context: context,
    title: '自定义快捷栏',
    builder: (sheetContext, scrollController) => ListView(
      controller: scrollController,
      shrinkWrap: true,
      padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
      children: [
        for (final mode in PtiloFollowingQuickBarMode.values)
          ListTile(
            key: ValueKey('following_quick_bar_mode_${mode.name}'),
            contentPadding: const EdgeInsets.symmetric(horizontal: 6),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(14),
            ),
            selected: mode == current,
            leading: Icon(mode.icon),
            title: Text(
              mode.label,
              style: const TextStyle(fontWeight: FontWeight.w700),
            ),
            subtitle: Text(mode.description),
            trailing: mode == current
                ? const Icon(Icons.check_rounded)
                : null,
            onTap: () {
              onSelect(mode);
              Navigator.of(sheetContext).pop();
            },
          ),
      ],
    ),
  );
}

/// 关注页合并筛选入口：把「关注范围（全部/公开/悄悄）」「按画师分组」「快捷筛选」「自定义快捷栏」与
/// 「按画师筛选」收进一个按钮 + 自适应抽屉，替代原先两条横向滚动 tab，节省纵向空间。
class PtiloFollowingFilterButton extends StatelessWidget {
  const PtiloFollowingFilterButton({
    super.key,
    required this.controller,
    required this.items,
    required this.restrict,
    required this.selectedArtistId,
    required this.groupByArtist,
    required this.onSelectRestrict,
    required this.onSelectArtistFilter,
    required this.onToggleGroupByArtist,
    required this.onOpenArtistBubble,
    this.hideBookmarked = false,
    this.hideAi = false,
    this.onToggleHideBookmarked,
    this.onToggleHideAi,
    this.quickBarMode = PtiloFollowingQuickBarMode.groupAndArtists,
    this.onSelectQuickBarMode,
  });

  final PtiloWorkspaceController controller;
  final List<PtiloArtworkItem> items;
  final String restrict; // all | public | private
  final String? selectedArtistId;
  final bool groupByArtist;
  final ValueChanged<String> onSelectRestrict;
  final ValueChanged<String?> onSelectArtistFilter;
  final VoidCallback onToggleGroupByArtist;
  final void Function(String artistId, String artistName) onOpenArtistBubble;
  final bool hideBookmarked;
  final bool hideAi;
  final VoidCallback? onToggleHideBookmarked;
  final VoidCallback? onToggleHideAi;
  final PtiloFollowingQuickBarMode quickBarMode;
  final ValueChanged<PtiloFollowingQuickBarMode>? onSelectQuickBarMode;

  static String restrictLabel(String v) => switch (v) {
    'public' => t.ptilo.public_follow,
    'private' => t.ptilo.private_follow,
    _ => t.ptilo.all,
  };

  String _summary(List<PtiloFollowingActiveArtist> artists) {
    final parts = <String>[restrictLabel(restrict)];
    if (selectedArtistId != null) {
      final hit = artists.where((a) => a.id == selectedArtistId).firstOrNull;
      if (hit != null) parts.add(hit.name);
    }
    if (groupByArtist) parts.add('分组');
    if (hideBookmarked) parts.add('未收藏');
    if (hideAi) parts.add('去 AI');
    return parts.join(' · ');
  }

  @override
  Widget build(BuildContext context) {
    final artists = extractFollowingActiveArtists(controller, items);
    final active =
        restrict != 'all' ||
        selectedArtistId != null ||
        groupByArtist ||
        hideBookmarked ||
        hideAi;
    final child = Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Icon(
          active ? Icons.filter_alt_rounded : Icons.filter_alt_outlined,
          size: 18,
        ),
        const SizedBox(width: 6),
        Flexible(
          child: Text(
            _summary(artists),
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
          ),
        ),
      ],
    );
    void open() => _openSheet(context, artists);
    return active
        ? FilledButton.tonal(
            key: const ValueKey('following_filter_button'),
            style: FilledButton.styleFrom(
              minimumSize: const Size(0, 40),
              padding: const EdgeInsets.symmetric(horizontal: 14),
              tapTargetSize: MaterialTapTargetSize.shrinkWrap,
            ),
            onPressed: open,
            child: child,
          )
        : OutlinedButton(
            key: const ValueKey('following_filter_button'),
            style: OutlinedButton.styleFrom(
              minimumSize: const Size(0, 40),
              padding: const EdgeInsets.symmetric(horizontal: 14),
              tapTargetSize: MaterialTapTargetSize.shrinkWrap,
            ),
            onPressed: open,
            child: child,
          );
  }

  void _openSheet(
    BuildContext context,
    List<PtiloFollowingActiveArtist> artists,
  ) {
    var localRestrict = restrict;
    var localArtist = selectedArtistId;
    var localGroup = groupByArtist;
    var localHideBookmarked = hideBookmarked;
    var localHideAi = hideAi;
    var localQuickBarMode = quickBarMode;
    var query = '';
    VenireAdaptiveSheet.show<void>(
      context: context,
      title: '筛选关注动态',
      builder: (sheetContext, scrollController) => StatefulBuilder(
        builder: (context, setState) {
          final q = query.trim().toLowerCase();
          final shown = q.isEmpty
              ? artists
              : artists
                    .where((a) => a.name.toLowerCase().contains(q))
                    .toList(growable: false);
          return ListView(
            controller: scrollController,
            shrinkWrap: true,
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 16),
            children: [
              ConnectedButtonGroup.singleSelect<String>(
                key: const ValueKey('following_restrict_group'),
                equalWidth: true,
                size: ConnectedButtonSize.s,
                selected: localRestrict,
                options: [
                  for (final v in const ['all', 'public', 'private'])
                    ConnectedButtonOption<String>(
                      key: ValueKey('following_restrict_$v'),
                      value: v,
                      label: Text(restrictLabel(v), maxLines: 1),
                    ),
                ],
                onChanged: (v) {
                  setState(() => localRestrict = v);
                  onSelectRestrict(v);
                },
              ),
              const SizedBox(height: 4),
              SwitchListTile(
                key: const ValueKey('following_group_by_artist_switch'),
                contentPadding: EdgeInsets.zero,
                secondary: const Icon(Icons.workspaces_rounded),
                title: const Text('按画师分组'),
                value: localGroup,
                onChanged: (_) {
                  setState(() => localGroup = !localGroup);
                  onToggleGroupByArtist();
                },
              ),
              if (onToggleHideBookmarked != null)
                SwitchListTile(
                  key: const ValueKey('following_hide_bookmarked_switch'),
                  contentPadding: EdgeInsets.zero,
                  secondary: const Icon(Icons.bookmark_remove_outlined),
                  title: const Text('仅看未收藏'),
                  value: localHideBookmarked,
                  onChanged: (_) {
                    setState(() => localHideBookmarked = !localHideBookmarked);
                    onToggleHideBookmarked!();
                  },
                ),
              if (onToggleHideAi != null)
                SwitchListTile(
                  key: const ValueKey('following_hide_ai_switch'),
                  contentPadding: EdgeInsets.zero,
                  secondary: const Icon(Icons.auto_awesome_outlined),
                  title: const Text('隐藏 AI 作品'),
                  value: localHideAi,
                  onChanged: (_) {
                    setState(() => localHideAi = !localHideAi);
                    onToggleHideAi!();
                  },
                ),
              if (onSelectQuickBarMode != null) ...[
                const SizedBox(height: 6),
                Text(
                  '快捷栏内容',
                  style: Theme.of(context).textTheme.labelMedium?.copyWith(
                    color: Theme.of(context).colorScheme.onSurfaceVariant,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                const SizedBox(height: 6),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    for (final mode in PtiloFollowingQuickBarMode.values)
                      ChoiceChip(
                        key: ValueKey(
                          'following_sheet_quick_mode_${mode.name}',
                        ),
                        avatar: Icon(mode.icon, size: 16),
                        label: Text(mode.label),
                        selected: localQuickBarMode == mode,
                        onSelected: (_) {
                          setState(() => localQuickBarMode = mode);
                          onSelectQuickBarMode!(mode);
                        },
                      ),
                  ],
                ),
                const SizedBox(height: 10),
              ],
              if (artists.isNotEmpty) ...[
                TextField(
                  key: const ValueKey('following_artist_search'),
                  onChanged: (v) => setState(() => query = v),
                  decoration: InputDecoration(
                    isDense: true,
                    hintText: '搜索画师（共 ${artists.length} 位）',
                    prefixIcon: const Icon(Icons.search_rounded, size: 18),
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(999),
                    ),
                  ),
                ),
                const SizedBox(height: 4),
                RadioListTile<String?>(
                  key: const ValueKey('following_rail_all_artists'),
                  contentPadding: EdgeInsets.zero,
                  value: null,
                  groupValue: localArtist,
                  title: Text('${t.ptilo.all} (${artists.length})'),
                  onChanged: (_) {
                    setState(() => localArtist = null);
                    onSelectArtistFilter(null);
                  },
                ),
                for (final a in shown)
                  ListTile(
                    key: ValueKey('following_rail_artist_${a.id}'),
                    contentPadding: EdgeInsets.zero,
                    selected: localArtist == a.id,
                    leading: PtiloAvatarImage(
                      url: a.avatarUrl,
                      name: a.name,
                      client: controller.client,
                      size: 32,
                    ),
                    title: Text(
                      a.name,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                    ),
                    trailing: Text('${a.count}'),
                    onTap: () {
                      final next = localArtist == a.id ? null : a.id;
                      setState(() => localArtist = next);
                      onSelectArtistFilter(next);
                    },
                    onLongPress: () {
                      Navigator.of(sheetContext).pop();
                      onOpenArtistBubble(a.id, a.name);
                    },
                  ),
              ],
            ],
          );
        },
      ),
    );
  }
}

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
  }) {
    final child = Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Icon(icon, size: 16),
        const SizedBox(width: 5),
        Text(label, maxLines: 1),
      ],
    );
    return Center(
      child: selected
          ? FilledButton.tonal(
              key: key,
              style: FilledButton.styleFrom(
                minimumSize: const Size(0, 40),
                padding: const EdgeInsets.symmetric(horizontal: 12),
                tapTargetSize: MaterialTapTargetSize.shrinkWrap,
              ),
              onPressed: onPressed,
              child: child,
            )
          : OutlinedButton(
              key: key,
              style: OutlinedButton.styleFrom(
                minimumSize: const Size(0, 40),
                padding: const EdgeInsets.symmetric(horizontal: 12),
                tapTargetSize: MaterialTapTargetSize.shrinkWrap,
              ),
              onPressed: onPressed,
              child: child,
            ),
    );
  }

  Widget _buildCustomizeButton(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Center(
      child: Tooltip(
        message: '自定义快捷栏',
        child: Material(
          type: MaterialType.transparency,
          child: InkWell(
            key: const ValueKey('following_quick_bar_customize_btn'),
            customBorder: const CircleBorder(),
            onTap: () => showFollowingQuickBarCustomizer(
              context,
              current: widget.mode,
              onSelect: widget.onSelectMode,
            ),
            child: SizedBox.square(
              dimension: 36,
              child: Center(
                child: Container(
                  width: 32,
                  height: 32,
                  decoration: BoxDecoration(
                    shape: BoxShape.circle,
                    color: scheme.surfaceContainerHigh,
                    border: Border.all(
                      color: scheme.outlineVariant.withValues(alpha: 0.6),
                    ),
                  ),
                  child: Icon(
                    Icons.tune_rounded,
                    size: 16,
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              ),
            ),
          ),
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
              icon: switch (v) {
                'public' => Icons.public_rounded,
                'private' => Icons.visibility_off_outlined,
                _ => Icons.people_outline_rounded,
              },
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
                      duration: const Duration(milliseconds: 180),
                      curve: Curves.easeOutCubic,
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
