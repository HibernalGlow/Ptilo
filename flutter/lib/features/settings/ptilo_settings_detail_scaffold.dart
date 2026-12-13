import 'package:flutter/material.dart';

import 'ptilo_settings_control_stage.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_outline_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

/// Ptilo 设置详情页统一外壳（基于 `venire_settings_kit`）：
/// - 当详情页包含「实时舞台（leadChildren）」时：
///   彻底去除顶部冗余的多 Tab 切换栏，直接以全宽 Expressive Bento 实时舞台作为统一主工作区，
///   所有核心设置在舞台与加权 Bento 网格内直接操作；其余高级/细项收敛在舞台下方按需展开。
/// - 无实时舞台但有 `>= 2` 分区时保持标准 [VenireSettingsSectionDeck]；
/// - 单分区或无显式分区时回退为标准单列滚动容器。
class PtiloSettingsDetailScrollScaffold extends StatefulWidget {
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
    this.itemSpacing = 8,
    this.stageValues,
    this.stageActions = const {},
    this.stagePreview,
    this.schemaSection,
    this.initialLayoutMode = VenireSettingsLayoutMode.horizontal,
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
  final Map<String, String>? stageValues;
  final Widget? stagePreview;
  final Map<String, Widget> stageActions;
  final Widget? schemaSection;
  final VenireSettingsLayoutMode initialLayoutMode;

  /// 阅读列 / 舞台列宽度；被 [VenireSettingsWideSlot] 包裹的子项走舞台宽。
  final VenireSettingsColumnWidths columnWidths;

  @override
  State<PtiloSettingsDetailScrollScaffold> createState() =>
      _PtiloSettingsDetailScrollScaffoldState();
}

class _PtiloSettingsDetailScrollScaffoldState
    extends State<PtiloSettingsDetailScrollScaffold> {
  late String _activeDeckId;

  String get _liveStageDeckId => '${widget.section.name}.live_stage';

  void _onExternalJump() {
    final target = venireSettingSectionJumpRequest.value;
    if (target == null || target.pageId != widget.section.name) return;
    if (mounted && _activeDeckId != target.sectionId) {
      setState(() => _activeDeckId = target.sectionId);
    }
  }

  @override
  void initState() {
    super.initState();
    _activeDeckId = _liveStageDeckId;
    venireSettingSectionJumpRequest.addListener(_onExternalJump);
  }

  @override
  void didUpdateWidget(covariant PtiloSettingsDetailScrollScaffold oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.section != widget.section) {
      _activeDeckId = _liveStageDeckId;
    }
  }

  @override
  void dispose() {
    venireSettingSectionJumpRequest.removeListener(_onExternalJump);
    super.dispose();
  }

  /// 连续自适应：阅读列 = 可用宽度（下限为原阅读列，上限 960）；舞台列铺满。
  VenireSettingsColumnWidths _adaptiveWidths(double available) {
    final safeAvailable = available > 0
        ? available
        : widget.columnWidths.reading;
    final reading = safeAvailable
        .clamp(
          safeAvailable < widget.columnWidths.reading
              ? safeAvailable
              : widget.columnWidths.reading,
          960.0,
        )
        .toDouble();
    return VenireSettingsColumnWidths(
      reading: reading,
      wide: safeAvailable > reading ? safeAvailable : reading,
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
    if (key != null &&
        widget.anchorKeys.isNotEmpty &&
        widget.declaredSections.isNotEmpty) {
      final idx = widget.anchorKeys.indexOf(key);
      if (idx >= 0 && idx < widget.declaredSections.length) {
        final spec = widget.declaredSections[idx];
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

  static bool _isPureSpacer(Widget w) => w is SizedBox && w.child == null;

  static List<Widget> _trimTrailingSpacers(List<Widget> list) {
    var end = list.length;
    while (end > 0 && _isPureSpacer(list[end - 1])) {
      end--;
    }
    return end == list.length ? list : list.sublist(0, end);
  }

  (_PartitionedSections, List<Widget>) _partitionChildren() {
    if (widget.anchorKeys.isEmpty || widget.declaredSections.isEmpty) {
      return (const _PartitionedSections([]), widget.children);
    }

    final lead = <Widget>[];
    final buckets = <_SectionBucket>[];
    _SectionBucket? current;

    for (final child in widget.children) {
      final key = child.key;
      final idx = key == null ? -1 : widget.anchorKeys.indexOf(key);
      if (idx >= 0 && idx < widget.declaredSections.length) {
        final spec = widget.declaredSections[idx];
        current = _SectionBucket(
          id: spec.id,
          title: spec.title,
          icon: spec.icon,
          widgets: [child],
        );
        buckets.add(current);
      } else if (current != null) {
        current.widgets.add(child);
      } else {
        lead.add(child);
      }
    }

    if (widget.schemaSection != null && buckets.isNotEmpty) {
      buckets.add(
        _SectionBucket(
          id: '${widget.section.name}.schema',
          title: '更多设置',
          icon: Icons.tune_rounded,
          widgets: [widget.schemaSection!],
        ),
      );
    }

    final trimmedBuckets = [
      for (final b in buckets)
        _SectionBucket(
          id: b.id,
          title: b.title,
          icon: b.icon,
          widgets: _trimTrailingSpacers(b.widgets),
        ),
    ];
    return (_PartitionedSections(trimmedBuckets), _trimTrailingSpacers(lead));
  }

  Widget _buildBucketColumn(
    _SectionBucket bucket,
    VenireSettingsColumnWidths widths,
  ) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        for (var i = 0; i < bucket.widgets.length; i++) ...[
          _layoutChild(bucket.widgets[i], widths),
          if (widget.itemSpacing > 0 && i < bucket.widgets.length - 1)
            SizedBox(height: widget.itemSpacing),
        ],
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    final (partitioned, leading) = _partitionChildren();
    final stageValues = widget.stageValues;
    final schemaId = '${widget.section.name}.schema';
    final panels = partitioned.buckets.where((b) => b.id != schemaId);
    final usePanelStage = stageValues != null && panels.isNotEmpty;
    final leadChildren = usePanelStage
        ? [
            VenireSettingsWideSlot(
              child: PtiloSettingsControlStage(
                name: widget.section.name,
                preview: widget.stagePreview,
                actions: widget.stageActions,
                panels: [
                  for (final b in panels)
                    (
                      id: b.id,
                      title: b.title,
                      icon: b.icon ?? Icons.tune_rounded,
                      value: stageValues[b.id] ?? '',
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        spacing: 8,
                        children: [
                          for (final child in b.widgets)
                            if (!_isPureSpacer(child)) _wrapChild(child),
                        ],
                      ),
                    ),
                ],
              ),
            ),
            ...leading,
          ]
        : leading;
    final hasLiveStage = leadChildren.isNotEmpty;

    // 当页面拥有实时舞台时，彻底去除顶部/底部一切旧 Tab 栏与「更多细项设置」折叠条：
    // 首屏全宽呈现 Expressive Bento 实时舞台，页面剩余未迁移的独立分区直接展开在下方，不折叠隐藏。
    if (hasLiveStage) {
      final remainingBuckets = [
        for (final b in partitioned.buckets)
          if (usePanelStage ? b.id == schemaId : b.id != schemaId) b,
      ];
      return VenireSettingScrollSpyScope(
        pageId: widget.section.name,
        declaredSections: widget.declaredSections,
        leadingInsetPx: 64.0,
        onFocusEntry: (entryId) => ptiloSchemaFieldFocusRequest.value = entryId,
        child: Material(
          color: widget.backgroundColor,
          child: LayoutBuilder(
            builder: (context, constraints) {
              final fullWidths = _adaptiveWidths(
                constraints.maxWidth - widget.horizontalPadding * 2,
              );

              return CustomScrollView(
                key: widget.scrollViewKey,
                restorationId: widget.restorationId,
                slivers: [
                  SliverPadding(
                    padding: EdgeInsets.fromLTRB(
                      widget.horizontalPadding,
                      widget.topPadding,
                      widget.horizontalPadding,
                      12,
                    ),
                    sliver: SliverToBoxAdapter(
                      child: Align(
                        alignment: Alignment.topCenter,
                        child: ConstrainedBox(
                          constraints: BoxConstraints(
                            maxWidth: fullWidths.wide,
                          ),
                          child: widget.header,
                        ),
                      ),
                    ),
                  ),
                  SliverPadding(
                    padding: EdgeInsets.fromLTRB(
                      widget.horizontalPadding,
                      0,
                      widget.horizontalPadding,
                      remainingBuckets.isEmpty ? widget.bottomPadding : 8,
                    ),
                    sliver: SliverToBoxAdapter(
                      child: Column(
                        mainAxisSize: MainAxisSize.min,
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          for (var i = 0; i < leadChildren.length; i++) ...[
                            _layoutChild(leadChildren[i], fullWidths),
                            if (widget.itemSpacing > 0 &&
                                i < leadChildren.length - 1)
                              SizedBox(height: widget.itemSpacing),
                          ],
                        ],
                      ),
                    ),
                  ),
                  if (remainingBuckets.isNotEmpty)
                    SliverPadding(
                      padding: EdgeInsets.fromLTRB(
                        widget.horizontalPadding,
                        0,
                        widget.horizontalPadding,
                        widget.bottomPadding,
                      ),
                      sliver: SliverList.list(
                        children: [
                          for (var i = 0; i < remainingBuckets.length; i++) ...[
                            _buildBucketColumn(remainingBuckets[i], fullWidths),
                            if (i < remainingBuckets.length - 1)
                              SizedBox(height: widget.itemSpacing),
                          ],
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

    if (partitioned.buckets.length >= 2) {
      return Material(
        color: widget.backgroundColor,
        child: LayoutBuilder(
          builder: (context, constraints) {
            final fullWidths = _adaptiveWidths(
              constraints.maxWidth - widget.horizontalPadding * 2,
            );
            final headerSidePad =
                ((constraints.maxWidth - fullWidths.reading) / 2)
                    .clamp(widget.horizontalPadding, double.infinity)
                    .toDouble();

            final deckItems = <VenireSettingDeckItem>[
              for (final bucket in partitioned.buckets)
                VenireSettingDeckItem(
                  id: bucket.id,
                  title: bucket.title,
                  icon: bucket.icon,
                  builder: (_) => _buildBucketColumn(bucket, fullWidths),
                ),
            ];

            final deck = VenireSettingsSectionDeck(
              key: ValueKey('settings_section_deck_${widget.section.name}'),
              items: deckItems,
              initialMode: widget.initialLayoutMode,
              showModeToggle: true,
              scrollablePages: true,
              pageId: widget.section.name,
              onActiveSectionChanged: (id) {
                if (_activeDeckId != id) {
                  setState(() => _activeDeckId = id);
                }
              },
              onFocusEntry: (entryId) =>
                  ptiloSchemaFieldFocusRequest.value = entryId,
              pillBarKey: const ValueKey('ptilo_settings_jump_pill'),
              headerPadding: EdgeInsets.fromLTRB(
                headerSidePad,
                8,
                headerSidePad,
                8,
              ),
              pagePadding: EdgeInsets.fromLTRB(
                widget.horizontalPadding,
                6,
                widget.horizontalPadding,
                widget.bottomPadding,
              ),
            );

            return Column(
              key: widget.scrollViewKey,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Padding(
                  padding: EdgeInsets.fromLTRB(
                    widget.horizontalPadding,
                    widget.topPadding,
                    widget.horizontalPadding,
                    0,
                  ),
                  child: Align(
                    alignment: Alignment.topCenter,
                    child: ConstrainedBox(
                      constraints: BoxConstraints(maxWidth: fullWidths.reading),
                      child: widget.header,
                    ),
                  ),
                ),
                Expanded(
                  key: ValueKey('settings_deck_host_${widget.section.name}'),
                  child: deck,
                ),
              ],
            );
          },
        ),
      );
    }

    return VenireSettingScrollSpyScope(
      pageId: widget.section.name,
      declaredSections: widget.declaredSections,
      leadingInsetPx: 64.0,
      onFocusEntry: (entryId) => ptiloSchemaFieldFocusRequest.value = entryId,
      child: Material(
        color: widget.backgroundColor,
        child: LayoutBuilder(
          builder: (context, constraints) {
            final widths = _adaptiveWidths(
              constraints.maxWidth - widget.horizontalPadding * 2,
            );
            return CustomScrollView(
              key: widget.scrollViewKey,
              restorationId: widget.restorationId,
              slivers: [
                SliverPadding(
                  padding: EdgeInsets.fromLTRB(
                    widget.horizontalPadding,
                    widget.topPadding,
                    widget.horizontalPadding,
                    0,
                  ),
                  sliver: SliverToBoxAdapter(
                    child: Align(
                      alignment: Alignment.topCenter,
                      child: ConstrainedBox(
                        constraints: BoxConstraints(maxWidth: widths.reading),
                        child: widget.header,
                      ),
                    ),
                  ),
                ),
                VenireSettingStickyOutlineSliver(
                  maxWidth: widths.reading,
                  backgroundColor: widget.backgroundColor,
                  pillKey: const ValueKey('ptilo_settings_jump_pill'),
                  padding: EdgeInsets.fromLTRB(
                    widget.horizontalPadding,
                    4,
                    widget.horizontalPadding,
                    4,
                  ),
                ),
                SliverPadding(
                  padding: EdgeInsets.fromLTRB(
                    widget.horizontalPadding,
                    10,
                    widget.horizontalPadding,
                    widget.bottomPadding,
                  ),
                  sliver: SliverList.list(
                    children: [
                      for (var i = 0; i < widget.children.length; i++) ...[
                        _layoutChild(widget.children[i], widths),
                        if (i < widget.children.length - 1 ||
                            widget.schemaSection != null)
                          SizedBox(height: widget.itemSpacing),
                      ],
                      if (widget.schemaSection != null)
                        venireConstrainSettingsChild(
                          VenireSettingSectionAnchor(
                            sectionId: '${widget.section.name}.schema',
                            child: widget.schemaSection!,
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

class _SectionBucket {
  const _SectionBucket({
    required this.id,
    required this.title,
    required this.icon,
    required this.widgets,
  });

  final String id;
  final String title;
  final IconData? icon;
  final List<Widget> widgets;
}

class _PartitionedSections {
  const _PartitionedSections(this.buckets);

  final List<_SectionBucket> buckets;
}
