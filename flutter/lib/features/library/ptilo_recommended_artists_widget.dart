import 'dart:convert';

import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_board/venire_widget_board.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 动态页「推荐画师」空间小组件（支持 ADR-0027 无边框 / 透明 / 色调 / 异形容器与 Layer 3 外观自定义）。
///
/// - 首次进入自动拉取推荐画师列表，横向展示画师头像、昵称与最多 3 张代表作缩略图；
/// - 默认无边框轻眉标，直接融入动态画布，右上角与右键均可唤出外观检查器自定义样式。
class PtiloRecommendedArtistsWidget extends StatefulWidget {
  const PtiloRecommendedArtistsWidget({
    super.key,
    required this.controller,
    required this.onOpenDetail,
    required this.onOpenArtist,
    this.settingsStore,
    this.onOpenFullView,
  });

  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final void Function(String artistId, String artistName) onOpenArtist;
  final PtiloSettingsStore? settingsStore;
  final VoidCallback? onOpenFullView;

  @override
  State<PtiloRecommendedArtistsWidget> createState() =>
      _PtiloRecommendedArtistsWidgetState();
}

class _PtiloRecommendedArtistsWidgetState
    extends State<PtiloRecommendedArtistsWidget> {
  static const String _styleSettingKey =
      'following.recommendedArtistsWidgetStyle';
  static const VenireWidgetPlacement _defaultPlacement = VenireWidgetPlacement(
    id: 'following_recommended_artists',
    span: WidgetSpan.full4x1,
    surfaceStyle: WidgetSurfaceStyle.borderless,
    chromeMode: WidgetChromeMode.minimal,
  );

  bool _autoLoaded = false;
  VenireWidgetPlacement _placement = _defaultPlacement;

  @override
  void initState() {
    super.initState();
    _loadSavedStyle();
    WidgetsBinding.instance.addPostFrameCallback((_) => _maybeAutoLoad());
  }

  void _loadSavedStyle() {
    final raw = widget.settingsStore?.stringValue(_styleSettingKey, '') ?? '';
    if (raw.trim().isEmpty) return;
    try {
      final decoded = jsonDecode(raw);
      if (decoded is Map) {
        _placement = VenireWidgetPlacement.fromJson(
          decoded.cast<String, Object?>(),
        );
      }
    } catch (_) {}
  }

  void _saveStyle(VenireWidgetPlacement next) {
    setState(() => _placement = next);
    widget.settingsStore?.setValue(_styleSettingKey, jsonEncode(next.toJson()));
  }

  void _openInspector() {
    showVenireWidgetInspector(
      context,
      title: context.t.ptilo.recommend_artists,
      placement: _placement,
      availableSpans: const <WidgetSpan>[],
      onChanged: _saveStyle,
    );
  }

  void _maybeAutoLoad() {
    if (!mounted || _autoLoaded) return;
    final c = widget.controller;
    if (!c.isLiveBackend) return;
    final feed = c.recommendHistory.feed(PtiloRecommendationType.artist);
    if (feed.items.isEmpty && !feed.loading) {
      _autoLoaded = true;
      c.loadAuxiliaryRecommendations(PtiloRecommendationType.artist);
    }
  }

  @override
  Widget build(BuildContext context) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final texts = context.t.ptilo;

    return ListenableBuilder(
      listenable: c,
      builder: (context, _) {
        final feed = c.recommendHistory.feed(PtiloRecommendationType.artist);
        final artists = feed.items;
        return VenireWidgetCardShell(
          cardKey: const ValueKey('following_widget_recommended_artists'),
          icon: Icons.people_outline_rounded,
          title: texts.recommend_artists,
          subtitle: artists.isNotEmpty
              ? '${artists.length} 位推荐创作者 · 点击头像或代表作直达'
              : '为你发现风格相近的新画师',
          badgeText: artists.isNotEmpty ? '${artists.length}' : null,
          accentRole: WidgetAccentRole.secondary,
          surfaceStyle: _placement.surfaceStyle,
          chromeMode: _placement.chromeMode,
          surfaceShape: VenireWidgetCardShell.resolveShapeKind(
            _placement.shapeToken,
          ),
          onInspect: _openInspector,
          expandBody: false,
          useCardLayoutScope: false,
          onOpenFullView: widget.onOpenFullView,
          openFullViewTooltip: texts.expand_full_page,
          extraTrailing: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              IconButton.filledTonal(
                key: const ValueKey('following_recommended_artists_customize'),
                visualDensity: VisualDensity.compact,
                padding: EdgeInsets.zero,
                constraints: const BoxConstraints.tightFor(
                  width: 28,
                  height: 28,
                ),
                style: IconButton.styleFrom(
                  backgroundColor: scheme.surfaceContainerHigh,
                  foregroundColor: scheme.onSurfaceVariant,
                ),
                tooltip: '自定义外观',
                onPressed: _openInspector,
                icon: const Icon(Icons.palette_outlined, size: 15),
              ),
              const SizedBox(width: 4),
              IconButton.filledTonal(
                key: const ValueKey('following_recommended_artists_refresh'),
                visualDensity: VisualDensity.compact,
                padding: EdgeInsets.zero,
                constraints: const BoxConstraints.tightFor(
                  width: 28,
                  height: 28,
                ),
                style: IconButton.styleFrom(
                  backgroundColor: scheme.surfaceContainerHigh,
                  foregroundColor: scheme.onSurfaceVariant,
                ),
                tooltip: texts.refresh,
                onPressed: feed.loading
                    ? null
                    : () => c.loadAuxiliaryRecommendations(
                        PtiloRecommendationType.artist,
                        refresh: true,
                      ),
                icon: feed.loading
                    ? const SizedBox(
                        width: 14,
                        height: 14,
                        child: CircularProgressIndicator(strokeWidth: 2),
                      )
                    : const Icon(Icons.refresh_rounded, size: 16),
              ),
            ],
          ),
          child: _buildBody(context, loading: feed.loading, artists: artists),
        );
      },
    );
  }

  Widget _buildBody(
    BuildContext context, {
    required bool loading,
    required List<PtiloRecommendationSnapshot> artists,
  }) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final texts = context.t.ptilo;

    if (loading && artists.isEmpty) {
      return const Padding(
        padding: EdgeInsets.symmetric(vertical: 16),
        child: LinearProgressIndicator(),
      );
    }

    if (artists.isEmpty) {
      return Row(
        children: [
          Expanded(
            child: Text(
              c.authStatus?.authenticated == false
                  ? texts.recommend_history_sign_in
                  : texts.recommend_history_empty,
              style: Theme.of(
                context,
              ).textTheme.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
          ),
          if (widget.onOpenFullView != null) ...[
            const SizedBox(width: 8),
            FilledButton.tonal(
              onPressed: widget.onOpenFullView,
              style: FilledButton.styleFrom(
                visualDensity: VisualDensity.compact,
                shape: const StadiumBorder(),
              ),
              child: Text(texts.recommend_artists),
            ),
          ],
        ],
      );
    }

    final visibleArtists = artists.take(12).toList(growable: false);
    return SizedBox(
      height: 176,
      child: ListView.separated(
        scrollDirection: Axis.horizontal,
        itemCount: visibleArtists.length,
        separatorBuilder: (_, _) => const SizedBox(width: 10),
        itemBuilder: (context, index) {
          final artist = visibleArtists[index];
          final rawId = '${artist['id'] ?? ''}';
          final artistId = rawId.startsWith('artist:') ? rawId : 'artist:$rawId';
          final artistName =
              (artist['title'] as String?)?.trim().isNotEmpty == true
              ? (artist['title'] as String).trim()
              : '#$rawId';
          final avatarUrl = artist['previewUrl'] as String? ?? '';
          final works = (artist['works'] as List<Object?>? ?? const [])
              .whereType<PtiloRecommendationSnapshot>()
              .toList(growable: false);

          return SizedBox(
            width: 236,
            child: Material(
              color: scheme.surfaceContainerHigh,
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(18),
              ),
              clipBehavior: Clip.antiAlias,
              child: Padding(
                padding: const EdgeInsets.all(8),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    InkWell(
                      borderRadius: BorderRadius.circular(10),
                      onTap: () => widget.onOpenArtist(artistId, artistName),
                      child: Row(
                        children: [
                          ClipOval(
                            child: PtiloAvatarImage(
                              url: avatarUrl,
                              name: artistName,
                              client: c.client,
                              size: 28,
                            ),
                          ),
                          const SizedBox(width: 8),
                          Expanded(
                            child: Text(
                              artistName,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: Theme.of(context).textTheme.labelLarge
                                  ?.copyWith(fontWeight: FontWeight.w700),
                            ),
                          ),
                          Icon(
                            Icons.chevron_right_rounded,
                            size: 16,
                            color: scheme.onSurfaceVariant,
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 8),
                    Expanded(
                      child: works.isEmpty
                          ? Center(
                              child: Text(
                                '点击查看画师作品',
                                style: Theme.of(context).textTheme.labelSmall
                                    ?.copyWith(color: scheme.onSurfaceVariant),
                              ),
                            )
                          : VenireExpressiveCarousel.hero(
                              flexWeights: works.length > 1
                                  ? const [7, 3]
                                  : const [1],
                              borderRadius: BorderRadius.circular(12),
                              padding: const EdgeInsets.only(right: 4),
                              onTap: (workIdx) => widget.onOpenDetail(
                                c.recommendationSnapshotArtwork(
                                  works[workIdx],
                                  PtiloRecommendationType.illust,
                                ),
                              ),
                              children: [
                                for (final work in works)
                                  PtiloAsyncImage(
                                    isThumbnail: true,
                                    decodeLogicalWidth: 168,
                                    url: work['previewUrl'] as String? ?? '',
                                    client: c.client,
                                    fit: BoxFit.cover,
                                    fallbackTopColor:
                                        scheme.surfaceContainerHighest,
                                    fallbackBottomColor:
                                        scheme.surfaceContainer,
                                  ),
                              ],
                            ),
                    ),
                  ],
                ),
              ),
            ),
          );
        },
      ),
    );
  }
}
