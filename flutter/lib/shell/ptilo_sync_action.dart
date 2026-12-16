import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_sync_status_scope.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 顶栏云同步图标：同步中复用详情页图片加载指示器样式（波浪环 / 环形 / 波浪条 / M3E 形变），
/// 成功打勾、失败抖动，并在待上传时显示数量角标。
///
/// 状态来自 [PtiloSyncStatusScope]，指示器风格继承 [VenireImageLoadFrameScope]；
/// 这里只负责把状态映射为动效与颜色，不持有业务状态。
class PtiloSyncActionGlyph extends StatefulWidget {
  const PtiloSyncActionGlyph({super.key, this.size = 17});

  final double size;

  @override
  State<PtiloSyncActionGlyph> createState() => _PtiloSyncActionGlyphState();
}

class _PtiloSyncActionGlyphState extends State<PtiloSyncActionGlyph>
    with SingleTickerProviderStateMixin {
  late final AnimationController _shake = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 520),
  );

  PtiloSyncPhase _phase = PtiloSyncPhase.idle;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final next = PtiloSyncStatusScope.of(context).phase;
    if (next == _phase) return;
    final reduceMotion =
        MediaQuery.disableAnimationsOf(context) ||
        VenireMotionTheme.of(context).tier.isOff;
    _phase = next;
    if (next == PtiloSyncPhase.failure && !reduceMotion) {
      _shake.forward(from: 0);
    } else {
      _shake.stop();
      _shake.value = 0;
    }
  }

  @override
  void dispose() {
    _shake.dispose();
    super.dispose();
  }

  String _semanticsLabel(PtiloSyncStatus status) {
    final pending = status.pendingCount;
    if (pending > 0 && status.phase != PtiloSyncPhase.syncing) {
      return t.ptilo.cloud_sync_pending_n(ph1: pending);
    }
    return switch (status.phase) {
      PtiloSyncPhase.syncing => t.ptilo.cloud_sync_syncing,
      PtiloSyncPhase.success => t.ptilo.cloud_sync_succeeded,
      PtiloSyncPhase.failure => t.ptilo.cloud_sync_failed_short,
      PtiloSyncPhase.idle =>
        pending > 0
            ? t.ptilo.cloud_sync_pending_n(ph1: pending)
            : t.ptilo.cloud_sync,
    };
  }

  Widget _buildSyncingIndicator(
    BuildContext context, {
    required Color activeColor,
    required bool reduceMotion,
  }) {
    final style = VenireImageLoadFrameScope.of(context).indicatorStyle;
    final trackColor = activeColor.withValues(alpha: 0.22);
    final ringSize = widget.size + 5;
    final innerCloud = PtiloVectorIcon(
      PtiloVectorIconData.backup,
      key: const ValueKey('ptilo_sync_static_cloud'),
      size: widget.size * 0.56,
      color: activeColor,
    );

    Widget indicator = switch (style) {
      VenireImageLoadIndicatorStyle.wavyRing ||
      VenireImageLoadIndicatorStyle.wavyAndCircularPercent => SizedBox(
        width: ringSize,
        height: ringSize,
        child: Stack(
          alignment: Alignment.center,
          children: [
            M3EProgressIndicator.circularWavy(
              key: const ValueKey('ptilo_sync_wavy_ring'),
              size: ringSize,
              strokeWidth: 2.0,
              trackStrokeWidth: 1.4,
              wavelength: 9,
              color: activeColor,
              trackColor: trackColor,
            ),
            innerCloud,
          ],
        ),
      ),
      VenireImageLoadIndicatorStyle.circularRing => SizedBox(
        width: ringSize,
        height: ringSize,
        child: Stack(
          alignment: Alignment.center,
          children: [
            M3EProgressIndicator.circular(
              key: const ValueKey('ptilo_sync_circular_ring'),
              size: ringSize,
              strokeWidth: 2.0,
              trackStrokeWidth: 1.4,
              color: activeColor,
              trackColor: trackColor,
            ),
            innerCloud,
          ],
        ),
      ),
      VenireImageLoadIndicatorStyle.wavyBar => SizedBox(
        width: widget.size + 4,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            PtiloVectorIcon(
              PtiloVectorIconData.backup,
              key: const ValueKey('ptilo_sync_static_cloud'),
              size: widget.size * 0.72,
              color: activeColor,
            ),
            const SizedBox(height: 1.5),
            M3EProgressIndicator.linearWavy(
              key: const ValueKey('ptilo_sync_wavy_bar'),
              color: activeColor,
              trackColor: trackColor,
            ),
          ],
        ),
      ),
      VenireImageLoadIndicatorStyle.morphShape ||
      VenireImageLoadIndicatorStyle.percentOnly => M3ELoadingIndicator(
        key: const ValueKey('ptilo_sync_morph_indicator'),
        size: math.max(24.0, widget.size + 4).toDouble(),
        color: activeColor,
      ),
    };

    return OverflowBox(
      maxWidth: ringSize + 4,
      // The compact linear-wavy variant needs more vertical room than the
      // circular variants, while the M3E loading shape has a 24 px minimum.
      maxHeight: ringSize + 8,
      child: TickerMode(enabled: !reduceMotion, child: indicator),
    );
  }

  @override
  Widget build(BuildContext context) {
    final status = PtiloSyncStatusScope.of(context);
    final phase = status.phase;
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final hasEnergyTheme = theme.extension<VenireEnergyTheme>() != null;
    final activeColor = hasEnergyTheme
        ? VenireEnergyScope.of(context).ignitionEdge
        : scheme.primary;
    final successColor =
        theme.extension<CalmColors>()?.success ?? scheme.primary;
    final reduceMotion =
        MediaQuery.disableAnimationsOf(context) ||
        VenireMotionTheme.of(context).tier.isOff;

    Widget glyph = AnimatedSwitcher(
      duration: reduceMotion ? Duration.zero : VenireMotion.fastEffects,
      switchInCurve: Curves.easeOutBack,
      switchOutCurve: Curves.easeIn,
      child: KeyedSubtree(
        key: ValueKey(phase),
        child: switch (phase) {
          PtiloSyncPhase.success => GlyphIcon(
            AppGlyphs.checkCircle,
            size: widget.size,
            color: successColor,
          ),
          PtiloSyncPhase.failure => GlyphIcon(
            AppGlyphs.error,
            size: widget.size,
            color: scheme.error,
          ),
          PtiloSyncPhase.syncing => _buildSyncingIndicator(
            context,
            activeColor: activeColor,
            reduceMotion: reduceMotion,
          ),
          PtiloSyncPhase.idle => PtiloVectorIcon(
            PtiloVectorIconData.backup,
            size: widget.size,
          ),
        },
      ),
    );

    if (phase == PtiloSyncPhase.failure && !reduceMotion) {
      glyph = AnimatedBuilder(
        animation: _shake,
        builder: (context, child) {
          final progress = _shake.value;
          final dx = math.sin(progress * math.pi * 6) * 2.2 * (1 - progress);
          return Transform.translate(offset: Offset(dx, 0), child: child);
        },
        child: glyph,
      );
    }

    return Semantics(
      label: _semanticsLabel(status),
      child: SizedBox(
        width: widget.size,
        height: widget.size,
        child: Stack(
          clipBehavior: Clip.none,
          alignment: Alignment.center,
          children: [
            glyph,
            if (status.pendingCount > 0)
              Positioned(
                top: -5,
                right: -8,
                child: _PendingBadge(count: status.pendingCount),
              ),
          ],
        ),
      ),
    );
  }
}

class _PendingBadge extends StatelessWidget {
  const _PendingBadge({required this.count});

  final int count;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final text = count > 99 ? '99+' : '$count';
    return Container(
      key: const ValueKey('ptilo_sync_pending_badge'),
      constraints: const BoxConstraints(minWidth: 13, minHeight: 13),
      padding: const EdgeInsets.symmetric(horizontal: 3),
      alignment: Alignment.center,
      decoration: BoxDecoration(
        color: scheme.primary,
        borderRadius: const BorderRadius.all(Radius.circular(999)),
      ),
      child: Text(
        text,
        maxLines: 1,
        style: TextStyle(
          fontSize: 8,
          height: 1.1,
          fontWeight: FontWeight.w800,
          color: scheme.onPrimary,
        ),
      ),
    );
  }
}
