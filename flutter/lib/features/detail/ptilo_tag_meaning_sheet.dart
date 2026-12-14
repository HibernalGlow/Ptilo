import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 展示标签的 5 概念百科卡（Raw / Canonical / Aliases / Translations / Description），
/// 并允许原地新增/锁定用户手工覆写，及在用户明确同意时按需触发在线补充查询。
Future<bool?> showPtiloTagMeaningSheet(
  BuildContext context, {
  required PtiloCoreClient client,
  required String siteNamespace,
  String? service,
  required String rawTag,
  PtiloSettingsStore? settingsStore,
}) {
  return showVenireDialog<bool>(
    context: context,
    title: context.t.ptilo.tag_dict_meaning_title,
    subtitle: '$siteNamespace${service?.isNotEmpty == true ? ' · $service' : ''} · $rawTag',
    icon: Icons.auto_stories_rounded,
    maxWidth: 540,
    builder: (dialogCtx) => _PtiloTagMeaningBody(
      dialogContext: dialogCtx,
      client: client,
      siteNamespace: siteNamespace,
      service: service,
      rawTag: rawTag,
      settingsStore: settingsStore,
    ),
  );
}

class _PtiloTagMeaningBody extends StatefulWidget {
  const _PtiloTagMeaningBody({
    required this.dialogContext,
    required this.client,
    required this.siteNamespace,
    required this.service,
    required this.rawTag,
    required this.settingsStore,
  });

  final BuildContext dialogContext;
  final PtiloCoreClient client;
  final String siteNamespace;
  final String? service;
  final String rawTag;
  final PtiloSettingsStore? settingsStore;

  @override
  State<_PtiloTagMeaningBody> createState() => _PtiloTagMeaningBodyState();
}

class _PtiloTagMeaningBodyState extends State<_PtiloTagMeaningBody> {
  final _displayCtrl = TextEditingController();
  final _noteCtrl = TextEditingController();
  bool _loading = true;
  bool _mutated = false;
  bool _isLocked = true;
  bool _hasUserOverride = false;
  PtiloResolvedTagCard? _card;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load(allowOnline: false);
  }

  @override
  void dispose() {
    _displayCtrl.dispose();
    _noteCtrl.dispose();
    super.dispose();
  }

  Future<void> _load({required bool allowOnline}) async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      PtiloResolvedTagCard? card;
      if (allowOnline) {
        final batch = await widget.client.translateTagsBatch(
          site: widget.siteNamespace,
          service: widget.service,
          tags: [widget.rawTag],
          allowOnlineLookup: true,
        );
        card = batch.items.isEmpty ? null : batch.items.first.card;
      }
      card ??= await widget.client.lookupTag(
        site: widget.siteNamespace,
        service: widget.service,
        tag: widget.rawTag,
      );
      final overrides = await widget.client.dictionaryListOverrides(
        site: widget.siteNamespace,
        service: widget.service,
      );
      PtiloUserTagOverride? matchedOv;
      for (final ov in overrides) {
        if (ov.rawTag == (card?.rawTag ?? widget.rawTag)) {
          matchedOv = ov;
          break;
        }
      }
      if (!mounted) return;
      setState(() {
        _card = card;
        _hasUserOverride = matchedOv != null;
        if (matchedOv != null) {
          _displayCtrl.text = matchedOv.displayName;
          _noteCtrl.text = matchedOv.note;
          _isLocked = matchedOv.isLocked;
        } else if (card?.preferredDisplay != null) {
          _displayCtrl.text = card!.preferredDisplay!.displayName;
        }
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.toString();
        _loading = false;
      });
    }
  }

  Future<void> _saveOverride() async {
    final text = _displayCtrl.text.trim();
    if (text.isEmpty) return;
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      await widget.client.dictionarySetOverride(
        site: widget.siteNamespace,
        service: widget.service,
        rawTag: _card?.rawTag ?? widget.rawTag,
        displayName: text,
        isLocked: _isLocked,
        note: _noteCtrl.text.trim(),
      );
      _mutated = true;
      await _load(allowOnline: false);
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.toString();
        _loading = false;
      });
    }
  }

  Future<void> _deleteOverride() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      await widget.client.dictionaryDeleteOverride(
        site: widget.siteNamespace,
        service: widget.service,
        rawTag: _card?.rawTag ?? widget.rawTag,
      );
      _mutated = true;
      _displayCtrl.clear();
      _noteCtrl.clear();
      await _load(allowOnline: false);
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.toString();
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
    final card = _card;
    final onlineOptIn = widget.settingsStore?.boolValue(
          'tagDictionary.enableOnlineLookup',
          false,
        ) ??
        false;

    return Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (_loading) const LinearProgressIndicator(),
        if (_error != null) ...[
          const SizedBox(height: 8),
          Text(_error!, style: tt.bodySmall?.copyWith(color: scheme.error)),
        ],
        const SizedBox(height: 8),
        VenireSurfaceCard(
          variant: VenireSurfaceVariant.outlined,
          borderRadius: tokens.cardRadius,
          padding: const EdgeInsets.all(12),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              _ConceptRow(
                label: l10n.tag_dict_concept_raw,
                value: card?.rawTag ?? widget.rawTag,
              ),
              const SizedBox(height: 6),
              _ConceptRow(
                label: l10n.tag_dict_concept_canonical,
                value: card?.canonicalTag ?? widget.rawTag,
              ),
              if (card != null) ...[
                const SizedBox(height: 6),
                Chip(
                  visualDensity: VisualDensity.compact,
                  label: Text(
                    l10n.tag_dict_concept_category_posts(
                      category:
                          card.category.isEmpty ? 'general' : card.category,
                      count: card.postCount,
                    ),
                  ),
                ),
              ],
            ],
          ),
        ),
        const SizedBox(height: 10),
        if (card != null && card.aliases.isNotEmpty) ...[
          Text(
            l10n.tag_dict_concept_aliases,
            style: tt.labelMedium?.copyWith(color: scheme.onSurfaceVariant),
          ),
          const SizedBox(height: 4),
          Wrap(
            spacing: 6,
            runSpacing: 6,
            children: [
              for (final a in card.aliases)
                Chip(label: Text(a), visualDensity: VisualDensity.compact),
            ],
          ),
          const SizedBox(height: 10),
        ],
        Text(
          l10n.tag_dict_concept_translations,
          style: tt.labelMedium?.copyWith(color: scheme.onSurfaceVariant),
        ),
        const SizedBox(height: 4),
        if (card == null || card.translations.isEmpty)
          Text(
            l10n.tag_dict_no_translation_yet,
            style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
          )
        else
          for (final tr in card.translations)
            Padding(
              padding: const EdgeInsets.only(bottom: 6),
              child: VenireSurfaceCard(
                variant: VenireSurfaceVariant.tonal,
                borderRadius: tokens.cardRadius,
                padding: const EdgeInsets.symmetric(
                  horizontal: 10,
                  vertical: 8,
                ),
                child: Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            tr.displayName,
                            style: tt.titleSmall?.copyWith(
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          Text(
                            l10n.tag_dict_priority_badge(
                              rank: tr.priorityRank,
                              source: tr.source,
                            ),
                            style: tt.labelSmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                    Chip(
                      visualDensity: VisualDensity.compact,
                      avatar: Icon(
                        tr.isLocked
                            ? Icons.lock_rounded
                            : Icons.lock_open_rounded,
                        size: 14,
                      ),
                      label: Text(
                        tr.isLocked
                            ? l10n.tag_dict_locked_badge
                            : l10n.tag_dict_unlocked_badge,
                      ),
                    ),
                  ],
                ),
              ),
            ),
        if (card != null && card.description.isNotEmpty) ...[
          const SizedBox(height: 8),
          Text(
            l10n.tag_dict_concept_description,
            style: tt.labelMedium?.copyWith(color: scheme.onSurfaceVariant),
          ),
          const SizedBox(height: 4),
          SelectableText(card.description, style: tt.bodySmall),
        ],
        const VenireDivider(),
        if (!onlineOptIn)
          Padding(
            padding: const EdgeInsets.only(bottom: 8),
            child: Text(
              l10n.tag_dict_online_opt_in_hint,
              style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
          ),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            OutlinedButton.icon(
              key: const ValueKey('ptilo_tag_meaning_online_btn'),
              onPressed: _loading ? null : () => _load(allowOnline: true),
              icon: const Icon(Icons.cloud_download_outlined, size: 16),
              label: Text(l10n.tag_dict_online_lookup_now),
            ),
          ],
        ),
        const SizedBox(height: 12),
        Text(
          l10n.tag_dict_override_dialog_title,
          style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w700),
        ),
        const SizedBox(height: 8),
        TextField(
          key: const ValueKey('ptilo_tag_meaning_display_field'),
          controller: _displayCtrl,
          enabled: !_loading,
          decoration: InputDecoration(
            labelText: l10n.tag_dict_display_name_label,
            border: const OutlineInputBorder(),
          ),
        ),
        const SizedBox(height: 8),
        TextField(
          controller: _noteCtrl,
          enabled: !_loading,
          decoration: InputDecoration(
            labelText: l10n.tag_dict_note_label,
            border: const OutlineInputBorder(),
          ),
        ),
        VenireSwitchListTile(
          key: const ValueKey('ptilo_tag_meaning_lock_switch'),
          dense: true,
          contentPadding: EdgeInsets.zero,
          title: Text(l10n.tag_dict_lock_override_title),
          subtitle: Text(l10n.tag_dict_lock_override_subtitle),
          value: _isLocked,
          onChanged: _loading ? null : (v) => setState(() => _isLocked = v),
        ),
        const SizedBox(height: 10),
        Wrap(
          alignment: WrapAlignment.end,
          spacing: 8,
          runSpacing: 8,
          children: [
            if (_hasUserOverride)
              TextButton.icon(
                key: const ValueKey('ptilo_tag_meaning_delete_btn'),
                onPressed: _loading ? null : _deleteOverride,
                icon: Icon(Icons.delete_outline, color: scheme.error, size: 16),
                label: Text(
                  l10n.tag_dict_remove_override,
                  style: TextStyle(color: scheme.error),
                ),
              ),
            FilledButton.icon(
              key: const ValueKey('ptilo_tag_meaning_save_btn'),
              onPressed: _loading ? null : _saveOverride,
              icon: const Icon(Icons.save_rounded, size: 16),
              label: Text(l10n.tag_dict_save),
            ),
            FilledButton.tonal(
              onPressed: () => Navigator.of(widget.dialogContext).pop(_mutated),
              child: Text(l10n.tag_dict_close),
            ),
          ],
        ),
      ],
    );
  }
}

class _ConceptRow extends StatelessWidget {
  const _ConceptRow({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        SizedBox(
          width: 140,
          child: Text(
            label,
            style: tt.labelMedium?.copyWith(color: scheme.onSurfaceVariant),
          ),
        ),
        Expanded(
          child: SelectableText(
            value,
            style: tt.bodyMedium?.copyWith(fontWeight: FontWeight.w700),
          ),
        ),
      ],
    );
  }
}
