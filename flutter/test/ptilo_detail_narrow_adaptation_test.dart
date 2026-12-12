import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_toolbar_config.dart';

void main() {
  test('详情自定义默认启用窄宽度适配并使用悬浮居中', () {
    final config = PtiloDetailZoneConfig.globalDefault;

    expect(config.autoAdaptForNarrowWidth, isTrue);
    expect(
      config.narrowWidthFallbackStyle,
      PtiloDetailPresentationStyle.floatingCenter,
    );
  });

  test('旧版详情配置缺少新字段时保持默认开启', () {
    final config = PtiloDetailZoneConfig.fromJson({
      'presentationStyle': 'sidePanel',
      'sidebarSide': 'right',
      'sidebarPinned': true,
      'sidebarWidth': 420,
    });

    expect(config.autoAdaptForNarrowWidth, isTrue);
    expect(
      config.narrowWidthFallbackStyle,
      PtiloDetailPresentationStyle.floatingCenter,
    );
  });

  test('宽度足够时保留停靠侧栏，宽度不足时自动切换为悬浮居中', () {
    const common = (
      presentationStyle: PtiloDetailPresentationStyle.sidePanel,
      sidebarSide: PtiloDetailSidebarSide.right,
      sidebarPinned: true,
      autoAdaptForNarrowWidth: true,
      narrowWidthFallbackStyle: PtiloDetailPresentationStyle.floatingCenter,
      sidebarWidth: 420.0,
      isPhone: false,
    );

    expect(
      resolvePtiloDetailPlacement(
        presentationStyle: common.presentationStyle,
        sidebarSide: common.sidebarSide,
        sidebarPinned: common.sidebarPinned,
        autoAdaptForNarrowWidth: common.autoAdaptForNarrowWidth,
        narrowWidthFallbackStyle: common.narrowWidthFallbackStyle,
        availableWidth: 1200,
        sidebarWidth: common.sidebarWidth,
        isPhone: common.isPhone,
      ),
      PtiloDetailPlacement.dockedRight,
    );
    expect(
      resolvePtiloDetailPlacement(
        presentationStyle: common.presentationStyle,
        sidebarSide: common.sidebarSide,
        sidebarPinned: common.sidebarPinned,
        autoAdaptForNarrowWidth: common.autoAdaptForNarrowWidth,
        narrowWidthFallbackStyle: common.narrowWidthFallbackStyle,
        availableWidth: 979,
        sidebarWidth: common.sidebarWidth,
        isPhone: common.isPhone,
      ),
      PtiloDetailPlacement.center,
    );
  });

  test('关闭窄宽度适配时保持原侧栏，备用模式可切换为圆顶展开', () {
    final base = PtiloDetailZoneConfig.globalDefault.copyWith(
      sidebarWidth: 420,
      autoAdaptForNarrowWidth: false,
    );
    expect(
      resolvePtiloDetailPlacement(
        presentationStyle: base.presentationStyle,
        sidebarSide: base.sidebarSide,
        sidebarPinned: base.sidebarPinned,
        autoAdaptForNarrowWidth: base.autoAdaptForNarrowWidth,
        narrowWidthFallbackStyle: base.narrowWidthFallbackStyle,
        availableWidth: 700,
        sidebarWidth: base.sidebarWidth,
        isPhone: false,
      ),
      PtiloDetailPlacement.dockedRight,
    );

    final dome = base.copyWith(
      autoAdaptForNarrowWidth: true,
      narrowWidthFallbackStyle: PtiloDetailPresentationStyle.domeSheet,
    );
    expect(
      resolvePtiloDetailPlacement(
        presentationStyle: dome.presentationStyle,
        sidebarSide: dome.sidebarSide,
        sidebarPinned: dome.sidebarPinned,
        autoAdaptForNarrowWidth: dome.autoAdaptForNarrowWidth,
        narrowWidthFallbackStyle: dome.narrowWidthFallbackStyle,
        availableWidth: 700,
        sidebarWidth: dome.sidebarWidth,
        isPhone: false,
      ),
      PtiloDetailPlacement.dome,
    );
  });

  test('侧栏占位仅在中等及以上宽度停靠模式下启用，低宽度直接隐藏', () {
    expect(
      resolvePtiloDetailPlaceholderPlacement(
        presentationStyle: PtiloDetailPresentationStyle.sidePanel,
        sidebarSide: PtiloDetailSidebarSide.right,
        sidebarPinned: true,
        autoAdaptForNarrowWidth: true,
        narrowWidthFallbackStyle: PtiloDetailPresentationStyle.floatingCenter,
        availableWidth: 1000,
        sidebarWidth: 420,
        isPhone: false,
      ),
      PtiloDetailPlacement.dockedRight,
    );
    expect(
      resolvePtiloDetailPlaceholderPlacement(
        presentationStyle: PtiloDetailPresentationStyle.sidePanel,
        sidebarSide: PtiloDetailSidebarSide.right,
        sidebarPinned: true,
        autoAdaptForNarrowWidth: true,
        narrowWidthFallbackStyle: PtiloDetailPresentationStyle.floatingCenter,
        availableWidth: 979,
        sidebarWidth: 420,
        isPhone: false,
      ),
      isNull,
    );
    expect(
      resolvePtiloDetailPlaceholderPlacement(
        presentationStyle: PtiloDetailPresentationStyle.sidePanel,
        sidebarSide: PtiloDetailSidebarSide.left,
        sidebarPinned: true,
        autoAdaptForNarrowWidth: false,
        narrowWidthFallbackStyle: PtiloDetailPresentationStyle.floatingCenter,
        availableWidth: 760,
        sidebarWidth: 420,
        isPhone: false,
      ),
      isNull,
    );
    expect(
      resolvePtiloDetailPlaceholderPlacement(
        presentationStyle: PtiloDetailPresentationStyle.sidePanel,
        sidebarSide: PtiloDetailSidebarSide.right,
        sidebarPinned: false,
        autoAdaptForNarrowWidth: true,
        narrowWidthFallbackStyle: PtiloDetailPresentationStyle.floatingCenter,
        availableWidth: 1200,
        sidebarWidth: 420,
        isPhone: false,
      ),
      isNull,
    );
  });
}
