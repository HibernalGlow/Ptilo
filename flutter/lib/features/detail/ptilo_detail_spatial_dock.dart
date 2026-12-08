import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_cards.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 复刻 CMP `SpatialThumbnailDockBar`（顶部停靠缩略图条）：
/// - 多图：胶囊缩略图条 + 「展图」复位按钮；
/// - 单图：40dp 封面缩略图 + 标题 + 作者 · 点击恢复原图 + 「恢复」胶囊。
class PtiloDetailThumbnailDockBar extends StatelessWidget {
  const PtiloDetailThumbnailDockBar({
    super.key,
    required this.artwork,
    required this.pageCount,
    required this.activePage,
    required this.pageUrls,
    required this.client,
    required this.onSelectPage,
    required this.onRestoreToFull,
  });

  final PtiloArtworkItem artwork;
  final int pageCount;
  final int activePage;
  final List<String> pageUrls;
  final PtiloCoreClient client;
  final ValueChanged<int> onSelectPage;
  final VoidCallback onRestoreToFull;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final theme = Theme.of(context);
    if (pageCount > 1) {
      return Row(
        key: const ValueKey('ptilo_detail_top_thumbnail_dock'),
        children: [
          Expanded(
            child: SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: PtiloDetailThumbnailDockPill(
                pageCount: pageCount,
                activePage: activePage,
                pageUrls: pageUrls,
                artwork: artwork,
                client: client,
                onSelectPage: onSelectPage,
              ),
            ),
          ),
          const SizedBox(width: 8),
          FilledButton.tonal(
            onPressed: onRestoreToFull,
            style: FilledButton.styleFrom(
              backgroundColor: scheme.primaryContainer,
              foregroundColor: scheme.onPrimaryContainer,
              minimumSize: const Size(0, 40),
              shape: const StadiumBorder(),
              padding: const EdgeInsets.symmetric(horizontal: 14),
            ),
            child: const Text('展图'),
          ),
        ],
      );
    }
    final thumbUrl = pageUrls.isNotEmpty && pageUrls.first.isNotEmpty
        ? pageUrls.first
        : artwork.previewUrl;
    final title = artwork.title.trim().isEmpty
        ? context.t.ptilo.detail_untitled
        : artwork.title.trim();
    final author = artwork.artistName.trim().isEmpty
        ? context.t.ptilo.artist_homepage
        : artwork.artistName.trim();
    return Material(
      key: const ValueKey('ptilo_detail_top_thumbnail_dock'),
      color: scheme.surfaceContainer,
      shape: StadiumBorder(
        side: BorderSide(color: scheme.outlineVariant.withValues(alpha: 0.24)),
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onRestoreToFull,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 6),
          child: Row(
            children: [
              ClipRRect(
                borderRadius: BorderRadius.circular(12),
                child: SizedBox(
                  width: 40,
                  height: 40,
                  child: thumbUrl.isNotEmpty
                      ? PtiloAsyncImage(
                          url: thumbUrl,
                          client: client,
                          fit: BoxFit.cover,
                          fallbackTopColor: scheme.surfaceContainerHigh,
                          fallbackBottomColor: scheme.surfaceContainer,
                        )
                      : ColoredBox(color: scheme.surfaceContainerHigh),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Text(
                      title,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: theme.textTheme.titleSmall?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    Text(
                      '$author · 点击恢复原图',
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: theme.textTheme.labelSmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(width: 8),
              Container(
                padding: const EdgeInsets.symmetric(
                  horizontal: 10,
                  vertical: 5,
                ),
                decoration: BoxDecoration(
                  color: scheme.primaryContainer,
                  borderRadius: BorderRadius.circular(999),
                ),
                child: Text(
                  '恢复',
                  style: theme.textTheme.labelSmall?.copyWith(
                    color: scheme.onPrimaryContainer,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// 1:1 复刻 CMP `SpatialGestureActionDock`：
/// - 顶部居中可变形拖动手柄（36dp ↔ 44dp，展开态主色高亮）；
/// - 左侧独立色调胶囊：「作者·推荐 ›」↔「‹ 收起侧栏」（M3E 圆角形变 + 箭头旋转）；
/// - 右侧相连双段胶囊（M3E Connected Capsule Pair）：「阅读」+「更多 ⌃ / 收起 ⌄」。
class PtiloDetailQuickStripRow extends StatelessWidget {
  const PtiloDetailQuickStripRow({
    super.key,
    required this.onOpenArtist,
    required this.onOpenReader,
    this.onMore,
    this.onToggleExpand,
    this.moreMenuBuilder,
    this.moreMenuItemsBuilder,
    this.onSelectMoreAction,
    this.showDragHandle = true,
    this.isSideDrawerOpen = false,
    this.isExpanded = false,
    this.extraActions = const <Widget>[],
  });

  final VoidCallback onOpenArtist;
  final VoidCallback onOpenReader;
  final VoidCallback? onMore;
  final VoidCallback? onToggleExpand;
  final PopupMenuItemBuilder<String>? moreMenuBuilder;
  final List<VenireMoreMenuItem> Function(BuildContext context)?
  moreMenuItemsBuilder;
  final ValueChanged<String>? onSelectMoreAction;
  final bool showDragHandle;
  final bool isSideDrawerOpen;
  final bool isExpanded;
  final List<Widget> extraActions;

  @override
  Widget build(BuildContext context) {
    final l10n = context.t.ptilo;
    final scheme = Theme.of(context).colorScheme;
    final textStyle = Theme.of(context).textTheme.labelMedium?.copyWith(
      fontWeight: FontWeight.w700,
    );
    final more = moreMenuItemsBuilder != null
        ? VenireMoreMenuButton(
            key: const ValueKey('ptilo_detail_more_menu'),
            tooltip: l10n.more_actions,
            itemsBuilder: moreMenuItemsBuilder!,
            size: 32,
          )
        : moreMenuBuilder != null
        ? PopupMenuButton<String>(
            key: const ValueKey('ptilo_detail_more_menu'),
            tooltip: l10n.more_actions,
            onSelected: onSelectMoreAction,
            itemBuilder: moreMenuBuilder!,
          )
        : onMore != null
        ? IconButton.filledTonal(
            onPressed: onMore,
            tooltip: l10n.more_actions,
            icon: const Icon(Icons.more_horiz),
          )
        : null;

    final authorBg = isSideDrawerOpen
        ? scheme.primaryContainer
        : scheme.secondaryContainer;
    final authorFg = isSideDrawerOpen
        ? scheme.onPrimaryContainer
        : scheme.onSecondaryContainer;

    final expandBg = isExpanded
        ? scheme.tertiaryContainer
        : scheme.surfaceContainerHigh;
    final expandFg = isExpanded
        ? scheme.onTertiaryContainer
        : scheme.onSurfaceVariant;

    Widget handle = AnimatedContainer(
      duration: VenireMotion.fastEffects,
      curve: VenireMotion.standardSpatialCurve,
      width: isExpanded ? 44 : 36,
      height: 4,
      decoration: BoxDecoration(
        color: isExpanded
            ? scheme.primary.withValues(alpha: 0.72)
            : scheme.outlineVariant.withValues(alpha: 0.65),
        borderRadius: BorderRadius.circular(99),
      ),
    );

    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        if (showDragHandle)
          SizedBox(
            height: 20,
            child: onToggleExpand == null
                ? Center(child: handle)
                : Tooltip(
                    message: l10n.detail_toggle_panels,
                    child: InkWell(
                      borderRadius: BorderRadius.circular(99),
                      onTap: onToggleExpand,
                      child: Center(child: handle),
                    ),
                  ),
          ),
        Padding(
          padding: const EdgeInsets.only(bottom: 4),
          child: Row(
            children: [
              Flexible(
                child: AnimatedContainer(
                  duration: VenireMotion.fastEffects,
                  curve: VenireMotion.standardSpatialCurve,
                  decoration: BoxDecoration(
                    color: authorBg,
                    borderRadius: BorderRadius.circular(
                      isSideDrawerOpen ? 12 : 18,
                    ),
                    border: Border.all(
                      color: authorFg.withValues(alpha: 0.10),
                    ),
                  ),
                  clipBehavior: Clip.antiAlias,
                  child: InkWell(
                    onTap: onOpenArtist,
                    child: Padding(
                      padding: const EdgeInsets.fromLTRB(10, 6, 8, 6),
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          if (isSideDrawerOpen)
                            Icon(
                              Icons.chevron_left_rounded,
                              size: 15,
                              color: authorFg,
                            )
                          else
                            Icon(
                              Icons.person_rounded,
                              size: 14,
                              color: authorFg,
                            ),
                          const SizedBox(width: 4),
                          Flexible(
                            child: Text(
                              isSideDrawerOpen
                                  ? '收起侧栏'
                                  : l10n.detail_artist_related,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: textStyle?.copyWith(color: authorFg),
                            ),
                          ),
                          const SizedBox(width: 2),
                          if (!isSideDrawerOpen)
                            Icon(
                              Icons.chevron_right_rounded,
                              size: 15,
                              color: authorFg.withValues(alpha: 0.85),
                            ),
                        ],
                      ),
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 6),
              const Spacer(),
              Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Material(
                    color: scheme.primaryContainer,
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.only(
                        topLeft: const Radius.circular(18),
                        bottomLeft: const Radius.circular(18),
                        topRight: Radius.circular(
                          onToggleExpand != null ? 6 : 18,
                        ),
                        bottomRight: Radius.circular(
                          onToggleExpand != null ? 6 : 18,
                        ),
                      ),
                      side: BorderSide(
                        color: scheme.onPrimaryContainer.withValues(
                          alpha: 0.08,
                        ),
                      ),
                    ),
                    clipBehavior: Clip.antiAlias,
                    child: InkWell(
                      onTap: onOpenReader,
                      child: Padding(
                        padding: const EdgeInsets.fromLTRB(11, 6, 10, 6),
                        child: Row(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Icon(
                              Icons.menu_book_rounded,
                              size: 14,
                              color: scheme.onPrimaryContainer,
                            ),
                            const SizedBox(width: 4),
                            Text(
                              l10n.detail_read,
                              maxLines: 1,
                              style: textStyle?.copyWith(
                                color: scheme.onPrimaryContainer,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                  ),
                  if (onToggleExpand != null) ...[
                    const SizedBox(width: 2),
                    Material(
                      key: const ValueKey('ptilo_detail_expand_toggle_segment'),
                      color: expandBg,
                      shape: RoundedRectangleBorder(
                        borderRadius: const BorderRadius.only(
                          topLeft: Radius.circular(6),
                          bottomLeft: Radius.circular(6),
                          topRight: Radius.circular(18),
                          bottomRight: Radius.circular(18),
                        ),
                        side: BorderSide(
                          color: expandFg.withValues(alpha: 0.08),
                        ),
                      ),
                      clipBehavior: Clip.antiAlias,
                      child: InkWell(
                        onTap: onToggleExpand,
                        child: Padding(
                          padding: const EdgeInsets.fromLTRB(10, 6, 8, 6),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Text(
                                isExpanded ? l10n.collapse : '更多',
                                maxLines: 1,
                                style: textStyle?.copyWith(color: expandFg),
                              ),
                              const SizedBox(width: 2),
                              AnimatedRotation(
                                turns: isExpanded ? 0.5 : 0.0,
                                duration: VenireMotion.fastEffects,
                                curve: VenireMotion.standardSpatialCurve,
                                child: Icon(
                                  Icons.keyboard_arrow_up_rounded,
                                  size: 15,
                                  color: expandFg.withValues(alpha: 0.85),
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                  ],
                ],
              ),
              if (more != null) ...[const SizedBox(width: 4), more],
            ],
          ),
        ),
        if (extraActions.isNotEmpty)
          Padding(
            padding: const EdgeInsets.only(bottom: 4),
            child: Align(
              alignment: Alignment.centerRight,
              child: Wrap(
                key: const ValueKey('ptilo_detail_quick_strip_extra_actions'),
                spacing: 4,
                runSpacing: 4,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: extraActions,
              ),
            ),
          ),
      ],
    );
  }
}
