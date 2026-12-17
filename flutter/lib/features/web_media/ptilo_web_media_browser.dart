import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'ptilo_web_media_models.dart';

/// UI boundary for an embedded browser supplied by Otoban or a test adapter.
abstract interface class PtiloWebMediaBrowserLauncher {
  Widget buildBrowser({
    required Uri initialUrl,
    required ValueChanged<PtiloWebMediaScanResult> onMediaSelected,
    Widget? toolbarTrailing,
  });
}

/// Explicit fallback while the Otoban package is not available to this app.
final class PtiloUnavailableWebMediaBrowserLauncher
    implements PtiloWebMediaBrowserLauncher {
  const PtiloUnavailableWebMediaBrowserLauncher();

  @override
  Widget buildBrowser({
    required Uri initialUrl,
    required ValueChanged<PtiloWebMediaScanResult> onMediaSelected,
    Widget? toolbarTrailing,
  }) => const _BrowserUnavailableState();
}

class PtiloWebMediaBrowserPage extends StatelessWidget {
  const PtiloWebMediaBrowserPage({
    super.key,
    required this.initialUrl,
    required this.launcher,
    required this.onMediaSelected,
  });

  final Uri initialUrl;
  final PtiloWebMediaBrowserLauncher launcher;
  final ValueChanged<PtiloWebMediaScanResult> onMediaSelected;

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: Text(context.t.ptilo.web_media_browser_title)),
    body: launcher.buildBrowser(
      initialUrl: initialUrl,
      onMediaSelected: onMediaSelected,
    ),
  );
}

class _BrowserUnavailableState extends StatelessWidget {
  const _BrowserUnavailableState();

  @override
  Widget build(BuildContext context) => Center(
    child: Padding(
      padding: const EdgeInsets.all(24),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(
            Icons.language_outlined,
            size: 40,
            color: Theme.of(context).colorScheme.primary,
          ),
          const SizedBox(height: 16),
          Text(
            context.t.ptilo.web_media_browser_unavailable,
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.titleMedium,
          ),
          const SizedBox(height: 8),
          Text(
            context.t.ptilo.web_media_browser_unavailable_detail,
            textAlign: TextAlign.center,
            style: Theme.of(context).textTheme.bodyMedium,
          ),
        ],
      ),
    ),
  );
}
