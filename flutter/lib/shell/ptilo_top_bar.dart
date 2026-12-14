import 'package:flutter/material.dart';

import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_sync_action.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 顶部功能区中任意可自定义按钮的描述模型。
class PtiloHeaderActionSpec {
  const PtiloHeaderActionSpec({
    required this.id,
    required this.label,
    required this.icon,
    this.tooltip,
    this.buttonLabel,
    this.selected = false,
    this.enabled = true,
    this.onPressed,
    this.onLongPressAnchored,
    this.defaultPlacement = PtiloHeaderItemPlacement.visible,
    this.isSlotPlaceholder = false,
    this.key,
  });

  final String id;
  final String label;
  final Widget icon;
  final String? tooltip;

  /// 仅当按钮在展开形态需要同时显示文案时使用（默认 null 即图标按钮）。
  final Widget? buttonLabel;
  final bool selected;
  final bool enabled;
  final VoidCallback? onPressed;
  final void Function(Rect? Function() anchorOf)? onLongPressAnchored;
  final PtiloHeaderItemPlacement defaultPlacement;

  /// 标记为动态虚位（如工作区气泡槽位），仅支持显示/隐藏与排序，不进入「更多」菜单。
  final bool isSlotPlaceholder;
  final Key? key;
}

/// 分段 Tab 项描述（支持展开 / 紧凑 / 仅选中展开三种自适应形态）。
class PtiloHeaderTabOption<T> {
  const PtiloHeaderTabOption({
    required this.value,
    required this.label,
    required this.iconBuilder,
    this.tooltip,
    this.key,
  });

  final T value;
  final String label;
  final Widget Function(bool selected) iconBuilder;
  final String? tooltip;
  final Key? key;
}

/// 构造可自定义位置与显隐的「自定义顶部功能区」动作项。
PtiloHeaderActionSpec buildPtiloCustomizeActionSpec({
  VoidCallback? onOpenCustomize,
  PtiloHeaderItemPlacement defaultPlacement = PtiloHeaderItemPlacement.overflow,
}) => PtiloHeaderActionSpec(
  id: PtiloTopBarActionIds.customize,
  label: '自定义顶部功能区',
  tooltip: '自定义顶部功能区',
  icon: const GlyphIcon(AppGlyphs.sliders, size: 17),
  onPressed: onOpenCustomize,
  defaultPlacement: defaultPlacement,
);

/// 构造顶栏右上角通用快捷动作目录（不同页面可按需传入回调，缺省动作自动忽略）。
List<PtiloHeaderActionSpec> buildPtiloDefaultTopBarSpecs({
  VoidCallback? onToggleUiMode,
  bool isMobileUi = true,
  VoidCallback? onSync,
  VoidCallback? onOpenSettings,
  VoidCallback? onOpenSearch,
  VoidCallback? onOpenQuickReview,
  VoidCallback? onRefresh,
  bool includeBubbleSlot = true,
}) => [
  if (includeBubbleSlot)
    const PtiloHeaderActionSpec(
      id: PtiloTopBarActionIds.bubble,
      label: '工作区气泡（虚位）',
      icon: GlyphIcon(AppGlyphs.apps, fill: 1.0, size: 17),
      tooltip: '当气泡摆位设为「嵌入顶部功能区」时在此位置展示',
      defaultPlacement: PtiloHeaderItemPlacement.visible,
      isSlotPlaceholder: true,
    ),
  if (onToggleUiMode != null)
    PtiloHeaderActionSpec(
      id: PtiloTopBarActionIds.uiMode,
      key: const ValueKey('ptilo_top_bar_ui_mode_toggle'),
      label: isMobileUi ? '切换桌面端 UI' : '切换移动端 UI',
      icon: const GlyphIcon(AppGlyphs.devices, size: 17),
      tooltip: isMobileUi ? '切换桌面端 UI' : '切换移动端 UI',
      onPressed: onToggleUiMode,
      defaultPlacement: PtiloHeaderItemPlacement.visible,
    ),
  if (onSync != null)
    PtiloHeaderActionSpec(
      id: PtiloTopBarActionIds.sync,
      label: t.ptilo.cloud_sync,
      icon: const PtiloSyncActionGlyph(size: 17),
      tooltip: t.ptilo.cloud_sync,
      onPressed: onSync,
      defaultPlacement: PtiloHeaderItemPlacement.visible,
    ),
  if (onOpenSettings != null)
    PtiloHeaderActionSpec(
      id: PtiloTopBarActionIds.settings,
      label: t.ptilo.settings,
      icon: PtiloVectorIcon(PtiloVectorIconData.settings, size: 17),
      tooltip: t.ptilo.settings,
      onPressed: onOpenSettings,
      defaultPlacement: PtiloHeaderItemPlacement.visible,
    ),
  if (onOpenSearch != null)
    PtiloHeaderActionSpec(
      id: PtiloTopBarActionIds.search,
      label: t.ptilo.search,
      icon: PtiloVectorIcon(PtiloVectorIconData.search, size: 17),
      tooltip: t.ptilo.search,
      onPressed: onOpenSearch,
      defaultPlacement: PtiloHeaderItemPlacement.hidden,
    ),
  if (onOpenQuickReview != null)
    PtiloHeaderActionSpec(
      id: PtiloTopBarActionIds.quickReview,
      label: t.ptilo.quick_review,
      icon: PtiloVectorIcon(PtiloVectorIconData.play, size: 17),
      tooltip: t.ptilo.quick_review,
      onPressed: onOpenQuickReview,
      defaultPlacement: PtiloHeaderItemPlacement.hidden,
    ),
  if (onRefresh != null)
    PtiloHeaderActionSpec(
      id: PtiloTopBarActionIds.refresh,
      label: t.ptilo.refresh,
      icon: PtiloVectorIcon(PtiloVectorIconData.refresh, size: 17),
      tooltip: t.ptilo.refresh,
      onPressed: onRefresh,
      defaultPlacement: PtiloHeaderItemPlacement.hidden,
    ),
];

/// 支持「展开 / 紧凑 / 仅选中展开」三种形态的自适应分段 Tab 组。
class PtiloAdaptiveSegmentedTabs<T> extends StatelessWidget {
  const PtiloAdaptiveSegmentedTabs({
    super.key,
    required this.options,
    required this.selected,
    required this.onChanged,
    this.mode = PtiloTopBarTabMode.expanded,
    this.size = ConnectedButtonSize.s,
    this.height = kPtiloConnectedTabHeight,
    this.spacing = 2.0,
  });

  final List<PtiloHeaderTabOption<T>> options;
  final T selected;
  final ValueChanged<T> onChanged;
  final PtiloTopBarTabMode mode;
  final ConnectedButtonSize size;
  final double height;
  final double spacing;

  @override
  Widget build(BuildContext context) {
    return ConnectedButtonGroup.singleSelect<T>(
      size: size,
      height: height,
      spacing: spacing,
      selected: selected,
      options: [
        for (final opt in options)
          () {
            final isSelected = opt.value == selected;
            final showLabel = switch (mode) {
              PtiloTopBarTabMode.expanded => true,
              PtiloTopBarTabMode.compact => false,
              PtiloTopBarTabMode.selectedOnly => isSelected,
            };
            return ConnectedButtonOption<T>(
              key: opt.key,
              value: opt.value,
              icon: opt.iconBuilder(isSelected),
              label: showLabel ? Text(opt.label, maxLines: 1) : null,
              tooltip: showLabel ? null : (opt.tooltip ?? opt.label),
            );
          }(),
      ],
      onChanged: onChanged,
    );
  }
}

/// 按 [PtiloHeaderItemRule] 自动分流「显示 / 更多菜单 / 隐藏」的连续按钮组。
class PtiloCustomizableActionGroup extends StatelessWidget {
  const PtiloCustomizableActionGroup({
    super.key,
    required this.specs,
    required this.rules,
    this.extraOverflowItems = const [],
    this.onOpenCustomize,
    this.size = ConnectedButtonSize.s,
    this.height = kPtiloConnectedTabHeight,
    this.spacing = 2.0,
    this.autoOverflow = true,
    this.maxVisibleItems,
    this.overflowTooltip,
    this.overflowKey,
    this.showCustomizeInOverflow = true,
  });

  final List<PtiloHeaderActionSpec> specs;
  final List<PtiloHeaderItemRule> rules;
  final List<VenireMoreMenuItem> extraOverflowItems;
  final VoidCallback? onOpenCustomize;
  final ConnectedButtonSize size;
  final double height;
  final double spacing;
  final bool autoOverflow;
  final int? maxVisibleItems;
  final String? overflowTooltip;
  final Key? overflowKey;
  final bool showCustomizeInOverflow;

  @override
  Widget build(BuildContext context) {
    final effectiveSpecs =
        showCustomizeInOverflow &&
            onOpenCustomize != null &&
            !specs.any((s) => s.id == PtiloTopBarActionIds.customize)
        ? [
            ...specs,
            buildPtiloCustomizeActionSpec(
              onOpenCustomize: onOpenCustomize,
              defaultPlacement: PtiloHeaderItemPlacement.overflow,
            ),
          ]
        : specs;
    final specById = {for (final s in effectiveSpecs) s.id: s};
    final normalized = const PtiloTopBarZoneConfig().normalizedRules(
      configured: rules,
      available: [
        for (final s in effectiveSpecs)
          (id: s.id, defaultPlacement: s.defaultPlacement),
      ],
    );

    final visibleItems = <ConnectedButtonItem>[];
    final overflowItems = <VenireMoreMenuItem>[];

    for (final rule in normalized) {
      final spec = specById[rule.id];
      if (spec == null || spec.isSlotPlaceholder) continue;
      switch (rule.placement) {
        case PtiloHeaderItemPlacement.visible:
          visibleItems.add(
            ConnectedButtonItem(
              key: spec.key,
              icon: spec.icon,
              label: spec.buttonLabel,
              tooltip: spec.tooltip ?? spec.label,
              overflowLabel: spec.label,
              selected: spec.selected,
              enabled: spec.enabled,
              onPressed: spec.onPressed,
              onLongPressAnchored: spec.onLongPressAnchored,
            ),
          );
        case PtiloHeaderItemPlacement.overflow:
          overflowItems.add(
            VenireMoreMenuItem(
              key: spec.key,
              leading: spec.icon,
              label: spec.label,
              checked: spec.selected ? true : null,
              dividerBefore:
                  rule.id == PtiloTopBarActionIds.customize &&
                  overflowItems.isNotEmpty,
              onPressed: spec.enabled ? spec.onPressed : null,
            ),
          );
        case PtiloHeaderItemPlacement.hidden:
          break;
      }
    }

    if (extraOverflowItems.isNotEmpty) {
      for (var i = 0; i < extraOverflowItems.length; i++) {
        final extra = extraOverflowItems[i];
        overflowItems.add(
          i == 0 && overflowItems.isNotEmpty && !extra.dividerBefore
              ? VenireMoreMenuItem(
                  key: extra.key,
                  label: extra.label,
                  icon: extra.icon,
                  leading: extra.leading,
                  subtitle: extra.subtitle,
                  detail: extra.detail,
                  onPressed: extra.onPressed,
                  danger: extra.danger,
                  checked: extra.checked,
                  dividerBefore: true,
                  sectionTitle: extra.sectionTitle,
                )
              : extra,
        );
      }
    }

    if (visibleItems.isEmpty && overflowItems.isEmpty) {
      return const SizedBox.shrink();
    }

    final hasExplicitRules = rules.isNotEmpty;
    return ConnectedButtonGroup(
      size: size,
      height: height,
      spacing: spacing,
      autoOverflow: hasExplicitRules ? false : autoOverflow,
      maxVisibleItems: hasExplicitRules ? null : maxVisibleItems,
      overflowKey: overflowKey,
      overflowTooltip: overflowTooltip ?? t.ptilo.more_actions,
      items: visibleItems,
      overflowMenuItems: overflowItems,
    );
  }
}

/// 可嵌入顶栏右侧的内联搜索框（基于 Material 3 [SearchBar]，避免与主题 InputDecoration 冲突产生双层框）。
class PtiloInlineSearchPill extends StatefulWidget {
  const PtiloInlineSearchPill({
    super.key,
    this.hintText,
    this.onOpenSearch,
    this.onSubmitSearch,
    this.height = kPtiloTopBarActionSize,
    this.readOnly = false,
  });

  final String? hintText;
  final VoidCallback? onOpenSearch;
  final ValueChanged<String>? onSubmitSearch;
  final double height;
  final bool readOnly;

  @override
  State<PtiloInlineSearchPill> createState() => _PtiloInlineSearchPillState();
}

class _PtiloInlineSearchPillState extends State<PtiloInlineSearchPill> {
  final _controller = TextEditingController();
  bool _hasText = false;

  @override
  void initState() {
    super.initState();
    _controller.addListener(_handleTextChanged);
  }

  void _handleTextChanged() {
    final next = _controller.text.isNotEmpty;
    if (next != _hasText) setState(() => _hasText = next);
  }

  @override
  void dispose() {
    _controller.removeListener(_handleTextChanged);
    _controller.dispose();
    super.dispose();
  }

  void _submit(String raw) {
    final text = raw.trim();
    if (text.isEmpty) {
      widget.onOpenSearch?.call();
      return;
    }
    if (widget.onSubmitSearch != null) {
      widget.onSubmitSearch!(text);
    } else {
      widget.onOpenSearch?.call();
    }
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final hint = widget.hintText ?? t.ptilo.search;
    final canType = !widget.readOnly && widget.onSubmitSearch != null;
    final textStyle = theme.textTheme.bodySmall?.copyWith(
      fontWeight: FontWeight.w500,
    );
    final hintStyle = theme.textTheme.bodySmall?.copyWith(
      color: scheme.onSurfaceVariant,
    );

    Widget bar = Theme(
      data: theme.copyWith(
        inputDecorationTheme: const InputDecorationTheme(
          filled: false,
          border: InputBorder.none,
          enabledBorder: InputBorder.none,
          focusedBorder: InputBorder.none,
          disabledBorder: InputBorder.none,
          contentPadding: EdgeInsets.zero,
          isDense: true,
        ),
      ),
      child: SearchBar(
        controller: _controller,
        enabled: canType,
        hintText: hint,
        textInputAction: TextInputAction.search,
        onSubmitted: _submit,
        constraints: BoxConstraints(
          minHeight: widget.height,
          maxHeight: widget.height,
        ),
        elevation: const WidgetStatePropertyAll(0),
        backgroundColor: WidgetStatePropertyAll(scheme.surfaceContainerHigh),
        surfaceTintColor: const WidgetStatePropertyAll(Colors.transparent),
        overlayColor: const WidgetStatePropertyAll(Colors.transparent),
        side: WidgetStatePropertyAll(
          BorderSide(color: scheme.outlineVariant.withValues(alpha: 0.35)),
        ),
        padding: const WidgetStatePropertyAll(
          EdgeInsets.symmetric(horizontal: 10),
        ),
        textStyle: WidgetStatePropertyAll(textStyle),
        hintStyle: WidgetStatePropertyAll(hintStyle),
        leading: GlyphIcon(
          AppGlyphs.search,
          size: 16,
          color: scheme.onSurfaceVariant,
        ),
        trailing: [
          if (canType && _hasText)
            IconButton(
              visualDensity: VisualDensity.compact,
              padding: EdgeInsets.zero,
              constraints: const BoxConstraints.tightFor(width: 24, height: 24),
              iconSize: 15,
              tooltip: '清除',
              onPressed: () => _controller.clear(),
              icon: const GlyphIcon(AppGlyphs.close),
            ),
        ],
      ),
    );

    if (!canType && widget.onOpenSearch != null) {
      bar = GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTap: widget.onOpenSearch,
        child: IgnorePointer(child: bar),
      );
    }

    return bar;
  }
}

/// 统一的移动端品牌顶栏（修复 `Flexible + Spacer` 导致的右侧留白，支持内联搜索框与按页自定义动作组）。
class PtiloMobileBrandTopBar extends StatelessWidget {
  const PtiloMobileBrandTopBar({
    super.key,
    required this.leading,
    required this.config,
    required this.actionSpecs,
    this.workspaceBubble,
    this.onOpenSearch,
    this.onSubmitSearch,
    this.onOpenCustomize,
    this.showCustomizeInOverflow = false,
    this.previewOnly = false,
  });

  final Widget leading;
  final PtiloTopBarZoneConfig config;
  final List<PtiloHeaderActionSpec> actionSpecs;
  final Widget? workspaceBubble;
  final VoidCallback? onOpenSearch;
  final ValueChanged<String>? onSubmitSearch;
  final VoidCallback? onOpenCustomize;

  /// 当页面下方没有独立动作组时，可开启此项让顶栏 `···` 也提供自定义入口。
  final bool showCustomizeInOverflow;
  final bool previewOnly;

  @override
  Widget build(BuildContext context) {
    final effectiveSpecs =
        showCustomizeInOverflow &&
            onOpenCustomize != null &&
            !actionSpecs.any((s) => s.id == PtiloTopBarActionIds.customize)
        ? [
            ...actionSpecs,
            buildPtiloCustomizeActionSpec(
              onOpenCustomize: onOpenCustomize,
              defaultPlacement: PtiloHeaderItemPlacement.overflow,
            ),
          ]
        : actionSpecs;
    final normalized = config.normalizedRules(
      configured: config.topBarActions,
      available: [
        for (final s in effectiveSpecs)
          (id: s.id, defaultPlacement: s.defaultPlacement),
      ],
    );
    final bubbleIndex = normalized.indexWhere(
      (r) => r.id == PtiloTopBarActionIds.bubble,
    );
    final bubbleEnabled =
        bubbleIndex >= 0 &&
        normalized[bubbleIndex].placement == PtiloHeaderItemPlacement.visible;
    final showBubbleHere = bubbleEnabled && workspaceBubble != null;

    final trailingWidgets = <Widget>[];
    if (!showBubbleHere) {
      final group = PtiloCustomizableActionGroup(
        specs: effectiveSpecs,
        rules: normalized,
        size: ConnectedButtonSize.xs,
        height: kPtiloTopBarActionSize,
        autoOverflow: false,
        onOpenCustomize: onOpenCustomize,
        showCustomizeInOverflow: false,
      );
      trailingWidgets.add(group);
    } else {
      final specById = {for (final s in effectiveSpecs) s.id: s};
      final beforeRules = normalized.sublist(0, bubbleIndex);
      final afterRules = normalized.sublist(bubbleIndex + 1);
      final beforeVisible = beforeRules
          .where(
            (r) =>
                r.placement == PtiloHeaderItemPlacement.visible &&
                specById[r.id] != null &&
                !specById[r.id]!.isSlotPlaceholder,
          )
          .toList(growable: false);
      final afterVisible = afterRules
          .where(
            (r) =>
                r.placement == PtiloHeaderItemPlacement.visible &&
                specById[r.id] != null &&
                !specById[r.id]!.isSlotPlaceholder,
          )
          .toList(growable: false);
      final allOverflow = normalized
          .where(
            (r) =>
                r.placement == PtiloHeaderItemPlacement.overflow &&
                specById[r.id] != null &&
                !specById[r.id]!.isSlotPlaceholder,
          )
          .toList(growable: false);
      final hasTrailingOverflow = allOverflow.isNotEmpty;

      if (beforeVisible.isNotEmpty) {
        trailingWidgets.add(
          PtiloCustomizableActionGroup(
            specs: [for (final r in beforeVisible) specById[r.id]!],
            rules: beforeVisible,
            size: ConnectedButtonSize.xs,
            height: kPtiloTopBarActionSize,
            autoOverflow: false,
            showCustomizeInOverflow: false,
          ),
        );
      }
      trailingWidgets.add(workspaceBubble!);
      if (afterVisible.isNotEmpty || hasTrailingOverflow) {
        trailingWidgets.add(
          PtiloCustomizableActionGroup(
            specs: [
              for (final r in afterVisible) specById[r.id]!,
              for (final r in allOverflow) specById[r.id]!,
            ],
            rules: [...afterVisible, ...allOverflow],
            size: ConnectedButtonSize.xs,
            height: kPtiloTopBarActionSize,
            autoOverflow: false,
            onOpenCustomize: onOpenCustomize,
            showCustomizeInOverflow: false,
          ),
        );
      }
    }

    final effectiveLeading =
        (!previewOnly && leading is! PtiloWorkspaceSwitcherAnchor)
        ? PtiloWorkspaceTitleAnchor(child: leading)
        : leading;

    final row = Row(
      children: [
        Expanded(
          child: Align(
            alignment: AlignmentDirectional.centerStart,
            child: effectiveLeading,
          ),
        ),
        for (final w in trailingWidgets) ...[const SizedBox(width: 6), w],
      ],
    );

    if (onOpenCustomize == null || previewOnly) return row;
    return GestureDetector(
      behavior: HitTestBehavior.translucent,
      onLongPress: onOpenCustomize,
      onSecondaryTap: onOpenCustomize,
      child: row,
    );
  }
}

/// 统一的页面控制栏：按实测宽度自动决定将「标题 / 分段 Tab 组 / 页面连续动作按钮组 / 尾部控件」
/// 合并为单行或对齐拆分为多行，彻底消除硬编码 480dp 断点造成的空白浪费与跨行错位。
class PtiloUnifiedControlRow<T> extends StatelessWidget {
  const PtiloUnifiedControlRow({
    super.key,
    required this.config,
    required this.actionSpecs,
    this.leading,
    this.trailing,
    this.tabs,
    this.selectedTab,
    this.onTabChanged,
    this.extraOverflowItems = const [],
    this.overflowKey,
    this.onOpenCustomize,
    this.tabHeight = kPtiloConnectedTabHeight,
    this.actionHeight = kPtiloConnectedTabHeight,
    this.actionSize = ConnectedButtonSize.s,
    this.maxVisibleActions,
    this.minLeadingWidth = 72,
    this.spacing = 8,
  });

  final PtiloTopBarZoneConfig config;
  final List<PtiloHeaderActionSpec> actionSpecs;
  final Widget? leading;
  final Widget? trailing;
  final List<PtiloHeaderTabOption<T>>? tabs;
  final T? selectedTab;
  final ValueChanged<T>? onTabChanged;
  final List<VenireMoreMenuItem> extraOverflowItems;
  final Key? overflowKey;
  final VoidCallback? onOpenCustomize;
  final double tabHeight;
  final double actionHeight;
  final ConnectedButtonSize actionSize;
  final int? maxVisibleActions;
  final double minLeadingWidth;
  final double spacing;

  @override
  Widget build(BuildContext context) {
    final hasTabs =
        tabs != null &&
        tabs!.isNotEmpty &&
        selectedTab != null &&
        onTabChanged != null;
    final hasActions =
        actionSpecs.isNotEmpty || extraOverflowItems.isNotEmpty;

    final tabWidget = hasTabs
        ? SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: PtiloAdaptiveSegmentedTabs<T>(
              options: tabs!,
              selected: selectedTab as T,
              onChanged: onTabChanged!,
              mode: config.tabDisplayMode,
              height: tabHeight,
            ),
          )
        : null;

    final actionWidget = hasActions
        ? SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: PtiloCustomizableActionGroup(
              specs: actionSpecs,
              rules: config.pageActions,
              extraOverflowItems: extraOverflowItems,
              overflowKey: overflowKey,
              onOpenCustomize: onOpenCustomize,
              size: actionSize,
              height: actionHeight,
              autoOverflow: config.pageActions.isEmpty,
              maxVisibleItems: config.pageActions.isEmpty
                  ? maxVisibleActions
                  : null,
            ),
          )
        : null;

    return VenireAdaptiveMergeBar(
      leading: leading == null
          ? null
          : DefaultTextStyle.merge(
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              child: leading!,
            ),
      primary: tabWidget,
      secondary: actionWidget,
      minLeadingWidth: minLeadingWidth,
      trailing: trailing,
      mergeRows: config.mergeHeaderRows,
      spacing: spacing,
      runSpacing: spacing,
    );
  }
}
