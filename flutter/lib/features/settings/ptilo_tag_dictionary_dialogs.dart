import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

const _kDictSites = ['pixiv', 'danbooru', 'e621', 'gelbooru', 'pawchive'];
const _kImportFormats = [
  'ffdkj_pixiv_sqlite',
  'ffdkj_danbooru_sqlite',
  'deepghs_site_tags_sqlite',
  'danbooru_wiki_pages_csv',
  'danbooru_tag_aliases_csv',
  'tag_metadata_jsonl',
  'jsonl_patch',
  'po_patch',
  'cross_links_jsonl',
];
const _kMirrors = ['direct', 'GH_PROXY', 'GHFAST'];

Future<PtiloDictionaryImportReport?> showPtiloDictImportDialog(
  BuildContext context, {
  required PtiloCoreClient client,
  String initialSite = 'pixiv',
  String initialFormat = 'ffdkj_pixiv_sqlite',
}) {
  var site = _kDictSites.contains(initialSite) ? initialSite : _kDictSites.first;
  var format =
      _kImportFormats.contains(initialFormat) ? initialFormat : _kImportFormats.first;
  var mirror = _kMirrors.first;
  final pathCtrl = TextEditingController();
  final urlCtrl = TextEditingController();
  var busy = false;
  String? err;

  return showVenireDialog<PtiloDictionaryImportReport>(
    context: context,
    title: context.t.ptilo.tag_dict_import_dialog_title,
    icon: Icons.download_for_offline_rounded,
    maxWidth: 520,
    builder: (dialogCtx) {
      final l10n = dialogCtx.t.ptilo;
      final scheme = Theme.of(dialogCtx).colorScheme;
      return StatefulBuilder(
        builder: (ctx, setState) {
          Future<void> submit() async {
            setState(() {
              busy = true;
              err = null;
            });
            try {
              final report = await client.dictionaryImport(
                site: site,
                inputFormat: format,
                path: pathCtrl.text.trim(),
                url: urlCtrl.text.trim(),
                mirror: mirror,
              );
              if (dialogCtx.mounted) Navigator.of(dialogCtx).pop(report);
            } catch (e) {
              if (ctx.mounted) {
                setState(() {
                  busy = false;
                  err = e.toString();
                });
              }
            }
          }

          return Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              DropdownButtonFormField<String>(
                key: const ValueKey('ptilo_dict_import_site_field'),
                initialValue: site,
                decoration: InputDecoration(labelText: l10n.tag_dict_site_label),
                items: [
                  for (final s in _kDictSites)
                    DropdownMenuItem(value: s, child: Text(s)),
                ],
                onChanged: busy ? null : (v) => setState(() => site = v ?? site),
              ),
              const SizedBox(height: 12),
              DropdownButtonFormField<String>(
                key: const ValueKey('ptilo_dict_import_format_field'),
                initialValue: format,
                decoration: InputDecoration(
                  labelText: l10n.tag_dict_input_format,
                ),
                items: [
                  for (final f in _kImportFormats)
                    DropdownMenuItem(value: f, child: Text(f)),
                ],
                onChanged: busy ? null : (v) => setState(() => format = v ?? format),
              ),
              const SizedBox(height: 12),
              DropdownButtonFormField<String>(
                key: const ValueKey('ptilo_dict_import_mirror_field'),
                initialValue: mirror,
                decoration: InputDecoration(
                  labelText: l10n.tag_dict_import_mirror,
                ),
                items: [
                  DropdownMenuItem(
                    value: 'direct',
                    child: Text(l10n.tag_dict_mirror_direct),
                  ),
                  DropdownMenuItem(
                    value: 'GH_PROXY',
                    child: Text(l10n.tag_dict_mirror_gh_proxy),
                  ),
                  DropdownMenuItem(
                    value: 'GHFAST',
                    child: Text(l10n.tag_dict_mirror_ghfast),
                  ),
                ],
                onChanged:
                    busy ? null : (v) => setState(() => mirror = v ?? mirror),
              ),
              const SizedBox(height: 12),
              TextField(
                key: const ValueKey('ptilo_dict_import_path_field'),
                controller: pathCtrl,
                enabled: !busy,
                decoration: InputDecoration(
                  labelText: l10n.tag_dict_local_path,
                  border: const OutlineInputBorder(),
                ),
              ),
              const SizedBox(height: 12),
              TextField(
                key: const ValueKey('ptilo_dict_import_url_field'),
                controller: urlCtrl,
                enabled: !busy,
                decoration: InputDecoration(
                  labelText: l10n.tag_dict_custom_url,
                  border: const OutlineInputBorder(),
                ),
              ),
              if (err != null) ...[
                const SizedBox(height: 10),
                Text(
                  err!,
                  style: Theme.of(ctx).textTheme.bodySmall?.copyWith(
                    color: scheme.error,
                  ),
                ),
              ],
              const SizedBox(height: 16),
              Row(
                mainAxisAlignment: MainAxisAlignment.end,
                children: [
                  TextButton(
                    onPressed: busy ? null : () => Navigator.of(dialogCtx).pop(),
                    child: Text(l10n.tag_dict_cancel),
                  ),
                  const SizedBox(width: 8),
                  FilledButton.icon(
                    key: const ValueKey('ptilo_dict_import_submit_btn'),
                    onPressed: busy ? null : submit,
                    icon: const Icon(Icons.file_download_done_rounded, size: 18),
                    label: Text(l10n.start_import),
                  ),
                ],
              ),
            ],
          );
        },
      );
    },
  );
}

Future<bool?> showPtiloDictVersionsDialog(
  BuildContext context, {
  required PtiloCoreClient client,
}) {
  return showVenireDialog<bool>(
    context: context,
    title: context.t.ptilo.tag_dict_versions_dialog_title,
    icon: Icons.history_rounded,
    maxWidth: 560,
    builder: (dialogCtx) {
      final l10n = dialogCtx.t.ptilo;
      var loading = true;
      var mutated = false;
      String? error;
      List<PtiloDictionarySiteEntry> sites = const [];
      var initialized = false;

      return StatefulBuilder(
        builder: (ctx, setState) {
          Future<void> load() async {
            setState(() {
              loading = true;
              error = null;
            });
            try {
              final next = await client.dictionaryListVersions();
              if (ctx.mounted) {
                setState(() {
                  sites = next;
                  loading = false;
                });
              }
            } catch (e) {
              if (ctx.mounted) {
                setState(() {
                  error = e.toString();
                  loading = false;
                });
              }
            }
          }

          if (!initialized) {
            initialized = true;
            Future.microtask(load);
          }

          Future<void> rollback(String site, String rev) async {
            setState(() => loading = true);
            try {
              await client.dictionaryRollback(site: site, revision: rev);
              mutated = true;
              await load();
            } catch (e) {
              if (ctx.mounted) {
                setState(() {
                  error = e.toString();
                  loading = false;
                });
              }
            }
          }

          final scheme = Theme.of(ctx).colorScheme;
          final tokens = ctx.venireTokens;
          return Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (loading) const LinearProgressIndicator(),
              if (error != null) ...[
                const SizedBox(height: 8),
                Text(
                  error!,
                  style: Theme.of(ctx).textTheme.bodySmall?.copyWith(
                    color: scheme.error,
                  ),
                ),
              ],
              if (!loading && sites.isEmpty)
                Padding(
                  padding: const EdgeInsets.symmetric(vertical: 16),
                  child: Text(l10n.tag_dict_no_versions),
                ),
              for (final siteEntry in sites) ...[
                const SizedBox(height: 8),
                VenireSurfaceCard(
                  variant: VenireSurfaceVariant.outlined,
                  borderRadius: tokens.cardRadius,
                  padding: const EdgeInsets.all(12),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Wrap(
                        spacing: 8,
                        runSpacing: 4,
                        crossAxisAlignment: WrapCrossAlignment.center,
                        children: [
                          Text(
                            siteEntry.siteNamespace.toUpperCase(),
                            style: Theme.of(ctx).textTheme.titleSmall?.copyWith(
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                          Chip(
                            label: Text(
                              l10n.tag_dict_active_rev(rev: siteEntry.activeRev),
                            ),
                            visualDensity: VisualDensity.compact,
                          ),
                        ],
                      ),
                      const SizedBox(height: 6),
                      for (final ver in siteEntry.versions)
                        ListTile(
                          dense: true,
                          contentPadding: EdgeInsets.zero,
                          title: Text('${ver.revision} · ${ver.format}'),
                          subtitle: Text('${ver.rowCount} rows · ${ver.sourceId}'),
                          trailing: ver.revision == siteEntry.activeRev
                              ? Icon(
                                  Icons.check_circle_rounded,
                                  color: scheme.primary,
                                  size: 18,
                                )
                              : OutlinedButton(
                                  key: ValueKey(
                                    'ptilo_dict_rollback_${siteEntry.siteNamespace}_${ver.revision}',
                                  ),
                                  onPressed: loading
                                      ? null
                                      : () => rollback(
                                          siteEntry.siteNamespace,
                                          ver.revision,
                                        ),
                                  child: Text(l10n.tag_dict_rollback_btn),
                                ),
                        ),
                    ],
                  ),
                ),
              ],
              const SizedBox(height: 12),
              Align(
                alignment: Alignment.centerRight,
                child: FilledButton.tonal(
                  onPressed: () => Navigator.of(dialogCtx).pop(mutated),
                  child: Text(l10n.tag_dict_close),
                ),
              ),
            ],
          );
        },
      );
    },
  );
}

Future<bool?> showPtiloDictOverrideDialog(
  BuildContext context, {
  required PtiloCoreClient client,
  String initialSite = 'pixiv',
  String initialService = '',
  String initialRawTag = '',
  String initialDisplayName = '',
  bool initialLocked = true,
  String initialNote = '',
}) {
  var site = _kDictSites.contains(initialSite) ? initialSite : _kDictSites.first;
  final svcCtrl = TextEditingController(text: initialService);
  final rawCtrl = TextEditingController(text: initialRawTag);
  final displayCtrl = TextEditingController(text: initialDisplayName);
  final noteCtrl = TextEditingController(text: initialNote);
  var isLocked = initialLocked;
  var busy = false;
  String? error;

  return showVenireDialog<bool>(
    context: context,
    title: context.t.ptilo.tag_dict_override_dialog_title,
    icon: Icons.edit_note_rounded,
    maxWidth: 480,
    builder: (dialogCtx) {
      final l10n = dialogCtx.t.ptilo;
      final scheme = Theme.of(dialogCtx).colorScheme;
      return StatefulBuilder(
        builder: (ctx, setState) {
          Future<void> save() async {
            if (rawCtrl.text.trim().isEmpty ||
                displayCtrl.text.trim().isEmpty) {
              return;
            }
            setState(() {
              busy = true;
              error = null;
            });
            try {
              await client.dictionarySetOverride(
                site: site,
                service: svcCtrl.text.trim().isEmpty
                    ? null
                    : svcCtrl.text.trim(),
                rawTag: rawCtrl.text.trim(),
                displayName: displayCtrl.text.trim(),
                isLocked: isLocked,
                note: noteCtrl.text.trim(),
              );
              if (dialogCtx.mounted) Navigator.of(dialogCtx).pop(true);
            } catch (e) {
              if (ctx.mounted) {
                setState(() {
                  busy = false;
                  error = e.toString();
                });
              }
            }
          }

          return Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              DropdownButtonFormField<String>(
                key: const ValueKey('ptilo_dict_override_site_field'),
                initialValue: site,
                decoration: InputDecoration(labelText: l10n.tag_dict_site_label),
                items: [
                  for (final s in _kDictSites)
                    DropdownMenuItem(value: s, child: Text(s)),
                ],
                onChanged: busy ? null : (v) => setState(() => site = v ?? site),
              ),
              const SizedBox(height: 10),
              TextField(
                controller: svcCtrl,
                enabled: !busy,
                decoration: InputDecoration(
                  labelText: l10n.tag_dict_service_label,
                  border: const OutlineInputBorder(),
                ),
              ),
              const SizedBox(height: 10),
              TextField(
                key: const ValueKey('ptilo_dict_override_raw_field'),
                controller: rawCtrl,
                enabled: !busy,
                decoration: InputDecoration(
                  labelText: l10n.tag_dict_raw_tag_label,
                  border: const OutlineInputBorder(),
                ),
              ),
              const SizedBox(height: 10),
              TextField(
                key: const ValueKey('ptilo_dict_override_display_field'),
                controller: displayCtrl,
                enabled: !busy,
                decoration: InputDecoration(
                  labelText: l10n.tag_dict_display_name_label,
                  border: const OutlineInputBorder(),
                ),
              ),
              const SizedBox(height: 10),
              TextField(
                controller: noteCtrl,
                enabled: !busy,
                decoration: InputDecoration(
                  labelText: l10n.tag_dict_note_label,
                  border: const OutlineInputBorder(),
                ),
              ),
              const SizedBox(height: 6),
              VenireSwitchListTile(
                dense: true,
                contentPadding: EdgeInsets.zero,
                title: Text(l10n.tag_dict_lock_override_title),
                subtitle: Text(l10n.tag_dict_lock_override_subtitle),
                value: isLocked,
                onChanged: busy ? null : (v) => setState(() => isLocked = v),
              ),
              if (error != null) ...[
                const SizedBox(height: 6),
                Text(
                  error!,
                  style: Theme.of(ctx).textTheme.bodySmall?.copyWith(
                    color: scheme.error,
                  ),
                ),
              ],
              const SizedBox(height: 14),
              Row(
                mainAxisAlignment: MainAxisAlignment.end,
                children: [
                  TextButton(
                    onPressed: busy ? null : () => Navigator.of(dialogCtx).pop(),
                    child: Text(l10n.tag_dict_cancel),
                  ),
                  const SizedBox(width: 8),
                  FilledButton(
                    key: const ValueKey('ptilo_dict_override_save_btn'),
                    onPressed: busy ? null : save,
                    child: Text(l10n.tag_dict_save),
                  ),
                ],
              ),
            ],
          );
        },
      );
    },
  );
}

Future<bool?> showPtiloDictAliasDialog(
  BuildContext context, {
  required PtiloCoreClient client,
  String initialSite = 'pixiv',
  String initialService = '',
}) {
  var site = _kDictSites.contains(initialSite) ? initialSite : _kDictSites.first;
  final svcCtrl = TextEditingController(text: initialService);
  final aliasCtrl = TextEditingController();
  final targetCtrl = TextEditingController();
  var busy = false;
  String? error;

  return showVenireDialog<bool>(
    context: context,
    title: context.t.ptilo.tag_dict_alias_dialog_title,
    icon: Icons.alt_route_rounded,
    maxWidth: 460,
    builder: (dialogCtx) {
      final l10n = dialogCtx.t.ptilo;
      final scheme = Theme.of(dialogCtx).colorScheme;
      return StatefulBuilder(
        builder: (ctx, setState) {
          Future<void> save() async {
            if (aliasCtrl.text.trim().isEmpty ||
                targetCtrl.text.trim().isEmpty) {
              return;
            }
            setState(() {
              busy = true;
              error = null;
            });
            try {
              await client.dictionaryAddAlias(
                site: site,
                service: svcCtrl.text.trim().isEmpty
                    ? null
                    : svcCtrl.text.trim(),
                alias: aliasCtrl.text.trim(),
                targetCanonical: targetCtrl.text.trim(),
              );
              if (dialogCtx.mounted) Navigator.of(dialogCtx).pop(true);
            } catch (e) {
              if (ctx.mounted) {
                setState(() {
                  busy = false;
                  error = e.toString();
                });
              }
            }
          }

          return Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              DropdownButtonFormField<String>(
                key: const ValueKey('ptilo_dict_alias_site_field'),
                initialValue: site,
                decoration: InputDecoration(labelText: l10n.tag_dict_site_label),
                items: [
                  for (final s in _kDictSites)
                    DropdownMenuItem(value: s, child: Text(s)),
                ],
                onChanged: busy ? null : (v) => setState(() => site = v ?? site),
              ),
              const SizedBox(height: 10),
              TextField(
                controller: svcCtrl,
                enabled: !busy,
                decoration: InputDecoration(
                  labelText: l10n.tag_dict_service_label,
                  border: const OutlineInputBorder(),
                ),
              ),
              const SizedBox(height: 10),
              TextField(
                key: const ValueKey('ptilo_dict_alias_keyword_field'),
                controller: aliasCtrl,
                enabled: !busy,
                decoration: InputDecoration(
                  labelText: l10n.tag_dict_alias_label,
                  border: const OutlineInputBorder(),
                ),
              ),
              const SizedBox(height: 10),
              TextField(
                key: const ValueKey('ptilo_dict_alias_target_field'),
                controller: targetCtrl,
                enabled: !busy,
                decoration: InputDecoration(
                  labelText: l10n.tag_dict_target_canonical_label,
                  border: const OutlineInputBorder(),
                ),
              ),
              if (error != null) ...[
                const SizedBox(height: 6),
                Text(
                  error!,
                  style: Theme.of(ctx).textTheme.bodySmall?.copyWith(
                    color: scheme.error,
                  ),
                ),
              ],
              const SizedBox(height: 14),
              Row(
                mainAxisAlignment: MainAxisAlignment.end,
                children: [
                  TextButton(
                    onPressed: busy ? null : () => Navigator.of(dialogCtx).pop(),
                    child: Text(l10n.tag_dict_cancel),
                  ),
                  const SizedBox(width: 8),
                  FilledButton(
                    key: const ValueKey('ptilo_dict_alias_save_btn'),
                    onPressed: busy ? null : save,
                    child: Text(l10n.tag_dict_save),
                  ),
                ],
              ),
            ],
          );
        },
      );
    },
  );
}
