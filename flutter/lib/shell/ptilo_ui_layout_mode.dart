import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

/// Ptilo 界面形态（移动端 / 桌面端 / 自动跟随宽度）的持久化设置键。
const String kPtiloUiLayoutModeKey = 'navigation.uiLayoutMode';

/// Ptilo 界面形态模式：
/// - [auto]：按容器宽度自动切换（`< 600dp` 自动切移动端 UI，否则桌面/平板 UI）；
/// - [mobile]：强制使用移动端 UI（底部悬浮/通栏 Dock、品牌顶栏、移动推荐流、单栏设置）；
/// - [desktop]：强制使用桌面端 UI（侧边栏导航、桌面推荐/发现视图、双栏设置）。
enum PtiloUiLayoutMode {
  auto('AUTO'),
  mobile('MOBILE'),
  desktop('DESKTOP');

  const PtiloUiLayoutMode(this.storageValue);

  final String storageValue;

  static PtiloUiLayoutMode fromStorage(String raw) {
    final normalized = raw.trim().toUpperCase();
    for (final mode in values) {
      if (mode.storageValue == normalized ||
          mode.name.toUpperCase() == normalized) {
        return mode;
      }
    }
    return PtiloUiLayoutMode.auto;
  }

  /// 基于实际容器宽度返回是否应呈现移动端 UI。
  bool resolveIsPhone(double actualWidth) => switch (this) {
    PtiloUiLayoutMode.auto => actualWidth < 600.0,
    PtiloUiLayoutMode.mobile => true,
    PtiloUiLayoutMode.desktop => false,
  };

  /// 供 [VenireResponsiveContainer.viewportClassResolver] 使用：
  /// - [auto] 返回 `null` 保持宽度自动分档；
  /// - [mobile] 强制返回 [VenireViewportClass.compact]；
  /// - [desktop] 宽屏维持 [VenireViewportClass.expanded]，窄屏回落 [VenireViewportClass.medium]。
  VenireViewportClass? resolveViewportClassOverride(double actualWidth) =>
      switch (this) {
        PtiloUiLayoutMode.auto => null,
        PtiloUiLayoutMode.mobile => VenireViewportClass.compact,
        PtiloUiLayoutMode.desktop =>
          actualWidth >= 1024.0
              ? VenireViewportClass.expanded
              : VenireViewportClass.medium,
      };

  /// 一键快捷切换：
  /// - 立即翻转当前可见的移动端 / 桌面端 UI 形态；
  /// - 若目标形态与当前窗口自然宽度一致，自动回归 [auto] 以便后续缩放仍可自动适配。
  PtiloUiLayoutMode quickToggle({required double actualWidth}) {
    final naturalIsPhone = actualWidth < 600.0;
    final effectiveIsPhone = resolveIsPhone(actualWidth);
    final targetIsPhone = !effectiveIsPhone;
    if (targetIsPhone == naturalIsPhone) {
      return PtiloUiLayoutMode.auto;
    }
    return targetIsPhone ? PtiloUiLayoutMode.mobile : PtiloUiLayoutMode.desktop;
  }

  /// 快捷键提示文案（macOS 显示 `⌘⇧M`，其他桌面平台显示 `Ctrl+Shift+M`）。
  static String get shortcutHint {
    if (kIsWeb) return 'Ctrl+Shift+M';
    return defaultTargetPlatform == TargetPlatform.macOS
        ? '⌘⇧M'
        : 'Ctrl+Shift+M';
  }
}

/// 向下传递 Ptilo 当前 UI 形态与快捷切换能力，供移动端顶栏、侧栏快捷区及页面内组件复用。
class PtiloUiModeScope extends InheritedWidget {
  const PtiloUiModeScope({
    super.key,
    required this.mode,
    required this.isMobileUi,
    required this.onQuickToggle,
    required this.onSelectMode,
    required super.child,
  });

  final PtiloUiLayoutMode mode;
  final bool isMobileUi;
  final VoidCallback onQuickToggle;
  final ValueChanged<PtiloUiLayoutMode> onSelectMode;

  static PtiloUiModeScope? maybeOf(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<PtiloUiModeScope>();

  @override
  bool updateShouldNotify(PtiloUiModeScope oldWidget) =>
      mode != oldWidget.mode || isMobileUi != oldWidget.isMobileUi;
}
