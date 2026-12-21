import 'package:flutter/material.dart';

import '../../core/ptilo_workspace_models.dart';
import '../../workspace/ptilo_external_video_metadata.dart';
import '../detail/ptilo_artist_and_tag_badges.dart';

PtiloArtworkItem ptiloBookmarkRowToArtwork(
  Map<String, Object?> row,
  ColorScheme scheme, {
  String fallbackSourceId = '',
}) {
  final id =
      (row['workId'] ?? row['nativeId'] ?? row['targetId'] ?? row['id'] ?? '0')
          .toString();
  final title = (row['title'] ?? 'Artwork #$id').toString();
  final artistId =
      (row['authorId'] ?? row['artistId'] ?? row['authorTag'] ?? '0')
          .toString();
  final artistName = (row['authorName'] ?? row['artistName'] ?? '').toString();
  final sourceId = (row['sourceId'] ?? fallbackSourceId).toString();
  final workIdParts = id.split(':');
  final creatorHandle =
      sourceId == 'pawchive' &&
          workIdParts.length == 3 &&
          workIdParts.every((part) => part.isNotEmpty)
      ? 'booru:pawchive:${workIdParts[0]}:${workIdParts[1]}'
      : null;
  final preview = (row['previewUrl'] ?? row['coverUrl'] ?? '').toString();
  final sample = (row['sampleUrl'] ?? '').toString().trim();
  final rawTags = row['tags'];
  final tags = rawTags is List
      ? rawTags.map((e) => e.toString()).toList(growable: false)
      : const <String>[];
  final urls =
      (row['pageUrls'] as List?)?.whereType<String>().toList() ??
      const <String>[];
  final headers = row['mediaHeaders'];
  return PtiloArtworkItem(
    id: id,
    title: title,
    translatedTitle: title,
    artistId:
        creatorHandle ??
        (artistId.startsWith('artist:') ? artistId : 'artist:$artistId'),
    artistName: artistName,
    translatedArtistName: artistName,
    artistStatus: const ArtistStatusSnapshot(
      state: ArtistRelationshipState.neutral,
    ),
    sourceId: sourceId,
    previewUrl: preview,
    sampleUrl: sample,
    pageUrls: urls,
    mediaHeaders: {
      if (headers is Map)
        for (final entry in headers.entries)
          if (entry.key is String && entry.value is String)
            entry.key as String: entry.value as String,
    },
    videoUrls: {
      for (final url in urls)
        if (ptiloIsExternalVideoUrl(url) ||
            (row['mediaType'] == 'video' && urls.length == 1))
          url,
    },
    tags: tags,
    width: (row['width'] as num?)?.toInt() ?? 0,
    height: (row['height'] as num?)?.toInt() ?? 0,
    pageCount: (row['pageCount'] as num?)?.toInt() ?? 1,
    bookmarkCount:
        ((row['totalBookmarks'] ?? row['favoriteCount']) as num?)?.toInt() ?? 0,
    topColor: scheme.primaryContainer,
    bottomColor: scheme.secondaryContainer,
  );
}
