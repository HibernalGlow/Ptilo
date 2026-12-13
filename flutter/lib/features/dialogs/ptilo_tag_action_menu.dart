import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/semantics.dart';
import 'package:flutter/services.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 全局防重入闸门：作品卡上下文菜单与标签上下文菜单共用，
/// 确保信息流卡片覆层标签触发长按/右键时绝不冒泡触发父卡片菜单。
abstract final class PtiloContextMenuGuard {
  static bool _opening = false;

  static bool get isOpening => _opening;

  static Future<T?> runExclusive<T>(Future<T?> Function() action) async {
    if (_opening) return null;
    _opening = true;
    try {
      return await action();
    } finally {
      _opening = false;
    }
  }
}

/// 1:1 对齐原版 `PtiloTagMenuClickable.kt` + `PtiloExpressiveTagActionMenu.kt`：
/// 支持单击（可选，详情 Bento 开启，多选态下切换选中）、长按、右键、`Shift+F10` 与无障碍动作。
class PtiloTagMenuRegion extends StatelessWidget {
  const PtiloTagMenuRegion({
    super.key,
    required this.tag,
    required this.child,
    this.isFavorite = false,
    this.isMuted = false,
    this.isSelected = false,
    this.multiSelectMode = false,
    this.openMenuOnTap = false,
    this.onTapDirect,
    this.onToggleFavorite,
    this.onToggleMute,
    this.onSearchTagFromMenu,
    this.onToggleSelection,
    this.onInspectMeaning,
    this.onCopiedFeedback,
  });

  final String tag;
  final Widget child;
  final bool isFavorite;
  final bool isMuted;
  final bool isSelected;
  final bool multiSelectMode;
  final bool openMenuOnTap;
  final VoidCallback? onTapDirect;
  final VoidCallback? onToggleFavorite;
  final VoidCallback? onToggleMute;

  /// 来自标签菜单的「搜索此标签」回调（按 CMP 约定必开浮动搜索气泡）。
  final ValueChanged<String>? onSearchTagFromMenu;
  final VoidCallback? onToggleSelection;
  final VoidCallback? onInspectMeaning;
  final ValueChanged<String>? onCopiedFeedback;

  String get _cleanTag => tag.trim().replaceFirst(RegExp(r'^#+'), '').trim();

  Future<void> _showTagMenu(BuildContext context, Offset globalPos) async {
    final clean = _cleanTag;
    if (clean.isEmpty) return;
    final navBox =
        Navigator.maybeOf(context)?.context.findRenderObject() as RenderBox?;
    final localAnchor = navBox != null
        ? navBox.globalToLocal(globalPos) & const Size(1, 1)
        : globalPos & const Size(1, 1);
    final pixivUrl = 'https://www.pixiv.net/tags/$clean';

    await PtiloContextMenuGuard.runExclusive(() async {
      await showVenireAnchoredMenu(
        context: context,
        anchorOf: () => localAnchor,
        placement: PopupPlacement.belowPoint,
        items: [
          if (onInspectMeaning != null)
            VenireMoreMenuItem(
              key: const ValueKey('ptilo_tag_menu_meaning'),
              icon: Icons.auto_stories_rounded,
              label: '查看中文含义 / 百科解释',
              onPressed: () => onInspectMeaning?.call(),
            ),
          VenireMoreMenuItem(
            key: const ValueKey('ptilo_tag_menu_favorite'),
            icon: isFavorite
                ? Icons.favorite_rounded
                : Icons.favorite_border_rounded,
            label: isFavorite ? '取消收藏标签' : '收藏此标签',
            checked: isFavorite,
            onPressed: () => onToggleFavorite?.call(),
          ),
          VenireMoreMenuItem(
            key: const ValueKey('ptilo_tag_menu_mute'),
            icon: isMuted ? Icons.check_circle_outline : Icons.block_rounded,
            label: isMuted ? '解除标签屏蔽' : '屏蔽此标签',
            danger: !isMuted,
            onPressed: () => onToggleMute?.call(),
          ),
          if (onSearchTagFromMenu != null)
            VenireMoreMenuItem(
              key: const ValueKey('ptilo_tag_menu_search'),
              icon: Icons.search_rounded,
              label: '搜索此标签',
              onPressed: () => onSearchTagFromMenu?.call(clean),
            ),
          if (onToggleSelection != null)
            VenireMoreMenuItem(
              key: const ValueKey('ptilo_tag_menu_select'),
              icon: isSelected
                  ? Icons.check_box_rounded
                  : Icons.check_box_outline_blank_rounded,
              label: isSelected ? '取消选中此标签' : '选中此标签',
              checked: isSelected,
              onPressed: () => onToggleSelection?.call(),
            ),
          VenireMoreMenuItem(
            key: const ValueKey('ptilo_tag_menu_copy'),
            icon: Icons.copy_rounded,
            label: '复制标签原名',
            dividerBefore: true,
            onPressed: () {
              unawaited(Clipboard.setData(ClipboardData(text: clean)));
              onCopiedFeedback?.call('已复制「$clean」');
            },
          ),
          VenireMoreMenuItem(
            key: const ValueKey('ptilo_tag_menu_copy_link'),
            icon: Icons.link_rounded,
            label: '复制 Pixiv 标签链接',
            onPressed: () {
              unawaited(Clipboard.setData(ClipboardData(text: pixivUrl)));
              onCopiedFeedback?.call('已复制 Pixiv 标签链接');
            },
          ),
        ],
      );
      return null;
    });
  }

  void _showMenuAtCenter(BuildContext context) {
    final box = context.findRenderObject() as RenderBox?;
    if (box == null || !box.hasSize) return;
    final center = box.localToGlobal(box.size.center(Offset.zero));
    _showTagMenu(context, center);
  }

  void _handleTap(BuildContext context) {
    if (multiSelectMode && onToggleSelection != null) {
      onToggleSelection!();
      return;
    }
    if (openMenuOnTap) {
      _showMenuAtCenter(context);
      return;
    }
    onTapDirect?.call();
  }

  @override
  Widget build(BuildContext context) {
    final clean = _cleanTag;
    return CallbackShortcuts(
      bindings: {
        const SingleActivator(LogicalKeyboardKey.f10, shift: true): () =>
            _showMenuAtCenter(context),
      },
      child: Semantics(
        button: true,
        selected: isSelected,
        label: '#$clean',
        customSemanticsActions: {
          const CustomSemanticsAction(label: '打开标签菜单'): () =>
              _showMenuAtCenter(context),
        },
        child: GestureDetector(
          key: ValueKey('ptilo_tag_region_$clean'),
          behavior: HitTestBehavior.opaque,
          onTap: () => _handleTap(context),
          onLongPressStart: (d) => _showTagMenu(context, d.globalPosition),
          onSecondaryTapDown: (d) => _showTagMenu(context, d.globalPosition),
          child: child,
        ),
      ),
    );
  }
}
