import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_sync_status_scope.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 顶栏云同步图标：同步中转圈、成功打勾、失败抖动，并在待上传时显示数量角标。
///
/// 状态来自 [PtiloSyncStatusScope]；控制器驱动 [PtiloSyncStatus] 变化，
/// 这里只负责把状态映射为形变与颜色，不持有业务状态。
class PtiloSyncActionGlyph extends StatefulWidget {
  const PtiloSyncActionGlyph({super.key, this.size = 17});

  final double size;

  @override
  State<PtiloSyncActionGlyph> createState() => _PtiloSyncActionGlyphState();
}

class _PtiloSyncActionGlyphState extends State<PtiloSyncActionGlyph>
    with TickerProviderStateMixin {
  late final AnimationController _spin = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 1100),
  );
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
    final reduceMotion = MediaQuery.disableAnimationsOf(context);
    _phase = next;
    if (next == PtiloSyncPhase.syncing && !reduceMotion) {
      _spin.repeat();
    } else {
      _spin.stop();
      _spin.value = 0;
    }
    if (next == PtiloSyncPhase.failure && !reduceMotion) {
      _shake.forward(from: 0);
    } else {
      _shake.stop();
      _shake.value = 0;
    }
  }

  @override
  void dispose() {
    _spin.dispose();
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

  @override
  Widget build(BuildContext context) {
    final status = PtiloSyncStatusScope.of(context);
    final phase = status.phase;
    final scheme = Theme.of(context).colorScheme;
    final successColor =
        Theme.of(context).extension<CalmColors>()?.success ?? scheme.primary;
    final reduceMotion = MediaQuery.disableAnimationsOf(context);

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
          PtiloSyncPhase.syncing => PtiloVectorIcon(
            PtiloVectorIconData.backup,
            size: widget.size,
            color: scheme.primary,
          ),
          PtiloSyncPhase.idle => PtiloVectorIcon(
            PtiloVectorIconData.backup,
            size: widget.size,
          ),
        },
      ),
    );

    if (phase == PtiloSyncPhase.syncing && !reduceMotion) {
      glyph = RotationTransition(
        key: const ValueKey('ptilo_sync_rotation'),
        turns: _spin,
        child: glyph,
      );
    }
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
