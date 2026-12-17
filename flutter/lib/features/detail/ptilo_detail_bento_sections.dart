import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'ptilo_detail_dictionary_helper.dart';
import 'ptilo_detail_tag_auto_pack.dart';
import 'translation/ptilo_detail_translation_scope.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_side_detail_settings.dart';
import 'package:ptilo_flutter/features/detail/ptilo_tag_category_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_external_detail_widgets.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_tag_action_menu.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/detail/ptilo_detail_preview_works_card.dart';

/// CMP 基线「作品标签」Bento 卡（对齐原版 `PtiloTagCollection` + `DetailExpressiveTagChip` + `PtiloTagSelectionActions`）：
/// - 按 收藏 > 屏蔽 > 普通 稳定排序（大小写与首尾空格不敏感），区分三态图标与超椭圆圆角形变；
/// - 单击/长按/右键/Shift+F10/无障碍打开标签菜单，桌面悬停提供快捷复制（1400ms 对勾反馈）；
/// - 支持「多选」切换（40dp 最小触控高度、1dp 可选态描边、2dp 选中态描边 + 勾选图标入场）与批量操作（走 Rust `tags.plan_batch_actions` 剔除冗余项）；
/// - 支持「收起 / 展开」切换，并在切换作品（`widget.tags` 变化）时自动清理失效选中项。
class PtiloDetailTagsBentoCard extends StatefulWidget {
  const PtiloDetailTagsBentoCard({
    super.key,
    required this.tags,
    required this.onTapTag,
    this.title = '作品标签',
    this.favoriteTags = const {},
    this.mutedTags = const {},
    this.onToggleFavoriteTag,
    this.onToggleMuteTag,
    this.onSearchTagFromMenu,
    this.onInspectTagMeaning,
    this.client,
    this.settingsStore,
  });

  final List<String> tags;
  final ValueChanged<String> onTapTag;
  final String title;
  final Set<String> favoriteTags;
  final Set<String> mutedTags;
  final ValueChanged<String>? onToggleFavoriteTag;
  final ValueChanged<String>? onToggleMuteTag;
  final ValueChanged<String>? onSearchTagFromMenu;
  final ValueChanged<String>? onInspectTagMeaning;
  final PtiloCoreClient? client;

  /// When provided, the card starts in grouped mode according to the
  /// detail-page preference and follows later changes.
  final PtiloSettingsStore? settingsStore;

  @override
  State<PtiloDetailTagsBentoCard> createState() =>
      _PtiloDetailTagsBentoCardState();
}

class _PtiloDetailTagsBentoCardState extends State<PtiloDetailTagsBentoCard> {
  bool _multiSelectMode = false;
  bool _collapsed = false;
  bool _groupByCategory = false;

  /// Once the user taps the pill, the manual choice wins over the preference.
  bool _groupTouched = false;

  @override
  void initState() {
    super.initState();
    _groupByCategory = loadPtiloDetailTagsGroupByCategory(widget.settingsStore);
    widget.settingsStore?.addListener(_syncGroupFromStore);
  }

  @override
  void dispose() {
    widget.settingsStore?.removeListener(_syncGroupFromStore);
    super.dispose();
  }

  void _syncGroupFromStore() {
    if (!mounted || _groupTouched) return;
    final next = loadPtiloDetailTagsGroupByCategory(widget.settingsStore);
    if (next != _groupByCategory) {
      setState(() => _groupByCategory = next);
    }
  }

  final Set<String> _selectedTags = <String>{};
  String? _batchFeedback;

  @override
  void didUpdateWidget(covariant PtiloDetailTagsBentoCard oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.settingsStore != widget.settingsStore) {
      oldWidget.settingsStore?.removeListener(_syncGroupFromStore);
      widget.settingsStore?.addListener(_syncGroupFromStore);
      _groupTouched = false;
      _groupByCategory = loadPtiloDetailTagsGroupByCategory(
        widget.settingsStore,
      );
    }
    if (_selectedTags.isEmpty) return;
    final available = widget.tags.map((t) => t.trim()).toSet();
    final before = _selectedTags.length;
    _selectedTags.removeWhere((tag) => !available.contains(tag.trim()));
    if (_selectedTags.length != before) {
      _batchFeedback = null;
    }
  }

  Set<String> get _normalizedFavoriteKeys => widget.favoriteTags
      .map((t) => t.trim().toLowerCase())
      .where((t) => t.isNotEmpty)
      .toSet();

  Set<String> get _normalizedMutedKeys => widget.mutedTags
      .map((t) => t.trim().toLowerCase())
      .where((t) => t.isNotEmpty)
      .toSet();

  void _toggleTagSelection(String tag) {
    setState(() {
      if (!_multiSelectMode) _multiSelectMode = true;
      if (!_selectedTags.remove(tag)) {
        _selectedTags.add(tag);
      }
      _batchFeedback = null;
    });
  }

  void _clearSelection() {
    setState(() {
      _selectedTags.clear();
      _batchFeedback = null;
    });
  }

  Future<Map<String, Object?>> _planBatch() async {
    final selected = _selectedTags.toList(growable: false);
    if (widget.client != null) {
      try {
        return await widget.client!.planTagBatchActionsRust(
          selectedTags: selected,
          favoriteTags: widget.favoriteTags.toList(growable: false),
          mutedTags: widget.mutedTags.toList(growable: false),
        );
      } catch (_) {}
    }
    final favKeys = _normalizedFavoriteKeys;
    final mutedKeys = _normalizedMutedKeys;
    return {
      'normalizedTags': selected,
      'toFavorite': [
        for (final t in selected)
          if (!favKeys.contains(t.trim().toLowerCase())) t,
      ],
      'toMute': [
        for (final t in selected)
          if (!mutedKeys.contains(t.trim().toLowerCase())) t,
      ],
      'copyText': selected.join('\n'),
      'searchQuery': selected.join(' '),
    };
  }

  Future<void> _batchFavorite() async {
    if (_selectedTags.isEmpty) return;
    final plan = await _planBatch();
    final toFav = (plan['toFavorite'] as List<Object?>? ?? const [])
        .whereType<String>()
        .toList(growable: false);
    for (final tag in toFav) {
      widget.onToggleFavoriteTag?.call(tag);
    }
    if (!mounted) return;
    setState(() {
      _batchFeedback = toFav.isEmpty ? '所选均已收藏' : '已收藏 ${toFav.length} 个';
    });
  }

  Future<void> _batchMute() async {
    if (_selectedTags.isEmpty) return;
    final plan = await _planBatch();
    final toMute = (plan['toMute'] as List<Object?>? ?? const [])
        .whereType<String>()
        .toList(growable: false);
    for (final tag in toMute) {
      widget.onToggleMuteTag?.call(tag);
    }
    if (!mounted) return;
    setState(() {
      _batchFeedback = toMute.isEmpty ? '所选均已屏蔽' : '已屏蔽 ${toMute.length} 个';
    });
  }

  Future<void> _batchCopy() async {
    if (_selectedTags.isEmpty) return;
    final plan = await _planBatch();
    final text = (plan['copyText'] as String?) ?? _selectedTags.join('\n');
    if (text.isNotEmpty) {
      await Clipboard.setData(ClipboardData(text: text));
    }
    if (!mounted) return;
    setState(() {
      _batchFeedback = '已复制 ${_selectedTags.length} 个';
    });
  }

  Future<void> _batchSearch() async {
    if (_selectedTags.isEmpty) return;
    final plan = await _planBatch();
    final query = (plan['searchQuery'] as String?) ?? _selectedTags.join(' ');
    if (query.isNotEmpty) {
      setState(() {
        _multiSelectMode = false;
        _selectedTags.clear();
        _batchFeedback = null;
      });
      (widget.onSearchTagFromMenu ?? widget.onTapTag)(query);
    }
  }

  List<_TagCategorySection> _groupTagsByCategory(
    BuildContext context,
    List<ClassifiedCardTag> tags,
  ) {
    final buckets = <String, List<ClassifiedCardTag>>{};
    for (final tag in tags) {
      final tokens = ptiloSortTagCategories(
        PtiloDetailTranslationScope.categoryTokens(context, tag.name),
      );
      final key = tokens.isEmpty ? '' : tokens.first;
      buckets.putIfAbsent(key, () => <ClassifiedCardTag>[]).add(tag);
    }
    final ordered = <_TagCategorySection>[];
    for (final token in ptiloTagCategoryDisplayOrder) {
      final items = buckets.remove(token);
      if (items != null && items.isNotEmpty) {
        ordered.add(_TagCategorySection(token: token, tags: items));
      }
    }
    for (final entry in buckets.entries) {
      if (entry.value.isEmpty) continue;
      ordered.add(_TagCategorySection(token: entry.key, tags: entry.value));
    }
    return ordered;
  }

  Widget _buildTagChip(BuildContext context, ClassifiedCardTag classified) {
    final tag = classified.name;
    final label = PtiloDetailTranslationScope.displayTag(context, tag);
    final selected = _selectedTags.contains(tag);
    final isFav = classified.kind == TagHighlightKind.favorite;
    final isMuted = classified.kind == TagHighlightKind.blocked;
    final scopeInspect = PtiloDetailDictionaryScope.maybeOf(context);
    final VoidCallback? onMeaning = widget.onInspectTagMeaning != null
        ? () => widget.onInspectTagMeaning!(tag)
        : (scopeInspect == null ? null : () => scopeInspect(tag));
    return PtiloTagMenuRegion(
      tag: tag,
      isFavorite: isFav,
      isMuted: isMuted,
      isSelected: selected,
      multiSelectMode: _multiSelectMode,
      openMenuOnTap: true,
      onTapDirect: () => widget.onTapTag(tag),
      onToggleFavorite: widget.onToggleFavoriteTag == null
          ? null
          : () => widget.onToggleFavoriteTag!(tag),
      onToggleMute: widget.onToggleMuteTag == null
          ? null
          : () => widget.onToggleMuteTag!(tag),
      onSearchTagFromMenu: widget.onSearchTagFromMenu ?? widget.onTapTag,
      onToggleSelection: () => _toggleTagSelection(tag),
      onInspectMeaning: onMeaning,
      child: _DetailExpressiveTagChip(
        rawTag: tag,
        displayLabel: label,
        kind: classified.kind,
        selectable: _multiSelectMode,
        selected: selected,
        // Grouped view already shows the category icon in the section header;
        // repeating it on every chip is noise.
        categoryTokens: _groupByCategory
            ? const <String>[]
            : PtiloDetailTranslationScope.categoryTokens(context, tag),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final reduceMotion = MediaQuery.disableAnimationsOf(context);
    final favoriteKeys = _normalizedFavoriteKeys;
    final mutedKeys = _normalizedMutedKeys;
    final sortedTags = classifyAndSortCardTags(
      tags: widget.tags,
      favoriteTags: favoriteKeys,
      blockedTags: mutedKeys,
    );
    final hasSelection = _selectedTags.isNotEmpty;
    final statusBase = hasSelection
        ? '已选 ${_selectedTags.length} 个标签'
        : '点选要操作的标签';
    final statusText = _batchFeedback != null
        ? '$statusBase · $_batchFeedback'
        : statusBase;

    return DetailBentoSurface(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          DetailBentoSectionHeader(
            title: widget.title,
            countText: _multiSelectMode && hasSelection
                ? '${_selectedTags.length}/${sortedTags.length}'
                : '${sortedTags.length}',
            trailing: [
              DetailMiniPill(
                key: const ValueKey('ptilo_detail_tags_multiselect_pill'),
                label: _multiSelectMode ? '完成' : '多选',
                highlighted: _multiSelectMode,
                onTap: () => setState(() {
                  _multiSelectMode = !_multiSelectMode;
                  if (!_multiSelectMode) {
                    _selectedTags.clear();
                    _batchFeedback = null;
                  }
                }),
              ),
              DetailMiniPill(
                key: const ValueKey('ptilo_detail_tags_group_pill'),
                label: _groupByCategory
                    ? context.t.ptilo.tag_dict_grouping_on
                    : context.t.ptilo.tag_dict_group_by_category,
                leadingIcon: Icons.category_outlined,
                highlighted: _groupByCategory,
                onTap: () => setState(() {
                  _groupTouched = true;
                  _groupByCategory = !_groupByCategory;
                }),
              ),
              DetailMiniPill(
                key: const ValueKey('ptilo_detail_tags_collapse_pill'),
                label: _collapsed ? '展开' : '收起',
                trailingIcon: _collapsed
                    ? Icons.keyboard_arrow_down_rounded
                    : Icons.keyboard_arrow_up_rounded,
                highlighted: !_collapsed,
                onTap: () => setState(() => _collapsed = !_collapsed),
              ),
            ],
          ),
          if (!_collapsed) ...[
            const SizedBox(height: 10),
            if (!_groupByCategory)
              Wrap(
                spacing: 6,
                runSpacing: 6,
                children: [
                  for (final classified in sortedTags)
                    _buildTagChip(context, classified),
                ],
              )
            else
              PtiloDetailTagCategoryAutoPack(
                selectable: _multiSelectMode,
                sections: [
                  for (final section in _groupTagsByCategory(
                    context,
                    sortedTags,
                  ))
                    PtiloTagAutoPackSectionData(
                      token: section.token,
                      headerLabel: section.token.isEmpty
                          ? context.t.ptilo.tag_dict_group_uncategorized
                          : ptiloTagCategoryInfo(context, section.token).label,
                      count: section.tags.length,
                      chipDisplayLabels: [
                        for (final classified in section.tags)
                          PtiloDetailTranslationScope.displayTag(
                            context,
                            classified.name,
                          ).trim().replaceFirst(RegExp(r'^#+\s*'), ''),
                      ],
                      chipHasOriginBadge: [
                        for (final classified in section.tags)
                          PtiloDetailTranslationScope.originOf(
                                context,
                                classified.name,
                              ) !=
                              null,
                      ],
                      headerWidget: _CategoryGroupHeader(
                        token: section.token,
                        count: section.tags.length,
                      ),
                      chipWidgets: [
                        for (final classified in section.tags)
                          _buildTagChip(context, classified),
                      ],
                    ),
                ],
              ),
            AnimatedSize(
              duration: reduceMotion
                  ? Duration.zero
                  : VenireMotion.defaultEffects,
              curve: VenireMotion.fastSpatialCurve,
              alignment: Alignment.topCenter,
              child: _multiSelectMode
                  ? Padding(
                      padding: const EdgeInsets.only(top: 10),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            key: const ValueKey(
                              'ptilo_detail_tags_selection_status',
                            ),
                            children: [
                              Expanded(
                                child: Semantics(
                                  liveRegion: true,
                                  child: Text(
                                    statusText,
                                    maxLines: 2,
                                    overflow: TextOverflow.ellipsis,
                                    style: Theme.of(context)
                                        .textTheme
                                        .labelMedium
                                        ?.copyWith(
                                          color: scheme.onSurfaceVariant,
                                        ),
                                  ),
                                ),
                              ),
                              if (hasSelection)
                                TextButton(
                                  key: const ValueKey(
                                    'ptilo_detail_tags_clear_selection',
                                  ),
                                  style: TextButton.styleFrom(
                                    visualDensity: VisualDensity.compact,
                                    padding: const EdgeInsets.symmetric(
                                      horizontal: 8,
                                      vertical: 2,
                                    ),
                                    minimumSize: const Size(0, 28),
                                  ),
                                  onPressed: _clearSelection,
                                  child: const Text('清空'),
                                ),
                            ],
                          ),
                          const SizedBox(height: 6),
                          Opacity(
                            opacity: hasSelection ? 1.0 : 0.48,
                            child: Wrap(
                              key: const ValueKey(
                                'ptilo_detail_tags_batch_bar',
                              ),
                              spacing: 6,
                              runSpacing: 6,
                              children: [
                                DetailMiniPill(
                                  label: '合并搜索',
                                  leadingIcon: Icons.search_rounded,
                                  highlighted: hasSelection,
                                  onTap: hasSelection ? _batchSearch : null,
                                ),
                                DetailMiniPill(
                                  label: '批量收藏',
                                  leadingIcon: Icons.favorite_outline_rounded,
                                  onTap: hasSelection ? _batchFavorite : null,
                                ),
                                DetailMiniPill(
                                  label: '批量屏蔽',
                                  leadingIcon: Icons.do_not_disturb_on_outlined,
                                  onTap: hasSelection ? _batchMute : null,
                                ),
                                DetailMiniPill(
                                  label: '批量复制',
                                  leadingIcon: Icons.content_copy_rounded,
                                  onTap: hasSelection ? _batchCopy : null,
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    )
                  : const SizedBox.shrink(),
            ),
          ],
        ],
      ),
    );
  }
}

/// 对齐原版 CMP `DetailExpressiveTagChip` + `PtiloTagStatusVisuals` 的 M3E 标签胶囊：
/// - 超椭圆（`RoundedSuperellipseBorder`）+ 临界阻尼弹簧圆角形变（收藏 18->12、普通 8->6、屏蔽 5->3，按压微收，禁用悬停弹跳）；
/// - 8% content color M3E 悬停状态层 + 非多选态桌面悬停内联复制按钮（点击后切换 1400ms 对勾反馈）；
/// - 多选态最小高度 40dp + 未选 1dp `outlineVariant` 描边 + 选中 2dp 强调描边与勾选图标弹性入场，保留收藏/屏蔽语义色。
class _DetailExpressiveTagChip extends StatefulWidget {
  const _DetailExpressiveTagChip({
    required this.rawTag,
    required this.displayLabel,
    required this.kind,
    required this.selectable,
    required this.selected,
    this.categoryTokens = const [],
  });

  final String rawTag;
  final String displayLabel;
  final TagHighlightKind kind;
  final bool selectable;
  final bool selected;

  /// 词典分类 token（`character`/`game`/`anime` …）；为空时不显示分类徽标。
  final List<String> categoryTokens;

  @override
  State<_DetailExpressiveTagChip> createState() =>
      _DetailExpressiveTagChipState();
}

class _DetailExpressiveTagChipState extends State<_DetailExpressiveTagChip> {
  final LayerLink _layerLink = LayerLink();
  final OverlayPortalController _popoverController = OverlayPortalController();
  bool _chipHovered = false;
  bool _bubbleHovered = false;
  bool _pressed = false;
  bool _justCopied = false;
  bool _showBelow = false;
  Timer? _copyTimer;
  Timer? _hoverExitTimer;

  String get _cleanTag =>
      widget.rawTag.trim().replaceFirst(RegExp(r'^#+'), '').trim();

  String get _cleanDisplayLabel {
    final trimmed = widget.displayLabel.trim();
    return trimmed.replaceFirst(RegExp(r'^#+\s*'), '');
  }

  bool get _shouldShowPopover =>
      (!widget.selectable && (_chipHovered || _bubbleHovered)) || _justCopied;

  @override
  void didUpdateWidget(covariant _DetailExpressiveTagChip oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.selectable && _popoverController.isShowing) {
      _chipHovered = false;
      _bubbleHovered = false;
      _justCopied = false;
      _copyTimer?.cancel();
      _hoverExitTimer?.cancel();
      _popoverController.hide();
    }
  }

  @override
  void dispose() {
    _copyTimer?.cancel();
    _hoverExitTimer?.cancel();
    super.dispose();
  }

  void _syncPopover() {
    if (!mounted) return;
    if (_shouldShowPopover) {
      final box = context.findRenderObject() as RenderBox?;
      if (box != null && box.hasSize) {
        final topLeft = box.localToGlobal(Offset.zero);
        _showBelow = topLeft.dy < 64.0;
      }
      if (!_popoverController.isShowing) {
        _popoverController.show();
      }
    } else if (_popoverController.isShowing) {
      _popoverController.hide();
    }
  }

  void _scheduleHoverCheck() {
    _hoverExitTimer?.cancel();
    _hoverExitTimer = Timer(const Duration(milliseconds: 90), () {
      if (!mounted) return;
      _syncPopover();
    });
  }

  void _copyTag() {
    final clean = _cleanTag;
    if (clean.isEmpty) return;
    unawaited(Clipboard.setData(ClipboardData(text: clean)));
    setState(() => _justCopied = true);
    _syncPopover();
    _copyTimer?.cancel();
    _copyTimer = Timer(const Duration(milliseconds: 1400), () {
      if (mounted) {
        setState(() => _justCopied = false);
        _syncPopover();
      }
    });
  }

  Widget _buildFloatingCopyBubble(
    BuildContext context,
    Color fg,
    Color accent,
    String cleanTag,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final reduceMotion = MediaQuery.disableAnimationsOf(context);
    return CompositedTransformFollower(
      link: _layerLink,
      showWhenUnlinked: false,
      targetAnchor: _showBelow ? Alignment.bottomCenter : Alignment.topCenter,
      followerAnchor: _showBelow ? Alignment.topCenter : Alignment.bottomCenter,
      offset: Offset(0, _showBelow ? 6 : -6),
      child: MouseRegion(
        cursor: SystemMouseCursors.click,
        onEnter: (_) {
          _hoverExitTimer?.cancel();
          if (!_bubbleHovered) {
            setState(() => _bubbleHovered = true);
          }
          _syncPopover();
        },
        onExit: (_) {
          if (_bubbleHovered) {
            setState(() => _bubbleHovered = false);
          }
          _scheduleHoverCheck();
        },
        child: TweenAnimationBuilder<double>(
          duration: reduceMotion ? Duration.zero : VenireMotion.fastEffects,
          curve: VenireMotion.fastSpatialCurve,
          tween: Tween(begin: 0.92, end: 1.0),
          builder: (context, scale, child) => Transform.scale(
            scale: scale,
            alignment: _showBelow
                ? Alignment.topCenter
                : Alignment.bottomCenter,
            child: child,
          ),
          child: Material(
            color: scheme.surfaceContainerHigh,
            elevation: 4,
            shadowColor: scheme.shadow.withValues(alpha: 0.24),
            shape: StadiumBorder(
              side: BorderSide(
                color: _justCopied
                    ? accent.withValues(alpha: 0.65)
                    : scheme.outlineVariant.withValues(alpha: 0.65),
              ),
            ),
            clipBehavior: Clip.antiAlias,
            child: InkWell(
              key: ValueKey('ptilo_tag_hover_copy_$cleanTag'),
              onTap: _copyTag,
              child: Padding(
                padding: const EdgeInsets.symmetric(
                  horizontal: 10,
                  vertical: 6,
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    VenireAutoGlyphIcon.fromIconData(
                      _justCopied
                          ? Icons.check_rounded
                          : Icons.content_copy_rounded,
                      size: 13,
                      color: _justCopied ? accent : scheme.onSurface,
                    ),
                    const SizedBox(width: 4),
                    Text(
                      _justCopied ? '已复制' : '复制',
                      style: Theme.of(context).textTheme.labelSmall?.copyWith(
                        color: _justCopied ? accent : scheme.onSurface,
                        fontWeight: FontWeight.w600,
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

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final reduceMotion = MediaQuery.disableAnimationsOf(context);
    final shapeDuration = reduceMotion
        ? Duration.zero
        : VenireMotion.defaultEffects;
    final effectDuration = reduceMotion
        ? Duration.zero
        : VenireMotion.fastEffects;

    final checked = widget.selectable && widget.selected;
    final baseRadius = switch (widget.kind) {
      TagHighlightKind.favorite => checked ? 12.0 : 18.0,
      TagHighlightKind.normal => checked ? 6.0 : 8.0,
      TagHighlightKind.blocked => checked ? 3.0 : 5.0,
    };
    final targetRadius = _pressed
        ? (baseRadius - 2.0).clamp(2.0, 18.0)
        : baseRadius;

    final (baseBg, fg, accent) = switch (widget.kind) {
      TagHighlightKind.favorite => (
        scheme.tertiaryContainer,
        scheme.onTertiaryContainer,
        scheme.tertiary,
      ),
      TagHighlightKind.blocked => (
        scheme.errorContainer,
        scheme.onErrorContainer,
        scheme.error,
      ),
      TagHighlightKind.normal =>
        checked
            ? (
                scheme.primaryContainer,
                scheme.onPrimaryContainer,
                scheme.primary,
              )
            : (
                scheme.surfaceContainerHigh,
                scheme.onSurfaceVariant,
                scheme.primary,
              ),
    };

    final bgColor = (_chipHovered || _bubbleHovered)
        ? Color.alphaBlend(fg.withValues(alpha: 0.08), baseBg)
        : baseBg;

    final BorderSide borderSide;
    if (checked) {
      borderSide = BorderSide(color: fg, width: 2.0);
    } else if (widget.kind == TagHighlightKind.blocked) {
      borderSide = BorderSide(color: accent, width: 1.0);
    } else if (widget.selectable) {
      borderSide = BorderSide(color: scheme.outlineVariant, width: 1.0);
    } else {
      borderSide = BorderSide.none;
    }

    final labelStyle = Theme.of(context).textTheme.labelSmall
        ?.copyWith(color: fg, fontWeight: FontWeight.w600);
    final cleanTag = _cleanTag;
    final origin = PtiloDetailTranslationScope.originOf(context, widget.rawTag);

    return CompositedTransformTarget(
      link: _layerLink,
      child: OverlayPortal(
        controller: _popoverController,
        overlayChildBuilder: (overlayContext) => Align(
          alignment: Alignment.topLeft,
          child: _buildFloatingCopyBubble(overlayContext, fg, accent, cleanTag),
        ),
        child: MouseRegion(
          cursor: SystemMouseCursors.click,
          onEnter: (_) {
            _hoverExitTimer?.cancel();
            if (!_chipHovered) setState(() => _chipHovered = true);
            _syncPopover();
          },
          onExit: (_) {
            if (_chipHovered) setState(() => _chipHovered = false);
            _scheduleHoverCheck();
          },
          child: Listener(
            onPointerDown: (_) {
              if (!_pressed) setState(() => _pressed = true);
            },
            onPointerUp: (_) {
              if (_pressed) setState(() => _pressed = false);
            },
            onPointerCancel: (_) {
              if (_pressed) setState(() => _pressed = false);
            },
            child: AnimatedContainer(
              key: ValueKey('ptilo_detail_tag_chip_$cleanTag'),
              duration: shapeDuration,
              curve: VenireMotion.fastSpatialCurve,
              constraints: BoxConstraints(
                minHeight: widget.selectable ? 40.0 : 0.0,
              ),
              decoration: ShapeDecoration(
                color: bgColor,
                shape: RoundedSuperellipseBorder(
                  borderRadius: BorderRadius.circular(targetRadius),
                  side: borderSide,
                ),
              ),
              padding: const EdgeInsets.symmetric(horizontal: 11, vertical: 6),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.center,
                children: [
                  switch (widget.kind) {
                    TagHighlightKind.favorite => GlyphIcon(
                      AppGlyphs.heart,
                      fill: 1.0,
                      key: ValueKey('ptilo_tag_mark_fav_$cleanTag'),
                      size: 13,
                      color: fg,
                    ),
                    TagHighlightKind.blocked => GlyphIcon(
                      AppGlyphs.block,
                      fill: 1.0,
                      key: ValueKey('ptilo_tag_mark_blocked_$cleanTag'),
                      size: 13,
                      color: fg,
                    ),
                    TagHighlightKind.normal => ExcludeSemantics(
                      child: Text('#', style: labelStyle),
                    ),
                  },
                  const SizedBox(width: 3),
                  Flexible(
                    child: Text(
                      _cleanDisplayLabel,
                      softWrap: true,
                      style: labelStyle,
                    ),
                  ),
                  if (widget.categoryTokens.isNotEmpty) ...[
                    const SizedBox(width: 3),
                    PtiloTagCategoryMark(
                      tokens: widget.categoryTokens,
                      color: fg,
                      debugKeySuffix: cleanTag,
                    ),
                  ],
                  if (origin != null) ...[
                    const SizedBox(width: 3),
                    PtiloTagOriginBadge(origin: origin, color: fg),
                  ],
                  AnimatedSize(
                    duration: effectDuration,
                    curve: VenireMotion.fastSpatialCurve,
                    child: AnimatedSwitcher(
                      duration: effectDuration,
                      switchInCurve: VenireMotion.fastSpatialCurve,
                      switchOutCurve: VenireMotion.fastSpatialCurve,
                      transitionBuilder: (child, animation) => FadeTransition(
                        opacity: animation,
                        child: ScaleTransition(scale: animation, child: child),
                      ),
                      child: checked
                          ? Padding(
                              key: ValueKey(
                                'ptilo_tag_selected_check_$cleanTag',
                              ),
                              padding: const EdgeInsets.only(left: 4),
                              child: GlyphIcon(
                                AppGlyphs.check,
                                size: 13,
                                color: fg,
                              ),
                            )
                          : const SizedBox.shrink(
                              key: ValueKey('ptilo_tag_selected_check_empty'),
                            ),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

@immutable
final class _TagCategorySection {
  const _TagCategorySection({required this.token, required this.tags});

  /// Empty string means the dictionary has no classification for these tags.
  final String token;
  final List<ClassifiedCardTag> tags;
}

class _CategoryGroupHeader extends StatelessWidget {
  const _CategoryGroupHeader({required this.token, required this.count});

  final String token;
  final int count;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final l10n = context.t.ptilo;
    final info = token.isEmpty ? null : ptiloTagCategoryInfo(context, token);
    final color = info == null
        ? scheme.onSurfaceVariant
        : ptiloTagCategoryColor(scheme, info.tone);
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Icon(info?.icon ?? Icons.label_outline_rounded, size: 13, color: color),
        const SizedBox(width: 4),
        Text(
          info?.label ?? l10n.tag_dict_group_uncategorized,
          style: tt.labelSmall?.copyWith(
            color: color,
            fontWeight: FontWeight.w700,
          ),
        ),
        const SizedBox(width: 4),
        Text(
          '$count',
          style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
        ),
      ],
    );
  }
}

/// CMP 基线「统计数据 + 简介」Bento 卡（所有元信息胶囊均支持点击复制 + 一键跳转原网址）。
class PtiloDetailStatsCaptionCard extends StatefulWidget {
  const PtiloDetailStatsCaptionCard({
    super.key,
    required this.artwork,
    required this.totalPages,
    required this.caption,
    this.dtextMarkdown,
    this.onTapLink,
    this.onOpenOriginalUrl,
  });

  final PtiloArtworkItem artwork;
  final int totalPages;
  final String caption;
  final String? dtextMarkdown;
  final ValueChanged<String>? onTapLink;
  final VoidCallback? onOpenOriginalUrl;

  @override
  State<PtiloDetailStatsCaptionCard> createState() =>
      _PtiloDetailStatsCaptionCardState();
}

class _PtiloDetailStatsCaptionCardState
    extends State<PtiloDetailStatsCaptionCard> {
  String? _copiedKey;
  Timer? _copyTimer;

  @override
  void dispose() {
    _copyTimer?.cancel();
    super.dispose();
  }

  void _copyValue(String key, String text) {
    final trimmed = text.trim();
    if (trimmed.isEmpty) return;
    unawaited(Clipboard.setData(ClipboardData(text: trimmed)));
    setState(() => _copiedKey = key);
    _copyTimer?.cancel();
    _copyTimer = Timer(const Duration(milliseconds: 1400), () {
      if (mounted && _copiedKey == key) {
        setState(() => _copiedKey = null);
      }
    });
  }

  Widget _buildCopyablePill({
    required String copyKey,
    required String label,
    required String copyText,
    bool highlighted = false,
    bool showCopyIcon = false,
  }) {
    final isCopied = _copiedKey == copyKey;
    return Tooltip(
      message: isCopied ? '已复制' : '点击复制 $copyText',
      child: DetailMiniPill(
        key: ValueKey('ptilo_detail_stat_copy_$copyKey'),
        label: label,
        highlighted: highlighted || isCopied,
        trailingIcon: isCopied
            ? Icons.check_rounded
            : (showCopyIcon ? Icons.content_copy_rounded : null),
        onTap: () => _copyValue(copyKey, copyText),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final artwork = widget.artwork;
    final translatedCaption = PtiloDetailTranslationScope.display(
      context,
      widget.caption.trim(),
    );
    final hasDtext =
        translatedCaption == widget.caption.trim() &&
        widget.dtextMarkdown != null &&
        widget.dtextMarkdown!.trim().isNotEmpty;
    final resolutionText = '${artwork.width}×${artwork.height}';
    final pagesText = '${widget.totalPages}P';

    return DetailBentoSurface(
      key: const ValueKey('ptilo_detail_stats_caption_card'),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: [
              _buildCopyablePill(
                copyKey: 'bookmarks',
                label: context.t.ptilo.detail_bookmark_count(
                  count: artwork.bookmarkCount,
                ),
                copyText: '${artwork.bookmarkCount}',
                highlighted: true,
              ),
              if (artwork.totalViews > 0)
                _buildCopyablePill(
                  copyKey: 'views',
                  label: context.t.ptilo.detail_view_count(
                    count: artwork.totalViews,
                  ),
                  copyText: '${artwork.totalViews}',
                ),
              _buildCopyablePill(
                copyKey: 'pages',
                label: pagesText,
                copyText: pagesText,
                highlighted: true,
              ),
              _buildCopyablePill(
                copyKey: 'resolution',
                label: resolutionText,
                copyText: resolutionText,
              ),
              _buildCopyablePill(
                copyKey: 'id',
                label: '#${artwork.id}',
                copyText: artwork.id,
                showCopyIcon: true,
              ),
              if (widget.onOpenOriginalUrl != null)
                Tooltip(
                  message: '在浏览器中打开原网址',
                  child: DetailMiniPill(
                    key: const ValueKey('ptilo_detail_stats_open_original_url'),
                    label: '原网址',
                    leadingIcon: Icons.open_in_new_rounded,
                    highlighted: true,
                    onTap: widget.onOpenOriginalUrl,
                  ),
                ),
            ],
          ),
          if (hasDtext) ...[
            const SizedBox(height: 8),
            PtiloDtextRichView(
              key: const ValueKey('ptilo_detail_caption_dtext'),
              markdown: widget.dtextMarkdown!.trim(),
              onTapLink: widget.onTapLink,
              maxLines: 6,
            ),
          ] else if (widget.caption.trim().isNotEmpty) ...[
            const SizedBox(height: 8),
            SelectionArea(
              child: Text(
                translatedCaption,
                maxLines: 3,
                overflow: TextOverflow.ellipsis,
                style: Theme.of(context).textTheme.bodySmall
                    ?.copyWith(color: scheme.onSurface),
              ),
            ),
          ],
        ],
      ),
    );
  }
}

/// 1:1 复刻 CMP `InspectorCommentStrip`（支持紧凑单行横向翻阅 & 空间充足时自动平滑长高为可内部滚动多条评论列表）。
class PtiloDetailCommentsBentoCard extends StatefulWidget {
  const PtiloDetailCommentsBentoCard({
    super.key,
    required this.comments,
    required this.onOpenAll,
    this.onOpenUser,
    this.client,
    this.compactTeaser = false,
    this.maxListHeight = 220.0,
  });

  final List<PtiloIllustComment> comments;
  final VoidCallback onOpenAll;
  final void Function(int userId, String userName)? onOpenUser;
  final PtiloCoreClient? client;
  final bool compactTeaser;
  final double maxListHeight;

  @override
  State<PtiloDetailCommentsBentoCard> createState() =>
      _PtiloDetailCommentsBentoCardState();
}

class _PtiloDetailCommentsBentoCardState
    extends State<PtiloDetailCommentsBentoCard> {
  final _pager = PageController();
  int _page = 0;

  @override
  void dispose() {
    _pager.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final comments = widget.comments;
    final onOpenAll = widget.onOpenAll;
    final onOpenUser = widget.onOpenUser;
    final l10n = context.t.ptilo;
    final ordered = [
      ...comments.where((item) => item.comment.trim().isNotEmpty),
      ...comments.where((item) => item.comment.trim().isEmpty),
    ];

    return AnimatedSize(
      duration: VenireMotion.defaultEffects,
      curve: VenireMotion.standardSpatialCurve,
      alignment: Alignment.topCenter,
      child: widget.compactTeaser
          ? DetailBentoSurface(
              key: const ValueKey('ptilo_detail_comment_teaser'),
              padding: EdgeInsets.zero,
              child: SizedBox(
                height: 48,
                child: ordered.isEmpty
                    ? TextButton(
                        key: const ValueKey('ptilo_open_full_comments'),
                        onPressed: onOpenAll,
                        child: Text(
                          l10n.detail_comments_empty,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                        ),
                      )
                    : Row(
                        children: [
                          Expanded(
                            child: PageView.builder(
                              key: const ValueKey('ptilo_detail_comment_pager'),
                              controller: _pager,
                              itemCount: ordered.length,
                              onPageChanged: (page) => _page = page,
                              itemBuilder: (context, index) {
                                final comment = ordered[index];
                                final canOpenUser =
                                    onOpenUser != null && comment.userId > 0;
                                final resolvedName =
                                    comment.userName.trim().isEmpty
                                    ? '用户 #${comment.userId}'
                                    : comment.userName.trim();
                                final avatar = PtiloAvatarImage(
                                  url: comment.userAvatarUrl,
                                  name: resolvedName,
                                  client: widget.client,
                                );
                                return TextButton(
                                  key: ValueKey(
                                    'ptilo_comment_preview_${comment.id}',
                                  ),
                                  onPressed: onOpenAll,
                                  child: Row(
                                    children: [
                                      if (canOpenUser)
                                        Tooltip(
                                          message: resolvedName,
                                          child: InkResponse(
                                            key: ValueKey(
                                              'ptilo_comment_teaser_user_${comment.id}',
                                            ),
                                            radius: 18,
                                            onTap: () => onOpenUser(
                                              comment.userId,
                                              resolvedName,
                                            ),
                                            child: avatar,
                                          ),
                                        )
                                      else
                                        avatar,
                                      const SizedBox(width: 8),
                                      Expanded(
                                        child: Text(
                                          comment.comment.trim().isEmpty
                                              ? '无文字内容 · 查看评论'
                                              : PtiloDetailTranslationScope.display(
                                                  context,
                                                  comment.comment,
                                                  separator: ' / ',
                                                ).replaceAll('\n', ' ').trim(),
                                          maxLines: 1,
                                          overflow: TextOverflow.ellipsis,
                                        ),
                                      ),
                                    ],
                                  ),
                                );
                              },
                            ),
                          ),
                          if (ordered.length > 1)
                            IconButton(
                              tooltip: l10n.detail_comment_next,
                              onPressed: () => _pager.animateToPage(
                                (_page + 1) % ordered.length,
                                duration: VenireMotion.fastEffects,
                                curve: VenireMotion.standardSpatialCurve,
                              ),
                              icon: const GlyphIcon(AppGlyphs.chevronForward),
                            ),
                        ],
                      ),
              ),
            )
          : DetailBentoSurface(
              key: const ValueKey('ptilo_detail_comment_expanded'),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                mainAxisSize: MainAxisSize.min,
                children: [
                  DetailBentoSectionHeader(
                    title: l10n.detail_comments,
                    countText: '${comments.length}',
                    trailing: [
                      InkWell(
                        key: const ValueKey('ptilo_open_full_comments'),
                        borderRadius: BorderRadius.circular(999),
                        onTap: onOpenAll,
                        child: Padding(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 4,
                            vertical: 2,
                          ),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Text(
                                l10n.all,
                                style: Theme.of(context).textTheme.labelSmall
                                    ?.copyWith(
                                      color: scheme.primary,
                                      fontWeight: FontWeight.w700,
                                    ),
                              ),
                              GlyphIcon(
                                AppGlyphs.chevronForward,
                                size: 14,
                                color: scheme.primary,
                              ),
                            ],
                          ),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 8),
                  if (ordered.isEmpty)
                    InkWell(
                      borderRadius: BorderRadius.circular(14),
                      onTap: onOpenAll,
                      child: Container(
                        width: double.infinity,
                        padding: const EdgeInsets.all(10),
                        decoration: BoxDecoration(
                          color: scheme.surfaceContainerHigh,
                          borderRadius: BorderRadius.circular(14),
                        ),
                        child: Text(
                          l10n.detail_comments_empty,
                          style: Theme.of(context).textTheme.bodySmall
                              ?.copyWith(color: scheme.onSurfaceVariant),
                        ),
                      ),
                    )
                  else
                    ConstrainedBox(
                      constraints: BoxConstraints(
                        minHeight: 64,
                        maxHeight: widget.maxListHeight,
                      ),
                      child: ListView.separated(
                        shrinkWrap: true,
                        itemCount: ordered.length,
                        separatorBuilder: (_, _) => const SizedBox(height: 6),
                        itemBuilder: (context, index) {
                          final cm = ordered[index];
                          final canOpenUser =
                              onOpenUser != null && cm.userId > 0;
                          final resolvedName = cm.userName.trim().isEmpty
                              ? '用户 #${cm.userId}'
                              : cm.userName.trim();
                          final avatar = PtiloAvatarImage(
                            url: cm.userAvatarUrl,
                            name: PtiloDetailTranslationScope.display(
                              context,
                              resolvedName,
                              separator: ' / ',
                            ),
                            client: widget.client,
                            size: 26,
                          );
                          return Material(
                            color: scheme.surfaceContainerHigh.withValues(
                              alpha: 0.78,
                            ),
                            borderRadius: BorderRadius.circular(14),
                            clipBehavior: Clip.antiAlias,
                            child: InkWell(
                              onTap: onOpenAll,
                              child: Padding(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 10,
                                  vertical: 8,
                                ),
                                child: Row(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    if (canOpenUser)
                                      InkResponse(
                                        radius: 18,
                                        onTap: () =>
                                            onOpenUser(cm.userId, resolvedName),
                                        child: avatar,
                                      )
                                    else
                                      avatar,
                                    const SizedBox(width: 8),
                                    Expanded(
                                      child: Column(
                                        crossAxisAlignment:
                                            CrossAxisAlignment.start,
                                        children: [
                                          Row(
                                            children: [
                                              Expanded(
                                                child: canOpenUser
                                                    ? Align(
                                                        alignment: Alignment
                                                            .centerLeft,
                                                        child: InkWell(
                                                          key: ValueKey(
                                                            'ptilo_comment_user_${cm.id}',
                                                          ),
                                                          borderRadius:
                                                              BorderRadius.circular(
                                                                6,
                                                              ),
                                                          onTap: () =>
                                                              onOpenUser(
                                                                cm.userId,
                                                                resolvedName,
                                                              ),
                                                          child: Text(
                                                            resolvedName,
                                                            maxLines: 1,
                                                            overflow:
                                                                TextOverflow
                                                                    .ellipsis,
                                                            style:
                                                                Theme.of(
                                                                      context,
                                                                    )
                                                                    .textTheme
                                                                    .labelSmall
                                                                    ?.copyWith(
                                                                      color: scheme
                                                                          .primary,
                                                                      fontWeight:
                                                                          FontWeight
                                                                              .w700,
                                                                    ),
                                                          ),
                                                        ),
                                                      )
                                                    : Text(
                                                        resolvedName,
                                                        maxLines: 1,
                                                        overflow: TextOverflow
                                                            .ellipsis,
                                                        style: Theme.of(context)
                                                            .textTheme
                                                            .labelSmall
                                                            ?.copyWith(
                                                              color: scheme
                                                                  .onSurfaceVariant,
                                                              fontWeight:
                                                                  FontWeight
                                                                      .w700,
                                                            ),
                                                      ),
                                              ),
                                              if (cm.date.isNotEmpty)
                                                Text(
                                                  cm.date.length >= 10
                                                      ? cm.date.substring(0, 10)
                                                      : cm.date,
                                                  style: Theme.of(context)
                                                      .textTheme
                                                      .labelSmall
                                                      ?.copyWith(
                                                        color: scheme
                                                            .onSurfaceVariant
                                                            .withValues(
                                                              alpha: 0.72,
                                                            ),
                                                        fontSize: 10,
                                                      ),
                                                ),
                                            ],
                                          ),
                                          const SizedBox(height: 2),
                                          Text(
                                            cm.comment.trim().isEmpty
                                                ? '无文字内容 · 查看评论'
                                                : PtiloDetailTranslationScope.display(
                                                    context,
                                                    cm.comment,
                                                  ),
                                            maxLines: 3,
                                            overflow: TextOverflow.ellipsis,
                                            style: Theme.of(context)
                                                .textTheme
                                                .bodySmall,
                                          ),
                                        ],
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                            ),
                          );
                        },
                      ),
                    ),
                ],
              ),
            ),
    );
  }
}

/// Booru / 多源作品扩展元数据（1:1 对齐 CMP `DetailExtensionSlots.kt`）。
class PtiloBooruPool {
  const PtiloBooruPool({
    required this.id,
    required this.name,
    this.postCount = 0,
  });

  final String id;
  final String name;
  final int postCount;
}

class PtiloBooruNote {
  const PtiloBooruNote({
    required this.id,
    required this.body,
    this.x = 0,
    this.y = 0,
    this.width = 0,
    this.height = 0,
  });

  final String id;
  final String body;
  final int x;
  final int y;
  final int width;
  final int height;
}

class PtiloBooruExtensionMeta {
  const PtiloBooruExtensionMeta({
    required this.sourceDisplayName,
    required this.nativeId,
    this.ratingLabel = '全年龄',
    this.score = 0,
    this.sourceUrl,
    this.parentId,
    this.hasChildren = false,
    this.pools = const [],
    this.notes = const [],
    this.pixivOriginIllustId,
  });

  final String sourceDisplayName;
  final String nativeId;
  final String ratingLabel;
  final int score;
  final String? sourceUrl;
  final String? parentId;
  final bool hasChildren;
  final List<PtiloBooruPool> pools;
  final List<PtiloBooruNote> notes;
  final int? pixivOriginIllustId;

  int? get resolvedPixivOriginId {
    if (pixivOriginIllustId != null) return pixivOriginIllustId;
    final src = sourceUrl ?? '';
    final m = RegExp(r'pixiv\.net/(?:artworks/|.*?illust_id=)(\d+)')
        .firstMatch(src);
    if (m != null) return int.tryParse(m.group(1)!);
    return null;
  }
}

/// 1:1 复刻 CMP `DetailExtensionSlotsSection`（71_detail_extension_slots & 74_booru_detail_inspector）：
/// 展示多源元数据胶囊、父子差分关系、关联图集 Pool、翻译便签 Notes 与 Pixiv 原作反链直达。
class PtiloDetailExtensionSlotsCard extends StatelessWidget {
  const PtiloDetailExtensionSlotsCard({
    super.key,
    required this.artwork,
    this.booruMeta,
    this.onOpenPixivOrigin,
    this.onOpenSourceUrl,
    this.onSearchPoolTag,
    this.sourceDisplayName,
  });

  /// Registry-provided display name (design D1); falls back to the legacy table.
  final String Function(String sourceId)? sourceDisplayName;

  final PtiloArtworkItem artwork;
  final PtiloBooruExtensionMeta? booruMeta;
  final ValueChanged<int>? onOpenPixivOrigin;
  final ValueChanged<String>? onOpenSourceUrl;
  final ValueChanged<String>? onSearchPoolTag;

  static String _sourceDisplayFor(String sourceId) =>
      switch (sourceId.toLowerCase()) {
        'danbooru' => 'Danbooru',
        'gelbooru' => 'Gelbooru',
        'moebooru' || 'yandere' => 'Moebooru',
        'e621' => 'e621',
        'pawchive' => 'Pawchive',
        _ =>
          sourceId.isEmpty
              ? 'External'
              : '${sourceId[0].toUpperCase()}${sourceId.substring(1)}',
      };

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final meta =
        booruMeta ??
        (artwork.sourceId == 'pixiv'
            ? null
            : PtiloBooruExtensionMeta(
                sourceDisplayName: (sourceDisplayName ?? _sourceDisplayFor)(
                  artwork.sourceId,
                ),
                nativeId: artwork.id,
                ratingLabel: artwork.isR18 ? 'R-18' : '全年龄',
                score: artwork.bookmarkCount,
              ));
    if (meta == null) return const SizedBox.shrink();

    final originId = meta.resolvedPixivOriginId;
    final nonPixivSource =
        (meta.sourceUrl != null &&
            meta.sourceUrl!.trim().isNotEmpty &&
            !meta.sourceUrl!.toLowerCase().contains('pixiv.net'))
        ? meta.sourceUrl!.trim()
        : null;

    return Material(
      key: const ValueKey('ptilo_detail_extension_slots_card'),
      color: scheme.surfaceContainerHigh.withValues(alpha: 0.78),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
      clipBehavior: Clip.antiAlias,
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                _ExtensionInfoPill(
                  text: '${meta.sourceDisplayName} #${meta.nativeId}',
                ),
                _ExtensionInfoPill(text: '分级 ${meta.ratingLabel}'),
                if (artwork.width > 0 && artwork.height > 0)
                  _ExtensionInfoPill(
                    text: '${artwork.width}×${artwork.height}',
                  ),
                if (meta.score != 0)
                  _ExtensionInfoPill(text: '评分 ${meta.score}'),
              ],
            ),
            if (nonPixivSource != null) ...[
              const SizedBox(height: 8),
              ActionChip(
                shape: const StadiumBorder(),
                onPressed: () => onOpenSourceUrl?.call(nonPixivSource),
                label: Text(
                  '原始出处：$nonPixivSource',
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                ),
              ),
            ],
            if ((meta.parentId != null && meta.parentId!.isNotEmpty) ||
                meta.hasChildren) ...[
              const SizedBox(height: 8),
              Wrap(
                spacing: 6,
                runSpacing: 6,
                children: [
                  if (meta.parentId != null && meta.parentId!.isNotEmpty)
                    _ExtensionInfoPill(text: '父作品 #${meta.parentId}'),
                  if (meta.hasChildren)
                    const _ExtensionInfoPill(text: '含差分/子作品'),
                ],
              ),
            ],
            if (meta.pools.isNotEmpty) ...[
              const SizedBox(height: 8),
              Text(
                '关联图集 Pool（${meta.pools.length}）',
                style: Theme.of(context).textTheme.labelMedium?.copyWith(
                  fontWeight: FontWeight.w600,
                  color: scheme.onSurfaceVariant,
                ),
              ),
              const SizedBox(height: 4),
              Wrap(
                spacing: 6,
                runSpacing: 6,
                children: [
                  for (final pool in meta.pools.take(6))
                    ActionChip(
                      shape: const StadiumBorder(),
                      visualDensity: VisualDensity.compact,
                      onPressed: () => onSearchPoolTag?.call('pool:${pool.id}'),
                      label: Text(
                        pool.name.trim().isNotEmpty
                            ? pool.name.trim()
                            : 'Pool #${pool.id}',
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                      ),
                    ),
                ],
              ),
            ],
            if (meta.notes.isNotEmpty) ...[
              const SizedBox(height: 8),
              Text(
                '翻译便签 Notes（${meta.notes.length}）',
                style: Theme.of(context).textTheme.labelMedium?.copyWith(
                  fontWeight: FontWeight.w600,
                  color: scheme.onSurfaceVariant,
                ),
              ),
              const SizedBox(height: 4),
              for (var i = 0; i < meta.notes.take(8).length; i++)
                if (meta.notes[i].body.trim().isNotEmpty)
                  Padding(
                    padding: const EdgeInsets.only(bottom: 2),
                    child: Text(
                      '${i + 1}. ${meta.notes[i].body.trim()}',
                      style: Theme.of(context).textTheme.bodySmall,
                    ),
                  ),
            ],
            if (originId != null) ...[
              const SizedBox(height: 8),
              Row(
                children: [
                  Expanded(
                    child: Text(
                      'Pixiv 原作 #$originId',
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: Theme.of(context).textTheme.labelLarge?.copyWith(
                        color: scheme.primary,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  SizedBox(
                    height: 34,
                    child: FilledButton.tonal(
                      style: FilledButton.styleFrom(
                        shape: const StadiumBorder(),
                        padding: const EdgeInsets.symmetric(horizontal: 12),
                      ),
                      onPressed: () => onOpenPixivOrigin?.call(originId),
                      child: const Text('在 Ptilo 打开原作'),
                    ),
                  ),
                ],
              ),
            ],
          ],
        ),
      ),
    );
  }
}

class _ExtensionInfoPill extends StatelessWidget {
  const _ExtensionInfoPill({required this.text});

  final String text;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: scheme.secondaryContainer.withValues(alpha: 0.72),
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        text,
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
        style: Theme.of(context).textTheme.labelSmall?.copyWith(
          color: scheme.onSecondaryContainer,
          fontWeight: FontWeight.w600,
        ),
      ),
    );
  }
}
