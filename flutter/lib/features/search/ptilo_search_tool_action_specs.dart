import 'package:flutter/material.dart';
import 'package:venire_browser/venire_browser.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_browser_bubble.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import 'package:ptilo_flutter/features/search/ptilo_search_pawchive_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_strings.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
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
  return [
    PtiloHeaderActionSpec(
      id: 'webMediaBrowser',
      key: const ValueKey('ptilo_search_browser_btn'),
      label: browserLabel(context),
      icon: const Icon(Icons.language_rounded),
      defaultPlacement: PtiloHeaderItemPlacement.overflow,
      onPressed: () =>
          openPtiloBrowserBubble(context, controller.workspace.bubbles),
    ),
    if (_canOpenPawchiveCatalog(controller.sourceRegistry))
      PtiloHeaderActionSpec(
        id: 'artists',
        key: const ValueKey('ptilo_search_artists_btn'),
        label: context.pawchiveStrings.creators,
        tooltip: context.pawchiveStrings.creatorDirectory,
        icon: const GlyphIcon(AppGlyphs.account, size: 18),
        defaultPlacement: controller.activeSearchSourceId == 'pixiv'
            ? PtiloHeaderItemPlacement.overflow
            : PtiloHeaderItemPlacement.visible,
        onPressed: () =>
            openPtiloPawchiveCatalogBubble(context, controller.bubbles),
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

bool _canOpenPawchiveCatalog(ContentSourceRegistry registry) =>
    registry.byId('pawchive')?.descriptor.capabilities.creatorArchives !=
    CapabilitySupport.unsupported;
