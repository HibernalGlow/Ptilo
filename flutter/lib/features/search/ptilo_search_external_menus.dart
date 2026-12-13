part of 'ptilo_search_external_controls_bar.dart';

extension _SearchMenus on PtiloExternalCapabilityControlBar {
  // Keep the trigger and its full label accessible even in a floating window.
  Widget _menu({
    required BuildContext context,
    required Key key,
    required String tooltip,
    required String label,
    required IconData icon,
    required bool compact,
    required List<VenireMoreMenuItem> Function() items,
    bool highlighted = false,
  }) {
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    final fg = highlighted ? colors.onSecondaryContainer : colors.onSurface;
    return VenireMoreMenuButton(
      key: key,
      tooltip: '$tooltip · $label',
      placement: PopupPlacement.overAnchorStart,
      itemsBuilder: (_) => items(),
      child: DecoratedBox(
        decoration: ShapeDecoration(
          shape: const StadiumBorder(),
          color: highlighted
              ? colors.secondaryContainer
              : colors.surfaceContainer,
        ),
        child: Padding(
          padding: EdgeInsets.symmetric(horizontal: compact ? 6 : 12),
          child: ConstrainedBox(
            constraints: const BoxConstraints(minHeight: 40),
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                if (!compact) ...[
                  Icon(icon, color: fg, size: 17),
                  const SizedBox(width: 6),
                ],
                Flexible(
                  child: Text(
                    label,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: theme.textTheme.labelLarge?.copyWith(color: fg),
                  ),
                ),
                Icon(Icons.expand_more_rounded, color: fg, size: 16),
              ],
            ),
          ),
        ),
      ),
    );
  }

  Widget _sourceMenu(BuildContext context, bool compact) {
    final c = controller;
    final id = c.activeSearchSourceId;
    final s = siteStrings(context);
    final scope = PtiloWorkspaceSwitcherScope.maybeOf(context);
    final query = c.searchQuery.trim();
    final sources = <String, String>{
      'pixiv': 'Pixiv',
      if (c.inheritedExternalSources.isNotEmpty) 'all_prisma': s.acrossSources,
      for (final src in c.enabledExternalSources)
        src.descriptor.id: src.descriptor.displayName,
    };
    return _menu(
      context: context,
      key: const ValueKey('ptilo_source_selector_dropdown'),
      tooltip: s.sources,
      label: sources[id] ?? c.sourceCapabilities.displayNameOf(id),
      icon: Icons.public_rounded,
      compact: compact,
      items: () {
        final registry = scope?.registry;
        final others = registry == null || query.isEmpty
            ? null
            : (registry.orderedWorkspaces.isEmpty
                      ? registry.workspaces
                      : registry.orderedWorkspaces)
                  .where((w) => w.id != registry.activeWorkspaceId)
                  .toList();
        return [
          if (onOpenSourceTools != null)
            VenireMoreMenuItem(
              key: const ValueKey('ptilo_source_scope_expand_btn'),
              label: s.sourceTools,
              icon: Icons.tune_rounded,
              onPressed: onOpenSourceTools,
            ),
          if (others != null)
            for (final (index, ws) in others.indexed)
              VenireMoreMenuItem(
                key: ValueKey('ptilo_cross_site_research_${ws.id}'),
                sectionTitle: index == 0 ? s.searchElsewhere : null,
                label: ws.name,
                icon: Icons.travel_explore_rounded,
                onPressed: () async {
                  if (scope!.onCrossSiteReSearch != null) {
                    await scope.onCrossSiteReSearch!(ws.id, query);
                  } else {
                    await scope.onSwitchWorkspace(ws.id);
                    c.setSearchDraft(query);
                    await c.executeRemoteSearch(refresh: true);
                  }
                },
              ),
          for (final entry in sources.entries)
            VenireMoreMenuItem(
              key: ValueKey('ptilo_src_${entry.key}'),
              sectionTitle: entry.key == 'pixiv' ? s.sources : null,
              dividerBefore: entry.key == 'pixiv',
              label: entry.value,
              checked: entry.key == id,
              onPressed: () => c.selectSearchSource(entry.key),
            ),
        ];
      },
    );
  }

  Widget _sortMenu(
    BuildContext context,
    PtiloCollectionFilterButton filter,
    bool compact,
  ) {
    final c = controller;
    final s = siteStrings(context);
    final id = c.activeSearchSourceId;
    final caps = c.externalSiteCapabilitiesCache[id];
    final protocol = PtiloSiteProtocol.forSource(id);
    final sorts = protocol.sorts.isNotEmpty
        ? protocol.sorts
        : [
            if (caps?['sorts'] case List list)
              ...list.whereType<String>().where((v) => v.isNotEmpty),
          ];
    final ranges = <String>[
      if (caps?['supportsPopular'] == true && caps?['popularRanges'] is List)
        ...(caps!['popularRanges'] as List).whereType<String>().where(
          (r) => r.isNotEmpty,
        ),
    ];
    final range = c.activeExternalPopularRange;
    final date = c.activeExternalPopularDate;
    final sort = sorts.contains(c.activeExternalSort)
        ? c.activeExternalSort
        : sorts.firstOrNull;
    final online = range != null
        ? _rangeLabel(context, range)
        : sort == null
        ? s.siteOrder
        : PtiloExternalCapabilityControlBar._sortLabel(context, sort);
    final rules = c.collectionFilterFor(_scope).effectiveSortRules;
    final local = rules.isNotEmpty;
    final label = !local
        ? online
        : s.localSort(
            order: rules
                .map((r) => PtiloCollectionFilterButton.ruleLabel(context, r))
                .join(' › '),
          );

    void siteOrder(VoidCallback select) {
      if (local) {
        c.updateCollectionFilter(_scope, (f) => f.clearDimension('sort'));
      }
      select();
    }

    return _menu(
      context: context,
      key: const ValueKey('ptilo_ext_sort_dropdown'),
      tooltip: local ? '${s.siteOrder} · $online' : s.orderBy,
      label: label,
      icon: Icons.sort_rounded,
      compact: compact,
      highlighted: local || range != null || sort != sorts.firstOrNull,
      items: () => [
        for (final (i, value) in sorts.indexed)
          VenireMoreMenuItem(
            key: ValueKey('ptilo_ext_sort_$value'),
            sectionTitle: i == 0 ? s.siteOrder : null,
            label: PtiloExternalCapabilityControlBar._sortLabel(context, value),
            checked: !local && range == null && sort == value,
            onPressed: () => siteOrder(() => c.setExternalSort(value)),
          ),
        if (sorts.isEmpty && (ranges.isNotEmpty || range != null))
          VenireMoreMenuItem(
            key: const ValueKey('ptilo_ext_range_latest'),
            sectionTitle: s.siteOrder,
            label: s.latest,
            checked: !local && range == null,
            onPressed: () => siteOrder(() => c.setExternalPopularRange(null)),
          ),
        for (final value in ranges)
          VenireMoreMenuItem(
            key: ValueKey('ptilo_ext_range_$value'),
            sectionTitle: value == ranges.first ? s.popular : null,
            label: _rangeLabel(context, value),
            checked: !local && range == value,
            onPressed: () => siteOrder(() => c.setExternalPopularRange(value)),
          ),
        if (caps?['supportsPopularDate'] == true)
          VenireMoreMenuItem(
            key: const ValueKey('ptilo_ext_popular_date_btn'),
            label: date ?? s.history,
            icon: Icons.calendar_month_outlined,
            onPressed: () => _pickPopularDate(context),
          ),
        if (date != null)
          VenireMoreMenuItem(
            label: s.clearDate,
            onPressed: () => c.setExternalPopularDate(null),
          ),
        ...filter.resultSortItems(context),
      ],
    );
  }

  Widget _ratingMenu(BuildContext context, bool compact) {
    final c = controller;
    final active = c.safeBooruSearch ? 'safe' : c.activeExternalRating;
    final s = siteStrings(context);
    return _menu(
      context: context,
      key: const ValueKey('ptilo_ext_rating_dropdown'),
      tooltip: s.rating,
      label: PtiloExternalCapabilityControlBar._ratingLabel(context, active),
      icon: Icons.shield_outlined,
      compact: compact,
      items: () => [
        for (final value in [
          if (!c.safeBooruSearch) 'all',
          'safe',
          if (!c.safeBooruSearch) ...[
            if (ptiloOfficialLoginUrl(c.activeSearchSourceId) != null)
              'sensitive',
            'questionable',
            'explicit',
          ],
        ])
          VenireMoreMenuItem(
            key: ValueKey('ptilo_ext_rating_$value'),
            label: PtiloExternalCapabilityControlBar._ratingLabel(
              context,
              value,
            ),
            checked: active == value,
            onPressed: () => c.setExternalRating(value),
          ),
      ],
    );
  }

  Future<void> _openUploaders(BuildContext context) async {
    final c = controller;
    final source = c.activeSearchSourceId;
    final site = c.uploaderSite(source);
    final s = siteStrings(context);
    final chosen = await showVenireDialog<String>(
      context: context,
      title: s.followedUploaders,
      icon: Icons.people_outline_rounded,
      maxWidth: 420,
      builder: (ctx) => ListenableBuilder(
        listenable: c,
        builder: (ctx, _) {
          final entries = c.followedUploaders.entries
              .where((e) => e.key.$1 == site)
              .toList(growable: false);
          final scheme = Theme.of(ctx).colorScheme;
          if (entries.isEmpty) {
            return Padding(
              padding: const EdgeInsets.symmetric(vertical: 12),
              child: Text(
                s.noUploaders,
                style: Theme.of(ctx).textTheme.bodyMedium?.copyWith(
                  color: scheme.onSurfaceVariant,
                ),
              ),
            );
          }
          return M3EList(
            itemCount: entries.length,
            outerRadius: 16,
            innerRadius: 4,
            itemBuilder: (itemCtx, i) {
              final entry = entries[i];
              return M3EListItem(
                leading: VenireTonalIconBadge(
                  child: VenireAutoGlyphIcon.fromIconData(
                    Icons.person_outline_rounded,
                    size: 18,
                    color: VenireTonalIconBadge.foregroundColorOf(itemCtx),
                  ),
                ),
                headline: entry.value,
                onTap: () => Navigator.pop(ctx, entry.value),
                trailing: M3EIconButton(
                  tooltip: s.unfollowUploader,
                  variant: M3EIconButtonVariant.tonal,
                  size: M3EIconButtonSize.xs,
                  shape: M3EIconButtonShapeVariant.round,
                  icon: VenireAutoGlyphIcon.fromIconData(
                    Icons.person_remove_outlined,
                    size: 16,
                  ),
                  onPressed: c.pendingUploaderFollows.contains(entry.key)
                      ? null
                      : () async {
                          final ok = await c.toggleUploaderFollow(
                            source,
                            entry.value,
                          );
                          if (!ok && context.mounted) {
                            ScaffoldMessenger.of(context).showSnackBar(
                              SnackBar(content: Text(s.uploaderError)),
                            );
                          }
                        },
                ),
              );
            },
          );
        },
      ),
      actionsBuilder: (ctx) => [
        M3EButton.text(
          size: M3EButtonSize.sm,
          onPressed: () => Navigator.of(ctx).pop(),
          child: Text(MaterialLocalizations.of(ctx).closeButtonLabel),
        ),
      ],
    );
    if (chosen != null && context.mounted && c.activeSearchSourceId == source) {
      await c.searchUploader(source, chosen);
    }
  }

  Widget _moreMenu(BuildContext context, bool compact) {
    final c = controller;
    final s = siteStrings(context);
    final query = c.searchQuery.trim();
    return VenireMoreMenuButton(
      key: const ValueKey('ptilo_external_more'),
      tooltip: s.moreActions,
      size: 40,
      icon: Icons.more_horiz_rounded,
      itemsBuilder: (_) => [
        if (compact && onSavePreset != null)
          VenireMoreMenuItem(
            key: const ValueKey('ptilo_search_save_preset_chip'),
            icon: Icons.bookmark_add_outlined,
            label: s.savePreset,
            onPressed: onSavePreset,
          ),
        if (compact || c.activeSearchSourceId == 'all_prisma')
          VenireMoreMenuItem(
            key: const ValueKey('ptilo_ext_controls_refresh_menu'),
            icon: Icons.refresh_rounded,
            label: s.refresh,
            onPressed: onRefresh,
          ),
        if (c.uploaderSite(c.activeSearchSourceId) != null)
          VenireMoreMenuItem(
            key: const ValueKey('site_followed_uploaders'),
            icon: Icons.people_outline,
            label: s.followedUploaders,
            onPressed: () => _openUploaders(context),
          ),
        if (ptiloOfficialLoginUrl(c.activeSearchSourceId) != null)
          VenireMoreMenuItem(
            key: const ValueKey('ptilo_ext_account'),
            icon: Icons.manage_accounts_outlined,
            label: s.account,
            onPressed: () => _account(context),
          ),
        if (c.activeSearchSourceId != 'all_prisma') ...[
          VenireMoreMenuItem(
            key: const ValueKey('ptilo_ext_open_browser_btn'),
            icon: Icons.open_in_new_rounded,
            label: query.isEmpty ? s.openSite : s.openTag,
            onPressed: () => c.openTagInBrowser(query),
          ),
          if (onOpenWebCheck != null)
            VenireMoreMenuItem(
              key: const ValueKey('ptilo_external_web_challenge_btn'),
              icon: Icons.verified_user_outlined,
              label: s.webCheck,
              onPressed: onOpenWebCheck,
            ),
        ],
      ],
    );
  }
}
