import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'translation/ptilo_detail_translation_scope.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_cards.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_more_menu.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_toolbar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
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
    final rawTitle = artwork.title.trim();
    final rawAuthor = artwork.artistName.trim();
    final title = rawTitle.isEmpty
        ? context.t.ptilo.detail_untitled
        : PtiloDetailTranslationScope.display(context, rawTitle, kind: PtiloTranslationContext.title);
    final author = rawAuthor.isEmpty
        ? context.t.ptilo.artist_homepage
        : PtiloDetailTranslationScope.display(
            context,
            rawAuthor, kind: PtiloTranslationContext.author,
            separator: ' / ',
          );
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
                          isThumbnail: true,
                          decodeLogicalWidth: 48,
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

/// 作品详情页窗口/模式控制按钮组（仅收纳「固定·悬浮 / 转为悬浮气泡 / 展开方式 / 弹幕 / 关闭 / 自定义」）：
/// - 保持原第一行「作者·推荐 / 阅读 / 更多」胶囊独立完整，绝不强行合并进同一 ConnectedButtonGroup；
/// - 支持按 `PtiloDetailZoneConfig` 自定义排序与显示/更多/隐藏。
class PtiloDetailUnifiedToolbar extends StatelessWidget {
  const PtiloDetailUnifiedToolbar({
    super.key,
    required this.config,
    required this.presentationStyle,
    required this.sidebarSide,
    required this.sidebarPinned,
    this.onOpenReader,
    this.onOpenArtist,
    this.onTogglePinned,
    this.onPinToBubble,
    this.onChangeStyle,
    this.onToggleExpand,
    this.onToggleDanmaku,
    this.onClose,
    this.onCollapseSide,
    this.onCustomize,
    this.isSideDrawerOpen = false,
    this.isExpanded = false,
    this.danmakuEnabled = false,
    this.showArtistDrawerAction = false,
    this.showOverflowMenu = true,
    this.moreMenuItemsBuilder,
    this.previewOnly = false,
  });

  final PtiloDetailZoneConfig config;
  final PtiloDetailPresentationStyle presentationStyle;
  final PtiloDetailSidebarSide sidebarSide;
  final bool sidebarPinned;
  final VoidCallback? onOpenReader;
  final VoidCallback? onOpenArtist;
  final VoidCallback? onTogglePinned;
  final VoidCallback? onPinToBubble;
  final void Function(PtiloDetailPresentationStyle, PtiloDetailSidebarSide)?
  onChangeStyle;
  final VoidCallback? onToggleExpand;
  final VoidCallback? onToggleDanmaku;
  final VoidCallback? onClose;
  final VoidCallback? onCollapseSide;
  final VoidCallback? onCustomize;
  final bool isSideDrawerOpen;
  final bool isExpanded;
  final bool danmakuEnabled;
  final bool showArtistDrawerAction;
  final bool showOverflowMenu;
  final List<VenireMoreMenuItem> Function(BuildContext context)?
  moreMenuItemsBuilder;
  final bool previewOnly;

  /// 构建因配置设为「更多」而溢出到菜单中的窗口控制项，供外层 `⋮` 菜单复用。
  static List<VenireMoreMenuItem> buildOverflowItems({
    required PtiloDetailZoneConfig config,
    required PtiloDetailPresentationStyle presentationStyle,
    required PtiloDetailSidebarSide sidebarSide,
    required bool sidebarPinned,
    required bool danmakuEnabled,
    VoidCallback? onTogglePinned,
    VoidCallback? onPinToBubble,
    void Function(PtiloDetailPresentationStyle, PtiloDetailSidebarSide)?
    onChangeStyle,
    VoidCallback? onToggleDanmaku,
    VoidCallback? onClose,
    VoidCallback? onCustomize,
    bool previewOnly = false,
  }) {
    final overflowItems = <VenireMoreMenuItem>[];
    final isSidePanel =
        presentationStyle == PtiloDetailPresentationStyle.sidePanel;
    for (final rule in config.normalizedToolbarRules()) {
      if (rule.placement != PtiloHeaderItemPlacement.overflow) continue;
      switch (rule.id) {
        case PtiloDetailToolbarActionIds.pin:
          if (!isSidePanel || onTogglePinned == null) break;
          final tip = sidebarPinned ? '取消固定（切换为悬浮侧栏）' : '固定侧栏';
          overflowItems.add(
            VenireMoreMenuItem(
              key: const ValueKey('ptilo_detail_pin_toggle'),
              icon: sidebarPinned
                  ? Icons.push_pin_rounded
                  : Icons.push_pin_outlined,
              label: tip,
              checked: sidebarPinned,
              onPressed: previewOnly ? () {} : onTogglePinned,
            ),
          );
        case PtiloDetailToolbarActionIds.bubble:
          if (onPinToBubble == null) break;
          overflowItems.add(
            VenireMoreMenuItem(
              key: const ValueKey('ptilo_detail_pop_out_bubble_btn'),
              icon: Icons.bubble_chart_outlined,
              label: '转为悬浮气泡',
              onPressed: previewOnly ? () {} : onPinToBubble,
            ),
          );
        case PtiloDetailToolbarActionIds.layout:
          if (onChangeStyle == null) break;
          overflowItems.add(
            VenireMoreMenuItem(
              key: const ValueKey('detail_more_cycle_layout'),
              icon: PtiloDetailStyleSwitcher.activeIconFor(
                presentationStyle,
                sidebarSide,
              ),
              label: '切换展开方式',
              detail: PtiloDetailStyleSwitcher.activeLabelFor(
                presentationStyle,
                sidebarSide,
              ),
              onPressed: previewOnly
                  ? () {}
                  : () {
                      final next = switch (presentationStyle) {
                        PtiloDetailPresentationStyle.floatingCenter =>
                          PtiloDetailPresentationStyle.sidePanel,
                        PtiloDetailPresentationStyle.sidePanel =>
                          PtiloDetailPresentationStyle.domeSheet,
                        PtiloDetailPresentationStyle.domeSheet =>
                          PtiloDetailPresentationStyle.floatingCenter,
                      };
                      onChangeStyle(next, sidebarSide);
                    },
            ),
          );
        case PtiloDetailToolbarActionIds.danmaku:
          if (onToggleDanmaku == null) break;
          overflowItems.add(
            VenireMoreMenuItem(
              key: const ValueKey('detail_more_toggle_danmaku'),
              icon: danmakuEnabled
                  ? Icons.subtitles_rounded
                  : Icons.subtitles_off_rounded,
              label: danmakuEnabled ? '关闭画布弹幕' : '开启画布弹幕',
              checked: danmakuEnabled,
              onPressed: previewOnly ? () {} : onToggleDanmaku,
            ),
          );
        case PtiloDetailToolbarActionIds.close:
          if (onClose == null) break;
          overflowItems.add(
            VenireMoreMenuItem(
              key: const ValueKey('ptilo_detail_top_close_btn'),
              icon: Icons.close_rounded,
              label: '关闭详情',
              onPressed: previewOnly ? () {} : onClose,
            ),
          );
        case PtiloDetailToolbarActionIds.customize:
          if (onCustomize == null) break;
          overflowItems.add(
            VenireMoreMenuItem(
              key: const ValueKey('ptilo_detail_toolbar_customize_btn'),
              icon: Icons.dock_rounded,
              label: '自定义详情页工具区',
              onPressed: previewOnly ? () {} : onCustomize,
            ),
          );
      }
    }
    return overflowItems;
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.t.ptilo;
    final effectiveStyle = effectivePtiloDetailPresentationStyle(
      context,
      presentationStyle,
    );
    final compact = config.compactButtons;
    final height = compact ? 28.0 : 30.0;
    final rules = config.normalizedToolbarRules();

    final visibleItems = <ConnectedButtonItem>[];
    final isSidePanel =
        effectiveStyle == PtiloDetailPresentationStyle.sidePanel;

    for (final rule in rules) {
      if (rule.placement != PtiloHeaderItemPlacement.visible) continue;

      switch (rule.id) {
        case PtiloDetailToolbarActionIds.pin:
          if (!isSidePanel || onTogglePinned == null) break;
          final label = sidebarPinned ? '已固定' : '悬浮';
          final tip = sidebarPinned ? '取消固定（切换为悬浮侧栏）' : '固定侧栏';
          final icon = sidebarPinned
              ? Icons.push_pin_rounded
              : Icons.push_pin_outlined;
          visibleItems.add(
            ConnectedButtonItem(
              key: const ValueKey('ptilo_detail_pin_toggle'),
              icon: VenireAutoGlyphIcon.fromIconData(icon),
              label: compact ? null : Text(label),
              tooltip: tip,
              overflowLabel: tip,
              selected: sidebarPinned,
              onPressed: previewOnly ? () {} : onTogglePinned,
            ),
          );

        case PtiloDetailToolbarActionIds.bubble:
          if (onPinToBubble == null) break;
          visibleItems.add(
            ConnectedButtonItem(
              key: const ValueKey('ptilo_detail_pop_out_bubble_btn'),
              icon: const GlyphIcon(AppGlyphs.apps),
              tooltip: '转为悬浮气泡',
              overflowLabel: '转为悬浮气泡',
              onPressed: previewOnly ? () {} : onPinToBubble,
            ),
          );

        case PtiloDetailToolbarActionIds.layout:
          if (onChangeStyle == null) break;
          visibleItems.add(
            PtiloDetailStyleSwitcher.buildConnectedItem(
              presentationStyle: effectiveStyle,
              sidebarSide: sidebarSide,
              onChangeStyle: previewOnly ? (_, _) {} : onChangeStyle!,
            ),
          );

        case PtiloDetailToolbarActionIds.danmaku:
          if (onToggleDanmaku == null) break;
          final icon = danmakuEnabled
              ? Icons.subtitles_rounded
              : Icons.subtitles_off_rounded;
          final label = danmakuEnabled ? '关闭画布弹幕' : '开启画布弹幕';
          visibleItems.add(
            ConnectedButtonItem(
              key: const ValueKey('ptilo_detail_toolbar_danmaku_btn'),
              icon: VenireAutoGlyphIcon.fromIconData(icon),
              tooltip: label,
              overflowLabel: label,
              selected: danmakuEnabled,
              onPressed: previewOnly ? () {} : onToggleDanmaku,
            ),
          );

        case PtiloDetailToolbarActionIds.close:
          if (onClose == null) break;
          visibleItems.add(
            ConnectedButtonItem(
              key: const ValueKey('ptilo_detail_top_close_btn'),
              icon: const GlyphIcon(AppGlyphs.close),
              tooltip: l10n.detail_close,
              overflowLabel: l10n.detail_close,
              onPressed: previewOnly ? () {} : onClose,
            ),
          );

        case PtiloDetailToolbarActionIds.customize:
          if (onCustomize == null) break;
          visibleItems.add(
            ConnectedButtonItem(
              key: const ValueKey('ptilo_detail_toolbar_customize_btn'),
              icon: const GlyphIcon(AppGlyphs.layoutTabs),
              tooltip: '自定义详情页工具区',
              overflowLabel: '自定义详情页工具区',
              onPressed: previewOnly ? () {} : onCustomize,
            ),
          );
      }
    }

    if (onCollapseSide != null) {
      visibleItems.add(
        ConnectedButtonItem(
          key: const ValueKey('ptilo_detail_collapse_side_btn'),
          icon: const GlyphIcon(AppGlyphs.chevronForward),
          tooltip: l10n.collapse,
          overflowLabel: l10n.collapse,
          onPressed: previewOnly ? () {} : onCollapseSide,
        ),
      );
    }

    final overflowItems = showOverflowMenu
        ? buildOverflowItems(
            config: config,
            presentationStyle: presentationStyle,
            sidebarSide: sidebarSide,
            sidebarPinned: sidebarPinned,
            danmakuEnabled: danmakuEnabled,
            onTogglePinned: onTogglePinned,
            onPinToBubble: onPinToBubble,
            onChangeStyle: onChangeStyle,
            onToggleDanmaku: onToggleDanmaku,
            onClose: onClose,
            onCustomize: onCustomize,
            previewOnly: previewOnly,
          )
        : const <VenireMoreMenuItem>[];

    final extraMore = showOverflowMenu
        ? (moreMenuItemsBuilder?.call(context) ?? const <VenireMoreMenuItem>[])
        : const <VenireMoreMenuItem>[];
    final mergedOverflow = <VenireMoreMenuItem>[
      ...overflowItems,
      if (extraMore.isNotEmpty) ...[
        if (overflowItems.isNotEmpty)
          VenireMoreMenuItem(
            key: extraMore.first.key,
            icon: extraMore.first.icon,
            label: extraMore.first.label,
            subtitle: extraMore.first.subtitle,
            detail: extraMore.first.detail,
            checked: extraMore.first.checked,
            dividerBefore: true,
            onPressed: extraMore.first.onPressed,
          )
        else
          extraMore.first,
        ...extraMore.skip(1),
      ],
    ];

    if (visibleItems.isEmpty && mergedOverflow.isEmpty) {
      return const SizedBox.shrink();
    }

    final group = ConnectedButtonGroup(
      key: const ValueKey('ptilo_detail_unified_toolbar_group'),
      size: ConnectedButtonSize.xs,
      height: height,
      autoOverflow: showOverflowMenu,
      overflowKey: showOverflowMenu
          ? const ValueKey('ptilo_detail_more_menu')
          : null,
      overflowTooltip: l10n.more_actions,
      overflowMenuItems: mergedOverflow,
      items: visibleItems,
    );

    if (onCustomize == null || previewOnly) return group;
    return GestureDetector(
      behavior: HitTestBehavior.translucent,
      onLongPress: onCustomize,
      child: group,
    );
  }
}

/// 1:1 复刻 CMP `SpatialGestureActionDock`：
/// - 顶部居中可变形拖动手柄（36dp ↔ 44dp，展开态主色高亮）；
/// - 第一行始终保留原版 M3E 视觉排布：左侧独立色调胶囊「作者·推荐 ›」↔「‹ 收起侧栏」，
///   右侧相连双段胶囊「阅读」+「更多 ⌃ / 收起 ⌄」以及「⋮」更多菜单；
/// - 传入 `toolbarConfig` 时，原悬浮顶栏的「固定 / 气泡 / 展开方式」等窗口控制按钮
///   作为独立紧凑按钮组置于下方，不与第一行强行合并。
class PtiloDetailQuickStripRow extends StatelessWidget {
  const PtiloDetailQuickStripRow({
    super.key,
    required this.onOpenArtist,
    required this.onOpenReader,
    this.onMore,
    this.onToggleExpand,
    this.moreMenuBuilder,
    this.moreMenuItemsBuilder,
    this.moreContextMenuBuilder,
    this.onSelectMoreAction,
    this.showDragHandle = true,
    this.isSideDrawerOpen = false,
    this.isExpanded = false,
    this.extraActions = const <Widget>[],
    this.toolbarConfig,
    this.presentationStyle,
    this.sidebarSide,
    this.sidebarPinned = true,
    this.danmakuEnabled = false,
    this.onTogglePinned,
    this.onPinToBubble,
    this.onChangeStyle,
    this.onToggleDanmaku,
    this.onClose,
    this.onCustomize,
    this.previewOnly = false,
  });

  final VoidCallback onOpenArtist;
  final VoidCallback onOpenReader;
  final VoidCallback? onMore;
  final VoidCallback? onToggleExpand;
  final PopupMenuItemBuilder<String>? moreMenuBuilder;
  final List<VenireMoreMenuItem> Function(BuildContext context)?
  moreMenuItemsBuilder;
  final PtiloDetailMoreMenuSpec Function(BuildContext context)?
  moreContextMenuBuilder;
  final ValueChanged<String>? onSelectMoreAction;
  final bool showDragHandle;
  final bool isSideDrawerOpen;
  final bool isExpanded;
  final List<Widget> extraActions;
  final PtiloDetailZoneConfig? toolbarConfig;
  final PtiloDetailPresentationStyle? presentationStyle;
  final PtiloDetailSidebarSide? sidebarSide;
  final bool sidebarPinned;
  final bool danmakuEnabled;
  final VoidCallback? onTogglePinned;
  final VoidCallback? onPinToBubble;
  final void Function(PtiloDetailPresentationStyle, PtiloDetailSidebarSide)?
  onChangeStyle;
  final VoidCallback? onToggleDanmaku;
  final VoidCallback? onClose;
  final VoidCallback? onCustomize;
  final bool previewOnly;

  @override
  Widget build(BuildContext context) {
    final l10n = context.t.ptilo;
    final scheme = Theme.of(context).colorScheme;
    final effectivePresentationStyle = presentationStyle == null
        ? null
        : effectivePtiloDetailPresentationStyle(context, presentationStyle!);
    final effectiveShowHandle =
        showDragHandle && (toolbarConfig?.showDragHandle ?? true);
    final hasWindowToolbar =
        toolbarConfig != null &&
        presentationStyle != null &&
        sidebarSide != null;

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

    List<VenireMoreMenuItem> buildCombinedMoreItems(BuildContext ctx) {
      final windowOverflow = hasWindowToolbar
          ? PtiloDetailUnifiedToolbar.buildOverflowItems(
              config: toolbarConfig!,
              presentationStyle: effectivePresentationStyle!,
              sidebarSide: sidebarSide!,
              sidebarPinned: sidebarPinned,
              danmakuEnabled: danmakuEnabled,
              onTogglePinned: onTogglePinned,
              onPinToBubble: onPinToBubble,
              onChangeStyle: onChangeStyle,
              onToggleDanmaku: onToggleDanmaku,
              onClose: onClose,
              onCustomize: onCustomize,
              previewOnly: previewOnly,
            )
          : const <VenireMoreMenuItem>[];
      final base = moreMenuItemsBuilder?.call(ctx) ?? const [];
      if (windowOverflow.isEmpty) return base;
      if (base.isEmpty) return windowOverflow;
      return [
        ...windowOverflow,
        VenireMoreMenuItem(
          key: base.first.key,
          icon: base.first.icon,
          label: base.first.label,
          subtitle: base.first.subtitle,
          detail: base.first.detail,
          checked: base.first.checked,
          dividerBefore: true,
          onPressed: base.first.onPressed,
        ),
        ...base.skip(1),
      ];
    }

    final textStyle = Theme.of(context).textTheme.labelMedium
        ?.copyWith(fontWeight: FontWeight.w700);
    final more = moreContextMenuBuilder != null
        ? Builder(
            builder: (ctx) {
              final spec = moreContextMenuBuilder!(ctx);
              return VenireContextMenuButton(
                key: const ValueKey('ptilo_detail_more_menu'),
                tooltip: l10n.more_actions,
                definitionBuilder: (_) => spec.definition,
                viewOfBuilder: (_) => spec.viewOf,
                layoutBuilder: (_) => spec.layout,
                onCustomize: spec.onCustomize,
                customizeLabel: spec.customizeLabel,
                size: 32,
              );
            },
          )
        : (moreMenuItemsBuilder != null || hasWindowToolbar)
        ? VenireMoreMenuButton(
            key: const ValueKey('ptilo_detail_more_menu'),
            tooltip: l10n.more_actions,
            itemsBuilder: buildCombinedMoreItems,
            size: 32,
          )
        : onMore != null
        ? IconButton.filledTonal(
            onPressed: onMore,
            tooltip: l10n.more_actions,
            icon: const GlyphIcon(AppGlyphs.moreCircle),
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

    final inlineWindowActions = <Widget>[
      if (hasWindowToolbar)
        PtiloDetailUnifiedToolbar(
          config: toolbarConfig!,
          presentationStyle: presentationStyle!,
          sidebarSide: sidebarSide!,
          sidebarPinned: sidebarPinned,
          onTogglePinned: onTogglePinned,
          onPinToBubble: onPinToBubble,
          onChangeStyle: onChangeStyle,
          onToggleDanmaku: onToggleDanmaku,
          onClose: onClose,
          onCustomize: onCustomize,
          danmakuEnabled: danmakuEnabled,
          showOverflowMenu: false,
          previewOnly: previewOnly,
        ),
      ...extraActions,
    ];

    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        if (effectiveShowHandle)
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
              ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 124),
                child: AnimatedContainer(
                  duration: VenireMotion.fastEffects,
                  curve: VenireMotion.standardSpatialCurve,
                  decoration: BoxDecoration(
                    color: authorBg,
                    borderRadius: BorderRadius.circular(
                      isSideDrawerOpen ? 12 : 18,
                    ),
                    border: Border.all(color: authorFg.withValues(alpha: 0.10)),
                  ),
                  clipBehavior: Clip.antiAlias,
                  child: InkWell(
                    onTap: previewOnly ? () {} : onOpenArtist,
                    child: Padding(
                      padding: const EdgeInsets.fromLTRB(10, 6, 8, 6),
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          if (isSideDrawerOpen)
                            GlyphIcon(
                              AppGlyphs.chevronBack,
                              size: 15,
                              color: authorFg,
                            )
                          else
                            GlyphIcon(
                              AppGlyphs.account,
                              fill: 1.0,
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
                            GlyphIcon(
                              AppGlyphs.chevronForward,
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
              Expanded(
                child: inlineWindowActions.isEmpty
                    ? const SizedBox.shrink()
                    : Align(
                        alignment: Alignment.centerRight,
                        child: SingleChildScrollView(
                          key: const ValueKey(
                            'ptilo_detail_quick_strip_extra_actions',
                          ),
                          scrollDirection: Axis.horizontal,
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              for (
                                var i = 0;
                                i < inlineWindowActions.length;
                                i++
                              ) ...[
                                if (i > 0) const SizedBox(width: 4),
                                inlineWindowActions[i],
                              ],
                            ],
                          ),
                        ),
                      ),
              ),
              const SizedBox(width: 6),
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
                      onTap: previewOnly ? () {} : onOpenReader,
                      child: Padding(
                        padding: const EdgeInsets.fromLTRB(11, 6, 10, 6),
                        child: Row(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            GlyphIcon(
                              AppGlyphs.openBook,
                              fill: 1.0,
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
                        onTap: previewOnly ? () {} : onToggleExpand,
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
                                child: GlyphIcon(
                                  AppGlyphs.chevronUp,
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
      ],
    );
  }
}
