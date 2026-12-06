# CMP Android Rust QA: Pixiv feed routing audit (2026-12-06)

Scope: inspect `modules.kt`, `PixivGateway`, `RustFirstPixivGateway`, the recommendation / discovery Compose call sites, and the corresponding Rust RPCs. This is not a full feature or device parity audit.

| Flow | Routing and findings |
| --- | --- |
| Guest recommendations | `feed.walkthrough` uses public App API. Pixiv illustration ranking and hot tags require a session; an unauthenticated App API response is not a valid empty list. |
| Signed-in illustration recommendations | `feed.home` now matches the original request parameters and uses validated continuation URLs. The mixed feed exposes illustration failures without discarding available novels. Empty legacy recommendation history no longer prevents a fresh request when there is no continuation. |
| Illustration hot tags | `search.trending_tags` uses the active Rust session. Its own refresh action distinguishes sign-in, loading, request failure and a successful empty response. Pixiv's OAuth-specific HTTP 400 can trigger the same refresh/retry path as 401. |
| Illustration ranking, following, latest | CMP routes initial and validated continuation requests through Rust. Latest preserves `content_type`. The main ranking tab calls the authenticated ranking use case, not the generic guest home feed. |
| Tag representative work metadata | Rust emits `workId` and `workTitle`; the CMP hot-tag decoder still drops them. Browsing tags works via tag/preview URL, while representative-work consumers cannot use that ID/title from this response. |
| Recommendation R-18 subpage | Separate UI pagination gap: `RecommendTabHost` still passes `r18HasMore = false` and an empty `onLoadMoreR18`; ranking RPC support alone does not fix that page. |
| Related illustrations, Spotlight, user works, legacy illustration/novel search and followed novels | First-page Rust attempts exist; several continuations still call `fallbackOrThrowSuspend`. Strict mode blocks those continuations. |
| Actual novel recommendations on the mixed home page | `NovelFeedStore` calls `loadNovelRecommendations` → `getNovelRecommendations`, which still delegates directly to Kotlin. The separate `getRecommendedNovels` Rust override does not cover this route or its ranking preview. |
| Search V3, search options, novel ranking/hot tags, MyPixiv, user series, bookmark library/tag reads | Still have direct Kotlin delegation in CMP. `by delegate` calls do not go through the strict fallback counter. A zero counter is not proof that these features ran in Rust. |

Follow-up order: cover the actual novel recommendation contract and the Search V3 entry point first; then add search and artist-work pagination and close the remaining direct-delegate paths. Verify call sites before changing strict enforcement so existing functionality does not just disappear.
