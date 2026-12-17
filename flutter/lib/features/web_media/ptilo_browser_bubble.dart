import 'dart:async';

import 'package:flutter/material.dart';
import 'package:venire_browser/venire_browser.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import '../../workspace/ptilo_special_panel_bubble_actions.dart';
import '../../workspace/ptilo_workspace_controller.dart';
import 'ptilo_web_media_browser.dart';
import 'ptilo_web_media_models.dart';
import 'ptilo_web_media_selection.dart';
import 'ptilo_web_media_work_mapper.dart';

const ptiloBrowserWorkspaceKind = 'web_browser';

// A controller belongs to a single workspace. Never put a search query, URL or
// a browser callback in persisted WorkspaceBubbleItem metadata.
typedef _Launch = ({Uri? url, PtiloWebMediaBrowserLauncher? launcher});
final _launches = Expando<Map<String, _Launch>>();
int _sequence = 0;

void openPtiloBrowserBubble(
  BuildContext context,
  WorkspaceBubbleController bubbles, {
  Uri? initialUrl,
  PtiloWebMediaBrowserLauncher? launcher,
}) {
  if (initialUrl != null &&
      (!{'http', 'https'}.contains(initialUrl.scheme) ||
          initialUrl.host.isEmpty ||
          initialUrl.userInfo.isNotEmpty)) {
    return;
  }
  FocusScope.of(context).unfocus();
  if (initialUrl == null) {
    for (final item in bubbles.workspaces) {
      if (item.customKind == ptiloBrowserWorkspaceKind) {
        bubbles.selectWorkspace(item.workspaceId, collapseBar: true);
        return;
      }
    }
  }
  final launches = _launches[bubbles] ??= {};
  final id = 'browser:${DateTime.now().microsecondsSinceEpoch}:${++_sequence}';
  launches[id] = (url: initialUrl, launcher: launcher);
  void forgetClosed() {
    if (bubbles.workspaces.any((item) => item.workspaceId == id)) return;
    launches.remove(id);
    bubbles.removeListener(forgetClosed);
  }

  bubbles.addListener(forgetClosed);
  bubbles.openCustomWorkspace(
    workspaceId: id,
    customKind: ptiloBrowserWorkspaceKind,
    displayTitle: browserLabel(context),
    preferredWindowMode: WorkspaceWindowMode.floating,
  );
  forgetClosed();
}

PtiloWebMediaScanResult ptiloBrowserSelection(OtobanMediaCollection selection) {
  try {
    return PtiloWebMediaScanResult(
      pageUrl: selection.pageUri.toString(),
      pageTitle: selection.pageTitle,
      items: [
        for (final item in selection.items)
          PtiloWebMediaItem(
            url: item.uri.toString(),
            pageUrl: item.pageUri.toString(),
            pageTitle: item.pageTitle,
            posterUrl: item.poster?.toString(),
            mimeType: item.mimeType,
            referer: (item.referer ?? selection.referer)?.toString(),
            headers: item.headers,
            kind: switch (item.type) {
              OtobanMediaType.video => PtiloWebMediaKind.video,
              OtobanMediaType.image =>
                item.mimeType?.toLowerCase() == 'image/gif' ||
                        item.uri.path.toLowerCase().endsWith('.gif')
                    ? PtiloWebMediaKind.animatedImage
                    : PtiloWebMediaKind.image,
            },
          ),
      ],
    );
  } finally {
    selection.release();
  }
}

class PtiloBrowserBubble extends StatefulWidget {
  const PtiloBrowserBubble({
    super.key,
    required this.controller,
    required this.workspaceId,
  });

  final PtiloWorkspaceController controller;
  final String workspaceId;

  @override
  State<PtiloBrowserBubble> createState() => _PtiloBrowserBubbleState();
}

class _PtiloBrowserBubbleState extends State<PtiloBrowserBubble> {
  bool _sending = false;

  bool get _active {
    if (!mounted) return false;
    final bubbles = widget.controller.bubbles;
    return bubbles.isWorkspaceFocused &&
        bubbles.activeWorkspace?.workspaceId == widget.workspaceId;
  }

  void _close() {
    if (_active) widget.controller.bubbles.dismissWorkspace(widget.workspaceId);
  }

  Future<void> _select(PtiloWebMediaScanResult selection) async {
    if (!_active || _sending) {
      selection.releaseSourceHeaders();
      return;
    }
    _sending = true;
    try {
      final work = await presentPtiloWebMediaSelection(context, selection);
      if (work == null) return;
      try {
        if (_active) {
          widget.controller.openBubbleDetail(widget.workspaceId, work.artwork);
        }
      } finally {
        if (!mounted ||
            widget.controller.bubbleDetail(
                  widget.workspaceId,
                  work.artwork.id,
                ) ==
                null) {
          PtiloWebMediaWorkRegistry.instance.release(work.artwork);
        }
      }
    } finally {
      _sending = false;
    }
  }

  @override
  Widget build(BuildContext context) {
    final bubbles = widget.controller.bubbles;
    final launch = _launches[bubbles]?[widget.workspaceId];
    final floating = bubbles.windowMode == WorkspaceWindowMode.floating;
    return Scaffold(
      body: LayoutBuilder(
        builder: (context, constraints) {
          final showFullscreenActions = !floating;
          final compactFullscreen =
              showFullscreenActions && constraints.maxWidth < 600;
          final bubbleActions = showFullscreenActions
              ? PtiloSpecialPanelBubbleActions(
                  onToggleFloating: bubbles.toggleFloatingMode,
                  onMinimizeBubble: bubbles.collapseToFeed,
                  onCloseBubble: _close,
                  buttonSize: 36,
                )
              : null;
          final browser =
              launch?.launcher?.buildBrowser(
                initialUrl: launch.url ?? Uri.parse('about:blank'),
                onMediaSelected: _select,
                toolbarTrailing: compactFullscreen ? null : bubbleActions,
              ) ??
              VenireBrowser(
                initialUrl: launch?.url,
                onRequestExitBrowser: _close,
                toolbarTrailing: compactFullscreen ? null : bubbleActions,
                onSendToReader: (selection) =>
                    unawaited(_select(ptiloBrowserSelection(selection))),
              );
          if (!compactFullscreen || bubbleActions == null) {
            return browser;
          }
          return Stack(
            children: [
              browser,
              Positioned(
                top: 8,
                right: 8,
                child: SafeArea(
                  child: KeyedSubtree(
                    key: const ValueKey<String>(
                      'ptilo_browser_compact_fullscreen_actions',
                    ),
                    child: bubbleActions,
                  ),
                ),
              ),
            ],
          );
        },
      ),
    );
  }
}
