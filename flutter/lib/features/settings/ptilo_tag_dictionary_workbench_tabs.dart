part of 'ptilo_tag_dictionary_settings_section.dart';

extension _PtiloTagDictionaryWorkbenchTabs
    on _PtiloTagDictionarySettingsSectionState {
  Widget _buildLookupTab(BuildContext context) {
    final l10n = context.t.ptilo;
    final tokens = context.venireTokens;
    final tt = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            for (final s in _kSearchSites)
              ChoiceChip(
                label: Text(s),
                selected: _searchSite == s,
                onSelected: (_) => _updateSearchSite(s),
              ),
          ],
        ),
        const SizedBox(height: 10),
        Row(
          children: [
            Expanded(
              child: TextField(
                key: const ValueKey('ptilo_dict_search_field'),
                controller: _searchCtrl,
                onSubmitted: (_) => _runSearch(),
                decoration: InputDecoration(
                  hintText: l10n.tag_dict_query_hint,
                  border: const OutlineInputBorder(),
                  isDense: true,
                ),
              ),
            ),
            const SizedBox(width: 8),
            FilledButton.tonalIcon(
              key: const ValueKey('ptilo_dict_search_btn'),
              onPressed: _runSearch,
              icon: const Icon(Icons.search_rounded, size: 16),
              label: Text(l10n.tag_dict_search_action),
            ),
          ],
        ),
        const SizedBox(height: 10),
        if (_searchResults.isEmpty)
          Text(
            l10n.tag_dict_empty_search,
            style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
          )
        else
          for (final card in _searchResults)
            Padding(
              padding: const EdgeInsets.only(bottom: 6),
              child: VenireSurfaceCard(
                variant: VenireSurfaceVariant.outlined,
                borderRadius: tokens.cardRadius,
                padding: const EdgeInsets.symmetric(
                  horizontal: 12,
                  vertical: 8,
                ),
                onTap: () async {
                  final changed = await showPtiloTagMeaningSheet(
                    context,
                    client: widget.client,
                    siteNamespace: card.siteNamespace,
                    service: card.subScope.isEmpty ? null : card.subScope,
                    rawTag: card.rawTag,
                    settingsStore: widget.settingsStore,
                  );
                  if (changed == true) {
                    await _runSearch();
                    await _loadAll();
                  }
                },
                child: Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            '${card.rawTag} → ${card.preferredDisplay?.displayName ?? card.canonicalTag}',
                            style: tt.titleSmall?.copyWith(
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          Text(
                            '${card.siteNamespace} · ${card.category} · ${card.postCount}',
                            style: tt.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                    const Icon(Icons.chevron_right_rounded, size: 18),
                  ],
                ),
              ),
            ),
      ],
    );
  }

  Widget _buildUserLayerTab(BuildContext context) {
    final l10n = context.t.ptilo;
    final tt = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    final tokens = context.venireTokens;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            Expanded(
              child: Text(
                l10n.tag_dict_overrides_title,
                style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w700),
              ),
            ),
            FilledButton.tonalIcon(
              key: const ValueKey('ptilo_dict_add_override_btn'),
              onPressed: () async {
                final ok = await showPtiloDictOverrideDialog(
                  context,
                  client: widget.client,
                );
                if (ok == true) await _loadAll();
              },
              icon: const Icon(Icons.add_rounded, size: 16),
              label: Text(l10n.tag_dict_add_override),
            ),
          ],
        ),
        const SizedBox(height: 8),
        if (_overrides.isEmpty)
          Text(
            l10n.tag_dict_no_overrides,
            style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
          )
        else
          for (final ov in _overrides)
            Padding(
              padding: const EdgeInsets.only(bottom: 6),
              child: VenireSurfaceCard(
                variant: VenireSurfaceVariant.outlined,
                borderRadius: tokens.cardRadius,
                padding: const EdgeInsets.symmetric(
                  horizontal: 12,
                  vertical: 8,
                ),
                child: Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            '${ov.rawTag} → ${ov.displayName}',
                            style: tt.titleSmall?.copyWith(
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          Text(
                            '${ov.siteNamespace}${ov.subScope.isEmpty ? '' : '/${ov.subScope}'} · ${ov.isLocked ? l10n.tag_dict_locked_badge : l10n.tag_dict_unlocked_badge}',
                            style: tt.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                    IconButton(
                      tooltip: l10n.tag_dict_edit,
                      onPressed: () async {
                        final ok = await showPtiloDictOverrideDialog(
                          context,
                          client: widget.client,
                          initialSite: ov.siteNamespace,
                          initialService: ov.subScope,
                          initialRawTag: ov.rawTag,
                          initialDisplayName: ov.displayName,
                          initialLocked: ov.isLocked,
                          initialNote: ov.note,
                        );
                        if (ok == true) await _loadAll();
                      },
                      icon: const Icon(Icons.edit_outlined, size: 18),
                    ),
                    IconButton(
                      key: ValueKey('ptilo_dict_del_override_${ov.rawTag}'),
                      tooltip: l10n.tag_dict_delete,
                      onPressed: () async {
                        await widget.client.dictionaryDeleteOverride(
                          site: ov.siteNamespace,
                          service: ov.subScope.isEmpty ? null : ov.subScope,
                          rawTag: ov.rawTag,
                          locale: ov.locale,
                        );
                        await _loadAll();
                      },
                      icon: Icon(
                        Icons.delete_outline,
                        color: scheme.error,
                        size: 18,
                      ),
                    ),
                  ],
                ),
              ),
            ),
        const SizedBox(height: 12),
        Row(
          children: [
            Expanded(
              child: Text(
                l10n.tag_dict_aliases_title,
                style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w700),
              ),
            ),
            FilledButton.tonalIcon(
              key: const ValueKey('ptilo_dict_add_alias_btn'),
              onPressed: () async {
                final ok = await showPtiloDictAliasDialog(
                  context,
                  client: widget.client,
                );
                if (ok == true) await _loadAll();
              },
              icon: const Icon(Icons.add_rounded, size: 16),
              label: Text(l10n.tag_dict_add_alias),
            ),
          ],
        ),
        const SizedBox(height: 8),
        if (_aliases.isEmpty)
          Text(
            l10n.tag_dict_no_aliases,
            style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
          )
        else
          for (final al in _aliases)
            Padding(
              padding: const EdgeInsets.only(bottom: 6),
              child: VenireSurfaceCard(
                variant: VenireSurfaceVariant.outlined,
                borderRadius: tokens.cardRadius,
                padding: const EdgeInsets.symmetric(
                  horizontal: 12,
                  vertical: 8,
                ),
                child: Row(
                  children: [
                    Expanded(
                      child: Text(
                        '${al.alias} ↦ ${al.targetCanonical} (${al.siteNamespace})',
                      ),
                    ),
                    IconButton(
                      key: ValueKey('ptilo_dict_del_alias_${al.alias}'),
                      tooltip: l10n.tag_dict_delete,
                      onPressed: () async {
                        await widget.client.dictionaryDeleteAlias(
                          site: al.siteNamespace,
                          service: al.subScope.isEmpty ? null : al.subScope,
                          alias: al.alias,
                          locale: al.locale,
                        );
                        await _loadAll();
                      },
                      icon: Icon(
                        Icons.delete_outline,
                        color: scheme.error,
                        size: 18,
                      ),
                    ),
                  ],
                ),
              ),
            ),
      ],
    );
  }

  Widget _buildObservedTab(BuildContext context) {
    final l10n = context.t.ptilo;
    final tt = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    final tokens = context.venireTokens;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(
          l10n.tag_dict_observed_hint,
          style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            for (final svc in _kObservedServices)
              ChoiceChip(
                key: ValueKey('ptilo_dict_observed_svc_$svc'),
                label: Text(svc),
                selected: _observedService == svc,
                onSelected: (_) => _updateObservedService(svc),
              ),
          ],
        ),
        const SizedBox(height: 10),
        if (_observedTags.isEmpty)
          Text(
            l10n.tag_dict_observed_empty,
            style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
          )
        else
          for (final tag in _observedTags)
            Padding(
              padding: const EdgeInsets.only(bottom: 6),
              child: VenireSurfaceCard(
                variant: VenireSurfaceVariant.outlined,
                borderRadius: tokens.cardRadius,
                padding: const EdgeInsets.symmetric(
                  horizontal: 12,
                  vertical: 8,
                ),
                child: Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            tag.rawTag,
                            style: tt.titleSmall?.copyWith(
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          Text(
                            '${tag.service} · ${l10n.tag_dict_observed_posts(count: tag.postCount)}',
                            style: tt.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                    OutlinedButton(
                      key: ValueKey(
                        'ptilo_dict_observed_override_${tag.rawTag}',
                      ),
                      onPressed: () async {
                        final ok = await showPtiloDictOverrideDialog(
                          context,
                          client: widget.client,
                          initialSite: tag.siteNamespace,
                          initialService: tag.service,
                          initialRawTag: tag.rawTag,
                        );
                        if (ok == true) await _loadAll();
                      },
                      child: Text(l10n.tag_dict_create_override_for_tag),
                    ),
                  ],
                ),
              ),
            ),
      ],
    );
  }
}
