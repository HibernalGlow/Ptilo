import 'package:flutter/material.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// Resolve from the page itself. Several tabs can be mounted simultaneously.
class PtiloPageBadge extends StatelessWidget {
  const PtiloPageBadge(this.pageId, {super.key, this.size = 26});

  final String pageId;
  final double size;

  static final _tabs = PtiloTab.values.asNameMap();

  @override
  Widget build(BuildContext context) {
    if (pageId == PtiloTopBarPageIds.telegram) {
      return VenirePageBadge(
        icon: Icons.telegram,
        shape: M3EShapeKind.clover4Leaf,
        family: VenireEnergyAccentFamily.blue,
        size: size,
      );
    }
    final tab = switch (pageId) {
      PtiloTopBarPageIds.archiveHome ||
      PtiloTopBarPageIds.booruHome => PtiloTab.recommend,
      PtiloTopBarPageIds.archiveFollowing => PtiloTab.following,
      _ => _tabs[pageId],
    };
    if (tab == null) return PtiloBrandLogo(size: size);
    final (icon, shape) = switch (tab) {
      PtiloTab.recommend => (Icons.explore_rounded, M3EShapeKind.sunny),
      PtiloTab.discover => (Icons.auto_awesome_rounded, M3EShapeKind.clover4Leaf),
      PtiloTab.ranking => (Icons.leaderboard_rounded, M3EShapeKind.gem),
      PtiloTab.following => (Icons.dynamic_feed_rounded, M3EShapeKind.slanted),
      PtiloTab.search => (Icons.search_rounded, M3EShapeKind.puffyDiamond),
      PtiloTab.library => (Icons.favorite_rounded, M3EShapeKind.flower),
      PtiloTab.keep => (Icons.inventory_2_rounded, M3EShapeKind.cookie4Sided),
      PtiloTab.watchLater => (Icons.schedule_rounded, M3EShapeKind.cookie9Sided),
      PtiloTab.quickReview => (Icons.play_arrow_rounded, M3EShapeKind.softBurst),
      PtiloTab.stats => (Icons.insights_rounded, M3EShapeKind.pentagon),
      PtiloTab.me => (Icons.person_rounded, M3EShapeKind.arch),
      PtiloTab.downloads => (Icons.download_rounded, M3EShapeKind.puffy),
      PtiloTab.settings => (Icons.settings_rounded, M3EShapeKind.cookie6Sided),
      PtiloTab.browser => (Icons.public_rounded, M3EShapeKind.oval),
    };
    return VenirePageBadge(
      icon: icon,
      shape: shape,
      family: tab.energyFamily,
      size: size,
    );
  }
}
