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

  @override
  Widget build(BuildContext context) {
    final c = widget.controller.workspace;
    final s = siteStrings(context);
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
        return Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                Expanded(
                  child: _siteMenu(
                    sites,
                    source,
                    saving
                        ? null
                        : (value) => setState(() {
                            site = value;
                            input.clear();
                          }),
                  ),
                ),
                if (widget.showMode) ...[
                  const SizedBox(width: 8),
                  Flexible(
                    child: DropdownButton<bool>(
                      isExpanded: true,
                      value: muted,
                      items: [
                        for (final value in [false, true])
                          DropdownMenuItem(
                            value: value,
                            child: Text(
                              value ? s.tagMutes : s.tagFavorites,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                            ),
                          ),
                      ],
                      onChanged: saving
                          ? null
                          : (value) => setState(() {
                              muted = value!;
                              input.clear();
                            }),
                    ),
                  ),
                ],
                IconButton.filledTonal(
                  key: const ValueKey('site_tag_sync'),
                  tooltip: s.tagSync,
                  onPressed: tags.isEmpty || saving || sites.length < 2
                      ? null
                      : () => showDialog<void>(
                          context: context,
                          builder: (_) =>
                              _TagSyncDialog(c, source, muted, tags.toList()),
                        ),
                  icon: const Icon(Icons.sync_alt_rounded),
                ),
              ],
            ),
            const SizedBox(height: 8),
            TextField(
              controller: input,
              enabled: !saving,
              key: ValueKey(
                muted ? 'ptilo_mute_tag_input' : 'ptilo_favorite_tag_input',
              ),
              onChanged: (_) => setState(() {}),
              onSubmitted: (value) => change(source, value, true),
              decoration: InputDecoration(
                isDense: true,
                hintText: s.tagInput,
                prefixIcon: const Icon(Icons.search_rounded),
                suffixIcon: IconButton(
                  key: ValueKey(
                    muted
                        ? 'ptilo_mute_tag_add_btn'
                        : 'ptilo_favorite_tag_add_btn',
                  ),
                  tooltip: t.ptilo.add,
                  onPressed: query.isEmpty
                      ? null
                      : () => change(source, input.text, true),
                  icon: const Icon(Icons.add_rounded),
                ),
              ),
            ),
            const SizedBox(height: 12),
            if (visible.isEmpty) Text(s.tagEmpty),
            if (muted || source != 'pixiv')
              Wrap(
                spacing: 6,
                runSpacing: 6,
                children: [
                  for (final tag in visible)
                    InputChip(
                      label: Text(tag, overflow: TextOverflow.ellipsis),
                      onPressed:
                          !muted && source == initial && widget.onSearch != null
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
                                      : const Icon(Icons.image_search_rounded),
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
        );
      },
    );
  }
}

Widget _siteMenu(
  Map<String, String> sites,
  String current,
  ValueChanged<String>? onChange,
) => DropdownButton<String>(
  key: const ValueKey('tag_site_select'),
  isExpanded: true,
  value: current,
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
);
