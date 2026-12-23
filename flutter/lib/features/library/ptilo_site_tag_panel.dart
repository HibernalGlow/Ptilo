import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import '../../core/ptilo_async_image.dart';
import '../../i18n/strings.g.dart';
import '../../shell/ptilo_active_site_scope.dart';
import '../../shell/ptilo_site_strings.dart';
import '../../workspace/ptilo_workspace_controller.dart';
import '../../workspace/ptilo_external_engine_resolver.dart';
import '../settings/ptilo_settings_l10n.dart';
import 'ptilo_tag_conflict_dialog.dart';

part 'ptilo_site_tag_panel_parts.dart';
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
  bool allowSubTab = false;
  bool allowRegexMode = false;
  String? site;
  final input = TextEditingController();
  bool saving = false;
  final _fetched = <String, PtiloArtworkItem>{};
  final _loading = <String>{};

  bool get _inAllowlistMode => muted && allowSubTab;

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

  Future<void> _removeConflictingExistingRules(
    String source,
    List<PtiloTagConflictHit> hits,
  ) async {
    final c = widget.controller;
    final seen = <String>{};
    for (final hit in hits) {
      final key =
          '${hit.existingAllow}:${hit.existingFilterMode}:${hit.existingTag.toLowerCase()}';
      if (!seen.add(key)) continue;
      if (hit.existingAllow) {
        await c.removeAllowTagRule(
          PtiloAllowTagRule(
            sourceId: tagSourceKey(source),
            tagName: hit.existingTag,
            filterMode: hit.existingFilterMode,
          ),
        );
      } else {
        await c.setSiteTag(
          source,
          hit.existingTag,
          muted: true,
          enabled: false,
        );
      }
    }
  }

  Future<void> change(String source, String tag, bool enabled) async {
    final trimmed = tag.trim();
    if (saving || trimmed.isEmpty) return;
    setState(() => saving = true);
    try {
      final isAllow = _inAllowlistMode;
      final filterMode = isAllow && allowRegexMode ? 1 : 0;
      if (enabled && muted) {
        final hits = await widget.controller.checkTagRuleConflicts(
          source: source,
          tag: trimmed,
          incomingAllow: isAllow,
          filterMode: filterMode,
        );
        if (!mounted) return;
        if (hits.isNotEmpty) {
          final decision = await showPtiloTagConflictDialog(
            context,
            incomingTag: trimmed,
            incomingAllow: isAllow,
            incomingIsRegex: filterMode == 1,
            hits: hits,
          );
          if (!mounted) return;
          if (decision == PtiloTagConflictResolution.cancel ||
              decision ==
                  PtiloTagConflictResolution.keepExistingCancelIncoming) {
            return;
          }
          if (decision ==
              PtiloTagConflictResolution.keepIncomingReplaceExisting) {
            await _removeConflictingExistingRules(source, hits);
          }
        }
      }
      if (isAllow) {
        if (enabled) {
          await widget.controller.addAllowTagRule(
            source,
            trimmed,
            filterMode: filterMode,
            enabled: true,
          );
        }
      } else {
        await widget.controller.setSiteTag(
          source,
          trimmed,
          muted: muted,
          enabled: enabled,
        );
      }
      if (mounted && enabled && input.text.trim() == trimmed) input.clear();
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

  Future<void> _toggleAllowRule(PtiloAllowTagRule rule) async {
    if (saving) return;
    setState(() => saving = true);
    try {
      await widget.controller.toggleAllowTagRule(rule, !rule.enabled);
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

  Future<void> _removeAllowRule(PtiloAllowTagRule rule) async {
    if (saving) return;
    setState(() => saving = true);
    try {
      await widget.controller.removeAllowTagRule(rule);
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
    final isAllow = _inAllowlistMode;
    final addAccentBg = isAllow
        ? scheme.primaryContainer
        : (muted ? scheme.errorContainer : scheme.secondaryContainer);
    final addAccentFg = isAllow
        ? scheme.onPrimaryContainer
        : (muted ? scheme.onErrorContainer : scheme.onSecondaryContainer);
    final hint = isAllow
        ? (allowRegexMode
              ? ptiloL10n(context, '输入正则白名单规则后回车添加', 'Regex allow rule...')
              : ptiloL10n(context, '输入白名单标签后回车放行', 'Allowlist tag...'))
        : s.tagInput;
    return TextField(
      controller: input,
      enabled: !saving,
      key: ValueKey(
        isAllow
            ? 'ptilo_allow_tag_input'
            : (muted ? 'ptilo_mute_tag_input' : 'ptilo_favorite_tag_input'),
      ),
      style: tt.bodyMedium,
      onChanged: (_) => setState(() {}),
      onSubmitted: (value) => change(source, value, true),
      decoration: InputDecoration(
        isDense: true,
        filled: true,
        fillColor: scheme.surfaceContainerHigh.withValues(alpha: 0.72),
        hintText: hint,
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
              if (isAllow) ...[
                Tooltip(
                  message: ptiloL10n(
                    context,
                    '切换正则匹配模式',
                    'Toggle regex matching',
                  ),
                  child: InkWell(
                    key: const ValueKey('ptilo_allow_tag_regex_toggle'),
                    borderRadius: BorderRadius.circular(8),
                    onTap: saving
                        ? null
                        : () =>
                              setState(() => allowRegexMode = !allowRegexMode),
                    child: Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 7,
                        vertical: 4,
                      ),
                      decoration: BoxDecoration(
                        color: allowRegexMode
                            ? scheme.tertiaryContainer
                            : Colors.transparent,
                        borderRadius: BorderRadius.circular(8),
                        border: Border.all(
                          color: allowRegexMode
                              ? scheme.tertiary.withValues(alpha: 0.5)
                              : scheme.outlineVariant.withValues(alpha: 0.45),
                        ),
                      ),
                      child: Text(
                        '.*',
                        style: tt.labelSmall?.copyWith(
                          fontWeight: FontWeight.w800,
                          color: allowRegexMode
                              ? scheme.onTertiaryContainer
                              : scheme.onSurfaceVariant,
                        ),
                      ),
                    ),
                  ),
                ),
                const SizedBox(width: 4),
              ],
              Material(
                color: canAdd ? addAccentBg : Colors.transparent,
                borderRadius: BorderRadius.circular(10),
                child: IconButton(
                  key: ValueKey(
                    isAllow
                        ? 'ptilo_allow_tag_add_btn'
                        : (muted
                              ? 'ptilo_mute_tag_add_btn'
                              : 'ptilo_favorite_tag_add_btn'),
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
        : _inAllowlistMode
        ? ptiloL10n(
            context,
            '白名单规则优先于标签黑名单放行（作品/作者屏蔽仍生效）',
            'Allowlist overrides tag mutes (work/artist mutes still apply)',
          )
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
        final allowRules = c.allowTagsForSite(source);
        final query = input.text.trim().toLowerCase();
        final visible = tags
            .where((tag) => tag.toLowerCase().contains(query))
            .toList();
        final visibleAllow = allowRules
            .where((rule) => rule.tagName.toLowerCase().contains(query))
            .toList();
        final activeCount = _inAllowlistMode ? allowRules.length : tags.length;
        final visibleCount = _inAllowlistMode
            ? visibleAllow.length
            : visible.length;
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
                        if (activeCount > 0) ...[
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
                                  ? '$activeCount'
                                  : '$visibleCount/$activeCount',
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
              if (muted) ...[
                const SizedBox(height: 10),
                _MuteSubListSegmentedToggle(
                  allowSelected: allowSubTab,
                  blockCount: tags.length,
                  allowCount: allowRules.length,
                  enabled: !saving,
                  onChanged: (value) => setState(() {
                    allowSubTab = value;
                    input.clear();
                  }),
                ),
              ],
              const SizedBox(height: 10),
              _buildSearchField(context, source, query),
              const SizedBox(height: 12),
              if (_inAllowlistMode)
                if (visibleAllow.isEmpty)
                  _buildEmptyState(context, query)
                else
                  _AllowlistRuleChipWrap(
                    rules: visibleAllow,
                    saving: saving,
                    onToggle: _toggleAllowRule,
                    onRemove: _removeAllowRule,
                  )
              else if (visible.isEmpty)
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


