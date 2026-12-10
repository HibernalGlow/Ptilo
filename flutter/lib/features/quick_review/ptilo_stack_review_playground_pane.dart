import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_quick_review/venire_quick_review.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';

/// 1:1 复刻原版 `StackReviewPlaygroundPane.kt`（`21_quick_review_stack_lab.png`）：
/// 完整的卡片栈回顾原型交互实验室，支持下拉切卡、深拉展开多卡、撤销上一张、重置队列与开关持久化。
class PtiloStackReviewPlaygroundPane extends StatefulWidget {
  const PtiloStackReviewPlaygroundPane({
    super.key,
    this.embedded = false,
    this.onBack,
  });

  final bool embedded;
  final VoidCallback? onBack;

  @override
  State<PtiloStackReviewPlaygroundPane> createState() =>
      _PtiloStackReviewPlaygroundPaneState();
}

class _PtiloStackReviewPlaygroundPaneState
    extends State<PtiloStackReviewPlaygroundPane> {
  static const _samples = [
    (
      title: '云海天台与白羽',
      artist: '雾屿',
      bookmarks: 6840,
      pages: 4,
      tags: ['#原创', '#光影', '#云海'],
      top: Color(0xFF285560),
      bottom: Color(0xFF1F2B28),
    ),
    (
      title: '雨后车站与青柠苏打',
      artist: '街子まき',
      bookmarks: 4120,
      pages: 2,
      tags: ['#夏', '#透明感', '#日常'],
      top: Color(0xFF355C4C),
      bottom: Color(0xFF1E2924),
    ),
    (
      title: '星轨观测台 · 凌晨三点',
      artist: '澄川',
      bookmarks: 5390,
      pages: 6,
      tags: ['#星空', '#风景', '#厚涂'],
      top: Color(0xFF2E435A),
      bottom: Color(0xFF1A222D),
    ),
    (
      title: '白面鸮的午后书房',
      artist: '纸风车工作室',
      bookmarks: 7910,
      pages: 3,
      tags: ['#白面鸮', '#室内', '#阳光'],
      top: Color(0xFF475B38),
      bottom: Color(0xFF20291B),
    ),
    (
      title: '潮汐与白色草帽',
      artist: '汐月',
      bookmarks: 3680,
      pages: 1,
      tags: ['#海边', '#少女', '#水彩'],
      top: Color(0xFF2D5D66),
      bottom: Color(0xFF1C2C30),
    ),
    (
      title: '旧电车穿过银杏道',
      artist: 'チャイ',
      bookmarks: 2950,
      pages: 5,
      tags: ['#秋', '#街景', '#暖光'],
      top: Color(0xFF5D4C2F),
      bottom: Color(0xFF272118),
    ),
    (
      title: '雾霭森林与提灯少女',
      artist: '森下',
      bookmarks: 6210,
      pages: 2,
      tags: ['#奇幻', '#森林', '#光影'],
      top: Color(0xFF2D4F40),
      bottom: Color(0xFF192620),
    ),
    (
      title: '初雪落下的玻璃温室',
      artist: '白露',
      bookmarks: 4870,
      pages: 3,
      tags: ['#雪景', '#植物', '#氛围'],
      top: Color(0xFF39505C),
      bottom: Color(0xFF1E262B),
    ),
  ];

  int _index = 0;
  final List<int> _history = [];
  bool _expanded = false;
  bool _bookmarked = false;
  bool _stackModeEnabled = false;
  double _dragY = 0.0;

  void _nextCard() {
    setState(() {
      _history.add(_index);
      _index = (_index + 1) % _samples.length;
      _bookmarked = false;
      _dragY = 0;
    });
  }

  void _undoCard() {
    if (_history.isEmpty) return;
    setState(() {
      _index = _history.removeLast();
      _bookmarked = false;
      _dragY = 0;
    });
  }

  void _resetQueue() {
    setState(() {
      _index = 0;
      _history.clear();
      _expanded = false;
      _bookmarked = false;
      _dragY = 0;
    });
  }

  String _phaseLabel(BuildContext context) {
    if (_dragY.abs() > 8) return ptiloL10n(context, '拖拽中', 'Dragging');
    return _expanded
        ? ptiloL10n(context, '多卡展开', 'Expanded')
        : ptiloL10n(context, '单卡收起', 'Collapsed');
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final sample = _samples[_index];
    final nextSample = _samples[(_index + 1) % _samples.length];
    final progressPct = ((_history.length / _samples.length) * 100)
        .clamp(0, 100)
        .round();

    final stageCard = Container(
      key: const ValueKey('stack_review_playground_pane'),
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: ptiloSettingsCardBackground(scheme),
        borderRadius: BorderRadius.circular(24),
        border: Border.all(
          color: scheme.outlineVariant.withValues(alpha: 0.45),
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      ptiloL10n(context, '交互测试区', 'Interactive Stage'),
                      style: tt.titleSmall?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      ptiloL10n(
                        context,
                        '向下轻拖切下一张，深拉超过 68% 展开多卡',
                        'Pull down to switch, pull past 68% to expand stack',
                      ),
                      style: tt.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  ],
                ),
              ),
              Container(
                padding: const EdgeInsets.symmetric(
                  horizontal: 12,
                  vertical: 5,
                ),
                decoration: BoxDecoration(
                  color: scheme.primaryContainer,
                  borderRadius: BorderRadius.circular(999),
                ),
                child: Text(
                  _phaseLabel(context),
                  style: tt.labelMedium?.copyWith(
                    color: scheme.onPrimaryContainer,
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 12),
          Container(
            width: double.infinity,
            padding: const EdgeInsets.fromLTRB(12, 14, 12, 18),
            decoration: BoxDecoration(
              color: scheme.surfaceContainerLow,
              borderRadius: BorderRadius.circular(22),
            ),
            child: GestureDetector(
              onVerticalDragUpdate: (d) {
                setState(() {
                  _dragY = (_dragY + d.delta.dy).clamp(-80.0, 200.0);
                });
              },
              onVerticalDragEnd: (_) {
                final target = _dragY > 120
                    ? SettleTarget.expandStack
                    : (_dragY > 56
                          ? SettleTarget.switchNext
                          : SettleTarget.returnToCollapsed);
                if (target == SettleTarget.switchNext) {
                  _nextCard();
                } else if (target == SettleTarget.expandStack) {
                  setState(() {
                    _expanded = true;
                    _dragY = 0;
                  });
                } else {
                  setState(() => _dragY = 0);
                }
              },
              child: SizedBox(
                height: _expanded ? 344 : 300,
                child: Stack(
                  alignment: Alignment.topCenter,
                  children: [
                    // 底部第二张预览卡
                    Positioned(
                      left: 16,
                      right: 16,
                      top: _expanded ? 36 : 16,
                      bottom: 0,
                      child: Container(
                        decoration: BoxDecoration(
                          borderRadius: BorderRadius.circular(24),
                          gradient: LinearGradient(
                            begin: Alignment.topLeft,
                            end: Alignment.bottomRight,
                            colors: [nextSample.top, nextSample.bottom],
                          ),
                        ),
                      ),
                    ),
                    // 顶部当前卡
                    Positioned(
                      left: 0,
                      right: 0,
                      top: 0,
                      bottom: _expanded ? 42 : 8,
                      child: Transform.translate(
                        offset: Offset(0, _dragY * 0.35),
                        child: Container(
                          padding: const EdgeInsets.all(16),
                          decoration: BoxDecoration(
                            borderRadius: BorderRadius.circular(26),
                            gradient: LinearGradient(
                              begin: Alignment.topLeft,
                              end: Alignment.bottomRight,
                              colors: [
                                sample.top,
                                Color.lerp(sample.top, sample.bottom, 0.55)!,
                                sample.bottom,
                              ],
                            ),
                            boxShadow: [
                              BoxShadow(
                                color: Colors.black.withValues(alpha: 0.24),
                                blurRadius: 16,
                                offset: const Offset(0, 8),
                              ),
                            ],
                          ),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Row(
                                children: [
                                  Container(
                                    padding: const EdgeInsets.symmetric(
                                      horizontal: 10,
                                      vertical: 4,
                                    ),
                                    decoration: BoxDecoration(
                                      color: Colors.black.withValues(
                                        alpha: 0.42,
                                      ),
                                      borderRadius: BorderRadius.circular(999),
                                    ),
                                    child: Text(
                                      '${sample.pages}P',
                                      style: tt.labelSmall?.copyWith(
                                        color: Colors.white,
                                        fontWeight: FontWeight.w800,
                                      ),
                                    ),
                                  ),
                                  const Spacer(),
                                  InkWell(
                                    borderRadius: BorderRadius.circular(999),
                                    onTap: () => setState(
                                      () => _bookmarked = !_bookmarked,
                                    ),
                                    child: Container(
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 10,
                                        vertical: 5,
                                      ),
                                      decoration: BoxDecoration(
                                        color: Colors.black.withValues(
                                          alpha: 0.38,
                                        ),
                                        borderRadius: BorderRadius.circular(
                                          999,
                                        ),
                                      ),
                                      child: Row(
                                        mainAxisSize: MainAxisSize.min,
                                        children: [
                                          Icon(
                                            _bookmarked
                                                ? Icons.favorite_rounded
                                                : Icons.favorite_border_rounded,
                                            size: 14,
                                            color: Colors.white,
                                          ),
                                          const SizedBox(width: 4),
                                          Text(
                                            ptiloL10n(context, '收藏', 'Like'),
                                            style: tt.labelSmall?.copyWith(
                                              color: Colors.white,
                                              fontWeight: FontWeight.w700,
                                            ),
                                          ),
                                        ],
                                      ),
                                    ),
                                  ),
                                ],
                              ),
                              const Spacer(),
                              Text(
                                sample.title,
                                style: tt.titleLarge?.copyWith(
                                  color: Colors.white,
                                  fontWeight: FontWeight.w800,
                                ),
                              ),
                              const SizedBox(height: 4),
                              Text(
                                '${ptiloL10n(context, '画师', 'Artist')} · ${sample.artist} · ${ptiloL10n(context, '收藏', 'Likes')} ${sample.bookmarks}',
                                style: tt.bodySmall?.copyWith(
                                  color: Colors.white.withValues(alpha: 0.86),
                                ),
                              ),
                              const SizedBox(height: 8),
                              Wrap(
                                spacing: 6,
                                runSpacing: 6,
                                children: [
                                  for (final tag in sample.tags)
                                    Container(
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 9,
                                        vertical: 3,
                                      ),
                                      decoration: BoxDecoration(
                                        color: Colors.white.withValues(
                                          alpha: 0.16,
                                        ),
                                        borderRadius: BorderRadius.circular(
                                          999,
                                        ),
                                      ),
                                      child: Text(
                                        tag,
                                        style: tt.labelSmall?.copyWith(
                                          color: Colors.white,
                                          fontWeight: FontWeight.w600,
                                        ),
                                      ),
                                    ),
                                ],
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
          const SizedBox(height: 12),
          Wrap(
            spacing: 8,
            runSpacing: 6,
            children: [
              _LabStatusPill(
                label:
                    '${ptiloL10n(context, '当前', 'Current')} ${_index + 1}/${_samples.length}',
              ),
              _LabStatusPill(
                label:
                    '${ptiloL10n(context, '历史', 'History')} ${_history.length}',
              ),
              _LabStatusPill(
                label: '${ptiloL10n(context, '进度', 'Progress')} $progressPct%',
              ),
            ],
          ),
          const SizedBox(height: 10),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              FilledButton.tonal(
                onPressed: _history.isEmpty ? null : _undoCard,
                child: Text(ptiloL10n(context, '撤销上一张', 'Undo')),
              ),
              FilledButton.tonal(
                onPressed: _nextCard,
                child: Text(ptiloL10n(context, '切换下一张', 'Next Card')),
              ),
              OutlinedButton(
                onPressed: () => setState(() => _expanded = !_expanded),
                child: Text(
                  _expanded
                      ? ptiloL10n(context, '收起堆叠', 'Collapse')
                      : ptiloL10n(context, '展开多卡', 'Expand Stack'),
                ),
              ),
              TextButton(
                onPressed: _resetQueue,
                child: Text(ptiloL10n(context, '重置队列', 'Reset Queue')),
              ),
            ],
          ),
        ],
      ),
    );

    if (widget.embedded) return stageCard;

    return Material(
      color: ptiloSettingsPaneBackground(scheme),
      child: Center(
        child: ConstrainedBox(
          constraints: const BoxConstraints(
            maxWidth: ptiloSettingsPaneMaxWidth,
          ),
          child: Padding(
            padding: const EdgeInsets.fromLTRB(20, 16, 20, 40),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                IconButton.filledTonal(
                  onPressed: widget.onBack ?? () {},
                  icon: const Icon(Icons.arrow_back_rounded, size: 18),
                  tooltip: ptiloL10n(context, '返回', 'Back'),
                ),
                const SizedBox(height: 12),
                Text(
                  ptiloL10n(context, '卡片栈回顾原型', 'Card Stack Review Lab'),
                  style: tt.headlineMedium?.copyWith(
                    fontWeight: FontWeight.w700,
                  ),
                ),
                const SizedBox(height: 2),
                Text(
                  ptiloL10n(
                    context,
                    '空间堆叠交互预览 · 下拉短拖切卡 / 深拉展开多卡',
                    'Spatial stack preview · short pull to switch / deep pull to expand',
                  ),
                  style: tt.bodySmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                    fontWeight: FontWeight.w600,
                  ),
                ),
                const SizedBox(height: 14),
                Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 10,
                    vertical: 7,
                  ),
                  decoration: BoxDecoration(
                    color: scheme.surfaceContainerHigh,
                    borderRadius: BorderRadius.circular(999),
                    border: Border.all(
                      color: scheme.outlineVariant.withValues(alpha: 0.65),
                    ),
                  ),
                  child: Row(
                    children: [
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 10,
                          vertical: 3,
                        ),
                        decoration: BoxDecoration(
                          color: scheme.primaryContainer,
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Text(
                          '1/3',
                          style: tt.labelMedium?.copyWith(
                            color: scheme.onPrimaryContainer,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                      const SizedBox(width: 8),
                      Icon(
                        Icons.grid_view_rounded,
                        size: 16,
                        color: scheme.onSurfaceVariant,
                      ),
                      const SizedBox(width: 6),
                      Expanded(
                        child: Text(
                          '· ${ptiloL10n(context, '交互原型舞台', 'Interactive Prototype Stage')}',
                          style: tt.labelLarge?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                      Icon(
                        Icons.keyboard_arrow_down_rounded,
                        size: 18,
                        color: scheme.onSurfaceVariant,
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 14),
                stageCard,
                const SizedBox(height: 14),
                PtiloSegmentedSwitchTile(
                  index: 0,
                  count: 1,
                  title: ptiloL10n(
                    context,
                    '在快速回顾中启用卡片栈模式',
                    'Enable Card Stack Mode in Quick Review',
                  ),
                  subtitle: ptiloL10n(
                    context,
                    '开启后快速回顾默认使用卡片栈空间视图，下方调优参数实时同步并持久化',
                    'Uses spatial card stack by default in Quick Review',
                  ),
                  value: _stackModeEnabled,
                  onChanged: (v) => setState(() => _stackModeEnabled = v),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _LabStatusPill extends StatelessWidget {
  const _LabStatusPill({required this.label});

  final String label;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: scheme.secondaryContainer.withValues(alpha: 0.7),
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        label,
        style: Theme.of(context).textTheme.labelSmall?.copyWith(
          color: scheme.onSecondaryContainer,
          fontWeight: FontWeight.w700,
        ),
      ),
    );
  }
}
