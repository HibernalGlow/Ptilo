import 'dart:math' as math;

import 'package:flutter/widgets.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 30 个内置站点（Pixiv + 27 个 QuickJS 外站 + Telegram + X）的规范站点键清单。
const List<String> kPtiloBuiltInSiteKeys = [
  'pixiv',
  'danbooru',
  'gelbooru',
  'pawchive',
  'yandere',
  'konachan',
  'aibooru',
  'safebooru',
  'rule34',
  'realbooru',
  'e621',
  'wallhaven',
  'anime_pictures',
  'kemono',
  'coomer',
  'zerochan',
  'sankaku',
  'philomena',
  'szurubooru',
  'hydrus',
  'shimmie2',
  'eshuushuu',
  'nozomi',
  'hybooru',
  'rule34us',
  'paheal',
  'arena',
  'fapello',
  'telegram',
  'x',
];

/// 按规范站点键（兼容常见别名）返回统一 Glyph 风格重绘的 24×24 几何图标。
///
/// 每枚图标均对照站点原始 Logo / SVG 轮廓提炼为统一线宽、圆角与光学重心，
/// 既与 Venire `AppGlyphs` 视觉体系完全一致，又能一眼辨认各站点。
Glyph? ptiloSiteGlyphForKey(String key) => switch (key) {
  'pixiv' => AppGlyphs.pixiv,
  'danbooru' => _gSiteDanbooru,
  'aibooru' => _gSiteAibooru,
  'gelbooru' => _gSiteGelbooru,
  'pawchive' || 'pawarchive' => _gSitePawchive,
  'yandere' => _gSiteYandere,
  'konachan' || 'konachan_com' => _gSiteKonachan,
  'safebooru' => _gSiteSafebooru,
  'tbib' => _gSiteTbib,
  'rule34' => _gSiteRule34,
  'realbooru' => _gSiteRealbooru,
  'e621' || 'e926' => _gSiteE621,
  'wallhaven' => _gSiteWallhaven,
  'anime_pictures' || 'anime-pictures' => _gSiteAnimePictures,
  'kemono' => _gSiteKemono,
  'coomer' => _gSiteCoomer,
  'zerochan' => _gSiteZerochan,
  'sankaku' => _gSiteSankaku,
  'philomena' || 'derpibooru' => _gSiteDerpibooru,
  'furbooru' => _gSiteFurbooru,
  'szurubooru' => _gSiteSzurubooru,
  'hydrus' => _gSiteHydrus,
  'shimmie2' || 'shimmie' => _gSiteShimmie2,
  'eshuushuu' || 'e-shuushuu' || 'e_shuushuu' => _gSiteEshuushuu,
  'nozomi' => _gSiteNozomi,
  'hybooru' => _gSiteHybooru,
  'rule34us' || 'rule34_us' => _gSiteRule34Us,
  'paheal' || 'rule34_paheal' => _gSitePaheal,
  'arena' || 'are.na' || 'are_na' => _gSiteArena,
  'fapello' => _gSiteFapello,
  'telegram' || 'tg' => _gSiteTelegram,
  'x' || 'twitter' => _gSiteX,
  _ => null,
};

// Danbooru: 对照 danbooru.svg 的三层叠放圆角卡片轮廓
const _gSiteDanbooru = Glyph([
  GlyphBox(3.8, 7.4, 15.8, 19.6, 2.6),
  GlyphPolyline([
    GlyphVertex(7.4, 7.4),
    GlyphVertex(7.4, 5.2, 1.8),
    GlyphVertex(18.6, 5.2, 2.2),
    GlyphVertex(18.6, 16.4, 1.8),
    GlyphVertex(15.8, 16.4),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(11.0, 5.2),
    GlyphVertex(11.0, 3.6, 1.2),
    GlyphVertex(20.4, 3.6, 1.8),
    GlyphVertex(20.4, 13.0, 1.2),
    GlyphVertex(18.6, 13.0),
  ], role: GlyphRole.detail),
]);

// AIBooru: 对照 aibooru.svg 的叠放卡片 + 中心 AI 四角星芒
const _gSiteAibooru = Glyph([
  GlyphBox(3.8, 7.2, 16.0, 19.6, 2.6),
  GlyphPolyline([
    GlyphVertex(8.0, 7.2),
    GlyphVertex(8.0, 4.4, 2.0),
    GlyphVertex(19.6, 4.4, 2.4),
    GlyphVertex(19.6, 16.0, 2.0),
    GlyphVertex(16.0, 16.0),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(9.9, 10.2),
    GlyphVertex(11.0, 12.3),
    GlyphVertex(13.1, 13.4),
    GlyphVertex(11.0, 14.5),
    GlyphVertex(9.9, 16.6),
    GlyphVertex(8.8, 14.5),
    GlyphVertex(6.7, 13.4),
    GlyphVertex(8.8, 12.3),
  ], closed: true, role: GlyphRole.detail),
]);

// Gelbooru: 对照 gelbooru.png 的厚重几何 G 字轮廓（顶横 + 圆弧 + 右内折杠）
const _gSiteGelbooru = Glyph([
  GlyphArc(11.8, 12.2, 7.6, math.pi * 0.2, math.pi * 1.55, role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(12.2, 12.2),
    GlyphVertex(19.4, 12.2, 1.0),
    GlyphVertex(19.4, 19.4),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(12.0, 4.6),
    GlyphVertex(19.4, 4.6),
  ], role: GlyphRole.line),
]);

// Pawchive: 对照 pawchive.png 的肉垫主掌 + 四枚圆润趾垫
const _gSitePawchive = Glyph([
  GlyphPolyline([
    GlyphVertex(11.6, 12.2, 2.6),
    GlyphVertex(15.6, 19.2, 2.6),
    GlyphVertex(10.6, 18.0, 2.0),
    GlyphVertex(5.2, 17.6, 2.4),
  ], closed: true),
  GlyphCircle(5.8, 9.6, 2.0),
  GlyphCircle(10.8, 6.2, 2.1),
  GlyphCircle(16.2, 8.4, 2.1),
  GlyphCircle(18.8, 14.2, 2.0),
]);

// Yande.re: 标志性优雅 Y 字 + 丝带交叉饰点
const _gSiteYandere = Glyph([
  GlyphPolyline([
    GlyphVertex(5.2, 4.8),
    GlyphVertex(12.0, 12.2, 1.2),
    GlyphVertex(18.8, 4.8),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(12.0, 12.2),
    GlyphVertex(12.0, 19.6),
  ], role: GlyphRole.line),
  GlyphCircle(12.0, 5.2, 1.3, role: GlyphRole.detail, solid: true),
]);

// Konachan: 清晰几何 K 字 + 缎带角饰
const _gSiteKonachan = Glyph([
  GlyphPolyline([
    GlyphVertex(6.2, 4.6),
    GlyphVertex(6.2, 19.4),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(17.6, 4.8),
    GlyphVertex(7.4, 12.2, 0.8),
    GlyphVertex(17.8, 19.4),
  ], role: GlyphRole.line),
  GlyphCircle(17.8, 12.0, 1.3, role: GlyphRole.detail, solid: true),
]);

// Safebooru: 柔和盾徽轮廓 + 中心 S 安全印记
const _gSiteSafebooru = Glyph([
  GlyphPolyline([
    GlyphVertex(12.0, 3.6, 1.6),
    GlyphVertex(19.6, 6.6, 2.0),
    GlyphVertex(18.6, 15.2, 3.0),
    GlyphVertex(12.0, 20.6, 1.8),
    GlyphVertex(5.4, 15.2, 3.0),
    GlyphVertex(4.4, 6.6, 2.0),
  ], closed: true),
  GlyphPolyline([
    GlyphVertex(14.6, 9.0),
    GlyphVertex(9.8, 9.0, 1.4),
    GlyphVertex(9.8, 12.0, 1.4),
    GlyphVertex(14.2, 12.0, 1.4),
    GlyphVertex(14.2, 15.2, 1.4),
    GlyphVertex(9.4, 15.2),
  ], role: GlyphRole.detail),
]);

// TBIB: 对照 tbib.png 的方框内粗体 B 轮廓
const _gSiteTbib = Glyph([
  GlyphBox(3.6, 3.6, 20.4, 20.4, 3.0),
  GlyphPolyline([
    GlyphVertex(8.6, 7.2),
    GlyphVertex(8.6, 16.8),
  ], role: GlyphRole.detail),
  GlyphPolyline([
    GlyphVertex(8.6, 7.2),
    GlyphVertex(14.0, 7.2, 2.0),
    GlyphVertex(14.0, 11.8, 2.0),
    GlyphVertex(8.6, 11.8),
  ], role: GlyphRole.detail),
  GlyphPolyline([
    GlyphVertex(8.6, 11.8),
    GlyphVertex(15.0, 11.8, 2.2),
    GlyphVertex(15.0, 16.8, 2.2),
    GlyphVertex(8.6, 16.8),
  ], role: GlyphRole.detail),
]);

// Rule34: 对照 rule34.png 的经典 34 数字徽章
const _gSiteRule34 = Glyph([
  GlyphPolyline([
    GlyphVertex(4.4, 6.8),
    GlyphVertex(9.8, 6.8, 1.8),
    GlyphVertex(9.8, 11.8, 1.6),
    GlyphVertex(6.0, 11.8),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(6.0, 11.8),
    GlyphVertex(10.2, 11.8, 1.8),
    GlyphVertex(10.2, 17.4, 1.8),
    GlyphVertex(4.4, 17.4),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(17.8, 17.4),
    GlyphVertex(17.8, 6.8, 0.5),
    GlyphVertex(13.2, 14.0, 0.5),
    GlyphVertex(19.8, 14.0),
  ], role: GlyphRole.line),
]);

// Realbooru: 对照 realbooru.png 的 RB 双字母组合
const _gSiteRealbooru = Glyph([
  GlyphPolyline([
    GlyphVertex(4.2, 18.2),
    GlyphVertex(4.2, 5.8),
    GlyphVertex(9.4, 5.8, 2.2),
    GlyphVertex(9.4, 12.0, 2.2),
    GlyphVertex(4.2, 12.0),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(7.6, 12.0),
    GlyphVertex(10.4, 18.2),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(13.6, 18.2),
    GlyphVertex(13.6, 5.8),
    GlyphVertex(18.8, 5.8, 2.0),
    GlyphVertex(18.8, 11.6, 2.0),
    GlyphVertex(13.6, 11.6),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(13.6, 11.6),
    GlyphVertex(19.6, 11.6, 2.2),
    GlyphVertex(19.6, 18.2, 2.2),
    GlyphVertex(13.6, 18.2),
  ], role: GlyphRole.line),
]);

// e621 / e926: 对照 e621.png 的六边形 + 右上双狐耳 + 中心 e
const _gSiteE621 = Glyph([
  GlyphPolyline([
    GlyphVertex(7.4, 6.8, 1.4),
    GlyphVertex(14.8, 6.8, 1.4),
    GlyphVertex(18.4, 13.0, 1.4),
    GlyphVertex(14.8, 19.4, 1.4),
    GlyphVertex(7.4, 19.4, 1.4),
    GlyphVertex(3.8, 13.0, 1.4),
  ], closed: true),
  // 中心小写 e
  GlyphArc(11.1, 13.2, 2.8, math.pi * 0.25, math.pi * 1.75, role: GlyphRole.detail),
  GlyphPolyline([
    GlyphVertex(8.5, 13.2),
    GlyphVertex(13.8, 13.2),
  ], role: GlyphRole.detail),
  // 右上标志性狐耳
  GlyphPolyline([
    GlyphVertex(11.6, 4.8),
    GlyphVertex(13.4, 2.6, 0.5),
    GlyphVertex(14.4, 5.0),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(17.6, 6.8),
    GlyphVertex(20.6, 7.6, 0.5),
    GlyphVertex(19.2, 10.0),
  ], role: GlyphRole.line),
]);

// Wallhaven: 对照 wallhaven.png 的圆角壁纸画框 + W/H 折线徽记
const _gSiteWallhaven = Glyph([
  GlyphBox(3.4, 3.8, 20.6, 20.2, 3.4),
  GlyphPolyline([
    GlyphVertex(6.8, 16.0),
    GlyphVertex(9.4, 8.2, 0.6),
    GlyphVertex(12.0, 14.2, 0.6),
    GlyphVertex(14.6, 8.2, 0.6),
    GlyphVertex(17.2, 16.0),
  ], role: GlyphRole.detail),
]);

// Anime-Pictures: 对照 anime_pictures.png 的猫耳妹妹轮廓 + 笑眼
const _gSiteAnimePictures = Glyph([
  // 头部与猫耳外轮廓
  GlyphPolyline([
    GlyphVertex(4.8, 11.4, 1.2),
    GlyphVertex(4.2, 5.2, 1.0),
    GlyphVertex(9.2, 7.6, 1.2),
    GlyphVertex(14.8, 7.6, 1.2),
    GlyphVertex(19.8, 5.2, 1.0),
    GlyphVertex(19.2, 11.4, 1.2),
    GlyphVertex(17.6, 17.6, 2.6),
    GlyphVertex(12.0, 20.2, 2.4),
    GlyphVertex(6.4, 17.6, 2.6),
  ], closed: true),
  // 一对弯弯笑眼
  GlyphArc(9.0, 13.6, 1.6, math.pi * 1.1, math.pi * 0.8, role: GlyphRole.detail),
  GlyphArc(15.0, 13.6, 1.6, math.pi * 1.1, math.pi * 0.8, role: GlyphRole.detail),
]);

// Kemono: 对照 kemono.png 的尖耳狐头 + 斜向眼罩带
const _gSiteKemono = Glyph([
  GlyphPolyline([
    GlyphVertex(4.2, 4.4, 0.9),
    GlyphVertex(9.6, 7.8, 1.0),
    GlyphVertex(14.4, 7.8, 1.0),
    GlyphVertex(19.8, 4.4, 0.9),
    GlyphVertex(18.6, 13.4, 2.0),
    GlyphVertex(12.0, 20.4, 1.4),
    GlyphVertex(5.4, 13.4, 2.0),
  ], closed: true),
  // 标志性斜眼罩带
  GlyphPolyline([
    GlyphVertex(7.4, 9.6),
    GlyphVertex(16.6, 12.6),
  ], role: GlyphRole.detail),
  GlyphCircle(13.2, 12.6, 1.5, role: GlyphRole.detail, solid: true),
]);

// Coomer: 独立辨识的 C 弯月 + 创作者双星点（与 Kemono 清晰区分）
const _gSiteCoomer = Glyph([
  GlyphArc(12.2, 12.0, 7.6, math.pi * 0.3, math.pi * 1.4, role: GlyphRole.line),
  GlyphCircle(16.4, 12.0, 1.7, role: GlyphRole.detail, solid: true),
  GlyphCircle(19.4, 8.0, 1.1, role: GlyphRole.detail, solid: true),
]);

// Zerochan: 对照 zerochan.png 的 ZC 双字母轮廓
const _gSiteZerochan = Glyph([
  GlyphPolyline([
    GlyphVertex(3.8, 6.4),
    GlyphVertex(11.0, 6.4, 0.6),
    GlyphVertex(3.8, 17.6, 0.6),
    GlyphVertex(11.0, 17.6),
  ], role: GlyphRole.line),
  GlyphArc(16.6, 12.0, 5.2, math.pi * 0.28, math.pi * 1.44, role: GlyphRole.line),
]);

// Sankaku: 对照 sankaku.png 的右下角开口空心三角形
const _gSiteSankaku = Glyph([
  GlyphPolyline([
    GlyphVertex(17.8, 15.2),
    GlyphVertex(12.0, 4.6, 1.2),
    GlyphVertex(3.8, 19.2, 1.2),
    GlyphVertex(20.2, 19.2),
  ], role: GlyphRole.line),
]);

// Philomena / Derpibooru: 对照 derpibooru.svg 的新月弧 + 魔法星杖
const _gSiteDerpibooru = Glyph([
  GlyphArc(12.6, 13.6, 7.2, -math.pi * 0.32, math.pi * 1.15, role: GlyphRole.line),
  // 魔法星杖斜柄
  GlyphPolyline([
    GlyphVertex(6.0, 18.8),
    GlyphVertex(11.2, 9.8),
  ], role: GlyphRole.line),
  // 四角星芒
  GlyphPolyline([
    GlyphVertex(12.6, 4.0),
    GlyphVertex(13.8, 6.8),
    GlyphVertex(16.6, 8.0),
    GlyphVertex(13.8, 9.2),
    GlyphVertex(12.6, 12.0),
    GlyphVertex(11.4, 9.2),
    GlyphVertex(8.6, 8.0),
    GlyphVertex(11.4, 6.8),
  ], closed: true, role: GlyphRole.detail),
]);

// Furbooru: 对照 furbooru.svg 的狐耳与卷尾弧
const _gSiteFurbooru = Glyph([
  GlyphPolyline([
    GlyphVertex(5.2, 4.4, 0.8),
    GlyphVertex(9.2, 9.0, 1.2),
    GlyphVertex(16.4, 10.6, 2.0),
    GlyphVertex(14.0, 16.4, 2.4),
    GlyphVertex(6.2, 14.8, 2.0),
  ], closed: true),
  GlyphArc(13.2, 14.6, 6.4, math.pi * 0.05, math.pi * 0.85, role: GlyphRole.line),
]);

// Szurubooru: 菱形标签框 + 几何 S（自托管图库语义）
const _gSiteSzurubooru = Glyph([
  GlyphBox(4.0, 4.0, 20.0, 20.0, 4.0),
  GlyphPolyline([
    GlyphVertex(15.2, 8.4),
    GlyphVertex(9.4, 8.4, 1.6),
    GlyphVertex(9.4, 12.0, 1.6),
    GlyphVertex(14.6, 12.0, 1.6),
    GlyphVertex(14.6, 15.6, 1.6),
    GlyphVertex(8.8, 15.6),
  ], role: GlyphRole.detail),
]);

// Hydrus: 多头网络节点拓扑（呼应 Hydrus Network）
const _gSiteHydrus = Glyph([
  GlyphCircle(12.0, 12.0, 2.8),
  GlyphCircle(12.0, 4.8, 1.8),
  GlyphCircle(5.4, 17.6, 1.8),
  GlyphCircle(18.6, 17.6, 1.8),
  GlyphLink(Offset(12.0, 12.0), Offset(12.0, 4.8), 2.2),
  GlyphLink(Offset(12.0, 12.0), Offset(5.4, 17.6), 2.2),
  GlyphLink(Offset(12.0, 12.0), Offset(18.6, 17.6), 2.2),
]);

// Shimmie2: 双重几何波纹 / S2 徽记
const _gSiteShimmie2 = Glyph([
  GlyphPolyline([
    GlyphVertex(10.8, 6.8),
    GlyphVertex(5.2, 6.8, 1.8),
    GlyphVertex(5.2, 12.0, 1.8),
    GlyphVertex(10.8, 12.0, 1.8),
    GlyphVertex(10.8, 17.4, 1.8),
    GlyphVertex(5.0, 17.4),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(14.0, 8.6),
    GlyphVertex(16.6, 6.8, 1.4),
    GlyphVertex(19.2, 8.8, 1.6),
    GlyphVertex(14.0, 17.4, 0.5),
    GlyphVertex(19.4, 17.4),
  ], role: GlyphRole.line),
]);

// E-Shuushuu: 清晰 E 字 + 侧边双条装饰
const _gSiteEshuushuu = Glyph([
  GlyphBox(3.8, 4.2, 20.2, 19.8, 3.6),
  GlyphPolyline([
    GlyphVertex(15.6, 8.2),
    GlyphVertex(8.8, 8.2, 0.8),
    GlyphVertex(8.8, 15.8, 0.8),
    GlyphVertex(15.6, 15.8),
  ], role: GlyphRole.detail),
  GlyphPolyline([
    GlyphVertex(8.8, 12.0),
    GlyphVertex(14.2, 12.0),
  ], role: GlyphRole.detail),
]);

// Nozomi: 对照 nozomi.png 的醒目几何 N 字轮廓
const _gSiteNozomi = Glyph([
  GlyphPolyline([
    GlyphVertex(5.6, 19.2),
    GlyphVertex(5.6, 4.8, 0.8),
    GlyphVertex(18.4, 19.2, 0.8),
    GlyphVertex(18.4, 4.8),
  ], role: GlyphRole.line),
]);

// Hybooru: 几何 H 字 + 中心节点
const _gSiteHybooru = Glyph([
  GlyphPolyline([
    GlyphVertex(6.0, 4.8),
    GlyphVertex(6.0, 19.2),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(18.0, 4.8),
    GlyphVertex(18.0, 19.2),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(6.0, 12.0),
    GlyphVertex(18.0, 12.0),
  ], role: GlyphRole.line),
  GlyphCircle(12.0, 12.0, 1.6, role: GlyphRole.detail, solid: true),
]);

// Rule34.us: 对照 rule34us.png 的曲线 R + 弧尾徽记
const _gSiteRule34Us = Glyph([
  GlyphPolyline([
    GlyphVertex(5.8, 19.0),
    GlyphVertex(5.8, 5.4, 1.0),
    GlyphVertex(13.6, 5.4, 3.0),
    GlyphVertex(13.6, 12.4, 3.0),
    GlyphVertex(5.8, 12.4),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(10.8, 12.4),
    GlyphVertex(15.6, 19.0),
  ], role: GlyphRole.line),
  GlyphCircle(18.4, 17.6, 1.5, role: GlyphRole.detail, solid: true),
]);

// Paheal: 对照 paheal.png 的等距 3D 立方体轮廓
const _gSitePaheal = Glyph([
  GlyphPolyline([
    GlyphVertex(12.0, 3.6, 1.0),
    GlyphVertex(19.6, 7.8, 1.0),
    GlyphVertex(19.6, 16.2, 1.0),
    GlyphVertex(12.0, 20.4, 1.0),
    GlyphVertex(4.4, 16.2, 1.0),
    GlyphVertex(4.4, 7.8, 1.0),
  ], closed: true),
  GlyphPolyline([
    GlyphVertex(4.6, 8.0),
    GlyphVertex(12.0, 12.0, 0.5),
    GlyphVertex(19.4, 8.0),
  ], role: GlyphRole.detail),
  GlyphPolyline([
    GlyphVertex(12.0, 12.0),
    GlyphVertex(12.0, 20.2),
  ], role: GlyphRole.detail),
]);

// Are.na: 对照 arena.png 的经典双六角星 ** 轮廓
const _gSiteArena = Glyph([
  // 左星
  GlyphPolyline([
    GlyphVertex(7.4, 6.2),
    GlyphVertex(7.4, 17.8),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(2.8, 9.1),
    GlyphVertex(12.0, 14.9),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(2.8, 14.9),
    GlyphVertex(12.0, 9.1),
  ], role: GlyphRole.line),
  // 右星
  GlyphPolyline([
    GlyphVertex(16.6, 6.2),
    GlyphVertex(16.6, 17.8),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(12.0, 9.1),
    GlyphVertex(21.2, 14.9),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(12.0, 14.9),
    GlyphVertex(21.2, 9.1),
  ], role: GlyphRole.line),
]);

// Fapello: 简洁圆角框内几何 F 轮廓
const _gSiteFapello = Glyph([
  GlyphBox(3.8, 4.0, 20.2, 20.0, 3.6),
  GlyphPolyline([
    GlyphVertex(15.6, 8.2),
    GlyphVertex(9.2, 8.2, 0.8),
    GlyphVertex(9.2, 16.2),
  ], role: GlyphRole.detail),
  GlyphPolyline([
    GlyphVertex(9.2, 12.2),
    GlyphVertex(14.4, 12.2),
  ], role: GlyphRole.detail),
]);

// Telegram: 对照 telegram.svg 的经典斜飞纸飞机轮廓与中轴折痕
const _gSiteTelegram = Glyph([
  GlyphPolyline([
    GlyphVertex(3.0, 11.4, 1.0),
    GlyphVertex(20.6, 4.6, 1.1),
    GlyphVertex(17.6, 19.4, 1.1),
    GlyphVertex(10.2, 14.0, 0.6),
  ], closed: true),
  GlyphPolyline([
    GlyphVertex(10.2, 14.0),
    GlyphVertex(16.0, 8.6),
  ], role: GlyphRole.detail),
]);

// X: 对照 x.svg 的标志性双线斜带 + 贯穿单斜杠几何 X 轮廓
const _gSiteX = Glyph([
  GlyphPolyline([
    GlyphVertex(3.8, 4.6, 0.8),
    GlyphVertex(8.8, 4.6, 0.8),
    GlyphVertex(20.2, 19.4, 0.8),
    GlyphVertex(15.2, 19.4, 0.8),
  ], closed: true),
  GlyphPolyline([
    GlyphVertex(4.4, 19.4),
    GlyphVertex(10.6, 13.4),
  ], role: GlyphRole.line),
  GlyphPolyline([
    GlyphVertex(13.4, 10.6),
    GlyphVertex(19.6, 4.6),
  ], role: GlyphRole.line),
]);
