import 'package:flutter/material.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import '../../shell/ptilo_site_strings.dart';

class SiteAttachmentList extends StatefulWidget {
  const SiteAttachmentList({
    super.key,
    required this.files,
    required this.download,
  });
  final List<CreatorPostAttachment> files;
  final Future<void> Function(CreatorPostAttachment) download;
  @override
  State<SiteAttachmentList> createState() => _AttachmentState();
}

class _AttachmentState extends State<SiteAttachmentList> {
  final done = <String>{}, failed = <String>{};
  String? active;
  bool available(CreatorPostAttachment f) => !f.previewOnly && f.url.isNotEmpty;
  Future<void> run(Iterable<CreatorPostAttachment> files) async {
    if (active != null) return;
    for (final f in files) {
      if (!available(f) || done.contains(f.url)) continue;
      if (mounted) {
        setState(() {
          active = f.url;
          failed.remove(f.url);
        });
      }
      try {
        await widget.download(f);
        done.add(f.url);
      } catch (_) {
        failed.add(f.url);
      }
    }
    if (mounted) setState(() => active = null);
  }

  @override
  Widget build(BuildContext context) {
    final s = siteStrings(context);
    final pending = widget.files.where(
      (f) => available(f) && !done.contains(f.url),
    );
    final images = pending.where((f) => f.kind == 'image');
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        ExpansionTile(
          title: Text(
            '${s.files} · ${done.length}/${widget.files.where(available).length}',
          ),
          tilePadding: EdgeInsets.zero,
          children: [
            Wrap(
              children: [
                TextButton.icon(
                  onPressed: active == null && pending.isNotEmpty
                      ? () => run(pending.toList())
                      : null,
                  icon: const Icon(Icons.download),
                  label: Text(s.downloadAll),
                ),
                TextButton(
                  onPressed: active == null && images.isNotEmpty
                      ? () => run(images.toList())
                      : null,
                  child: Text(s.imagesOnly),
                ),
              ],
            ),
            for (final f in widget.files)
              ListTile(
                contentPadding: EdgeInsets.zero,
                title: Text(
                  f.name.isEmpty ? f.kind : f.name,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                ),
                subtitle: Text(
                  !available(f)
                      ? s.previewOnly
                      : f.sizeBytes > 0
                      ? '${f.kind} · ${f.sizeBytes} B'
                      : f.kind,
                ),
                trailing: active == f.url
                    ? const CircularProgressIndicator.adaptive()
                    : done.contains(f.url)
                    ? const Icon(Icons.done)
                    : IconButton(
                        tooltip: failed.contains(f.url) ? s.retry : f.name,
                        onPressed: active == null && available(f)
                            ? () => run([f])
                            : null,
                        icon: Icon(
                          failed.contains(f.url)
                              ? Icons.refresh
                              : Icons.download_outlined,
                        ),
                      ),
              ),
          ],
        ),
      ],
    );
  }
}
