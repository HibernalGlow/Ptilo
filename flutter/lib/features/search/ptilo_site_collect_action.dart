import 'package:flutter/material.dart';

import '../../shell/ptilo_site_strings.dart';
import '../../workspace/ptilo_external_sources_mixin.dart';
import '../../workspace/ptilo_workspace_controller.dart';

/// 共享站点采集逻辑：供外站首页顶部功能区与外站搜索控制栏共同复用。
Future<void> ptiloRunSiteCollectAction(
  BuildContext context,
  PtiloWorkspaceController c,
  String sourceId,
  String query,
  List<PtiloArtworkItem> works, {
  String? feed,
  String? date,
}) async {
  final s = siteStrings(context);
  String message;
  try {
    final result = await c.collectSiteWorks(
      sourceId,
      query,
      works,
      feed: feed,
      date: date,
    );
    message = s.collected(count: result.count, total: result.total);
  } catch (_) {
    message = s.collectFailed;
  }
  if (context.mounted) {
    ScaffoldMessenger.maybeOf(
      context,
    )?.showSnackBar(SnackBar(content: Text(message)));
  }
}

Widget ptiloSiteCollectAction(
  BuildContext context,
  PtiloWorkspaceController c,
  String sourceId,
  String query,
  List<PtiloArtworkItem> works, {
  String? feed,
  String? date,
}) {
  final s = siteStrings(context);
  return IconButton(
    key: const ValueKey('ptilo_prisma_to_pool_btn'),
    tooltip: s.collect,
    icon: const Icon(Icons.playlist_add),
    onPressed: c.collectingSiteWorks || works.isEmpty
        ? null
        : () => ptiloRunSiteCollectAction(
            context,
            c,
            sourceId,
            query,
            works,
            feed: feed,
            date: date,
          ),
  );
}
