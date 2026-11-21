# Shaft upstream reuse audit

Checked on 2026-11-21 against `CeuiLiSA/Pixiv-Shaft` `classic` at
`6bab167f28324894a5e222cc8f0248faf915a1a5`. The Ptilo submodule is at
`81294d99d3a132be7dfacfe333ed10afaa90f992`. The upstream checkout used for
this audit was separate and the submodule was not changed.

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
Android application modules. The Ptilo network module currently extracts the
login classes and synchronizes selected upstream network sources in
`infrastructure/pixiv-network/build.gradle.kts`. Its `PixivAppApiClient` and
`PixivDownloadClient` remain Ptilo implementations. The audit does not establish
that the API service or download engine has been integrated.

## Integration work

1. Trace the service methods used by Ptilo and their complete response-model
   closure at the selected upstream revision. Isolate an upstream-maintained JVM
   service/model boundary before replacing gateway calls. Keep authentication,
   proxy configuration and Ptilo's public contracts working on both platforms.
2. Trace download task creation, progress, cancellation, retries and storage
   commit across `QueueDownloadManager`, `Manager` and `Downloads`. Introduce a
   platform-neutral upstream boundary and bind it to Ptilo's persistent tasks
   before replacing its transfer implementation.
3. Validate API serialization, pagination, account switching and download
   recovery on desktop and Android after each integration step. Test the pinned
   submodule revision and an intentional upstream update separately.
