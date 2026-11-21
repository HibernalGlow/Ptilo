# Shaft upstream reuse audit

Checked on 2026-11-21 against `CeuiLiSA/Pixiv-Shaft` `classic` at
`6bab167f28324894a5e222cc8f0248faf915a1a5`. This is the current Ptilo
`upstream/pixiv-shaft` submodule revision. The audit and integration boundary
were refreshed after updating the submodule pointer.

## P0 entry points and dependency boundaries

| Capability | Upstream location at the audited revision | Dependencies and reuse implications |
| --- | --- | --- |
| Pixiv API service | `app/src/main/java/ceui/pixiv/api/API.kt` | Retrofit annotations and OkHttp types, plus models from both `ceui.lisa.model` and `ceui.pixiv.api.model`. The interface belongs to Android application `:app`. Its responses are not isolated in a JVM library. |
| Shared models | `models/` and `app/src/main/java/ceui/pixiv/api/model/` | `:models` applies `com.android.library`; other response models live in `:app`. Direct desktop project dependency requires an upstream-supported JVM boundary and a compatible model dependency closure. |
| Download path and naming | `app/src/main/java/ceui/pixiv/download/Downloads.kt` | The facade depends on download configuration, templates, sanitizers, models and `StorageBackend`. It is only part of the download pipeline. |
| Download storage | `app/src/main/java/ceui/pixiv/download/backend/StorageBackend.kt`, `SilentDownload.kt` | The storage handle exposes `android.net.Uri`. The implementation uses Android content providers, MediaStore and the Shaft application. A desktop implementation needs an upstream interface that does not expose Android types or an explicitly maintained compatibility boundary. |
| Download execution and queue | `app/src/main/java/ceui/lisa/core/Manager.java`, `app/src/main/java/ceui/pixiv/ui/bulk/QueueDownloadManager.kt` | Android context, main-loop handlers, app services, Room queue and app models are directly referenced. Reusing only `Downloads` does not provide the queue, retry and transfer behavior. Ptilo task persistence needs an adapter across the actual lifecycle. |
| Pixiv login and token refresh | `app/src/main/java/ceui/pixiv/login/`, `app/src/main/java/ceui/pixiv/session/SessionManager.kt`, `SingleFlightTokenRefresher.kt` | Login is already extracted for Ptilo's network module. Session and token refresh integrate with Shaft account state and application services. Ptilo multi-account ownership and concurrent refresh behavior must be preserved when adapting them. |

Upstream `settings.gradle` includes `:app` and `:models`, alongside other
Android application modules. Ptilo therefore does not make the whole Shaft
application a direct CMP dependency. Instead, the network module keeps selected
Shaft sources under an explicit build-time boundary and adapts them to Ptilo's
contracts.

## Current Ptilo integration

- `infrastructure/pipixiv-transport` directly compiles the selected PiPixiv
  source roots from `upstream/pipixiv`; it does not maintain a copied
  `build/generated` implementation.
- `PiPixivApiBridge` is the only Ptilo-facing boundary for PiPixiv ECH/TLS,
  DirectSocket and canonical Pixiv hosts.
- Selected Shaft search, Discover, direct-connect diagnostics, PKCE, Novel
  parsing, HTTP/3/QUIC and transfer-integrity sources are compiled from
  `upstream/pixiv-shaft` through controlled Gradle inputs. Their Ptilo-facing
  adapters live under `org.ptilo.infrastructure.network.shaft`.
- `PixivAppApiClient` and `PixivDownloadClient` remain Ptilo orchestration
  layers. Replacing their complete API or queue implementation is intentionally
  deferred until an upstream-neutral service/model and storage boundary is
  available; this avoids pretending that an Android application module is a
  reusable CMP library.

The current boundary was verified with the PiPixiv transport tests,
`pixiv-network:compileKotlinJvm`, and `pixiv-network:jvmTest` on this pinned
Shaft revision.

## Next integration work

1. Trace the service methods used by Ptilo and their complete response-model
   closure at the selected upstream revision. If a reusable Shaft API/model
   boundary is introduced upstream, bind it through an adapter rather than
   duplicating Ptilo DTOs.
2. Trace download task creation, progress, cancellation, retries and storage
   commit across `QueueDownloadManager`, `Manager` and `Downloads`. Replace
   Ptilo transfer orchestration only after the boundary is platform-neutral and
   preserves Ptilo's persistent task lifecycle.
3. Validate API serialization, pagination, account switching and download
   recovery on desktop and Android after each boundary change. Test both the
   pinned submodule revision and an intentional upstream update separately.
