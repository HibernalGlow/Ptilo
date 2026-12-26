import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:venire_design_system/venire_design_system.dart';

import '../../shell/ptilo_local_site_picker.dart';
import '../../shell/ptilo_site_strings.dart';
import '../../workspace/ptilo_card_settings_scope.dart';
import '../../workspace/ptilo_external_engine_resolver.dart';
import '../../workspace/ptilo_workspace_controller.dart';
import '../detail/translation/ptilo_detail_translation_scope.dart';
import '../dialogs/ptilo_expressive_datetime_range_dialog.dart';
import '../settings/ptilo_settings_store.dart';
import 'ptilo_search_preset_fields.dart';
import 'ptilo_search_translation_scope.dart';

String? _officialTranslationFor(
  PtiloWorkspaceController controller,
  String query,
) {
  final clean = ptiloSearchCleanTerm(query);
  if (clean.isEmpty) return null;
  for (final trend in controller.trendingTags) {
    if (ptiloSearchCleanTerm(trend.tag) == clean) {
      final tr = trend.translatedName?.trim();
      if (tr != null && tr.isNotEmpty && tr != clean) return tr;
    }
  }
  for (final sug in controller.autocompleteTagSuggestions) {
    if (ptiloSearchCleanTerm(sug.name) == clean) {
      final tr = sug.translatedName?.trim();
      if (tr != null && tr.isNotEmpty && tr != clean) return tr;
    }
  }
  return null;
}

Future<void> showPtiloSearchPresetEditDialog(
  BuildContext context,
  PtiloWorkspaceController controller,
  PtiloSearchPreset preset,
) => showVenireOverlay<void>(
  context: context,
  builder: (_) => _PresetEditor(
    controller: controller,
    preset: preset,
    query: preset.query,
  ),
);

Future<void> showPtiloPresetComposer(
  BuildContext context,
  PtiloWorkspaceController controller,
  String query,
) {
  final settingsStore =
      PtiloCardSettingsScope.translationStoreOf(context) ??
      PtiloCardSettingsScope.storeOf(context);
  final clean = ptiloSearchCleanTerm(query);
  final initialTranslatedName = clean.isEmpty
      ? null
      : PtiloDetailTranslationScope.translatedTextOf(
          context,
          clean,
          kind: PtiloTranslationContext.tag,
          knownTranslation: _officialTranslationFor(controller, clean),
        );
  return showVenireOverlay<void>(
    context: context,
    builder: (_) => _PresetEditor(
      controller: controller,
      query: query,
      settingsStore: settingsStore,
      initialTranslatedName: initialTranslatedName,
    ),
  );
}

class _PresetEditor extends StatefulWidget {
  const _PresetEditor({
    required this.controller,
    required this.query,
    this.preset,
    this.settingsStore,
    this.initialTranslatedName,
  });

  final PtiloWorkspaceController controller;
  final PtiloSearchPreset? preset;
  final String query;
  final PtiloSettingsStore? settingsStore;
  final String? initialTranslatedName;

  @override
  State<_PresetEditor> createState() => _PresetEditorState();
}

class _PresetEditorState extends State<_PresetEditor> {
  final _name = TextEditingController();
  final _query = TextEditingController();
  final _minimum = TextEditingController();
  late String _site;
  List<String> _extra = [];
  bool _monitor = true;
  bool _hideAi = false;
  bool _hideR18 = false;
  String? _start;
  String? _end;
  bool _saving = false;
  bool _failed = false;
  PtiloSearchPreset? _target;
  String? _draftName;
  bool _nameEditedByUser = false;
  String? _translatedName;
  int _translateToken = 0;
  Timer? _translateDebounce;

  bool get _editing => widget.preset != null;
  PtiloWorkspaceController get _controller => widget.controller;
  List<PtiloSearchPreset> get _existing => _controller.presetsForSite(_site);
  String get _text => _query.text == widget.query
      ? widget.query.trim()
      : presetTerms(_query.text).join(' ');

  @override
  void initState() {
    super.initState();
    _query.text = widget.query;
    final initial = ptiloCanonicalSiteKey(
      widget.preset?.providerId ?? _controller.activeSearchSourceId,
    );
    _site = initial == ptiloCombinedSite ? 'pixiv' : initial;
    if (_editing) {
      _select(widget.preset);
    } else {
      final seeded = widget.initialTranslatedName?.trim();
      if (seeded != null && seeded.isNotEmpty) {
        _translatedName = seeded;
      }
      _match(_site);
    }
  }

  void _match(String id) {
    final siteChanged = _site != id;
    _site = id;
    if (siteChanged && !_nameEditedByUser) {
      _translatedName = null;
    }
    final matches = _existing.where(
      (p) =>
          p.query.trim() == _text &&
          p.hideAi == _controller.searchHideAi &&
          p.hideR18 == _controller.searchHideR18 &&
          p.sort == _controller.searchSort,
    );
    // Never silently replace a multi-site preset from a different site's search.
    _select(
      matches
              .where((p) => p.id == _controller.activeSearchPresetId)
              .firstOrNull ??
          matches.where((p) => p.providerIds.length == 1).firstOrNull,
    );
  }

  void _select(PtiloSearchPreset? p) {
    if (_target == null && _nameEditedByUser && _name.text.isNotEmpty) {
      _draftName = _name.text;
    }
    _target = p;
    _name.text = p?.name ?? _draftName ?? _translatedName ?? _text;
    _extra =
        p?.providerIds
            .map(ptiloCanonicalSiteKey)
            .where((s) => s != _site)
            .toList() ??
        [];
    _monitor = p?.autoCheckEnabled ?? true;
    _hideAi = p?.hideAi ?? _controller.searchHideAi;
    _hideR18 = p?.hideR18 ?? _controller.searchHideR18;
    _minimum.text = (p?.minBookmarks ?? 0) > 0 ? '${p!.minBookmarks}' : '';
    _start = p == null ? _controller.searchStartDate : p.startDate;
    _end = p == null ? _controller.searchEndDate : p.endDate;
    if (!_editing && p == null && !_nameEditedByUser && _text.isNotEmpty) {
      _resolveSuggestedName(immediate: true);
    }
  }

  void _resolveSuggestedName({bool immediate = false}) {
    _translateDebounce?.cancel();
    if (_editing || _target != null || _nameEditedByUser) return;
    final query = _text;
    if (query.isEmpty) {
      _translatedName = null;
      return;
    }
    final token = ++_translateToken;
    final site = _site;
    Future<void> run() async {
      final translated = await PtiloDetailTranslationScope.resolveTranslation(
        client: _controller.client,
        original: query,
        settingsStore: widget.settingsStore,
        kind: PtiloTranslationContext.tag,
        siteId: site,
        officialTranslation: _officialTranslationFor(_controller, query),
      );
      if (!mounted ||
          token != _translateToken ||
          _editing ||
          _target != null ||
          _nameEditedByUser) {
        return;
      }
      final trimmed = translated?.trim();
      final resolved = (trimmed != null && trimmed.isNotEmpty)
          ? trimmed
          : null;
      final nextName = resolved ?? query;
      if (_translatedName == resolved && _name.text == nextName) return;
      setState(() {
        _translatedName = resolved;
        _name.text = nextName;
      });
    }

    if (immediate) {
      unawaited(run());
    } else {
      _translateDebounce = Timer(
        const Duration(milliseconds: 250),
        () => unawaited(run()),
      );
    }
  }

  @override
  void dispose() {
    _translateDebounce?.cancel();
    for (final c in [_name, _query, _minimum]) {
      c.dispose();
    }
    super.dispose();
  }

  Future<void> _dates() async {
    final s = siteStrings(context);
    final result = await showPtiloExpressiveDateTimeRangeDialog(
      context,
      title: s.presetDates,
      initialUnrestricted: _start == null && _end == null,
      initialStart: DateTime.tryParse(_start ?? ''),
      initialEnd: DateTime.tryParse(_end ?? ''),
      confirmLabel: s.rankConfirm,
    );
    if (!mounted || result == null) return;
    setState(() {
      _start = result.unrestricted ? null : result.startIsoDate;
      _end = result.unrestricted ? null : result.endIsoDate;
    });
  }

  Future<void> _save() async {
    setState(() {
      _saving = true;
      _failed = false;
    });
    final target = _target;
    final fallbackName =
        (_translatedName != null && _translatedName!.isNotEmpty)
        ? _translatedName!
        : _text;
    final name = _name.text.trim().isEmpty ? fallbackName : _name.text.trim();
    final sites = [_site, ..._extra];
    // An update selected through a secondary site keeps the original ordering.
    final keepOrder =
        !_editing && target != null && target.providerIds.contains(_site);
    final ids = keepOrder
        ? [
            ...target.providerIds.where(sites.contains),
            ...sites.where((id) => !target.providerIds.contains(id)),
          ]
        : sites;
    final minimum = int.tryParse(_minimum.text) ?? 0;
    final success = target != null
        ? await _controller.updateSearchPreset(
            target.copyWith(
              name: name,
              query: _text,
              providerId: ids.first,
              providerIds: ids,
              autoCheckEnabled: _monitor,
              minBookmarks: minimum,
              clearDateRange: true,
              startDate: _start,
              endDate: _end,
              hideAi: _hideAi,
              hideR18: _hideR18,
              sort: _editing ? null : _controller.searchSort,
            ),
          )
        : await _controller.saveSearchPreset(
            name: name,
            query: _text,
            providerId: ids.first,
            providerIds: ids,
            autoCheck: _monitor,
            minBookmarks: minimum,
            startDate: _start,
            endDate: _end,
            hideAi: _hideAi,
            hideR18: _hideR18,
          );
    if (!mounted) return;
    if (success) {
      Navigator.of(context).pop();
    } else {
      setState(() {
        _saving = false;
        _failed = true;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = siteStrings(context);
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final updating = _target != null;
    final existing = _editing ? const <PtiloSearchPreset>[] : _existing;
    final tagCount = presetTerms(_text).length;
    final siteIds = [_site, ..._extra];
    final siteSummary = siteIds.length > 2
        ? s.presetSitesCount(count: siteIds.length)
        : siteIds.map((id) => ptiloSiteLabel(_controller, id)).join(' · ');
    final subtitle = tagCount > 0
        ? '$siteSummary · ${s.presetTagCount(count: tagCount)}'
        : siteSummary;
    final dateLabel = _start == null && _end == null
        ? s.presetUnlimited
        : '${_start ?? '…'} – ${_end ?? '…'}';

    return VenireDialogShell(
      maxWidth: 500,
      title: _editing
          ? s.editPreset
          : updating
          ? s.presetUpdate
          : s.presetSave,
      subtitle: subtitle,
      icon: Icons.bookmark_outline_rounded,
      actions: [
        TextButton(
          onPressed: _saving ? null : () => Navigator.pop(context),
          child: Text(s.presetCancel),
        ),
        FilledButton(
          key: const ValueKey('preset_edit_save'),
          onPressed: _saving || _text.isEmpty ? null : _save,
          child: Text(s.presetSaveChanges),
        ),
      ],
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        mainAxisSize: MainAxisSize.min,
        spacing: 12,
        children: [
          if (existing.isNotEmpty) ...[
            ConnectedButtonGroup.singleSelect<bool>(
              equalWidth: true,
              size: ConnectedButtonSize.s,
              height: 44,
              selected: updating,
              options: [
                ConnectedButtonOption(
                  value: false,
                  icon: const Icon(Icons.add_rounded, size: 16),
                  label: Text(s.presetNew),
                ),
                ConnectedButtonOption(
                  value: true,
                  icon: const Icon(Icons.sync_rounded, size: 16),
                  label: Text(s.presetReplace),
                ),
              ],
              onChanged: (v) =>
                  setState(() => _select(v ? existing.first : null)),
            ),
            if (updating && existing.length > 1)
              Wrap(
                spacing: 6,
                runSpacing: 6,
                children: [
                  for (final item in existing)
                    VenireSelectablePill(
                      label: item.name,
                      selected: item.id == _target?.id,
                      minHeight: 34,
                      onTap: () => setState(() => _select(item)),
                    ),
                ],
              ),
          ],
          PresetNameField(
            controller: _name,
            onChanged: () => setState(() {
              _nameEditedByUser = true;
              if (_target == null) _draftName = _name.text;
            }),
          ),
          PresetTagField(
            controller: _query,
            quickTags: _controller.tagsForSite(_site).toList(growable: false),
            onChanged: () {
              setState(() {
                if (!_editing && _target == null && !_nameEditedByUser) {
                  _translatedName = null;
                  _name.text = _text;
                }
              });
              if (!_editing && _target == null && !_nameEditedByUser) {
                _resolveSuggestedName();
              }
            },
          ),
          PresetSitesField(
            controller: _controller,
            primary: _site,
            extra: _extra,
            editing: _editing,
            onPrimary: (site) => setState(() {
              if (site == _site) return;
              if (!_editing) {
                _match(site);
                return;
              }
              if (_extra.remove(site)) _extra.insert(0, _site);
              _site = site;
            }),
            onExtra: (values) => setState(() => _extra = values),
          ),
          Material(
            shape: VenireShapes.allShape(VenireShapes.large),
            color: scheme.surfaceContainerHigh,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Padding(
                  padding: const EdgeInsets.fromLTRB(14, 12, 14, 4),
                  child: Text(
                    s.presetFilters,
                    style: theme.textTheme.labelSmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
                Padding(
                  padding: const EdgeInsets.fromLTRB(14, 6, 12, 4),
                  child: Row(
                    spacing: 10,
                    children: [
                      VenireTonalIconBadge(
                        active: _minimum.text.isNotEmpty,
                        child: Icon(
                          Icons.favorite_outline_rounded,
                          size: 17,
                          color: VenireTonalIconBadge.foregroundColorOf(
                            context,
                            active: _minimum.text.isNotEmpty,
                          ),
                        ),
                      ),
                      Expanded(
                        child: Text(
                          s.presetMinimum,
                          style: theme.textTheme.bodyMedium,
                        ),
                      ),
                      DecoratedBox(
                        decoration: ShapeDecoration(
                          color: scheme.surfaceContainerLow,
                          shape: const StadiumBorder(),
                        ),
                        child: SizedBox(
                          width: 104,
                          child: Theme(
                            data: theme.copyWith(
                              inputDecorationTheme: const InputDecorationTheme(
                                filled: false,
                                border: InputBorder.none,
                                enabledBorder: InputBorder.none,
                                focusedBorder: InputBorder.none,
                                disabledBorder: InputBorder.none,
                                isDense: true,
                                contentPadding: EdgeInsets.symmetric(
                                  horizontal: 12,
                                  vertical: 8,
                                ),
                              ),
                            ),
                            child: TextField(
                              key: const ValueKey('preset_edit_min_bookmarks'),
                              controller: _minimum,
                              onChanged: (_) => setState(() {}),
                              keyboardType: TextInputType.number,
                              textAlign: TextAlign.end,
                              style: theme.textTheme.bodyMedium?.copyWith(
                                fontWeight: FontWeight.w600,
                                fontFeatures: const [
                                  FontFeature.tabularFigures(),
                                ],
                              ),
                              inputFormatters: [
                                FilteringTextInputFormatter.digitsOnly,
                                LengthLimitingTextInputFormatter(9),
                              ],
                              decoration: InputDecoration(
                                hintText: s.presetUnlimited,
                              ),
                            ),
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
                ListTile(
                  key: const ValueKey('preset_edit_dates'),
                  contentPadding: const EdgeInsets.fromLTRB(14, 0, 12, 0),
                  leading: VenireTonalIconBadge(
                    active: _start != null || _end != null,
                    child: Icon(
                      Icons.calendar_month_outlined,
                      size: 17,
                      color: VenireTonalIconBadge.foregroundColorOf(
                        context,
                        active: _start != null || _end != null,
                      ),
                    ),
                  ),
                  title: Text(s.presetDates, style: theme.textTheme.bodyMedium),
                  subtitle: Text(
                    dateLabel,
                    style: theme.textTheme.bodySmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                      fontFeatures: const [FontFeature.tabularFigures()],
                    ),
                  ),
                  trailing: GlyphIcon(
                    AppGlyphs.chevronForward,
                    size: 18,
                    color: scheme.onSurfaceVariant,
                  ),
                  onTap: _dates,
                ),
                Padding(
                  padding: const EdgeInsets.fromLTRB(14, 4, 14, 6),
                  child: Wrap(
                    spacing: 8,
                    runSpacing: 6,
                    children: [
                      VenireSelectablePill(
                        key: const ValueKey('preset_edit_hide_ai'),
                        selected: _hideAi,
                        icon: Icons.auto_awesome_outlined,
                        label: s.presetHideAi,
                        minHeight: 34,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 12,
                          vertical: 6,
                        ),
                        onTap: () => setState(() => _hideAi = !_hideAi),
                      ),
                      VenireSelectablePill(
                        key: const ValueKey('preset_edit_hide_r18'),
                        selected: _hideR18,
                        icon: Icons.shield_outlined,
                        label: s.presetHideR18,
                        minHeight: 34,
                        padding: const EdgeInsets.symmetric(
                          horizontal: 12,
                          vertical: 6,
                        ),
                        onTap: () => setState(() => _hideR18 = !_hideR18),
                      ),
                    ],
                  ),
                ),
                Padding(
                  padding: const EdgeInsets.fromLTRB(14, 4, 12, 10),
                  child: Row(
                    spacing: 10,
                    children: [
                      VenireTonalIconBadge(
                        active: _monitor,
                        child: Icon(
                          Icons.notifications_active_outlined,
                          size: 17,
                          color: VenireTonalIconBadge.foregroundColorOf(
                            context,
                            active: _monitor,
                          ),
                        ),
                      ),
                      Expanded(
                        child: Text(
                          s.presetMonitor,
                          style: theme.textTheme.bodyMedium,
                        ),
                      ),
                      VenireSwitch(
                        value: _monitor,
                        onChanged: (v) => setState(() => _monitor = v),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
          if (_failed)
            Text(s.presetError, style: TextStyle(color: scheme.error)),
        ],
      ),
    );
  }
}
