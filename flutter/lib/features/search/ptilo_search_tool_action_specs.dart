import 'package:flutter/material.dart';
import 'package:module_prisma/module_prisma.dart'
    show canOpenPrismaArtistsCatalog;

import 'package:ptilo_flutter/features/search/ptilo_search_pawchive_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_strings.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

import 'package:venire_design_system/venire_design_system.dart';

/// 搜索页可自定义功能区中的工具入口（与发现 / 推荐顶部功能区同一套自定义器）。
///
/// 原先硬编码在 `PtiloSearchSourceScopeStrip` 中的「本地采集池 / 图源显隐 /
/// 标签工作台 / 关注与订阅」以及 Prisma「创作者」子页面入口，统一以
/// [PtiloHeaderActionSpec] 暴露，由用户决定显示、排序或收进溢出菜单。
List<PtiloHeaderActionSpec> buildPtiloSearchToolActionSpecs({
  required BuildContext context,
  required PtiloWorkspaceController controller,
  VoidCallback? onOpenLocalPools,
  VoidCallback? onOpenVisibilitySettings,
  required VoidCallback onOpenTagWorkspace,
  required VoidCallback onOpenSubscriptions,
}) {
  final settingsStore = PtiloCardSettingsScope.storeOf(context);
  return [
    if (canOpenPrismaArtistsCatalog(controller.sourceRegistry))
      PtiloHeaderActionSpec(
        id: 'artists',
        key: const ValueKey('ptilo_search_artists_btn'),
        label: context.pawchiveStrings.creators,
        tooltip: context.pawchiveStrings.creatorDirectory,
        icon: const GlyphIcon(AppGlyphs.account, size: 18),
        onPressed: () => openPtiloSearchPawchiveCatalog(
          context,
          client: controller.client,
          registry: controller.sourceRegistry,
          settingsStore: settingsStore,
          onOpenWork: (ctx, work) {
            Navigator.of(ctx).pop();
            controller.openArtistBubble(work.artistId, work.artistName);
            controller.openBubbleDetail(work.artistId, work);
          },
          // 点创作者直接进 Ptilo 画师气泡（与画师页同一入口），作品点击随之走 Ptilo 详情页，
          // 不再落到 Prisma 自带的 CreatorWorkDetailPage。
          onOpenCreator: (ctx, creator) {
            final ref = creator.ref;
            Navigator.of(ctx).popUntil((route) => route.isFirst);
            controller.openArtistBubble(
              'booru:${ref.providerId}:${ref.service}:${ref.creatorId}',
              creator.effectiveName,
            );
          },
        ),
      ),
    if (onOpenLocalPools != null)
      PtiloHeaderActionSpec(
        id: 'localPools',
        key: const ValueKey('ptilo_search_pools_sheet_btn'),
        label: '本地采集池',
        icon: const GlyphIcon(AppGlyphs.box, size: 18),
        defaultPlacement: PtiloHeaderItemPlacement.overflow,
        onPressed: onOpenLocalPools,
      ),
    if (onOpenVisibilitySettings != null)
      PtiloHeaderActionSpec(
        id: 'sourceVisibility',
        key: const ValueKey('ptilo_search_provider_visibility_btn'),
        label: '图源显隐',
        icon: const GlyphIcon(AppGlyphs.eye, size: 18),
        defaultPlacement: PtiloHeaderItemPlacement.overflow,
        onPressed: onOpenVisibilitySettings,
      ),
    PtiloHeaderActionSpec(
      id: 'tagWorkspace',
      key: const ValueKey('ptilo_search_tag_workspace_btn'),
      label: '标签工作台',
      icon: const GlyphIcon(AppGlyphs.sell, size: 18),
      defaultPlacement: PtiloHeaderItemPlacement.overflow,
      onPressed: onOpenTagWorkspace,
    ),
    PtiloHeaderActionSpec(
      id: 'subscriptions',
      key: const ValueKey('ptilo_search_subscriptions_btn'),
      label: '关注与订阅',
      icon: const GlyphIcon(AppGlyphs.bell, size: 18),
      defaultPlacement: PtiloHeaderItemPlacement.overflow,
      onPressed: onOpenSubscriptions,
    ),
  ];
}
