import 'package:flutter/material.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_engine_resolver.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import 'i18n/iqdb_strings.g.dart';

Translations iqdbText(BuildContext context) =>
    Localizations.localeOf(context).languageCode == 'zh'
    ? IqdbLocale.zhCn.translations
    : IqdbLocale.enUs.translations;

typedef IqdbMatch = ({MediaWork work, double similarity});

Future<List<IqdbMatch>> queryIqdb(
  PtiloWorkspaceController controller,
  String imageUrl,
) async {
  final response = await controller.client.transport
      .invoke('search.iqdb', {'imageUrl': imageUrl})
      .timeout(const Duration(seconds: 60));
  final result = response.result;
  if (!response.ok || result is! Map || result['data'] is! List) {
    throw const FormatException('IQDB search failed');
  }
  final matches = <IqdbMatch>[];
  for (final hit in result['data'] as List) {
    final site = hit['providerId'] as String;
    final id = hit['originalId'] as String;
    final thumbnail = hit['thumbnailUrl'] as String;
    final name =
        controller.sourceRegistry.byId(site)?.descriptor.displayName ?? site;
    final rating = switch (hit['rating']) {
      'g' || 'general' || 'safe' => ContentRating.general,
      's' || 'sensitive' => ContentRating.sensitive,
      'q' || 'questionable' => ContentRating.questionable,
      _ => ContentRating.explicit,
    };
    final work = MediaWork(
      id: id,
      sourceId: site,
      sourceDisplayName: name,
      title: '$name #$id',
      category: ContentSourceCategory.booru,
      kind: MediaWorkKind.singleImage,
      originUrl: hit['originalUrl'] as String,
      previewUrl: thumbnail,
      pageUrls: [thumbnail],
      width: hit['width'] as int?,
      height: hit['height'] as int?,
      rating: rating,
      artistName: '',
      artistId: '',
      tags: (hit['tags'] as List).cast<String>(),
    );
    if (controller.searchHideR18 && work.isR18) continue;
    matches.add((
      work: work,
      similarity: (hit['similarity'] as num).toDouble(),
    ));
  }
  return matches;
}

class PtiloIqdbDialog extends StatefulWidget {
  const PtiloIqdbDialog({
    super.key,
    required this.controller,
    required this.imageUrl,
  });
  final PtiloWorkspaceController controller;
  final String imageUrl;

  @override
  State<PtiloIqdbDialog> createState() => _PtiloIqdbDialogState();
}

class _PtiloIqdbDialogState extends State<PtiloIqdbDialog> {
  late Future<List<IqdbMatch>> request = queryIqdb(
    widget.controller,
    widget.imageUrl,
  );
  int selected = 0;

  Widget image(String url) => PtiloAsyncImage(
    key: ValueKey(url),
    client: widget.controller.client,
    url: url,
    fit: BoxFit.contain,
    allowRetry: true,
  );

  @override
  Widget build(BuildContext context) {
    final t = iqdbText(context);
    return PtiloExpressiveDialogShell(
      key: const ValueKey('ptilo_iqdb_results'),
      title: t.title,
      maxWidth: 880,
      minHeight: MediaQuery.sizeOf(context).height * .76,
      child: FutureBuilder<List<IqdbMatch>>(
        future: request,
        builder: (context, snapshot) {
          if (snapshot.connectionState != ConnectionState.done) {
            return Center(
              child: CircularProgressIndicator(semanticsLabel: t.loading),
            );
          }
          final hits = snapshot.data;
          if (hits == null || hits.isEmpty) {
            return Center(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(snapshot.hasError ? t.error : t.empty),
                  FilledButton.tonalIcon(
                    onPressed: () => setState(() {
                      request = queryIqdb(widget.controller, widget.imageUrl);
                    }),
                    icon: const Icon(Icons.refresh),
                    label: Text(t.retry),
                  ),
                ],
              ),
            );
          }
          final work = hits[selected].work;
          final supported =
              ptiloResolveRustEngineForSource(work.sourceId) != null;
          return Column(
            children: [
              Expanded(
                flex: 5,
                child: Row(
                  children: [
                    Expanded(
                      child: Semantics(
                        label: t.original,
                        child: image(widget.imageUrl),
                      ),
                    ),
                    const VerticalDivider(),
                    Expanded(
                      child: Semantics(
                        label: work.title,
                        child: image(work.previewUrl),
                      ),
                    ),
                  ],
                ),
              ),
              const Divider(),
              Expanded(
                flex: 4,
                child: ListView.builder(
                  itemCount: hits.length,
                  itemBuilder: (context, index) {
                    final hit = hits[index];
                    final item = hit.work;
                    return ListTile(
                      key: ValueKey('iqdb-${item.sourceId}-${item.id}'),
                      leading: SizedBox.square(
                        dimension: 48,
                        child: image(item.previewUrl),
                      ),
                      title: Text(
                        item.title,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                      ),
                      subtitle: item.width == null || item.height == null
                          ? null
                          : Text('${item.width} × ${item.height}'),
                      trailing: Text('${hit.similarity.toStringAsFixed(1)}%'),
                      selected: index == selected,
                      selectedTileColor: Theme.of(context)
                          .colorScheme
                          .secondaryContainer,
                      onTap: () => setState(() => selected = index),
                    );
                  },
                ),
              ),
              SizedBox(
                width: double.infinity,
                height: 48,
                child: FilledButton.icon(
                  key: const ValueKey('ptilo_iqdb_open'),
                  onPressed: supported
                      ? () => Navigator.of(
                          context,
                        ).pop(widget.controller.externalWorkToArtworkItem(work))
                      : null,
                  icon: const Icon(Icons.arrow_forward),
                  label: Text(supported ? t.open : t.unsupported),
                ),
              ),
            ],
          );
        },
      ),
    );
  }
}
