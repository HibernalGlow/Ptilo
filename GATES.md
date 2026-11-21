# Gates: recommendation history

Scope: account-isolated persistent recommendation batches, idempotent paging, local recovery, Shaft read compatibility, shared CMP UI and safe migrations without replacing existing storage or user edits.

- [x] G1: Ptilo and current Shaft API/cache/account/platform audit is recorded with compatibility boundaries
  EVIDENCE: docs/RECOMMENDATION_HISTORY.md records Ptilo module/driver/request/account boundaries and Shaft local 81294d99 plus audited remote 6bab167f; current file backend and former Room-row format are distinguished.
- [x] G2: persistent batches, pagination, retries, restart, cursor expiry, account isolation, cleanup and non-interference pass repository and use-case tests
  CHECK: ./gradlew :core:application:jvmTest :infrastructure:storage:jvmTest --console=plain --max-workers=2
  EXPECT: BUILD SUCCESSFUL
  EVIDENCE: automatic-evidence=v1; definition-sha256=bdb46756ec158696ac7162c0eef331e39a5302ff00c8c38ec31cd9e968b70d64; exit=0; EXPECT=matched; output-sha256=34010e3ab0c917effdc3408e56a974385e102b33d4b5db806332c9881012153f; output-bytes=3119; shell=/bin/sh; cwd=/Users/glow/Base/Code/Freya/Ptilo; path=fc9a87e97b5a/30 entries
- [x] G3: Room migration and shared repository integration preserve existing data
  CHECK: ./gradlew :shared:jvmTest --tests '*Recommendation*' --console=plain --max-workers=2
  EXPECT: BUILD SUCCESSFUL
  EVIDENCE: automatic-evidence=v1; definition-sha256=f6bd6ca3c4376d92b4acfd25abbbab37252f027631ef215ffd5fb035055aa061; exit=0; EXPECT=matched; output-sha256=d3619520d2538fdff7a1520fe9461d7fff45649e4251594120d0c196436eec6a; output-bytes=15080; shell=/bin/sh; cwd=/Users/glow/Base/Code/Freya/Ptilo; path=fc9a87e97b5a/30 entries
- [x] G4: public KMP metadata and desktop and Android application builds succeed
  CHECK: ./gradlew :core:domain:allMetadataJar :core:application:allMetadataJar :infrastructure:storage:allMetadataJar :desktopApp:classes :androidApp:assembleDebug :cli:classes --console=plain --max-workers=2
  EXPECT: BUILD SUCCESSFUL
  EVIDENCE: automatic-evidence=v1; definition-sha256=e2b6413edb9ddf47a07ede1f64f11374b531a917bb739625d2cb8673a1251ec4; exit=0; EXPECT=matched; output-sha256=b5311e0cf87297f1545e087eb518041b238308643dba64bf1fd47e0c615ae20b; output-bytes=42712; shell=/bin/sh; cwd=/Users/glow/Base/Code/Freya/Ptilo; path=fc9a87e97b5a/30 entries
- [x] G5: CMP batch browsing/detail/delete/clear/empty/retention/import controls reuse cards and detail navigation; cold restore never requires a cursor
  EVIDENCE: Source review of PtiloRecommendationHistoryPage, PtiloDiscoverPage, PtiloDiscoverFeedState and account-keyed PtiloPixivPanel integration; existing masonry cards/detail/download callbacks reused, confirmations and explicit remote continuation present. Six feed-state database tests pass, including cold local chunks, cursor failure, account reset and stale pagination. This is source/integration verification, not real-device visual QA.
- [x] G6: all touched source/configuration files remain at most 1000 physical lines and changes preserve pre-existing work
  EVIDENCE: Physical-line scan of 44 feature/network/module-build files passes; maximum PtiloPixivPanel.kt=969, PixivUseCases.kt=914, PixivAppApiClient.kt=879. git diff --check passes. Pre-existing and parallel edits retained; no reset, staging, commit or branch creation performed by this task.
- [x] G7: Shaft file and former database row formats import once and malformed, expired, foreign-account caches are ignored without modifying legacy storage
  CHECK: ./gradlew :infrastructure:storage:jvmTest --tests '*ShaftRecommendationCacheAdapterTest*' --console=plain --max-workers=2
  EXPECT: BUILD SUCCESSFUL
  EVIDENCE: automatic-evidence=v1; definition-sha256=ed8c23980699e81888be29e482b52bc0ef7add1f035320f7e2f10ac56a942d83; exit=0; EXPECT=matched; output-sha256=3844497a97b5f6cd21886f2f829cb435fb010bc98750a5db7042da405227a3ea; output-bytes=7988; shell=/bin/sh; cwd=/Users/glow/Base/Code/Freya/Ptilo; path=fc9a87e97b5a/30 entries
- [x] G8: final documentation describes schema, retention, migrations, synchronization boundary and actual validation limitations
  EVIDENCE: docs/RECOMMENDATION_HISTORY.md documents audited API/cache sources, four-table schema and reused drivers, first-page/pagination/restore behavior, account scope, safe migration, retention and explicit local-only/legacy-import/visual-QA limits. Final broad related-module test run succeeds: 254 tests with 34 recommendation-specific tests, zero failures/errors/skips; platform build gate G4 passes after final source changes.

## Follow-up: batch locator GUI

- [ ] G9: batch identifier and timestamp parsing plus account-scoped database lookup work beyond the first list page on JDBC and Room
  CHECK: ./gradlew :core:application:jvmTest :infrastructure:storage:jvmTest :shared:jvmTest --console=plain --max-workers=2
  EXPECT: BUILD SUCCESSFUL
  EVIDENCE: pending
ABANDON: G9 Handoff: seven parser and six JDBC lookup tests pass, but Room and shared UI test execution is blocked by concurrent shared UI compile errors outside this task (settings panes, PtiloTabRouter and PtiloPrimeTagsDialog). Preserve those edits and rerun this check after that work stabilizes.
- [x] G10: shared history GUI exposes stable identifiers, copy actions and a locator with unique-match opening, ambiguous-match selection and empty/error recovery without remote fetching
  EVIDENCE: Source walkthrough of PtiloRecommendationHistoryPage and PtiloRecommendationBatchControls confirms shared Material dialog, keyboard submit/validation, ID/time copy actions, database-wide paginated matches, unique-only auto-open, selection list, no-match recovery and grid reset per batch. Locator calls only local history methods, not getHomeFeed. Seven parser and six real-JDBC lookup tests pass. This is source/logic review, not device visual QA; shared/platform compile is separately required by G9/G11.
- [ ] G11: shared lookup UI and query contracts compile for public KMP modules, desktop and both Android debug variants
  CHECK: ./gradlew :core:domain:allMetadataJar :core:application:allMetadataJar :infrastructure:storage:allMetadataJar :desktopApp:classes :androidApp:assembleDebug :cli:classes --console=plain --max-workers=2
  EXPECT: BUILD SUCCESSFUL
  EVIDENCE: pending
ABANDON: G11 Handoff: public metadata and CLI classes pass, but Desktop and Android depend on shared UI compilation, which currently fails in unrelated settings panes, PtiloTabRouter and PtiloPrimeTagsDialog. Full build attempted and failed; no platform success is claimed for this GUI increment.
