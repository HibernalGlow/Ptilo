-- Authoritative Room 3.0.3 v14 baseline DDL extracted verbatim from:
--   - vendor/ptilo/infrastructure/storage/.../KeepEntities.kt (PTILO_MIGRATION_6_7)
--   - vendor/ptilo/infrastructure/storage/.../LocalCollectionPoolEntities.kt (PTILO_MIGRATION_13_14)
-- Preserves exact table names, column names/types, primary keys, indexes, and PRAGMA user_version = 14.

PRAGMA user_version = 14;

CREATE TABLE IF NOT EXISTS `ptilo_keeps` (
    `artworkId` INTEGER NOT NULL,
    `createdAt` INTEGER NOT NULL,
    PRIMARY KEY(`artworkId`)
);
CREATE INDEX IF NOT EXISTS `index_ptilo_keeps_createdAt`
    ON `ptilo_keeps` (`createdAt`);

CREATE TABLE IF NOT EXISTS `local_collection_pools` (
    `poolId` TEXT NOT NULL,
    `name` TEXT NOT NULL,
    `sourceId` TEXT NOT NULL,
    `seedQuery` TEXT NOT NULL,
    `maxRating` TEXT NOT NULL,
    `maxPagesPerRun` INTEGER NOT NULL,
    `maxArtworks` INTEGER NOT NULL,
    `autoIntervalMinutes` INTEGER NOT NULL,
    `enabled` INTEGER NOT NULL,
    `status` TEXT NOT NULL,
    `watermarkId` TEXT,
    `watermarkTime` INTEGER,
    `backfillCursor` TEXT,
    `lastRunAt` INTEGER,
    `lastError` TEXT,
    `createdAt` INTEGER NOT NULL,
    `updatedAt` INTEGER NOT NULL,
    PRIMARY KEY(`poolId`)
);
CREATE INDEX IF NOT EXISTS `index_local_collection_pools_sourceId_updatedAt`
    ON `local_collection_pools` (`sourceId`, `updatedAt`);

CREATE TABLE IF NOT EXISTS `local_collected_artworks` (
    `sourceId` TEXT NOT NULL,
    `nativeId` TEXT NOT NULL,
    `title` TEXT NOT NULL,
    `authorName` TEXT NOT NULL,
    `rating` TEXT NOT NULL,
    `ratingSeverity` INTEGER NOT NULL,
    `mediaType` TEXT NOT NULL,
    `score` INTEGER NOT NULL,
    `favoriteCount` INTEGER NOT NULL,
    `width` INTEGER NOT NULL,
    `height` INTEGER NOT NULL,
    `md5` TEXT NOT NULL,
    `sourceUrl` TEXT NOT NULL,
    `publishedAt` INTEGER,
    `collectedAt` INTEGER NOT NULL,
    `updatedAt` INTEGER NOT NULL,
    `payloadJson` TEXT NOT NULL,
    PRIMARY KEY(`sourceId`, `nativeId`)
);
CREATE INDEX IF NOT EXISTS `index_local_collected_artworks_sourceId_publishedAt`
    ON `local_collected_artworks` (`sourceId`, `publishedAt`);
CREATE INDEX IF NOT EXISTS `index_local_collected_artworks_sourceId_score`
    ON `local_collected_artworks` (`sourceId`, `score`);
CREATE INDEX IF NOT EXISTS `index_local_collected_artworks_md5`
    ON `local_collected_artworks` (`md5`);

CREATE TABLE IF NOT EXISTS `local_collected_artwork_tags` (
    `sourceId` TEXT NOT NULL,
    `nativeId` TEXT NOT NULL,
    `tagName` TEXT NOT NULL,
    `category` TEXT NOT NULL,
    PRIMARY KEY(`sourceId`, `nativeId`, `tagName`)
);
CREATE INDEX IF NOT EXISTS `index_local_collected_artwork_tags_tagName_sourceId`
    ON `local_collected_artwork_tags` (`tagName`, `sourceId`);

CREATE TABLE IF NOT EXISTS `local_pool_artwork_links` (
    `poolId` TEXT NOT NULL,
    `sourceId` TEXT NOT NULL,
    `nativeId` TEXT NOT NULL,
    `linkedAt` INTEGER NOT NULL,
    PRIMARY KEY(`poolId`, `sourceId`, `nativeId`)
);
CREATE INDEX IF NOT EXISTS `index_local_pool_artwork_links_poolId_linkedAt`
    ON `local_pool_artwork_links` (`poolId`, `linkedAt`);
CREATE INDEX IF NOT EXISTS `index_local_pool_artwork_links_sourceId_nativeId`
    ON `local_pool_artwork_links` (`sourceId`, `nativeId`);

CREATE TABLE IF NOT EXISTS `local_artwork_snapshots` (
    `sourceId` TEXT NOT NULL,
    `nativeId` TEXT NOT NULL,
    `capturedAt` INTEGER NOT NULL,
    `score` INTEGER NOT NULL,
    `favoriteCount` INTEGER NOT NULL,
    PRIMARY KEY(`sourceId`, `nativeId`, `capturedAt`)
);
CREATE INDEX IF NOT EXISTS `index_local_artwork_snapshots_capturedAt`
    ON `local_artwork_snapshots` (`capturedAt`);
