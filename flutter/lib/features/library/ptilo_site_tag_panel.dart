import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../../core/ptilo_async_image.dart';
import '../../i18n/strings.g.dart';
import '../../shell/ptilo_active_site_scope.dart';
import '../../shell/ptilo_site_strings.dart';
import '../../workspace/ptilo_workspace_controller.dart';
import '../../workspace/ptilo_external_engine_resolver.dart';

part 'ptilo_tag_sync_dialog.dart';

class PtiloSiteTagPanel extends StatefulWidget {
  const PtiloSiteTagPanel({
    super.key,
    required this.controller,
    this.initialMuted = false,
    this.showMode = false,
    this.onOpenDetail,
    this.onSearch,
  });
  final PtiloWorkspaceController controller;
  final bool initialMuted, showMode;
  final ValueChanged<PtiloArtworkItem>? onOpenDetail;
  final ValueChanged<String>? onSearch;
  @override
  State<PtiloSiteTagPanel> createState() => _PanelState();
}

class _PanelState extends State<PtiloSiteTagPanel> {
  late bool muted = widget.initialMuted;
  String? site;
  final input = TextEditingController();
  bool saving = false;
  final _fetched = <String, PtiloArtworkItem>{};
  final _loading = <String>{};

  Future<void> _loadCover(String tag) async {
    final c = widget.controller.workspace;
    final account = c.activeAccountId;
    setState(() => _loading.add(tag));
    try {
      final art = await c.pixivTagCover(tag);
      if (!mounted || c.activeAccountId != account) return;
      if (art != null) {
        _fetched['$account:$tag'] = art;
      } else {
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text(siteStrings(context).tagEmpty)));
      }
    } catch (_) {
      if (mounted) {
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text(siteStrings(context).tagFailed)));
      }
    } finally {
      if (mounted) setState(() => _loading.remove(tag));
    }
  }

  Future<void> _handleToolAction(
    PtiloWorkspaceController c,
    String source,
    String action,
  ) async {
    if (saving) return;
    setState(() => saving = true);
    try {
      if (action == 'sync_history') {
        final result = await c.syncAllSiteTags(
          source: source,
          muted: muted,
          shareBooruDialect: true,
        );
        if (!mounted) return;
        final targets = (result['targets'] as List? ?? const [])
            .whereType<String>()
            .toList();
        final summary = (result['summary'] as Map?) ?? const {};
        final totalAdded = summary['totalAdded'] ?? 0;
        final totalUnmatched = summary['totalUnmatched'] ?? 0;
        final targetText = targets.isEmpty ? '无目标站点' : targets.join('、');
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(
            content: Text(
              '已同步到 $targetText：新增 $totalAdded 个标签'
              '${totalUnmatched is int && totalUnmatched > 0 ? '（$totalUnmatched 个未命中词典）' : ''}',
            ),
          ),
        );
      } else if (action == 'export_json') {
        final result = await c.exportSiteTagsFile();
        if (!mounted) return;
        final path = (result['path'] as String?) ?? '';
        if (path.isNotEmpty) {
          await Clipboard.setData(ClipboardData(text: path));
        }
        if (!mounted) return;
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('已导出并复制路径：$path')),
        );
      } else if (action == 'import_json') {
        final result = await c.importSiteTagsFile();
        if (!mounted) return;
        final added = result['added'] ?? 0;
        final path = (result['path'] as String?) ?? '';
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('已从本地 JSON 导入新增 $added 条标签（$path）')),
        );
      }
    } catch (_) {
      if (mounted) {
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text(siteStrings(context).tagFailed)));
      }
    } finally {
      if (mounted) setState(() => saving = false);
    }
  }

  @override
  void dispose() {
    input.dispose();
    super.dispose();
  }

  Future<void> change(String source, String tag, bool enabled) async {
    if (saving || tag.trim().isEmpty) return;
    setState(() => saving = true);
    try {
      await widget.controller.setSiteTag(
        source,
        tag,
        muted: muted,
        enabled: enabled,
      );
      if (mounted && enabled && input.text == tag) input.clear();
    } catch (_) {
      if (mounted) {
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text(siteStrings(context).tagFailed)));
      }
    } finally {
      if (mounted) setState(() => saving = false);
    }
  }

  Widget _buildToolbarActions(
    BuildContext context,
    PtiloWorkspaceController c,
    String source,
    Iterable<String> tags,
    Map<String, String> sites,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final s = siteStrings(context);
    final canSync = tags.isNotEmpty && !saving && sites.length >= 2;
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        IconButton.filledTonal(
          key: const ValueKey('site_tag_sync'),
          tooltip: s.tagSync,
          style: IconButton.styleFrom(
            minimumSize: const Size(36, 36),
            maximumSize: const Size(36, 36),
            padding: EdgeInsets.zero,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(11),
              side: BorderSide(
                color: scheme.outlineVariant.withValues(alpha: 0.35),
              ),
            ),
          ),
          onPressed: !canSync
              ? null
              : () => showDialog<void>(
                  context: context,
                  builder: (_) =>
                      _TagSyncDialog(c, source, muted, tags.toList()),
                ),
          icon: const Icon(Icons.sync_alt_rounded, size: 18),
        ),
        const SizedBox(width: 6),
        Container(
          width: 36,
          height: 36,
          decoration: BoxDecoration(
            color: scheme.surfaceContainerHigh.withValues(alpha: 0.72),
            borderRadius: BorderRadius.circular(11),
            border: Border.all(
              color: scheme.outlineVariant.withValues(alpha: 0.38),
            ),
          ),
          child: PopupMenuButton<String>(
            key: const ValueKey('site_tag_tools_menu'),
            tooltip: '跨站批量同步与本地 JSON 导入导出',
            enabled: !saving,
            padding: EdgeInsets.zero,
            icon: Icon(
              Icons.more_vert_rounded,
              size: 18,
              color: saving
                  ? scheme.onSurfaceVariant.withValues(alpha: 0.4)
                  : scheme.onSurfaceVariant,
            ),
            onSelected: (action) => _handleToolAction(c, source, action),
            itemBuilder: (_) => [
              PopupMenuItem(
                value: 'sync_history',
                enabled: tags.isNotEmpty,
                child: const ListTile(
                  dense: true,
                  contentPadding: EdgeInsets.zero,
                  leading: Icon(Icons.auto_awesome_rounded, size: 18),
                  title: Text('按词典同步常用站'),
                  subtitle: Text('默认同步有搜索历史的站点，Booru 共用词典'),
                ),
              ),
              const PopupMenuDivider(),
              const PopupMenuItem(
                value: 'export_json',
                child: ListTile(
                  dense: true,
                  contentPadding: EdgeInsets.zero,
                  leading: Icon(Icons.file_upload_outlined, size: 18),
                  title: Text('导出本地 JSON'),
                  subtitle: Text('便于手动或交给 Agent 批量编辑'),
                ),
              ),
              const PopupMenuItem(
                value: 'import_json',
                child: ListTile(
                  dense: true,
                  contentPadding: EdgeInsets.zero,
                  leading: Icon(Icons.file_download_outlined, size: 18),
                  title: Text('从本地 JSON 导入'),
                  subtitle: Text('合并写回本地站点标签库'),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }

  Widget _buildSearchField(
    BuildContext context,
    String source,
    String query,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final s = siteStrings(context);
    final canAdd = query.isNotEmpty && !saving;
    final addAccentBg = muted
        ? scheme.errorContainer
        : scheme.secondaryContainer;
    final addAccentFg = muted
        ? scheme.onErrorContainer
        : scheme.onSecondaryContainer;
    return TextField(
      controller: input,
      enabled: !saving,
      key: ValueKey(
        muted ? 'ptilo_mute_tag_input' : 'ptilo_favorite_tag_input',
      ),
      style: tt.bodyMedium,
      onChanged: (_) => setState(() {}),
      onSubmitted: (value) => change(source, value, true),
      decoration: InputDecoration(
        isDense: true,
        filled: true,
        fillColor: scheme.surfaceContainerHigh.withValues(alpha: 0.72),
        hintText: s.tagInput,
        hintStyle: tt.bodyMedium?.copyWith(color: scheme.onSurfaceVariant),
        contentPadding: const EdgeInsets.symmetric(
          horizontal: 14,
          vertical: 11,
        ),
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(14),
          borderSide: BorderSide(
            color: scheme.outlineVariant.withValues(alpha: 0.42),
          ),
        ),
        enabledBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(14),
          borderSide: BorderSide(
            color: scheme.outlineVariant.withValues(alpha: 0.42),
          ),
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(14),
          borderSide: BorderSide(
            color: scheme.onSurface.withValues(alpha: 0.52),
            width: 1.2,
          ),
        ),
        prefixIcon: Icon(
          Icons.search_rounded,
          size: 18,
          color: scheme.onSurfaceVariant,
        ),
        prefixIconConstraints: const BoxConstraints(
          minWidth: 40,
          minHeight: 36,
        ),
        suffixIconConstraints: const BoxConstraints(
          minWidth: 42,
          minHeight: 36,
        ),
        suffixIcon: Padding(
          padding: const EdgeInsets.only(right: 5),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (query.isNotEmpty)
                IconButton(
                  tooltip: MaterialLocalizations.of(context).deleteButtonTooltip,
                  visualDensity: VisualDensity.compact,
                  constraints: const BoxConstraints.tightFor(
                    width: 28,
                    height: 28,
                  ),
                  padding: EdgeInsets.zero,
                  onPressed: saving
                      ? null
                      : () {
                          input.clear();
                          setState(() {});
                        },
                  icon: Icon(
                    Icons.close_rounded,
                    size: 16,
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              Material(
                color: canAdd ? addAccentBg : Colors.transparent,
                borderRadius: BorderRadius.circular(10),
                child: IconButton(
                  key: ValueKey(
                    muted
                        ? 'ptilo_mute_tag_add_btn'
                        : 'ptilo_favorite_tag_add_btn',
                  ),
                  tooltip: t.ptilo.add,
                  constraints: const BoxConstraints.tightFor(
                    width: 30,
                    height: 30,
                  ),
                  padding: EdgeInsets.zero,
                  onPressed: canAdd
                      ? () => change(source, input.text, true)
                      : null,
                  icon: Icon(
                    Icons.add_rounded,
                    size: 18,
                    color: canAdd
                        ? addAccentFg
                        : scheme.onSurfaceVariant.withValues(alpha: 0.45),
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildEmptyState(BuildContext context, String query) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final s = siteStrings(context);
    final trimmed = input.text.trim();
    final hint = query.isNotEmpty
        ? '按回车或点击右侧 + 直接添加「$trimmed」'
        : muted
        ? '在上方输入标签名后按回车即可添加屏蔽'
        : '在上方输入标签名后按回车即可添加收藏';
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 20),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerHigh.withValues(alpha: 0.30),
        borderRadius: BorderRadius.circular(14),
        border: Border.all(
          color: scheme.outlineVariant.withValues(alpha: 0.28),
        ),
      ),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          Container(
            width: 36,
            height: 36,
            decoration: BoxDecoration(
              color: scheme.surfaceContainerHigh.withValues(alpha: 0.85),
              shape: BoxShape.circle,
            ),
            child: Icon(
              query.isNotEmpty
                  ? Icons.search_off_rounded
                  : muted
                  ? Icons.label_off_outlined
                  : Icons.label_outline_rounded,
              size: 18,
              color: scheme.onSurfaceVariant,
            ),
          ),
          const SizedBox(width: 12),
          Flexible(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(
                  s.tagEmpty,
                  style: tt.bodyMedium?.copyWith(
                    color: scheme.onSurface,
                    fontWeight: FontWeight.w600,
                  ),
                ),
                const SizedBox(height: 2),
                Text(
                  hint,
                  style: tt.labelSmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final c = widget.controller.workspace;
    final s = siteStrings(context);
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final initial = tagSourceKey(PtiloActiveSiteScope.of(context).sourceId);
    final sites = c.tagSites;
    final source = site ?? (sites.containsKey(initial) ? initial : 'pixiv');
    return ListenableBuilder(
      listenable: c,
      builder: (context, _) {
        final tags = c.tagsForSite(source, muted: muted);
        final query = input.text.trim().toLowerCase();
        final visible = tags
            .where((tag) => tag.toLowerCase().contains(query))
            .toList();
        final covers = <String, PtiloArtworkItem>{};
        if (!muted && source == 'pixiv' && visible.isNotEmpty) {
          final wanted = visible.map((tag) => tag.toLowerCase()).toSet();
          for (final art in c.activeBookmarkList.followedBy(
            c.knownArtworksPool,
          )) {
            if (tagSourceKey(art.sourceId) != 'pixiv' ||
                art.previewUrl.isEmpty ||
                c.isArtworkMuted(art) ||
                c.isBlockedByAiShield(art) ||
                art.isR18) {
              continue;
            }
            for (final tag in art.tags) {
              if (wanted.remove(tag.toLowerCase())) {
                covers[tag.toLowerCase()] = art;
              }
            }
            if (wanted.isEmpty) break;
          }
        }
        return Container(
          padding: const EdgeInsets.all(14),
          decoration: BoxDecoration(
            color: scheme.surfaceContainerLow,
            borderRadius: BorderRadius.circular(18),
            border: Border.all(
              color: scheme.outlineVariant.withValues(alpha: 0.45),
            ),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              LayoutBuilder(
                builder: (context, constraints) {
                  final wide = constraints.maxWidth >= 520;
                  final siteSelector = _siteMenu(
                    context,
                    sites,
                    source,
                    saving
                        ? null
                        : (value) => setState(() {
                            site = value;
                            input.clear();
                          }),
                  );
                  final modeToggle = widget.showMode
                      ? _TagModeSegmentedToggle(
                          muted: muted,
                          favoritesLabel: s.tagFavorites,
                          mutesLabel: s.tagMutes,
                          enabled: !saving,
                          onChanged: (value) => setState(() {
                            muted = value;
                            input.clear();
                          }),
                        )
                      : null;
                  final actions = _buildToolbarActions(
                    context,
                    c,
                    source,
                    tags,
                    sites,
                  );
                  if (wide) {
                    return Row(
                      children: [
                        ConstrainedBox(
                          constraints: const BoxConstraints(
                            minWidth: 136,
                            maxWidth: 220,
                          ),
                          child: siteSelector,
                        ),
                        if (modeToggle != null) ...[
                          const SizedBox(width: 10),
                          modeToggle,
                        ],
                        const Spacer(),
                        if (tags.isNotEmpty) ...[
                          Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 8,
                              vertical: 4,
                            ),
                            decoration: BoxDecoration(
                              color: scheme.surfaceContainerHigh,
                              borderRadius: BorderRadius.circular(999),
                            ),
                            child: Text(
                              query.isEmpty
                                  ? '${tags.length}'
                                  : '${visible.length}/${tags.length}',
                              style: tt.labelSmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                                fontWeight: FontWeight.w700,
                                fontFeatures: const [
                                  FontFeature.tabularFigures(),
                                ],
                              ),
                            ),
                          ),
                          const SizedBox(width: 8),
                        ],
                        actions,
                      ],
                    );
                  }
                  return Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Row(
                        children: [
                          Expanded(child: siteSelector),
                          const SizedBox(width: 8),
                          actions,
                        ],
                      ),
                      if (modeToggle != null) ...[
                        const SizedBox(height: 8),
                        modeToggle,
                      ],
                    ],
                  );
                },
              ),
              const SizedBox(height: 10),
              _buildSearchField(context, source, query),
              const SizedBox(height: 12),
              if (visible.isEmpty)
                _buildEmptyState(context, query)
              else if (muted || source != 'pixiv')
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    for (final tag in visible)
                      InputChip(
                        label: Text(tag, overflow: TextOverflow.ellipsis),
                        deleteIcon: const Icon(Icons.close_rounded, size: 15),
                        backgroundColor: scheme.surfaceContainerHigh
                            .withValues(alpha: 0.72),
                        side: BorderSide(
                          color: scheme.outlineVariant.withValues(alpha: 0.38),
                        ),
                        shape: RoundedRectangleBorder(
                          borderRadius: BorderRadius.circular(10),
                        ),
                        visualDensity: VisualDensity.compact,
                        onPressed:
                            !muted &&
                                source == initial &&
                                widget.onSearch != null
                            ? () => widget.onSearch!(tag)
                            : null,
                        onDeleted: saving
                            ? null
                            : () => change(source, tag, false),
                      ),
                  ],
                )
              else
                GridView.builder(
                  shrinkWrap: true,
                  primary: false,
                  physics: const NeverScrollableScrollPhysics(),
                  padding: EdgeInsets.zero,
                  itemCount: visible.length,
                  gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
                    maxCrossAxisExtent: 210,
                    mainAxisExtent: 142,
                    crossAxisSpacing: 10,
                    mainAxisSpacing: 10,
                  ),
                  itemBuilder: (context, index) {
                    final tag = visible[index];
                    final fetched = _fetched['${c.activeAccountId}:$tag'];
                    final art =
                        covers[tag.toLowerCase()] ??
                        (fetched != null &&
                                !c.isArtworkMuted(fetched) &&
                                !c.isBlockedByAiShield(fetched)
                            ? fetched
                            : null);
                    return Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        Expanded(
                          child: ClipRRect(
                            borderRadius: BorderRadius.circular(8),
                            child: art == null
                                ? IconButton.filledTonal(
                                    key: ValueKey('tag_preview_$tag'),
                                    tooltip: s.tagSearch,
                                    onPressed: _loading.contains(tag)
                                        ? null
                                        : () => _loadCover(tag),
                                    icon: _loading.contains(tag)
                                        ? const CircularProgressIndicator()
                                        : const Icon(
                                            Icons.image_search_rounded,
                                          ),
                                  )
                                : PtiloAsyncImage(
                                    url: art.previewUrl,
                                    client: c.client,
                                    fit: BoxFit.cover,
                                    isThumbnail: true,
                                    decodeLogicalWidth: 200,
                                    fallbackIcon: Icons.tag_rounded,
                                  ),
                          ),
                        ),
                        Row(
                          children: [
                            Expanded(
                              child: TextButton(
                                onPressed:
                                    source == initial && widget.onSearch != null
                                    ? () => widget.onSearch!(tag)
                                    : art != null && widget.onOpenDetail != null
                                    ? () => widget.onOpenDetail!(art)
                                    : null,
                                child: Text(
                                  tag,
                                  overflow: TextOverflow.ellipsis,
                                  maxLines: 1,
                                ),
                              ),
                            ),
                            IconButton(
                              tooltip: MaterialLocalizations.of(context)
                                  .deleteButtonTooltip,
                              onPressed: saving
                                  ? null
                                  : () => change(source, tag, false),
                              icon: const Icon(Icons.star_rounded),
                            ),
                          ],
                        ),
                      ],
                    );
                  },
                ),
            ],
          ),
        );
      },
    );
  }
}

class _TagModeSegmentedToggle extends StatelessWidget {
  const _TagModeSegmentedToggle({
    required this.muted,
    required this.favoritesLabel,
    required this.mutesLabel,
    required this.enabled,
    required this.onChanged,
  });

  final bool muted;
  final String favoritesLabel;
  final String mutesLabel;
  final bool enabled;
  final ValueChanged<bool> onChanged;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      height: 36,
      padding: const EdgeInsets.all(3),
      decoration: BoxDecoration(
        color: scheme.surfaceContainerHigh.withValues(alpha: 0.72),
        borderRadius: BorderRadius.circular(999),
        border: Border.all(
          color: scheme.outlineVariant.withValues(alpha: 0.38),
        ),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          _segment(
            context,
            label: favoritesLabel,
            icon: Icons.star_outline_rounded,
            activeIcon: Icons.star_rounded,
            selected: !muted,
            onTap: enabled ? () => onChanged(false) : null,
          ),
          const SizedBox(width: 2),
          _segment(
            context,
            label: mutesLabel,
            icon: Icons.block_rounded,
            activeIcon: Icons.block_rounded,
            selected: muted,
            onTap: enabled ? () => onChanged(true) : null,
          ),
        ],
      ),
    );
  }

  Widget _segment(
    BuildContext context, {
    required String label,
    required IconData icon,
    required IconData activeIcon,
    required bool selected,
    required VoidCallback? onTap,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final bg = selected ? scheme.secondaryContainer : Colors.transparent;
    final fg = selected ? scheme.onSecondaryContainer : scheme.onSurfaceVariant;
    return Material(
      color: Colors.transparent,
      child: InkWell(
        borderRadius: BorderRadius.circular(999),
        onTap: onTap,
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 160),
          curve: Curves.easeOutCubic,
          padding: const EdgeInsets.symmetric(horizontal: 11, vertical: 5),
          decoration: BoxDecoration(
            color: bg,
            borderRadius: BorderRadius.circular(999),
            border: Border.all(
              color: selected
                  ? scheme.outlineVariant.withValues(alpha: 0.45)
                  : Colors.transparent,
            ),
          ),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              Icon(selected ? activeIcon : icon, size: 14, color: fg),
              const SizedBox(width: 5),
              Text(
                label,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: tt.labelMedium?.copyWith(
                  color: fg,
                  fontWeight: selected ? FontWeight.w700 : FontWeight.w500,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

Widget _siteMenu(
  BuildContext context,
  Map<String, String> sites,
  String current,
  ValueChanged<String>? onChange,
) {
  final scheme = Theme.of(context).colorScheme;
  final tt = Theme.of(context).textTheme;
  return Container(
    height: 36,
    padding: const EdgeInsets.only(left: 10, right: 8),
    decoration: BoxDecoration(
      color: scheme.surfaceContainerHigh.withValues(alpha: 0.72),
      borderRadius: BorderRadius.circular(12),
      border: Border.all(
        color: scheme.outlineVariant.withValues(alpha: 0.42),
      ),
    ),
    child: DropdownButtonHideUnderline(
      child: DropdownButton<String>(
        key: const ValueKey('tag_site_select'),
        isExpanded: true,
        isDense: true,
        borderRadius: BorderRadius.circular(14),
        dropdownColor: scheme.surfaceContainerHigh,
        icon: Icon(
          Icons.keyboard_arrow_down_rounded,
          size: 18,
          color: scheme.onSurfaceVariant,
        ),
        style: tt.labelLarge?.copyWith(
          color: scheme.onSurface,
          fontWeight: FontWeight.w600,
        ),
        value: current,
        selectedItemBuilder: (context) => [
          for (final e in sites.entries)
            Row(
              children: [
                Icon(
                  Icons.public_rounded,
                  size: 15,
                  color: scheme.onSurfaceVariant,
                ),
                const SizedBox(width: 7),
                Expanded(
                  child: Text(
                    e.value,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: tt.labelLarge?.copyWith(
                      color: scheme.onSurface,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
              ],
            ),
        ],
        items: [
          for (final e in sites.entries)
            DropdownMenuItem(
              value: e.key,
              child: Text(e.value, maxLines: 1, overflow: TextOverflow.ellipsis),
            ),
        ],
        onChanged: onChange == null
            ? null
            : (value) {
                if (value != null) onChange(value);
              },
      ),
    ),
  );
}
