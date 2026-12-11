import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// Ptilo 业务侧的共享 FlClash Glyph 适配器。
///
/// 统一委托给 `venire_design_system` 中的 [VenireGlyphs.resolve]，
/// 为 Ptilo 的导航、操作栏、便当设置、详情与筛选控件提供统一的
/// 「未选中描边（fill=0）↔ 选中实心（fill=1）」双态绘制能力。
abstract final class PtiloGlyphIcons {
  /// 将 Material [IconData] 映射到共享 FlClash [Glyph] 及其默认填充状态。
  /// 命中时返回 `(glyph, defaultFilled)`；未命中时返回 `null` 由调用方回退原生 [Icon]。
  static ({Glyph glyph, bool filled})? resolve(IconData icon) =>
      VenireGlyphs.resolve(icon);
}

/// Ptilo 通用双态图标组件：委托给 [VenireAutoGlyphIcon]，优先渲染共享
/// FlClash [GlyphIcon] / [AnimatedGlyphIcon]，支持未选中描边（`filled: false`）
/// 与选中填充（`filled: true`）两种状态；若传入未收录的 [IconData]，平滑回退原生 [Icon]。
class PtiloGlyphIcon extends StatelessWidget {
  const PtiloGlyphIcon(
    this.glyph, {
    super.key,
    this.filled = false,
    this.animated = false,
    this.size,
    this.color,
  }) : iconData = null;

  const PtiloGlyphIcon.fromIconData(
    this.iconData, {
    super.key,
    this.filled,
    this.animated = false,
    this.size,
    this.color,
  }) : glyph = null;

  final Glyph? glyph;
  final IconData? iconData;
  final bool? filled;
  final bool animated;
  final double? size;
  final Color? color;

  @override
  Widget build(BuildContext context) {
    if (glyph != null) {
      return VenireAutoGlyphIcon(
        glyph!,
        filled: filled ?? false,
        animated: animated,
        size: size,
        color: color,
      );
    }
    if (iconData != null) {
      return VenireAutoGlyphIcon.fromIconData(
        iconData,
        filled: filled,
        animated: animated,
        size: size,
        color: color,
      );
    }
    return const SizedBox.shrink();
  }
}
