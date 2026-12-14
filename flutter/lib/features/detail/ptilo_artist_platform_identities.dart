import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_external_detail_widgets.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_site_glyphs.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 默认跳转到 Pixiv 的 Glyph 图标按钮（已解析 Pixiv UID 时直达画师工作区，否则回退站内画师搜索）。
class PtiloPixivJumpButton extends StatelessWidget {
  const PtiloPixivJumpButton({
    super.key,
    required this.pixivUserId,
    required this.onPressed,
    this.compact = false,
  });

  final String? pixivUserId;
  final VoidCallback onPressed;
  final bool compact;

  @override
  Widget build(BuildContext context) {
    final labels = context.t.ptilo;
    final scheme = Theme.of(context).colorScheme;
    final uid = pixivUserId?.trim() ?? '';
    final hasUid = RegExp(r'^\d+$').hasMatch(uid);
    final tooltip = hasUid
        ? labels.artist_open_pixiv_uid(uid: uid)
        : labels.artist_search_on_pixiv;
    final bg = hasUid
        ? scheme.primaryContainer
        : scheme.surfaceContainerHighest.withValues(alpha: 0.55);
    final fg = hasUid
        ? scheme.onPrimaryContainer
        : scheme.onSurfaceVariant.withValues(alpha: 0.58);
    final glyph = GlyphIcon(
      hasUid ? AppGlyphs.pixiv : AppGlyphs.pixivSearch,
      size: compact ? 16 : 18,
      color: fg,
    );

    if (compact) {
      return IconButton.filledTonal(
        tooltip: tooltip,
        onPressed: onPressed,
        style: IconButton.styleFrom(
          backgroundColor: bg,
          foregroundColor: fg,
          minimumSize: const Size(34, 34),
          padding: const EdgeInsets.all(7),
        ),
        icon: glyph,
      );
    }

    return FilledButton.tonalIcon(
      onPressed: onPressed,
      style: FilledButton.styleFrom(
        shape: const StadiumBorder(),
        visualDensity: VisualDensity.compact,
        backgroundColor: bg,
        foregroundColor: fg,
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
      ),
      icon: glyph,
      label: Text(
        hasUid ? labels.artist_open_pixiv_uid(uid: uid) : labels.artist_open_pixiv,
        maxLines: 1,
        overflow: TextOverflow.ellipsis,
        style: Theme.of(
          context,
        ).textTheme.labelMedium?.copyWith(fontWeight: FontWeight.w700),
      ),
    );
  }
}

/// 头部简介下方横向展示的跨平台账号胶囊列表。
class PtiloArtistPlatformIdentityStrip extends StatelessWidget {
  const PtiloArtistPlatformIdentityStrip({
    super.key,
    required this.controller,
    required this.platformIds,
  });

  final PtiloWorkspaceController controller;
  final List<PtiloArtistPlatformId> platformIds;

  @override
  Widget build(BuildContext context) {
    if (platformIds.isEmpty) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final preview = platformIds.take(6).toList(growable: false);
    return SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      primary: false,
      child: Row(
        spacing: 6,
        children: [
          for (final item in preview)
            _PlatformIdentityChip(
              item: item,
              dense: true,
              scheme: scheme,
              textTheme: textTheme,
              onTap: () => controller.openArtistPlatformIdentity(item),
            ),
        ],
      ),
    );
  }
}

/// 展示画师已收集到的所有跨平台身份 ID 与链接，支持点击跳转与一键复制平台 ID。
class PtiloArtistPlatformIdentitiesCard extends StatelessWidget {
  const PtiloArtistPlatformIdentitiesCard({
    super.key,
    required this.controller,
    required this.platformIds,
    this.resolvedPixivUserId,
    this.onOpenPixiv,
    this.loading = false,
    this.showEmptyHint = true,
  });

  final PtiloWorkspaceController controller;
  final List<PtiloArtistPlatformId> platformIds;
  final String? resolvedPixivUserId;
  final VoidCallback? onOpenPixiv;
  final bool loading;
  final bool showEmptyHint;

  @override
  Widget build(BuildContext context) {
    if (platformIds.isEmpty && !showEmptyHint && onOpenPixiv == null) {
      return const SizedBox.shrink();
    }
    final labels = context.t.ptilo;
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;

    return DetailBentoSurface(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        spacing: 10,
        children: [
          Row(
            children: [
              Expanded(
                child: Text(
                  labels.artist_platform_identities,
                  style: theme.textTheme.titleSmall?.copyWith(
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ),
              if (loading)
                const Padding(
                  padding: EdgeInsets.only(right: 8),
                  child: SizedBox(
                    width: 14,
                    height: 14,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  ),
                ),
              if (onOpenPixiv != null)
                PtiloPixivJumpButton(
                  key: const ValueKey('ptilo_artist_identities_pixiv_btn'),
                  pixivUserId: resolvedPixivUserId,
                  compact: true,
                  onPressed: onOpenPixiv!,
                ),
            ],
          ),
          if (platformIds.isEmpty)
            Text(
              labels.artist_platform_identities_empty,
              style: theme.textTheme.bodySmall?.copyWith(
                color: scheme.onSurfaceVariant,
              ),
            )
          else
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final item in platformIds)
                  _PlatformIdentityChip(
                    item: item,
                    dense: false,
                    scheme: scheme,
                    textTheme: theme.textTheme,
                    onTap: () => controller.openArtistPlatformIdentity(item),
                    onCopyId: () => _copyPlatformId(context, item),
                  ),
              ],
            ),
        ],
      ),
    );
  }

  Future<void> _copyPlatformId(
    BuildContext context,
    PtiloArtistPlatformId item,
  ) async {
    await Clipboard.setData(ClipboardData(text: item.nativeId));
    if (!context.mounted) return;
    final labels = context.t.ptilo;
    ScaffoldMessenger.maybeOf(context)?.showSnackBar(
      SnackBar(
        content: Text(
          labels.artist_copied_platform_id(
            platform: item.platform,
            id: item.nativeId,
          ),
        ),
      ),
    );
  }
}

/// 外部站点画师「资料」页：富文本简介（含 Pixiv/外站链接渲染）、别名及所有收集到的平台身份 ID。
class PtiloExternalArtistBioDetail extends StatelessWidget {
  const PtiloExternalArtistBioDetail({
    super.key,
    required this.controller,
    required this.artistId,
    required this.displayName,
    required this.identity,
    required this.loading,
    required this.onOpenPixiv,
    this.resolvedPixivUserId,
  });

  final PtiloWorkspaceController controller;
  final String artistId;
  final String displayName;
  final PtiloArtistIdentitySnapshot? identity;
  final bool loading;
  final VoidCallback onOpenPixiv;
  final String? resolvedPixivUserId;

  @override
  Widget build(BuildContext context) {
    final labels = context.t.ptilo;
    final theme = Theme.of(context);
    final bio = (identity?.bioMarkdown.trim().isNotEmpty == true
            ? identity!.bioMarkdown
            : (identity?.bio ?? ''))
        .trim();
    final aliases = identity?.aliases ?? const <String>[];
    final platformIds = identity?.platformIds ?? const <PtiloArtistPlatformId>[];
    return Center(
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 880),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            spacing: 10,
            children: [
              if (bio.isNotEmpty)
                DetailBentoSurface(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    spacing: 8,
                    children: [
                      Text(
                        labels.artist_workspace_bio,
                        style: theme.textTheme.titleSmall?.copyWith(
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                      PtiloDtextRichView(
                        markdown: bio,
                        onTapLink: controller.openExternalUrl,
                      ),
                    ],
                  ),
                ),
              if (aliases.isNotEmpty)
                DetailBentoSurface(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    spacing: 8,
                    children: [
                      Text(
                        labels.artist_aliases,
                        style: theme.textTheme.titleSmall?.copyWith(
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                      Wrap(
                        spacing: 8,
                        runSpacing: 8,
                        children: [
                          for (final alias in aliases)
                            VenireBadge(
                              label: alias,
                              tone: VenireTone.secondary,
                            ),
                        ],
                      ),
                    ],
                  ),
                ),
              PtiloArtistPlatformIdentitiesCard(
                controller: controller,
                platformIds: platformIds,
                resolvedPixivUserId: resolvedPixivUserId,
                onOpenPixiv: onOpenPixiv,
                loading: loading,
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _PlatformIdentityChip extends StatelessWidget {
  const _PlatformIdentityChip({
    required this.item,
    required this.dense,
    required this.scheme,
    required this.textTheme,
    required this.onTap,
    this.onCopyId,
  });

  final PtiloArtistPlatformId item;
  final bool dense;
  final ColorScheme scheme;
  final TextTheme textTheme;
  final VoidCallback onTap;
  final VoidCallback? onCopyId;

  @override
  Widget build(BuildContext context) {
    final labels = context.t.ptilo;
    final glyph = ptiloSiteGlyphForKey(item.platform) ?? AppGlyphs.openExternal;
    final primaryText = item.displayLabel.isNotEmpty
        ? item.displayLabel
        : item.nativeId;
    final platformLabel = item.service.isNotEmpty && item.service != item.platform
        ? '${item.platform}/${item.service}'
        : item.platform;
    final text = dense
        ? '$platformLabel · $primaryText'
        : '$platformLabel · ${item.nativeId}${!item.isActive ? ' (${labels.artist_platform_inactive})' : ''}';
    final fg = item.isActive ? scheme.onSecondaryContainer : scheme.onSurfaceVariant;
    final bg = item.isActive
        ? scheme.secondaryContainer.withValues(alpha: 0.72)
        : scheme.surfaceContainerHigh;

    if (dense) {
      return InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(999),
        child: Container(
          padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 4),
          decoration: BoxDecoration(
            color: bg,
            borderRadius: BorderRadius.circular(999),
          ),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            spacing: 5,
            children: [
              GlyphIcon(glyph, size: 13, color: fg),
              Text(
                text,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: textTheme.labelSmall?.copyWith(
                  color: fg,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ),
        ),
      );
    }

    return InputChip(
      key: ValueKey('ptilo_platform_id_${item.platform}_${item.nativeId}'),
      avatar: GlyphIcon(glyph, size: 15, color: fg),
      label: Text(text, maxLines: 1, overflow: TextOverflow.ellipsis),
      backgroundColor: bg,
      onPressed: onTap,
      deleteIcon: onCopyId == null
          ? null
          : GlyphIcon(AppGlyphs.copy, size: 14, color: fg),
      deleteButtonTooltipMessage: labels.artist_copy_platform_id,
      onDeleted: onCopyId,
    );
  }
}
