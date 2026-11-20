# Gates: recommendation history

Scope: account-isolated persistent recommendation batches, idempotent paging, local recovery, Shaft read compatibility, shared CMP UI and safe migrations without replacing existing storage or user edits.

- [ ] G1: Ptilo and current Shaft API/cache/account/platform audit is recorded with compatibility boundaries
  EVIDENCE: pending
- [ ] G2: persistent batches, pagination, retries, restart, cursor expiry, account isolation, cleanup and non-interference pass repository and use-case tests
  CHECK: ./gradlew :core:application:jvmTest :infrastructure:storage:jvmTest --console=plain
  EXPECT: BUILD SUCCESSFUL
  EVIDENCE: pending
- [ ] G3: Room migration and shared repository integration preserve existing data
  CHECK: ./gradlew :shared:jvmTest --tests '*Recommendation*' --console=plain
  EXPECT: BUILD SUCCESSFUL
  EVIDENCE: pending
- [ ] G4: public KMP metadata and desktop and Android application builds succeed
  CHECK: ./gradlew :core:domain:allMetadataJar :core:application:allMetadataJar :infrastructure:storage:allMetadataJar :desktopApp:classes :androidApp:assembleDebug --console=plain
  EXPECT: BUILD SUCCESSFUL
  EVIDENCE: pending
- [ ] G5: CMP batch browsing/detail/delete/clear/empty/retention/import controls reuse cards and detail navigation; cold restore never requires a cursor
  EVIDENCE: pending
- [ ] G6: all touched source/configuration files remain at most 1000 physical lines and changes preserve pre-existing work
  EVIDENCE: pending
- [ ] G7: Shaft file and former database row formats import once and malformed, expired, foreign-account caches are ignored without modifying legacy storage
  EVIDENCE: pending
- [ ] G8: final documentation describes schema, retention, migrations, synchronization boundary and actual validation limitations
  EVIDENCE: pending
