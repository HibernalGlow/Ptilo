import 'package:flutter/material.dart';
import 'package:flutter_svg/flutter_svg.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// Ptilo 矢量图标词表：UI 图标统一升级至共享 FlClash Glyph 图标包（提取自 Rossi 共享库，
/// 原生支持「未选中描边 fill=0 ↔ 选中实心 fill=1」双态与平滑填充动效）；
/// 仅品牌徽标（`icLauncherMonochrome`）与 18+ 专用徽章（`r18Badge`）保留独立 SVG。
enum PtiloVectorIconData {
  recommend(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M480,100 C520,320 640,440 860,480 C640,520 520,640 480,860 C440,640 320,520 100,480 C320,440 440,320 480,100 Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.sparkle,
  ),
  gridView(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M200,440q-33,0 -56.5,-23.5T120,360v-160q0,-33 23.5,-56.5T200,120h160q33,0 56.5,23.5T440,200v160q0,33 -23.5,56.5T360,440L200,440ZM200,840q-33,0 -56.5,-23.5T120,760v-160q0,-33 23.5,-56.5T200,520h160q33,0 56.5,23.5T440,600v160q0,33 -23.5,56.5T360,840L200,840ZM600,440q-33,0 -56.5,-23.5T520,360v-160q0,-33 23.5,-56.5T600,120h160q33,0 56.5,23.5T840,200v160q0,33 -23.5,56.5T760,440L600,440ZM600,840q-33,0 -56.5,-23.5T520,760v-160q0,-33 23.5,-56.5T600,520h160q33,0 56.5,23.5T840,600v160q0,33 -23.5,56.5T760,840L600,840Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.dashboard,
  ),
  leaderboard(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M112,840q-13,0 -22.5,-9.5T80,808V392q0,-13 9.5,-22.5T112,360h176q13,0 22.5,9.5T320,392v416q0,13 -9.5,22.5T288,840H112ZM152,768h96V432h-96v336ZM392,840q-13,0 -22.5,-9.5T360,808V152q0,-13 9.5,-22.5T392,120h176q13,0 22.5,9.5T600,152v656q0,13 -9.5,22.5T568,840H392ZM432,768h96V192h-96v576ZM672,840q-13,0 -22.5,-9.5T640,808V472q0,-13 9.5,-22.5T672,440h176q13,0 22.5,9.5T880,472v336q0,13 -9.5,22.5T848,840H672ZM712,768h96V512h-96v256Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.leaderboard,
  ),
  leaderboardFilled(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M120,840q-17,0 -28.5,-11.5T80,800V400q0,-17 11.5,-28.5T120,360h160q17,0 28.5,11.5T320,400v400q0,17 -11.5,28.5T280,840H120ZM400,840q-17,0 -28.5,-11.5T360,800V160q0,-17 11.5,-28.5T400,120h160q17,0 28.5,11.5T600,160v640q0,17 -11.5,28.5T560,840H400ZM680,840q-17,0 -28.5,-11.5T640,800V480q0,-17 11.5,-28.5T680,440h160q17,0 28.5,11.5T880,480v320q0,17 -11.5,28.5T840,840H680Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.leaderboard,
    defaultFilled: true,
  ),
  viewDay(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M159,800q-17,0 -28,-11.5T120,760q0,-17 11.5,-28.5T160,720h641q17,0 28,11.5t11,28.5q0,17 -11.5,28.5T800,800L159,800ZM200,640q-33,0 -56.5,-23.5T120,560v-160q0,-33 23.5,-56.5T200,320h560q33,0 56.5,23.5T840,400v160q0,33 -23.5,56.5T760,640L200,640ZM159,240q-17,0 -28,-11.5T120,200q0,-17 11.5,-28.5T160,160h641q17,0 28,11.5t11,28.5q0,17 -11.5,28.5T800,240L159,240Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.viewAgenda,
  ),
  person(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path d="M12 5.9c1.16 0 2.1 0.94 2.1 2.1s-0.94 2.1-2.1 2.1S9.9 9.16 9.9 8s0.94-2.1 2.1-2.1m0 9c-2.97 0-6.1 1.46-6.1 2.1v1.2h12.2v-1.2c0-0.64-3.13-2.1-6.1-2.1M12 4C9.79 4 8 5.79 8 8s1.79 4 4 4 4-1.79 4-4-1.79-4-4-4zm0 9c-2.67 0-8 1.34-8 4v3h16v-3c0-2.66-5.33-4-8-4z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.account,
  ),
  personFilled(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path d="M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.account,
    defaultFilled: true,
  ),
  search(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M784,864L532,612q-30,24 -69,38t-83,14q-125,0 -212.5,-87.5T80,364q0,-125 87.5,-212.5T380,64q125,0 212.5,87.5T680,364q0,44 -14,83t-38,69l252,252q11,11 11,28t-11,28q-11,11 -28,11t-28,-11ZM380,560q82,0 139,-57t57,-139q0,-82 -57,-139t-139,-57q-82,0 -139,57t-57,139q0,82 57,139t139,57Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.search,
  ),
  favorite(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path d="M12,21.35l-1.45,-1.32C5.4,15.36 2,12.28 2,8.5 2,5.42 4.42,3 7.5,3c1.74,0 3.41,0.81 4.5,2.09C13.09,3.81 14.76,3 16.5,3 19.58,3 22,5.42 22,8.5c0,3.78 -3.4,6.86 -8.55,11.54L12,21.35z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.heart,
    defaultFilled: true,
  ),
  favoriteBorder(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path d="M16.5,3c-1.74,0 -3.41,0.81 -4.5,2.09C10.91,3.81 9.24,3 7.5,3 4.42,3 2,5.42 2,8.5c0,3.78 3.4,6.86 8.55,11.54L12,21.35l1.45,-1.32C18.6,15.36 22,12.28 22,8.5 22,5.42 19.58,3 16.5,3zM12.1,18.55l-0.1,0.1 -0.1,-0.1C7.14,14.24 4,11.39 4,8.5 4,6.5 5.5,5 7.5,5c1.54,0 3.04,0.99 3.57,2.36h1.87C13.46,5.99 14.96,5 16.5,5c2,0 3.5,1.5 3.5,3.5 0,2.89 -3.14,5.74 -7.9,10.05z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.heart,
  ),
  play(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M320,687v-414q0,-17 12,-28.5t28,-11.5q5,0 10.5,1.5T381,239l326,207q9,6 13.5,15t4.5,19q0,10 -4.5,19T707,514L381,721q-5,3 -10.5,4.5T360,727q-16,0 -28,-11.5T320,687Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.playCircle,
  ),
  download(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path d="M5,20h14v-2H5v2zM19,9h-4V3H9v6H5l7,7 7,-7z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.cloudDownload,
  ),
  monitoring(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M160,840q-17,0 -28.5,-11.5T120,800v-40q0,-17 11.5,-28.5T160,720q17,0 28.5,11.5T200,760v40q0,17 -11.5,28.5T160,840ZM320,840q-17,0 -28.5,-11.5T280,800v-220q0,-17 11.5,-28.5T320,540q17,0 28.5,11.5T360,580v220q0,17 -11.5,28.5T320,840ZM480,840q-17,0 -28.5,-11.5T440,800v-140q0,-17 11.5,-28.5T480,620q17,0 28.5,11.5T520,660v140q0,17 -11.5,28.5T480,840ZM640,840q-17,0 -28.5,-11.5T600,800v-200q0,-17 11.5,-28.5T640,560q17,0 28.5,11.5T680,600v200q0,17 -11.5,28.5T640,840ZM800,840q-17,0 -28.5,-11.5T760,800v-360q0,-17 11.5,-28.5T800,400q17,0 28.5,11.5T840,440v360q0,17 -11.5,28.5T800,840ZM560,479q-16,0 -30.5,-6T503,456L400,353 188,565q-12,12 -28.5,11.5T131,564q-11,-12 -10.5,-28.5T132,508l211,-211q12,-12 26.5,-17.5T400,274q16,0 31,5.5t26,17.5l103,103 212,-212q12,-12 28.5,-11.5T829,189q11,12 10.5,28.5T828,245L617,456q-11,11 -26,17t-31,6Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.signalBars,
  ),
  monitoringFilled(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M160,853q-22,0 -37.5,-15.5T107,800v-45q0,-22 15.5,-37.5T160,702q22,0 37.5,15.5T213,755v45q0,22 -15.5,37.5T160,853ZM320,853q-22,0 -37.5,-15.5T267,800v-185q0,-22 15.5,-37.5T320,562q22,0 37.5,15.5T373,615v185q0,22 -15.5,37.5T320,853ZM480,853q-22,0 -37.5,-15.5T427,800v-125q0,-22 15.5,-37.5T480,622q22,0 37.5,15.5T533,675v125q0,22 -15.5,37.5T480,853ZM640,853q-22,0 -37.5,-15.5T587,800v-205q0,-22 15.5,-37.5T640,542q22,0 37.5,15.5T693,595v205q0,22 -15.5,37.5T640,853ZM800,853q-22,0 -37.5,-15.5T747,800v-365q0,-22 15.5,-37.5T800,382q22,0 37.5,15.5T853,435v365q0,22 -15.5,37.5T800,853ZM560,487q-20,0 -39.5,-8T485,456l-85,-85 -203,203q-16,16 -38,15.5T122,573q-15,-16 -14.5,-37.5T123,499l202,-202q16,-16 35.5,-23.5T400,266q20,0 40,7.5t35,23.5l85,85 203,-203q16,-16 38,-15.5t37,16.5q15,16 14.5,37.5T837,254L635,456q-15,15 -35,23t-40,8Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.signalBars,
    defaultFilled: true,
  ),
  settings(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M433,880q-27,0 -46.5,-18T363,818l-9,-66q-13,-5 -24.5,-12T307,725l-62,26q-25,11 -50,2t-39,-32l-47,-82q-14,-23 -8,-49t27,-43l53,-40q-1,-7 -1,-13.5v-27q0,-6.5 1,-13.5l-53,-40q-21,-17 -27,-43t8,-49l47,-82q14,-23 39,-32t50,2l62,26q11,-8 23,-15t24,-12l9,-66q4,-26 23.5,-44t46.5,-18h94q27,0 46.5,18t23.5,44l9,66q13,5 24.5,12t22.5,15l62,-26q25,-11 50,-2t39,32l47,82q14,23 8,49t-27,43l-53,40q1,7 1,13.5v27q0,6.5 -2,13.5l53,40q21,17 27,43t-8,49l-48,82q-14,23 -39,32t-50,-2l-60,-26q-11,8 -23,15t-24,12l-9,66q-4,26 -23.5,44T527,880h-94ZM440,800h79l14,-106q31,-8 57.5,-23.5T639,633l99,41 39,-68 -86,-65q5,-14 7,-29.5t2,-31.5q0,-16 -2,-31.5t-7,-29.5l86,-65 -39,-68 -99,42q-22,-23 -48.5,-38.5T533,266l-13,-106h-79l-14,106q-31,8 -57.5,23.5T321,327l-99,-41 -39,68 86,64q-5,15 -7,30t-2,32q0,16 2,31t7,30l-86,65 39,68 99,-42q22,23 48.5,38.5T427,694l13,106ZM482,620q58,0 99,-41t41,-99q0,-58 -41,-99t-99,-41q-59,0 -99.5,41T342,480q0,58 40.5,99t99.5,41ZM480,480Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.settings,
  ),
  settingsFilled(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M433,880q-27,0 -46.5,-18T363,818l-9,-66q-13,-5 -24.5,-12T307,725l-62,26q-25,11 -50,2t-39,-32l-47,-82q-14,-23 -8,-49t27,-43l53,-40q-1,-7 -1,-13.5v-27q0,-6.5 1,-13.5l-53,-40q-21,-17 -27,-43t8,-49l47,-82q14,-23 39,-32t50,2l62,26q11,-8 23,-15t24,-12l9,-66q4,-26 23.5,-44t46.5,-18h94q27,0 46.5,18t23.5,44l9,66q13,5 24.5,12t22.5,15l62,-26q25,-11 50,-2t39,32l47,82q14,23 8,49t-27,43l-53,40q1,7 1,13.5v27q0,6.5 -2,13.5l53,40q21,17 27,43t-8,49l-48,82q-14,23 -39,32t-50,-2l-60,-26q-11,8 -23,15t-24,12l-9,66q-4,26 -23.5,44T527,880h-94ZM482,620q58,0 99,-41t41,-99q0,-58 -41,-99t-99,-41q-59,0 -99.5,41T342,480q0,58 40.5,99t99.5,41Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.settings,
    defaultFilled: true,
  ),
  menu(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M160,720q-17,0 -28.5,-11.5T120,680q0,-17 11.5,-28.5T160,640h640q17,0 28.5,11.5T840,680q0,17 -11.5,28.5T800,720L160,720ZM160,520q-17,0 -28.5,-11.5T120,480q0,-17 11.5,-28.5T160,440h640q17,0 28.5,11.5T840,480q0,17 -11.5,28.5T800,520L160,520ZM160,320q-17,0 -28.5,-11.5T120,280q0,-17 11.5,-28.5T160,240h640q17,0 28.5,11.5T840,280q0,17 -11.5,28.5T800,320L160,320Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.menu,
  ),
  edit(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M160,840q-17,0 -28.5,-11.5T120,800v-97q0,-16 6,-30.5t17,-25.5l505,-504q12,-11 26.5,-17t30.5,-6q16,0 31,6t26,18l55,56q12,11 17.5,26t5.5,30q0,16 -5.5,30.5T817,313L313,817q-11,11 -25.5,17t-30.5,6h-97ZM704,312 L760,256 704,200 648,256 704,312Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.edit,
  ),
  refresh(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M480,800q-134,0 -227,-93t-93,-227q0,-134 93,-227t227,-93q69,0 132,28.5T720,270v-70q0,-17 11.5,-28.5T760,160q17,0 28.5,11.5T800,200v200q0,17 -11.5,28.5T760,440L560,440q-17,0 -28.5,-11.5T520,400q0,-17 11.5,-28.5T560,360h128q-32,-56 -87.5,-88T480,240q-100,0 -170,70t-70,170q0,100 70,170t170,70q68,0 124.5,-34.5T692,593q8,-14 22.5,-19.5t29.5,-0.5q16,5 23,21t-1,30q-41,80 -117,128t-169,48Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.refresh,
  ),
  listView(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M400,800q-17,0 -28.5,-11.5T360,760v-80q0,-17 11.5,-28.5T400,640h440q17,0 28.5,11.5T880,680v80q0,17 -11.5,28.5T840,800L400,800ZM120,320q-17,0 -28.5,-11.5T80,280v-80q0,-17 11.5,-28.5T120,160h120q17,0 28.5,11.5T280,200v80q0,17 -11.5,28.5T240,320L120,320ZM120,560q-17,0 -28.5,-11.5T80,520v-80q0,-17 11.5,-28.5T120,400h120q17,0 28.5,11.5T280,440v80q0,17 -11.5,28.5T240,560L120,560ZM120,800q-17,0 -28.5,-11.5T80,760v-80q0,-17 11.5,-28.5T120,640h120q17,0 28.5,11.5T280,680v80q0,17 -11.5,28.5T240,800L120,800ZM400,560q-17,0 -28.5,-11.5T360,520v-80q0,-17 11.5,-28.5T400,400h440q17,0 28.5,11.5T880,440v80q0,17 -11.5,28.5T840,560L400,560ZM400,320q-17,0 -28.5,-11.5T360,280v-80q0,-17 11.5,-28.5T400,160h440q17,0 28.5,11.5T880,200v80q0,17 -11.5,28.5T840,320L400,320Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.layoutList,
  ),
  r18Badge('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M240,120h480q50,0 85,35t35,85v480q0,50 -35,85t-85,35H240q-50,0 -85,-35t-35,-85V240q0,-50 35,-85t85,-35ZM240,200q-17,0 -28.5,11.5T200,240v480q0,17 11.5,28.5T240,760h480q17,0 28.5,-11.5T760,720V240q0,-17 -11.5,-28.5T720,200H240Z" fill="currentColor"/><path d="M284,620V400h-44v-56h104v276h-60Z" fill="currentColor"/><path d="M432,620q-18,0 -31,-13t-13,-31v-72q0,-14 7.5,-24.5T414,464q-11,-5 -18.5,-15.5T388,424v-40q0,-18 13,-31t31,-13h76q18,0 31,13t13,31v40q0,14 -7.5,24.5T526,464q11,5 18.5,15.5T552,504v72q0,18 -13,31t-31,13h-76ZM440,452h60v-62h-60v62ZM440,570h60v-64h-60v64Z" fill="currentColor"/><path d="M630,540v-38h-38v-44h38v-38h44v38h38v44h-38v38h-44Z" fill="currentColor"/></svg>'),
  label(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M160,800q-33,0 -56.5,-23.5T80,720v-480q0,-33 23.5,-56.5T160,160h440q19,0 36,8.5t28,23.5l180,240q16,21 16,48t-16,48L664,768q-11,15 -28,23.5t-36,8.5L160,800Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.sell,
  ),
  icLauncherMonochrome(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">'
    '<path fill-rule="evenodd" d="M34.0,61.5 A8.8,8.8 0 1,1 36.2,44.8 A17.8,17.8 0 0,1 67.0,42.5 A10.5,10.5 0 0,1 70.5,65.5 L70.0,66.5 A11.0,11.0 0 0,1 59.0,77.5 L36.0,77.5 A4.0,4.0 0 0,1 32.0,73.5 L32.0,63.0 Z M53.5,53.5 L66.5,53.5 A6.0,6.0 0 0,1 66.5,65.5 L53.5,65.5 A6.0,6.0 0 0,1 53.5,53.5 Z" fill="currentColor"/>'
    '<path d="M71.5,26.5 Q73.8,34.4 81.5,36.5 Q73.8,38.6 71.5,46.5 Q69.2,38.6 61.5,36.5 Q69.2,34.4 71.5,26.5 Z" fill="currentColor"/>'
    '</svg>',
  ),
  arrowBack(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="m313,520 l196,196q12,12 11.5,28T508,772q-12,11 -28,11.5T452,772L188,508q-6,-6 -8.5,-13t-2.5,-15q0,-8 2.5,-15t8.5,-13l264,-264q11,-11 27.5,-11t28.5,11q12,12 12,28.5T508,245L313,440h447q17,0 28.5,11.5T800,480q0,17 -11.5,28.5T760,520L313,520Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.arrowBack,
  ),
  keyboardArrowRight(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M504,480 L348,324q-11,-11 -11,-28t11,-28q11,-11 28,-11t28,11l184,184q6,6 8.5,13t2.5,15q0,8 -2.5,15t-8.5,13L404,692q-11,11 -28,11t-28,-11q-11,-11 -11,-28t11,-28l156,-156Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.chevronForward,
  ),
  bookmark(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path d="M17,3H7c-1.1,0 -1.99,0.9 -1.99,2L5,21l7,-3 7,3V5c0,-1.1 -0.9,-2 -2,-2z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.bookmark,
    defaultFilled: true,
  ),
  bookmarkBorder(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path d="M17,3H7c-1.1,0 -1.99,0.9 -1.99,2L5,21l7,-3 7,3V5c0,-1.1 -0.9,-2 -2,-2zM17,18l-5,-2.18L7,18V5h10v13z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.bookmark,
  ),
  backup(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 960 960"><path d="M260,800q-91,0 -155.5,-63T40,583q0,-78 47,-139t123,-78q25,-92 100,-149t170,-57q117,0 198.5,81.5T760,440q69,8 114.5,59.5T920,620q0,75 -52.5,127.5T740,800L520,800v-286l36,35q11,11 27.5,11t28.5,-12q11,-11 11,-28t-11,-28L508,388q-12,-12 -28,-12t-28,12L348,492q-11,11 -11.5,27.5T348,548q11,11 27.5,11.5T404,549l36,-35v286L260,800Z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.cloudSync,
  ),
  localKeep(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path d="M20 4H4c-1.1 0-2 .9-2 2v3c0 .74.4 1.38 1 1.72V18c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2v-7.28c.6-.34 1-.98 1-1.72V6c0-1.1-.9-2-2-2zm-1 14H5v-7h14v7zm1-9H4V6h16v3zm-5 4H9v-2h6v2z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.box,
  ),
  watchLater(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path d="M12 2C6.5 2 2 6.5 2 12s4.5 10 10 10 10-4.5 10-10S17.5 2 12 2zm0 18c-4.41 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8zm.5-13H11v6l5.2 3.2.8-1.3-4.5-2.7V7z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.clock,
  ),
  browser(
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-1 17.93c-3.95-.49-7-3.85-7-7.93 0-.62.08-1.21.21-1.79L9 15v1c0 1.1.9 2 2 2v1.93zm6.9-2.54c-.26-.81-1-1.39-1.9-1.39h-1v-3c0-.55-.45-1-1-1H8v-2h2c.55 0 1-.45 1-1V7h2c1.1 0 2-.9 2-2v-.41c2.93 1.19 5 4.06 5 7.41 0 2.08-.8 3.97-2.1 5.39z" fill="currentColor"/></svg>',
    glyph: AppGlyphs.globe,
  );

  const PtiloVectorIconData(
    this.svg, {
    this.glyph,
    this.defaultFilled = false,
  });

  final String svg;

  /// 对应的共享 FlClash Glyph；非空时优先走双态自绘渲染（未选中描边 / 选中填充）。
  final Glyph? glyph;

  /// 未显式传入 `filled` 时的默认填充状态（`*Filled` / `favorite` / `bookmark` 默认实心）。
  final bool defaultFilled;
}

class PtiloVectorIcon extends StatelessWidget {
  const PtiloVectorIcon(
    this.icon, {
    super.key,
    this.size = 22,
    this.color,
    this.filled,
    this.animated = false,
  });

  final PtiloVectorIconData icon;
  final double size;
  final Color? color;

  /// 显式覆盖填充状态：`true` 为选中实心填充，`false` 为未选中描边；
  /// 省略时沿用 [PtiloVectorIconData.defaultFilled]。
  final bool? filled;

  /// 为 `true` 时在 rich 动效档位下使用 [AnimatedGlyphIcon] 走 350ms 填充弹跳过渡。
  final bool animated;

  @override
  Widget build(BuildContext context) {
    final resolvedColor =
        color ??
        IconTheme.of(context).color ??
        Theme.of(context).colorScheme.onSurface;
    final glyph = icon.glyph;
    if (glyph != null) {
      final isFilled = filled ?? icon.defaultFilled;
      if (animated && context.venireMotionTier.enableAnimatedGlyphs) {
        return AnimatedGlyphIcon(
          glyph,
          filled: isFilled,
          size: size,
          color: resolvedColor,
        );
      }
      return GlyphIcon(
        glyph,
        fill: isFilled ? 1.0 : 0.0,
        size: size,
        color: resolvedColor,
      );
    }
    return SvgPicture.string(
      icon.svg,
      width: size,
      height: size,
      colorFilter: ColorFilter.mode(resolvedColor, BlendMode.srcIn),
    );
  }
}

/// 最新浮云剑品牌徽标的 5 层矢量路径（1:1 搬入 `vendor/ptilo/assets/ptilo_icon.svg`）。
///
/// 只保留几何，颜色一律由调用方按 `ColorScheme` 角色注入，便于接入动态取色。
abstract final class PtiloBrandLogoLayers {
  /// 12 瓣波浪底板。
  static const String base =
      'M 54.00 6.80 C 58.20 6.80, 61.09 13.24, 64.66 14.20 '
      'C 68.23 15.16, 73.96 11.02, 77.60 13.12 C 81.24 15.22, 80.51 22.25, 83.13 24.87 '
      'C 85.75 27.49, 92.78 26.76, 94.88 30.40 C 96.98 34.04, 92.84 39.77, 93.80 43.34 '
      'C 94.76 46.91, 101.20 49.80, 101.20 54.00 C 101.20 58.20, 94.76 61.09, 93.80 64.66 '
      'C 92.84 68.23, 96.98 73.96, 94.88 77.60 C 92.78 81.24, 85.75 80.51, 83.13 83.13 '
      'C 80.51 85.75, 81.24 92.78, 77.60 94.88 C 73.96 96.98, 68.23 92.84, 64.66 93.80 '
      'C 61.09 94.76, 58.20 101.20, 54.00 101.20 C 49.80 101.20, 46.91 94.76, 43.34 93.80 '
      'C 39.77 92.84, 34.04 96.98, 30.40 94.88 C 26.76 92.78, 27.49 85.75, 24.87 83.13 '
      'C 22.25 80.51, 15.22 81.24, 13.12 77.60 C 11.02 73.96, 15.16 68.23, 14.20 64.66 '
      'C 13.24 61.09, 6.80 58.20, 6.80 54.00 C 6.80 49.80, 13.24 46.91, 14.20 43.34 '
      'C 15.16 39.77, 11.02 34.04, 13.12 30.40 C 15.22 26.76, 22.25 27.49, 24.87 24.87 '
      'C 27.49 22.25, 26.76 15.22, 30.40 13.12 C 34.04 11.02, 39.77 15.16, 43.34 14.20 '
      'C 46.91 13.24, 49.80 6.80, 54.00 6.80 Z';

  /// 主云弧。
  static const String cloud =
      'M 34.0 61.5 A 8.8 8.8 0 1 1 36.2 44.8 '
      'A 17.8 17.8 0 0 1 69.8 45.2 A 10.5 10.5 0 0 1 70.5 65.5 L 34.0 65.5 Z';

  /// 下层托弧。
  static const String support =
      'M 42.0 65.5 L 70.0 65.5 L 70.0 66.5 '
      'A 11.0 11.0 0 0 1 59.0 77.5 L 42.0 77.5 Z';

  /// 叠层云带。
  static const String band =
      'M 32.0 73.5 L 32.0 63.0 A 10.5 10.5 0 0 1 42.5 52.5 '
      'A 14.0 14.0 0 0 1 56.5 38.5 L 61.5 38.5 A 8.0 8.0 0 0 1 69.5 46.5 L 69.5 50.5 '
      'A 3.0 3.0 0 0 1 66.5 53.5 L 53.5 53.5 A 6.0 6.0 0 0 0 53.5 65.5 '
      'A 12.0 12.0 0 0 1 41.5 77.5 L 36.0 77.5 A 4.0 4.0 0 0 1 32.0 73.5 Z';

  /// 四芒星。
  static const String star =
      'M 69.5 28.0 Q 71.9 36.1 80.0 38.5 Q 71.9 40.9 69.5 49.0 '
      'Q 67.1 40.9 59.0 38.5 Q 67.1 36.1 69.5 28.0 Z';

  static String _hex(Color color) {
    final r = (color.r * 255).round() & 0xFF;
    final g = (color.g * 255).round() & 0xFF;
    final b = (color.b * 255).round() & 0xFF;
    return '#${r.toRadixString(16).padLeft(2, '0')}'
        '${g.toRadixString(16).padLeft(2, '0')}'
        '${b.toRadixString(16).padLeft(2, '0')}';
  }

  /// 按传入的角色色拼出品牌徽标 SVG。
  static String svg({
    required Color base,
    required Color cloud,
    required Color support,
    required Color band,
    required Color star,
  }) {
    return '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">'
        '<path fill="${_hex(base)}" d="${PtiloBrandLogoLayers.base}"/>'
        '<path fill="${_hex(cloud)}" d="${PtiloBrandLogoLayers.cloud}"/>'
        '<path fill="${_hex(support)}" d="${PtiloBrandLogoLayers.support}"/>'
        '<path fill="${_hex(band)}" d="${PtiloBrandLogoLayers.band}"/>'
        '<path fill="${_hex(star)}" d="${PtiloBrandLogoLayers.star}"/>'
        '</svg>';
  }

  /// 按明暗模式解析 5 层语义颜色 Token（零硬编码色值，保证浅色/深色模式下均保持清晰层次）：
  /// - 浅色模式：`onPrimaryContainer`（深底）→ `onPrimary`（亮云）→ `inversePrimary`（柔托弧）→ `primary`（主云带）→ `tertiaryContainer`（点睛星）
  /// - 深色模式：`primaryContainer`（深底）→ `onPrimaryContainer`（亮云）→ `inversePrimary`（中调托弧）→ `primary`（高亮主云带）→ `tertiary`（点睛星）
  static ({
    Color base,
    Color cloud,
    Color support,
    Color band,
    Color star,
  }) resolveColors(ColorScheme scheme) {
    final isDark = scheme.brightness == Brightness.dark;
    return (
      base: isDark ? scheme.primaryContainer : scheme.onPrimaryContainer,
      cloud: isDark ? scheme.onPrimaryContainer : scheme.onPrimary,
      support: scheme.inversePrimary,
      band: scheme.primary,
      star: isDark ? scheme.tertiary : scheme.tertiaryContainer,
    );
  }
}

/// 品牌徽标（对标 CMP `PtiloExpressiveLogo` 的动态着色）。
///
/// 5 层颜色全部默认通过 [PtiloBrandLogoLayers.resolveColors] 取自宿主 `ColorScheme` 角色，
/// 不写死品牌色值，因此会跟随动态取色 / 种子色 / 明暗模式实时变化并保持分层对比。
/// 需要纯色着色的小尺寸场景请改用 `PtiloVectorIconData.icLauncherMonochrome`。
class PtiloBrandLogo extends StatelessWidget {
  const PtiloBrandLogo({
    super.key,
    this.size = 32,
    this.baseColor,
    this.cloudColor,
    this.supportColor,
    this.bandColor,
    this.starColor,
  });

  final double size;

  /// 12 瓣波浪底板，默认按明暗取 `onPrimaryContainer` / `primaryContainer`。
  final Color? baseColor;

  /// 主云弧，默认按明暗取 `onPrimary` / `onPrimaryContainer`。
  final Color? cloudColor;

  /// 下层托弧，默认取 `inversePrimary`。
  final Color? supportColor;

  /// 叠层云带，默认取 `primary`。
  final Color? bandColor;

  /// 四芒星，默认按明暗取 `tertiaryContainer` / `tertiary`。
  final Color? starColor;

  @override
  Widget build(BuildContext context) {
    final tokens = PtiloBrandLogoLayers.resolveColors(
      Theme.of(context).colorScheme,
    );
    return SvgPicture.string(
      PtiloBrandLogoLayers.svg(
        base: baseColor ?? tokens.base,
        cloud: cloudColor ?? tokens.cloud,
        support: supportColor ?? tokens.support,
        band: bandColor ?? tokens.band,
        star: starColor ?? tokens.star,
      ),
      width: size,
      height: size,
      semanticsLabel: 'Ptilo',
    );
  }
}
