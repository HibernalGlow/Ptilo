import 'package:flutter/material.dart';

import 'ptilo_site_detail_sections.dart';
import '../settings/ptilo_settings_store.dart';
import '../../shell/ptilo_site_strings.dart';
import '../../workspace/ptilo_workspace_controller.dart';
import '../../workspace/ptilo_external_engine_resolver.dart';
import 'ptilo_detail_bento_sections.dart';

Widget buildSiteTags(
  BuildContext context,
  PtiloArtworkItem art,
  PtiloWorkspaceController c,
  ValueChanged<String> onTap,
  ValueChanged<String> onSearch, {
  ValueChanged<String>? onInspectTagMeaning,
  PtiloSettingsStore? settingsStore,
}) {
  final s = siteStrings(context);
  Widget build(List<String> values, {String? title}) =>
      PtiloDetailTagsBentoCard(
        key: ValueKey((art.sourceId, art.id, title)),
        tags: values,
        title: title ?? s.tags,
        onTapTag: onTap,
        favoriteTags: c.tagsForSite(art.sourceId),
        mutedTags: c.tagsForSite(art.sourceId, muted: true),
        onToggleFavoriteTag: (tag) => c.toggleSiteTag(art.sourceId, tag),
        onToggleMuteTag: (tag) =>
            c.toggleSiteTag(art.sourceId, tag, muted: true),
        onSearchTagFromMenu: onSearch,
        onInspectTagMeaning: onInspectTagMeaning,
        client: c.client,
        settingsStore: settingsStore,
      );
  final openArtist = c.openArtistBubble;
  final work = art.externalWork;
  if (work == null || work.tagGroups.isEmpty) return build(art.tags);
  Widget card(List<String> values, String label) => build(values, title: label);
  final groups = work.tagGroups;
  final engine = ptiloResolveRustEngineForSource(art.sourceId) ?? art.sourceId;
  final labels = {
    'artist': s.artist,
    'copyright': s.copyright,
    'character': s.character,
    'general': s.general,
    'meta': s.meta,
  };
  final other = art.tags.toSet()..removeAll(groups.values.expand((v) => v));
  return Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      if ((groups['artist']?.length ?? 0) > 1)
        Wrap(
          children: [
            for (final name in groups['artist']!)
              TextButton(
                onPressed: () => openArtist('booru:$engine:$name', name),
                child: Text(name),
              ),
          ],
        ),
      for (final k in {...labels.keys, ...groups.keys})
        if (groups[k]?.isNotEmpty == true)
          Padding(
            padding: const EdgeInsets.only(bottom: 8),
            child: card(groups[k]!, labels[k] ?? k),
          ),
      if (groups.isNotEmpty && other.isNotEmpty) card(other.toList(), s.other),
    ],
  );
}

Widget withSiteMetadata(
  BuildContext context,
  PtiloArtworkItem art,
  Widget stats,
  PtiloWorkspaceController controller, {
  ValueChanged<String>? onOpenSearch,
}) {
  final openUrl = controller.openExternalUrl;
  final work = art.externalWork;
  if (work == null) return stats;
  final s = siteStrings(context);
  final rating = switch (work.rating.name) {
    'general' => s.general,
    'sensitive' => s.sensitive,
    'questionable' => s.questionable,
    'explicit' => s.explicit,
    _ => work.rating.name,
  };
  final site = controller.uploaderSite(art.sourceId);
  final uploader = work.uploaderName.trim();
  final metadata = <String>[
    if (uploader.isNotEmpty && site == null) '${s.uploader} · $uploader',
    if ((work.width ?? 0) > 0 && (work.height ?? 0) > 0)
      '${work.width} × ${work.height}',
    if (work.fileSize != null) '${s.size} · ${work.fileSize} B',
    if (work.primaryFileType.isNotEmpty) work.primaryFileType,
    if (work.publishedAt != null) work.publishedAt!.toLocal().toString(),
    '${s.score} · ${work.score}',
    '${s.rating} · $rating',
    if (work.md5?.isNotEmpty == true) 'MD5 · ${work.md5}',
  ];
  final origin = Uri.tryParse(work.originUrl);

  return Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      stats,
      if (site != null && uploader.isNotEmpty)
        ListenableBuilder(
          listenable: controller,
          builder: (context, _) {
            final key = (site, uploader.toLowerCase());
            final followed = controller.followedUploaders.containsKey(key);
            return Wrap(
              spacing: 8,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                TextButton.icon(
                  key: const ValueKey('site_uploader_posts'),
                  icon: const Icon(Icons.upload_outlined),
                  label: Text(
                    '${s.uploader} · $uploader',
                    overflow: TextOverflow.ellipsis,
                  ),
                  onPressed: () => controller.searchUploader(
                    art.sourceId,
                    uploader,
                    openSearch: onOpenSearch,
                  ),
                ),
                Tooltip(
                  message: followed ? s.unfollowUploader : s.followUploader,
                  child: FilledButton.tonalIcon(
                    key: const ValueKey('site_uploader_follow'),
                    icon: Icon(
                      followed ? Icons.check : Icons.person_add_outlined,
                    ),
                    label: Text(
                      followed ? s.followingUploader : s.followUploader,
                    ),
                    onPressed: controller.pendingUploaderFollows.contains(key)
                        ? null
                        : () async {
                            final ok = await controller.toggleUploaderFollow(
                              art.sourceId,
                              uploader,
                            );
                            if (!ok && context.mounted) {
                              ScaffoldMessenger.of(context).showSnackBar(
                                SnackBar(content: Text(s.uploaderError)),
                              );
                            }
                          },
                  ),
                ),
              ],
            );
          },
        ),
      if (work.attachments.isNotEmpty)
        SiteAttachmentList(
          key: ValueKey(work.canonicalKey),
          files: work.attachments,
          download: (file) => controller.downloadSiteFile(work, file),
        ),
      Padding(
        padding: const EdgeInsets.all(12),
        child: SelectableText(
          metadata.join('  ·  '),
          style: Theme.of(context).textTheme.bodySmall,
        ),
      ),
      if (origin != null &&
          ['http', 'https'].contains(origin.scheme) &&
          origin.host.isNotEmpty)
        TextButton.icon(
          onPressed: () => openUrl(work.originUrl),
          icon: const Icon(Icons.open_in_new),
          label: Text(
            '${s.origin} · ${origin.host}',
            overflow: TextOverflow.ellipsis,
          ),
        ),
      if (work.originUrl.isNotEmpty &&
          (origin == null || !['http', 'https'].contains(origin.scheme)))
        SelectableText(work.originUrl),
    ],
  );
}
