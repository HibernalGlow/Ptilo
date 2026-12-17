import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/detail/translation/ptilo_detail_translation_scope.dart';
import '../settings/ptilo_settings_l10n.dart';
import 'package:venire_native_drag_drop/venire_native_drag_drop.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 1:1 移植自 Ptilo `PtiloExpressiveArtistAndTagBadges.kt`：
/// 4 种画师关系态 + 3 种标签高亮态（收藏 > 屏蔽 > 普通）。
enum ArtistRelationshipState {
  followed,
  hasBookmarkedWorks,
  neutral,
  blockedOrHasBlockedWorks,
}

@immutable
final class ArtistStatusSnapshot {
  const ArtistStatusSnapshot({
    required this.state,
    this.isFollowed = false,
    this.hasBookmarkedWorks = false,
    this.isArtistMuted = false,
  });

  final ArtistRelationshipState state;
  final bool isFollowed;
  final bool hasBookmarkedWorks;
  final bool isArtistMuted;
}

enum TagHighlightKind {
  favorite('收藏标签'),
  blocked('屏蔽标签'),
  normal('普通标签');

  const TagHighlightKind(this.statusLabel);
  final String statusLabel;
}

@immutable
final class ClassifiedCardTag {
  const ClassifiedCardTag(this.name, this.kind);

  final String name;
  final TagHighlightKind kind;
}

/// 按 收藏标签 > 屏蔽标签 > 普通标签 稳定排序；
/// [favoritesOnly] 为 true 时仅保留已收藏标签。
List<ClassifiedCardTag> classifyAndSortCardTags({
  required List<String> tags,
  Set<String> favoriteTags = const {},
  Set<String> blockedTags = const {},
  bool favoritesOnly = false,
}) {
  final fav = <ClassifiedCardTag>[];
  final blocked = <ClassifiedCardTag>[];
  final normal = <ClassifiedCardTag>[];
  final normalizedFavorites = favoriteTags.isEmpty
      ? const <String>{}
      : {for (final t in favoriteTags) t.trim().toLowerCase()};
  final normalizedBlocked = blockedTags.isEmpty
      ? const <String>{}
      : {for (final t in blockedTags) t.trim().toLowerCase()};

  for (final raw in tags) {
    final key = raw.trim().toLowerCase();
    if (key.isEmpty) continue;
    if (normalizedBlocked.contains(key)) {
      if (!favoritesOnly) {
        blocked.add(ClassifiedCardTag(raw, TagHighlightKind.blocked));
      }
    } else if (normalizedFavorites.contains(key)) {
      fav.add(ClassifiedCardTag(raw, TagHighlightKind.favorite));
    } else if (!favoritesOnly) {
      normal.add(ClassifiedCardTag(raw, TagHighlightKind.normal));
    }
  }
  return favoritesOnly ? fav : [...fav, ...blocked, ...normal];
}

/// 1:1 对齐 Ptilo `PtiloArtistIdentityRow`：
/// 1. 已关注：14dp 胶囊容器（primaryContainer）+ primary 头像外圈 + Check 角标；
/// 2. 有收藏作品：透明底 + tertiary 心形角标；
/// 3. 无交互：零容器、正圆头像 + 中性文字；
/// 4. 已屏蔽/含屏蔽作品：6dp 硬朗小圆角 errorContainer + 删除线 + 0.42 透明度。
class PtiloArtistIdentityRow extends StatelessWidget {
  const PtiloArtistIdentityRow({
    super.key,
    required this.authorName,
    required this.status,
    this.avatarSize = 22,
    this.compact = false,
    this.onDarkOverlay = false,
    this.onTap,
    this.showAvatar = true,
    this.showName = true,
    this.translateName = false,
    this.authorSiteId = 'pixiv',
    this.translatedAuthor,
    this.followCheck = true,
    this.followTint = true,
  });

  final String authorName;
  final ArtistStatusSnapshot status;
  final bool showAvatar;
  final bool showName;
  final bool translateName;
  final String authorSiteId;
  final String? translatedAuthor;
  final bool followCheck, followTint;
  final double avatarSize;
  final bool compact;
  final bool onDarkOverlay;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final followed = status.state == ArtistRelationshipState.followed;
    final showCheck = followed && followCheck;
    final appearance = followed && !followTint
        ? ArtistRelationshipState.neutral
        : status.state;
    final hasTonalContainer =
        appearance == ArtistRelationshipState.followed ||
        appearance == ArtistRelationshipState.blockedOrHasBlockedWorks;

    final radius = switch (appearance) {
      ArtistRelationshipState.blockedOrHasBlockedWorks => 6.0,
      ArtistRelationshipState.followed => 14.0,
      ArtistRelationshipState.hasBookmarkedWorks ||
      ArtistRelationshipState.neutral => 12.0,
    };

    final bgColor = switch (appearance) {
      ArtistRelationshipState.blockedOrHasBlockedWorks =>
        scheme.errorContainer.withValues(alpha: 0.72),
      ArtistRelationshipState.followed => scheme.primaryContainer.withValues(
        alpha: 0.86,
      ),
      ArtistRelationshipState.hasBookmarkedWorks ||
      ArtistRelationshipState.neutral => Colors.transparent,
    };

    final fgColor = switch (appearance) {
      ArtistRelationshipState.blockedOrHasBlockedWorks =>
        scheme.onErrorContainer,
      ArtistRelationshipState.followed => scheme.onPrimaryContainer,
      ArtistRelationshipState.hasBookmarkedWorks =>
        onDarkOverlay ? Colors.white : scheme.onSurface,
      ArtistRelationshipState.neutral =>
        onDarkOverlay ? Colors.white70 : scheme.onSurfaceVariant,
    };

    final borderColor = switch (appearance) {
      ArtistRelationshipState.blockedOrHasBlockedWorks => scheme.error,
      ArtistRelationshipState.followed => scheme.primary,
      ArtistRelationshipState.hasBookmarkedWorks => scheme.tertiary.withValues(
        alpha: 0.7,
      ),
      ArtistRelationshipState.neutral => scheme.outlineVariant.withValues(
        alpha: 0.45,
      ),
    };

    final initial = authorName.isEmpty ? '?' : authorName.characters.first;
    final contentPadding = EdgeInsets.fromLTRB(
      hasTonalContainer ? (compact ? 2 : 3) : 0,
      hasTonalContainer ? (compact ? 1.5 : 2.5) : 2,
      hasTonalContainer ? (compact ? 6 : 8) : 4,
      hasTonalContainer ? (compact ? 1.5 : 2.5) : 2,
    );
    final rowContent = ClipRect(
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (showAvatar)
            SizedBox(
              width: avatarSize,
              height: avatarSize,
              child: Stack(
                children: [
                  Opacity(
                    opacity: status.isArtistMuted ? 0.42 : 1.0,
                    child: Container(
                      width: avatarSize,
                      height: avatarSize,
                      decoration: BoxDecoration(
                        shape: BoxShape.circle,
                        color: scheme.secondaryContainer,
                        border: Border.all(color: borderColor, width: 1.2),
                      ),
                      alignment: Alignment.center,
                      child: ExcludeSemantics(
                        child: Text(
                          initial,
                          style: TextStyle(
                            fontSize: avatarSize * 0.46,
                            fontWeight: FontWeight.w600,
                            color: scheme.onSecondaryContainer,
                          ),
                        ),
                      ),
                    ),
                  ),
                  if (showCheck || (!followed && appearance != ArtistRelationshipState.neutral))
                    Positioned(
                      right: 0,
                      bottom: 0,
                      child: showCheck
                          ? const PtiloFollowMark(size: 12)
                          : _ArtistStateMicroBadge(state: appearance),
                    ),
                ],
              ),
            ),
          if (showAvatar && showName) SizedBox(width: compact ? 4 : 6),
          if (showName)
            Flexible(
              child: PtiloTranslatedText(
                authorName,
                enabled: translateName,
                kind: PtiloTranslationContext.author, siteId: authorSiteId, knownTranslation: translatedAuthor,
                separator: onDarkOverlay ? ' / ' : '\n',
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: Theme.of(context).textTheme.labelSmall?.copyWith(
                  color: fgColor,
                  fontWeight:
                      appearance == ArtistRelationshipState.followed ||
                          appearance ==
                              ArtistRelationshipState.hasBookmarkedWorks
                      ? FontWeight.w600
                      : FontWeight.normal,
                  decoration: status.isArtistMuted
                      ? TextDecoration.lineThrough
                      : null,
                ),
              ),
            ),
          if (!showAvatar && showCheck)
            const PtiloFollowMark(),
          if (appearance == ArtistRelationshipState.hasBookmarkedWorks) ...[
            const SizedBox(width: 3),
            GlyphIcon(AppGlyphs.heart, fill: 1.0, size: 11, color: scheme.tertiary),
          ],
        ],
      ),
    );

    if (onTap == null) {
      return DecoratedBox(
        decoration: BoxDecoration(
          color: bgColor,
          borderRadius: BorderRadius.circular(radius),
        ),
        child: Padding(padding: contentPadding, child: rowContent),
      );
    }

    return M3EButton(
      style: M3EButtonStyle.text,
      shape: M3EButtonShape.square,
      onPressed: onTap,
      decoration: M3EButtonDecoration(
        backgroundColor: WidgetStatePropertyAll(bgColor),
        foregroundColor: WidgetStatePropertyAll(fgColor),
        padding: contentPadding,
        minimumSize: Size.zero,
        borderRadius: radius,
        tapTargetSize: venireCompactM3ETapTarget,
        alignment: Alignment.centerLeft,
      ),
      child: rowContent,
    );
  }
}

/// Follow state for headers that supply a custom avatar or a site-specific name.
class PtiloFollowDecoration extends StatelessWidget {
  const PtiloFollowDecoration({super.key, required this.check, required this.tint, this.avatar = false, required this.child});
  final bool check, tint, avatar;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    if (!check && !tint) return child;
    final colors = Theme.of(context).colorScheme;
    final label = avatar ? Stack(
      alignment: AlignmentDirectional.bottomEnd,
      children: [child, if (check) const PtiloFollowMark(size: 14)],
    ) : Row(mainAxisSize: MainAxisSize.min, children: [
      Flexible(child: child),
      if (check) const PtiloFollowMark(),
    ]);
    if (!tint) return label;
    return DecoratedBox(
      decoration: BoxDecoration(color: colors.primaryContainer, borderRadius: BorderRadius.circular(14)),
      child: Padding(padding: const EdgeInsets.symmetric(vertical: 2, horizontal: 5), child: label),
    );
  }
}

class PtiloFollowMark extends StatelessWidget {
  const PtiloFollowMark({super.key, this.size = 16});

  final double size;

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    final label = ptiloSettingTranslations(context).ptilo.artist_workspace_following;
    return Tooltip(
      message: label,
      excludeFromSemantics: true,
      child: DecoratedBox(
        decoration: BoxDecoration(shape: BoxShape.circle, color: colors.surface),
        child: Icon(
          Icons.check_circle_rounded,
          semanticLabel: label,
          size: size,
          color: colors.primary,
        ),
      ),
    );
  }
}

class _ArtistStateMicroBadge extends StatelessWidget {
  const _ArtistStateMicroBadge({required this.state});

  final ArtistRelationshipState state;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final (bg, fg, icon, radius) = switch (state) {
      ArtistRelationshipState.followed => (
        scheme.primary,
        scheme.onPrimary,
        Icons.check,
        999.0,
      ),
      ArtistRelationshipState.hasBookmarkedWorks => (
        scheme.tertiaryContainer,
        scheme.onTertiaryContainer,
        Icons.favorite,
        999.0,
      ),
      ArtistRelationshipState.blockedOrHasBlockedWorks => (
        scheme.error,
        scheme.onError,
        Icons.block,
        4.0,
      ),
      ArtistRelationshipState.neutral => (
        Colors.transparent,
        Colors.transparent,
        Icons.circle,
        999.0,
      ),
    };

    return Container(
      width: 11,
      height: 11,
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(radius),
        border: Border.all(color: scheme.surface, width: 1),
      ),
      alignment: Alignment.center,
      child: VenireAutoGlyphIcon.fromIconData(icon, size: 7, color: fg),
    );
  }
}

/// 1:1 对齐 Ptilo `PtiloTagPill`：
/// - 收藏标签：全圆胶囊（tertiaryContainer）；
/// - 屏蔽标签：5dp 锐角 + error 描边；
/// - 普通标签：6dp 柔和底色。
class PtiloTagPill extends StatelessWidget {
  const PtiloTagPill({super.key, required this.tag, this.onTap, this.sourceId, this.knownTranslation});

  final String? sourceId, knownTranslation;

  final ClassifiedCardTag tag;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final radius = switch (tag.kind) {
      TagHighlightKind.blocked => 5.0,
      TagHighlightKind.favorite => VenireShapes.full,
      TagHighlightKind.normal => 6.0,
    };
    final bg = switch (tag.kind) {
      TagHighlightKind.blocked => scheme.errorContainer.withValues(alpha: 0.88),
      TagHighlightKind.favorite => scheme.tertiaryContainer.withValues(
        alpha: 0.92,
      ),
      TagHighlightKind.normal => scheme.surfaceContainerHighest,
    };
    final fg = switch (tag.kind) {
      TagHighlightKind.blocked => scheme.onErrorContainer,
      TagHighlightKind.favorite => scheme.onTertiaryContainer,
      TagHighlightKind.normal => scheme.onSurfaceVariant,
    };

    final side = tag.kind == TagHighlightKind.blocked
        ? BorderSide(color: scheme.error)
        : BorderSide.none;
    const tagPadding = EdgeInsets.symmetric(horizontal: 6, vertical: 2);
    final tagText = PtiloTranslatedText(
      tag.name,
      enabled: sourceId != null,
      prefix: '#', separator: ' / ',
      kind: PtiloTranslationContext.tag, siteId: sourceId ?? 'pixiv', knownTranslation: knownTranslation,
      maxLines: 1,
      overflow: TextOverflow.ellipsis,
      style: Theme.of(context).textTheme.labelSmall?.copyWith(
        fontSize: 10,
        color: fg,
        fontWeight: tag.kind == TagHighlightKind.normal
            ? FontWeight.normal
            : FontWeight.w600,
      ),
    );

    Widget draggable(Widget child) => NativeDragSource(
      payload: DragPayload(
        text: tag.name,
        custom: {'net.venire.ptilo.tag': tag.name},
      ),
      child: child,
    );
    if (onTap == null) {
      return draggable(DecoratedBox(
        decoration: ShapeDecoration(
          color: bg,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(radius),
            side: side,
          ),
        ),
        child: Padding(padding: tagPadding, child: tagText),
      ));
    }

    return draggable(M3EButton(
      style: M3EButtonStyle.tonal,
      shape: M3EButtonShape.square,
      onPressed: onTap,
      decoration: M3EButtonDecoration(
        backgroundColor: WidgetStatePropertyAll(bg),
        foregroundColor: WidgetStatePropertyAll(fg),
        side: WidgetStatePropertyAll(side),
        padding: tagPadding,
        minimumSize: Size.zero,
        borderRadius: radius,
        tapTargetSize: venireCompactM3ETapTarget,
      ),
      child: tagText,
    ));
  }
}
