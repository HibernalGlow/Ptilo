import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import '../../shell/ptilo_site_strings.dart';
import '../../workspace/ptilo_workspace_controller.dart';
import '../../workspace/ptilo_bookmark_similarity.dart';

Future<void> showBookmarkSimilarity(
  BuildContext context,
  PtiloWorkspaceController controller,
) => Navigator.of(context).push<void>(
  MaterialPageRoute<void>(
    settings: const RouteSettings(name: PtiloSimilarityPage.routeName),
    builder: (_) => ListenableBuilder(
      listenable: controller,
      builder: (_, _) => PtiloSimilarityPage(
        key: ValueKey(controller.activeAccountId),
        service: controller.similarity,
      ),
    ),
  ),
);

class PtiloSimilarityPage extends StatefulWidget {
  const PtiloSimilarityPage({super.key, required this.service});
  static const routeName = '/ptilo/bookmark-similarity';
  final PtiloBookmarkSimilarity service;
  @override
  State<PtiloSimilarityPage> createState() => _SimilarityState();
}

class _SimilarityState extends State<PtiloSimilarityPage> {
  String mode = 'pending';
  List? members;
  int libraryOffset = 0;
  int offset = 0, scanned = 0;
  bool busy = true, error = false, scanning = false, incomplete = false;
  SimilarityRow data = {};
  bool _leaving = false;

  void _returnToLibrary() {
    if (busy || scanning) return;
    members = null;
    offset = libraryOffset;
    _load();
  }

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load({SimilarityRow? pair, String? decision}) async {
    setState(() {
      busy = true;
      error = false;
    });
    try {
      if (pair != null) {
        await widget.service.request('decide', {
          'a': pair['a'],
          'b': pair['b'],
          'decision': decision,
        });
        if (!mounted) return;
      }
      final next = await widget.service.request('list', {
        'mode': members == null ? mode : 'members',
        if (members != null) 'ids': members,
        'offset': offset,
      });
      if (!mounted) return;
      if (offset > 0 && (next['items'] as List).isEmpty) {
        offset -= 12;
        await _load();
        return;
      }
      setState(() {
        data = next;
        busy = false;
      });
    } catch (_) {
      if (mounted) {
        setState(() {
          error = true;
          busy = false;
        });
      }
    }
  }

  Future<void> _scan() async {
    setState(() {
      scanning = true;
      incomplete = false;
      scanned = 0;
    });
    try {
      final failed = await widget.service.backfill(
        active: () => mounted && scanning && !_leaving,
        progress: (n) => setState(() => scanned = n),
      );
      incomplete = failed > 0;
    } catch (_) {
      incomplete = true;
    }
    if (!mounted || _leaving) return;
    setState(() => scanning = false);
    await _load();
  }

  Widget _picture(Map row) {
    final number = (row['page'] as int) + 1;
    final label =
        "${row['source']} #${row['work']} · ${siteStrings(context).similarPage(number: number)}";
    final image = Image.memory(
      base64Decode(row['image'] as String),
      fit: BoxFit.contain,
      semanticLabel: label,
      errorBuilder: (_, _, _) => const Icon(Icons.broken_image_outlined),
    );
    return Column(
      children: [
        SizedBox(
          height: MediaQuery.sizeOf(context).width >= 640 ? 248 : 156,
          width: double.infinity,
          child: IconButton(
            padding: EdgeInsets.zero,
            tooltip: label,
            onPressed: () => showVenireOverlay<void>(
              context: context,
              builder: (ctx) => Dialog(
                child: Stack(
                  children: [
                    Positioned.fill(
                      child: InteractiveViewer(
                        maxScale: 6,
                        child: SizedBox.expand(child: image),
                      ),
                    ),
                    const Align(
                      alignment: Alignment.topRight,
                      child: CloseButton(),
                    ),
                  ],
                ),
              ),
            ),
            icon: SizedBox.expand(child: image),
          ),
        ),
        Text(
          row['title'] as String,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
        ),
        Text(
          label,
          maxLines: 3,
          overflow: TextOverflow.ellipsis,
          style: Theme.of(context).textTheme.bodySmall,
        ),
      ],
    );
  }

  Widget _item(SimilarityRow row) {
    if (mode == 'library') {
      final ids = row['members'] as List?;
      if (ids == null) return _picture(row);
      return Column(
        children: [
          _picture(row),
          TextButton.icon(
            icon: const Icon(Icons.collections_outlined),
            label: Text(siteStrings(context).similarMembers(count: ids.length)),
            onPressed: busy || scanning
                ? null
                : () {
                    libraryOffset = offset;
                    members = ids;
                    offset = 0;
                    _load();
                  },
          ),
        ],
      );
    }
    final s = siteStrings(context);
    final actions = {
      'group': s.similarGroup,
      'both': s.similarBoth,
      'left': s.similarLeft,
      'right': s.similarRight,
      'unrelated': s.similarUnrelated,
    };
    return Column(
      children: [
        Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Expanded(child: _picture(row['left'] as Map)),
            const SizedBox(width: 8),
            Expanded(child: _picture(row['right'] as Map)),
          ],
        ),
        const SizedBox(height: 8),
        if (mode == 'pending')
          Wrap(
            spacing: 8,
            runSpacing: 4,
            alignment: WrapAlignment.center,
            children: [
              for (final a in actions.entries)
                FilledButton.tonal(
                  key: ValueKey('similar-${a.key}-${row['a']}-${row['b']}'),
                  onPressed: busy || scanning
                      ? null
                      : () => _load(pair: row, decision: a.key),
                  child: Text(a.value),
                ),
            ],
          )
        else
          Wrap(
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              Text(actions[row['decision']] ?? ''),
              TextButton.icon(
                onPressed: busy || scanning
                    ? null
                    : () => _load(pair: row, decision: 'pending'),
                icon: const Icon(Icons.undo),
                label: Text(s.similarUndo),
              ),
            ],
          ),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    final s = siteStrings(context);
    final items = (data['items'] as List? ?? []).whereType<Map>().toList();
    final locked = busy || scanning;
    return PopScope<void>(
      canPop: members == null,
      onPopInvokedWithResult: (didPop, _) {
        if (didPop) {
          _leaving = true;
        } else if (members != null) {
          _returnToLibrary();
        }
      },
      child: Scaffold(
        appBar: AppBar(
          title: Text(
            members == null
                ? s.similarTitle
                : s.similarMembers(count: members!.length),
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
          ),
          leading: members == null
              ? null
              : BackButton(onPressed: _returnToLibrary),
          actions: [
            if (members == null)
              IconButton(
                key: const ValueKey('similarity-sync'),
                tooltip: s.similarSync,
                onPressed: locked ? null : _scan,
                icon: const Icon(Icons.sync),
              ),
          ],
        ),
        body: SafeArea(
          top: false,
          child: Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 960),
              child: Column(
                children: [
                  Padding(
                    padding: const EdgeInsets.fromLTRB(12, 4, 12, 12),
                    child: Text(
                      s.similarCount(
                        count: data['indexed'] ?? 0,
                        pending: data['pending'] ?? 0,
                      ),
                      style: Theme.of(context).textTheme.titleSmall,
                    ),
                  ),
                  if (members == null)
                    SingleChildScrollView(
                      scrollDirection: Axis.horizontal,
                      child: SegmentedButton<String>(
                        showSelectedIcon: false,
                        segments: [
                          ButtonSegment(
                            value: 'pending',
                            label: Text(s.similarReview),
                          ),
                          ButtonSegment(
                            value: 'library',
                            label: Text(s.similarLibrary),
                          ),
                          ButtonSegment(
                            value: 'resolved',
                            label: Text(s.similarDone),
                          ),
                        ],
                        selected: {mode},
                        onSelectionChanged: locked
                            ? null
                            : (v) {
                                mode = v.single;
                                members = null;
                                offset = 0;
                                _load();
                              },
                      ),
                    ),
                  SizedBox(
                    height: 4,
                    child: locked ? const LinearProgressIndicator() : null,
                  ),
                  Expanded(
                    child: ListView(
                      key: PageStorageKey((mode, members != null, offset)),
                      padding: const EdgeInsets.all(12),
                      children: [
                        if (scanning)
                          Text(s.similarScan(count: scanned))
                        else if (incomplete)
                          Text(s.similarFailure)
                        else if (scanned > 0)
                          Text(s.similarComplete(count: scanned)),
                        if (error) ...[
                          Text(s.similarError),
                          TextButton(
                            onPressed: locked ? null : () => _load(),
                            child: Text(s.similarRetry),
                          ),
                        ] else if (!busy) ...[
                          if (items.isEmpty) ...[
                            Padding(
                              padding: const EdgeInsets.all(24),
                              child: Text(
                                s.similarEmpty,
                                textAlign: TextAlign.center,
                              ),
                            ),
                            if (data['indexed'] == 0 &&
                                !scanning &&
                                members == null)
                              Center(
                                child: FilledButton.tonalIcon(
                                  onPressed: _scan,
                                  icon: const Icon(Icons.sync),
                                  label: Text(s.similarSync),
                                ),
                              ),
                          ] else ...[
                            Text(
                              s.similarLocal,
                              textAlign: TextAlign.center,
                              style: Theme.of(context).textTheme.bodySmall,
                            ),
                            for (final row in items) ...[
                              const Divider(height: 24),
                              _item(Map<String, Object?>.from(row)),
                            ],
                          ],
                          if (offset > 0 || data['hasNext'] == true)
                            Row(
                              mainAxisAlignment: MainAxisAlignment.center,
                              children: [
                                IconButton(
                                  tooltip: MaterialLocalizations.of(context)
                                      .previousPageTooltip,
                                  onPressed: locked || offset == 0
                                      ? null
                                      : () {
                                          offset -= 12;
                                          _load();
                                        },
                                  icon: const Icon(Icons.chevron_left),
                                ),
                                Text('${offset ~/ 12 + 1}'),
                                IconButton(
                                  tooltip: MaterialLocalizations.of(context)
                                      .nextPageTooltip,
                                  onPressed: locked || data['hasNext'] != true
                                      ? null
                                      : () {
                                          offset += 12;
                                          _load();
                                        },
                                  icon: const Icon(Icons.chevron_right),
                                ),
                              ],
                            ),
                        ],
                      ],
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
