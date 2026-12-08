// 1:1 移植自 Ptilo `PtiloTopBarAdaptivePolicy.kt`（纯 Dart 视口让位与比例门禁逻辑）。

final class MobileTopBarBrandVisibility {
  const MobileTopBarBrandVisibility({
    required this.showLogo,
    required this.showTitle,
  });

  final bool showLogo;
  final bool showTitle;
}

abstract final class PtiloTopBarLayoutTokens {
  static const double logoSizePhone = 30.0;
  static const double logoSizeDesktop = 32.0;
  static const double itemSpacing = 8.0;
  static const double actionIconSize = 36.0;
  static const double actionGroupSpacing = 6.0;
  static const double accountButtonWidthPhone = 40.0;
  static const double workspaceBubbleWidthPhone = 44.0;
  static const double screenHorizontalPaddingPhone = 12.0;
  static const double minComfortableSearchWidth = 130.0;
  static const double minCompactSearchWidth = 96.0;
  static const double fullBrandWidthPhone = 102.0;
  static const double logoOnlyWidthPhone = 38.0;

  /// 移动端顶部搜索/工具区占视口高度的门禁红线（必须严格 < 50%）。
  static const double maxMobileChromeHeightRatio = 0.50;
}

MobileTopBarBrandVisibility computeMobileTopBarBrandVisibility({
  required double totalWidth,
  required bool isPhone,
  required bool effectiveSidebar,
  required bool showBackButton,
  required String? subPageTitle,
  required bool showTopSearch,
  required bool showAccount,
  required int actionCount,
  bool hasWorkspaceBubble = false,
}) {
  if (effectiveSidebar) {
    return MobileTopBarBrandVisibility(
      showLogo: false,
      showTitle: subPageTitle != null,
    );
  }
  if (showBackButton) {
    return const MobileTopBarBrandVisibility(showLogo: false, showTitle: true);
  }
  if (!isPhone || totalWidth <= 0) {
    return const MobileTopBarBrandVisibility(showLogo: true, showTitle: true);
  }

  const screenPaddings = PtiloTopBarLayoutTokens.screenHorizontalPaddingPhone * 2;
  final actionsWidth = actionCount > 0
      ? PtiloTopBarLayoutTokens.actionIconSize * actionCount +
            PtiloTopBarLayoutTokens.actionGroupSpacing * (actionCount - 1) +
            PtiloTopBarLayoutTokens.itemSpacing
      : 0.0;
  final bubbleWidth = hasWorkspaceBubble
      ? PtiloTopBarLayoutTokens.workspaceBubbleWidthPhone +
            PtiloTopBarLayoutTokens.itemSpacing
      : 0.0;
  final accountWidth = showAccount
      ? PtiloTopBarLayoutTokens.accountButtonWidthPhone +
            PtiloTopBarLayoutTokens.itemSpacing
      : 0.0;

  final spaceForBrandAndSearch =
      totalWidth - (screenPaddings + actionsWidth + bubbleWidth + accountWidth);

  if (showTopSearch) {
    if (spaceForBrandAndSearch >=
        PtiloTopBarLayoutTokens.fullBrandWidthPhone +
            PtiloTopBarLayoutTokens.minComfortableSearchWidth) {
      return const MobileTopBarBrandVisibility(showLogo: true, showTitle: true);
    }
    if (spaceForBrandAndSearch >=
        PtiloTopBarLayoutTokens.logoOnlyWidthPhone +
            PtiloTopBarLayoutTokens.minCompactSearchWidth) {
      return const MobileTopBarBrandVisibility(
        showLogo: true,
        showTitle: false,
      );
    }
    return const MobileTopBarBrandVisibility(showLogo: false, showTitle: false);
  }

  if (spaceForBrandAndSearch >= PtiloTopBarLayoutTokens.fullBrandWidthPhone) {
    return const MobileTopBarBrandVisibility(showLogo: true, showTitle: true);
  }
  if (spaceForBrandAndSearch >= PtiloTopBarLayoutTokens.logoOnlyWidthPhone) {
    return const MobileTopBarBrandVisibility(showLogo: true, showTitle: false);
  }
  return const MobileTopBarBrandVisibility(showLogo: false, showTitle: false);
}
