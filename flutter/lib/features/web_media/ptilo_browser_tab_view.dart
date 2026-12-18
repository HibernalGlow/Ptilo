import 'dart:async';

import 'package:flutter/material.dart';
import 'package:venire_browser/venire_browser.dart';

import '../../workspace/ptilo_workspace_controller.dart';
import 'ptilo_browser_bubble.dart';
import 'ptilo_web_media_models.dart';
import 'ptilo_web_media_selection.dart';
import 'ptilo_web_media_work_mapper.dart';

/// Lazily mounted browser tab for Ptilo's sidebar/dock navigation.
///
/// Avoids creating a WebView until the user first visits the Browser tab,
/// then retains the browser state across tab switches.
class PtiloBrowserTabView extends StatefulWidget {
  const PtiloBrowserTabView({
    super.key,
    required this.active,
    required this.onOpenArtwork,
    this.onExitBrowser,
    this.initialUrl,
    this.webViewBuilder,
  });

  final bool active;
  final ValueChanged<PtiloArtworkItem> onOpenArtwork;
  final VoidCallback? onExitBrowser;
  final Uri? initialUrl;
  final OtobanTabWebViewBuilder? webViewBuilder;

  @override
  State<PtiloBrowserTabView> createState() => _PtiloBrowserTabViewState();
}

class _PtiloBrowserTabViewState extends State<PtiloBrowserTabView> {
  bool _mounted = false;
  bool _sending = false;

  @override
  void initState() {
    super.initState();
    if (widget.active) _mounted = true;
  }

  @override
  void didUpdateWidget(covariant PtiloBrowserTabView oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.active && !_mounted) {
      _mounted = true;
    }
  }

  Future<void> _select(PtiloWebMediaScanResult selection) async {
    if (!mounted || !widget.active || _sending) {
      selection.releaseSourceHeaders();
      return;
    }
    _sending = true;
    try {
      final work = await presentPtiloWebMediaSelection(context, selection);
      if (work == null) return;
      var opened = false;
      try {
        if (mounted && widget.active) {
          widget.onOpenArtwork(work.artwork);
          opened = true;
        }
      } finally {
        if (!opened) {
          PtiloWebMediaWorkRegistry.instance.release(work.artwork);
        }
      }
    } finally {
      _sending = false;
    }
  }

  @override
  Widget build(BuildContext context) {
    if (!_mounted) return const SizedBox.shrink();
    return VenireBrowser(
      initialUrl: widget.initialUrl,
      onRequestExitBrowser: widget.onExitBrowser,
      webViewBuilder: widget.webViewBuilder,
      onSendToReader: (selection) =>
          unawaited(_select(ptiloBrowserSelection(selection))),
    );
  }
}
