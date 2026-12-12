import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_glyph_icons.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// Standard CMP header action button size (`PtiloExpressiveIconAction` / `PtiloFeedLayoutSwitch`).
const double kPtiloActionButtonSize = 44;

/// Standard CMP header action icon glyph size.
const double kPtiloActionIconSize = 20;

/// Compact mobile topbar action size (`TopBarExpressiveIconAction`).
const double kPtiloTopBarActionSize = 36;

/// Compact mobile topbar action icon glyph size.
const double kPtiloTopBarActionIconSize = 18;

/// Standard CMP connected tab height (`PtiloAdaptiveSegmentedTabs` / `PtiloConnectedTabGroup`).
const double kPtiloConnectedTabHeight = 40;

/// Compact CMP connected tab height (`PtiloConnectedTabGroup(compact = true)`).
const double kPtiloCompactConnectedTabHeight = 34;

/// Standard 40 dp connected tab size with `M3EButtonSize.sm` outer/inner radii.
final M3EButtonSize ptiloConnectedTabSize = M3EButtonSize.sm.copyWith(
  height: kPtiloConnectedTabHeight,
  hPadding: 14,
  iconGap: 6,
);

/// Tighter 40 dp connected tab size for dense mobile rows (e.g. search mode + filter).
final M3EButtonSize ptiloTightConnectedTabSize = M3EButtonSize.sm.copyWith(
  height: kPtiloConnectedTabHeight,
  hPadding: 10,
  iconGap: 5,
);

/// Compact 34 dp connected tab size matching CMP `compact = true`.
final M3EButtonSize ptiloCompactConnectedTabSize = M3EButtonSize.sm.copyWith(
  height: kPtiloCompactConnectedTabHeight,
  hPadding: 10,
  iconGap: 4,
);

/// Resolves CMP-aligned tab label typography and pastel Expressive selection colors.
M3EButtonDecoration ptiloConnectedTabDecoration(
  BuildContext context, {
  bool compact = false,
}) {
  final scheme = Theme.of(context).colorScheme;
  final textTheme = Theme.of(context).textTheme;
  final base = compact ? textTheme.labelMedium : textTheme.labelLarge;
  return M3EButtonDecoration(
    backgroundColor: WidgetStateProperty.resolveWith((states) {
      if (states.contains(WidgetState.selected)) {
        return scheme.primaryContainer;
      }
      return scheme.surfaceContainerHigh;
    }),
    foregroundColor: WidgetStateProperty.resolveWith((states) {
      if (states.contains(WidgetState.selected)) {
        return scheme.onPrimaryContainer;
      }
      return scheme.onSurfaceVariant;
    }),
    textStyle: TextStyle(
      fontSize: base?.fontSize ?? (compact ? 12 : 14),
      height: base?.height,
      letterSpacing: base?.letterSpacing,
      fontFamily: base?.fontFamily,
      fontFamilyFallback: base?.fontFamilyFallback,
      fontWeight: FontWeight.w600,
    ),
  );
}

/// Applies CMP tab typography to descendant [M3EButtonGroup] segments.
Widget ptiloConnectedTabScope(
  BuildContext context, {
  bool compact = false,
  required Widget child,
}) => M3EButtonDecorationScope(
  decoration: ptiloConnectedTabDecoration(context, compact: compact),
  child: child,
);

class PtiloStandaloneActionPill extends StatelessWidget {
  const PtiloStandaloneActionPill({
    super.key,
    this.icon,
    this.vectorIcon,
    this.glyph,
    this.filled = false,
    required this.label,
    required this.onTap,
    this.onLongPress,
  });

  final IconData? icon;
  final PtiloVectorIconData? vectorIcon;
  final Glyph? glyph;
  final bool filled;
  final String label;
  final VoidCallback onTap;
  final VoidCallback? onLongPress;

  @override
  Widget build(BuildContext context) => M3EButton.tonal(
    size: ptiloConnectedTabSize,
    decoration: ptiloConnectedTabDecoration(context),
    onPressed: onTap,
    onLongPress: onLongPress,
    icon: glyph != null
        ? PtiloGlyphIcon(glyph!, filled: filled, animated: true, size: 18)
        : (vectorIcon != null
              ? PtiloVectorIcon(
                  vectorIcon!,
                  size: 18,
                  filled: filled ? true : null,
                  animated: true,
                )
              : (icon == null
                    ? null
                    : PtiloGlyphIcon.fromIconData(
                        icon!,
                        filled: filled ? true : null,
                        animated: true,
                        size: 18,
                      ))),
    label: Text(label),
  );
}

class PtiloStandaloneIconSquare extends StatelessWidget {
  const PtiloStandaloneIconSquare({
    super.key,
    required this.vectorIcon,
    required this.onTap,
    this.onLongPress,
    this.size = kPtiloActionButtonSize,
    this.iconSize,
  });

  final PtiloVectorIconData vectorIcon;
  final VoidCallback onTap;
  final VoidCallback? onLongPress;
  final double size;
  final double? iconSize;

  @override
  Widget build(BuildContext context) {
    final effectiveIconSize =
        iconSize ??
        (size >= 40 ? kPtiloActionIconSize : kPtiloTopBarActionIconSize);
    final icon = PtiloVectorIcon(vectorIcon, size: effectiveIconSize);
    final label = switch (vectorIcon) {
      PtiloVectorIconData.search => t.ptilo.search,
      PtiloVectorIconData.settings => t.ptilo.settings,
      PtiloVectorIconData.refresh => t.ptilo.refresh,
      PtiloVectorIconData.listView => t.ptilo.feed,
      PtiloVectorIconData.gridView => t.ptilo.grid,
      PtiloVectorIconData.label => t.ptilo.tags,
      PtiloVectorIconData.leaderboard => t.ptilo.ranking,
      PtiloVectorIconData.r18Badge => t.ptilo.r18_channel,
      PtiloVectorIconData.play => t.ptilo.quick_review,
      PtiloVectorIconData.backup => t.ptilo.cloud_sync,
      _ => vectorIcon.name,
    };
    if (onLongPress != null) {
      // The upstream icon button does not expose a long-press action.
      final buttonSize = size >= 40 ? M3EButtonSize.sm : M3EButtonSize.xs;
      return M3EButton.tonal(
        size: buttonSize.copyWith(height: size, width: size, hPadding: 0),
        shape: M3EButtonShape.square,
        decoration: M3EButtonDecoration(
          minimumSize: Size.square(size),
          fixedSize: Size.square(size),
          padding: EdgeInsets.zero,
          tapTargetSize: venireCompactM3ETapTarget,
        ),
        onPressed: onTap,
        onLongPress: onLongPress,
        semanticLabel: label,
        child: icon,
      );
    }
    return M3EIconButton(
      icon: icon,
      onPressed: onTap,
      semanticLabel: label,
      variant: M3EIconButtonVariant.tonal,
      shape: M3EIconButtonShapeVariant.square,
      size: size >= 40 ? M3EIconButtonSize.sm : M3EIconButtonSize.xs,
      visualSize: Size.square(size),
      inflateHitTarget: false,
    );
  }
}

class PtiloDiscoverSegments extends StatelessWidget {
  const PtiloDiscoverSegments({
    super.key,
    required this.selectedIndex,
    required this.onChanged,
  });

  final int selectedIndex;
  final ValueChanged<int> onChanged;

  @override
  Widget build(BuildContext context) => ConnectedButtonGroup.singleSelect<int>(
    size: ConnectedButtonSize.s,
    height: kPtiloConnectedTabHeight,
    selected: selectedIndex,
    options: [
      ConnectedButtonOption<int>(
        value: 0,
        icon: PtiloVectorIcon(
          PtiloVectorIconData.recommend,
          size: 18,
          filled: selectedIndex == 0,
          animated: true,
        ),
        label: Text(t.ptilo.recommended),
      ),
      ConnectedButtonOption<int>(
        value: 1,
        icon: PtiloVectorIcon(
          PtiloVectorIconData.label,
          size: 18,
          filled: selectedIndex == 1,
          animated: true,
        ),
        label: Text(t.ptilo.hot_tags),
      ),
    ],
    onChanged: onChanged,
  );
}

class PtiloMobileRankMiniCard extends StatelessWidget {
  const PtiloMobileRankMiniCard({
    super.key,
    required this.rank,
    required this.artwork,
    required this.onTap,
    this.client,
  });

  final int rank;
  final PtiloArtworkItem artwork;
  final VoidCallback onTap;
  final PtiloCoreClient? client;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return VenireElasticPress(
      child: M3ECard(
      variant: M3ECardVariant.filled,
      borderRadius: BorderRadius.circular(18),
      padding: EdgeInsets.zero,
      elevation: 0,
      width: 118,
      onPressed: onTap,
      semanticLabel: artwork.title,
      child: Stack(
        fit: StackFit.expand,
        children: [
          PtiloAsyncImage(
            url: artwork.cardThumbnailUrl,
            client: client,
            fit: BoxFit.cover,
            isThumbnail: true,
            decodeLogicalWidth: 140,
            headers: artwork.mediaHeaders.isEmpty ? null : artwork.mediaHeaders,
            fallbackTopColor: artwork.topColor.withValues(alpha: 0.65),
            fallbackBottomColor: artwork.bottomColor,
          ),
          const DecoratedBox(
            decoration: BoxDecoration(
              gradient: LinearGradient(
                begin: Alignment.topCenter,
                end: Alignment.bottomCenter,
                stops: [0.45, 1.0],
                colors: [Colors.transparent, Color(0xCC0A0D09)],
              ),
            ),
          ),
          Positioned(
            top: 8,
            left: 8,
            child: Container(
              padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2.5),
              decoration: BoxDecoration(
                color: scheme.primary,
                borderRadius: BorderRadius.circular(8),
              ),
              child: Text(
                '#$rank',
                style: TextStyle(
                  color: scheme.onPrimary,
                  fontSize: 10.5,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
          ),
          Positioned(
            left: 8,
            right: 8,
            bottom: 8,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  artwork.title,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(
                    color: Colors.white,
                    fontSize: 11,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                Text(
                  artwork.artistName,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(color: Colors.white70, fontSize: 9.5),
                ),
              ],
            ),
          ),
        ],
      ),
      ),
    );
  }
}
