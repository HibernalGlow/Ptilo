import 'package:flutter/widgets.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 用 `module_ptilo` 自身 slang 翻译表注入公共包 UI 文案。
///
/// `venire_design_system` 是领域无关公共包，按 AGENTS.md §5 不内置中文、
/// 也不用 `context.t`；这里把 Ptilo 的词条喂给 `VenireUiStringsScope`，
/// 使 CalmUI 移植版与共享组件在 Ptilo 宿主下显示本地化文案。
///
/// 缺失词条（如 `confirm` / `select_all`）回退到公共包英文默认值。
VenireUiStrings ptiloUiStrings() {
  return VenireUiStrings(
    back: t.ptilo.back,
    expandAll: t.ptilo.expand,
    collapse: t.ptilo.collapse,
    confirm: t.ptilo.confirm,
    cancel: t.ptilo.cancel,
    selectAll: t.ptilo.select_all,
    deselectAll: t.ptilo.deselect_all,
    selectedCount: t.ptilo.selected_count,
    selectedRatio: t.ptilo.selected_ratio,
    retry: t.ptilo.retry,
    refreshRetry: t.ptilo.refresh_retry,
    loadingMore: t.ptilo.loading_more,
    loadFailed: t.ptilo.load_failed,
    noMore: t.ptilo.no_more,
    quickActions: t.ptilo.quick_actions,
    testHint: t.ptilo.stage_tap_to_test,
    liveBadge: t.ptilo.stage_live_badge,
    motionTierOff: t.ptilo.motion_tier_off,
    motionTierReduced: t.ptilo.motion_tier_reduced,
    motionTierStandard: t.ptilo.motion_tier_standard,
    motionTierRich: t.ptilo.motion_tier_rich,
    motionTierOffDesc: t.ptilo.motion_tier_desc_off,
    motionTierReducedDesc: t.ptilo.motion_tier_desc_reduced,
    motionTierStandardDesc: t.ptilo.motion_tier_desc_standard,
    motionTierRichDesc: t.ptilo.motion_tier_desc_rich,
  );
}

/// 把 Ptilo 翻译表注入子树，供共享组件与 CalmUI 移植版消费。
class PtiloUiStringsScope extends StatelessWidget {
  const PtiloUiStringsScope({super.key, required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) => StreamBuilder<AppLocale>(
    // slang 的 TranslationProvider 按 baseLocale 复用同一个 GlobalKey，
    // 这里再建一个会与宿主根部的 TranslationProvider（PtiloLocaleHost）
    // 在同一棵树里撞 key，导致元素树重复挂载/黑屏。改为监听 locale 流。
    stream: LocaleSettings.getLocaleStream(),
    initialData: LocaleSettings.currentLocale,
    builder: (context, _) =>
        VenireUiStringsScope(strings: ptiloUiStrings(), child: child),
  );
}
