import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_diagnostics/venire_diagnostics.dart';

import 'package:ptilo_flutter/features/discover/ptilo_horizontal_feed_pager.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

class PtiloRecommendationPaging extends StatelessWidget {
  const PtiloRecommendationPaging({
    super.key,
    required this.enabled,
    required this.onMore,
    required this.child,
  });

  final bool enabled;
  final VoidCallback onMore;
  final Widget child;

  @override
  Widget build(BuildContext context) =>
      NotificationListener<PtiloHorizontalFeedEndReachedNotification>(
        onNotification: (_) {
          if (enabled && TickerMode.valuesOf(context).enabled) {
            onMore();
          }
          return true;
        },
        child: NotificationListener<ScrollNotification>(
          onNotification: (notification) {
            if (enabled &&
                TickerMode.valuesOf(context).enabled &&
                notification.depth == 0 &&
                notification is ScrollUpdateNotification &&
                (notification.scrollDelta ?? 0) > 0 &&
                notification.metrics.extentAfter < 300) {
              onMore();
            }
            return false;
          },
          child: child,
        ),
      );
}

Future<void> bookmarkPtiloRecommendation(
  BuildContext context,
  PtiloWorkspaceController controller,
  PtiloArtworkItem art,
) async {
  try {
    final count = await controller.bookmarkFromRecommendation(art);
    if (count > 0 && context.mounted) {
      VenireToast.show(
        context,
        context.t.ptilo.recommend_related_inserted(count: count),
        tone: VenireTone.success,
      );
    }
  } catch (error, stackTrace) {
    if (context.mounted) {
      VenireErrorFeedback.showErrorSnackBar(
        context,
        title: '推荐历史操作失败',
        error: error,
        stackTrace: stackTrace,
        tag: 'discover.recommend_bookmark',
      );
    }
  }
}

class PtiloRecommendationSource extends StatelessWidget {
  const PtiloRecommendationSource({
    super.key,
    required this.controller,
    required this.work,
  });
  final PtiloWorkspaceController controller;
  final PtiloArtworkItem work;

  @override
  Widget build(BuildContext context) {
    final snapshot = controller.recommendHistory
        .feed(PtiloRecommendationType.illust)
        .items
        .where((item) => item['id'] == work.numericId)
        .firstOrNull;
    final title = snapshot?['recommendedFromTitle'];
    if (title is! String) return const SizedBox.shrink();
    return Align(
      alignment: Alignment.centerLeft,
      child: Chip(
        visualDensity: VisualDensity.compact,
        label: Text(
          context.t.ptilo.recommend_related_source(title: title),
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
        ),
      ),
    );
  }
}
