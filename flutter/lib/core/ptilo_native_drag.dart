import 'dart:io';

import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_native_drag_drop/venire_native_drag_drop.dart';

import 'ptilo_workspace_models.dart';

DragPayload? artworkDragPayload(PtiloArtworkItem art, PtiloCoreClient? client) {
  if (art.sourceId != 'pixiv' ||
      !RegExp(r'^[0-9]+$').hasMatch(art.id) ||
      art.mediaType == PtiloMediaLens.novel) {
    return null;
  }
  final link = Uri.https('www.pixiv.net', '/artworks/${art.id}');
  final raw = art.pageUrls.firstOrNull;
  final original = raw == null ? null : Uri.tryParse(raw);
  if (client == null ||
      original == null ||
      original.scheme != 'https' ||
      !original.host.endsWith('.pximg.net') ||
      !original.path.startsWith('/img-original/') ||
      !RegExp(
        r'^[0-9]+_p[0-9]+\.(?:jpg|jpeg|png|gif|webp)$',
        caseSensitive: false,
      ).hasMatch(original.pathSegments.last)) {
    return DragPayload(url: link);
  }
  return DragPayload(
    url: link,
    name: original.pathSegments.last,
    provideFile: () async {
      final cached = await client.fetchImageToCache(original.toString());
      if (cached.path.isEmpty) {
        throw const FileSystemException('Missing original');
      }
      return File(cached.path);
    },
  );
}

Widget wrapArtworkDrag(
  PtiloArtworkItem art,
  PtiloCoreClient? client,
  Widget child,
) {
  if (!nativeDragSupported) return child;
  final payload = artworkDragPayload(art, client);
  return payload == null
      ? child
      : NativeDragSource(payload: payload, child: child);
}

Widget wrapDownloadDrag(String status, String path, Widget child) {
  if (!nativeDragSupported || status != 'completed' || path.trim().isEmpty) {
    return child;
  }
  return NativeDragSource(
    payload: DragPayload(file: File(path)),
    child: child,
  );
}

class PtiloSearchDrop extends StatelessWidget {
  const PtiloSearchDrop({
    super.key,
    required this.onDraft,
    required this.child,
  });
  final ValueChanged<String> onDraft;
  final Widget child;

  @override
  Widget build(BuildContext context) => NativeDropTarget(
    customIds: const ['net.venire.ptilo.tag'],
    onDrop: (items) async {
      final draft = <String>[];
      final local = <DragPayload>[];
      for (final item in items) {
        final value =
            item.custom['net.venire.ptilo.tag'] ??
            item.url?.toString() ??
            item.text ??
            item.html;
        if (value != null) {
          draft.add(value);
        } else {
          local.add(item);
        }
      }
      if (draft.isNotEmpty) onDraft(draft.join(' '));
      if (local.isEmpty || !context.mounted) return;
      await showDialog<void>(
        context: context,
        builder: (context) => AlertDialog(
          content: SizedBox(
            width: MediaQuery.sizeOf(context).width * .5,
            child: ListView.builder(
              shrinkWrap: true,
              itemCount: local.length,
              itemBuilder: (context, index) {
                final item = local[index];
                if (item.image != null) {
                  return Image.memory(
                    item.image!,
                    fit: BoxFit.contain,
                    errorBuilder: (_, _, _) =>
                        const Icon(Icons.broken_image_outlined),
                  );
                }
                return ListTile(
                  leading: Icon(
                    item.directory != null
                        ? Icons.folder_outlined
                        : Icons.insert_drive_file_outlined,
                  ),
                  title: SelectableText(
                    item.directory?.path ?? item.file!.path,
                  ),
                );
              },
            ),
          ),
          actions: const [CloseButton()],
        ),
      );
    },
    child: child,
  );
}
