# Upstream Sync Attribution & Notice

## 1. NeriPlayer Sync Architecture Reference
- **Upstream Repository**: https://github.com/cwuom/NeriPlayer
- **License**: GNU General Public License v3.0 (GPL-3.0) — compatible with Ptilo (GPL-3.0)
- **Design Scope Adopted & Adapted for Ptilo**:
  - Dual remote provider model: **WebDAV** (`PROPFIND`/`MKCOL`/`GET`/`PUT` with ETag & manifest SHA-256 fingerprint protection for Nutstore/坚果云 compatibility) and **GitHub Repository** (GitHub REST API v3 Contents endpoint with blob `sha` conflict detection and private repo initialization).
  - Three-way metadata merge (`SyncMergeEngine`) with tombstones and timestamp ordering, keeping sync metadata-only (no Pixiv OAuth tokens or raw credentials uploaded).
  - Host-separated credential storage (`PtiloSyncCredentialStore`) replacing Android-only `EncryptedSharedPreferences` with cross-platform host adapters (Android private encrypted/app-scoped storage, Desktop `~/.ptilo/sync-credentials.properties` with `0600` owner-only permissions).
  - Dual-platform scheduling (`PtiloSyncScheduler`): debounced 5-second push on local changes + configurable periodic sync (default 60 minutes), backed by Android WorkManager/background worker and Desktop `ScheduledExecutorService`.

## 2. Optional Local Submodule / Vendoring Pinning
To mirror upstream reference repositories locally into `ref/` on a network-enabled machine:
```bash
mkdir -p ref
git clone --depth 1 https://github.com/cromaguy/Rhythm.git ref/Rhythm
git clone --depth 1 https://github.com/cwuom/NeriPlayer.git ref/NeriPlayer
```
