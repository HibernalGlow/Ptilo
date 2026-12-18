import '../../shell/ptilo_local_site_picker.dart';
import '../../shell/ptilo_active_site_scope.dart';
import '../../shell/ptilo_site_strings.dart';

import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/search/ptilo_search_preset_edit_dialog.dart';
import 'package:ptilo_flutter/features/search/ptilo_local_ranking_preset_gallery.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_translation_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 本地热度榜「先选预设」列表（对齐 CMP `PtiloLocalRankingPresetSelector`）：
/// - 顶部「上次浏览」卡片整卡点击进入本地榜，右侧为「继续」胶囊；
/// - 每行点击进入本地榜，右侧仅保留预设操作菜单（本地榜上下文只开放「用当前搜索条件更新」）；
/// - 预设 ≥ 6 个时提供即时筛选框。
class PtiloLocalRankingPresetSelector extends StatefulWidget {
  const PtiloLocalRankingPresetSelector({
    super.key,
    required this.controller,
    required this.heroPreset,
    this.onSelected,
    this.initialSite,
    this.siteMenu,
  });

  final PtiloWorkspaceController controller;
  final PtiloSearchPreset heroPreset;
  final String? initialSite;

  /// The local tab owns the picker across list / board transitions.
  /// Standalone selectors (e.g. a bottom sheet) own their own picker.
  final Widget? siteMenu;

  /// 选中预设后回调（宿主据此收起列表并切换到榜单界面）。
  final ValueChanged<String>? onSelected;

  @override
  State<PtiloLocalRankingPresetSelector> createState() =>
      _PtiloLocalRankingPresetSelectorState();
}

class _PtiloLocalRankingPresetSelectorState
    extends State<PtiloLocalRankingPresetSelector> {
  final TextEditingController _filter = TextEditingController();

  void _select(String id) {
    widget.controller.loadLocalRankingForPreset(id);
    widget.onSelected?.call(id);
  }

  @override
  void dispose() {
    _filter.dispose();
    super.dispose();
  }

  /// 对齐 CMP `formatSearchPresetSubtitle`。
  String _subtitle(PtiloSearchPreset p) {
    final parts = <String>[ptiloSiteLabel(widget.controller, p.providerId)];
    final collected = p.collectedCount ?? 0;
    if (collected > 0) {
      final updated = p.lastCheckedAt > 0
          ? DateTime.fromMillisecondsSinceEpoch(p.lastCheckedAt)
          : null;
      parts.add(
        updated == null
            ? '已采集 $collected 篇'
            : '已采集 $collected 篇 · ${updated.month}/${updated.day} 更新',
      );
    } else {
      parts.add('上次 ${p.lastKnownCount} 项');
    }
    if (p.minBookmarks > 0) parts.add('≥${p.minBookmarks}收藏');
    final start = p.startDate;
    if (start != null && start.isNotEmpty) {
      parts.add('$start~${p.endDate ?? '今'}');
    }
    parts.add(p.autoCheckEnabled ? '自动监测' : '已暂停');
    return parts.join(' · ');
  }

  Widget _pill(BuildContext context, String text, Color bg, Color fg) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 1),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        text,
        style: Theme.of(context).textTheme.labelSmall
            ?.copyWith(color: fg, fontWeight: FontWeight.w700),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final controller = widget.controller;
    final menu = widget.siteMenu;
    if (menu != null) {
      return _buildPresets(
        context,
        PtiloActiveSiteScope.of(context).sourceId,
        menu,
      );
    }
    return ListenableBuilder(
      listenable: controller,
      builder: (context, _) => PtiloLocalSitePicker(
        controller: controller,
        menuKey: const ValueKey('local_ranking_site_menu'),
        initialSite: widget.initialSite,
        extraSites: controller.searchPresets.map((p) => p.providerId),
        builder: (context, site, menu) =>
            _buildPresets(context, site.sourceId, menu),
      ),
    );
  }

  Widget _buildPresets(BuildContext context, String sourceId, Widget menu) {
    final controller = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final presets = controller.presetsForSite(sourceId);
    final needle = _filter.text.trim().toLowerCase();
    final filtered = needle.isEmpty
        ? presets
        : presets
              .where(
                (p) =>
                    p.name.toLowerCase().contains(needle) ||
                    p.query.toLowerCase().contains(needle) ||
                    ptiloSearchDisplayTerm(
                      context,
                      p.name,
                    ).toLowerCase().contains(needle),
              )
              .toList();
    final hero = filtered
        .where((p) => p.id == widget.heroPreset.id)
        .firstOrNull;
    final canOverwrite = controller.searchQuery.trim().isNotEmpty;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Align(alignment: Alignment.centerLeft, child: menu),
        const SizedBox(height: 10),
        if (hero != null)
          Material(
            key: const ValueKey('local_ranking_continue_last_card'),
            color: scheme.primaryContainer,
            borderRadius: BorderRadius.circular(18),
            clipBehavior: Clip.antiAlias,
            child: InkWell(
              onTap: () => _select(hero.id),
              child: Padding(
                padding: const EdgeInsets.symmetric(
                  horizontal: 14,
                  vertical: 12,
                ),
                child: Row(
                  children: [
                    Container(
                      width: 40,
                      height: 40,
                      decoration: BoxDecoration(
                        color: scheme.primary,
                        borderRadius: BorderRadius.circular(12),
                      ),
                      alignment: Alignment.center,
                      child: GlyphIcon(
                        AppGlyphs.reset,
                        size: 20,
                        color: scheme.onPrimary,
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            children: [
                              Text(
                                '上次浏览',
                                style: textTheme.labelSmall?.copyWith(
                                  color: scheme.primary,
                                  fontWeight: FontWeight.w600,
                                ),
                              ),
                              if (hero.unreadNewCount > 0) ...[
                                const SizedBox(width: 6),
                                _pill(
                                  context,
                                  '+${hero.unreadNewCount}',
                                  scheme.primary,
                                  scheme.onPrimary,
                                ),
                              ],
                            ],
                          ),
                          const SizedBox(height: 2),
                          Row(
                            children: [
                              Flexible(
                                child: Text(
                                  ptiloSearchDisplayTerm(context, hero.name),
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: textTheme.titleSmall?.copyWith(
                                    color: scheme.onSurface,
                                    fontWeight: FontWeight.w800,
                                  ),
                                ),
                              ),
                              PtiloSearchTagMetaIcons(
                                rawTerm: hero.name,
                                color: scheme.onPrimaryContainer,
                              ),
                            ],
                          ),
                          Text(
                            _subtitle(hero),
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: textTheme.labelSmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(width: 10),
                    Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 14,
                        vertical: 7,
                      ),
                      decoration: BoxDecoration(
                        color: scheme.primary,
                        borderRadius: BorderRadius.circular(999),
                      ),
                      child: Text(
                        '继续',
                        style: textTheme.labelLarge?.copyWith(
                          color: scheme.onPrimary,
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
        if (presets.length >= 6 || _filter.text.isNotEmpty) ...[
          const SizedBox(height: 12),
          TextField(
            key: const ValueKey('local_ranking_preset_filter_box'),
            controller: _filter,
            onChanged: (_) => setState(() {}),
            decoration: InputDecoration(
              isDense: true,
              hintText: '筛选预设名称或关键词…',
              prefixIcon: const GlyphIcon(AppGlyphs.search, size: 18),
              suffixIcon: _filter.text.isEmpty
                  ? null
                  : IconButton(
                      tooltip: '清除筛选',
                      icon: const GlyphIcon(AppGlyphs.close, size: 16),
                      onPressed: () => setState(_filter.clear),
                    ),
            ),
          ),
        ],
        const SizedBox(height: 12),
        PtiloPresetGalleryHeader(controller: controller, presets: filtered),
        const SizedBox(height: 12),
        Text(
          '全部预设',
          style: textTheme.labelMedium?.copyWith(
            color: scheme.primary,
            fontWeight: FontWeight.w700,
          ),
        ),
        const SizedBox(height: 6),
        if (filtered.isEmpty)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 24),
            child: Center(
              child: Text(
                presets.isEmpty
                    ? siteStrings(context).emptySitePresets
                    : '没有匹配的搜索预设',
                style: textTheme.bodyMedium?.copyWith(
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ),
          ),
        if (controller.presetGalleryLayout != PtiloPresetGalleryLayout.list &&
            filtered.isNotEmpty)
          PtiloPresetGalleryGrid(
            controller: controller,
            presets: filtered,
            layout: controller.presetGalleryLayout,
            onSelect: _select,
          ),
        if (controller.presetGalleryLayout == PtiloPresetGalleryLayout.list)
          for (final preset in filtered)
            Padding(
              padding: const EdgeInsets.only(bottom: 6),
              child: Material(
                key: ValueKey('local_ranking_preset_item_${preset.id}'),
                color: scheme.surfaceContainerHigh.withValues(alpha: 0.6),
                borderRadius: BorderRadius.circular(14),
                clipBehavior: Clip.antiAlias,
                child: InkWell(
                  onTap: () => _select(preset.id),
                  child: Padding(
                    padding: const EdgeInsets.fromLTRB(12, 10, 4, 10),
                    child: Row(
                      children: [
                        GlyphIcon(
                          AppGlyphs.bookmark,
                          fill: 1.0,
                          size: 16,
                          color: scheme.primary,
                        ),
                        const SizedBox(width: 10),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Row(
                                children: [
                                  Flexible(
                                    child: Text(
                                      ptiloSearchDisplayTerm(
                                        context,
                                        preset.name,
                                      ),
                                      maxLines: 1,
                                      overflow: TextOverflow.ellipsis,
                                      style: textTheme.labelLarge?.copyWith(
                                        fontWeight: FontWeight.w700,
                                      ),
                                    ),
                                  ),
                                  PtiloSearchTagMetaIcons(
                                    rawTerm: preset.name,
                                    color: scheme.onSurfaceVariant,
                                  ),
                                  if (preset.id == hero?.id) ...[
                                    const SizedBox(width: 6),
                                    _pill(
                                      context,
                                      '上次',
                                      scheme.secondaryContainer,
                                      scheme.onSecondaryContainer,
                                    ),
                                  ],
                                  if (preset.unreadNewCount > 0) ...[
                                    const SizedBox(width: 5),
                                    _pill(
                                      context,
                                      '+${preset.unreadNewCount}',
                                      scheme.primary,
                                      scheme.onPrimary,
                                    ),
                                  ],
                                ],
                              ),
                              Text(
                                _subtitle(preset),
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: textTheme.labelSmall?.copyWith(
                                  color: scheme.onSurfaceVariant,
                                ),
                              ),
                            ],
                          ),
                        ),
                        VenireMoreMenuButton(
                          tooltip: '预设操作',
                          child: Padding(
                            padding: const EdgeInsets.all(8),
                            child: GlyphIcon(
                              AppGlyphs.more,
                              size: 17,
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                          itemsBuilder: (menuContext) => [
                            if (canOverwrite)
                              VenireMoreMenuItem(
                                icon: Icons.sync_rounded,
                                label: '用当前搜索条件更新',
                                onPressed: () => controller.saveSearchPreset(
                                  name: preset.name,
                                  query: controller.searchQuery,
                                  autoCheck: preset.autoCheckEnabled,
                                  updatePresetId: preset.id,
                                ),
                              ),
                            VenireMoreMenuItem(
                              icon: Icons.edit_rounded,
                              label: '编辑预设',
                              onPressed: () => showPtiloSearchPresetEditDialog(
                                context,
                                controller,
                                preset,
                              ),
                            ),
                          ],
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
      ],
    );
  }
}
