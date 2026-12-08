import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';

/// 1:1 对齐原版 `PtiloAiCompareViewer.kt`（提交 `842721bb2`）：
/// AI 增强原图 / 结果交互式分屏对比查看器（支持横向拖拽分割线与 25% / 50% / 75% 快捷切分）。
Future<void> showPtiloAiCompareDialog(
  BuildContext context, {
  required String title,
  required String originalUrl,
  String? enhancedUrl,
  PtiloCoreClient? client,
  Color fallbackTopColor = const Color(0xFF3A4A3A),
  Color fallbackBottomColor = const Color(0xFF1F2B20),
}) {
  return showVenireOverlay<void>(
    context: context,
    builder: (context) => Dialog(
      key: const ValueKey('ptilo_ai_compare_dialog'),
      insetPadding: const EdgeInsets.all(20),
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 760, maxHeight: 620),
        child: PtiloAiCompareViewer(
          title: title,
          originalUrl: originalUrl,
          enhancedUrl: enhancedUrl ?? originalUrl,
          client: client,
          fallbackTopColor: fallbackTopColor,
          fallbackBottomColor: fallbackBottomColor,
          onClose: () => Navigator.of(context).pop(),
        ),
      ),
    ),
  );
}

class PtiloAiCompareViewer extends StatefulWidget {
  const PtiloAiCompareViewer({
    super.key,
    required this.title,
    required this.originalUrl,
    required this.enhancedUrl,
    this.client,
    this.fallbackTopColor = const Color(0xFF3A4A3A),
    this.fallbackBottomColor = const Color(0xFF1F2B20),
    this.onClose,
  });

  final String title;
  final String originalUrl;
  final String enhancedUrl;
  final PtiloCoreClient? client;
  final Color fallbackTopColor;
  final Color fallbackBottomColor;
  final VoidCallback? onClose;

  @override
  State<PtiloAiCompareViewer> createState() => _PtiloAiCompareViewerState();
}

class _PtiloAiCompareViewerState extends State<PtiloAiCompareViewer> {
  double _splitFraction = 0.5;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Padding(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              Icon(Icons.compare_rounded, color: scheme.primary),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  'AI 增强分屏对比 · ${widget.title}',
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ),
              if (widget.onClose != null)
                IconButton(
                  onPressed: widget.onClose,
                  icon: const Icon(Icons.close_rounded),
                ),
            ],
          ),
          const SizedBox(height: 10),
          Expanded(
            child: LayoutBuilder(
              builder: (context, constraints) {
                final w = constraints.maxWidth.clamp(1.0, double.infinity);
                final splitX = (w * _splitFraction).clamp(0.0, w);
                return GestureDetector(
                  behavior: HitTestBehavior.opaque,
                  onHorizontalDragUpdate: (d) {
                    setState(() {
                      _splitFraction = ((splitX + d.delta.dx) / w).clamp(
                        0.05,
                        0.95,
                      );
                    });
                  },
                  child: ClipRRect(
                    borderRadius: BorderRadius.circular(20),
                    child: Stack(
                      fit: StackFit.expand,
                      children: [
                        // 底层：AI 增强结果
                        PtiloAsyncImage(
                          url: widget.enhancedUrl,
                          client: widget.client,
                          fit: BoxFit.cover,
                          fallbackTopColor: widget.fallbackTopColor.withValues(
                            alpha: 0.92,
                          ),
                          fallbackBottomColor: scheme.primary,
                        ),
                        // 顶层左侧裁剪：原图
                        ClipRect(
                          clipper: _HorizontalSplitClipper(_splitFraction),
                          child: PtiloAsyncImage(
                            url: widget.originalUrl,
                            client: widget.client,
                            fit: BoxFit.cover,
                            fallbackTopColor: widget.fallbackTopColor,
                            fallbackBottomColor: widget.fallbackBottomColor,
                          ),
                        ),
                        // 分割线与拖拽手柄
                        Positioned(
                          left: splitX - 1.5,
                          top: 0,
                          bottom: 0,
                          child: Container(
                            width: 3,
                            color: Colors.white.withValues(alpha: 0.92),
                          ),
                        ),
                        Positioned(
                          left: (splitX - 18).clamp(0.0, w - 36),
                          top: (constraints.maxHeight / 2) - 18,
                          child: Container(
                            width: 36,
                            height: 36,
                            decoration: BoxDecoration(
                              color: scheme.primaryContainer,
                              shape: BoxShape.circle,
                              border: Border.all(
                                color: Colors.white,
                                width: 2,
                              ),
                            ),
                            child: Icon(
                              Icons.compare_arrows_rounded,
                              size: 18,
                              color: scheme.onPrimaryContainer,
                            ),
                          ),
                        ),
                        Positioned(
                          left: 12,
                          top: 12,
                          child: _CompareBadge(label: '原图 (${(_splitFraction * 100).round()}%)'),
                        ),
                        const Positioned(
                          right: 12,
                          top: 12,
                          child: _CompareBadge(label: 'AI 增强'),
                        ),
                      ],
                    ),
                  ),
                );
              },
            ),
          ),
          const SizedBox(height: 12),
          Row(
            children: [
              ConnectedButtonGroup.singleSelect<double>(
                size: ConnectedButtonSize.xs,
                selected: const [0.25, 0.5, 0.75].cast<double?>().firstWhere(
                  (preset) => (_splitFraction - preset!).abs() < 0.03,
                  orElse: () => null,
                ),
                onChanged: (preset) => setState(() => _splitFraction = preset),
                options: const [
                  ConnectedButtonOption<double>(value: 0.25, label: Text('25%')),
                  ConnectedButtonOption<double>(value: 0.5, label: Text('50%')),
                  ConnectedButtonOption<double>(value: 0.75, label: Text('75%')),
                ],
              ),
              const Spacer(),
              Text(
                '左右拖拽分割线实时比对细节',
                style: Theme.of(context).textTheme.labelSmall?.copyWith(
                  color: scheme.onSurfaceVariant,
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _HorizontalSplitClipper extends CustomClipper<Rect> {
  const _HorizontalSplitClipper(this.fraction);

  final double fraction;

  @override
  Rect getClip(Size size) =>
      Rect.fromLTWH(0, 0, size.width * fraction.clamp(0.0, 1.0), size.height);

  @override
  bool shouldReclip(_HorizontalSplitClipper oldClipper) =>
      oldClipper.fraction != fraction;
}

class _CompareBadge extends StatelessWidget {
  const _CompareBadge({required this.label});

  final String label;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: Colors.black.withValues(alpha: 0.62),
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        label,
        style: const TextStyle(
          color: Colors.white,
          fontSize: 11,
          fontWeight: FontWeight.w700,
        ),
      ),
    );
  }
}
