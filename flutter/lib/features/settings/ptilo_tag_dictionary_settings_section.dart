import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_tag_meaning_sheet.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_tag_dictionary_dialogs.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

const _kSearchSites = ['pixiv', 'danbooru', 'e621', 'gelbooru', 'pawchive'];
const _kObservedServices = [
  'fanbox',
  'patreon',
  'fantia',
  'gumroad',
  'subscribestar',
];

/// 多站点标签词典设置与工作台：
/// - 在 Material 3 Expressive 与 EnergyUI（发丝描边、能量微光线、1+1=3 交叠徽标）间自动适配；
/// - 全部持久化状态直连 Rust `dictionary.*` / `tags.*` 与 `PtiloSettingsStore`。
class PtiloTagDictionarySettingsSection extends StatefulWidget {
  const PtiloTagDictionarySettingsSection({
    super.key,
    required this.client,
    required this.settingsStore,
  });

  final PtiloCoreClient client;
  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloTagDictionarySettingsSection> createState() =>
      _PtiloTagDictionarySettingsSectionState();
}

class _PtiloTagDictionarySettingsSectionState
    extends State<PtiloTagDictionarySettingsSection> {
  final _searchCtrl = TextEditingController();

  bool _loading = true;
  bool _syncingPreset = false;
  bool _buildingCrossLink = false;
  int _activeTab = 0;
  String _searchSite = 'pixiv';
  String _observedService = 'fanbox';
  String? _statusMessage;
  bool _statusIsError = false;

  PtiloDictionaryStatus? _status;
  List<PtiloDictionaryPreset> _presets = const [];
  List<PtiloResolvedTagCard> _searchResults = const [];
  List<PtiloUserTagOverride> _overrides = const [];
  List<PtiloUserTagAlias> _aliases = const [];
  List<PtiloObservedArchiveTag> _observedTags = const [];

  @override
  void initState() {
    super.initState();
    _loadAll();
  }

  @override
  void dispose() {
    _searchCtrl.dispose();
    super.dispose();
  }

  Future<void> _loadAll() async {
    setState(() {
      _loading = true;
    });
    final client = widget.client;
    try {
      final results = await Future.wait<Object?>([
        client.dictionaryStatus(),
        client.dictionaryPresets(),
        client.dictionaryListOverrides(),
        client.dictionaryListAliases(),
        client.listObservedArchiveTags(service: _observedService, limit: 30),
      ]);
      if (!mounted) return;
      setState(() {
        _status = results[0]! as PtiloDictionaryStatus;
        _presets = results[1]! as List<PtiloDictionaryPreset>;
        _overrides = results[2]! as List<PtiloUserTagOverride>;
        _aliases = results[3]! as List<PtiloUserTagAlias>;
        _observedTags = results[4]! as List<PtiloObservedArchiveTag>;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _statusMessage = e.toString();
        _statusIsError = true;
        _loading = false;
      });
    }
  }

  Future<void> _syncPreset(PtiloDictionaryPreset preset) async {
    final l10n = context.t.ptilo;
    setState(() {
      _syncingPreset = true;
      _statusMessage = l10n.tag_dict_syncing;
      _statusIsError = false;
    });
    try {
      final rep = await widget.client.dictionarySync(preset: preset.id);
      if (!mounted) return;
      setState(() {
        _syncingPreset = false;
        _statusMessage = l10n.tag_dict_import_success(
          site: rep.siteNamespace,
          rev: rep.revision,
          rows: rep.rowCount,
        );
        _statusIsError = false;
      });
      await _loadAll();
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _syncingPreset = false;
        _statusMessage = e.toString();
        _statusIsError = true;
      });
    }
  }

  Future<void> _buildCrossLinks() async {
    final l10n = context.t.ptilo;
    setState(() {
      _buildingCrossLink = true;
      _statusMessage = l10n.tag_dict_crosslink_building;
      _statusIsError = false;
    });
    try {
      final rep = await widget.client.dictionaryBuildCrossLinks(
        sourceSite: 'pixiv',
        targetSite: 'danbooru',
      );
      if (!mounted) return;
      setState(() {
        _buildingCrossLink = false;
        _statusMessage = l10n.tag_dict_crosslink_success(
          links: rep.linkCount,
          names: rep.byName,
          aliases: rep.byAlias,
          other: rep.byOtherName,
        );
        _statusIsError = false;
      });
      await _loadAll();
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _buildingCrossLink = false;
        _statusMessage = e.toString();
        _statusIsError = true;
      });
    }
  }

  Future<void> _runSearch() async {
    final q = _searchCtrl.text.trim();
    if (q.isEmpty) return;
    setState(() => _loading = true);
    try {
      final hits = await widget.client.searchTags(
        site: _searchSite,
        query: q,
        limit: 20,
      );
      if (!mounted) return;
      setState(() {
        _searchResults = hits;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _statusMessage = e.toString();
        _statusIsError = true;
        _loading = false;
      });
    }
  }

  Future<void> _loadObservedOnly() async {
    setState(() => _loading = true);
    try {
      final items = await widget.client.listObservedArchiveTags(
        service: _observedService,
        limit: 30,
      );
      if (!mounted) return;
      setState(() {
        _observedTags = items;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _statusMessage = e.toString();
        _statusIsError = true;
        _loading = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.t.ptilo;
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final tokens = context.venireTokens;
    final isEnergy = context.isVenireEnergyTheme;
    final family =
        VenireEnergyScope.maybeOf(context) ?? VenireEnergyAccentFamily.cyan;
    final onlineLookup = widget.settingsStore.boolValue(
      'tagDictionary.enableOnlineLookup',
      false,
    );
    final llmFallback = widget.settingsStore.boolValue(
      'tagDictionary.enableLlmFallback',
      false,
    );
    final st = _status;
    PtiloDictionarySiteEntry? crossLinks;
    for (final site in st?.sites ?? const <PtiloDictionarySiteEntry>[]) {
      if (site.siteNamespace == 'cross_links') {
        crossLinks = site;
        break;
      }
    }

    return VenireSurfaceCard(
      key: const ValueKey('ptilo_tag_dictionary_settings_section'),
      variant: VenireSurfaceVariant.tonal,
      borderRadius: tokens.cardRadius,
      padding: EdgeInsets.zero,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (isEnergy) const VenireEnergyHeaderHorizon(height: 2.2),
          Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (isEnergy)
                  Row(
                    children: [
                      VenireEnergyOverlapBadge(
                        icon: Icons.translate_rounded,
                        family: family,
                        size: 36,
                      ),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              l10n.tag_dict_section_title,
                              style: tt.titleMedium?.copyWith(
                                fontWeight: FontWeight.w800,
                              ),
                            ),
                            const SizedBox(height: 2),
                            Text(
                              l10n.tag_dict_section_subtitle,
                              style: tt.bodySmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  )
                else
                  VenireSectionHeader(
                    icon: Icons.translate_rounded,
                    title: l10n.tag_dict_section_title,
                    subtitle: l10n.tag_dict_section_subtitle,
                  ),
                const SizedBox(height: 12),
                if (st != null)
                  Wrap(
                    spacing: 8,
                    runSpacing: 6,
                    children: [
                      _StatChip(
                        label: l10n.tag_dict_stat_sites(count: st.siteCount),
                      ),
                      _StatChip(
                        label: l10n.tag_dict_stat_overrides(
                          count: st.userOverrideCount,
                        ),
                      ),
                      _StatChip(
                        label: l10n.tag_dict_stat_aliases(
                          count: st.userAliasCount,
                        ),
                      ),
                      _StatChip(
                        label: l10n.tag_dict_stat_observed(
                          count: st.observedArchiveTagCount,
                        ),
                      ),
                    ],
                  ),
                if (_loading || _syncingPreset || _buildingCrossLink) ...[
                  const SizedBox(height: 10),
                  const LinearProgressIndicator(),
                ],
                if (_statusMessage != null) ...[
                  const SizedBox(height: 10),
                  Text(
                    _statusMessage!,
                    style: tt.bodySmall?.copyWith(
                      color: _statusIsError ? scheme.error : scheme.primary,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ],
                const SizedBox(height: 12),
                Text(
                  l10n.tag_dict_presets_title,
                  style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w700),
                ),
                const SizedBox(height: 8),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    for (final preset in _presets)
                      VenireSurfaceCard(
                        variant: VenireSurfaceVariant.outlined,
                        borderRadius: tokens.cardRadius,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 12,
                          vertical: 10,
                        ),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Text(
                              preset.title,
                              style: tt.labelLarge?.copyWith(
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                            const SizedBox(height: 2),
                            Text(
                              '${preset.site} · ~${preset.approxSizeMb} MB',
                              style: tt.bodySmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                              ),
                            ),
                            const SizedBox(height: 8),
                            FilledButton.tonalIcon(
                              key: ValueKey(
                                'ptilo_dict_sync_preset_${preset.id}',
                              ),
                              onPressed: _syncingPreset
                                  ? null
                                  : () => _syncPreset(preset),
                              icon: const Icon(Icons.sync_rounded, size: 16),
                              label: Text(l10n.tag_dict_sync_preset),
                            ),
                          ],
                        ),
                      ),
                  ],
                ),
                const SizedBox(height: 12),
                VenireSurfaceCard(
                  variant: VenireSurfaceVariant.outlined,
                  borderRadius: tokens.cardRadius,
                  padding: const EdgeInsets.symmetric(
                    horizontal: 12,
                    vertical: 10,
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Text(
                        l10n.tag_dict_crosslink_title,
                        style: tt.labelLarge?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        l10n.tag_dict_crosslink_subtitle,
                        style: tt.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        crossLinks != null
                            ? l10n.tag_dict_crosslink_current(
                                count: crossLinks.rowCount,
                              )
                            : l10n.tag_dict_crosslink_none,
                        style: tt.bodySmall?.copyWith(
                          color: crossLinks != null
                              ? scheme.primary
                              : scheme.onSurfaceVariant,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                      const SizedBox(height: 8),
                      FilledButton.tonalIcon(
                        key: const ValueKey('ptilo_dict_crosslink_build_btn'),
                        onPressed: _syncingPreset || _buildingCrossLink
                            ? null
                            : _buildCrossLinks,
                        icon: const Icon(Icons.link_rounded, size: 16),
                        label: Text(l10n.tag_dict_crosslink_build),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 12),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    OutlinedButton.icon(
                      key: const ValueKey('ptilo_dict_import_local_btn'),
                      onPressed: () async {
                        final rep = await showPtiloDictImportDialog(
                          context,
                          client: widget.client,
                        );
                        if (rep != null && mounted) {
                          setState(() {
                            _statusMessage = l10n.tag_dict_import_success(
                              site: rep.siteNamespace,
                              rev: rep.revision,
                              rows: rep.rowCount,
                            );
                            _statusIsError = false;
                          });
                          await _loadAll();
                        }
                      },
                      icon: const Icon(Icons.upload_file_rounded, size: 16),
                      label: Text(l10n.tag_dict_import_local),
                    ),
                    OutlinedButton.icon(
                      key: const ValueKey('ptilo_dict_versions_btn'),
                      onPressed: () async {
                        final rolled = await showPtiloDictVersionsDialog(
                          context,
                          client: widget.client,
                        );
                        if (rolled == true && mounted) {
                          await _loadAll();
                        }
                      },
                      icon: const Icon(Icons.history_rounded, size: 16),
                      label: Text(l10n.tag_dict_versions),
                    ),
                  ],
                ),
                const VenireDivider(),
                VenireSwitchListTile(
                  key: const ValueKey('ptilo_dict_online_lookup_switch'),
                  dense: true,
                  contentPadding: EdgeInsets.zero,
                  title: Text(l10n.tag_dict_online_lookup_title),
                  subtitle: Text(l10n.tag_dict_online_lookup_subtitle),
                  value: onlineLookup,
                  onChanged: (v) async {
                    await widget.settingsStore.setValues({
                      'tagDictionary.enableOnlineLookup': v,
                    });
                    if (mounted) setState(() {});
                  },
                ),
                VenireSwitchListTile(
                  key: const ValueKey('ptilo_dict_llm_fallback_switch'),
                  dense: true,
                  contentPadding: EdgeInsets.zero,
                  title: Text(l10n.tag_dict_llm_fallback_title),
                  subtitle: Text(l10n.tag_dict_llm_fallback_subtitle),
                  value: llmFallback,
                  onChanged: (v) async {
                    await widget.settingsStore.setValues({
                      'tagDictionary.enableLlmFallback': v,
                    });
                    if (mounted) setState(() {});
                  },
                ),
                const VenireDivider(),
                SegmentedButton<int>(
                  key: const ValueKey('ptilo_dict_workbench_tabs'),
                  segments: [
                    ButtonSegment(
                      value: 0,
                      icon: const Icon(Icons.search_rounded, size: 16),
                      label: Text(l10n.tag_dict_tab_lookup),
                    ),
                    ButtonSegment(
                      value: 1,
                      icon: const Icon(Icons.edit_note_rounded, size: 16),
                      label: Text(l10n.tag_dict_tab_user_layer),
                    ),
                    ButtonSegment(
                      value: 2,
                      icon: const Icon(Icons.inventory_2_outlined, size: 16),
                      label: Text(l10n.tag_dict_tab_observed),
                    ),
                  ],
                  selected: {_activeTab},
                  onSelectionChanged: (s) {
                    setState(() => _activeTab = s.first);
                  },
                ),
                const SizedBox(height: 12),
                if (_activeTab == 0) _buildLookupTab(context),
                if (_activeTab == 1) _buildUserLayerTab(context),
                if (_activeTab == 2) _buildObservedTab(context),
              ],
            ),
          ),
        ],
      ),
    );
  }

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
                onSelected: (_) => setState(() => _searchSite = s),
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
                onSelected: (_) {
                  setState(() => _observedService = svc);
                  _loadObservedOnly();
                },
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

class _StatChip extends StatelessWidget {
  const _StatChip({required this.label});

  final String label;

  @override
  Widget build(BuildContext context) =>
      Chip(label: Text(label), visualDensity: VisualDensity.compact);
}
