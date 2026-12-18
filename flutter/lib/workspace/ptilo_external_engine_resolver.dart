/// 将外部站点 ID 映射为 `ptilo-engine::external_sites::ExternalSiteEngine` 引擎名。
/// 返回 `null` 表示非 Booru/CreatorArchive 引擎（例如章节漫画/轻小说目录源）。
String? ptiloResolveRustEngineForSource(String sourceId) {
  final s = sourceId.trim().toLowerCase();
  return switch (s) {
    'danbooru' ||
    'booru.danbooru' ||
    'aibooru' ||
    'booru.aibooru' => 'danbooru',
    'yandere' ||
    'booru.yandere' ||
    'konachan' ||
    'booru.konachan' ||
    'konachan_com' ||
    'booru.konachan_com' ||
    'moebooru' => 'moebooru',
    'gelbooru' ||
    'booru.gelbooru' ||
    'safebooru' ||
    'booru.safebooru' ||
    'rule34' ||
    'booru.rule34' ||
    'realbooru' ||
    'booru.realbooru' ||
    'tbib' ||
    'booru.tbib' => 'gelbooru',
    'e621' || 'e926' || 'booru.e621' => 'e621',
    'wallhaven' || 'booru.wallhaven' => 'wallhaven',
    'anime_pictures' ||
    'anime-pictures' ||
    'booru.anime_pictures' => 'anime_pictures',
    'pawchive' || 'pawarchive' || 'prisma.pawchive' => 'pawchive',
    'kemono' ||
    'prisma.kemono' ||
    'coomer' ||
    'prisma.coomer' ||
    'creator_archive' => 'creator_archive',
    'zerochan' || 'booru.zerochan' => 'zerochan',
    'sankaku' || 'booru.sankaku' => 'sankaku',
    'philomena' ||
    'booru.philomena' ||
    'derpibooru' ||
    'booru.derpibooru' ||
    'furbooru' => 'philomena',
    'szurubooru' || 'booru.szurubooru' => 'szurubooru',
    'hydrus' || 'booru.hydrus' => 'hydrus',
    'shimmie2' || 'shimmie' || 'booru.shimmie2' => 'shimmie2',
    'eshuushuu' ||
    'e-shuushuu' ||
    'e_shuushuu' ||
    'booru.eshuushuu' => 'eshuushuu',
    'nozomi' || 'booru.nozomi' => 'nozomi',
    'hybooru' || 'booru.hybooru' => 'hybooru',
    'rule34us' ||
    'rule34_us' ||
    'booru.rule34us' ||
    'booru.rule34_us' => 'rule34us',
    'paheal' ||
    'rule34_paheal' ||
    'booru.paheal' ||
    'booru.rule34_paheal' => 'paheal',
    'arena' ||
    'are.na' ||
    'are_na' ||
    'booru.arena' ||
    'prisma.arena' => 'arena',
    'fapello' || 'booru.fapello' || 'prisma.fapello' => 'fapello',
    _ => null,
  };
}

/// 归一化站点键，供工作区目录和站点级设置共用。
String ptiloCanonicalSiteKey(String? raw) {
  var sourceId = (raw ?? '').trim().toLowerCase();
  if (sourceId.isEmpty || sourceId == 'ptilo' || sourceId == 'pixiv') {
    return 'pixiv';
  }
  if (sourceId.startsWith('booru.')) {
    sourceId = sourceId.substring('booru.'.length);
  }
  if (sourceId.startsWith('prisma.')) {
    sourceId = sourceId.substring('prisma.'.length);
  }
  if (sourceId == 'danbooru_v2') return 'danbooru';
  if (sourceId == 'gelbooru_dapi' || sourceId == 'gelbooru_v02') return 'gelbooru';
  if (sourceId == 'pawarchive') return 'pawchive';
  return sourceId;
}
