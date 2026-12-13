import 'package:flutter/widgets.dart';
import 'package:flutter_svg/flutter_svg.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';

/// Keys are site identities, never engine IDs or user-editable workspace names.
/// Unknown sites keep the workspace emblem's existing text fallback.
Widget? ptiloSiteLogo(String key, {required double size}) {
  if (key == 'pixiv') return PtiloBrandLogo(size: size);
  final file = switch (key) {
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
  if (file == null) return null;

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
