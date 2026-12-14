import 'dart:math' as math;

import 'package:flutter/foundation.dart' show defaultTargetPlatform, TargetPlatform;
import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';

/// 横向分页流接近末尾时派发的通知，供外层 `PtiloRecommendationPaging` 等自动加载更多。
class PtiloHorizontalFeedEndReachedNotification extends Notification {
  const PtiloHorizontalFeedEndReachedNotification({
    required this.currentPage,
    required this.pageCount,
  });

  final int currentPage;
  final int pageCount;
}

/// 横向分页流的外部控制桥接：供顶部功能区「跳页」与进度恢复控制器读写当前页码并执行跳转。
class PtiloHorizontalFeedPagerController extends ChangeNotifier {
  int _currentPage = 0;
  int _pageCount = 0;
  int _itemCount = 0;
  String? _modeLabel;
  List<int> _pageItemStarts = const [];
  void Function(int pageIndex)? _jumpHandler;
  VoidCallback? onOpenJumpDialog;
  void Function(int pageIndex, int approxStartIndex)? onUserPageChanged;

  int get currentPage => _currentPage;
  int get pageCount => _pageCount;
  int get itemCount => _itemCount;
  String? get modeLabel => _modeLabel;
  bool get hasAttachedPager => _jumpHandler != null && _pageCount > 0;

  int approxStartForPage(int pageIndex) {
    if (_pageItemStarts.isEmpty) return pageIndex;
    final idx = pageIndex.clamp(0, _pageItemStarts.length - 1);
    return _pageItemStarts[idx];
  }

  int pageForItemIndex(int itemIndex) {
    if (_pageItemStarts.isEmpty || _pageCount <= 0) return 0;
    for (var i = _pageItemStarts.length - 1; i >= 0; i--) {
      if (itemIndex >= _pageItemStarts[i]) {
        return i.clamp(0, _pageCount - 1);
      }
    }
    return 0;
  }

  bool jumpToPage(int pageIndex) {
    final handler = _jumpHandler;
    if (handler == null || _pageCount <= 0) return false;
    final clamped = pageIndex.clamp(0, _pageCount - 1);
    handler(clamped);
    return true;
  }

  bool jumpToItemIndex(int itemIndex) => jumpToPage(pageForItemIndex(itemIndex));

  void _attach({
    required int currentPage,
    required int pageCount,
    required int itemCount,
    required String? modeLabel,
    required List<int> pageItemStarts,
    required void Function(int pageIndex) jumpHandler,
  }) {
    final changed =
        _currentPage != currentPage ||
        _pageCount != pageCount ||
        _itemCount != itemCount ||
        _modeLabel != modeLabel;
    _currentPage = currentPage;
    _pageCount = pageCount;
    _itemCount = itemCount;
    _modeLabel = modeLabel;
    _pageItemStarts = pageItemStarts;
    _jumpHandler = jumpHandler;
    if (changed) notifyListeners();
  }

  void _updatePage(int pageIndex, {bool fromUser = false}) {
    if (_currentPage == pageIndex && !fromUser) return;
    _currentPage = pageIndex;
    notifyListeners();
    if (fromUser) {
      onUserPageChanged?.call(pageIndex, approxStartForPage(pageIndex));
    }
  }

  void _detach(void Function(int pageIndex) jumpHandler) {
    if (identical(_jumpHandler, jumpHandler)) {
      _jumpHandler = null;
      _pageCount = 0;
      _currentPage = 0;
      _pageItemStarts = const [];
      notifyListeners();
    }
  }
}

/// 将 [PtiloHorizontalFeedPagerController] 注入子树，使嵌套的横向瀑布流/信息流自动与顶栏跳页和进度恢复联动。
class PtiloFeedPagerScope extends InheritedWidget {
  const PtiloFeedPagerScope({
    super.key,
    required this.controller,
    required super.child,
  });

  final PtiloHorizontalFeedPagerController controller;

  static PtiloHorizontalFeedPagerController? maybeOf(BuildContext context) =>
      context
          .dependOnInheritedWidgetOfExactType<PtiloFeedPagerScope>()
          ?.controller;

  @override
  bool updateShouldNotify(covariant PtiloFeedPagerScope oldWidget) =>
      !identical(oldWidget.controller, controller);
}

bool _isDesktopPlatform() => switch (defaultTargetPlatform) {
  TargetPlatform.macOS ||
  TargetPlatform.windows ||
  TargetPlatform.linux => true,
  _ => false,
};

/// 瀑布流横向分页的视口感知平衡分桶结果。
@immutable
class PtiloMasonryPageSlice<T> {
  const PtiloMasonryPageSlice({
    required this.items,
    required this.startIndex,
  });

  final List<T> items;
  final int startIndex;
}

/// 按列宽、卡片估算高度与视口预算，采用「最短列优先」将瀑布流条目平衡切分为横向页：
/// - 避免固定条数切片导致竖图页严重溢出或横图页大片留白；
/// - 保证每页至少填充 1 行（`>= min(columnCount, remaining)`），左右各列高度尽量均衡。
List<PtiloMasonryPageSlice<T>> packPtiloHorizontalMasonryPages<T>({
  required List<T> items,
  required int columnCount,
  required double viewportWidth,
  required double pageContentHeight,
  required double mainAxisSpacing,
  required double crossAxisSpacing,
  required PtiloCardAspectMode aspectMode,
  required PtiloCardInfoStyle infoStyle,
}) {
  if (items.isEmpty) return const [];
  final cols = columnCount.clamp(1, 7);
  final colWidth = math.max(
    96.0,
    (viewportWidth - crossAxisSpacing * (cols - 1)) / cols,
  );
  // 留出 8% 缓冲余量，尽量让单页贴合可视区高度而不频繁触发页内滚动。
  final targetHeight = math.max(260.0, pageContentHeight * 0.96);
  final belowMetaExtra = infoStyle == PtiloCardInfoStyle.below ? 68.0 : 0.0;

  double estimateHeight(T item) {
    double ratio = 0.82;
    if (item is PtiloArtworkItem) {
      ratio = computePtiloAspectRatio(
        width: item.width,
        height: item.height,
        mode: aspectMode,
      );
    }
    final mediaH = math.max(144.0, colWidth / ratio);
    return mediaH + belowMetaExtra;
  }

  final pages = <PtiloMasonryPageSlice<T>>[];
  var currentItems = <T>[];
  var pageStart = 0;
  var colHeights = List<double>.filled(cols, 0.0);

  int shortestColIndex() {
    var bestIdx = 0;
    var bestH = colHeights[0];
    for (var c = 1; c < cols; c++) {
      if (colHeights[c] < bestH) {
        bestH = colHeights[c];
        bestIdx = c;
      }
    }
    return bestIdx;
  }

  for (var i = 0; i < items.length; i++) {
    final item = items[i];
    final h = estimateHeight(item);
    final colIdx = shortestColIndex();
    final projected = colHeights[colIdx] == 0.0
        ? h
        : colHeights[colIdx] + mainAxisSpacing + h;

    // 已有至少一整行且放入本项后会明显超出目标高度时，封存当前页并开启下一页。
    if (currentItems.length >= cols && projected > targetHeight) {
      pages.add(
        PtiloMasonryPageSlice<T>(items: currentItems, startIndex: pageStart),
      );
      currentItems = <T>[item];
      pageStart = i;
      colHeights = List<double>.filled(cols, 0.0);
      colHeights[0] = h;
    } else {
      currentItems.add(item);
      colHeights[colIdx] = projected;
    }
  }

  if (currentItems.isNotEmpty) {
    pages.add(
      PtiloMasonryPageSlice<T>(items: currentItems, startIndex: pageStart),
    );
  }
  return pages;
}

/// 瀑布流 / 信息流共用的横向分页引擎：
/// - 移动端：自然左右滑动（`PageView` 原生手势 + 弹性阻尼）；
/// - 桌面端：鼠标滚轮上下滚动直接切换上一页/下一页（页内有垂直溢出时优先滚动页内，
///   触顶/触底后顺滑翻页；首页向上或末页向下不拦截，允许继续滚动外层页面）；
/// - 支持键盘左右方向键 / PageUp / PageDown 翻页，并自带 M3E 底部页码控制条；
/// - 翻至倒数 2 页内自动派发 [PtiloHorizontalFeedEndReachedNotification] 触发加载更多。
class PtiloHorizontalFeedPager extends StatefulWidget {
  const PtiloHorizontalFeedPager({
    super.key,
    required this.pageCount,
    required this.pageBuilder,
    this.itemCount,
    this.pageRangeLabelBuilder,
    this.pageItemStarts = const [],
    this.stageHeight,
    this.enableInnerScroll = true,
    this.modeLabel,
    this.controller,
    this.onTapPageCounter,
  });

  final int pageCount;
  final Widget Function(
    BuildContext context,
    int pageIndex,
    ScrollController innerScrollController,
  )
  pageBuilder;
  final int? itemCount;
  final String Function(int pageIndex)? pageRangeLabelBuilder;
  final List<int> pageItemStarts;
  final double? stageHeight;
  final bool enableInnerScroll;
  final String? modeLabel;
  final PtiloHorizontalFeedPagerController? controller;
  final VoidCallback? onTapPageCounter;

  @override
  State<PtiloHorizontalFeedPager> createState() =>
      _PtiloHorizontalFeedPagerState();
}

class _PtiloHorizontalFeedPagerState extends State<PtiloHorizontalFeedPager> {
  late final PageController _pageController;
  final Map<int, ScrollController> _innerControllers = {};
  PtiloHorizontalFeedPagerController? _boundController;
  int _currentPage = 0;
  DateTime _lastWheelTurn = DateTime.fromMillisecondsSinceEpoch(0);
  double _wheelAccum = 0.0;
  int _lastNotifiedPageCount = -1;

  static const Duration _kWheelCooldown = Duration(milliseconds: 210);
  static const double _kWheelThreshold = 18.0;

  @override
  void initState() {
    super.initState();
    _pageController = PageController(keepPage: true);
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _syncExternalController();
  }

  @override
  void didUpdateWidget(covariant PtiloHorizontalFeedPager oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.pageCount > 0 && _currentPage >= widget.pageCount) {
      final clamped = widget.pageCount - 1;
      _currentPage = clamped;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted && _pageController.hasClients) {
          _pageController.jumpToPage(clamped);
        }
      });
    }
    if (widget.pageCount != oldWidget.pageCount) {
      _lastNotifiedPageCount = -1;
    }
    _syncExternalController();
  }

  void _syncExternalController() {
    final next = widget.controller ?? PtiloFeedPagerScope.maybeOf(context);
    if (!identical(_boundController, next)) {
      _boundController?._detach(_goToPage);
      _boundController = next;
    }
    next?._attach(
      currentPage: _currentPage.clamp(
        0,
        widget.pageCount > 0 ? widget.pageCount - 1 : 0,
      ),
      pageCount: widget.pageCount,
      itemCount: widget.itemCount ?? 0,
      modeLabel: widget.modeLabel,
      pageItemStarts: widget.pageItemStarts,
      jumpHandler: _goToPage,
    );
  }

  @override
  void dispose() {
    _boundController?._detach(_goToPage);
    _pageController.dispose();
    for (final c in _innerControllers.values) {
      c.dispose();
    }
    _innerControllers.clear();
    super.dispose();
  }

  ScrollController _controllerForPage(int index) {
    // 清理远离当前页的旧控制器，控制内存占用。
    if (_innerControllers.length > 7) {
      final stale = _innerControllers.keys
          .where((k) => (k - _currentPage).abs() > 3)
          .toList(growable: false);
      for (final k in stale) {
        _innerControllers.remove(k)?.dispose();
      }
    }
    return _innerControllers.putIfAbsent(index, ScrollController.new);
  }

  void _goToPage(int target) {
    if (widget.pageCount <= 0) return;
    final clamped = target.clamp(0, widget.pageCount - 1);
    if (clamped == _currentPage) return;
    _wheelAccum = 0.0;
    if (_pageController.hasClients) {
      final spec = context.venireMotionRole(VenireMotionRole.navTab);
      _pageController.animateToPage(
        clamped,
        duration: spec.duration,
        curve: spec.curve,
      );
    } else {
      setState(() => _currentPage = clamped);
    }
  }

  void _maybeNotifyEndReached(int pageIndex) {
    if (widget.pageCount <= 0) return;
    if (pageIndex >= widget.pageCount - 2 &&
        _lastNotifiedPageCount != widget.pageCount) {
      _lastNotifiedPageCount = widget.pageCount;
      PtiloHorizontalFeedEndReachedNotification(
        currentPage: pageIndex,
        pageCount: widget.pageCount,
      ).dispatch(context);
    }
  }

  bool _canInnerScrollInDirection(double dy) {
    if (!widget.enableInnerScroll) return false;
    final ctrl = _innerControllers[_currentPage];
    if (ctrl == null || !ctrl.hasClients) return false;
    final pos = ctrl.position;
    if (pos.maxScrollExtent <= 2.0) return false;
    if (dy > 0) {
      return pos.pixels < pos.maxScrollExtent - 2.0;
    }
    if (dy < 0) {
      return pos.pixels > pos.minScrollExtent + 2.0;
    }
    return false;
  }

  void _handlePointerSignal(PointerSignalEvent event) {
    if (!_isDesktopPlatform()) return;
    if (event is! PointerScrollEvent) return;
    if (widget.pageCount <= 1) return;

    final dy = event.scrollDelta.dy;
    final dx = event.scrollDelta.dx;
    // 忽略纯横向触控板滚动，交由 PageView 原生处理。
    if (dy.abs() < 0.5 || dx.abs() > dy.abs() * 1.15) return;

    final goingNext = dy > 0;
    // 若页内内容有垂直滚动余量，优先让页内垂直滚动。
    if (_canInnerScrollInDirection(dy)) return;

    // 首页继续向上或末页继续向下时放行给外层 CustomScrollView（查看顶栏或底部的加载更多）。
    if (!goingNext && _currentPage <= 0) return;
    if (goingNext && _currentPage >= widget.pageCount - 1) return;

    // 消费此滚轮事件，避免外层 CustomScrollView 跟着抖动。
    GestureBinding.instance.pointerSignalResolver.register(event, (_) {
      final now = DateTime.now();
      if (now.difference(_lastWheelTurn) < _kWheelCooldown) return;
      _wheelAccum += dy;
      if (_wheelAccum.abs() < _kWheelThreshold) return;
      _lastWheelTurn = now;
      final step = _wheelAccum > 0 ? 1 : -1;
      _wheelAccum = 0.0;
      _goToPage(_currentPage + step);
    });
  }

  double _resolveStageHeight(BuildContext context) {
    if (widget.stageHeight != null) return widget.stageHeight!;
    final size = MediaQuery.sizeOf(context);
    final padding = MediaQuery.paddingOf(context);
    final isCompact = size.width < 600;
    final chrome = isCompact ? 186.0 : 164.0;
    final raw = size.height - padding.top - padding.bottom - chrome;
    return raw.clamp(340.0, 860.0);
  }

  @override
  Widget build(BuildContext context) {
    if (widget.pageCount <= 0) return const SizedBox.shrink();

    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final isDesktop = _isDesktopPlatform();
    final totalStageHeight = _resolveStageHeight(context);
    const barHeight = 40.0;
    final safePage = _currentPage.clamp(0, widget.pageCount - 1);
    final rangeLabel = widget.pageRangeLabelBuilder?.call(safePage);

    return CallbackShortcuts(
      bindings: {
        const SingleActivator(LogicalKeyboardKey.arrowRight): () =>
            _goToPage(_currentPage + 1),
        const SingleActivator(LogicalKeyboardKey.arrowLeft): () =>
            _goToPage(_currentPage - 1),
        const SingleActivator(LogicalKeyboardKey.pageDown): () =>
            _goToPage(_currentPage + 1),
        const SingleActivator(LogicalKeyboardKey.pageUp): () =>
            _goToPage(_currentPage - 1),
      },
      child: Focus(
        canRequestFocus: false,
        child: Listener(
          onPointerSignal: _handlePointerSignal,
          child: SizedBox(
            key: const ValueKey('ptilo_horizontal_feed_pager'),
            height: totalStageHeight,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Expanded(
                  child: PageView.builder(
                    key: const ValueKey('ptilo_horizontal_feed_pageview'),
                    controller: _pageController,
                    allowImplicitScrolling: true,
                    physics: const PageScrollPhysics(
                      parent: BouncingScrollPhysics(),
                    ),
                    itemCount: widget.pageCount,
                    onPageChanged: (idx) {
                      setState(() => _currentPage = idx);
                      _boundController?._updatePage(idx, fromUser: true);
                      _maybeNotifyEndReached(idx);
                    },
                    itemBuilder: (context, index) {
                      final innerCtrl = _controllerForPage(index);
                      return _HorizontalFeedPageWrapper(
                        key: ValueKey('ptilo_hpage_$index'),
                        controller: innerCtrl,
                        enableInnerScroll: widget.enableInnerScroll,
                        child: widget.pageBuilder(context, index, innerCtrl),
                      );
                    },
                  ),
                ),
                const SizedBox(height: 8),
                SizedBox(
                  height: barHeight,
                  child: Center(
                    child: Material(
                      key: const ValueKey('ptilo_horizontal_feed_page_bar'),
                      color: scheme.surfaceContainerHigh.withValues(
                        alpha: 0.92,
                      ),
                      shape: StadiumBorder(
                        side: BorderSide(
                          color: scheme.outlineVariant.withValues(alpha: 0.45),
                        ),
                      ),
                      child: Padding(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 6,
                          vertical: 3,
                        ),
                        child: Row(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            IconButton(
                              key: const ValueKey('ptilo_hpage_prev_btn'),
                              onPressed: safePage > 0
                                  ? () => _goToPage(safePage - 1)
                                  : null,
                              tooltip: ptiloL10n(context, '上一页', 'Previous'),
                              visualDensity: VisualDensity.compact,
                              constraints: const BoxConstraints.tightFor(
                                width: 32,
                                height: 32,
                              ),
                              padding: EdgeInsets.zero,
                              icon: const Icon(
                                Icons.chevron_left_rounded,
                                size: 20,
                              ),
                            ),
                            const SizedBox(width: 4),
                            if (widget.pageCount <= 9) ...[
                              _PageDotStrip(
                                count: widget.pageCount,
                                activeIndex: safePage,
                                onTapDot: _goToPage,
                              ),
                              const SizedBox(width: 8),
                            ],
                            InkWell(
                              borderRadius: BorderRadius.circular(999),
                              onTap: widget.onTapPageCounter ??
                                  _boundController?.onOpenJumpDialog,
                              child: Padding(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 6,
                                  vertical: 4,
                                ),
                                child: Text(
                                  '${safePage + 1} / ${widget.pageCount}',
                                  key: const ValueKey('ptilo_hpage_counter'),
                                  style: tt.labelMedium?.copyWith(
                                    fontWeight: FontWeight.w800,
                                    color: scheme.onSurface,
                                    fontFeatures: const [
                                      FontFeature.tabularFigures(),
                                    ],
                                  ),
                                ),
                              ),
                            ),
                            if (rangeLabel != null &&
                                rangeLabel.isNotEmpty) ...[
                              const SizedBox(width: 6),
                              Text(
                                '· $rangeLabel',
                                style: tt.labelSmall?.copyWith(
                                  color: scheme.onSurfaceVariant,
                                ),
                              ),
                            ],
                            if (isDesktop && widget.pageCount > 1) ...[
                              const SizedBox(width: 8),
                              Container(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 7,
                                  vertical: 2,
                                ),
                                decoration: BoxDecoration(
                                  color: scheme.secondaryContainer.withValues(
                                    alpha: 0.7,
                                  ),
                                  borderRadius: BorderRadius.circular(999),
                                ),
                                child: Text(
                                  ptiloL10n(context, '滚轮切页', 'Wheel'),
                                  style: tt.labelSmall?.copyWith(
                                    fontSize: 10,
                                    color: scheme.onSecondaryContainer,
                                    fontWeight: FontWeight.w600,
                                  ),
                                ),
                              ),
                            ],
                            if (safePage > 1) ...[
                              const SizedBox(width: 2),
                              IconButton(
                                key: const ValueKey('ptilo_hpage_first_btn'),
                                onPressed: () => _goToPage(0),
                                tooltip: ptiloL10n(
                                  context,
                                  '回到第 1 页',
                                  'First Page',
                                ),
                                visualDensity: VisualDensity.compact,
                                constraints: const BoxConstraints.tightFor(
                                  width: 28,
                                  height: 28,
                                ),
                                padding: EdgeInsets.zero,
                                icon: const Icon(
                                  Icons.first_page_rounded,
                                  size: 17,
                                ),
                              ),
                            ],
                            const SizedBox(width: 4),
                            IconButton(
                              key: const ValueKey('ptilo_hpage_next_btn'),
                              onPressed: safePage < widget.pageCount - 1
                                  ? () => _goToPage(safePage + 1)
                                  : null,
                              tooltip: ptiloL10n(context, '下一页', 'Next'),
                              visualDensity: VisualDensity.compact,
                              constraints: const BoxConstraints.tightFor(
                                width: 32,
                                height: 32,
                              ),
                              padding: EdgeInsets.zero,
                              icon: const Icon(
                                Icons.chevron_right_rounded,
                                size: 20,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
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

class _HorizontalFeedPageWrapper extends StatefulWidget {
  const _HorizontalFeedPageWrapper({
    super.key,
    required this.controller,
    required this.enableInnerScroll,
    required this.child,
  });

  final ScrollController controller;
  final bool enableInnerScroll;
  final Widget child;

  @override
  State<_HorizontalFeedPageWrapper> createState() =>
      _HorizontalFeedPageWrapperState();
}

class _HorizontalFeedPageWrapperState extends State<_HorizontalFeedPageWrapper>
    with AutomaticKeepAliveClientMixin {
  @override
  bool get wantKeepAlive => true;

  @override
  Widget build(BuildContext context) {
    super.build(context);
    if (!widget.enableInnerScroll) {
      return widget.child;
    }
    return SingleChildScrollView(
      controller: widget.controller,
      primary: false,
      physics: const ClampingScrollPhysics(),
      padding: const EdgeInsets.only(bottom: 4),
      child: widget.child,
    );
  }
}

class _PageDotStrip extends StatelessWidget {
  const _PageDotStrip({
    required this.count,
    required this.activeIndex,
    required this.onTapDot,
  });

  final int count;
  final int activeIndex;
  final ValueChanged<int> onTapDot;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        for (var i = 0; i < count; i++)
          GestureDetector(
            onTap: () => onTapDot(i),
            behavior: HitTestBehavior.opaque,
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 2.5, vertical: 6),
              child: AnimatedContainer(
                duration: VenireMotion.fastEffects,
                curve: VenireMotion.standardSpatialCurve,
                height: 6,
                width: i == activeIndex ? 16 : 6,
                decoration: BoxDecoration(
                  color: i == activeIndex
                      ? scheme.primary
                      : scheme.outlineVariant.withValues(alpha: 0.75),
                  borderRadius: BorderRadius.circular(999),
                ),
              ),
            ),
          ),
      ],
    );
  }
}

/// 瀑布流横向分页 Sliver：按视口高度与列数动态平衡分桶，每页渲染独立 `VenireMasonryGrid`。
class PtiloHorizontalMasonrySliver<T> extends StatelessWidget {
  const PtiloHorizontalMasonrySliver({
    super.key,
    required this.items,
    required this.columnCount,
    required this.itemBuilder,
    this.mainAxisSpacing = 12,
    this.crossAxisSpacing = 12,
  });

  final List<T> items;
  final int columnCount;
  final Widget Function(BuildContext context, T item, int index) itemBuilder;
  final double mainAxisSpacing;
  final double crossAxisSpacing;

  @override
  Widget build(BuildContext context) {
    if (items.isEmpty) {
      return const SliverToBoxAdapter(child: SizedBox.shrink());
    }
    final store = PtiloCardSettingsScope.storeOf(context);
    final rawAspect = store?.stringValue('cards.cardAspectMode', 'MASONRY') ?? '';
    final aspectMode = switch (rawAspect.toLowerCase()) {
      'square' => PtiloCardAspectMode.square,
      'portrait' => PtiloCardAspectMode.portrait,
      'landscape' => PtiloCardAspectMode.landscape,
      _ => PtiloCardAspectMode.masonry,
    };
    final rawStyle = store?.stringValue('cards.cardInfoStyle', 'OVERLAY') ?? '';
    final infoStyle = switch (rawStyle.toLowerCase()) {
      'below' => PtiloCardInfoStyle.below,
      'minimal' => PtiloCardInfoStyle.minimal,
      _ => PtiloCardInfoStyle.overlay,
    };

    return SliverToBoxAdapter(
      child: LayoutBuilder(
        builder: (context, constraints) {
          final viewportWidth = constraints.maxWidth.isFinite
              ? constraints.maxWidth
              : MediaQuery.sizeOf(context).width;
          final size = MediaQuery.sizeOf(context);
          final padding = MediaQuery.paddingOf(context);
          final chrome = size.width < 600 ? 186.0 : 164.0;
          final stageHeight = (size.height - padding.top - padding.bottom - chrome)
              .clamp(340.0, 860.0);
          final pageContentHeight = math.max(260.0, stageHeight - 52.0);
          final pages = packPtiloHorizontalMasonryPages<T>(
            items: items,
            columnCount: columnCount,
            viewportWidth: viewportWidth,
            pageContentHeight: pageContentHeight,
            mainAxisSpacing: mainAxisSpacing,
            crossAxisSpacing: crossAxisSpacing,
            aspectMode: aspectMode,
            infoStyle: infoStyle,
          );

          return PtiloHorizontalFeedPager(
            pageCount: pages.length,
            itemCount: items.length,
            stageHeight: stageHeight,
            modeLabel: 'masonry',
            pageItemStarts: [for (final p in pages) p.startIndex],
            pageRangeLabelBuilder: (pageIndex) {
              final slice = pages[pageIndex];
              final start = slice.startIndex + 1;
              final end = slice.startIndex + slice.items.length;
              return '$start–$end / ${items.length}';
            },
            pageBuilder: (ctx, pageIndex, _) {
              final slice = pages[pageIndex];
              return VenireMasonryGrid<T>(
                items: slice.items,
                columnCount: columnCount,
                mainAxisSpacing: mainAxisSpacing,
                crossAxisSpacing: crossAxisSpacing,
                itemBuilder: (itemCtx, item, localIdx) =>
                    itemBuilder(itemCtx, item, slice.startIndex + localIdx),
              );
            },
          );
        },
      ),
    );
  }
}
