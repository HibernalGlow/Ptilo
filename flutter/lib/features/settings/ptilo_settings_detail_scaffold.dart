import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_outline_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

/// Ptilo 设置详情页统一滚动外壳（基于 `venire_settings_kit`）：
/// - 接入 [VenireSettingScrollSpyScope] 自动追踪阅读位置与跨栏搜索跳转；
/// - 顶部使用 [VenireSettingStickyOutlineSliver] 吸顶目录胶囊（不再随列表滚走）；
/// - 自动把命中 `anchorKeys` 的子块包装为 [VenireSettingSectionAnchor] 以支持滚动感知与脉冲高亮。
class PtiloSettingsDetailScrollScaffold extends StatelessWidget {
  const PtiloSettingsDetailScrollScaffold({
    super.key,
    required this.section,
    required this.header,
    required this.children,
    required this.backgroundColor,
    this.scrollViewKey,
    this.restorationId,
    this.anchorKeys = const <Key>[],
    this.declaredSections = const <VenireSettingSectionSpec>[],
    this.horizontalPadding = 22,
    this.topPadding = 20,
    this.bottomPadding = 110,
    this.itemSpacing = 14,
    this.schemaSection,
    this.columnWidths = const VenireSettingsColumnWidths(
      reading: ptiloSettingsPaneMaxWidth,
    ),
  });

  final PtiloSettingSection section;
  final Widget header;
  final List<Widget> children;
  final Color backgroundColor;
  final Key? scrollViewKey;
  final String? restorationId;
  final List<Key> anchorKeys;
  final List<VenireSettingSectionSpec> declaredSections;
  final double horizontalPadding;
  final double topPadding;
  final double bottomPadding;
  final double itemSpacing;
  final Widget? schemaSection;

  /// 阅读列 / 舞台列宽度；被 [VenireSettingsWideSlot] 包裹的子项走舞台宽。
  final VenireSettingsColumnWidths columnWidths;

  /// 先按原始子项判定是否舞台，再包锚点，最后居中限宽。
  /// 按详情区实际可用宽度自适应：≥1100 放宽阅读列到 760，舞台列随之铺满。
  /// 连续自适应：阅读列 = 可用宽度（下限为原阅读列，上限 960）；舞台列铺满。
  VenireSettingsColumnWidths _adaptiveWidths(double available) {
    final reading = available.clamp(columnWidths.reading, 960.0).toDouble();
    return VenireSettingsColumnWidths(
      reading: reading,
      wide: available > reading ? available : reading,
    );
  }

  Widget _layoutChild(Widget child, VenireSettingsColumnWidths widths) {
    final maxWidth = child is VenireSettingsWideSlot
        ? widths.wide
        : widths.reading;
    return Align(
      alignment: Alignment.topCenter,
      child: ConstrainedBox(
        constraints: BoxConstraints(maxWidth: maxWidth),
        child: _wrapChild(child),
      ),
    );
  }

  Widget _wrapChild(Widget child) {
    final key = child.key;
    if (key != null && anchorKeys.isNotEmpty && declaredSections.isNotEmpty) {
      final idx = anchorKeys.indexOf(key);
      if (idx >= 0 && idx < declaredSections.length) {
        final spec = declaredSections[idx];
        return VenireSettingSectionAnchor(
          sectionId: spec.id,
          title: spec.title,
          icon: spec.icon,
          child: child,
        );
      }
    }
    return child;
  }

  @override
  Widget build(BuildContext context) {
    return VenireSettingScrollSpyScope(
      pageId: section.name,
      declaredSections: declaredSections,
      leadingInsetPx: 64.0,
      onFocusEntry: (entryId) => ptiloSchemaFieldFocusRequest.value = entryId,
      child: Material(
        color: backgroundColor,
        child: LayoutBuilder(
          builder: (context, constraints) {
            final widths = _adaptiveWidths(
              constraints.maxWidth - horizontalPadding * 2,
            );
            return CustomScrollView(
              key: scrollViewKey,
              restorationId: restorationId,
              slivers: [
                SliverPadding(
                  padding: EdgeInsets.fromLTRB(
                    horizontalPadding,
                    topPadding,
                    horizontalPadding,
                    0,
                  ),
                  sliver: SliverToBoxAdapter(
                    child: Align(
                      alignment: Alignment.topCenter,
                      child: ConstrainedBox(
                        constraints: BoxConstraints(maxWidth: widths.reading),
                        child: header,
                      ),
                    ),
                  ),
                ),
                VenireSettingStickyOutlineSliver(
                  maxWidth: widths.reading,
                  backgroundColor: backgroundColor,
                  pillKey: const ValueKey('ptilo_settings_jump_pill'),
                  padding: EdgeInsets.fromLTRB(
                    horizontalPadding,
                    4,
                    horizontalPadding,
                    4,
                  ),
                ),
                SliverPadding(
                  padding: EdgeInsets.fromLTRB(
                    horizontalPadding,
                    10,
                    horizontalPadding,
                    bottomPadding,
                  ),
                  sliver: SliverList.list(
                    children: [
                      for (var i = 0; i < children.length; i++) ...[
                        _layoutChild(children[i], widths),
                        if (i < children.length - 1 || schemaSection != null)
                          SizedBox(height: itemSpacing),
                      ],
                      if (schemaSection != null)
                        venireConstrainSettingsChild(
                          VenireSettingSectionAnchor(
                            sectionId: '${section.name}.schema',
                            child: schemaSection!,
                          ),
                          widths: widths,
                        ),
                    ],
                  ),
                ),
              ],
            );
          },
        ),
      ),
    );
  }
}
