import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import '../../../core/ptilo_async_image.dart';
import '../../../core/ptilo_x_client.dart';

/// Reusable media grid/tile gallery for X posts (photos, videos, GIFs).
/// Supports both structured `post['media']` and fallback `post['mediaUrls']`.
class XPostMediaGallery extends StatelessWidget {
  const XPostMediaGallery({
    super.key,
    required this.post,
    required this.mediaEntries,
    this.coreClient,
    this.onTapMedia,
  });

  final PtiloXPayload post;
  final List<Map<Object?, Object?>> mediaEntries;
  final PtiloCoreClient? coreClient;
  final ValueChanged<int>? onTapMedia;

  static List<Map<Object?, Object?>> extractMediaEntries(PtiloXPayload post) {
    final rawMedia = post['media'];
    if (rawMedia is List) {
      final entries = rawMedia
          .whereType<Map>()
          .where((m) {
            final preview =
                (m['previewUrl'] ?? m['url'] ?? '').toString().trim();
            final playback = m['playbackUrl']?.toString().trim() ?? '';
            return preview.isNotEmpty || playback.isNotEmpty;
          })
          .toList(growable: false);
      if (entries.isNotEmpty) return entries;
    }
    final urls = post['mediaUrls'];
    if (urls is List) {
      return [
        for (final url in urls.whereType<String>())
          if (url.trim().isNotEmpty)
            <String, Object?>{'kind': 'photo', 'previewUrl': url.trim()},
      ];
    }
    return const [];
  }

  static Widget? maybeBuild({
    required PtiloXPayload post,
    PtiloCoreClient? coreClient,
    ValueChanged<int>? onTapMedia,
  }) {
    final entries = extractMediaEntries(post);
    if (entries.isEmpty) return null;
    return XPostMediaGallery(
      post: post,
      mediaEntries: entries,
      coreClient: coreClient,
      onTapMedia: onTapMedia,
    );
  }

  @override
  Widget build(BuildContext context) {
    if (mediaEntries.isEmpty) return const SizedBox.shrink();
    if (mediaEntries.length == 1) {
      final entry = mediaEntries.first;
      final ratio = switch ((entry['width'], entry['height'])) {
        (num w, num h) when w > 0 && h > 0 =>
          (w / h).clamp(0.65, 1.8).toDouble(),
        _ => 1.5,
      };
      return ConstrainedBox(
        constraints: const BoxConstraints(maxHeight: 420),
        child: AspectRatio(
          aspectRatio: ratio,
          child: _buildTile(context, entry, 0),
        ),
      );
    }
    if (mediaEntries.length == 2) {
      return Row(
        children: [
          Expanded(
            child: AspectRatio(
              aspectRatio: 0.9,
              child: _buildTile(context, mediaEntries[0], 0),
            ),
          ),
          const SizedBox(width: 6),
          Expanded(
            child: AspectRatio(
              aspectRatio: 0.9,
              child: _buildTile(context, mediaEntries[1], 1),
            ),
          ),
        ],
      );
    }
    if (mediaEntries.length == 3) {
      return SizedBox(
        height: 260,
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Expanded(child: _buildTile(context, mediaEntries[0], 0)),
            const SizedBox(width: 6),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Expanded(child: _buildTile(context, mediaEntries[1], 1)),
                  const SizedBox(height: 6),
                  Expanded(child: _buildTile(context, mediaEntries[2], 2)),
                ],
              ),
            ),
          ],
        ),
      );
    }
    final extraCount = mediaEntries.length - 4;
    return Column(
      children: [
        Row(
          children: [
            Expanded(
              child: AspectRatio(
                aspectRatio: 1.25,
                child: _buildTile(context, mediaEntries[0], 0),
              ),
            ),
            const SizedBox(width: 6),
            Expanded(
              child: AspectRatio(
                aspectRatio: 1.25,
                child: _buildTile(context, mediaEntries[1], 1),
              ),
            ),
          ],
        ),
        const SizedBox(height: 6),
        Row(
          children: [
            Expanded(
              child: AspectRatio(
                aspectRatio: 1.25,
                child: _buildTile(context, mediaEntries[2], 2),
              ),
            ),
            const SizedBox(width: 6),
            Expanded(
              child: AspectRatio(
                aspectRatio: 1.25,
                child: _buildTile(
                  context,
                  mediaEntries[3],
                  3,
                  extraCount: extraCount,
                ),
              ),
            ),
          ],
        ),
      ],
    );
  }

  Widget _buildTile(
    BuildContext context,
    Map<Object?, Object?> media,
    int index, {
    int extraCount = 0,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final kind =
        (media['kind'] ?? media['type'] ?? 'photo').toString().toLowerCase();
    final previewUrl =
        (media['previewUrl'] ?? media['url'] ?? '').toString().trim();
    final playbackUrl = media['playbackUrl']?.toString().trim() ?? '';
    final imageUrl = previewUrl.isNotEmpty ? previewUrl : playbackUrl;
    final postId = post['id']?.toString() ?? 'post';
    final isVideo = kind == 'video' || kind == 'animated_gif';
    final durationMs = (media['durationMs'] as num?)?.toInt();
    final badgeLabel = kind == 'animated_gif'
        ? 'GIF'
        : (kind == 'video' && durationMs != null && durationMs > 0
              ? _fmtDuration(durationMs)
              : null);

    final tile = ClipRSuperellipse(
      borderRadius: BorderRadius.circular(12),
      child: Stack(
        fit: StackFit.expand,
        children: [
          if (imageUrl.isNotEmpty)
            PtiloAsyncImage(
              key: ValueKey('x_post_media_${postId}_$index'),
              url: imageUrl,
              client: coreClient,
              isThumbnail: true,
              fit: BoxFit.cover,
              fallbackTopColor: scheme.surfaceContainerHighest,
              fallbackBottomColor: scheme.surfaceContainer,
              fallbackIcon: Icons.image_not_supported_outlined,
            )
          else
            ColoredBox(
              color: scheme.surfaceContainerHighest,
              child: const Center(
                child: GlyphIcon(AppGlyphs.brokenImage, size: 28),
              ),
            ),
          if (isVideo)
            Center(
              child: GlyphIcon(
                AppGlyphs.playCircle,
                fill: 1.0,
                size: 44,
                color: Colors.white.withValues(alpha: 0.92),
              ),
            ),
          if (badgeLabel != null)
            Positioned(
              left: 8,
              bottom: 8,
              child: DecoratedBox(
                decoration: BoxDecoration(
                  color: Colors.black.withValues(alpha: 0.65),
                  borderRadius: BorderRadius.circular(6),
                ),
                child: Padding(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 6,
                    vertical: 2,
                  ),
                  child: Text(
                    badgeLabel,
                    style: const TextStyle(
                      color: Colors.white,
                      fontSize: 11,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
              ),
            ),
          if (extraCount > 0)
            ColoredBox(
              color: Colors.black.withValues(alpha: 0.45),
              child: Center(
                child: Text(
                  '+$extraCount',
                  style: const TextStyle(
                    color: Colors.white,
                    fontSize: 22,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
            ),
        ],
      ),
    );

    if (onTapMedia == null) return tile;
    return GestureDetector(onTap: () => onTapMedia!(index), child: tile);
  }

  static String _fmtDuration(int ms) {
    final totalSec = (ms / 1000).round();
    final mins = totalSec ~/ 60;
    final secs = totalSec % 60;
    return '$mins:${secs.toString().padLeft(2, '0')}';
  }
}
