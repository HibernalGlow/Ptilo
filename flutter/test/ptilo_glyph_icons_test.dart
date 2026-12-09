import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_glyph_icons.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

void main() {
  test('所有 PtiloTab 均绑定了共享 FlClash Glyph', () {
    for (final tab in PtiloTab.values) {
      expect(
        tab.icon.glyph,
        isNotNull,
        reason: '${tab.name} 应映射至 FlClash Glyph',
      );
      expect(tab.glyph, same(tab.icon.glyph));
    }
  });

  testWidgets('PtiloVectorIcon 渲染共享 FlClash Glyph 并支持未选中/填充双态', (tester) async {
    await tester.pumpWidget(
      const MaterialApp(
        home: VenireMotionScope(
          tier: VenireMotionTier.off,
          child: Scaffold(
            body: Row(
              children: [
                PtiloVectorIcon(PtiloVectorIconData.favoriteBorder, size: 20),
                PtiloVectorIcon(PtiloVectorIconData.favorite, size: 20),
                PtiloVectorIcon(
                  PtiloVectorIconData.settings,
                  size: 20,
                  filled: true,
                ),
              ],
            ),
          ),
        ),
      ),
    );

    final glyphs = tester
        .widgetList<GlyphIcon>(find.byType(GlyphIcon))
        .toList();
    expect(glyphs, hasLength(3));
    expect(glyphs[0].glyph, same(AppGlyphs.heart));
    expect(glyphs[0].fill, 0.0);
    expect(glyphs[1].glyph, same(AppGlyphs.heart));
    expect(glyphs[1].fill, 1.0);
    expect(glyphs[2].glyph, same(AppGlyphs.settings));
    expect(glyphs[2].fill, 1.0);
  });

  testWidgets('PtiloGlyphIcon.fromIconData 映射 Material 图标至 FlClash 双态 Glyph', (
    tester,
  ) async {
    await tester.pumpWidget(
      const MaterialApp(
        home: VenireMotionScope(
          tier: VenireMotionTier.off,
          child: Scaffold(
            body: Row(
              children: [
                PtiloGlyphIcon.fromIconData(
                  Icons.bookmark_border_rounded,
                  size: 18,
                ),
                PtiloGlyphIcon.fromIconData(Icons.bookmark_rounded, size: 18),
              ],
            ),
          ),
        ),
      ),
    );

    final glyphs = tester
        .widgetList<GlyphIcon>(find.byType(GlyphIcon))
        .toList();
    expect(glyphs, hasLength(2));
    expect(glyphs[0].glyph, same(AppGlyphs.bookmark));
    expect(glyphs[0].fill, 0.0);
    expect(glyphs[1].glyph, same(AppGlyphs.bookmark));
    expect(glyphs[1].fill, 1.0);
  });

  testWidgets('PtiloNavigationShell 桌面侧栏与移动底栏选中项填满、未选中项描边', (tester) async {
    final bubbles = WorkspaceBubbleController();
    addTearDown(bubbles.dispose);

    // 桌面宽度：侧栏使用 VenireAnimatedGlyph / GlyphIcon 双态
    await tester.binding.setSurfaceSize(const Size(1280, 800));
    addTearDown(() => tester.binding.setSurfaceSize(null));

    await tester.pumpWidget(
      MaterialApp(
        home: VenireMotionScope(
          tier: VenireMotionTier.off,
          child: PtiloNavigationShell(
            activeTab: PtiloTab.discover,
            sidebarExpanded: true,
            bubbleController: bubbles,
            onTabSelect: (_) {},
            onToggleSidebarExpand: () {},
            onCustomizeNavigation: () {},
            onSelectBubble: (_) {},
            onDismissBubble: (_) {},
            body: const SizedBox.shrink(),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    final desktopGlyphs = tester
        .widgetList<GlyphIcon>(find.byType(GlyphIcon))
        .toList();
    final discoverIcon = desktopGlyphs.firstWhere(
      (g) => identical(g.glyph, PtiloTab.discover.glyph),
    );
    final recommendIcon = desktopGlyphs.firstWhere(
      (g) => identical(g.glyph, PtiloTab.recommend.glyph),
    );
    expect(discoverIcon.fill, 1.0);
    expect(recommendIcon.fill, 0.0);

    // 移动端宽度：悬浮底栏使用 VenireGlyphIcon 双态
    await tester.binding.setSurfaceSize(const Size(390, 844));
    await tester.pumpWidget(
      MaterialApp(
        home: VenireMotionScope(
          tier: VenireMotionTier.off,
          child: PtiloNavigationShell(
            activeTab: PtiloTab.following,
            sidebarExpanded: false,
            bubbleController: bubbles,
            onTabSelect: (_) {},
            onToggleSidebarExpand: () {},
            onCustomizeNavigation: () {},
            onSelectBubble: (_) {},
            onDismissBubble: (_) {},
            body: const SizedBox.shrink(),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    final mobileGlyphs = tester
        .widgetList<GlyphIcon>(find.byType(GlyphIcon))
        .toList();
    final followingIcon = mobileGlyphs.firstWhere(
      (g) => identical(g.glyph, PtiloTab.following.glyph),
    );
    final meIcon = mobileGlyphs.firstWhere(
      (g) => identical(g.glyph, PtiloTab.me.glyph),
    );
    expect(followingIcon.fill, 1.0);
    expect(meIcon.fill, 0.0);
  });
}
