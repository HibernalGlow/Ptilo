import 'package:flutter/widgets.dart';

/// 为本地内容接入预览、菜单和拖放，卡片排版与手势仍由标准信息流处理。
class PtiloFeedCardAdapter {
  const PtiloFeedCardAdapter({
    required this.preview,
    required this.showMenu,
    required this.wrapDrag,
  });

  final Widget Function(BoxFit fit, ValueChanged<Size>? onImageSize) preview;
  final Future<void> Function(Offset? anchor) showMenu;
  final Widget Function(Widget child) wrapDrag;
}
