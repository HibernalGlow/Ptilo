import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';

void main() {
  group('Ptilo 最新浮云剑图标', () {
    test('单色图标已替换为 108×108 浮云剑，不再是旧羽毛笔', () {
      final svg = PtiloVectorIconData.icLauncherMonochrome.svg;
      expect(svg, contains('viewBox="0 0 108 108"'));
      expect(svg, contains('fill-rule="evenodd"'));
      expect(svg, contains('M71.5,26.5'));
      expect(svg, isNot(contains('142,372')));
      expect(svg, isNot(contains('viewBox="0 0 512 512"')));
    });

    test('品牌徽标分层颜色全部来自 ColorScheme，不写死品牌色值', () {
      const scheme = ColorScheme.light(
        primary: Color(0xFF112233),
        onPrimary: Color(0xFF445566),
        tertiary: Color(0xFF778899),
        tertiaryContainer: Color(0xFFAABBCC),
        secondary: Color(0xFFDDEEFF),
      );
      final svg = PtiloBrandLogoLayers.svg(
        base: scheme.primary,
        cloud: scheme.onPrimary,
        support: scheme.tertiaryContainer,
        band: scheme.tertiary,
        star: scheme.secondary,
      );

      expect(svg, contains('fill="#112233"'));
      expect(svg, contains('fill="#445566"'));
      expect(svg, contains('fill="#aabbcc"'));
      expect(svg, contains('fill="#778899"'));
      expect(svg, contains('fill="#ddeeff"'));
      expect(svg, contains('d="M 54.00 6.80'));
      expect(svg, contains('d="M 34.0 61.5'));
      expect(svg, contains('d="M 42.0 65.5'));
      expect(svg, contains('d="M 32.0 73.5'));
      expect(svg, contains('d="M 69.5 28.0'));
      expect(svg, isNot(contains('Color(')));
      expect(svg, isNot(contains('#22324B')));
      expect(svg, isNot(contains('#F4F8FC')));
      expect(svg, contains('viewBox="0 0 108 108"'));
    });

    test('明暗双模式下 5 层语义颜色 Token 保持深底亮云层次分离', () {
      for (final brightness in Brightness.values) {
        final scheme = ColorScheme.fromSeed(
          seedColor: const Color(0xFF4A72F5),
          brightness: brightness,
        );
        final tokens = PtiloBrandLogoLayers.resolveColors(scheme);
        expect(
          tokens.base.computeLuminance(),
          lessThan(tokens.cloud.computeLuminance()),
          reason: '$brightness 模式下底板应深于主云弧',
        );
        expect(tokens.band, isNot(equals(tokens.base)));
        expect(tokens.support, isNot(equals(tokens.cloud)));
        expect(tokens.star, isNot(equals(tokens.base)));
      }
    });
  });

  testWidgets('PtiloBrandLogo 渲染默认取宿主 ColorScheme', (tester) async {
    const scheme = ColorScheme.light(
      primary: Color(0xFF010203),
      onPrimary: Color(0xFF040506),
      tertiary: Color(0xFF070809),
      tertiaryContainer: Color(0xFF0A0B0C),
      secondary: Color(0xFF0D0E0F),
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData(colorScheme: scheme),
        home: const Scaffold(body: Center(child: PtiloBrandLogo(size: 48))),
      ),
    );

    expect(find.byType(PtiloBrandLogo), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('PtiloVectorIcon 单色着色正常渲染', (tester) async {
    await tester.pumpWidget(
      const MaterialApp(
        home: Scaffold(
          body: Center(
            child: PtiloVectorIcon(
              PtiloVectorIconData.icLauncherMonochrome,
              size: 32,
            ),
          ),
        ),
      ),
    );

    expect(find.byType(PtiloVectorIcon), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}
