import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:venire_window_chrome/venire_window_chrome.dart';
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
  bool saveFailed = false;
  int cursor = 0;
  bool get locked => busy || scanning;
  List get rows => data['items'] as List? ?? const [];
  bool get hasNext => data['hasNext'] == true;
  bool get isGallery => mode == 'library';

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
      saveFailed = false;
    });
    try {
      if (pair != null) {
        saveFailed = true;
        await widget.service.request('decide', {
          'a': pair['a'],
          'b': pair['b'],
          'decision': decision,
        });
        saveFailed = false;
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
        cursor = 11;
        await _load();
        return;
      }
      setState(() {
        data = next;
        if (cursor >= rows.length) cursor = rows.isEmpty ? 0 : rows.length - 1;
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
        progress: (n) {
          if (mounted && !_leaving) setState(() => scanned = n);
        },
      );
      incomplete = failed > 0;
    } catch (_) {
      incomplete = true;
    }
    if (!mounted || _leaving) return;
    setState(() => scanning = false);
    await _load();
  }

  void _select(String tab) {
    if (locked || members != null || tab == mode) return;
    mode = tab;
    offset = cursor = 0;
    _load();
  }

  bool _canMove(int step) {
    if (locked || error || rows.isEmpty) return false;
    if (step < 0) return offset > 0 || (!isGallery && cursor > 0);
    return hasNext || (!isGallery && cursor + 1 < rows.length);
  }

  void _move(int step) {
    if (!_canMove(step)) return;
    if (!isGallery && cursor + step >= 0 && cursor + step < rows.length) {
      setState(() => cursor += step);
      return;
    }
    offset += step * 12;
    cursor = !isGallery && step < 0 ? 11 : 0;
    _load();
  }

  Widget _tabs(bool wide) {
    final s = siteStrings(context);
    return ConnectedButtonGroup.singleSelect<String>(
      selected: mode,
      onChanged: _select,
      equalWidth: true,
      size: wide ? ConnectedButtonSize.m : ConnectedButtonSize.s,
      height: 48,
      style: ConnectedButtonStyle.filled,
      collapseLabelsOnOverflow: false,
      options: [
        for (final (value, icon, title) in [
          ('pending', Icons.compare_rounded, s.similarReview),
          ('library', Icons.collections_rounded, s.similarLibrary),
          ('resolved', Icons.history_rounded, s.similarDone),
        ])
          ConnectedButtonOption(
            key: ValueKey('similar-tab-$value'),
            value: value,
            enabled: !locked,
            icon: wide ? Icon(icon) : null,
            label: Text(title),
            tooltip: title,
          ),
      ],
    );
  }

  Widget _header(bool wide) {
    final s = siteStrings(context);
    final nav = Row(
      children: [
        Expanded(
          child: VenirePageHeader(
            padding: const EdgeInsets.symmetric(vertical: 8),
            title: members == null
                ? s.similarTitle
                : s.similarMembers(count: members!.length),
            backTooltip: MaterialLocalizations.of(context).backButtonTooltip,
            showBack: members != null || Navigator.canPop(context),
            onBack: members == null ? null : _returnToLibrary,
            subtitle: data.isEmpty || members != null
                ? null
                : s.similarCount(
                    count: data['indexed'] ?? 0,
                    pending: data['pending'] ?? 0,
                  ),
          ),
        ),
        if (wide && members == null) ...[
          SizedBox(width: 490, child: _tabs(true)),
          const SizedBox(width: 20),
        ],
        if (members == null)
          M3EIconButton(
            key: const ValueKey('similarity-sync'),
            tooltip: s.similarSync,
            icon: const Icon(Icons.sync_rounded),
            variant: M3EIconButtonVariant.tonal,
            onPressed: locked ? null : _scan,
          ),
      ],
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        nav,
        if (!wide && members == null) _tabs(false),
        const SizedBox(height: 8),
        SizedBox(
          height: 4,
          child: locked ? const LinearProgressIndicator() : null,
        ),
      ],
    );
  }

  Widget _pager({Map? pair}) {
    final l = MaterialLocalizations.of(context);
    final s = siteStrings(context);
    final position = pair == null
        ? '${offset ~/ 12 + 1}'
        : mode == 'pending'
        ? '${offset + cursor + 1} / ${data['pending']}'
        : '${offset + cursor + 1}';
    final controls = Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        M3EIconButton(
          tooltip: pair == null ? l.previousPageTooltip : s.similarPrevious,
          icon: const Icon(Icons.chevron_left_rounded),
          variant: M3EIconButtonVariant.standard,
          onPressed: _canMove(-1) ? () => _move(-1) : null,
        ),
        Text(position, style: Theme.of(context).textTheme.labelLarge),
        M3EIconButton(
          tooltip: pair == null ? l.nextPageTooltip : s.similarNext,
          icon: const Icon(Icons.chevron_right_rounded),
          variant: M3EIconButtonVariant.standard,
          onPressed: _canMove(1) ? () => _move(1) : null,
        ),
      ],
    );
    if (pair == null) return Center(child: controls);
    final theme = Theme.of(context);
    final status = mode == 'resolved'
        ? _labels[pair['decision']]
        : pair['distance'] == 0
        ? s.similarSameHash
        : s.similarCloseHash;
    return Row(
      children: [
        Icon(
          mode == 'resolved' ? Icons.task_alt_rounded : Icons.compare_rounded,
          color: theme.colorScheme.primary,
          size: 20,
        ),
        const SizedBox(width: 8),
        Expanded(
          child: Text(
            status ?? '',
            maxLines: 2,
            overflow: TextOverflow.ellipsis,
            style: theme.textTheme.titleSmall?.copyWith(
              color: theme.colorScheme.primary,
            ),
          ),
        ),
        controls,
      ],
    );
  }

  Widget _status() {
    final s = siteStrings(context);
    if (!scanning && !incomplete && scanned == 0) {
      return const SizedBox.shrink();
    }
    return Semantics(
      liveRegion: true,
      child: Row(
        children: [
          Expanded(
            child: Text(
              scanning
                  ? s.similarScan(count: scanned)
                  : incomplete
                  ? s.similarFailure
                  : s.similarComplete(count: scanned),
              style: Theme.of(context).textTheme.bodyMedium,
            ),
          ),
          if (incomplete && !scanning)
            M3EButton.text(
              onPressed: locked ? null : _scan,
              child: Text(s.similarRetry),
            ),
        ],
      ),
    );
  }

  Widget _empty() {
    final s = siteStrings(context);
    final start = data['indexed'] == 0 && members == null;
    final title = switch (mode) {
      'library' => s.similarNoLibrary,
      'resolved' => s.similarNoHistory,
      _ => s.similarEmpty,
    };
    return VenireEmptyState(
      icon: error
          ? Icons.error_outline_rounded
          : start
          ? Icons.photo_library_outlined
          : mode == 'pending'
          ? Icons.task_alt_rounded
          : Icons.collections_outlined,
      title: error
          ? (saveFailed ? s.similarSavingError : s.similarError)
          : start
          ? s.similarStart
          : title,
      action: error || (start && !scanning && !incomplete)
          ? M3EButton.filled(
              onPressed: locked
                  ? null
                  : error
                  ? () => _load()
                  : _scan,
              icon: const Icon(Icons.refresh_rounded),
              label: Text(error ? s.similarRetry : s.similarSync),
            )
          : null,
    );
  }

  @override
  Widget build(BuildContext context) {
    final inset = VenireWindowChromeScope.maybeOf(context)?.topInset ?? 0;
    return PopScope<void>(
      canPop: members == null,
      onPopInvokedWithResult: (didPop, _) {
        if (didPop) {
          _leaving = true;
        } else if (members != null) {
          _returnToLibrary();
        }
      },
      child: VenireExpressiveThemeBridge(
        child: Scaffold(
          body: CallbackShortcuts(
            bindings: {
              const SingleActivator(LogicalKeyboardKey.arrowLeft): () =>
                  _move(-1),
              const SingleActivator(LogicalKeyboardKey.arrowRight): () =>
                  _move(1),
              const SingleActivator(LogicalKeyboardKey.digit1): () =>
                  _select('pending'),
              const SingleActivator(LogicalKeyboardKey.digit2): () =>
                  _select('library'),
              const SingleActivator(LogicalKeyboardKey.digit3): () =>
                  _select('resolved'),
            },
            child: Focus(
              autofocus: true,
              child: Column(
                children: [
                  if (inset > 0) VenireTrafficLightsSpacer(height: inset),
                  Expanded(
                    child: SafeArea(
                      top: inset == 0,
                      child: Center(
                        child: ConstrainedBox(
                          constraints: const BoxConstraints(maxWidth: 1184),
                          child: LayoutBuilder(
                            builder: (context, box) {
                              final wide = box.maxWidth >= 920;
                              final pad = box.maxWidth >= 640 ? 24.0 : 12.0;
                              return Padding(
                                padding: EdgeInsets.symmetric(horizontal: pad),
                                child: Column(
                                  children: [
                                    _header(wide),
                                    Expanded(
                                      child: LayoutBuilder(
                                        builder: (context, area) {
                                          return ListView(
                                            key: PageStorageKey((
                                              mode,
                                              members != null,
                                              offset,
                                              isGallery ? 0 : cursor,
                                            )),
                                            padding: const EdgeInsets.only(
                                              bottom: 20,
                                            ),
                                            children: [
                                              _status(),
                                              if (!busy)
                                                if (error || rows.isEmpty)
                                                  Padding(
                                                    padding: EdgeInsets.only(
                                                      top: area.maxHeight * .14,
                                                    ),
                                                    child: _empty(),
                                                  )
                                                else if (isGallery)
                                                  ..._gallery(area.maxWidth)
                                                else
                                                  ..._compare(
                                                    Map<String, Object?>.from(
                                                      rows[cursor] as Map,
                                                    ),
                                                    area,
                                                  ),
                                            ],
                                          );
                                        },
                                      ),
                                    ),
                                  ],
                                ),
                              );
                            },
                          ),
                        ),
                      ),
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

  Map<String, String> get _labels {
    final s = siteStrings(context);
    return {
      'group': s.similarGroup,
      'both': s.similarBoth,
      'left': s.similarLeft,
      'right': s.similarRight,
      'unrelated': s.similarUnrelated,
      'pending': s.similarUndo,
    };
  }

  Widget _picture(Map row, double height) {
    final s = siteStrings(context);
    final title = (row['title'] as String?)?.trim() ?? '';
    final source = "${row['source']} #${row['work']}";
    final page = s.similarPage(number: (row['page'] as int) + 1);
    final label = '$source · $page';
    final theme = Theme.of(context);
    final image = Image.memory(
      base64Decode(row['image'] as String),
      fit: BoxFit.contain,
      semanticLabel: label,
      errorBuilder: (_, _, _) => const Icon(Icons.broken_image_outlined),
    );
    void zoom() {
      showVenireOverlay<void>(
        context: context,
        builder: (_) => Dialog(
          clipBehavior: Clip.antiAlias,
          insetPadding: const EdgeInsets.all(16),
          child: Column(
            children: [
              Row(
                children: [
                  const SizedBox(width: 20),
                  Expanded(
                    child: Text(
                      label,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                    ),
                  ),
                  const CloseButton(),
                ],
              ),
              Expanded(
                child: InteractiveViewer(
                  maxScale: 6,
                  child: SizedBox.expand(child: image),
                ),
              ),
            ],
          ),
        ),
      );
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Tooltip(
          message: s.similarZoom(label: label),
          child: M3ECard(
            variant: M3ECardVariant.filled,
            padding: EdgeInsets.zero,
            color: theme.colorScheme.surfaceContainerHigh,
            onPressed: zoom,
            child: SizedBox(
              height: height,
              width: double.infinity,
              child: image,
            ),
          ),
        ),
        const SizedBox(height: 8),
        Row(
          children: [
            Expanded(
              child: Text(
                title.isEmpty ? source : title,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: theme.textTheme.titleSmall,
              ),
            ),
            const SizedBox(width: 4),
            M3EIconButton(
              icon: const Icon(Icons.zoom_in_rounded),
              variant: M3EIconButtonVariant.standard,
              tooltip: s.similarZoom(label: label),
              onPressed: zoom,
            ),
          ],
        ),
        Text(
          title.isEmpty ? page : label,
          maxLines: 2,
          overflow: TextOverflow.ellipsis,
          style: theme.textTheme.bodySmall?.copyWith(
            color: theme.colorScheme.onSurfaceVariant,
          ),
        ),
      ],
    );
  }

  List<Widget> _gallery(double width) {
    final columns = (width / 216).floor().clamp(2, 5);
    const gap = 12.0;
    final tile = (width - gap * (columns - 1)) / columns;
    return [
      const SizedBox(height: 8),
      Wrap(
        spacing: gap,
        runSpacing: 22,
        children: [
          for (final row in rows)
            SizedBox(
              width: tile,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  _picture(row as Map, tile),
                  if (row['members'] case final List ids) ...[
                    const SizedBox(height: 8),
                    M3EButton.tonal(
                      label: Text(
                        siteStrings(context).similarMembers(count: ids.length),
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                      ),
                      icon: tile >= 188
                          ? const Icon(Icons.collections_outlined)
                          : null,
                      onPressed: locked
                          ? null
                          : () {
                              libraryOffset = offset;
                              members = ids;
                              offset = 0;
                              _load();
                            },
                    ),
                  ],
                ],
              ),
            ),
        ],
      ),
      if (offset > 0 || hasNext) ...[const SizedBox(height: 12), _pager()],
    ];
  }

  List<Widget> _compare(SimilarityRow pair, BoxConstraints area) {
    final s = siteStrings(context);
    final narrow = area.maxWidth < 550;
    final pending = mode == 'pending';
    final reserved = (narrow ? 292.0 : 260.0) + (pending ? 56.0 : 0.0);
    final height = (area.maxHeight - reserved).clamp(
      150.0,
      area.maxWidth * .72 < 150 ? 150.0 : area.maxWidth * .72,
    );
    final gap = narrow ? 8.0 : 16.0;
    Key key(String action) =>
        ValueKey("similar-$action-${pair['a']}-${pair['b']}");
    VoidCallback? act(String decision) =>
        locked ? null : () => _load(pair: pair, decision: decision);
    final theme = Theme.of(context);
    return [
      _pager(pair: pair),
      const SizedBox(height: 4),
      Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Expanded(child: _picture(pair['left'] as Map, height)),
          SizedBox(width: gap),
          Expanded(child: _picture(pair['right'] as Map, height)),
        ],
      ),
      const SizedBox(height: 8),
      if (pending) ...[
        Row(
          children: [
            for (final side in ['left', 'right']) ...[
              if (side == 'right') SizedBox(width: gap),
              Expanded(
                child: Center(
                  child: ConstrainedBox(
                    constraints: const BoxConstraints(maxWidth: 218),
                    child: SizedBox(
                      width: double.infinity,
                      child: M3EButton.outlined(
                        key: key(side),
                        onPressed: act(side),
                        label: Text(_labels[side]!),
                        icon: narrow
                            ? null
                            : Icon(
                                side == 'left'
                                    ? Icons.arrow_back_rounded
                                    : Icons.arrow_forward_rounded,
                              ),
                      ),
                    ),
                  ),
                ),
              ),
            ],
          ],
        ),
        const SizedBox(height: 16),
        Wrap(
          alignment: WrapAlignment.center,
          crossAxisAlignment: WrapCrossAlignment.center,
          spacing: 8,
          runSpacing: 4,
          children: [
            M3EButton.filled(
              key: key('group'),
              size: narrow ? M3EButtonSize.sm : M3EButtonSize.md,
              onPressed: act('group'),
              icon: const Icon(Icons.collections_rounded),
              label: Text(s.similarGroup),
            ),
            M3EButton.tonal(
              key: key('both'),
              size: narrow ? M3EButtonSize.sm : M3EButtonSize.md,
              onPressed: act('both'),
              icon: const Icon(Icons.done_all_rounded),
              label: Text(s.similarBoth),
            ),
            M3EButton.text(
              key: key('unrelated'),
              onPressed: act('unrelated'),
              child: Text(s.similarUnrelated),
            ),
          ],
        ),
      ] else
        Center(
          child: M3EButton.tonal(
            key: key('pending'),
            onPressed: act('pending'),
            icon: const Icon(Icons.undo_rounded),
            label: Text(s.similarUndo),
          ),
        ),
      const SizedBox(height: 8),
      Text(
        s.similarLocal,
        textAlign: TextAlign.center,
        style: theme.textTheme.bodySmall?.copyWith(
          color: theme.colorScheme.onSurfaceVariant,
        ),
      ),
    ];
  }
}
