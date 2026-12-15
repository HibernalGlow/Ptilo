import 'package:flutter/material.dart';

import 'package:ptilo_flutter/shell/ptilo_page_badge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_customizer.dart';
import 'package:ptilo_flutter/shell/ptilo_ui_layout_mode.dart';
import 'package:venire_design_system/venire_design_system.dart';

const double kPtiloDesktopHeaderInset = 6;

/// 页面顶部功能区的静态上下文元数据，集中管理各页面的标题、合并行能力与默认品牌标题。
///
/// 新增页面或全局能力只需在此登记或扩展 [PtiloTopBarPageHost]，避免各页面散落重复样板代码。
@immutable
class PtiloTopBarPageDescriptor {
  const PtiloTopBarPageDescriptor({
    required this.pageId,
    this.supportsMergeRows = true,
    this.includeBubbleSlot = true,
  });

  final String pageId;
  final bool supportsMergeRows;
  final bool includeBubbleSlot;

  String get title => PtiloTopBarPageIds.labelOf(pageId);
}

/// 全局顶部功能区上下文注册表：按 `pageId` 切换页面配置与默认行为。
abstract final class PtiloTopBarContextRegistry {
  static const Map<String, PtiloTopBarPageDescriptor> _descriptors = {
    PtiloTopBarPageIds.recommend: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.recommend,
    ),
    PtiloTopBarPageIds.discover: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.discover,
    ),
    PtiloTopBarPageIds.following: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.following,
    ),
    PtiloTopBarPageIds.search: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.search,
    ),
    PtiloTopBarPageIds.archiveHome: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.archiveHome,
    ),
    PtiloTopBarPageIds.archiveFollowing: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.archiveFollowing,
      supportsMergeRows: false,
    ),
    PtiloTopBarPageIds.booruHome: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.booruHome,
    ),
    PtiloTopBarPageIds.quickReview: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.quickReview,
      supportsMergeRows: false,
    ),
    PtiloTopBarPageIds.ranking: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.ranking,
    ),
    PtiloTopBarPageIds.library: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.library,
    ),
    PtiloTopBarPageIds.keep: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.keep,
    ),
    PtiloTopBarPageIds.watchLater: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.watchLater,
    ),
    PtiloTopBarPageIds.stats: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.stats,
      supportsMergeRows: false,
    ),
    PtiloTopBarPageIds.downloads: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.downloads,
      supportsMergeRows: true,
    ),
    PtiloTopBarPageIds.me: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.me,
      supportsMergeRows: false,
    ),
    PtiloTopBarPageIds.settings: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.settings,
      supportsMergeRows: false,
    ),
    PtiloTopBarPageIds.artist: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.artist,
    ),
    PtiloTopBarPageIds.telegram: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.telegram,
    ),
    PtiloTopBarPageIds.x: PtiloTopBarPageDescriptor(
      pageId: PtiloTopBarPageIds.x,
    ),
  };

  static PtiloTopBarPageDescriptor resolve(String pageId) =>
      _descriptors[pageId] ?? PtiloTopBarPageDescriptor(pageId: pageId);

  /// 集中构建通用顶栏快捷动作目录，确保全应用所有页面共享一致的动作 ID 与默认排布。
  static List<PtiloHeaderActionSpec> buildGlobalActions({
    required String pageId,
    VoidCallback? onToggleUiMode,
    bool isMobileUi = true,
    VoidCallback? onSync,
    VoidCallback? onOpenSettings,
    VoidCallback? onOpenSearch,
    VoidCallback? onOpenQuickReview,
    VoidCallback? onRefresh,
    List<PtiloHeaderActionSpec> extraTopBarSpecs = const [],
  }) {
    final descriptor = resolve(pageId);
    final base = buildPtiloDefaultTopBarSpecs(
      onToggleUiMode: onToggleUiMode,
      isMobileUi: isMobileUi,
      onSync: onSync,
      onOpenSettings: onOpenSettings,
      onOpenSearch: onOpenSearch,
      onOpenQuickReview: onOpenQuickReview,
      onRefresh: onRefresh,
      includeBubbleSlot: descriptor.includeBubbleSlot,
    );
    if (extraTopBarSpecs.isEmpty) return base;
    final seen = {for (final s in base) s.id};
    return [
      ...base,
      for (final extra in extraTopBarSpecs)
        if (!seen.contains(extra.id)) extra,
    ];
  }

  /// 将任意泛型 Tab 选项映射为自定义器预览所需的整型索引 Tab。
  static List<PtiloHeaderTabOption<int>>? toPreviewTabs<T>(
    List<PtiloHeaderTabOption<T>>? tabs,
  ) {
    if (tabs == null || tabs.isEmpty) return null;
    return [
      for (var i = 0; i < tabs.length; i++)
        PtiloHeaderTabOption<int>(
          value: i,
          label: tabs[i].label,
          iconBuilder: tabs[i].iconBuilder,
          tooltip: tabs[i].tooltip,
        ),
    ];
  }

  /// 集中拉起顶部功能区自定义面板，统一参数约定，防止各页面漏传或写法不一致。
  static Future<void>? openCustomizer<T>(
    BuildContext context, {
    required PtiloSettingsStore? settingsStore,
    required String pageId,
    String? pageTitle,
    required List<PtiloHeaderActionSpec> topBarSpecs,
    List<PtiloHeaderActionSpec> pageActionSpecs = const [],
    List<PtiloHeaderTabOption<T>>? tabs,
    bool showBrandBarPreview = true,
    bool? supportsMergeRows,
    String? brandTitle,
    String? sectionHeaderTitle,
  }) {
    if (settingsStore == null) return null;
    final descriptor = resolve(pageId);
    final resolvedTitle = pageTitle ?? descriptor.title;
    return showPtiloTopBarCustomizer(
      context,
      settingsStore: settingsStore,
      pageId: pageId,
      pageTitle: resolvedTitle,
      topBarSpecs: topBarSpecs,
      pageActionSpecs: pageActionSpecs,
      sampleTabs: toPreviewTabs(tabs),
      showBrandBarPreview: showBrandBarPreview,
      supportsMergeRows: supportsMergeRows ?? descriptor.supportsMergeRows,
      brandTitle: brandTitle ?? resolvedTitle,
      sectionHeaderTitle: sectionHeaderTitle,
    );
  }
}

/// 统一的模块化顶部功能区宿主组件：
/// - 按 [pageId] 上下文自动读取并监听 [PtiloSettingsStore] 中的顶部功能区配置；
/// - 集中管理移动品牌顶栏（[PtiloMobileBrandTopBar]）、分段 Tab 与可自定义页面动作组（[PtiloUnifiedControlRow]）；
/// - 统一挂载长按 / 右键直达自定义面板与溢出菜单中的「自定义顶部功能区」入口。
class PtiloTopBarPageHost<T> extends StatelessWidget {
  const PtiloTopBarPageHost({
    super.key,
    required this.pageId,
    this.settingsStore,
    this.pageTitle,
    this.brandTitle,
    this.sectionHeaderTitle,
    this.showBrandBar = false,
    this.showControlRow = true,
    this.showBackButton = false,
    this.onBack,
    this.brandLeading,
    this.desktopLeading,
    this.desktopTrailing,
    this.topBarBubble,
    this.onSync,
    this.onOpenSettings,
    this.onOpenSearch,
    this.onSubmitSearch,
    this.onOpenQuickReview,
    this.onRefresh,
    this.extraTopBarSpecs = const [],
    this.tabs,
    this.selectedTab,
    this.onTabChanged,
    this.pageActionSpecs = const [],
    this.extraOverflowItems = const [],
    this.supportsMergeRows,
    this.showCustomizeInBrandOverflow,
    this.maxVisibleActions,
    this.tabHeight = kPtiloConnectedTabHeight,
    this.actionHeight = kPtiloConnectedTabHeight,
    this.actionSize = ConnectedButtonSize.s,
    this.brandRowSpacing = 8,
  });

  final String pageId;
  final PtiloSettingsStore? settingsStore;
  final String? pageTitle;
  final String? brandTitle;
  final String? sectionHeaderTitle;

  /// 是否在顶部渲染品牌/全局顶栏（通常移动端页面开启）。
  final bool showBrandBar;

  /// 是否渲染内置控制行；当页面自带定制标题/Tab 行时可设为 false，仅托管品牌顶栏与自定义面板。
  final bool showControlRow;

  /// 是否在品牌顶栏左侧行内显示返回按钮（不单开一行，替代品牌 Logo 或置于左侧内容前）。
  final bool showBackButton;

  /// 点击品牌顶栏行内返回按钮的回调。
  final VoidCallback? onBack;

  /// 品牌顶栏左侧内容。默认使用页面徽标和标题，返回按钮优先。
  final Widget? brandLeading;

  /// 非品牌顶栏模式下（如桌面端）控制行左侧的标题/锚点组件。
  final Widget? desktopLeading;

  /// 控制行最右侧附加组件（例如桌面端更多菜单）。
  final Widget? desktopTrailing;

  final Widget? topBarBubble;
  final VoidCallback? onSync;
  final VoidCallback? onOpenSettings;
  final VoidCallback? onOpenSearch;
  final ValueChanged<String>? onSubmitSearch;
  final VoidCallback? onOpenQuickReview;
  final VoidCallback? onRefresh;
  final List<PtiloHeaderActionSpec> extraTopBarSpecs;

  final List<PtiloHeaderTabOption<T>>? tabs;
  final T? selectedTab;
  final ValueChanged<T>? onTabChanged;
  final List<PtiloHeaderActionSpec> pageActionSpecs;
  final List<VenireMoreMenuItem> extraOverflowItems;
  final bool? supportsMergeRows;
  final bool? showCustomizeInBrandOverflow;
  final int? maxVisibleActions;
  final double tabHeight;
  final double actionHeight;
  final ConnectedButtonSize actionSize;
  final double brandRowSpacing;

  @override
  Widget build(BuildContext context) {
    final store = settingsStore;
    if (store == null) return _buildHost(context);
    return ListenableBuilder(
      listenable: store,
      builder: (context, _) => _buildHost(context),
    );
  }

  Widget _buildHost(BuildContext context) {
    final store = settingsStore;
    final descriptor = PtiloTopBarContextRegistry.resolve(pageId);
    final resolvedTitle = pageTitle ?? descriptor.title;
    final resolvedBrandTitle = brandTitle ?? resolvedTitle;
    final config = loadPtiloTopBarCustomization(store).resolveForPage(pageId);
    final uiModeScope = PtiloUiModeScope.maybeOf(context);

    final topBarSpecs = PtiloTopBarContextRegistry.buildGlobalActions(
      pageId: pageId,
      onToggleUiMode: uiModeScope?.onQuickToggle,
      isMobileUi: uiModeScope?.isMobileUi ?? true,
      onSync: onSync,
      onOpenSettings: onOpenSettings,
      onOpenSearch: onOpenSearch,
      onOpenQuickReview: onOpenQuickReview,
      onRefresh: onRefresh,
      extraTopBarSpecs: extraTopBarSpecs,
    );

    final hasTabs =
        tabs != null &&
        tabs!.isNotEmpty &&
        selectedTab != null &&
        onTabChanged != null;
    final hasPageActions =
        pageActionSpecs.isNotEmpty || extraOverflowItems.isNotEmpty;
    final hasControlRow = showControlRow && (hasTabs || hasPageActions);

    final VoidCallback? openCustomize = store == null
        ? null
        : () => PtiloTopBarContextRegistry.openCustomizer<T>(
            context,
            settingsStore: store,
            pageId: pageId,
            pageTitle: resolvedTitle,
            topBarSpecs: topBarSpecs,
            pageActionSpecs: pageActionSpecs,
            tabs: tabs,
            showBrandBarPreview: showBrandBar,
            supportsMergeRows: supportsMergeRows,
            brandTitle: resolvedBrandTitle,
            sectionHeaderTitle: sectionHeaderTitle,
          );

    final inlineBackButton = (showBackButton && onBack != null)
        ? IconButton.filledTonal(
            key: const ValueKey('ptilo_top_bar_back_button'),
            visualDensity: VisualDensity.compact,
            constraints: const BoxConstraints.tightFor(width: 34, height: 34),
            padding: EdgeInsets.zero,
            onPressed: onBack,
            icon: const GlyphIcon(AppGlyphs.arrowBack, size: 17),
            tooltip: '返回',
          )
        : null;
    final resolvedBrandLeading = brandLeading != null
        ? (inlineBackButton != null
              ? Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    inlineBackButton,
                    const SizedBox(width: 8),
                    Flexible(child: brandLeading!),
                  ],
                )
              : brandLeading!)
        : Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (inlineBackButton != null) ...[
                inlineBackButton,
                const SizedBox(width: 8),
              ] else if (desktopLeading == null &&
                  pageId != PtiloTopBarPageIds.quickReview) ...[
                PtiloPageBadge(pageId, size: 30),
                const SizedBox(width: 8),
              ],
              Flexible(
                child: Text(
                  resolvedBrandTitle,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ),
            ],
          );

    final brandBarWidget = showBrandBar
        ? PtiloMobileBrandTopBar(
            config: config,
            actionSpecs: topBarSpecs,
            workspaceBubble: topBarBubble,
            onOpenSearch: onOpenSearch,
            onSubmitSearch: onSubmitSearch,
            onOpenCustomize: openCustomize,
            showCustomizeInOverflow:
                showCustomizeInBrandOverflow ?? !hasControlRow,
            leading: resolvedBrandLeading,
          )
        : null;

    Widget? controlRowWidget;
    final leadingInlineBack = !showBrandBar ? inlineBackButton : null;
    final Widget? mergedLeading = switch ((leadingInlineBack, desktopLeading)) {
      (final Widget back, final Widget lead) => Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          back,
          const SizedBox(width: 8),
          Flexible(child: lead),
        ],
      ),
      (final Widget back, null) => back,
      (null, final Widget lead) => lead,
      (null, null) => null,
    };

    final titleWidth = switch (pageId) {
      PtiloTopBarPageIds.keep ||
      PtiloTopBarPageIds.watchLater ||
      PtiloTopBarPageIds.downloads => 144.0,
      PtiloTopBarPageIds.following ||
      PtiloTopBarPageIds.stats => 144.0,
      _ => 96.0,
    };
    final minLeadingWidth = titleWidth + (leadingInlineBack == null ? 0 : 42);
    if (hasControlRow) {
      // 当页面动作组已存在且桌面尾部也是「更多操作」菜单按钮时，自动合并进单一溢出菜单，
      // 消除并排两个「···」「⋮」更多操作按钮，并保留原 key 以兼容测试与无障碍定位。
      final trailingMoreButton =
          hasPageActions && desktopTrailing is VenireMoreMenuButton
          ? desktopTrailing! as VenireMoreMenuButton
          : null;
      final mergedOverflowItems = trailingMoreButton != null
          ? <VenireMoreMenuItem>[
              ...extraOverflowItems,
              ...trailingMoreButton.itemsBuilder(context),
            ]
          : extraOverflowItems;
      final effectiveTrailing = trailingMoreButton != null
          ? null
          : desktopTrailing;

      controlRowWidget = PtiloUnifiedControlRow<T>(
        config: config,
        actionSpecs: pageActionSpecs,
        leading: mergedLeading,
        minLeadingWidth: minLeadingWidth,
        trailing: effectiveTrailing,
        tabs: hasTabs ? tabs : null,
        selectedTab: hasTabs ? selectedTab : null,
        onTabChanged: hasTabs ? onTabChanged : null,
        extraOverflowItems: mergedOverflowItems,
        overflowKey: trailingMoreButton?.key,
        onOpenCustomize: openCustomize,
        tabHeight: tabHeight,
        actionHeight: actionHeight,
        actionSize: actionSize,
        maxVisibleActions: maxVisibleActions,
      );
      if (openCustomize != null) {
        controlRowWidget = GestureDetector(
          behavior: HitTestBehavior.translucent,
          onLongPress: openCustomize,
          onSecondaryTap: openCustomize,
          child: controlRowWidget,
        );
      }
    } else if (mergedLeading != null || desktopTrailing != null) {
      controlRowWidget = VenireAdaptiveMergeBar(
        leading: mergedLeading,
        minLeadingWidth: minLeadingWidth,
        trailing: desktopTrailing,
        mergeRows: true,
        spacing: 8,
      );
    }

    if (brandBarWidget != null && controlRowWidget != null) {
      return Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          brandBarWidget,
          SizedBox(height: brandRowSpacing),
          controlRowWidget,
        ],
      );
    }
    return brandBarWidget ?? controlRowWidget ?? const SizedBox.shrink();
  }
}
