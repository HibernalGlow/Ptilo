import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_tag_meaning_sheet.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_tag_dictionary_dialogs.dart';
import 'package:ptilo_flutter/features/settings/ptilo_tag_dictionary_preset_card.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

part 'ptilo_tag_dictionary_workbench_tabs.dart';

const _kSearchSites = ['pixiv', 'danbooru', 'e621', 'gelbooru', 'pawchive'];
const _kObservedServices = [
  'fanbox',
  'patreon',
  'fantia',
  'gumroad',
  'subscribestar',
];

/// 多站点标签词典设置与工作台：
/// - 明确展示各预设的「已下载 / 未下载 / 有上游更新 / 下载进度」状态；
/// - 支持一键检查上游更新与流式下载/写入进度轮询；
/// - 遵循 Material 3 Expressive 与 EnergyUI（零 VenireSwitchListTile / 紧凑微控件）。
class PtiloTagDictionarySettingsSection extends StatefulWidget {
  const PtiloTagDictionarySettingsSection({
    super.key,
    required this.client,
    required this.settingsStore,
    this.onDataChanged,
  });

  final PtiloCoreClient client;
  final PtiloSettingsStore settingsStore;
  final VoidCallback? onDataChanged;

  @override
  State<PtiloTagDictionarySettingsSection> createState() =>
      _PtiloTagDictionarySettingsSectionState();
}

class _PtiloTagDictionarySettingsSectionState
    extends State<PtiloTagDictionarySettingsSection> {
  final _searchCtrl = TextEditingController();

  bool _loading = true;
  String? _syncingPresetId;
  bool _checkingUpdates = false;
  bool _buildingCrossLink = false;
  int _activeTab = 0;
  String _searchSite = 'pixiv';
  String _observedService = 'fanbox';
  String? _statusMessage;
  bool _statusIsError = false;

  Timer? _progressPollTimer;
  PtiloDictionaryStatus? _status;
  List<PtiloDictionaryPreset> _presets = const [];
  Map<String, PtiloDictionaryUpstreamCheckItem> _upstreamByPreset = const {};
  PtiloDictionaryUpdateCheckResult? _lastCheckResult;
  Map<String, PtiloDictionarySyncProgress> _progressByPreset = const {};
  List<PtiloResolvedTagCard> _searchResults = const [];
  List<PtiloUserTagOverride> _overrides = const [];
  List<PtiloUserTagAlias> _aliases = const [];
  List<PtiloObservedArchiveTag> _observedTags = const [];

  bool get _anySyncing => _syncingPresetId != null;

  @override
  void initState() {
    super.initState();
    _loadAll();
  }

  @override
  void dispose() {
    _progressPollTimer?.cancel();
    _searchCtrl.dispose();
    super.dispose();
  }

  String get _mirror =>
      widget.settingsStore.stringValue('aiTranslate.modelMirror', 'DIRECT');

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
      widget.onDataChanged?.call();
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _statusMessage = e.toString();
        _statusIsError = true;
        _loading = false;
      });
    }
  }

  void _startProgressPolling(String presetId) {
    _progressPollTimer?.cancel();
    _progressPollTimer = Timer.periodic(
      const Duration(milliseconds: 350),
      (_) => unawaited(_pollSyncProgress(presetId)),
    );
  }

  Future<void> _pollSyncProgress(String presetId) async {
    try {
      final items = await widget.client.dictionarySyncProgress(
        preset: presetId,
      );
      if (!mounted || items.isEmpty) return;
      setState(() {
        final next = Map<String, PtiloDictionarySyncProgress>.from(
          _progressByPreset,
        );
        for (final item in items) {
          next[item.presetId] = item;
        }
        _progressByPreset = next;
      });
    } catch (_) {
      // Ignore transient poll errors while sync is active.
    }
  }

  Future<void> _syncPreset(PtiloDictionaryPreset preset) async {
    final l10n = context.t.ptilo;
    setState(() {
      _syncingPresetId = preset.id;
      _statusMessage = l10n.tag_dict_syncing;
      _statusIsError = false;
      _progressByPreset = {
        ..._progressByPreset,
        preset.id: PtiloDictionarySyncProgress(
          presetId: preset.id,
          site: ptiloPresetNamespace(preset),
          phase: 'connecting',
          downloadedBytes: 0,
          progress: 0.04,
          updatedAtMs: DateTime.now().millisecondsSinceEpoch,
        ),
      };
    });
    _startProgressPolling(preset.id);
    try {
      final rep = await widget.client.dictionarySync(
        preset: preset.id,
        mirror: _mirror,
      );
      _progressPollTimer?.cancel();
      if (!mounted) return;
      final updatedUpstream = Map<String, PtiloDictionaryUpstreamCheckItem>.from(
        _upstreamByPreset,
      );
      final prevCheck = updatedUpstream[preset.id];
      if (prevCheck != null) {
        updatedUpstream[preset.id] = PtiloDictionaryUpstreamCheckItem(
          presetId: prevCheck.presetId,
          site: prevCheck.site,
          installed: true,
          localRevision: rep.revision,
          localRowCount: rep.rowCount,
          localUpdatedAtMs: DateTime.now().millisecondsSinceEpoch,
          remoteEtag: prevCheck.remoteEtag,
          remoteLastModified: prevCheck.remoteLastModified,
          remoteLastModifiedMs: prevCheck.remoteLastModifiedMs,
          remoteSizeBytes: prevCheck.remoteSizeBytes,
          checkedUrl: prevCheck.checkedUrl,
          status: 'up_to_date',
          message: ptiloL10n(context, '已是最新', 'Up to date'),
        );
      }
      final nextProgress = Map<String, PtiloDictionarySyncProgress>.from(
        _progressByPreset,
      )..remove(preset.id);
      setState(() {
        _syncingPresetId = null;
        _progressByPreset = nextProgress;
        _upstreamByPreset = updatedUpstream;
        _statusMessage = l10n.tag_dict_import_success(
          site: rep.siteNamespace,
          rev: rep.revision,
          rows: rep.rowCount,
        );
        _statusIsError = false;
      });
      await _loadAll();
    } catch (e) {
      _progressPollTimer?.cancel();
      if (!mounted) return;
      final nextProgress = Map<String, PtiloDictionarySyncProgress>.from(
        _progressByPreset,
      )..remove(preset.id);
      setState(() {
        _syncingPresetId = null;
        _progressByPreset = nextProgress;
        _statusMessage = e.toString();
        _statusIsError = true;
      });
    }
  }

  Future<void> _checkUpstreamUpdates() async {
    setState(() {
      _checkingUpdates = true;
      _statusMessage = ptiloL10n(
        context,
        '正在检查上游词典更新…',
        'Checking upstream dictionary updates…',
      );
      _statusIsError = false;
    });
    try {
      final res = await widget.client.dictionaryCheckUpdates(mirror: _mirror);
      if (!mounted) return;
      final map = <String, PtiloDictionaryUpstreamCheckItem>{
        for (final item in res.items) item.presetId: item,
      };
      final summary = res.updatesAvailable > 0
          ? ptiloL10n(
              context,
              '上游检查完成：发现 ${res.updatesAvailable} 项词典有新版本可更新',
              'Upstream check: ${res.updatesAvailable} update(s) available',
            )
          : res.failedCount > 0
          ? ptiloL10n(
              context,
              '上游检查完成：${res.failedCount} 项探测失败，已安装词典暂无更新',
              'Upstream check: ${res.failedCount} failed, no updates found',
            )
          : ptiloL10n(
              context,
              '上游检查完成：已下载词典均为最新版本',
              'Upstream check: all downloaded dictionaries are up to date',
            );
      setState(() {
        _checkingUpdates = false;
        _lastCheckResult = res;
        _upstreamByPreset = map;
        _statusMessage = summary;
        _statusIsError = false;
      });
      widget.onDataChanged?.call();
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _checkingUpdates = false;
        _statusMessage = e.toString();
        _statusIsError = true;
      });
    }
  }

  Future<void> _updateAllAvailable() async {
    final pending = _presets
        .where((p) => _upstreamByPreset[p.id]?.hasUpdate == true)
        .toList(growable: false);
    for (final preset in pending) {
      if (!mounted) break;
      await _syncPreset(preset);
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
    final installedCount = ptiloCountInstalledPresets(st, _presets);
    final updatesAvailable = _upstreamByPreset.values
        .where((i) => i.hasUpdate)
        .length;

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
                    spacing: 6,
                    runSpacing: 6,
                    children: [
                      PtiloDictStatusPill(
                        label: ptiloL10n(
                          context,
                          '已下载 $installedCount/${_presets.length}',
                          'Downloaded $installedCount/${_presets.length}',
                        ),
                        backgroundColor: installedCount > 0
                            ? scheme.primaryContainer
                            : scheme.surfaceContainerHighest,
                        foregroundColor: installedCount > 0
                            ? scheme.onPrimaryContainer
                            : scheme.onSurfaceVariant,
                        icon: Icons.download_done_rounded,
                      ),
                      PtiloDictStatusPill(
                        label: l10n.tag_dict_stat_sites(count: st.siteCount),
                        backgroundColor: scheme.surfaceContainerHighest,
                        foregroundColor: scheme.onSurfaceVariant,
                        icon: Icons.storage_rounded,
                      ),
                      PtiloDictStatusPill(
                        label: l10n.tag_dict_stat_overrides(
                          count: st.userOverrideCount,
                        ),
                        backgroundColor: scheme.surfaceContainerHighest,
                        foregroundColor: scheme.onSurfaceVariant,
                        icon: Icons.edit_note_rounded,
                      ),
                      PtiloDictStatusPill(
                        label: l10n.tag_dict_stat_aliases(
                          count: st.userAliasCount,
                        ),
                        backgroundColor: scheme.surfaceContainerHighest,
                        foregroundColor: scheme.onSurfaceVariant,
                        icon: Icons.alt_route_rounded,
                      ),
                      PtiloDictStatusPill(
                        label: l10n.tag_dict_stat_observed(
                          count: st.observedArchiveTagCount,
                        ),
                        backgroundColor: scheme.surfaceContainerHighest,
                        foregroundColor: scheme.onSurfaceVariant,
                        icon: Icons.inventory_2_outlined,
                      ),
                    ],
                  ),
                if (_loading || _checkingUpdates || _buildingCrossLink) ...[
                  const SizedBox(height: 10),
                  ClipRRect(
                    borderRadius: BorderRadius.circular(999),
                    child: const LinearProgressIndicator(minHeight: 4),
                  ),
                ],
                if (_statusMessage != null) ...[
                  const SizedBox(height: 10),
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 7,
                    ),
                    decoration: BoxDecoration(
                      color: _statusIsError
                          ? scheme.errorContainer.withValues(alpha: 0.45)
                          : updatesAvailable > 0
                          ? scheme.tertiaryContainer.withValues(alpha: 0.35)
                          : scheme.primaryContainer.withValues(alpha: 0.35),
                      borderRadius: BorderRadius.circular(10),
                    ),
                    child: Row(
                      children: [
                        Icon(
                          _statusIsError
                              ? Icons.error_outline_rounded
                              : updatesAvailable > 0
                              ? Icons.system_update_alt_rounded
                              : Icons.info_outline_rounded,
                          size: 15,
                          color: _statusIsError
                              ? scheme.error
                              : updatesAvailable > 0
                              ? scheme.onTertiaryContainer
                              : scheme.primary,
                        ),
                        const SizedBox(width: 8),
                        Expanded(
                          child: Text(
                            _statusMessage!,
                            style: tt.bodySmall?.copyWith(
                              color: _statusIsError
                                  ? scheme.error
                                  : scheme.onSurface,
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
                const SizedBox(height: 12),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    Text(
                      l10n.tag_dict_presets_title,
                      style: tt.titleSmall?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    const SizedBox(width: 4),
                    FilledButton.tonalIcon(
                      key: const ValueKey('ptilo_dict_check_updates_btn'),
                      style: FilledButton.styleFrom(
                        visualDensity: VisualDensity.compact,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 6,
                        ),
                      ),
                      onPressed: _checkingUpdates || _anySyncing
                          ? null
                          : _checkUpstreamUpdates,
                      icon: const Icon(Icons.update_rounded, size: 15),
                      label: Text(
                        _checkingUpdates
                            ? ptiloL10n(context, '检查中…', 'Checking…')
                            : ptiloL10n(context, '检查上游更新', 'Check Upstream'),
                      ),
                    ),
                    if (updatesAvailable > 0)
                      FilledButton.icon(
                        key: const ValueKey('ptilo_dict_update_all_btn'),
                        style: FilledButton.styleFrom(
                          visualDensity: VisualDensity.compact,
                          padding: const EdgeInsets.symmetric(
                            horizontal: 10,
                            vertical: 6,
                          ),
                        ),
                        onPressed: _anySyncing ? null : _updateAllAvailable,
                        icon: const Icon(Icons.upgrade_rounded, size: 15),
                        label: Text(
                          ptiloL10n(
                            context,
                            '更新全部 ($updatesAvailable)',
                            'Update All ($updatesAvailable)',
                          ),
                        ),
                      ),
                    if (_lastCheckResult != null)
                      Text(
                        ptiloL10n(
                          context,
                          '线路 ${_lastCheckResult!.mirror}',
                          'Mirror ${_lastCheckResult!.mirror}',
                        ),
                        style: tt.labelSmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                  ],
                ),
                const SizedBox(height: 8),
                LayoutBuilder(
                  builder: (context, constraints) {
                    final twoCols = constraints.maxWidth >= 620;
                    final cardWidth = twoCols
                        ? (constraints.maxWidth - 8) / 2
                        : constraints.maxWidth;
                    return Wrap(
                      spacing: 8,
                      runSpacing: 8,
                      children: [
                        for (final preset in _presets)
                          SizedBox(
                            width: cardWidth,
                            child: PtiloTagDictionaryPresetCard(
                              preset: preset,
                              installedVersion: ptiloFindInstalledPresetVersion(
                                st,
                                preset,
                              ),
                              upstreamCheck: _upstreamByPreset[preset.id],
                              syncProgress: _progressByPreset[preset.id],
                              isSyncingThis: _syncingPresetId == preset.id,
                              anySyncing: _anySyncing,
                              onSync: () => _syncPreset(preset),
                            ),
                          ),
                      ],
                    );
                  },
                ),
                const SizedBox(height: 12),
                VenireSurfaceCard(
                  variant: VenireSurfaceVariant.outlined,
                  borderRadius: tokens.cardRadius,
                  padding: const EdgeInsets.symmetric(
                    horizontal: 12,
                    vertical: 10,
                  ),
                  child: Row(
                    crossAxisAlignment: CrossAxisAlignment.center,
                    children: [
                      Expanded(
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
                          ],
                        ),
                      ),
                      const SizedBox(width: 10),
                      FilledButton.tonalIcon(
                        key: const ValueKey('ptilo_dict_crosslink_build_btn'),
                        onPressed: _anySyncing || _buildingCrossLink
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
                const SizedBox(height: 12),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    Tooltip(
                      message: l10n.tag_dict_online_lookup_subtitle,
                      child: PtiloExpressiveToggleChip(
                        key: const ValueKey('ptilo_dict_online_lookup_switch'),
                        label: l10n.tag_dict_online_lookup_title,
                        icon: Icons.travel_explore_rounded,
                        selected: onlineLookup,
                        onTap: () async {
                          await widget.settingsStore.setValues({
                            'tagDictionary.enableOnlineLookup': !onlineLookup,
                          });
                          if (mounted) setState(() {});
                        },
                      ),
                    ),
                    Tooltip(
                      message: l10n.tag_dict_llm_fallback_subtitle,
                      child: PtiloExpressiveToggleChip(
                        key: const ValueKey('ptilo_dict_llm_fallback_switch'),
                        label: l10n.tag_dict_llm_fallback_title,
                        icon: Icons.auto_awesome_outlined,
                        selected: llmFallback,
                        onTap: () async {
                          await widget.settingsStore.setValues({
                            'tagDictionary.enableLlmFallback': !llmFallback,
                          });
                          if (mounted) setState(() {});
                        },
                      ),
                    ),
                  ],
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

  void _updateSearchSite(String site) => setState(() => _searchSite = site);

  void _updateObservedService(String svc) {
    setState(() => _observedService = svc);
    _loadObservedOnly();
  }
}
