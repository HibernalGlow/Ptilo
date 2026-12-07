-- Matches CMP's Room/JDBC schema. Additive: does not change Room's user_version.
CREATE TABLE IF NOT EXISTS recommendation_batches (
    id TEXT NOT NULL PRIMARY KEY, accountId INTEGER NOT NULL, recommendationType TEXT NOT NULL,
    createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, lastFetchedAt INTEGER,
    status TEXT NOT NULL, nextCursor TEXT, itemCount INTEGER NOT NULL, pageCount INTEGER NOT NULL,
    schemaVersion INTEGER NOT NULL, source TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS index_recommendation_batches_accountId_createdAt_id
    ON recommendation_batches(accountId, createdAt, id);
CREATE TABLE IF NOT EXISTS recommendation_items (
    batchId TEXT NOT NULL, artworkId INTEGER NOT NULL, position INTEGER NOT NULL,
    pageIndex INTEGER NOT NULL, snapshot TEXT NOT NULL, savedAt INTEGER NOT NULL,
    schemaVersion INTEGER NOT NULL, PRIMARY KEY(batchId, artworkId),
    FOREIGN KEY(batchId) REFERENCES recommendation_batches(id) ON DELETE CASCADE
);
CREATE UNIQUE INDEX IF NOT EXISTS index_recommendation_items_batchId_position
    ON recommendation_items(batchId, position);
CREATE TABLE IF NOT EXISTS recommendation_pages (
    batchId TEXT NOT NULL, requestCursor TEXT NOT NULL, pageIndex INTEGER NOT NULL,
    PRIMARY KEY(batchId, requestCursor),
    FOREIGN KEY(batchId) REFERENCES recommendation_batches(id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS recommendation_imports (
    accountId INTEGER NOT NULL, importKey TEXT NOT NULL, PRIMARY KEY(accountId, importKey)
);
-- Private sync metadata; also understood by the CMP repository.
CREATE TABLE IF NOT EXISTS recommendation_sync_meta (
    accountId INTEGER NOT NULL, key TEXT NOT NULL, clearedThrough INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY(accountId, key)
);
