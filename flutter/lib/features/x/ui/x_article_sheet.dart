import 'package:flutter/material.dart';

import '../../../core/ptilo_x_client.dart';

/// Mirrors Flare's X Article reader + `ArticleCommentsRemoteMediator.kt`.
class XArticleReaderSheet extends StatefulWidget {
  const XArticleReaderSheet({
    super.key,
    required this.client,
    required this.postId,
    this.initialTitle,
    this.initialPreview,
  });

  final PtiloXClient client;
  final String postId;
  final String? initialTitle;
  final String? initialPreview;

  @override
  State<XArticleReaderSheet> createState() => _XArticleReaderSheetState();
}

class _XArticleReaderSheetState extends State<XArticleReaderSheet> {
  PtiloXPayload? _article;
  List<PtiloXPayload> _comments = const [];
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final article = await widget.client.articleDetail(widget.postId);
      List<PtiloXPayload> comments = const [];
      try {
        final detail = await widget.client.postDetail(widget.postId);
        comments = (detail['replies'] as List? ?? const [])
            .whereType<Map>()
            .map((m) => Map<String, Object?>.from(m))
            .toList(growable: false);
      } catch (_) {}
      if (!mounted) return;
      setState(() {
        _article = article;
        _comments = comments;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.toString();
        _loading = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final title =
        _article?['title']?.toString() ?? widget.initialTitle ?? 'X 长文章';
    final body =
        _article?['bodyMarkdown']?.toString() ??
        _article?['previewText']?.toString() ??
        widget.initialPreview ??
        '';
    return Scaffold(
      appBar: AppBar(title: Text(title)),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _error != null && body.isEmpty
          ? Center(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(_error!, style: tt.bodyMedium),
                  const SizedBox(height: 12),
                  FilledButton.tonal(
                    onPressed: _load,
                    child: const Text('重试'),
                  ),
                ],
              ),
            )
          : ListView(
              padding: const EdgeInsets.all(16),
              children: [
                Text(title, style: tt.headlineSmall),
                const SizedBox(height: 12),
                SelectableText(body, style: tt.bodyLarge),
                if (_comments.isNotEmpty) ...[
                  const SizedBox(height: 24),
                  Text(
                    '文章评论 (${_comments.length})',
                    style: tt.titleMedium,
                  ),
                  const SizedBox(height: 8),
                  for (final c in _comments) ...[
                    Material(
                      color: scheme.surfaceContainerLow,
                      shape: RoundedSuperellipseBorder(
                        borderRadius: BorderRadius.circular(12),
                      ),
                      child: Padding(
                        padding: const EdgeInsets.all(12),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              c['authorName']?.toString() ??
                                  '@${c['authorHandle'] ?? ''}',
                              style: tt.labelLarge,
                            ),
                            const SizedBox(height: 4),
                            Text(
                              c['text']?.toString() ?? '',
                              style: tt.bodyMedium,
                            ),
                          ],
                        ),
                      ),
                    ),
                    const SizedBox(height: 8),
                  ],
                ],
              ],
            ),
    );
  }
}
