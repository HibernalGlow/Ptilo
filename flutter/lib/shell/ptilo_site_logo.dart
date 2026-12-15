import 'package:flutter/material.dart' show Icons;
import 'package:flutter/widgets.dart';
import 'package:flutter_svg/flutter_svg.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/shell/ptilo_site_glyphs.dart';
import 'package:venire_design_system/venire_design_system.dart';

export 'package:ptilo_flutter/shell/ptilo_site_glyphs.dart'
    show kPtiloBuiltInSiteKeys, ptiloSiteGlyphForKey;

/// 设置键：默认开启统一 Glyph 风格站点图标（根据各站点原始图标/SVG轮廓重绘）。
const String kPtiloUseUnifiedSiteGlyphIconsKey =
    'navigation.useUnifiedSiteGlyphIcons';

/// 站点图标显示风格作用域：
/// - `useUnifiedGlyph == true`（默认）：所有站点使用统一重绘的 Glyph 矢量图标；
/// - `useUnifiedGlyph == false`：使用站点原始图标 / SVG（无原图时平滑回退到 Glyph）。
class PtiloSiteIconStyleScope extends InheritedWidget {
  const PtiloSiteIconStyleScope({
    super.key,
    required this.useUnifiedGlyph,
    required super.child,
  });

  final bool useUnifiedGlyph;

  static bool useUnifiedGlyphOf(BuildContext context) =>
      context
          .dependOnInheritedWidgetOfExactType<PtiloSiteIconStyleScope>()
          ?.useUnifiedGlyph ??
      true;

  @override
  bool updateShouldNotify(PtiloSiteIconStyleScope oldWidget) =>
      oldWidget.useUnifiedGlyph != useUnifiedGlyph;
}

String? _bundledSiteIconAssetFile(String key) => switch (key) {
  'aibooru' || 'danbooru' || 'furbooru' => '$key.svg',
  'derpibooru' || 'philomena' => 'derpibooru.svg',
  'anime-pictures' || 'anime_pictures' => 'anime_pictures.png',
  'arena' || 'are.na' || 'are_na' => 'arena.png',
  'e621' || 'e926' => 'e621.png',
  'eshuushuu' || 'e-shuushuu' || 'e_shuushuu' => 'eshuushuu.png',
  'kemono' || 'coomer' => 'kemono.png',
  'konachan' || 'konachan_com' => 'konachan.png',
  'paheal' || 'rule34_paheal' => 'paheal.png',
  'rule34us' || 'rule34_us' => 'rule34us.png',
  'fapello' ||
  'gelbooru' ||
  'nozomi' ||
  'pawchive' ||
  'realbooru' ||
  'rule34' ||
  'safebooru' ||
  'sankaku' ||
  'tbib' ||
  'wallhaven' ||
  'yandere' ||
  'zerochan' => '$key.png',
  _ => null,
};

/// 站点图标组件：响应 [PtiloSiteIconStyleScope] 实时切换统一 Glyph 与站点原图标。
class PtiloSiteLogoMark extends StatelessWidget {
  const PtiloSiteLogoMark({
    super.key,
    required this.siteKey,
    required this.size,
    this.useUnifiedGlyph,
    this.color,
  });

  final String siteKey;
  final double size;
  final bool? useUnifiedGlyph;
  final Color? color;

  @override
  Widget build(BuildContext context) {
    final unified =
        useUnifiedGlyph ?? PtiloSiteIconStyleScope.useUnifiedGlyphOf(context);
    final glyph = ptiloSiteGlyphForKey(siteKey);
    if (unified && glyph != null) {
      return GlyphIcon(glyph, size: size, color: color);
    }
    if (siteKey == 'pixiv') {
      return PtiloBrandLogo(size: size);
    }
    final file = _bundledSiteIconAssetFile(siteKey);
    if (file == null) {
      if (glyph != null) {
        return GlyphIcon(glyph, size: size, color: color);
      }
      return const SizedBox.shrink();
    }
    final asset = 'packages/ptilo_flutter/site_icons/$file';
    if (file.endsWith('.svg')) {
      return SvgPicture.asset(
        asset,
        width: size,
        height: size,
        excludeFromSemantics: true,
      );
    }
    return ClipRRect(
      borderRadius: BorderRadius.circular(size * 0.2),
      child: Image.asset(
        asset,
        width: size,
        height: size,
        fit: BoxFit.contain,
        filterQuality: FilterQuality.high,
        excludeFromSemantics: true,
      ),
    );
  }
}

/// Keys are site identities, never engine IDs or user-editable workspace names.
/// Unknown sites keep the workspace emblem's existing text fallback.
Widget? ptiloSiteLogo(
  String key, {
  required double size,
  bool? useUnifiedGlyph,
  Color? color,
}) {
  if (key == 'telegram') return Icon(Icons.telegram, size: size, color: color);
  if (key == 'x') {
    return Icon(Icons.alternate_email_rounded, size: size, color: color);
  }
  final hasGlyph = ptiloSiteGlyphForKey(key) != null;
  final hasAsset = key == 'pixiv' || _bundledSiteIconAssetFile(key) != null;
  if (!hasGlyph && !hasAsset) return null;
  return PtiloSiteLogoMark(
    siteKey: key,
    size: size,
    useUnifiedGlyph: useUnifiedGlyph,
    color: color,
  );
}
