import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/shell/ptilo_bottom_dock_suppression.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 1:1 对齐 Ptilo CMP `DetailPresentationStyle`。
enum PtiloDetailPresentationStyle {
  sidePanel('侧栏'),
  floatingCenter('悬浮居中'),
  domeSheet('圆顶展开');

  const PtiloDetailPresentationStyle(this.label);
  final String label;
}

/// 1:1 对齐 Ptilo CMP `DetailSidebarSide`。
enum PtiloDetailSidebarSide { left, right }

/// 1:1 对齐 Ptilo CMP `PtiloDetailLayout`。
enum PtiloDetailPlacement {
  dockedRight,
  dockedLeft,
  floatingRight,
  floatingLeft,
  center,
  dome;

  bool get isDocked => this == dockedRight || this == dockedLeft;
  bool get isSidePanel =>
      this == dockedRight ||
      this == dockedLeft ||
      this == floatingRight ||
      this == floatingLeft;

  PtiloDetailPresentationStyle get presentationStyle => switch (this) {
    dockedRight ||
    dockedLeft ||
    floatingRight ||
    floatingLeft => PtiloDetailPresentationStyle.sidePanel,
    center => PtiloDetailPresentationStyle.floatingCenter,
    dome => PtiloDetailPresentationStyle.domeSheet,
  };

  PtiloDetailSidebarSide get sidebarSide => switch (this) {
    dockedLeft || floatingLeft => PtiloDetailSidebarSide.left,
    _ => PtiloDetailSidebarSide.right,
  };

  bool get isPinned => this == dockedRight || this == dockedLeft;
}

/// 详情外层根据局部宽度解析出的实际呈现模式。
///
/// 配置模型保留用户选择的默认模式；该作用域只描述当前这一帧实际采用的
/// 外层布局，让详情内部工具条、返回手势和标题栏跟随自动适配后的模式。
class PtiloDetailPresentationScope extends InheritedWidget {
  const PtiloDetailPresentationScope({
    super.key,
    required this.placement,
    required super.child,
  });

  final PtiloDetailPlacement placement;

  @override
  bool updateShouldNotify(PtiloDetailPresentationScope oldWidget) =>
      oldWidget.placement != placement;
}

PtiloDetailPresentationStyle effectivePtiloDetailPresentationStyle(
  BuildContext context,
  PtiloDetailPresentationStyle fallback,
) =>
    context
        .dependOnInheritedWidgetOfExactType<PtiloDetailPresentationScope>()
        ?.placement
        .presentationStyle ??
    fallback;

/// 侧栏在并排布局中必须为内容保留的最小背景宽度。
///
/// 这个值用于详情宿主和未选中作品的占位侧栏，保证两条路径在中间宽度下
/// 采用同一套响应式切换规则。默认 420dp 侧栏在可用宽度小于 980dp 时
/// 自动退出并排布局，避免主内容被压缩成不可用的窄列。
const double kPtiloDetailMinimumBackgroundWidth = 560.0;

bool ptiloDetailNeedsNarrowWidthFallback({
  required double availableWidth,
  required double sidebarWidth,
}) {
  if (!availableWidth.isFinite || availableWidth <= 0) return false;
  final effectiveSidebarWidth = sidebarWidth.clamp(280.0, 820.0);
  return availableWidth <
      effectiveSidebarWidth + kPtiloDetailMinimumBackgroundWidth;
}

/// 根据详情宿主的局部宽度解析最终布局。
///
/// [presentationStyle] 仍然代表用户保存的默认模式；窄宽度自动适配只在
/// 保存模式为侧栏时临时替换最终呈现，不会改写用户的持久化选择。
PtiloDetailPlacement resolvePtiloDetailPlacement({
  required PtiloDetailPresentationStyle presentationStyle,
  required PtiloDetailSidebarSide sidebarSide,
  required bool sidebarPinned,
  required bool autoAdaptForNarrowWidth,
  required PtiloDetailPresentationStyle narrowWidthFallbackStyle,
  required double availableWidth,
  required double sidebarWidth,
  required bool isPhone,
}) {
  if (isPhone) {
    return presentationStyle == PtiloDetailPresentationStyle.domeSheet
        ? PtiloDetailPlacement.dome
        : PtiloDetailPlacement.center;
  }

  var effectiveStyle = presentationStyle;
  if (presentationStyle == PtiloDetailPresentationStyle.sidePanel &&
      autoAdaptForNarrowWidth &&
      ptiloDetailNeedsNarrowWidthFallback(
        availableWidth: availableWidth,
        sidebarWidth: sidebarWidth,
      )) {
    effectiveStyle = narrowWidthFallbackStyle;
  }

  return switch (effectiveStyle) {
    PtiloDetailPresentationStyle.sidePanel => switch ((
      sidebarSide,
      sidebarPinned,
    )) {
      (PtiloDetailSidebarSide.right, true) => PtiloDetailPlacement.dockedRight,
      (PtiloDetailSidebarSide.left, true) => PtiloDetailPlacement.dockedLeft,
      (PtiloDetailSidebarSide.right, false) =>
        PtiloDetailPlacement.floatingRight,
      (PtiloDetailSidebarSide.left, false) => PtiloDetailPlacement.floatingLeft,
    },
    PtiloDetailPresentationStyle.floatingCenter => PtiloDetailPlacement.center,
    PtiloDetailPresentationStyle.domeSheet => PtiloDetailPlacement.dome,
  };
}

/// 解析未选中作品时停靠侧栏占位面板的最终布局。
///
/// 侧栏占位仅用于中等及以上宽度下与「点击作品在停靠侧栏打开」保持视觉平衡；
/// 在低宽度（含自动回退为居中浮层/圆顶展开、或窄于并排停靠阈值）、手机端，
/// 或非停靠侧栏模式下返回 `null`，直接不渲染占位面板。
PtiloDetailPlacement? resolvePtiloDetailPlaceholderPlacement({
  required PtiloDetailPresentationStyle presentationStyle,
  required PtiloDetailSidebarSide sidebarSide,
  required bool sidebarPinned,
  required bool autoAdaptForNarrowWidth,
  required PtiloDetailPresentationStyle narrowWidthFallbackStyle,
  required double availableWidth,
  required double sidebarWidth,
  required bool isPhone,
}) {
  if (isPhone ||
      presentationStyle != PtiloDetailPresentationStyle.sidePanel ||
      !sidebarPinned) {
    return null;
  }
  if (ptiloDetailNeedsNarrowWidthFallback(
    availableWidth: availableWidth,
    sidebarWidth: sidebarWidth,
  )) {
    return null;
  }
  final placement = resolvePtiloDetailPlacement(
    presentationStyle: presentationStyle,
    sidebarSide: sidebarSide,
    sidebarPinned: sidebarPinned,
    autoAdaptForNarrowWidth: autoAdaptForNarrowWidth,
    narrowWidthFallbackStyle: narrowWidthFallbackStyle,
    availableWidth: availableWidth,
    sidebarWidth: sidebarWidth,
    isPhone: isPhone,
  );
  return placement.isDocked ? placement : null;
}

/// 1:1 复刻 `DetailStyleSwitcher`（34dp 圆形 tonal 图标按钮 + 四形态下拉菜单）。
class PtiloDetailStyleSwitcher extends StatelessWidget {
  const PtiloDetailStyleSwitcher({
    super.key,
    required this.presentationStyle,
    required this.sidebarSide,
    required this.onChangeStyle,
  });

  final PtiloDetailPresentationStyle presentationStyle;
  final PtiloDetailSidebarSide sidebarSide;
  final void Function(
    PtiloDetailPresentationStyle style,
    PtiloDetailSidebarSide side,
  )
  onChangeStyle;

  static int activeIndexFor(
    PtiloDetailPresentationStyle presentationStyle,
    PtiloDetailSidebarSide sidebarSide,
  ) => switch (presentationStyle) {
    PtiloDetailPresentationStyle.sidePanel =>
      sidebarSide == PtiloDetailSidebarSide.left ? 0 : 1,
    PtiloDetailPresentationStyle.floatingCenter => 2,
    PtiloDetailPresentationStyle.domeSheet => 3,
  };

  static IconData activeIconFor(
    PtiloDetailPresentationStyle presentationStyle,
    PtiloDetailSidebarSide sidebarSide,
  ) => _options[activeIndexFor(presentationStyle, sidebarSide)].$5;

  static String activeLabelFor(
    PtiloDetailPresentationStyle presentationStyle,
    PtiloDetailSidebarSide sidebarSide,
  ) => _options[activeIndexFor(presentationStyle, sidebarSide)].$1;

  static List<VenireMoreMenuItem> buildMenuItems({
    required PtiloDetailPresentationStyle presentationStyle,
    required PtiloDetailSidebarSide sidebarSide,
    required void Function(
      PtiloDetailPresentationStyle style,
      PtiloDetailSidebarSide side,
    )
    onChangeStyle,
  }) {
    final activeIdx = activeIndexFor(presentationStyle, sidebarSide);
    return [
      for (var i = 0; i < _options.length; i++)
        VenireMoreMenuItem(
          icon: _options[i].$5,
          label: _options[i].$1,
          subtitle: _options[i].$2,
          checked: i == activeIdx,
          onPressed: () => onChangeStyle(_options[i].$3, _options[i].$4),
        ),
    ];
  }

  static ConnectedButtonItem buildConnectedItem({
    required PtiloDetailPresentationStyle presentationStyle,
    required PtiloDetailSidebarSide sidebarSide,
    required void Function(
      PtiloDetailPresentationStyle style,
      PtiloDetailSidebarSide side,
    )
    onChangeStyle,
  }) {
    final activeIcon = activeIconFor(presentationStyle, sidebarSide);
    final activeLabel = activeLabelFor(presentationStyle, sidebarSide);
    return ConnectedButtonItem(
      key: const ValueKey('ptilo_detail_style_switcher'),
      icon: VenireAutoGlyphIcon.fromIconData(activeIcon),
      tooltip: '详情面板布局：$activeLabel',
      overflowLabel: '详情面板布局',
      menuItemsBuilder: (_) => buildMenuItems(
        presentationStyle: presentationStyle,
        sidebarSide: sidebarSide,
        onChangeStyle: onChangeStyle,
      ),
    );
  }

  static const _options = [
    (
      '左侧栏',
      '在内容左侧展开（支持固定 / 悬浮）',
      PtiloDetailPresentationStyle.sidePanel,
      PtiloDetailSidebarSide.left,
      Icons.dock_rounded,
    ),
    (
      '右侧栏',
      '在内容右侧展开（支持固定 / 悬浮）',
      PtiloDetailPresentationStyle.sidePanel,
      PtiloDetailSidebarSide.right,
      Icons.view_sidebar_rounded,
    ),
    (
      '悬浮居中',
      '居中浮层，宽屏双栏展示',
      PtiloDetailPresentationStyle.floatingCenter,
      PtiloDetailSidebarSide.right,
      Icons.picture_in_picture_alt_rounded,
    ),
    (
      '圆顶展开',
      '从底部圆顶面板展开',
      PtiloDetailPresentationStyle.domeSheet,
      PtiloDetailSidebarSide.right,
      Icons.vertical_align_top_rounded,
    ),
  ];

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final activeIcon = activeIconFor(presentationStyle, sidebarSide);
    final activeLabel = activeLabelFor(presentationStyle, sidebarSide);

    return VenireMoreMenuButton(
      key: const ValueKey('ptilo_detail_style_switcher'),
      tooltip: '详情面板布局：$activeLabel',
      itemsBuilder: (_) => buildMenuItems(
        presentationStyle: presentationStyle,
        sidebarSide: sidebarSide,
        onChangeStyle: onChangeStyle,
      ),
      child: Material(
        color: scheme.secondaryContainer,
        shape: const CircleBorder(),
        clipBehavior: Clip.antiAlias,
        child: SizedBox(
          width: 34,
          height: 34,
          child: VenireAutoGlyphIcon.fromIconData(
            activeIcon,
            size: 17,
            color: scheme.onSecondaryContainer,
          ),
        ),
      ),
    );
  }
}

/// 拖拽调整详情侧栏宽度，点击握把收起。
class PtiloSidebarResizeHandle extends StatefulWidget {
  const PtiloSidebarResizeHandle({
    super.key,
    required this.side,
    required this.onResizeDelta,
    required this.onCollapse,
    this.onResizeEnd,
  });

  final PtiloDetailSidebarSide side;
  final ValueChanged<double> onResizeDelta;
  final VoidCallback onCollapse;
  final VoidCallback? onResizeEnd;

  @override
  State<PtiloSidebarResizeHandle> createState() =>
      _PtiloSidebarResizeHandleState();
}

class _PtiloSidebarResizeHandleState extends State<PtiloSidebarResizeHandle> {
  bool _dragged = false;
  double _accum = 0;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return MouseRegion(
      cursor: SystemMouseCursors.resizeLeftRight,
      child: GestureDetector(
        key: const ValueKey('ptilo_sidebar_resize_handle'),
        behavior: HitTestBehavior.opaque,
        onTap: widget.onCollapse,
        onHorizontalDragStart: (_) {
          _dragged = false;
          _accum = 0;
        },
        onHorizontalDragUpdate: (details) {
          _accum += details.delta.dx;
          if (!_dragged && _accum.abs() > 6) {
            _dragged = true;
          }
          if (_dragged) {
            final delta = widget.side == PtiloDetailSidebarSide.right
                ? -details.delta.dx
                : details.delta.dx;
            widget.onResizeDelta(delta);
          }
        },
        onHorizontalDragEnd: (_) {
          final wasDragged = _dragged;
          _dragged = false;
          if (wasDragged) widget.onResizeEnd?.call();
        },
        child: SizedBox(
          width: 14,
          height: double.infinity,
          child: Center(
            child: Container(
              width: 4,
              height: 52,
              decoration: BoxDecoration(
                color: scheme.onSurfaceVariant.withValues(alpha: 0.35),
                borderRadius: BorderRadius.circular(999),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

/// 1:1 复刻 `PtiloDockedDetailRow.kt`（46a 右固定 / 46b 左固定，与背景 Feed 并排停靠 + 可选边缘调宽手柄）。
class PtiloDockedDetailRow extends StatelessWidget {
  const PtiloDockedDetailRow({
    super.key,
    required this.placement,
    this.showSidebar = true,
    required this.sidebarWidth,
    required this.detail,
    required this.background,
    this.availableWidth,
    this.onResizeDelta,
    this.onResizeEnd,
    this.onCollapseSidebar,
  });

  final PtiloDetailPlacement placement;
  final bool showSidebar;
  final double sidebarWidth;
  final Widget detail;
  final Widget background;

  /// 由外层统一 `LayoutBuilder` 传入可用宽度时直接构建，避免内层再套 `LayoutBuilder`
  /// 导致共享 `GlobalKey`（如 `_mainTabsKey` / `_backgroundKeys`）跨 `LayoutBuilder` 边界迁移。
  final double? availableWidth;
  final ValueChanged<double>? onResizeDelta;
  final VoidCallback? onResizeEnd;
  final VoidCallback? onCollapseSidebar;

  Widget _buildRow(double maxWidth) {
    final maxSidebar = (maxWidth - 160).clamp(280.0, 820.0);
    final w = sidebarWidth.clamp(280.0, maxSidebar);
    final showLeft =
        showSidebar && placement == PtiloDetailPlacement.dockedLeft;
    final showRight =
        showSidebar && placement == PtiloDetailPlacement.dockedRight;
    Widget buildSideBox() => SizedBox(
      width: w,
      child: onResizeDelta != null && onCollapseSidebar != null
          ? Stack(
              fit: StackFit.expand,
              children: [
                detail,
                Align(
                  alignment: placement == PtiloDetailPlacement.dockedRight
                      ? Alignment.centerLeft
                      : Alignment.centerRight,
                  child: PtiloSidebarResizeHandle(
                    side: placement.sidebarSide,
                    onResizeDelta: onResizeDelta!,
                    onResizeEnd: onResizeEnd,
                    onCollapse: onCollapseSidebar!,
                  ),
                ),
              ],
            )
          : detail,
    );
    // 固定三槽结构：background 永远处于索引 1 的 Expanded(ValueKey('docked_background'))，
    // 无论左侧栏/右侧栏显示或隐藏都不会触发子索引偏移或子树失活/重挂载。
    return Row(
      children: [
        if (showLeft) buildSideBox() else const SizedBox.shrink(),
        Expanded(key: const ValueKey('docked_background'), child: background),
        if (showRight) buildSideBox() else const SizedBox.shrink(),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    final width = availableWidth;
    if (width != null) {
      return _buildRow(width);
    }
    return LayoutBuilder(
      builder: (context, constraints) => _buildRow(constraints.maxWidth),
    );
  }
}

/// 详情宿主不变式舞台：
/// - 槽位 0 永远是固定三槽的 [PtiloDockedDetailRow]，[background] 终身处于同一父节点与
///   同一子索引，无论详情处于关闭、占位、左/右停靠还是悬浮/居中/圆顶模式，
///   [background] 绝不会被卸载、失活（`deactivate`）或跨节点迁移，从根源杜绝列表滚动归顶。
/// - 槽位 1 是覆盖层（悬浮侧栏 / 居中浮层 / 圆顶展开 / 保留态非激活详情），
///   当 [overlayInteractive] 为 `false` 时透传全部指针事件给下方 [background]。
class PtiloDetailStage extends StatelessWidget {
  const PtiloDetailStage({
    super.key,
    required this.background,
    this.dockedPlacement,
    this.sidebarWidth = 420.0,
    this.availableWidth,
    this.dockedDetail,
    this.onResizeSidebarDelta,
    this.onResizeSidebarEnd,
    this.onCollapseSidebar,
    this.overlay,
    this.overlayInteractive = true,
  });

  final Widget background;
  final PtiloDetailPlacement? dockedPlacement;
  final double sidebarWidth;
  final double? availableWidth;
  final Widget? dockedDetail;
  final ValueChanged<double>? onResizeSidebarDelta;
  final VoidCallback? onResizeSidebarEnd;
  final VoidCallback? onCollapseSidebar;
  final Widget? overlay;
  final bool overlayInteractive;

  @override
  Widget build(BuildContext context) {
    final showDocked =
        dockedDetail != null &&
        dockedPlacement != null &&
        dockedPlacement!.isDocked;
    return Stack(
      fit: StackFit.expand,
      children: [
        PtiloDockedDetailRow(
          showSidebar: showDocked,
          placement: showDocked
              ? dockedPlacement!
              : PtiloDetailPlacement.dockedRight,
          sidebarWidth: sidebarWidth,
          availableWidth: availableWidth,
          onResizeDelta: showDocked ? onResizeSidebarDelta : null,
          onResizeEnd: showDocked ? onResizeSidebarEnd : null,
          onCollapseSidebar: showDocked ? onCollapseSidebar : null,
          detail: dockedDetail ?? const SizedBox.shrink(),
          background: background,
        ),
        if (overlay != null)
          Positioned.fill(
            child: IgnorePointer(
              ignoring: !overlayInteractive,
              child: overlay!,
            ),
          ),
      ],
    );
  }
}

/// 1:1 复刻 `PtiloDetailOverlays.kt`（46c/46d 左右悬浮侧栏、47a/47b/47c 悬浮居中、47d/48b 圆顶展开）。
class PtiloDetailOverlayHost extends StatelessWidget {
  const PtiloDetailOverlayHost({
    super.key,
    required this.placement,
    required this.isPhone,
    required this.sidebarWidth,
    required this.onClose,
    this.background,
    required this.detail,
    this.availableWidth,
    this.onResizeSidebarDelta,
    this.onResizeSidebarEnd,
  });

  final PtiloDetailPlacement placement;
  final bool isPhone;
  final double sidebarWidth;
  final VoidCallback onClose;

  /// 为 `null` 时表示由外层 [PtiloDetailStage] 常驻承载背景，宿主只渲染详情本体或浮层遮罩，
  /// 绝不接管或迁移背景子树。
  final Widget? background;
  final Widget detail;
  final double? availableWidth;
  final ValueChanged<double>? onResizeSidebarDelta;
  final VoidCallback? onResizeSidebarEnd;

  @override
  Widget build(BuildContext context) {
    final scopedDetail = PtiloDetailPresentationScope(
      placement: placement,
      child: detail,
    );
    final scheme = Theme.of(context).colorScheme;
    if (placement.isDocked) {
      if (background == null) {
        return _PtiloDetailDockSuppressor(suppress: false, child: scopedDetail);
      }
      return _PtiloDetailDockSuppressor(
        suppress: false,
        child: PtiloDockedDetailRow(
          placement: placement,
          sidebarWidth: sidebarWidth,
          detail: scopedDetail,
          background: background!,
          availableWidth: availableWidth,
          onResizeDelta: onResizeSidebarDelta,
          onResizeEnd: onResizeSidebarEnd,
          onCollapseSidebar: onResizeSidebarDelta != null ? onClose : null,
        ),
      );
    }

    final overlayLayer = switch (placement) {
      PtiloDetailPlacement.floatingRight ||
      PtiloDetailPlacement.floatingLeft => GestureDetector(
        onTap: onClose,
        child: Container(
          color: Colors.black.withValues(alpha: 0.18),
          alignment: placement == PtiloDetailPlacement.floatingRight
              ? Alignment.centerRight
              : Alignment.centerLeft,
          child: GestureDetector(
            onTap: () {},
            child: SizedBox(
              width: sidebarWidth.clamp(320.0, 480.0),
              height: double.infinity,
              child: Material(
                color: scheme.surfaceContainerLow,
                surfaceTintColor: Colors.transparent,
                shadowColor: Colors.black.withValues(alpha: 0.14),
                elevation: 2,
                shape: RoundedRectangleBorder(
                  side: BorderSide(
                    color: scheme.outlineVariant.withValues(alpha: 0.26),
                  ),
                  borderRadius: BorderRadius.horizontal(
                    left: placement == PtiloDetailPlacement.floatingRight
                        ? const Radius.circular(24)
                        : Radius.zero,
                    right: placement == PtiloDetailPlacement.floatingLeft
                        ? const Radius.circular(24)
                        : Radius.zero,
                  ),
                ),
                clipBehavior: Clip.antiAlias,
                child: scopedDetail,
              ),
            ),
          ),
        ),
      ),
      PtiloDetailPlacement.center => GestureDetector(
        onTap: onClose,
        child: Container(
          color: Colors.black.withValues(alpha: 0.48),
          padding: EdgeInsets.all(isPhone ? 0 : 14),
          alignment: Alignment.center,
          child: GestureDetector(
            onTap: () {},
            child: Material(
              color: scheme.surfaceContainerLow,
              surfaceTintColor: Colors.transparent,
              shadowColor: Colors.black.withValues(alpha: 0.14),
              elevation: isPhone ? 0 : 2,
              shape: RoundedRectangleBorder(
                side: isPhone
                    ? BorderSide.none
                    : BorderSide(
                        color: scheme.outlineVariant.withValues(alpha: 0.24),
                      ),
                borderRadius: BorderRadius.circular(isPhone ? 0 : 28),
              ),
              clipBehavior: Clip.antiAlias,
              child: SizedBox.expand(child: scopedDetail),
            ),
          ),
        ),
      ),
      PtiloDetailPlacement.dome => GestureDetector(
        onTap: onClose,
        child: Container(
          color: Colors.black.withValues(alpha: 0.42),
          alignment: Alignment.bottomCenter,
          child: FractionallySizedBox(
            widthFactor: 1.0,
            heightFactor: isPhone ? 0.96 : 0.94,
            child: GestureDetector(
              onTap: () {},
              child: Material(
                color: scheme.surfaceContainerLow,
                surfaceTintColor: Colors.transparent,
                shadowColor: Colors.black.withValues(alpha: 0.14),
                elevation: 2,
                shape: RoundedRectangleBorder(
                  side: BorderSide(
                    color: scheme.outlineVariant.withValues(alpha: 0.24),
                  ),
                  borderRadius: const BorderRadius.vertical(
                    top: Radius.circular(32),
                  ),
                ),
                clipBehavior: Clip.antiAlias,
                child: scopedDetail,
              ),
            ),
          ),
        ),
      ),
      _ => const SizedBox.shrink(),
    };

    return _PtiloDetailDockSuppressor(
      suppress: true,
      child: background == null
          ? overlayLayer
          : Stack(
              fit: StackFit.expand,
              children: [background!, overlayLayer],
            ),
    );
  }
}

class _PtiloDetailDockSuppressor extends StatefulWidget {
  const _PtiloDetailDockSuppressor({
    required this.suppress,
    required this.child,
  });

  final bool suppress;
  final Widget child;

  @override
  State<_PtiloDetailDockSuppressor> createState() =>
      _PtiloDetailDockSuppressorState();
}

class _PtiloDetailDockSuppressorState extends State<_PtiloDetailDockSuppressor> {
  final Object _token = Object();
  PtiloBottomDockSuppressionController? _controller;
  bool _acquired = false;

  void _sync() {
    final nextController = PtiloBottomDockSuppressionScope.maybeOf(context);
    final nextActive = widget.suppress && TickerMode.valuesOf(context).enabled;
    if (!identical(nextController, _controller)) {
      if (_acquired) {
        _controller?.release(_token);
        _acquired = false;
      }
      _controller = nextController;
    }
    if (nextActive && !_acquired) {
      if (_controller != null) {
        _controller!.acquire(_token);
        _acquired = true;
      }
    } else if (!nextActive && _acquired) {
      _controller?.release(_token);
      _acquired = false;
    }
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _sync();
  }

  @override
  void didUpdateWidget(covariant _PtiloDetailDockSuppressor oldWidget) {
    super.didUpdateWidget(oldWidget);
    _sync();
  }

  @override
  void dispose() {
    if (_acquired) {
      _controller?.release(_token);
      _acquired = false;
    }
    _controller = null;
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => widget.child;
}

/// 辅助过渡容器：保持 VenireMotion 弹簧手感。
class PtiloDetailMotionBox extends StatelessWidget {
  const PtiloDetailMotionBox({super.key, required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) => AnimatedSize(
    duration: VenireMotion.defaultEffects,
    curve: VenireMotion.standardSpatialCurve,
    child: child,
  );
}

/// 1:1 复刻 CMP `IllustInspectorPlaceholder`：
/// 未选中作品时的停靠侧栏占位面板，保留详情栏位宽避免首次点击作品时内容区跳变。
class PtiloIllustInspectorPlaceholder extends StatelessWidget {
  const PtiloIllustInspectorPlaceholder({
    super.key,
    required this.sidebarSide,
    this.bottomPadding = 16,
  });

  final PtiloDetailSidebarSide sidebarSide;
  final double bottomPadding;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return Padding(
      key: const ValueKey('ptilo_detail_sidebar_placeholder'),
      padding: EdgeInsets.only(
        left: sidebarSide == PtiloDetailSidebarSide.left ? 16 : 0,
        right: sidebarSide == PtiloDetailSidebarSide.right ? 16 : 0,
        top: 8,
        bottom: bottomPadding,
      ),
      child: Material(
        color: scheme.surfaceContainerLow,
        surfaceTintColor: Colors.transparent,
        elevation: 1,
        shape: RoundedRectangleBorder(
          side: BorderSide(
            color: scheme.outlineVariant.withValues(alpha: 0.28),
          ),
          borderRadius: BorderRadius.circular(28),
        ),
        clipBehavior: Clip.antiAlias,
        child: Center(
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 28),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Container(
                  width: 64,
                  height: 64,
                  decoration: BoxDecoration(
                    color: scheme.secondaryContainer.withValues(alpha: 0.55),
                    shape: BoxShape.circle,
                  ),
                  alignment: Alignment.center,
                  child: GlyphIcon(
                    AppGlyphs.sidebar(0),
                    size: 28,
                    color: scheme.onSecondaryContainer,
                  ),
                ),
                const SizedBox(height: 12),
                Text(
                  ptiloL10n(context, '尚未选择作品', 'No artwork selected'),
                  style: tt.titleMedium?.copyWith(
                    fontWeight: FontWeight.w600,
                    color: scheme.onSurface,
                  ),
                  textAlign: TextAlign.center,
                ),
                const SizedBox(height: 8),
                Text(
                  ptiloL10n(
                    context,
                    '点击任意插画，就在这里查看标题、画师、标签与评论。',
                    'Select any illustration to inspect its title, artist, tags, and comments here.',
                  ),
                  style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
                  textAlign: TextAlign.center,
                ),
                const SizedBox(height: 12),
                Container(
                  decoration: BoxDecoration(
                    color: scheme.surfaceContainerHigh,
                    borderRadius: BorderRadius.circular(999),
                  ),
                  padding: const EdgeInsets.symmetric(
                    horizontal: 12,
                    vertical: 6,
                  ),
                  child: Text(
                    ptiloL10n(
                      context,
                      '拖拽边缘调宽 · 轻点握把收起',
                      'Drag edge to resize · Tap handle to collapse',
                    ),
                    style: tt.labelSmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                    textAlign: TextAlign.center,
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
