import 'dart:async';

import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'ptilo_following_quick_filter_strip.dart';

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

const String kFollowingQuickBarModeSettingKey =
    'ptilo.following.quick_bar_mode';

PtiloFollowingQuickBarMode resolveFollowingQuickBarMode(
  PtiloSettingsStore? settingsStore, {
  PtiloFollowingQuickBarMode fallback =
      PtiloFollowingQuickBarMode.groupAndArtists,
}) {
  if (settingsStore != null &&
      settingsStore.hasKey(kFollowingQuickBarModeSettingKey)) {
    return PtiloFollowingQuickBarMode.fromName(
      settingsStore.stringValue(kFollowingQuickBarModeSettingKey, ''),
    );
  }
  return fallback;
}

Future<PtiloFollowingQuickBarMode> loadFollowingQuickBarMode({
  PtiloSettingsStore? settingsStore,
}) async {
  if (settingsStore != null &&
      settingsStore.hasKey(kFollowingQuickBarModeSettingKey)) {
    return resolveFollowingQuickBarMode(settingsStore);
  }
  try {
    final prefs = await SharedPreferences.getInstance();
    final raw = prefs.getString(kFollowingQuickBarModeSettingKey);
    final mode = PtiloFollowingQuickBarMode.fromName(raw);
    if (settingsStore != null && raw != null && raw.isNotEmpty) {
      unawaited(
        settingsStore.setValue(kFollowingQuickBarModeSettingKey, mode.name),
      );
    }
    return mode;
  } catch (_) {
    return PtiloFollowingQuickBarMode.groupAndArtists;
  }
}

Future<void> saveFollowingQuickBarMode(
  PtiloFollowingQuickBarMode mode, {
  PtiloSettingsStore? settingsStore,
}) async {
  if (settingsStore != null) {
    await settingsStore.setValue(kFollowingQuickBarModeSettingKey, mode.name);
    return;
  }
  try {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(kFollowingQuickBarModeSettingKey, mode.name);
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
  final cached =
      controller.artistProfileCache[artistId]?.avatarUrl.trim() ?? '';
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
    builder: (sheetContext, scrollController) {
      final modes = PtiloFollowingQuickBarMode.values;
      final scheme = Theme.of(sheetContext).colorScheme;
      return ListView(
        controller: scrollController,
        shrinkWrap: true,
        padding: const EdgeInsets.fromLTRB(16, 4, 16, 20),
        children: [
          M3EList(
            itemCount: modes.length,
            outerRadius: 20,
            innerRadius: 4,
            onTap: (index) {
              onSelect(modes[index]);
              Navigator.of(sheetContext).pop();
            },
            itemBuilder: (context, index) {
              final mode = modes[index];
              final selected = mode == current;
              return M3EListItem(
                key: ValueKey('following_quick_bar_mode_${mode.name}'),
                selected: selected,
                leading: VenireTonalIconBadge(
                  active: selected,
                  child: VenireAutoGlyphIcon.fromIconData(
                    mode.icon,
                    size: 18,
                    color: VenireTonalIconBadge.foregroundColorOf(
                      context,
                      active: selected,
                    ),
                  ),
                ),
                headline: mode.label,
                supportingText: mode.description,
                trailing: selected
                    ? GlyphIcon(
                        AppGlyphs.check,
                        size: 18,
                        color: scheme.primary,
                      )
                    : null,
              );
            },
          ),
        ],
      );
    },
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

  static IconData restrictIcon(String v) => switch (v) {
    'public' => Icons.public_rounded,
    'private' => Icons.visibility_off_outlined,
    _ => Icons.people_outline_rounded,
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
    return VenireExpandableSheetButton(
      buttonKey: const ValueKey('following_filter_button'),
      label: _summary(artists),
      icon: Icons.filter_alt_outlined,
      activeIcon: Icons.filter_alt_rounded,
      trailingIcon: Icons.keyboard_arrow_down_rounded,
      active: active,
      sheetTitle: '筛选关注动态',
      sheetBuilder: (sheetContext, scrollController) =>
          _FollowingFilterSheetBody(
            sheetContext: sheetContext,
            scrollController: scrollController,
            controller: controller,
            artists: artists,
            restrict: restrict,
            selectedArtistId: selectedArtistId,
            groupByArtist: groupByArtist,
            hideBookmarked: hideBookmarked,
            hideAi: hideAi,
            quickBarMode: quickBarMode,
            onSelectRestrict: onSelectRestrict,
            onSelectArtistFilter: onSelectArtistFilter,
            onToggleGroupByArtist: onToggleGroupByArtist,
            onToggleHideBookmarked: onToggleHideBookmarked,
            onToggleHideAi: onToggleHideAi,
            onSelectQuickBarMode: onSelectQuickBarMode,
            onOpenArtistBubble: onOpenArtistBubble,
          ),
    );
  }
}

class _FollowingFilterSheetBody extends StatefulWidget {
  const _FollowingFilterSheetBody({
    required this.sheetContext,
    required this.scrollController,
    required this.controller,
    required this.artists,
    required this.restrict,
    required this.selectedArtistId,
    required this.groupByArtist,
    required this.hideBookmarked,
    required this.hideAi,
    required this.quickBarMode,
    required this.onSelectRestrict,
    required this.onSelectArtistFilter,
    required this.onToggleGroupByArtist,
    required this.onToggleHideBookmarked,
    required this.onToggleHideAi,
    required this.onSelectQuickBarMode,
    required this.onOpenArtistBubble,
  });

  final BuildContext sheetContext;
  final ScrollController? scrollController;
  final PtiloWorkspaceController controller;
  final List<PtiloFollowingActiveArtist> artists;
  final String restrict;
  final String? selectedArtistId;
  final bool groupByArtist;
  final bool hideBookmarked;
  final bool hideAi;
  final PtiloFollowingQuickBarMode quickBarMode;
  final ValueChanged<String> onSelectRestrict;
  final ValueChanged<String?> onSelectArtistFilter;
  final VoidCallback onToggleGroupByArtist;
  final VoidCallback? onToggleHideBookmarked;
  final VoidCallback? onToggleHideAi;
  final ValueChanged<PtiloFollowingQuickBarMode>? onSelectQuickBarMode;
  final void Function(String artistId, String artistName) onOpenArtistBubble;

  @override
  State<_FollowingFilterSheetBody> createState() =>
      _FollowingFilterSheetBodyState();
}

class _FollowingFilterSheetBodyState extends State<_FollowingFilterSheetBody> {
  late String _restrict = widget.restrict;
  late String? _artist = widget.selectedArtistId;
  late bool _group = widget.groupByArtist;
  late bool _hideBookmarked = widget.hideBookmarked;
  late bool _hideAi = widget.hideAi;
  late PtiloFollowingQuickBarMode _quickBarMode = widget.quickBarMode;
  late final TextEditingController _searchController = TextEditingController();
  String _query = '';

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  void _resetFilters() {
    if (_restrict != 'all') {
      _restrict = 'all';
      widget.onSelectRestrict('all');
    }
    if (_artist != null) {
      _artist = null;
      widget.onSelectArtistFilter(null);
    }
    if (_group) {
      _group = false;
      widget.onToggleGroupByArtist();
    }
    if (_hideBookmarked && widget.onToggleHideBookmarked != null) {
      _hideBookmarked = false;
      widget.onToggleHideBookmarked!();
    }
    if (_hideAi && widget.onToggleHideAi != null) {
      _hideAi = false;
      widget.onToggleHideAi!();
    }
    setState(() {});
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final artists = widget.artists;
    final q = _query.trim().toLowerCase();
    final shown = q.isEmpty
        ? artists
        : artists
              .where((a) => a.name.toLowerCase().contains(q))
              .toList(growable: false);
    final hasActiveFilter =
        _restrict != 'all' ||
        _artist != null ||
        _group ||
        _hideBookmarked ||
        _hideAi;

    final toggles = <VenireSettingToggle>[
      VenireSettingToggle(
        key: const ValueKey('following_group_by_artist_switch'),
        title: '按画师分组',
        description: '聚合同一画师的近期投稿',
        leading: VenireTonalIconBadge(
          active: _group,
          child: GlyphIcon(
            AppGlyphs.apps,
            fill: _group ? 1.0 : 0.0,
            size: 18,
            color: VenireTonalIconBadge.foregroundColorOf(
              context,
              active: _group,
            ),
          ),
        ),
        value: _group,
        onChanged: (_) {
          setState(() => _group = !_group);
          widget.onToggleGroupByArtist();
        },
      ),
      if (widget.onToggleHideBookmarked != null)
        VenireSettingToggle(
          key: const ValueKey('following_hide_bookmarked_switch'),
          title: '仅看未收藏',
          description: '隐藏已收藏作品，专注浏览新图',
          leading: VenireTonalIconBadge(
            active: _hideBookmarked,
            child: GlyphIcon(
              AppGlyphs.bookmark,
              fill: _hideBookmarked ? 1.0 : 0.0,
              size: 18,
              color: VenireTonalIconBadge.foregroundColorOf(
                context,
                active: _hideBookmarked,
              ),
            ),
          ),
          value: _hideBookmarked,
          onChanged: (_) {
            setState(() => _hideBookmarked = !_hideBookmarked);
            widget.onToggleHideBookmarked!();
          },
        ),
      if (widget.onToggleHideAi != null)
        VenireSettingToggle(
          key: const ValueKey('following_hide_ai_switch'),
          title: '隐藏 AI 作品',
          description: '自动过滤标记为 AI 生成的投稿',
          leading: VenireTonalIconBadge(
            active: _hideAi,
            child: GlyphIcon(
              AppGlyphs.sparkle,
              fill: _hideAi ? 1.0 : 0.0,
              size: 18,
              color: VenireTonalIconBadge.foregroundColorOf(
                context,
                active: _hideAi,
              ),
            ),
          ),
          value: _hideAi,
          onChanged: (_) {
            setState(() => _hideAi = !_hideAi);
            widget.onToggleHideAi!();
          },
        ),
    ];

    return ListView(
      controller: widget.scrollController,
      shrinkWrap: true,
      padding: const EdgeInsets.fromLTRB(16, 4, 16, 20),
      children: [
        VenireSheetSectionHeader(
          title: '关注范围',
          trailing: hasActiveFilter
              ? M3EButton.tonal(
                  key: const ValueKey('following_filter_reset_btn'),
                  shape: M3EButtonShape.round,
                  size: M3EButtonSize.xs,
                  onPressed: _resetFilters,
                  child: const Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      GlyphIcon(AppGlyphs.refresh, size: 13),
                      SizedBox(width: 4),
                      Text('重置'),
                    ],
                  ),
                )
              : null,
        ),
        const SizedBox(height: 8),
        ConnectedButtonGroup.singleSelect<String>(
          key: const ValueKey('following_restrict_group'),
          equalWidth: true,
          size: ConnectedButtonSize.s,
          selected: _restrict,
          options: [
            for (final v in const ['all', 'public', 'private'])
              ConnectedButtonOption<String>(
                key: ValueKey('following_restrict_$v'),
                value: v,
                icon: VenireAutoGlyphIcon.fromIconData(
                  PtiloFollowingFilterButton.restrictIcon(v),
                  size: 16,
                ),
                label: Text(
                  PtiloFollowingFilterButton.restrictLabel(v),
                  maxLines: 1,
                ),
              ),
          ],
          onChanged: (v) {
            setState(() => _restrict = v);
            widget.onSelectRestrict(v);
          },
        ),
        const SizedBox(height: 18),
        const VenireSheetSectionHeader(title: '筛选与展示'),
        const SizedBox(height: 8),
        VenireSettingsToggleList(toggles: toggles),
        if (widget.onSelectQuickBarMode != null) ...[
          const SizedBox(height: 18),
          const VenireSheetSectionHeader(title: '快捷栏内容'),
          const SizedBox(height: 8),
          _FollowingQuickBarModeBentoGrid(
            selected: _quickBarMode,
            onSelect: (mode) {
              setState(() => _quickBarMode = mode);
              widget.onSelectQuickBarMode!(mode);
            },
          ),
          const SizedBox(height: 8),
          AnimatedSwitcher(
            duration: context.venireMotionDuration(VenireMotion.fastEffects),
            child: Container(
              key: ValueKey(_quickBarMode.name),
              width: double.infinity,
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
              decoration: BoxDecoration(
                color: scheme.surfaceContainer,
                borderRadius: BorderRadius.circular(12),
              ),
              child: Row(
                children: [
                  VenireAutoGlyphIcon.fromIconData(
                    _quickBarMode.icon,
                    size: 15,
                    color: scheme.primary,
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      _quickBarMode.description,
                      style: textTheme.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
        if (artists.isNotEmpty) ...[
          const SizedBox(height: 18),
          VenireSheetSectionHeader(
            title: '按画师筛选',
            badge: VenireBadge(
              label: '${artists.length} 位',
              tone: VenireTone.secondary,
              compact: true,
            ),
            trailing: _artist != null
                ? M3EButton.text(
                    size: M3EButtonSize.xs,
                    onPressed: () {
                      setState(() => _artist = null);
                      widget.onSelectArtistFilter(null);
                    },
                    child: const Text('清除'),
                  )
                : null,
          ),
          const SizedBox(height: 8),
          TextField(
            key: const ValueKey('following_artist_search'),
            controller: _searchController,
            onChanged: (v) => setState(() => _query = v),
            decoration: InputDecoration(
              isDense: true,
              filled: true,
              fillColor: scheme.surfaceContainerHigh,
              hintText: '搜索画师（共 ${artists.length} 位）',
              prefixIcon: const Padding(
                padding: EdgeInsets.only(left: 12, right: 8),
                child: GlyphIcon(AppGlyphs.search, size: 18),
              ),
              prefixIconConstraints: const BoxConstraints(
                minWidth: 38,
                minHeight: 38,
              ),
              suffixIcon: _query.isNotEmpty
                  ? Padding(
                      padding: const EdgeInsets.only(right: 4),
                      child: M3EIconButton(
                        variant: M3EIconButtonVariant.standard,
                        size: M3EIconButtonSize.xs,
                        shape: M3EIconButtonShapeVariant.round,
                        tooltip: '清空搜索',
                        icon: const GlyphIcon(AppGlyphs.close, size: 15),
                        onPressed: () {
                          _searchController.clear();
                          setState(() => _query = '');
                        },
                      ),
                    )
                  : null,
              border: OutlineInputBorder(
                borderRadius: BorderRadius.circular(999),
                borderSide: BorderSide.none,
              ),
              contentPadding: const EdgeInsets.symmetric(
                horizontal: 14,
                vertical: 10,
              ),
            ),
          ),
          const SizedBox(height: 10),
          M3EList(
            itemCount: shown.length + 1,
            outerRadius: 18,
            innerRadius: 4,
            onTap: (index) {
              if (index == 0) {
                setState(() => _artist = null);
                widget.onSelectArtistFilter(null);
                return;
              }
              final artist = shown[index - 1];
              final next = _artist == artist.id ? null : artist.id;
              setState(() => _artist = next);
              widget.onSelectArtistFilter(next);
            },
            itemBuilder: (context, index) {
              if (index == 0) {
                final allSelected = _artist == null;
                return M3EListItem(
                  key: const ValueKey('following_rail_all_artists'),
                  selected: allSelected,
                  leading: M3ERadio<String?>(
                    value: null,
                    groupValue: _artist,
                    onChanged: (_) {
                      setState(() => _artist = null);
                      widget.onSelectArtistFilter(null);
                    },
                  ),
                  headline: '${t.ptilo.all} (${artists.length})',
                );
              }
              final a = shown[index - 1];
              final selected = _artist == a.id;
              return GestureDetector(
                onLongPress: () {
                  Navigator.of(widget.sheetContext).pop();
                  widget.onOpenArtistBubble(a.id, a.name);
                },
                child: M3EListItem(
                  key: ValueKey('following_rail_artist_${a.id}'),
                  selected: selected,
                  leading: PtiloAvatarImage(
                    url: a.avatarUrl,
                    name: a.name,
                    client: widget.controller.client,
                    size: 32,
                  ),
                  headline: a.name,
                  trailing: VenireBadge(
                    label: '${a.count}',
                    tone: selected ? VenireTone.primary : VenireTone.neutral,
                    compact: true,
                  ),
                ),
              );
            },
          ),
        ],
      ],
    );
  }
}



class _FollowingQuickBarModeBentoGrid extends StatelessWidget {
  const _FollowingQuickBarModeBentoGrid({
    required this.selected,
    required this.onSelect,
  });

  final PtiloFollowingQuickBarMode selected;
  final ValueChanged<PtiloFollowingQuickBarMode> onSelect;

  Widget _buildTile(BuildContext context, PtiloFollowingQuickBarMode mode) {
    final scheme = Theme.of(context).colorScheme;
    final energy = Theme.of(context).extension<VenireEnergyTheme>();
    final isSelected = mode == selected;
    final isEnergySelected = energy != null && isSelected;
    final bg = isEnergySelected
        ? scheme.primary
        : (isSelected
              ? scheme.primaryContainer
              : (energy != null
                    ? scheme.surfaceContainer
                    : scheme.surfaceContainerHigh));
    final fg = isEnergySelected
        ? scheme.onPrimary
        : (isSelected ? scheme.onPrimaryContainer : scheme.onSurface);
    final iconColor = isEnergySelected
        ? scheme.onPrimary
        : (isSelected ? scheme.onPrimaryContainer : scheme.onSurfaceVariant);

    return VenireInteractiveSurface(
      key: ValueKey('following_sheet_quick_mode_${mode.name}'),
      onTap: () => onSelect(mode),
      radius: isSelected ? 22 : 14,
      pressedRadius: 10,
      color: bg,
      side: energy != null && !isSelected
          ? BorderSide(color: scheme.outlineVariant)
          : BorderSide.none,
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 11),
      child: Row(
        children: [
          VenireAutoGlyphIcon.fromIconData(
            mode.icon,
            size: 17,
            color: iconColor,
          ),
          const SizedBox(width: 8),
          Expanded(
            child: Text(
              mode.label,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: Theme.of(context).textTheme.labelLarge?.copyWith(
                color: fg,
                fontWeight: isSelected ? FontWeight.w700 : FontWeight.w600,
              ),
            ),
          ),
          if (isSelected) ...[
            const SizedBox(width: 4),
            GlyphIcon(AppGlyphs.check, size: 15, color: fg),
          ],
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    const modes = PtiloFollowingQuickBarMode.values;
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        Row(
          children: [
            Expanded(child: _buildTile(context, modes[0])),
            const SizedBox(width: 8),
            Expanded(child: _buildTile(context, modes[1])),
          ],
        ),
        const SizedBox(height: 8),
        Row(
          children: [
            Expanded(child: _buildTile(context, modes[2])),
            const SizedBox(width: 8),
            Expanded(child: _buildTile(context, modes[3])),
          ],
        ),
        const SizedBox(height: 8),
        SizedBox(
          width: double.infinity,
          child: _buildTile(context, modes[4]),
        ),
      ],
    );
  }
}
