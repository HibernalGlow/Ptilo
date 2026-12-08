import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 复刻 CMP `PtiloResumeProgressBanner.kt`：
/// 直连 Rust `feed_progress.get` / `feed_progress.save` / `feed_progress.delete`，
/// 在关注动态/推荐页顶部展示「继续上次浏览位置」可关闭横幅。
class PtiloResumeProgressBanner extends StatefulWidget {
  const PtiloResumeProgressBanner({
    super.key,
    required this.controller,
    required this.streamKey,
    required this.onResumeWorkId,
  });

  final PtiloWorkspaceController controller;
  final String streamKey;
  final ValueChanged<String> onResumeWorkId;

  @override
  State<PtiloResumeProgressBanner> createState() =>
      _PtiloResumeProgressBannerState();
}

class _PtiloResumeProgressBannerState extends State<PtiloResumeProgressBanner> {
  String? _savedWorkId;
  String? _savedTitle;
  bool _dismissed = false;

  @override
  void initState() {
    super.initState();
    _loadCheckpoint();
  }

  Future<void> _loadCheckpoint() async {
    final c = widget.controller;
    if (!c.isLiveBackend) return;
    try {
      final resp = await c.client.transport.invoke('feed_progress.get', {
        'accountId': c.activeAccountId,
        'streamKey': widget.streamKey,
      });
      final data = resp.result is Map
          ? ((resp.result as Map)['data'] ?? resp.result)
          : null;
      if (data is Map && mounted) {
        final payload = data['payload'] ?? data['checkpoint'] ?? data;
        if (payload is Map) {
          final wid = payload['workId']?.toString().trim();
          final title = payload['title']?.toString().trim();
          if (wid != null && wid.isNotEmpty) {
            setState(() {
              _savedWorkId = wid;
              _savedTitle = (title != null && title.isNotEmpty)
                  ? title
                  : '作品 #$wid';
            });
          }
        }
      }
    } catch (_) {}
  }

  Future<void> _clearCheckpoint() async {
    setState(() => _dismissed = true);
    final c = widget.controller;
    if (!c.isLiveBackend) return;
    try {
      await c.client.transport.invoke('feed_progress.delete', {
        'accountId': c.activeAccountId,
        'streamKey': widget.streamKey,
      });
    } catch (_) {}
  }

  @override
  Widget build(BuildContext context) {
    if (_dismissed || _savedWorkId == null) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    return Padding(
      padding: const EdgeInsets.only(top: 8),
      child: M3ECard(
        key: ValueKey('ptilo_resume_progress_${widget.streamKey}'),
        variant: M3ECardVariant.filled,
        color: scheme.secondaryContainer.withValues(alpha: 0.72),
        borderRadius: BorderRadius.circular(18),
        elevation: 0,
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
        child: Row(
          children: [
            Icon(
              Icons.history_rounded,
              size: 18,
              color: scheme.onSecondaryContainer,
            ),
            const SizedBox(width: 8),
            Expanded(
              child: Text(
                '上次浏览到：${_savedTitle ?? _savedWorkId}',
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: Theme.of(context).textTheme.labelLarge?.copyWith(
                  color: scheme.onSecondaryContainer,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
            FilledButton.tonal(
              onPressed: () {
                final wid = _savedWorkId!;
                setState(() => _dismissed = true);
                widget.onResumeWorkId(wid);
              },
              style: FilledButton.styleFrom(
                visualDensity: VisualDensity.compact,
                shape: const StadiumBorder(),
              ),
              child: const Text('继续浏览'),
            ),
            IconButton(
              tooltip: '清除进度锚点',
              visualDensity: VisualDensity.compact,
              onPressed: _clearCheckpoint,
              icon: const Icon(Icons.close_rounded, size: 17),
            ),
          ],
        ),
      ),
    );
  }
}
